package com.lmproduce.lmstore.data

import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.Callable
import java.util.concurrent.Executors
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
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .callTimeout(20, TimeUnit.SECONDS)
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
     * El respaldo se pide EN PARALELO: antes era app por app en fila y, con
     * la red lenta, el catálogo podía tardar minutos en terminar de cargar.
     */
    fun fetchStates(): Map<String, ReleaseState> {
        val fromChannel = fetchAll()
        val out = mutableMapOf<String, ReleaseState>()
        val missing = mutableListOf<String>()
        CATALOG.forEach { app ->
            val state = fromChannel?.get(app.repo)
            if (state != null) out[app.repo] = state else missing.add(app.repo)
        }
        if (missing.isNotEmpty()) out.putAll(fetchFromGitHub(missing))
        return out
    }

    /**
     * Respaldo contra GitHub para varios repos A LA VEZ (máx. 4 en paralelo),
     * con un tope global por repo para que ninguno bloquee a los demás.
     * Llamada bloqueante: invocar desde un hilo de fondo (IO).
     */
    fun fetchFromGitHub(repos: List<String>): Map<String, ReleaseState> {
        if (repos.isEmpty()) return emptyMap()
        val pool = Executors.newFixedThreadPool(minOf(repos.size, 4))
        return try {
            val futures = repos.associateWith { repo ->
                pool.submit(Callable { GitHubApi.fetchLatest(GITHUB_OWNER, repo) })
            }
            futures.mapValues { (_, future) ->
                try {
                    future.get(45, TimeUnit.SECONDS)
                } catch (e: Exception) {
                    ReleaseState.Error("Sin conexión. Revisa tu internet y toca Reintentar.")
                }
            }
        } finally {
            pool.shutdownNow()
        }
    }
}
