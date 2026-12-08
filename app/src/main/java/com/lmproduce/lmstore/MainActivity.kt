package com.lmproduce.lmstore

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.lmproduce.lmstore.data.SettingsStore
import com.lmproduce.lmstore.ui.LmStoreApp
import com.lmproduce.lmstore.ui.theme.LMStoreTheme
import com.lmproduce.lmstore.work.UpdateCheckWorker

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Chequeo diario en segundo plano si el ajuste está activo.
        if (SettingsStore(this).autoCheck) {
            UpdateCheckWorker.schedule(this)
        }
        setContent {
            LMStoreTheme {
                LmStoreApp()
            }
        }
    }
}
