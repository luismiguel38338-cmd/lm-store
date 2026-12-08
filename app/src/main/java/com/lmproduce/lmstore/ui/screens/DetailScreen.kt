package com.lmproduce.lmstore.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lmproduce.lmstore.data.AppUiState
import com.lmproduce.lmstore.data.ReleaseState
import com.lmproduce.lmstore.install.Installer
import com.lmproduce.lmstore.ui.components.AppIconBox
import com.lmproduce.lmstore.ui.components.StateButton
import com.lmproduce.lmstore.ui.components.formatDate
import com.lmproduce.lmstore.ui.components.formatSize
import com.lmproduce.lmstore.ui.theme.LmMuted
import com.lmproduce.lmstore.ui.theme.LmRed

@Composable
fun DetailScreen(
    state: AppUiState,
    onBack: () -> Unit,
    onInstall: (AppUiState) -> Unit,
    onOpenApp: (AppUiState) -> Unit,
    onRetry: () -> Unit
) {
    val context = LocalContext.current
    val info = (state.release as? ReleaseState.Ok)?.info

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)
    ) {
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Atrás")
            }
            Text("Detalle", fontSize = 20.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            AppIconBox(state.app, size = 72)
            Spacer(Modifier.width(14.dp))
            Column {
                Text(state.app.name, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                Text("LM Produce · ${state.app.category}", color = LmMuted, fontSize = 14.sp)
                Text(
                    when {
                        info != null -> "${info.version} · ${formatSize(info.apkSize)}"
                        state.release is ReleaseState.Idle -> "Sin comprobar"
                        state.release is ReleaseState.Error -> "Sin conexión"
                        state.release is ReleaseState.NoRelease -> "Aún sin versión publicada"
                        else -> "Consultando…"
                    },
                    color = LmMuted, fontSize = 13.sp
                )
            }
        }
        Spacer(Modifier.height(18.dp))
        StateButton(state, onInstall, onOpenApp, onRetry, big = true)

        if (state.installedVersion != null) {
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (Installer.launchIntent(context, state.app.pkg) != null) {
                    Button(
                        onClick = { onOpenApp(state) },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = LmRed)
                    ) { Text("ABRIR") }
                }
                OutlinedButton(
                    onClick = {
                        try { context.startActivity(Installer.uninstallIntent(state.app.pkg)) } catch (e: Exception) { }
                    },
                    modifier = Modifier.weight(1f)
                ) { Text("Desinstalar") }
            }
            Text(
                "Instalada: versión ${state.installedVersion}",
                color = LmMuted, fontSize = 13.sp,
                modifier = Modifier.padding(top = 8.dp)
            )
        }

        Spacer(Modifier.height(22.dp))
        Text("Acerca de", fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        Text(state.app.description, fontSize = 14.sp)

        Spacer(Modifier.height(22.dp))
        Text("Novedades", fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        Text(
            when {
                info != null && info.notes.isNotBlank() -> info.notes
                info != null -> "Sin notas en este Release."
                state.release is ReleaseState.NoRelease -> "Esta aplicación aún no tiene una versión publicada en GitHub."
                state.release is ReleaseState.NoApk -> "El último Release no incluye un archivo APK."
                state.release is ReleaseState.Idle -> "Todavía no se ha comprobado. Vuelve a Inicio y toca el botón de actualizar (↻)."
                state.release is ReleaseState.Error -> "Sin conexión. No se pudieron cargar las novedades."
                else -> "Consultando GitHub…"
            },
            fontSize = 14.sp, color = LmMuted
        )

        if (info != null) {
            Spacer(Modifier.height(22.dp))
            Text("Datos de la versión", fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            DataRow("Versión", info.version)
            DataRow("Tamaño del APK", formatSize(info.apkSize))
            DataRow("Publicada", formatDate(info.publishedAt))
            DataRow("Descargas del APK", info.apkDownloads.toString())
            DataRow("Archivo", info.apkName)
        }
        Spacer(Modifier.height(28.dp))
    }
}

@Composable
private fun DataRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Text(label, color = LmMuted, fontSize = 14.sp, modifier = Modifier.weight(1f))
        Text(value, fontSize = 14.sp, fontWeight = FontWeight.Medium)
    }
}
