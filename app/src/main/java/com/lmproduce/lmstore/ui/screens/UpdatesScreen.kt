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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lmproduce.lmstore.data.AppUiState
import com.lmproduce.lmstore.data.ReleaseState
import com.lmproduce.lmstore.ui.components.AppIconBox
import com.lmproduce.lmstore.ui.components.AppRow
import com.lmproduce.lmstore.ui.components.StateButton
import com.lmproduce.lmstore.ui.theme.LmCard
import com.lmproduce.lmstore.ui.theme.LmMuted
import com.lmproduce.lmstore.ui.theme.LmRed

@Composable
fun UpdatesScreen(
    apps: List<AppUiState>,
    onInstall: (AppUiState) -> Unit,
    onOpenApp: (AppUiState) -> Unit,
    onOpenDetail: (AppUiState) -> Unit,
    onRetry: () -> Unit,
    onUpdateAll: (List<AppUiState>) -> Unit
) {
    val updates = apps.filter { it.action == AppUiState.Action.ACTUALIZAR }
    val upToDate = apps.filter { it.installedVersion != null && it.action == AppUiState.Action.ABRIR }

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
        }

        if (updates.size > 1) {
            item {
                Button(
                    onClick = { onUpdateAll(updates) },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = LmRed)
                ) { Text("ACTUALIZAR TODO", fontWeight = FontWeight.Bold) }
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
                        AppIconBox(state.app)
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
