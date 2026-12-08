package com.lmproduce.lmstore.work

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.lmproduce.lmstore.MainActivity
import com.lmproduce.lmstore.R
import com.lmproduce.lmstore.data.AppUiState
import com.lmproduce.lmstore.data.CATALOG
import com.lmproduce.lmstore.data.CatalogChannel
import com.lmproduce.lmstore.data.ReleaseState
import com.lmproduce.lmstore.data.RemoteConfig
import com.lmproduce.lmstore.data.SettingsStore
import com.lmproduce.lmstore.data.compareVersions
import com.lmproduce.lmstore.download.DownloadCenter
import com.lmproduce.lmstore.download.DownloadRequest
import com.lmproduce.lmstore.download.DownloadService
import com.lmproduce.lmstore.download.DownloadStarter
import com.lmproduce.lmstore.download.NetworkUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

/** Chequeo diario real: compara lo instalado con el último Release de GitHub y avisa si hay novedades. */
class UpdateCheckWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val settings = SettingsStore(applicationContext)
        if (!settings.autoCheck) return Result.success()

        // Best effort: refresca el control remoto del dueño (mensaje / forzar)
        // para que la tienda ya lo tenga guardado al abrirla. Nunca falla el trabajo.
        withContext(Dispatchers.IO) {
            try {
                RemoteConfig.fetch(applicationContext)
            } catch (e: Exception) {
                // Sin conexión o JSON inválido: se conserva la copia guardada.
            }
        }

        val updates = withContext(Dispatchers.IO) {
            // Mismo camino que la pantalla principal: canal propio primero
            // (una sola petición) y GitHub solo como respaldo por app.
            val states = CatalogChannel.fetchStates()
            CATALOG.mapNotNull { app ->
                val info = (states[app.repo] as? ReleaseState.Ok)?.info
                    ?: return@mapNotNull null
                val installed = try {
                    @Suppress("DEPRECATION")
                    applicationContext.packageManager.getPackageInfo(app.pkg, 0).versionName
                } catch (e: PackageManager.NameNotFoundException) { null }
                if (installed != null && compareVersions(info.version, installed) > 0) app to info else null
            }
        }
        if (updates.isEmpty()) return Result.success()

        // Descarga automática: deja los APK listos respetando «Solo Wi-Fi».
        // La instalación NUNCA es silenciosa: Android pide el toque final del usuario.
        var autoEnMarcha = false
        if (settings.autoDownload) {
            val bloqueadoPorWifi = settings.wifiOnly && !NetworkUtils.isWifiConnected(applicationContext)
            if (!bloqueadoPorWifi) {
                var algunaEncolada = false
                updates.forEach { (app, info) ->
                    val state = AppUiState(app = app, release = ReleaseState.Ok(info))
                    if (DownloadStarter.readyFile(applicationContext, state) == null) {
                        DownloadCenter.enqueue(
                            DownloadRequest(
                                pkg = app.pkg,
                                appName = app.name,
                                version = info.version,
                                url = info.apkUrl,
                                fileName = info.apkName,
                                auto = true,
                                localName = DownloadStarter.autoLocalName(app.pkg, info.version, info.apkName)
                            )
                        )
                        algunaEncolada = true
                    }
                }
                if (algunaEncolada) {
                    try {
                        DownloadService.start(applicationContext)
                        autoEnMarcha = true
                    } catch (e: Exception) {
                        // Android puede impedir arrancar el servicio con la app cerrada;
                        // en ese caso queda el aviso normal y la descarga se hará al abrir la tienda.
                        autoEnMarcha = false
                    }
                } else {
                    autoEnMarcha = true // todo ya estaba descargado y listo
                }
            }
        }

        // Si la descarga automática no va a avisar por su cuenta, se avisa como siempre.
        if (!autoEnMarcha && settings.notifyUpdates) notify(updates.map { it.first.name })
        return Result.success()
    }

    private fun notify(updates: List<String>) {
        val ctx = applicationContext
        val nm = ctx.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL_ID) == null) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Actualizaciones", NotificationManager.IMPORTANCE_DEFAULT)
            )
        }
        val intent = Intent(ctx, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val pending = PendingIntent.getActivity(
            ctx, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notif = NotificationCompat.Builder(ctx, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Actualizaciones en LM Store")
            .setContentText("Hay novedades: ${updates.joinToString(", ")}")
            .setContentIntent(pending)
            .setAutoCancel(true)
            .build()
        nm.notify(NOTIF_ID, notif)
    }

    companion object {
        private const val CHANNEL_ID = "actualizaciones"
        private const val NOTIF_ID = 2001
        private const val WORK_NAME = "chequeo_diario_lmstore"

        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<UpdateCheckWorker>(1, TimeUnit.DAYS)
                .setConstraints(
                    Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
                )
                .build()
            WorkManager.getInstance(context)
                .enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
        }

        fun cancel(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
        }
    }
}
