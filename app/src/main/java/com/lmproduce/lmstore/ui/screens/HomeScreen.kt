package com.lmproduce.lmstore.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lmproduce.lmstore.data.AppUiState
import com.lmproduce.lmstore.data.ReleaseState
import com.lmproduce.lmstore.data.SettingsStore
import com.lmproduce.lmstore.data.sortCatalogApps
import com.lmproduce.lmstore.download.DownloadProgress
import com.lmproduce.lmstore.ui.components.AppRow
import com.lmproduce.lmstore.ui.components.ForcedStoreUpdateCard
import com.lmproduce.lmstore.ui.components.OwnerMessageBanner
import com.lmproduce.lmstore.ui.theme.LmCard
import com.lmproduce.lmstore.ui.theme.LmMuted
import com.lmproduce.lmstore.ui.theme.LmRed

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    apps: List<AppUiState>,
    loading: Boolean,
    offlineNotice: Boolean = false,
    ownerMessage: String = "",
    forcedState: AppUiState? = null,
    forcedMessage: String = "",
    forcedProgress: DownloadProgress? = null,
    sortOrder: String = SettingsStore.SORT_RECIENTES,
    onSearchClick: () -> Unit,
    onInstall: (AppUiState) -> Unit,
    onOpenApp: (AppUiState) -> Unit,
    onOpenDetail: (AppUiState) -> Unit,
    onRetry: () -> Unit,
    onInstallFile: (AppUiState, String) -> Unit = { s, _ -> onInstall(s) }
) {
    var category by rememberSaveable { mutableStateOf("Todas") }
    val categories = listOf("Todas") + apps.map { it.app.category }.distinct()
    val visible = sortCatalogApps(apps, sortOrder).filter { state ->
        category == "Todas" || state.app.category == category
    }
    val sortLabel = when (sortOrder) {
        SettingsStore.SORT_NOMBRE -> "Nombre A–Z"
        SettingsStore.SORT_ACTUALIZACIONES -> "Actualizaciones primero"
        else -> "Recientes"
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
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)).background(LmRed),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Filled.ShoppingBag, contentDescription = null, tint = Color.White)
                }
                Spacer(Modifier.width(10.dp))
                Text("LM STORE", fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f))
                IconButton(onClick = onRetry) {
                    Icon(Icons.Filled.Refresh, contentDescription = "Actualizar catálogo", tint = Color.White)
                }
            }
        }

        if (forcedState != null) {
            item {
                ForcedStoreUpdateCard(
                    state = forcedState,
                    mensaje = forcedMessage,
                    progress = forcedProgress,
                    onInstall = onInstall,
                    onInstallFile = onInstallFile
                )
            }
        }

        if (ownerMessage.isNotBlank()) {
            item { OwnerMessageBanner(ownerMessage) }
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

        item {
            // Buscador (lleva a la pestaña Buscar)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(LmCard)
                    .clickable { onSearchClick() }
                    .padding(horizontal = 16.dp, vertical = 13.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Filled.Search, contentDescription = null, tint = LmRed)
                Spacer(Modifier.width(10.dp))
                Text("Buscar aplicaciones", color = LmMuted, fontSize = 15.sp)
            }
        }

        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(categories) { cat ->
                    FilterChip(
                        selected = category == cat,
                        onClick = { category = cat },
                        label = { Text(cat) }
                    )
                }
            }
        }

        if (loading && apps.all { it.release is ReleaseState.Loading }) {
            item {
                Column(
                    Modifier.fillMaxWidth().padding(vertical = 40.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    CircularProgressIndicator(color = LmRed)
                    Spacer(Modifier.height(12.dp))
                    Text("Cargando el catálogo…", color = LmMuted)
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Catálogo", fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                Text("Orden: $sortLabel", color = LmMuted, fontSize = 12.sp)
            }
        }

        if (visible.isEmpty() && !loading) {
            item {
                Text(
                    "No hay aplicaciones en esta categoría.",
                    color = LmMuted, fontSize = 14.sp,
                    modifier = Modifier.padding(vertical = 12.dp)
                )
            }
        }

        items(visible, key = { it.app.pkg }) { state ->
            AppRow(state, onOpenDetail, onInstall, onOpenApp, onRetry)
        }

        item { Spacer(Modifier.height(16.dp)) }
    }
    }
}
