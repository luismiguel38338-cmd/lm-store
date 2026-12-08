package com.lmproduce.lmstore.work

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager
import androidx.core.app.NotificationCompat
import com.lmproduce.lmstore.MainActivity
import com.lmproduce.lmstore.R
import com.lmproduce.lmstore.data.RemoteConfig
import com.lmproduce.lmstore.data.RemoteTiendaConfig
import com.lmproduce.lmstore.data.SettingsStore

/**
 * Avisos de novedades de LM Store: actualizaciones y mensajes del dueño.
 * Todos suenan por el canal «novedades_v3» (importancia alta, sonido de
 * notificación por defecto del teléfono y vibración).
 */
object Notifier {

    const val CHANNEL_ID = "novedades_v3"
    private const val UPDATES_NOTIF_ID = 2001
    private const val OWNER_NOTIF_ID = 2002

    /** Crea el canal con sonido si aún no existe (idempotente). */
    fun ensureChannel(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            CHANNEL_ID, "Novedades", NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Actualizaciones de apps, mensajes del dueño y novedades de LM Produce"
            setSound(
                RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION),
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            enableVibration(true)
        }
        nm.createNotificationChannel(channel)
    }

    private fun openAppIntent(context: Context): PendingIntent {
        val intent = Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        return PendingIntent.getActivity(
            context, 0, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    /** Aviso sonoro de que hay aplicaciones con actualización disponible. */
    fun notifyUpdates(context: Context, appNames: List<String>) {
        if (appNames.isEmpty()) return
        ensureChannel(context)
        val notif = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Actualizaciones en LM Store")
            .setContentText("Hay novedades: ${appNames.joinToString(", ")}")
            .setStyle(NotificationCompat.BigTextStyle().bigText("Hay novedades: ${appNames.joinToString(", ")}"))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(openAppIntent(context))
            .setAutoCancel(true)
            .build()
        context.getSystemService(NotificationManager::class.java).notify(UPDATES_NOTIF_ID, notif)
    }

    /** Aviso sonoro de un mensaje nuevo del dueño publicado desde su panel. */
    fun notifyOwnerMessage(context: Context, mensaje: String) {
        ensureChannel(context)
        val notif = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("📣 LM Produce")
            .setContentText(mensaje)
            .setStyle(NotificationCompat.BigTextStyle().bigText(mensaje))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(openAppIntent(context))
            .setAutoCancel(true)
            .build()
        context.getSystemService(NotificationManager::class.java).notify(OWNER_NOTIF_ID, notif)
    }

    /**
     * Compara el mensaje del dueño recién consultado con el último visto:
     * si es nuevo y no está vacío, avisa una sola vez (si los avisos están
     * activados) y lo marca como visto para no repetirlo jamás.
     */
    fun checkOwnerMessageNews(context: Context, config: RemoteTiendaConfig) {
        val mensaje = config.mensaje.trim()
        if (mensaje.isBlank()) {
            // Sin mensaje: se limpia el «visto» para que, si el dueño vuelve a
            // publicar el mismo texto más adelante, cuente como novedad.
            if (RemoteConfig.lastSeenMessage(context).isNotEmpty()) {
                RemoteConfig.markMessageSeen(context, "")
            }
            return
        }
        if (mensaje == RemoteConfig.lastSeenMessage(context)) return
        val settings = SettingsStore(context)
        if (settings.notifyUpdates && settings.notifyOwnerMessages) {
            notifyOwnerMessage(context, mensaje)
        }
        RemoteConfig.markMessageSeen(context, mensaje)
    }
}
