package com.lmproduce.lmstore.ui.screens

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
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

/** ¿Tiene la app permiso para mostrar notificaciones? (Antes de Android 13 no hace falta pedirlo.) */
private fun notificationsGranted(context: Context): Boolean =
    Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
        ContextCompat.checkSelfPermission(
            context, Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED

/** Pantalla del sistema con los ajustes de notificaciones de esta app. */
private fun notificationSettingsIntent(context: Context): Intent =
    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
        .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

@Composable
fun SettingsScreen(
    settings: SettingsStore,
    checkResult: String = "",
    checking: Boolean = false,
    onCheckNow: () -> Unit = {}
) {
    val context = LocalContext.current
    var autoCheck by remember { mutableStateOf(settings.autoCheck) }
    var autoDownload by remember { mutableStateOf(settings.autoDownload) }
    var notify by remember { mutableStateOf(settings.notifyUpdates) }
    var notifyOwner by remember { mutableStateOf(settings.notifyOwnerMessages) }
    var wifiOnly by remember { mutableStateOf(settings.wifiOnly) }
    var sort by remember { mutableStateOf(settings.catalogSort) }
    var canInstall by remember { mutableStateOf(Installer.canInstallPackages(context)) }
    var notifGranted by remember { mutableStateOf(notificationsGranted(context)) }
    var cacheMsg by remember { mutableStateOf("") }

    val notifLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { notifGranted = notificationsGranted(context) }

    // Desde la fila de Permisos: si el sistema ya no muestra el diálogo de
    // permiso (fue denegado antes), se lleva al usuario a los ajustes de la app.
    val permRowLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        notifGranted = notificationsGranted(context)
        if (!granted) {
            try { context.startActivity(notificationSettingsIntent(context)) } catch (e: Exception) { }
        }
    }

    fun requestNotifPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !notifGranted) {
            notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    // Al volver de los ajustes del sistema, refrescar el estado de los permisos.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                canInstall = Installer.canInstallPackages(context)
                notifGranted = notificationsGranted(context)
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
            title = "Instalar solo con WiFi",
            subtitle = "Las descargas no usarán tus datos móviles",
            checked = wifiOnly
        ) { checked ->
            wifiOnly = checked
            settings.wifiOnly = checked
        }

        Spacer(Modifier.height(14.dp))
        Text("Notificaciones", fontSize = 17.sp, fontWeight = FontWeight.Bold)

        SettingSwitch(
            title = "Notificaciones de novedades",
            subtitle = "Avisos con sonido de actualizaciones y novedades de LM Produce",
            checked = notify
        ) { checked ->
            notify = checked
            settings.notifyUpdates = checked
            if (checked) requestNotifPermission()
        }

        SettingSwitch(
            title = "Avisar mensajes del dueño",
            subtitle = "Te avisa con sonido cuando LM Produce publique un mensaje en la tienda",
            checked = notifyOwner
        ) { checked ->
            notifyOwner = checked
            settings.notifyOwnerMessages = checked
            if (checked) requestNotifPermission()
        }

        Spacer(Modifier.height(14.dp))
        Text("Catálogo", fontSize = 17.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        Text("Orden del catálogo", fontSize = 15.sp, fontWeight = FontWeight.Medium)
        Text("Cómo se ordenan las aplicaciones en Inicio", color = LmMuted, fontSize = 12.sp)
        Spacer(Modifier.height(8.dp))
        val sortOptions = listOf(
            SettingsStore.SORT_RECIENTES to "Recientes",
            SettingsStore.SORT_NOMBRE to "Nombre A–Z",
            SettingsStore.SORT_ACTUALIZACIONES to "Actualizaciones primero"
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(sortOptions) { (key, label) ->
                FilterChip(
                    selected = sort == key,
                    onClick = { sort = key; settings.catalogSort = key },
                    label = { Text(label) }
                )
            }
        }

        Spacer(Modifier.height(14.dp))
        Text("Permisos", fontSize = 17.sp, fontWeight = FontWeight.Bold)
        Text(
            "Los permisos que LM Store usa y su estado real en tu teléfono.",
            color = LmMuted, fontSize = 12.sp
        )

        PermissionRow(
            title = "Instalar aplicaciones",
            subtitle = "Permite que LM Store abra el instalador de Android",
            granted = canInstall,
            buttonText = "Gestionar"
        ) {
            try { context.startActivity(Installer.installPermissionIntent(context)) } catch (e: Exception) { }
        }

        PermissionRow(
            title = "Notificaciones",
            subtitle = "Avisos con sonido de actualizaciones y novedades",
            granted = notifGranted,
            buttonText = if (notifGranted) "Ajustes" else "Permitir"
        ) {
            if (notifGranted) {
                try { context.startActivity(notificationSettingsIntent(context)) } catch (e: Exception) { }
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                permRowLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                try { context.startActivity(notificationSettingsIntent(context)) } catch (e: Exception) { }
            }
        }

        PermissionRow(
            title = "Internet y red",
            subtitle = "Consultar el catálogo y descargar aplicaciones",
            granted = true,
            buttonText = null
        ) { }

        Spacer(Modifier.height(22.dp))
        Text("Tienda", fontSize = 17.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        Text("Fuente oficial: página de LM Produce y GitHub", fontSize = 14.sp)
        Text("Aplicaciones verificadas: 5", fontSize = 14.sp)
        Spacer(Modifier.height(10.dp))
        Button(
            onClick = onCheckNow,
            enabled = !checking,
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = LmRed)
        ) { Text(if (checking) "Comprobando…" else "Buscar actualizaciones ahora") }
        if (checkResult.isNotBlank()) {
            Spacer(Modifier.height(6.dp))
            Text(checkResult, color = LmMuted, fontSize = 13.sp)
        }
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

@Composable
private fun PermissionRow(
    title: String,
    subtitle: String,
    granted: Boolean,
    buttonText: String?,
    onButton: () -> Unit
) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 15.sp, fontWeight = FontWeight.Medium)
            Text(subtitle, color = LmMuted, fontSize = 12.sp)
            Text(
                if (granted) "Permitido ✓" else "Sin conceder",
                color = if (granted) LmMuted else LmRed, fontSize = 12.sp
            )
        }
        if (buttonText != null) {
            Spacer(Modifier.width(10.dp))
            OutlinedButton(onClick = onButton) { Text(buttonText) }
        }
    }
}
