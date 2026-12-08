package com.lmproduce.lmstore.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.lmproduce.lmstore.data.AppUiState
import com.lmproduce.lmstore.data.ReleaseState
import com.lmproduce.lmstore.install.Installer
import com.lmproduce.lmstore.ui.components.AppIconBox
import com.lmproduce.lmstore.ui.components.StateButton
import com.lmproduce.lmstore.ui.components.formatDate
import com.lmproduce.lmstore.ui.components.formatSize
import com.lmproduce.lmstore.ui.theme.LmCard
import com.lmproduce.lmstore.ui.theme.LmMuted
import com.lmproduce.lmstore.ui.theme.LmRed
import java.text.SimpleDateFormat
import java.util.Locale

/** Ficha de aplicación estilo Play Store: perfil, estadísticas reales, capturas y descripción larga. */
@Composable
fun DetailScreen(
    state: AppUiState,
    onBack: () -> Unit,
    onInstall: (AppUiState) -> Unit,
    onOpenApp: (AppUiState) -> Unit,
    onRetry: () -> Unit,
    readyFilePath: String? = null,
    onInstallFile: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val info = (state.release as? ReleaseState.Ok)?.info
    var ampliar by remember { mutableStateOf<Int?>(null) }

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

        /* ---------- cabecera del perfil ---------- */
        Row(verticalAlignment = Alignment.CenterVertically) {
            AppIconBox(state, size = 76)
            Spacer(Modifier.width(14.dp))
            Column {
                Text(state.app.name, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                Text("LM Produce", color = LmRed, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Text(state.app.category, color = LmMuted, fontSize = 13.sp)
            }
        }
        Spacer(Modifier.height(18.dp))

        /* ---------- botón de estado (o instalar lo ya descargado) ---------- */
        if (readyFilePath != null && state.action == AppUiState.Action.ACTUALIZAR) {
            Button(
                onClick = { onInstallFile(readyFilePath) },
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = LmRed)
            ) { Text("INSTALAR ACTUALIZACIÓN (ya descargada)", fontWeight = FontWeight.Bold) }
            Text(
                "La actualización ya se descargó sola. Android te pedirá el toque final para instalar.",
                color = LmMuted, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp)
            )
        } else {
            StateButton(state, onInstall, onOpenApp, onRetry, big = true)
        }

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

        /* ---------- fila de estadísticas (solo datos reales) ---------- */
        Spacer(Modifier.height(20.dp))
        Row(
            modifier = Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(LmCard)
                .padding(vertical = 12.dp, horizontal = 6.dp)
        ) {
            StatItem("Versión", info?.version ?: state.installedVersion ?: "—", Modifier.weight(1f))
            StatItem("Tamaño", info?.let { formatSize(it.apkSize) } ?: "—", Modifier.weight(1f))
            StatItem("Actualizada", info?.let { formatDateShort(it.publishedAt) } ?: "—", Modifier.weight(1f))
            StatItem("Descargas", info?.apkDownloads?.toString() ?: "—", Modifier.weight(1f))
        }

        /* ---------- capturas ---------- */
        if (state.app.screenshots.isNotEmpty()) {
            Spacer(Modifier.height(22.dp))
            Text("Capturas", fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(10.dp))
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(end = 4.dp)
            ) {
                items(state.app.screenshots) { resId ->
                    val painter = painterResource(resId)
                    val ratio = if (painter.intrinsicSize.height > 0f) {
                        painter.intrinsicSize.width / painter.intrinsicSize.height
                    } else {
                        9f / 16f
                    }
                    Image(
                        painter = painter,
                        contentDescription = "Captura de ${state.app.name}",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .height(250.dp)
                            .aspectRatio(ratio)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFF101114))
                            .clickable { ampliar = resId }
                    )
                }
            }
            Text(
                "Toca una captura para verla grande.",
                color = LmMuted, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp)
            )
        }

        /* ---------- acerca de ---------- */
        Spacer(Modifier.height(22.dp))
        Text("Acerca de esta aplicación", fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        Text(
            state.app.longDescription.ifBlank { state.app.description },
            fontSize = 14.sp
        )

        /* ---------- novedades ---------- */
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

        /* ---------- datos de la versión ---------- */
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

    /* ---------- captura ampliada ---------- */
    if (ampliar != null) {
        Dialog(onDismissRequest = { ampliar = null }) {
            Box(
                modifier = Modifier.fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color.Black)
                    .clickable { ampliar = null }
                    .padding(8.dp),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    painter = painterResource(ampliar!!),
                    contentDescription = "Captura ampliada de ${state.app.name}",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun StatItem(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            value, fontSize = 14.sp, fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center, maxLines = 1
        )
        Text(
            label.uppercase(Locale("es")), color = LmMuted, fontSize = 10.sp,
            textAlign = TextAlign.Center
        )
    }
}

/** Fecha corta dd/MM/yyyy para la fila de estadísticas. */
private fun formatDateShort(iso: String): String {
    if (iso.isBlank()) return "—"
    return try {
        val parser = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
        val date = parser.parse(iso) ?: return iso
        SimpleDateFormat("dd/MM/yyyy", Locale("es")).format(date)
    } catch (e: Exception) { iso }
}

@Composable
private fun DataRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Text(label, color = LmMuted, fontSize = 14.sp, modifier = Modifier.weight(1f))
        Text(value, fontSize = 14.sp, fontWeight = FontWeight.Medium)
    }
}
