package com.lmproduce.lmstore.data

import android.content.Context
import org.json.JSONObject

/**
 * Caché local del último catálogo obtenido de GitHub.
 * Se guarda como JSON en SharedPreferences privadas para poder mostrar la
 * tienda al instante al abrirla y también cuando no hay conexión.
 */
class CatalogCache(context: Context) {

    private val prefs = context.getSharedPreferences("catalogo_cache", Context.MODE_PRIVATE)

    /** Devuelve repo → ReleaseInfo del último catálogo bueno, o mapa vacío si no hay caché. */
    fun load(): Map<String, ReleaseInfo> {
        val raw = prefs.getString(KEY, null) ?: return emptyMap()
        return try {
            val root = JSONObject(raw)
            val out = mutableMapOf<String, ReleaseInfo>()
            val keys = root.keys()
            while (keys.hasNext()) {
                val repo = keys.next()
                val o = root.optJSONObject(repo) ?: continue
                out[repo] = ReleaseInfo(
                    version = o.optString("version", ""),
                    releaseName = o.optString("releaseName", ""),
                    notes = o.optString("notes", ""),
                    publishedAt = o.optString("publishedAt", ""),
                    apkUrl = o.optString("apkUrl", ""),
                    apkName = o.optString("apkName", ""),
                    apkSize = o.optLong("apkSize", 0L),
                    apkDownloads = o.optInt("apkDownloads", 0)
                )
            }
            out
        } catch (e: Exception) {
            emptyMap()
        }
    }

    /** Guarda el catálogo bueno más reciente (solo apps con Release y APK). */
    fun save(infos: Map<String, ReleaseInfo>) {
        try {
            val root = JSONObject()
            infos.forEach { (repo, info) ->
                root.put(
                    repo,
                    JSONObject().apply {
                        put("version", info.version)
                        put("releaseName", info.releaseName)
                        put("notes", info.notes)
                        put("publishedAt", info.publishedAt)
                        put("apkUrl", info.apkUrl)
                        put("apkName", info.apkName)
                        put("apkSize", info.apkSize)
                        put("apkDownloads", info.apkDownloads)
                    }
                )
            }
            prefs.edit()
                .putString(KEY, root.toString())
                .putLong(KEY_TIME, System.currentTimeMillis())
                .apply()
        } catch (e: Exception) {
            // Si la caché falla, la tienda sigue funcionando con la red.
        }
    }

    /**
     * Cuándo se guardó la caché actual (epoch ms), o 0 si nunca se guardó.
     * Las cachés de versiones anteriores no traen la marca y cuentan como viejas.
     */
    fun savedAt(): Long = try {
        prefs.getLong(KEY_TIME, 0L)
    } catch (e: Exception) {
        0L
    }

    private companion object {
        const val KEY = "catalogo_json"
        const val KEY_TIME = "catalogo_guardado_en"
    }
}
