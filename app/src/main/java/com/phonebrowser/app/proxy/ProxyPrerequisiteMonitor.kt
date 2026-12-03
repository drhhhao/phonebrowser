package com.phonebrowser.app.proxy

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import com.phonebrowser.app.data.storage.ProfileRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap

/**
 * Process-wide reactive monitor for the fingerprint browser proxy prerequisite
 * (System VPN or Chained Relay Proxy).
 *
 * - Listens to Android ConnectivityManager changes (including VPN toggle via Quick Settings).
 * - Exposes a single [state] Flow shared across ProfilesScreen, MonitorScreen, and ProfileEditorScreen.
 * - Provides [checkNow] for fresh synchronous-feel verification before launching a browser profile.
 */
class ProxyPrerequisiteMonitor(
    private val appContext: Context,
    private val repository: ProfileRepository,
    private val checker: ProxyPrerequisiteChecker = ProxyPrerequisiteChecker()
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val checkMutex = Mutex()

    private val _state = MutableStateFlow(ProxyPrerequisiteState())
    val state: StateFlow<ProxyPrerequisiteState> = _state.asStateFlow()

    private val trackedVpnNetworks: MutableSet<Network> = Collections.newSetFromMap(ConcurrentHashMap())
    private var debouncedRefreshJob: Job? = null

    /**
     * Notified whenever active network connectivity, VPN state, or chained relay proxy state
     * changes so [ProxyManager] can immediately bump its `networkEpoch` and drop cached prechecks.
     */
    @Volatile
    var onNetworkEnvironmentChanged: (() -> Unit)? = null

    init {
        registerNetworkCallbacks()
        observePreProxyChanges()
        refreshAsync(showCheckingIndicator = true)
    }

    private fun observePreProxyChanges() {
        scope.launch {
            combine(repository.preProxyEnabled, repository.preProxyUrl) { enabled, url ->
                enabled to url
            }.drop(1).collect {
                onNetworkEnvironmentChanged?.invoke()
                scheduleDebouncedRefresh(delayMs = 150)
            }
        }
    }

    private fun registerNetworkCallbacks() {
        val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return

        val defaultCallback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                onNetworkEnvironmentChanged?.invoke()
                scheduleDebouncedRefresh()
            }
            override fun onLost(network: Network) {
                onNetworkEnvironmentChanged?.invoke()
                scheduleDebouncedRefresh()
            }
            override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
                scheduleDebouncedRefresh()
            }
        }
        runCatching { cm.registerDefaultNetworkCallback(defaultCallback) }

        val vpnRequest = NetworkRequest.Builder()
            .addTransportType(NetworkCapabilities.TRANSPORT_VPN)
            .removeCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
            .build()
        val vpnCallback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                trackedVpnNetworks.add(network)
                onNetworkEnvironmentChanged?.invoke()
                scheduleDebouncedRefresh()
            }

            override fun onLost(network: Network) {
                trackedVpnNetworks.remove(network)
                onNetworkEnvironmentChanged?.invoke()
                scheduleDebouncedRefresh()
            }
        }
        runCatching { cm.registerNetworkCallback(vpnRequest, vpnCallback) }
    }

    private fun scheduleDebouncedRefresh(delayMs: Long = 250) {
        debouncedRefreshJob?.cancel()
        debouncedRefreshJob = scope.launch {
            delay(delayMs)
            checkNow(showCheckingIndicator = false)
        }
    }

    fun refreshAsync(showCheckingIndicator: Boolean = false) {
        debouncedRefreshJob?.cancel()
        scope.launch {
            checkNow(showCheckingIndicator = showCheckingIndicator)
        }
    }

    suspend fun checkNow(showCheckingIndicator: Boolean = false): ProxyPrerequisiteState =
        withContext(Dispatchers.IO) {
            debouncedRefreshJob?.cancel()
            checkMutex.withLock {
                val prev = _state.value
                if (showCheckingIndicator) {
                    _state.value = prev.copy(status = PrerequisiteStatus.CHECKING)
                }
                val networkSnapshot = ProxyPrerequisiteChecker.inspectAndroidNetwork(
                    context = appContext,
                    callbackDetectedVpn = trackedVpnNetworks.isNotEmpty()
                )
                val result = checker.evaluate(
                    network = networkSnapshot,
                    preProxyEnabled = repository.preProxyEnabled.value,
                    preProxyUrl = repository.preProxyUrl.value
                )
                val envChanged = prev.status != PrerequisiteStatus.CHECKING && (
                    prev.status != result.status ||
                        prev.vpnState != result.vpnState ||
                        prev.chainedState != result.chainedState ||
                        prev.chainedUrl != result.chainedUrl
                    )
                _state.value = result
                if (envChanged) {
                    onNetworkEnvironmentChanged?.invoke()
                }
                result
            }
        }
}
