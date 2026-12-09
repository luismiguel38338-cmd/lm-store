package com.lmproduce.lmstore.data

import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

/** Datos reales de un Release de GitHub. */
data class ReleaseInfo(
    val version: String,        // tag_name, p. ej. "v1.3.0"
    val releaseName: String,    // name del release (puede ser "")
    val notes: String,          // body
    val publishedAt: String,    // published_at (ISO)
    val apkUrl: String,
    val apkName: String,
    val apkSize: Long,
    val apkDownloads: Int
)

sealed interface ReleaseState {
    /** Todavía no se ha consultado (chequeo automático desactivado). */
    data object Idle : ReleaseState
    data object Loading : ReleaseState
    data class Ok(val info: ReleaseInfo) : ReleaseState
    /** El repositorio aún no tiene ningún Release publicado (HTTP 404). */
    data object NoRelease : ReleaseState
    /** El Release existe pero no adjunta ningún APK. */
    data object NoApk : ReleaseState
    data class Error(val message: String) : ReleaseState
}

/** Consulta la API pública de GitHub. Sin datos inventados: cada fallo se devuelve como estado. */
object GitHubApi {
    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .callTimeout(25, TimeUnit.SECONDS)
        .build()

    fun fetchLatest(owner: String, repo: String): ReleaseState {
        val req = Request.Builder()
            .url("https://api.github.com/repos/$owner/$repo/releases/latest")
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "LM-Store-Android")
            .build()
        // Un reintento automático ante fallos de red (IOException): muchas
        // «sin conexión» son cortes momentáneos de la operadora.
        var lastError: ReleaseState.Error? = null
        for (attempt in 0..1) {
            try {
                return execute(req)
            } catch (e: IOException) {
                lastError = ReleaseState.Error("Sin conexión. Revisa tu internet y toca Reintentar.")
                if (attempt == 0) {
                    try {
                        Thread.sleep(RETRY_DELAY_MS)
                    } catch (ie: InterruptedException) {
                        Thread.currentThread().interrupt()
                        return lastError
                    }
                }
            } catch (e: Exception) {
                return ReleaseState.Error("Sin conexión. Revisa tu internet y toca Reintentar.")
            }
        }
        return lastError ?: ReleaseState.Error("Sin conexión. Revisa tu internet y toca Reintentar.")
    }

    private fun execute(req: Request): ReleaseState {
        client.newCall(req).execute().use { resp ->
            return when {
                resp.code == 404 -> ReleaseState.NoRelease
                !resp.isSuccessful -> ReleaseState.Error("GitHub respondió ${resp.code}. Inténtalo de nuevo.")
                else -> {
                    val body = resp.body?.string() ?: return ReleaseState.Error("Respuesta vacía de GitHub.")
                    parse(JSONObject(body))
                }
            }
        }
    }

    private fun parse(json: JSONObject): ReleaseState {
        val assets = json.optJSONArray("assets")
        if (assets != null) {
            for (i in 0 until assets.length()) {
                val a = assets.optJSONObject(i) ?: continue
                val name = a.optString("name", "")
                if (name.endsWith(".apk", ignoreCase = true)) {
                    return ReleaseState.Ok(
                        ReleaseInfo(
                            version = json.optString("tag_name", ""),
                            releaseName = json.optString("name", ""),
                            notes = json.optString("body", ""),
                            publishedAt = json.optString("published_at", ""),
                            apkUrl = a.optString("browser_download_url", ""),
                            apkName = name,
                            apkSize = a.optLong("size", 0L),
                            apkDownloads = a.optInt("download_count", 0)
                        )
                    )
                }
            }
        }
        return ReleaseState.NoApk
    }

    private const val RETRY_DELAY_MS = 1_500L
}

/** Compara versiones tipo "1.3.0" / "v1.3.0". Devuelve >0 si a>b, 0 si iguales, <0 si a<b. */
fun compareVersions(a: String, b: String): Int {
    fun parts(v: String): List<Int> =
        v.trim().removePrefix("v").removePrefix("V")
            .split(".", "-", "_")
            .map { seg -> seg.takeWhile { it.isDigit() }.toIntOrNull() ?: 0 }
    val pa = parts(a); val pb = parts(b)
    val n = maxOf(pa.size, pb.size)
    for (i in 0 until n) {
        val x = pa.getOrElse(i) { 0 }; val y = pb.getOrElse(i) { 0 }
        if (x != y) return x - y
    }
    return 0
}
