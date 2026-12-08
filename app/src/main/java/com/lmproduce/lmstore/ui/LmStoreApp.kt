package com.lmproduce.lmstore.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.lmproduce.lmstore.data.AppUiState
import com.lmproduce.lmstore.data.SettingsStore
import com.lmproduce.lmstore.data.StoreViewModel
import com.lmproduce.lmstore.data.compareVersions
import com.lmproduce.lmstore.download.DownloadCenter
import com.lmproduce.lmstore.download.DownloadStarter
import com.lmproduce.lmstore.install.Installer
import com.lmproduce.lmstore.ui.screens.DetailScreen
import com.lmproduce.lmstore.ui.screens.DownloadScreen
import com.lmproduce.lmstore.ui.screens.HomeScreen
import com.lmproduce.lmstore.ui.screens.SearchScreen
import com.lmproduce.lmstore.ui.screens.SettingsScreen
import com.lmproduce.lmstore.ui.screens.UpdatesScreen
import java.io.File

private data class Tab(val route: String, val label: String, val icon: androidx.compose.ui.graphics.vector.ImageVector)

@Composable
fun LmStoreApp() {
    val context = LocalContext.current
    val vm: StoreViewModel = viewModel()
    val settings = remember { SettingsStore(context) }
    val apps by vm.apps.collectAsState()
    val loading by vm.loading.collectAsState()
    val offlineNotice by vm.offlineNotice.collectAsState()
    val remote by vm.remoteConfig.collectAsState()
    val downloads by DownloadCenter.states.collectAsState()
    val navController = rememberNavController()

    var pendingInstall by remember { mutableStateOf<AppUiState?>(null) }
    var pendingFile by remember { mutableStateOf<String?>(null) }
    var showPermDialog by remember { mutableStateOf(false) }

    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}

    fun navigateToDownload(pkg: String) {
        navController.navigate("descargando/$pkg") { launchSingleTop = true }
    }

    fun startDownload(state: AppUiState) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            settings.notifyUpdates &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        DownloadStarter.start(context, state)
        navigateToDownload(state.app.pkg)
    }

    fun onInstall(state: AppUiState) {
        if (Installer.canInstallPackages(context)) {
            startDownload(state)
        } else {
            pendingInstall = state
            showPermDialog = true
        }
    }

    fun onInstallFile(path: String) {
        if (Installer.canInstallPackages(context)) {
            try { context.startActivity(Installer.installIntent(context, File(path))) } catch (e: Exception) { }
        } else {
            pendingFile = path
            showPermDialog = true
        }
    }

    fun onOpenApp(state: AppUiState) {
        val intent = Installer.launchIntent(context, state.app.pkg) ?: return
        try { context.startActivity(intent) } catch (e: Exception) { }
    }

    // Al abrir la tienda: chequeo automático si el ajuste está activo.
    LaunchedEffect(Unit) { vm.maybeInitialLoad(settings.autoCheck) }

    // Al volver a la app: refrescar instaladas y continuar un flujo de permiso pendiente.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                vm.refreshInstalled()
                if (Installer.canInstallPackages(context)) {
                    pendingInstall?.let { state ->
                        pendingInstall = null
                        showPermDialog = false
                        startDownload(state)
                    }
                    pendingFile?.let { path ->
                        pendingFile = null
                        showPermDialog = false
                        onInstallFile(path)
                    }
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    if (showPermDialog) {
        AlertDialog(
            onDismissRequest = { showPermDialog = false; pendingInstall = null; pendingFile = null },
            title = { Text("Permiso necesario") },
            text = {
                Text(
                    "Para instalar aplicaciones, Android necesita que le des permiso a LM Store una sola vez. " +
                        "Toca «Permitir instalar aplicaciones», actívalo y vuelve: la descarga empezará sola."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    try { context.startActivity(Installer.installPermissionIntent(context)) } catch (e: Exception) { }
                }) { Text("Permitir instalar aplicaciones") }
            },
            dismissButton = {
                TextButton(onClick = { showPermDialog = false; pendingInstall = null; pendingFile = null }) {
                    Text("Cancelar")
                }
            }
        )
    }

    val tabs = listOf(
        Tab("inicio", "Inicio", Icons.Filled.Home),
        Tab("buscar", "Buscar", Icons.Filled.Search),
        Tab("actualizaciones", "Actualizaciones", Icons.Filled.SystemUpdate),
        Tab("ajustes", "Ajustes", Icons.Filled.Settings)
    )
    val backStack by navController.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route
    val updatesCount = apps.count { it.action == AppUiState.Action.ACTUALIZAR }

    // «Buscar actualizaciones ahora» de Ajustes: fuerza un refresco completo y
    // deja el resultado («Estás al día» / «N actualizaciones») en la misma pantalla.
    var checkRequested by remember { mutableStateOf(false) }
    var checkResult by remember { mutableStateOf("") }
    LaunchedEffect(loading) {
        if (!loading && checkRequested) {
            checkRequested = false
            checkResult = when {
                offlineNotice -> "Sin conexión: no se pudo comprobar en este momento."
                updatesCount > 0 -> "Se encontró $updatesCount actualización(es) disponible(s) ✓"
                else -> "Estás al día ✓ — no hay actualizaciones."
            }
        }
    }

    // Control remoto del dueño: actualización obligatoria de la propia tienda.
    // Solo aparece si él activó «forzar», la versión instalada es menor que la
    // que él marcó y GitHub ya publicó una versión más nueva de la tienda.
    val ownState = apps.firstOrNull { it.app.repo == "lm-store" }
    val ownInstalled = ownState?.installedVersion
    val forcedState = if (
        remote.forzar &&
        remote.ultimaVersion.isNotBlank() &&
        ownState != null &&
        ownInstalled != null &&
        compareVersions(remote.ultimaVersion, ownInstalled) > 0 &&
        ownState.action == AppUiState.Action.ACTUALIZAR
    ) {
        ownState
    } else {
        null
    }

    Scaffold(
        bottomBar = {
            NavigationBar {
                tabs.forEach { tab ->
                    NavigationBarItem(
                        selected = currentRoute == tab.route,
                        onClick = {
                            navController.navigate(tab.route) {
                                popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        icon = {
                            if (tab.route == "actualizaciones" && updatesCount > 0) {
                                BadgedBox(badge = { Badge { Text(updatesCount.toString()) } }) {
                                    Icon(tab.icon, contentDescription = tab.label)
                                }
                            } else {
                                Icon(tab.icon, contentDescription = tab.label)
                            }
                        },
                        label = { Text(tab.label) }
                    )
                }
            }
        }
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = "inicio",
            modifier = Modifier.padding(padding)
        ) {
            composable("inicio") {
                HomeScreen(
                    apps = apps,
                    loading = loading,
                    offlineNotice = offlineNotice,
                    ownerMessage = remote.mensaje,
                    forcedState = forcedState,
                    forcedMessage = remote.mensaje,
                    forcedProgress = forcedState?.let { downloads[it.app.pkg] },
                    sortOrder = settings.catalogSort,
                    onSearchClick = { navController.navigate("buscar") },
                    onInstall = ::onInstall,
                    onOpenApp = ::onOpenApp,
                    onOpenDetail = { navController.navigate("detalle/${it.app.pkg}") },
                    onRetry = { vm.refresh() },
                    onInstallFile = { _, path -> onInstallFile(path) }
                )
            }
            composable("buscar") {
                SearchScreen(
                    apps = apps,
                    onInstall = ::onInstall,
                    onOpenApp = ::onOpenApp,
                    onOpenDetail = { navController.navigate("detalle/${it.app.pkg}") },
                    onRetry = { vm.refresh() }
                )
            }
            composable("actualizaciones") {
                UpdatesScreen(
                    apps = apps,
                    loading = loading,
                    offlineNotice = offlineNotice,
                    autoDownload = settings.autoDownload,
                    forcedState = forcedState,
                    forcedMessage = remote.mensaje,
                    downloads = downloads,
                    onInstall = ::onInstall,
                    onOpenApp = ::onOpenApp,
                    onOpenDetail = { navController.navigate("detalle/${it.app.pkg}") },
                    onRetry = { vm.refresh() },
                    onInstallFile = { _, path -> onInstallFile(path) },
                    onUpdateAll = { list ->
                        // Se queda en Actualizaciones para ver el avance de cada app;
                        // las descargas corren en el servicio en segundo plano.
                        list.forEach { state ->
                            if (Installer.canInstallPackages(context)) {
                                DownloadStarter.start(context, state)
                            } else {
                                pendingInstall = state
                                showPermDialog = true
                                return@forEach
                            }
                        }
                    }
                )
            }
            composable("ajustes") {
                SettingsScreen(
                    settings = settings,
                    checkResult = checkResult,
                    checking = loading,
                    onCheckNow = {
                        checkResult = ""
                        checkRequested = true
                        vm.refresh()
                    }
                )
            }
            composable("detalle/{pkg}") { entry ->
                val pkg = entry.arguments?.getString("pkg")
                val state = apps.firstOrNull { it.app.pkg == pkg }
                if (state != null) {
                    val progreso = downloads[state.app.pkg]
                    val listaPath = if (progreso?.phase == com.lmproduce.lmstore.download.Phase.LISTA_PARA_INSTALAR) {
                        progreso.filePath
                    } else {
                        null
                    }
                    DetailScreen(
                        state = state,
                        onBack = { navController.popBackStack() },
                        onInstall = ::onInstall,
                        onOpenApp = ::onOpenApp,
                        onRetry = { vm.refresh() },
                        readyFilePath = listaPath,
                        onInstallFile = ::onInstallFile
                    )
                }
            }
            composable("descargando/{pkg}") { entry ->
                val pkg = entry.arguments?.getString("pkg")
                val state = apps.firstOrNull { it.app.pkg == pkg }
                DownloadScreen(
                    state = state,
                    progress = pkg?.let { downloads[it] },
                    onBack = { navController.popBackStack() },
                    onCancel = { if (pkg != null) DownloadStarter.cancel(context, pkg) },
                    onInstallFile = ::onInstallFile,
                    onRetryDownload = { if (state != null) DownloadStarter.start(context, state) }
                )
            }
        }
    }
}
