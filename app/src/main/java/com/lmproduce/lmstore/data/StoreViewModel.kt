package com.lmproduce.lmstore.data

import android.app.Application
import android.content.pm.PackageManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.lmproduce.lmstore.download.DownloadStarter
import com.lmproduce.lmstore.download.NetworkUtils
import com.lmproduce.lmstore.work.Notifier
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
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

    /** Marca del último refresco que trajo datos buenos (para reutilizar <60 s). */
    private var lastRefreshOkMs = 0L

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
     * Recarga el catálogo en DOS FASES para que los botones ACTUALIZAR salgan
     * enseguida: primero el canal propio de la página (una sola petición para
     * todas las apps, en paralelo con el control remoto) y se publica en
     * cuanto llega; solo las apps que el canal no traiga esperan al respaldo
     * de GitHub, que también se pide en paralelo.
     *
     * [force] = true (toque del usuario: deslizar para refrescar, Reintentar,
     * «Buscar actualizaciones ahora») siempre va a la red. Con force = false
     * (chequeo automático al abrir) se reutiliza el catálogo si el último
     * refresco bueno tiene menos de 60 s. Si ya hay un refresco en curso, la
     * llamada se ignora: antes se apilaban refrescos completos y todo tardaba
     * el doble.
     */
    fun refresh(force: Boolean = true) {
        if (_loading.value) return
        if (!force && System.currentTimeMillis() - lastRefreshOkMs < FRESH_MS) {
            loadedOnce = true
            return
        }
        viewModelScope.launch {
            _loading.value = true
            val previous = _apps.value.associateBy { it.app.pkg }
            // Fase 1: control remoto y canal a la vez; el canal manda.
            val fromChannel = withContext(Dispatchers.IO) {
                coroutineScope {
                    val remoteD = async {
                        val remoteCfg = RemoteConfig.fetch(getApplication())
                        _remoteConfig.value = remoteCfg
                        // Si el dueño publicó un mensaje nuevo, se avisa con sonido una sola vez.
                        Notifier.checkOwnerMessageNews(getApplication(), remoteCfg)
                    }
                    val channelD = async { CatalogChannel.fetchAll() }
                    remoteD.await()
                    channelD.await()
                }
            }
            var merged: List<AppUiState>
            if (fromChannel != null) {
                merged = applyStates(fromChannel, previous)
                // Fase 2: solo lo que el canal no trajo, GitHub en paralelo.
                val missing = CATALOG.filter { fromChannel[it.repo] == null }.map { it.repo }
                if (missing.isNotEmpty()) {
                    val gh = withContext(Dispatchers.IO) { CatalogChannel.fetchFromGitHub(missing) }
                    merged = applyStates(gh, _apps.value.associateBy { it.app.pkg })
                }
            } else {
                // El canal entero falló: todo sale de GitHub, en paralelo.
                val gh = withContext(Dispatchers.IO) {
                    CatalogChannel.fetchFromGitHub(CATALOG.map { it.repo })
                }
                merged = applyStates(gh, previous)
            }
            val anyOk = merged.any { it.release is ReleaseState.Ok }
            if (anyOk) lastRefreshOkMs = System.currentTimeMillis()
            // Aviso «sin conexión» solo si fallaron AMBAS fuentes (canal y
            // GitHub) y no hay datos guardados recientes que mostrar en silencio.
            val savedAt = cache.savedAt()
            val cacheStale = savedAt == 0L ||
                System.currentTimeMillis() - savedAt > OFFLINE_STALE_MS
            val okInfosEmpty = merged.none { it.release is ReleaseState.Ok }
            _offlineNotice.value = !anyOk && (okInfosEmpty || cacheStale)
            _loading.value = false
            loadedOnce = true
            maybeAutoDownload(merged)
        }
    }

    /**
     * Publica un lote de estados: las apps sin dato nuevo conservan el estado
     * anterior (o quedan en espera si nunca cargaron), un Error nunca pisa un
     * dato bueno ya visible, y la caché en disco se renueva mezclando lo nuevo
     * con lo ya guardado (publicar por fases nunca borra apps de la caché).
     */
    private fun applyStates(
        states: Map<String, ReleaseState>,
        previous: Map<String, AppUiState>
    ): List<AppUiState> {
        val built = CATALOG.map { app ->
            AppUiState(
                app = app,
                release = states[app.repo] ?: previous[app.pkg]?.release ?: ReleaseState.Idle,
                installedVersion = installedVersion(app.pkg)
            )
        }
        val merged = built.map { f ->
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
        if (okInfos.isNotEmpty()) cache.save(cache.load() + okInfos)
        return merged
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
        if (!loadedOnce && autoCheck) refresh(force = false)
    }

    val updatesCount: Int
        get() = _apps.value.count { it.action == AppUiState.Action.ACTUALIZAR }

    private companion object {
        /** Pasadas 24 h sin un refresco bueno, la caché ya cuenta como vieja. */
        const val OFFLINE_STALE_MS = 24 * 60 * 60 * 1000L

        /** Un refresco bueno de hace menos de 60 s se reutiliza en chequeos automáticos. */
        const val FRESH_MS = 60_000L
    }
}
