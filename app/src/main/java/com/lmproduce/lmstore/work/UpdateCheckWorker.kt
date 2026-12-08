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
import com.lmproduce.lmstore.data.CATALOG
import com.lmproduce.lmstore.data.GITHUB_OWNER
import com.lmproduce.lmstore.data.GitHubApi
import com.lmproduce.lmstore.data.ReleaseState
import com.lmproduce.lmstore.data.SettingsStore
import com.lmproduce.lmstore.data.compareVersions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

/** Chequeo diario real: compara lo instalado con el último Release de GitHub y avisa si hay novedades. */
class UpdateCheckWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val settings = SettingsStore(applicationContext)
        if (!settings.autoCheck) return Result.success()

        val updates = withContext(Dispatchers.IO) {
            CATALOG.mapNotNull { app ->
                val info = (GitHubApi.fetchLatest(GITHUB_OWNER, app.repo) as? ReleaseState.Ok)?.info
                    ?: return@mapNotNull null
                val installed = try {
                    @Suppress("DEPRECATION")
                    applicationContext.packageManager.getPackageInfo(app.pkg, 0).versionName
                } catch (e: PackageManager.NameNotFoundException) { null }
                if (installed != null && compareVersions(info.version, installed) > 0) app.name else null
            }
        }

        if (updates.isNotEmpty() && settings.notifyUpdates) notify(updates)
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
