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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lmproduce.lmstore.data.AppUiState
import com.lmproduce.lmstore.data.ReleaseState
import com.lmproduce.lmstore.download.DownloadProgress
import com.lmproduce.lmstore.download.Phase
import com.lmproduce.lmstore.ui.components.AppIconBox
import com.lmproduce.lmstore.ui.components.AppRow
import com.lmproduce.lmstore.ui.components.ForcedStoreUpdateCard
import com.lmproduce.lmstore.ui.components.StateButton
import com.lmproduce.lmstore.ui.components.formatSize
import com.lmproduce.lmstore.ui.components.formatSpeed
import com.lmproduce.lmstore.ui.theme.LmCard
import com.lmproduce.lmstore.ui.theme.LmMuted
import com.lmproduce.lmstore.ui.theme.LmRed

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UpdatesScreen(
    apps: List<AppUiState>,
    loading: Boolean = false,
    offlineNotice: Boolean = false,
    autoDownload: Boolean = false,
    forcedState: AppUiState? = null,
    forcedMessage: String = "",
    downloads: Map<String, DownloadProgress> = emptyMap(),
    onInstall: (AppUiState) -> Unit,
    onOpenApp: (AppUiState) -> Unit,
    onOpenDetail: (AppUiState) -> Unit,
    onRetry: () -> Unit,
    onUpdateAll: (List<AppUiState>) -> Unit,
    onInstallFile: (AppUiState, String) -> Unit = { s, _ -> onInstall(s) }
) {
    val updates = apps.filter { it.action == AppUiState.Action.ACTUALIZAR }
    val upToDate = apps.filter { it.installedVersion != null && it.action == AppUiState.Action.ABRIR }

    // Orden del «Actualizar todo» en curso, para el texto global de progreso.
    var updateAllPkgs by remember { mutableStateOf<List<String>>(emptyList()) }
    val updateAllCurrent = updateAllPkgs.mapIndexedNotNull { index, pkg ->
        val p = downloads[pkg] ?: return@mapIndexedNotNull null
        if (p.phase == Phase.EN_COLA || p.phase == Phase.DESCARGANDO || p.phase == Phase.ESPERANDO_WIFI) {
            index to p
        } else {
            null
        }
    }.firstOrNull()
    val updateAllFinished = updateAllPkgs.isNotEmpty() && updateAllCurrent == null &&
        updateAllPkgs.all { pkg ->
            val phase = downloads[pkg]?.phase
            phase == Phase.COMPLETADO || phase == Phase.VERIFICADO || phase == Phase.LISTA_PARA_INSTALAR || phase == Phase.ERROR || phase == Phase.CANCELADO
        }

    PullToRefreshBox(
        isRefreshing = loading,
        onRefresh = onRetry,
        modifier = Modifier.fillMaxSize()
    ) {
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Spacer(Modifier.height(8.dp))
            Text("Actualizaciones", fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
            Spacer(Modifier.height(4.dp))
            Text(
                if (updates.isEmpty()) "Todo está al día ✓"
                else "${updates.size} actualización(es) disponible(s)",
                color = LmMuted, fontSize = 14.sp
            )
            Spacer(Modifier.height(4.dp))
            Text(
                if (autoDownload) "Actualizaciones automáticas: ACTIVADAS — se descargan solas y quedan listas para instalar."
                else "Actualizaciones automáticas: DESACTIVADAS — actívalas en Ajustes.",
                color = LmMuted, fontSize = 13.sp
            )
        }

        if (forcedState != null) {
            item {
                ForcedStoreUpdateCard(
                    state = forcedState,
                    mensaje = forcedMessage,
                    progress = downloads[forcedState.app.pkg],
                    onInstall = onInstall,
                    onInstallFile = onInstallFile
                )
            }
        }

        if (offlineNotice) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = LmCard),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(
                        "📡 Sin conexión: mostrando la última información guardada",
                        color = LmMuted, fontSize = 13.sp,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                    )
                }
            }
        }

        if (updates.size > 1) {
            item {
                Button(
                    onClick = {
                        updateAllPkgs = updates.map { it.app.pkg }
                        onUpdateAll(updates)
                    },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = LmRed)
                ) { Text("ACTUALIZAR TODO", fontWeight = FontWeight.Bold) }
                if (updateAllCurrent != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Actualizando ${updateAllCurrent.first + 1} de ${updateAllPkgs.size}: ${updateAllCurrent.second.appName}",
                        color = LmMuted, fontSize = 13.sp
                    )
                } else if (updateAllFinished) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Proceso de actualización terminado ✓",
                        color = LmMuted, fontSize = 13.sp
                    )
                }
            }
        }

        items(updates, key = { it.app.pkg }) { state ->
            val info = (state.release as ReleaseState.Ok).info
            Card(
                onClick = { onOpenDetail(state) },
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = LmCard),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(Modifier.padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        AppIconBox(state)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(state.app.name, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                            Text(
                                "v${state.installedVersion} → ${info.version}",
                                color = LmMuted, fontSize = 13.sp
                            )
                        }
                        StateButton(state, onInstall, onOpenApp, onRetry)
                    }
                    val title = info.releaseName.ifBlank { info.version }
                    if (title.isNotBlank()) {
                        Spacer(Modifier.height(8.dp))
                        Text(title, fontSize = 13.sp, color = LmMuted, maxLines = 2)
                    }
                    val progreso = downloads[state.app.pkg]
                    if (progreso != null) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            downloadStatusText(progreso),
                            fontSize = 13.sp, color = LmMuted
                        )
                    }
                    if (progreso?.phase == Phase.LISTA_PARA_INSTALAR && progreso.filePath != null) {
                        Spacer(Modifier.height(8.dp))
                        Button(
                            onClick = { onInstallFile(state, progreso.filePath) },
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = LmRed)
                        ) { Text("INSTALAR ACTUALIZACIÓN", fontWeight = FontWeight.Bold) }
                    }
                    if (progreso != null &&
                        (progreso.phase == Phase.ERROR || progreso.phase == Phase.CANCELADO ||
                            progreso.phase == Phase.ESPERANDO_WIFI)
                    ) {
                        Spacer(Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = { onInstall(state) },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("REINTENTAR DESCARGA", fontWeight = FontWeight.Bold, color = LmRed) }
                    }
                }
            }
        }

        if (upToDate.isNotEmpty()) {
            item {
                Text(
                    "Instaladas", fontSize = 18.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }
            items(upToDate, key = { it.app.pkg }) { state ->
                AppRow(state, onOpenDetail, onInstall, onOpenApp, onRetry)
            }
        }

        item { Spacer(Modifier.height(16.dp)) }
    }
    }
}

/** Texto de estado de una descarga en curso para la fila de la app. */
private fun downloadStatusText(p: DownloadProgress): String = when (p.phase) {
    Phase.EN_COLA -> "Esperando…"
    Phase.DESCARGANDO ->
        "Descargando… ${p.percent}% · ${formatSize(p.downloaded)} de ${formatSize(p.total)}${formatSpeed(p.bytesPerSec)}"
    Phase.ESPERANDO_WIFI -> "Esperando Wi-Fi…"
    Phase.VERIFICADO -> "Verificado, instalando…"
    Phase.LISTA_PARA_INSTALAR -> "Lista para instalar ✓ — ya descargada, toca INSTALAR ACTUALIZACIÓN"
    Phase.COMPLETADO -> "Actualizada ✓"
    Phase.ERROR -> "Error al descargar${p.error?.let { ": $it" } ?: ""}"
    Phase.CANCELADO -> "Descarga cancelada"
}
