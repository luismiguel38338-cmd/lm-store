package com.lmproduce.lmstore.data

import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * Canal propio del catálogo: la página de lanzamientos del dueño sirve en un
 * solo JSON los datos de Release de TODAS las apps, con caché en el borde:
 *
 *   https://lanzamientos-lm-produce.vercel.app/api/catalogo
 *
 *   { "generado": "…", "apps": { "repo": { "version": "v1.0.0", "nombre": "…",
 *     "notas": "…", "fecha": "…",
 *     "apk": { "nombre": "…", "url": "…", "tamano": 123, "descargas": 0 } } | null } }
 *
 * Es la fuente principal porque api.github.com limita las consultas sin
 * autenticar por IP (60/hora) y la IP de la operadora suele ser compartida:
 * con el canal, una sola petición trae todo y GitHub queda solo de respaldo.
 */
object CatalogChannel {

    const val CHANNEL_URL = "https://lanzamientos-lm-produce.vercel.app/api/catalogo"

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .build()

    /**
     * Descarga el canal y devuelve repo → estado para las apps que traiga.
     * Devuelve null si el canal entero falló (red, HTTP, JSON sin «apps»):
     * en ese caso el llamador debe usar GitHub para todo, como antes.
     * Las entradas null o malformadas se omiten por repo (respaldo individual).
     * Llamada de red bloqueante: invocar desde un hilo de fondo (IO).
     */
    fun fetchAll(): Map<String, ReleaseState>? {
        val req = Request.Builder()
            .url(CHANNEL_URL)
            .header("User-Agent", "LM-Store-Android")
            .build()
        return try {
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val body = resp.body?.string() ?: return null
                val apps = JSONObject(body).optJSONObject("apps") ?: return null
                val out = mutableMapOf<String, ReleaseState>()
                val keys = apps.keys()
                while (keys.hasNext()) {
                    val repo = keys.next()
                    val state = try {
                        parseEntry(apps.opt(repo))
                    } catch (e: Exception) {
                        null
                    }
                    if (state != null) out[repo] = state
                }
                out
            }
        } catch (e: Exception) {
            null
        }
    }

    /**
     * Una entrada del canal → el mismo ReleaseState que produce GitHubApi:
     * con APK es Ok; sin APK es NoApk (igual que un Release de GitHub sin APK);
     * null o malformada devuelve null para que ese repo use el respaldo.
     */
    private fun parseEntry(raw: Any?): ReleaseState? {
        val entry = raw as? JSONObject ?: return null
        return when (val apkRaw = entry.opt("apk")) {
            null, JSONObject.NULL -> ReleaseState.NoApk
            is JSONObject -> ReleaseState.Ok(
                ReleaseInfo(
                    version = entry.optString("version", ""),
                    releaseName = entry.optString("nombre", ""),
                    notes = entry.optString("notas", ""),
                    publishedAt = entry.optString("fecha", ""),
                    apkUrl = apkRaw.optString("url", ""),
                    apkName = apkRaw.optString("nombre", ""),
                    apkSize = apkRaw.optLong("tamano", 0L),
                    apkDownloads = apkRaw.optInt("descargas", 0)
                )
            )
            else -> null
        }
    }

    /**
     * Camino compartido por la pantalla principal y el chequeo diario:
     * primero el canal (una sola petición para todo el catálogo) y, por cada
     * app que el canal no traiga, el respaldo de siempre contra GitHub.
     * Si el canal entero falla, todo sale de GitHub, como antes del canal.
     */
    fun fetchStates(): Map<String, ReleaseState> {
        val fromChannel = fetchAll()
        val out = mutableMapOf<String, ReleaseState>()
        CATALOG.forEach { app ->
            val state = fromChannel?.get(app.repo)
                ?: GitHubApi.fetchLatest(GITHUB_OWNER, app.repo)
            out[app.repo] = state
        }
        return out
    }
}
