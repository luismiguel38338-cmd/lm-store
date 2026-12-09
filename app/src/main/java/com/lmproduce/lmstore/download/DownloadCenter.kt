package com.lmproduce.lmstore.download

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.lmproduce.lmstore.data.AppUiState
import com.lmproduce.lmstore.data.ReleaseState
import kotlinx.coroutines.flow.MutableStateFlow
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ConcurrentLinkedQueue

data class DownloadRequest(
    val pkg: String,
    val appName: String,
    val version: String,
    val url: String,
    val fileName: String,
    /** true si es una descarga automática en segundo plano (queda lista; NO abre el instalador). */
    val auto: Boolean = false,
    /** Nombre local único del archivo guardado (evita choques entre apps con el mismo nombre de APK). */
    val localName: String = fileName,
    /** Tamaño oficial del APK según el catálogo (0 si no se conoce): al terminar se verifica contra el archivo. */
    val expectedSize: Long = 0
)

enum class Phase { EN_COLA, DESCARGANDO, VERIFICADO, LISTA_PARA_INSTALAR, COMPLETADO, ERROR, CANCELADO, ESPERANDO_WIFI }

data class DownloadProgress(
    val pkg: String,
    val appName: String,
    val version: String,
    val percent: Int = 0,
    val downloaded: Long = 0,
    val total: Long = 0,
    val bytesPerSec: Long = 0,
    val phase: Phase = Phase.EN_COLA,
    val filePath: String? = null,
    val error: String? = null
)

/** Estado compartido de las descargas (la UI observa este flujo; el servicio lo alimenta). */
object DownloadCenter {
    val states = MutableStateFlow<Map<String, DownloadProgress>>(emptyMap())
    val queue = ConcurrentLinkedQueue<DownloadRequest>()
    private val cancelFlags = ConcurrentHashMap<String, Boolean>()

    fun enqueue(request: DownloadRequest) {
        clearCancel(request.pkg)
        if (queue.none { it.pkg == request.pkg }) queue.add(request)
        update(
            DownloadProgress(
                pkg = request.pkg, appName = request.appName,
                version = request.version, phase = Phase.EN_COLA
            )
        )
    }

    fun requestCancel(pkg: String) {
        cancelFlags[pkg] = true
        queue.removeIf { it.pkg == pkg }
    }

    fun isCancelRequested(pkg: String): Boolean = cancelFlags[pkg] == true
    fun clearCancel(pkg: String) { cancelFlags.remove(pkg) }

    fun update(progress: DownloadProgress) {
        states.value = states.value + (progress.pkg to progress)
    }
}

object NetworkUtils {
    fun isWifiConnected(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val caps = cm.getNetworkCapabilities(cm.activeNetwork ?: return false) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
    }

    fun isConnected(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val caps = cm.getNetworkCapabilities(cm.activeNetwork ?: return false) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }
}

/** Punto único para iniciar una descarga: encola y arranca el servicio. */
object DownloadStarter {
    fun start(context: Context, state: AppUiState) {
        val info = (state.release as? ReleaseState.Ok)?.info ?: return
        DownloadCenter.enqueue(
            DownloadRequest(
                pkg = state.app.pkg,
                appName = state.app.name,
                version = info.version,
                url = info.apkUrl,
                fileName = info.apkName,
                // Nombre local ÚNICO por app y versión: varios APK del catálogo
                // se llaman igual en GitHub («app-debug.apk») y antes las
                // descargas manuales se pisaban el mismo archivo entre sí.
                localName = autoLocalName(state.app.pkg, info.version, info.apkName),
                expectedSize = info.apkSize
            )
        )
        DownloadService.start(context)
    }

    /** Nombre local único para las descargas automáticas de una versión concreta. */
    fun autoLocalName(pkg: String, version: String, apkName: String): String =
        (pkg + "-" + version + "-" + apkName).replace(Regex("[^A-Za-z0-9._-]"), "_")

    /** Carpeta donde el servicio guarda los APK descargados. */
    fun apkDir(context: Context): File {
        val base = context.getExternalFilesDir("apks") ?: File(context.filesDir, "apks")
        if (!base.exists()) base.mkdirs()
        return base
    }

    /**
     * Archivo ya descargado y listo para instalar de esta versión exacta, o null.
     * «Listo» exige el tamaño oficial completo: un archivo parcial (descarga
     * interrumpida que se conserva para continuar luego) NUNCA cuenta como
     * listo, porque el instalador lo rechazaría.
     */
    fun readyFile(context: Context, state: AppUiState): File? {
        val info = (state.release as? ReleaseState.Ok)?.info ?: return null
        fun completo(f: File?): Boolean =
            f != null && f.exists() && f.length() > 0 &&
                (info.apkSize <= 0L || f.length() == info.apkSize)
        val st = DownloadCenter.states.value[state.app.pkg]
        if (st != null && st.phase == Phase.LISTA_PARA_INSTALAR && st.version == info.version) {
            val f = st.filePath?.let { File(it) }
            if (completo(f)) return f
        }
        val f = File(apkDir(context), autoLocalName(state.app.pkg, info.version, info.apkName))
        return if (completo(f)) f else null
    }

    /**
     * Descarga automática en segundo plano: deja el APK listo y avisa
     * «Actualización lista para instalar». Nunca abre el instalador sola:
     * Android exige el toque final del usuario en el instalador del sistema.
     */
    fun startAuto(context: Context, state: AppUiState) {
        val info = (state.release as? ReleaseState.Ok)?.info ?: return
        val current = DownloadCenter.states.value[state.app.pkg]
        // ¿Ya está el archivo de esta versión descargado y listo?
        val ready = readyFile(context, state)
        if (ready != null) {
            if (current == null || current.phase != Phase.LISTA_PARA_INSTALAR || current.version != info.version) {
                DownloadCenter.update(
                    DownloadProgress(
                        pkg = state.app.pkg, appName = state.app.name, version = info.version,
                        percent = 100, downloaded = ready.length(), total = ready.length(),
                        phase = Phase.LISTA_PARA_INSTALAR,
                        filePath = ready.absolutePath
                    )
                )
            }
            return
        }
        if (current != null && current.version == info.version &&
            (current.phase == Phase.EN_COLA || current.phase == Phase.DESCARGANDO ||
                current.phase == Phase.VERIFICADO)
        ) return // ya está en curso
        DownloadCenter.enqueue(
            DownloadRequest(
                pkg = state.app.pkg,
                appName = state.app.name,
                version = info.version,
                url = info.apkUrl,
                fileName = info.apkName,
                auto = true,
                localName = autoLocalName(state.app.pkg, info.version, info.apkName),
                expectedSize = info.apkSize
            )
        )
        DownloadService.start(context)
    }

    fun cancel(context: Context, pkg: String) {
        DownloadCenter.requestCancel(pkg)
        DownloadService.cancel(context, pkg)
    }
}
