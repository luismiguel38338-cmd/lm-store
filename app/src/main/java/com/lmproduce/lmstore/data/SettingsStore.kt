package com.lmproduce.lmstore.data

import android.content.Context
import android.content.SharedPreferences

/** Ajustes reales de la tienda, guardados en el teléfono. */
class SettingsStore(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("lmstore_ajustes", Context.MODE_PRIVATE)

    var autoCheck: Boolean
        get() = prefs.getBoolean("auto_check", true)
        set(v) { prefs.edit().putBoolean("auto_check", v).apply() }

    var notifyUpdates: Boolean
        get() = prefs.getBoolean("notificar", true)
        set(v) { prefs.edit().putBoolean("notificar", v).apply() }

    /** Avisar (con sonido) cuando el dueño publique un mensaje nuevo en la tienda. */
    var notifyOwnerMessages: Boolean
        get() = prefs.getBoolean("avisar_mensajes_dueno", true)
        set(v) { prefs.edit().putBoolean("avisar_mensajes_dueno", v).apply() }

    /** Orden del catálogo en Inicio: recientes, nombre o actualizaciones primero. */
    var catalogSort: String
        get() = prefs.getString("orden_catalogo", SORT_RECIENTES) ?: SORT_RECIENTES
        set(v) { prefs.edit().putString("orden_catalogo", v).apply() }

    var wifiOnly: Boolean
        get() = prefs.getBoolean("solo_wifi", false)
        set(v) { prefs.edit().putBoolean("solo_wifi", v).apply() }

    /** Descargar las actualizaciones sola para dejarlas listas (la instalación siempre la confirma el usuario). */
    var autoDownload: Boolean
        get() = prefs.getBoolean("descarga_auto", true)
        set(v) { prefs.edit().putBoolean("descarga_auto", v).apply() }

    companion object {
        const val SORT_RECIENTES = "recientes"
        const val SORT_NOMBRE = "nombre"
        const val SORT_ACTUALIZACIONES = "actualizaciones"
    }
}
