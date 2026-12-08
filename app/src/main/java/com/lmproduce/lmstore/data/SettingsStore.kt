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

    var wifiOnly: Boolean
        get() = prefs.getBoolean("solo_wifi", false)
        set(v) { prefs.edit().putBoolean("solo_wifi", v).apply() }

    /** Descargar las actualizaciones sola para dejarlas listas (la instalación siempre la confirma el usuario). */
    var autoDownload: Boolean
        get() = prefs.getBoolean("descarga_auto", true)
        set(v) { prefs.edit().putBoolean("descarga_auto", v).apply() }
}
