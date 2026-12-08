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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lmproduce.lmstore.data.AppUiState
import com.lmproduce.lmstore.download.DownloadProgress
import com.lmproduce.lmstore.download.Phase
import com.lmproduce.lmstore.ui.components.AppIconBox
import com.lmproduce.lmstore.ui.components.formatSize
import com.lmproduce.lmstore.ui.components.formatSpeed
import com.lmproduce.lmstore.ui.theme.LmCard
import com.lmproduce.lmstore.ui.theme.LmMuted
import com.lmproduce.lmstore.ui.theme.LmRed

@Composable
fun DownloadScreen(
    state: AppUiState?,
    progress: DownloadProgress?,
    onBack: () -> Unit,
    onCancel: () -> Unit,
    onInstallFile: (String) -> Unit,
    onRetryDownload: () -> Unit
) {
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Atrás")
            }
            Text("Descargando", fontSize = 20.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(16.dp))

        if (state == null) {
            Text("Aplicación no encontrada.", color = LmMuted)
            return@Column
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = LmCard),
            shape = RoundedCornerShape(18.dp)
        ) {
            Column(
                Modifier.padding(18.dp).fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Icono GRANDE de la app que se está descargando, bien visible arriba.
                AppIconBox(state, size = 96)
                Spacer(Modifier.height(12.dp))
                Text(state.app.name, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Text(
                    progress?.version ?: (state.release as? com.lmproduce.lmstore.data.ReleaseState.Ok)?.info?.version ?: "",
                    color = LmMuted, fontSize = 13.sp
                )
                Spacer(Modifier.height(18.dp))

                when (progress?.phase) {
                    Phase.EN_COLA -> {
                        Text("En cola… tu descarga empezará enseguida.", color = LmMuted)
                    }
                    Phase.DESCARGANDO, Phase.VERIFICADO, Phase.COMPLETADO, Phase.LISTA_PARA_INSTALAR -> {
                        val p = progress
                        if (p.total > 0) {
                            LinearProgressIndicator(
                                progress = { p.percent / 100f },
                                modifier = Modifier.fillMaxWidth(),
                                color = LmRed
                            )
                        } else {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = LmRed)
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "${p.percent} % · ${formatSize(p.downloaded)} de ${formatSize(p.total)}${formatSpeed(p.bytesPerSec)}",
                            fontSize = 13.sp, color = LmMuted
                        )
                    }
                    Phase.ESPERANDO_WIFI -> {
                        Text(progress.error ?: "Esperando WiFi…", color = LmMuted)
                    }
                    Phase.ERROR -> {
                        Text("⚠ ${progress.error ?: "La descarga falló."}", color = LmMuted)
                    }
                    Phase.CANCELADO -> {
                        Text("Descarga cancelada.", color = LmMuted)
                    }
                    null -> {
                        Text("Sin descarga activa para esta aplicación.", color = LmMuted)
                    }
                }

                Spacer(Modifier.height(18.dp))
                StepRow("Descargando", stepState(progress?.phase, 0))
                StepRow("Verificado", stepState(progress?.phase, 1))
                StepRow("Instalando", stepState(progress?.phase, 2))
            }
        }

        Spacer(Modifier.height(20.dp))
        when (progress?.phase) {
            Phase.DESCARGANDO, Phase.EN_COLA -> {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(onClick = onCancel, modifier = Modifier.weight(1f)) { Text("Cancelar") }
                    Button(
                        onClick = onBack, modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = LmRed)
                    ) { Text("Seguir en segundo plano") }
                }
            }
            Phase.COMPLETADO, Phase.LISTA_PARA_INSTALAR -> {
                val path = progress.filePath
                if (path != null) {
                    Button(
                        onClick = { onInstallFile(path) },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = LmRed)
                    ) { Text("INSTALAR", fontWeight = FontWeight.Bold) }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        if (progress.phase == Phase.LISTA_PARA_INSTALAR) {
                            "La actualización se descargó sola y quedó lista. Toca INSTALAR: Android te pedirá el toque final."
                        } else {
                            "Si no se abrió el instalador solo, toca INSTALAR."
                        },
                        color = LmMuted, fontSize = 13.sp
                    )
                }
            }
            Phase.ERROR, Phase.ESPERANDO_WIFI, Phase.CANCELADO -> {
                Button(
                    onClick = onRetryDownload,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = LmRed)
                ) { Text("REINTENTAR", fontWeight = FontWeight.Bold) }
            }
            else -> {}
        }
    }
}

/** 0 = pendiente, 1 = en curso, 2 = hecho. */
private fun stepState(phase: Phase?, step: Int): Int = when (phase) {
    Phase.DESCARGANDO -> if (step == 0) 1 else 0
    Phase.VERIFICADO -> if (step <= 1) 2 else 1
    Phase.COMPLETADO -> 2
    else -> 0
}

@Composable
private fun StepRow(label: String, state: Int) {
    val symbol = when (state) { 2 -> "✓"; 1 -> "●"; else -> "○" }
    val color = when (state) { 2 -> LmRed; 1 -> LmRed; else -> LmMuted }
    Row(Modifier.padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(symbol, color = color, fontWeight = FontWeight.Bold, fontSize = 15.sp)
        Spacer(Modifier.width(10.dp))
        Text(label, fontSize = 14.sp, color = if (state == 0) LmMuted else androidx.compose.ui.graphics.Color.White)
    }
}
