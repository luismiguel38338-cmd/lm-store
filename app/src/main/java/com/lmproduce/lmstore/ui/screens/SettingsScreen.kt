package com.lmproduce.lmstore.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.lmproduce.lmstore.BuildConfig
import com.lmproduce.lmstore.data.SettingsStore
import com.lmproduce.lmstore.install.Installer
import com.lmproduce.lmstore.ui.components.formatSize
import com.lmproduce.lmstore.ui.theme.LmMuted
import com.lmproduce.lmstore.ui.theme.LmRed
import com.lmproduce.lmstore.work.UpdateCheckWorker
import java.io.File

@Composable
fun SettingsScreen(settings: SettingsStore) {
    val context = LocalContext.current
    var autoCheck by remember { mutableStateOf(settings.autoCheck) }
    var autoDownload by remember { mutableStateOf(settings.autoDownload) }
    var notify by remember { mutableStateOf(settings.notifyUpdates) }
    var wifiOnly by remember { mutableStateOf(settings.wifiOnly) }
    var canInstall by remember { mutableStateOf(Installer.canInstallPackages(context)) }
    var cacheMsg by remember { mutableStateOf("") }

    val notifLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* el resultado se refleja en el siguiente uso */ }

    // Al volver de los ajustes del sistema, refrescar el estado del permiso de instalación.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                canInstall = Installer.canInstallPackages(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)
    ) {
        Spacer(Modifier.height(8.dp))
        Text("Ajustes", fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
        Spacer(Modifier.height(16.dp))

        SettingSwitch(
            title = "Buscar actualizaciones automáticamente",
            subtitle = "Al abrir la tienda y una vez al día",
            checked = autoCheck
        ) { checked ->
            autoCheck = checked
            settings.autoCheck = checked
            if (checked) UpdateCheckWorker.schedule(context) else UpdateCheckWorker.cancel(context)
        }

        SettingSwitch(
            title = "Descargar actualizaciones automáticamente",
            subtitle = "Se descargan solas y quedan listas. Android pide tu toque final para instalar",
            checked = autoDownload
        ) { checked ->
            autoDownload = checked
            settings.autoDownload = checked
        }

        SettingSwitch(
            title = "Notificar nuevas versiones",
            subtitle = "Recibe un aviso cuando una app tenga actualización",
            checked = notify
        ) { checked ->
            notify = checked
            settings.notifyUpdates = checked
            if (checked && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            ) {
                notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }

        SettingSwitch(
            title = "Instalar solo con WiFi",
            subtitle = "Las descargas no usarán tus datos móviles",
            checked = wifiOnly
        ) { checked ->
            wifiOnly = checked
            settings.wifiOnly = checked
        }

        Spacer(Modifier.height(10.dp))
        Text("Permiso de instalación", fontSize = 17.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(4.dp))
        Text(
            if (canInstall) "Estado: permitido ✓ — LM Store puede abrir el instalador."
            else "Estado: no permitido — Android exige tu permiso para instalar aplicaciones.",
            color = LmMuted, fontSize = 13.sp
        )
        Spacer(Modifier.height(8.dp))
        OutlinedButton(
            onClick = {
                try { context.startActivity(Installer.installPermissionIntent(context)) } catch (e: Exception) { }
            },
            modifier = Modifier.fillMaxWidth()
        ) { Text("Gestionar permiso") }

        Spacer(Modifier.height(22.dp))
        Text("Tienda", fontSize = 17.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        Text("Fuente oficial: GitHub LM Produce", fontSize = 14.sp)
        Text("Aplicaciones verificadas: 5", fontSize = 14.sp)
        Spacer(Modifier.height(10.dp))
        Button(
            onClick = {
                val dir = context.getExternalFilesDir("apks") ?: File(context.filesDir, "apks")
                var freed = 0L
                dir.listFiles()?.forEach { f -> freed += f.length(); f.delete() }
                cacheMsg = if (freed > 0) "Caché borrada: se liberaron ${formatSize(freed)}."
                else "No había descargas en caché."
            },
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = LmRed)
        ) { Text("Borrar caché de descargas") }
        if (cacheMsg.isNotBlank()) {
            Spacer(Modifier.height(6.dp))
            Text(cacheMsg, color = LmMuted, fontSize = 13.sp)
        }

        Spacer(Modifier.height(22.dp))
        Text("Acerca de", fontSize = 17.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        Text("LM Store · Hecha por LM Produce, República Dominicana", fontSize = 14.sp)
        Text("Versión ${BuildConfig.VERSION_NAME}", color = LmMuted, fontSize = 13.sp)
        Spacer(Modifier.height(28.dp))
    }
}

@Composable
private fun SettingSwitch(
    title: String,
    subtitle: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit
) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 15.sp, fontWeight = FontWeight.Medium)
            Text(subtitle, color = LmMuted, fontSize = 12.sp)
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
