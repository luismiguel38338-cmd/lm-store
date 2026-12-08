package com.lmproduce.lmstore.download

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.lmproduce.lmstore.R
import com.lmproduce.lmstore.data.SettingsStore
import com.lmproduce.lmstore.install.Installer
import com.lmproduce.lmstore.work.Notifier
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

/**
 * Servicio en primer plano que descarga los APK uno a uno (cola),
 * con progreso real, cancelación real y apertura del instalador al terminar.
 */
class DownloadService : Service() {

    companion object {
        private const val CHANNEL_ID = "descargas"
        private const val NOTIF_ID = 1001
        private const val ACTION_START = "com.lmproduce.lmstore.DESCARGAR"
        private const val ACTION_CANCEL = "com.lmproduce.lmstore.CANCELAR"
        private const val EXTRA_PKG = "pkg"

        fun start(context: Context) {
            val intent = Intent(context, DownloadService::class.java).setAction(ACTION_START)
            ContextCompat.startForegroundService(context, intent)
        }

        fun cancel(context: Context, pkg: String) {
            val intent = Intent(context, DownloadService::class.java)
                .setAction(ACTION_CANCEL)
                .putExtra(EXTRA_PKG, pkg)
            context.startService(intent)
        }
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    @Volatile private var workerRunning = false
    @Volatile private var currentCall: Call? = null
    @Volatile private var currentPkg: String? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_CANCEL -> {
                val pkg = intent.getStringExtra(EXTRA_PKG)
                if (pkg != null) {
                    DownloadCenter.requestCancel(pkg)
                    if (pkg == currentPkg) currentCall?.cancel()
                    val st = DownloadCenter.states.value[pkg]
                    if (st != null && st.phase == Phase.EN_COLA) {
                        DownloadCenter.update(st.copy(phase = Phase.CANCELADO))
                    }
                }
            }
            else -> ensureWorker()
        }
        return START_STICKY
    }

    private fun ensureWorker() {
        if (workerRunning) return
        workerRunning = true
        thread(name = "lmstore-descargas") {
            try {
                while (true) {
                    val req = DownloadCenter.queue.poll() ?: break
                    process(req)
                }
            } finally {
                workerRunning = false
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }
    }

    private fun apkDir(): File {
        val base = getExternalFilesDir("apks") ?: File(filesDir, "apks")
        if (!base.exists()) base.mkdirs()
        return base
    }

    private fun process(req: DownloadRequest) {
        var progress = DownloadProgress(
            pkg = req.pkg, appName = req.appName, version = req.version, phase = Phase.DESCARGANDO
        )
        DownloadCenter.update(progress)

        // Ajuste «Solo WiFi»: si está activo y no hay WiFi, no se descarga con datos móviles.
        if (SettingsStore(this).wifiOnly && !NetworkUtils.isWifiConnected(this)) {
            progress = progress.copy(
                phase = Phase.ESPERANDO_WIFI,
                error = "«Instalar solo con WiFi» está activado y no hay WiFi. Conéctate a una red WiFi y reintenta."
            )
            DownloadCenter.update(progress)
            return
        }

        val file = File(apkDir(), req.localName)
        if (file.exists()) file.delete()

        // Icono grande de las notificaciones: el de la app que se está bajando.
        val iconBmp = AppIconProvider.bitmapFor(this, req.pkg, req.appName)

        startForegroundWith(progress.percent, req.appName, indeterminate = true, icon = iconBmp)

        val request = Request.Builder().url(req.url).header("User-Agent", "LM-Store-Android").build()
        val call = client.newCall(request)
        currentCall = call
        currentPkg = req.pkg

        try {
            call.execute().use { resp ->
                if (!resp.isSuccessful) throw Exception("GitHub respondió ${resp.code} al descargar.")
                val body = resp.body ?: throw Exception("Descarga vacía.")
                val total = body.contentLength()
                progress = progress.copy(total = if (total > 0) total else 0)
                val input = body.byteStream()
                FileOutputStream(file).use { out ->
                    val buffer = ByteArray(64 * 1024)
                    var downloaded = 0L
                    var lastBytes = 0L
                    var lastTime = System.currentTimeMillis()
                    var lastUi = 0L
                    while (true) {
                        if (DownloadCenter.isCancelRequested(req.pkg)) {
                            call.cancel()
                            throw CancelledException()
                        }
                        val read = input.read(buffer)
                        if (read == -1) break
                        out.write(buffer, 0, read)
                        downloaded += read
                        val now = System.currentTimeMillis()
                        if (now - lastUi >= 250) {
                            val elapsed = (now - lastTime).coerceAtLeast(1)
                            val speed = (downloaded - lastBytes) * 1000 / elapsed
                            if (now - lastTime >= 1000) { lastBytes = downloaded; lastTime = now }
                            val pct = if (total > 0) (downloaded * 100 / total).toInt() else 0
                            progress = progress.copy(
                                percent = pct, downloaded = downloaded,
                                total = if (total > 0) total else downloaded,
                                bytesPerSec = speed, phase = Phase.DESCARGANDO
                            )
                            DownloadCenter.update(progress)
                            startForegroundWith(pct, req.appName, indeterminate = total <= 0, icon = iconBmp)
                            lastUi = now
                        }
                    }
                }
                // Verificación: el tamaño descargado debe coincidir con el anunciado.
                if (total > 0 && file.length() != total) {
                    throw Exception("La descarga quedó incompleta (${file.length()} de $total bytes).")
                }
                // Verificación de integridad contra el tamaño oficial del catálogo:
                // si no coincide, el archivo no es de fiar y se descarta (el catch
                // lo borra y deja el estado en ERROR con su botón de reintento).
                if (req.expectedSize > 0 && file.length() != req.expectedSize) {
                    throw Exception(
                        "El archivo descargado no coincide con el tamaño oficial de la aplicación " +
                            "(${file.length()} de ${req.expectedSize} bytes). Se borró por seguridad; toca Reintentar."
                    )
                }
                progress = progress.copy(
                    percent = 100, downloaded = file.length(),
                    total = if (total > 0) total else file.length(),
                    phase = Phase.VERIFICADO, filePath = file.absolutePath
                )
                DownloadCenter.update(progress)
                if (req.auto) {
                    // Descarga automática: queda LISTA y se avisa. NUNCA se abre el
                    // instalador sola: Android exige el toque final del usuario.
                    progress = progress.copy(phase = Phase.LISTA_PARA_INSTALAR)
                    DownloadCenter.update(progress)
                    notifyReady(req, file)
                } else {
                    notifyFinished(req, file)
                    // Abrir el instalador del sistema (si el permiso está concedido).
                    if (Installer.canInstallPackages(this)) {
                        try { startActivity(Installer.installIntent(this, file)) } catch (e: Exception) { /* queda la notificación */ }
                    }
                    progress = progress.copy(phase = Phase.COMPLETADO)
                    DownloadCenter.update(progress)
                }
            }
        } catch (e: CancelledException) {
            if (file.exists()) file.delete()
            DownloadCenter.update(progress.copy(phase = Phase.CANCELADO, error = null))
            cancelNotification()
        } catch (e: Exception) {
            if (DownloadCenter.isCancelRequested(req.pkg)) {
                if (file.exists()) file.delete()
                DownloadCenter.update(progress.copy(phase = Phase.CANCELADO, error = null))
                cancelNotification()
            } else {
                if (file.exists()) file.delete()
                DownloadCenter.update(
                    progress.copy(
                        phase = Phase.ERROR,
                        error = e.message ?: "La descarga falló. Inténtalo de nuevo."
                    )
                )
                notifyError(req)
            }
        } finally {
            currentCall = null
            currentPkg = null
            DownloadCenter.clearCancel(req.pkg)
        }
    }

    private class CancelledException : Exception()

    // ---------- notificaciones ----------

    private fun ensureChannel() {
        val nm = getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL_ID) == null) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Descargas", NotificationManager.IMPORTANCE_LOW)
            )
        }
    }

    private fun startForegroundWith(percent: Int, appName: String, indeterminate: Boolean, icon: Bitmap? = null) {
        ensureChannel()
        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("LM Store")
            .setContentText("Descargando $appName… $percent %")
            .setProgress(100, percent, indeterminate)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
        if (icon != null) builder.setLargeIcon(icon)
        val notif = builder.build()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIF_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            startForeground(NOTIF_ID, notif)
        }
    }

    private fun notifyFinished(req: DownloadRequest, file: File) {
        ensureChannel()
        val installIntent = Installer.installIntent(this, file)
        val pending = PendingIntent.getActivity(
            this, req.pkg.hashCode(), installIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("${req.appName} descargada")
            .setContentText("Toca para instalar la versión ${req.version}.")
            .setContentIntent(pending)
            .setAutoCancel(true)
        AppIconProvider.bitmapFor(this, req.pkg, req.appName)?.let { builder.setLargeIcon(it) }
        val notif: Notification = builder.build()
        getSystemService(NotificationManager::class.java).notify(NOTIF_ID + 1, notif)
    }

    /** Aviso de descarga automática terminada: el APK quedó listo; instalarlo es toque del usuario. */
    private fun notifyReady(req: DownloadRequest, file: File) {
        // Es una novedad: se avisa con sonido por el canal de novedades,
        // solo si el usuario mantiene activadas las notificaciones de novedades.
        if (!SettingsStore(this).notifyUpdates) return
        Notifier.ensureChannel(this)
        val installIntent = Installer.installIntent(this, file)
        val pending = PendingIntent.getActivity(
            this, req.pkg.hashCode(), installIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val builder = NotificationCompat.Builder(this, Notifier.CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Actualización lista para instalar")
            .setContentText("${req.appName} ${req.version} ya se descargó. Toca para instalar.")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(pending)
            .setAutoCancel(true)
        AppIconProvider.bitmapFor(this, req.pkg, req.appName)?.let { builder.setLargeIcon(it) }
        val notif: Notification = builder.build()
        getSystemService(NotificationManager::class.java)
            .notify(NOTIF_ID + 10 + (req.pkg.hashCode() and 0xFF), notif)
    }

    private fun notifyError(req: DownloadRequest) {
        ensureChannel()
        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Descarga fallida")
            .setContentText("No se pudo descargar ${req.appName}. Abre LM Store para reintentar.")
            .setAutoCancel(true)
        AppIconProvider.bitmapFor(this, req.pkg, req.appName)?.let { builder.setLargeIcon(it) }
        val notif: Notification = builder.build()
        getSystemService(NotificationManager::class.java).notify(NOTIF_ID + 2, notif)
    }

    private fun cancelNotification() {
        getSystemService(NotificationManager::class.java).cancel(NOTIF_ID)
    }
}
