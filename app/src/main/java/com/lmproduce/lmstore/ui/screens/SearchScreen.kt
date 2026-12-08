package com.lmproduce.lmstore.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lmproduce.lmstore.data.AppUiState
import com.lmproduce.lmstore.ui.components.AppRow
import com.lmproduce.lmstore.ui.theme.LmMuted

@Composable
fun SearchScreen(
    apps: List<AppUiState>,
    onInstall: (AppUiState) -> Unit,
    onOpenApp: (AppUiState) -> Unit,
    onOpenDetail: (AppUiState) -> Unit,
    onRetry: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("Todas") }
    val categories = listOf("Todas") + apps.map { it.app.category }.distinct()

    val results = apps.filter { state ->
        (category == "Todas" || state.app.category == category) &&
            (query.isBlank() || state.app.name.contains(query, ignoreCase = true) ||
                state.app.description.contains(query, ignoreCase = true))
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Spacer(Modifier.height(8.dp))
        Text("Buscar", fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("Buscar aplicaciones") },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            singleLine = true
        )
        Spacer(Modifier.height(10.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(categories) { cat ->
                FilterChip(
                    selected = category == cat,
                    onClick = { category = cat },
                    label = { Text(cat) }
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Text("${results.size} resultados en LM Store", color = LmMuted, fontSize = 13.sp)
        Spacer(Modifier.height(10.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            items(results, key = { it.app.pkg }) { state ->
                AppRow(state, onOpenDetail, onInstall, onOpenApp, onRetry)
            }
            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}
