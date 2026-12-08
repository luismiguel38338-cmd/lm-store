package com.lmproduce.lmstore.data

import android.app.Application
import android.content.pm.PackageManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Estado de una app del catálogo: datos de GitHub + estado de instalación real. */
data class AppUiState(
    val app: CatalogApp,
    val release: ReleaseState = ReleaseState.Idle,
    val installedVersion: String? = null
) {
    enum class Action { INSTALAR, ACTUALIZAR, ABRIR, NO_DISPONIBLE }

    val action: Action
        get() {
            val info = (release as? ReleaseState.Ok)?.info ?: return Action.NO_DISPONIBLE
            val inst = installedVersion ?: return Action.INSTALAR
            return if (compareVersions(info.version, inst) > 0) Action.ACTUALIZAR else Action.ABRIR
        }
}

class StoreViewModel(application: Application) : AndroidViewModel(application) {

    private val _apps = MutableStateFlow(CATALOG.map { AppUiState(it) })
    val apps: StateFlow<List<AppUiState>> = _apps.asStateFlow()

    private val _loading = MutableStateFlow(false)
    val loading: StateFlow<Boolean> = _loading.asStateFlow()

    private var loadedOnce = false

    /** Versión instalada real de un paquete, o null si no está instalado. */
    fun installedVersion(pkg: String): String? {
        val pm = getApplication<Application>().packageManager
        return try {
            @Suppress("DEPRECATION")
            pm.getPackageInfo(pkg, 0).versionName
        } catch (e: PackageManager.NameNotFoundException) {
            null
        }
    }

    /** Recarga el catálogo completo desde GitHub y el estado de instalación. */
    fun refresh() {
        viewModelScope.launch {
            _loading.value = true
            val results = withContext(Dispatchers.IO) {
                CATALOG.map { app ->
                    async {
                        AppUiState(
                            app = app,
                            release = GitHubApi.fetchLatest(GITHUB_OWNER, app.repo),
                            installedVersion = installedVersion(app.pkg)
                        )
                    }
                }.awaitAll()
            }
            _apps.value = results
            _loading.value = false
            loadedOnce = true
        }
    }

    /** Al volver a la tienda (p. ej. tras instalar), refresca solo el estado de instalación. */
    fun refreshInstalled() {
        _apps.value = _apps.value.map { it.copy(installedVersion = installedVersion(it.app.pkg)) }
    }

    fun maybeInitialLoad(autoCheck: Boolean) {
        if (!loadedOnce && autoCheck) refresh()
    }

    val updatesCount: Int
        get() = _apps.value.count { it.action == AppUiState.Action.ACTUALIZAR }
}
