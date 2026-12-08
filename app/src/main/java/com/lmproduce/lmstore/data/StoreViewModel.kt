package com.lmproduce.lmstore.data

import android.app.Application
import android.content.pm.PackageManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.lmproduce.lmstore.download.DownloadStarter
import com.lmproduce.lmstore.download.NetworkUtils
import com.lmproduce.lmstore.work.Notifier
import kotlinx.coroutines.Dispatchers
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

/** Ordena el catálogo según la preferencia guardada en Ajustes. */
fun sortCatalogApps(states: List<AppUiState>, sortKey: String): List<AppUiState> =
    when (sortKey) {
        SettingsStore.SORT_NOMBRE ->
            states.sortedBy { it.app.name.lowercase() }
        SettingsStore.SORT_ACTUALIZACIONES ->
            states.sortedByDescending {
                if (it.action == AppUiState.Action.ACTUALIZAR) 1 else 0
            }
        else -> // Recientes: última publicación primero (la fecha ISO ordena como texto).
            states.sortedByDescending {
                (it.release as? ReleaseState.Ok)?.info?.publishedAt ?: ""
            }
    }

class StoreViewModel(application: Application) : AndroidViewModel(application) {

    private val cache = CatalogCache(application)

    private val _apps = MutableStateFlow(CATALOG.map { AppUiState(it) })
    val apps: StateFlow<List<AppUiState>> = _apps.asStateFlow()

    private val _loading = MutableStateFlow(false)
    val loading: StateFlow<Boolean> = _loading.asStateFlow()

    /** true cuando se muestra el catálogo guardado porque la red falló. */
    private val _offlineNotice = MutableStateFlow(false)
    val offlineNotice: StateFlow<Boolean> = _offlineNotice.asStateFlow()

    /** Control remoto del dueño (página web): mensaje y actualización forzada. */
    private val _remoteConfig = MutableStateFlow(RemoteConfig.loadCached(application))
    val remoteConfig: StateFlow<RemoteTiendaConfig> = _remoteConfig.asStateFlow()

    private var loadedOnce = false

    init {
        // Mostrar enseguida la última información guardada, sin esperar a la red.
        val cached = cache.load()
        if (cached.isNotEmpty()) {
            _apps.value = CATALOG.map { app ->
                AppUiState(
                    app = app,
                    release = cached[app.repo]?.let { ReleaseState.Ok(it) } ?: ReleaseState.Idle,
                    installedVersion = installedVersion(app.pkg)
                )
            }
        }
    }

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

    /**
     * Recarga el catálogo: primero el canal propio de la página (una sola
     * petición para todas las apps) y GitHub solo como respaldo por app.
     */
    fun refresh() {
        viewModelScope.launch {
            _loading.value = true
            val previous = _apps.value.associateBy { it.app.pkg }
            val fetched = withContext(Dispatchers.IO) {
                // En el mismo momento del refresco se consulta el control remoto del dueño.
                val remoteCfg = RemoteConfig.fetch(getApplication())
                _remoteConfig.value = remoteCfg
                // Si el dueño publicó un mensaje nuevo, se avisa con sonido una sola vez.
                Notifier.checkOwnerMessageNews(getApplication(), remoteCfg)
                val states = CatalogChannel.fetchStates()
                CATALOG.map { app ->
                    AppUiState(
                        app = app,
                        release = states[app.repo]
                            ?: ReleaseState.Error("Sin conexión. Revisa tu internet y toca Reintentar."),
                        installedVersion = installedVersion(app.pkg)
                    )
                }
            }
            val anyOk = fetched.any { it.release is ReleaseState.Ok }
            // Si una app falla pero ya teníamos datos buenos (red o caché), se conservan.
            val merged = fetched.map { f ->
                val prev = previous[f.app.pkg]
                if (f.release is ReleaseState.Error && prev?.release is ReleaseState.Ok) {
                    f.copy(release = prev.release)
                } else {
                    f
                }
            }
            _apps.value = merged
            val okInfos = merged.mapNotNull { s ->
                (s.release as? ReleaseState.Ok)?.let { s.app.repo to it.info }
            }.toMap()
            // La caché solo se renueva cuando llegó información fresca de verdad:
            // así su marca de tiempo refleja la antigüedad real de los datos.
            if (anyOk) cache.save(okInfos)
            // Aviso «sin conexión» solo si fallaron AMBAS fuentes (canal y
            // GitHub) y no hay datos guardados recientes que mostrar en silencio.
            val savedAt = cache.savedAt()
            val cacheStale = savedAt == 0L ||
                System.currentTimeMillis() - savedAt > OFFLINE_STALE_MS
            _offlineNotice.value = !anyOk && (okInfos.isEmpty() || cacheStale)
            _loading.value = false
            loadedOnce = true
            maybeAutoDownload(merged)
        }
    }

    /**
     * Descarga automática al abrir la tienda: si el ajuste está activo (y el de
     * «Solo WiFi» lo permite), las actualizaciones quedan descargadas y listas.
     * Instalarlas siempre requiere el toque final del usuario en el instalador.
     */
    private fun maybeAutoDownload(states: List<AppUiState>) {
        val ctx = getApplication<Application>()
        val settings = SettingsStore(ctx)
        if (!settings.autoDownload) return
        if (settings.wifiOnly && !NetworkUtils.isWifiConnected(ctx)) return
        states.filter { it.action == AppUiState.Action.ACTUALIZAR }
            .forEach { DownloadStarter.startAuto(ctx, it) }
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

    private companion object {
        /** Pasadas 24 h sin un refresco bueno, la caché ya cuenta como vieja. */
        const val OFFLINE_STALE_MS = 24 * 60 * 60 * 1000L
    }
}
