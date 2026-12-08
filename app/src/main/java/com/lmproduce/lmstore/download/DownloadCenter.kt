package com.lmproduce.lmstore.download

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.lmproduce.lmstore.data.AppUiState
import com.lmproduce.lmstore.data.ReleaseState
import kotlinx.coroutines.flow.MutableStateFlow
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ConcurrentLinkedQueue

data class DownloadRequest(
    val pkg: String,
    val appName: String,
    val version: String,
    val url: String,
    val fileName: String
)

enum class Phase { EN_COLA, DESCARGANDO, VERIFICADO, COMPLETADO, ERROR, CANCELADO, ESPERANDO_WIFI }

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
                fileName = info.apkName
            )
        )
        DownloadService.start(context)
    }

    fun cancel(context: Context, pkg: String) {
        DownloadCenter.requestCancel(pkg)
        DownloadService.cancel(context, pkg)
    }
}
