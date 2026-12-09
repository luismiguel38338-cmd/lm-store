package com.lmproduce.lmstore.data

import android.content.Context
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * Control remoto de la tienda, editado por el dueño desde su Master Control.
 * La página de lanzamientos sirve un JSON público con un objeto «tienda»:
 *   "tienda": { "ultimaVersion": "1.2.0", "forzar": true, "mensaje": "…" }
 * Cualquier fallo (sin conexión, JSON inválido, claves ausentes) degrada en
 * silencio a los valores por defecto o a la última copia buena guardada.
 */
data class RemoteTiendaConfig(
    val ultimaVersion: String = "",
    val forzar: Boolean = false,
    val mensaje: String = ""
)

object RemoteConfig {

    const val CONFIG_URL = "https://lanzamientos-lm-produce.vercel.app/config.json"

    private const val PREFS = "control_remoto"
    private const val KEY_TIENDA = "tienda_json"
    private const val KEY_MENSAJE_VISTO = "mensaje_visto"

    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .callTimeout(15, TimeUnit.SECONDS)
        .build()

    /** Última copia buena guardada en el teléfono (o los valores por defecto). */
    fun loadCached(context: Context): RemoteTiendaConfig {
        val raw = try {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_TIENDA, null)
        } catch (e: Exception) {
            null
        } ?: return RemoteTiendaConfig()
        return parse(raw)
    }

    /**
     * Descarga el JSON de la página y devuelve la configuración «tienda».
     * Es una llamada de red bloqueante: invocar desde un hilo de fondo (IO).
     * Nunca lanza excepciones: si algo falla devuelve la copia guardada.
     */
    fun fetch(context: Context): RemoteTiendaConfig {
        val req = Request.Builder()
            .url(CONFIG_URL)
            .header("User-Agent", "LM-Store-Android")
            .build()
        return try {
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return loadCached(context)
                val body = resp.body?.string() ?: return loadCached(context)
                val tienda = JSONObject(body).optJSONObject("tienda")
                    ?: return loadCached(context)
                saveCache(context, tienda.toString())
                parse(tienda.toString())
            }
        } catch (e: Exception) {
            loadCached(context)
        }
    }

    /** Último mensaje del dueño que ya se avisó/mostró como visto ("" si ninguno). */
    fun lastSeenMessage(context: Context): String = try {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_MENSAJE_VISTO, "") ?: ""
    } catch (e: Exception) {
        ""
    }

    /** Marca un mensaje del dueño como visto para no volver a avisarlo. */
    fun markMessageSeen(context: Context, mensaje: String) {
        try {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putString(KEY_MENSAJE_VISTO, mensaje).apply()
        } catch (e: Exception) {
            // Sin caché de «visto» podría repetirse un aviso; no es crítico.
        }
    }

    private fun saveCache(context: Context, tiendaJson: String) {        try {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putString(KEY_TIENDA, tiendaJson).apply()
        } catch (e: Exception) {
            // Si la caché falla, la tienda sigue funcionando con la red.
        }
    }

    /** Parsea el objeto «tienda»; cualquier problema produce los valores por defecto. */
    private fun parse(raw: String): RemoteTiendaConfig = try {
        val o = JSONObject(raw)
        RemoteTiendaConfig(
            ultimaVersion = o.optString("ultimaVersion", "").trim(),
            forzar = o.optBoolean("forzar", false),
            mensaje = o.optString("mensaje", "")
        )
    } catch (e: Exception) {
        RemoteTiendaConfig()
    }
}
