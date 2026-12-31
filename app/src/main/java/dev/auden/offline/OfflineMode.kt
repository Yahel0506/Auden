package dev.auden.offline

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import com.music.bitchord.data.settings.AppSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

/**
 * The one place the app asks whether it is offline. Offline is detected on its own — the device has no network, or has
 * one the internet cannot be reached through (checked for real, with a short timeout, not read off the network's flag)
 * — and is left again by itself on reconnecting. The account sheet's switch only adds to it ([setManual]).
 *
 * One thing with no options: by hand or with no signal, the app uses no internet at all. Which music may be shown is
 * another question, asked of [dev.auden.profile.Profiles.sourcesBlocked].
 */
object OfflineMode {
    @Volatile private var state: OfflineState? = null

    private val fallback = kotlinx.coroutines.flow.MutableStateFlow(false)
    private val fallbackReason = kotlinx.coroutines.flow.MutableStateFlow(OfflineReason.ONLINE)

    /** True while the app should work from what is on the device alone. */
    val offline: StateFlow<Boolean> get() = state?.offline ?: fallback

    val reason: StateFlow<OfflineReason> get() = state?.reason ?: fallbackReason

    /** True while there is no internet for real; the switches of offline mode are locked then (it is on, and cannot be turned off). */
    val disconnected: StateFlow<Boolean> get() = state?.disconnected ?: fallback

    val isOffline: Boolean get() = offline.value

    private val started = kotlinx.coroutines.flow.MutableStateFlow<OfflineState?>(null)

    /** [offline] for who may start collecting before [start] has run: it follows the real state once there is one. */
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val changes: Flow<Boolean> get() = started.flatMapLatest { it?.offline ?: fallback }

    /** Offline by the listener's choice, which stays until they turn it off. */
    val manual: StateFlow<Boolean> get() = AppSettings.offlineForced

    fun setManual(value: Boolean) {
        AppSettings.setOfflineForced(value)
        if (!value) state?.recheck()
    }

    /** A request failed on the network: look again now instead of at the next scheduled check. */
    fun reportNetworkFailure() {
        state?.recheck()
    }

    /** Starts watching; call once the settings are loaded. */
    fun start(context: Context) {
        if (state != null) return
        synchronized(this) {
            if (state != null) return
            val app = context.applicationContext
            state = OfflineState(
                scope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
                networkUp = networkUp(app),
                forced = AppSettings.offlineForced,
                probe = ::reachInternet,
            )
            started.value = state
            // Chosen offline ends what is already open too: sockets and streams that never pass the gate again.
            CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                AppSettings.offlineForced.collect { forced ->
                    if (!forced) return@collect
                    com.music.bitchord.data.Http.evictConnections()
                    com.music.bitchord.data.TrackedSockets.cutInternet()
                }
            }
        }
    }

    private fun networkUp(context: Context): Flow<Boolean> = callbackFlow {
        val manager = context.getSystemService(ConnectivityManager::class.java)
        if (manager == null) {
            trySend(true)
            awaitClose {}
            return@callbackFlow
        }
        // No active network (airplane mode) is "down"; only a failure to ask at all is trusted to the probe.
        fun current(): Boolean {
            val network = runCatching { manager.activeNetwork }.getOrDefault(null) ?: return false
            return runCatching {
                manager.getNetworkCapabilities(network)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
            }.getOrDefault(true)
        }
        trySend(current())
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) { trySend(current()) }
            override fun onLost(network: Network) { trySend(current()) }
            override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
                validated = capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
                trySend(current())
                // The system's own verdict on the connection changed (validated, or no longer): look for real at once.
                state?.recheck()
            }
        }
        runCatching { manager.registerDefaultNetworkCallback(callback) }
        awaitClose { runCatching { manager.unregisterNetworkCallback(callback) } }
    }

    /** Whether the internet answers: a tiny request that returns 204, with a short timeout. */
    @Volatile private var lastReached = true

    /** The system's own word that the network gets through, which is all that is asked while the app is out of sight. */
    @Volatile private var validated = false

    private suspend fun reachInternet(): Boolean = withContext(Dispatchers.IO) {
        // Nothing is asked of the network while the app is out of sight: it is checked again the moment it is back, and the
        // system's own word on the connection (see [networkUp]) still arrives. A request every few seconds from the
        // background keeps the radio awake for nothing.
        val foreground = withContext(Dispatchers.Main) {
            androidx.lifecycle.ProcessLifecycleOwner.get().lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)
        }
        if (!foreground) return@withContext lastReached || validated
        // Offline by choice sends nothing, this check included: the system's word is enough to know the network is there.
        if (AppSettings.offlineForced.value) return@withContext validated
        runCatching {
            val connection = URL("https://www.gstatic.com/generate_204").openConnection() as HttpURLConnection
            try {
                connection.connectTimeout = 3_000
                connection.readTimeout = 3_000
                connection.useCaches = false
                connection.instanceFollowRedirects = false
                // A captive portal answers with a page of its own, not 204.
                connection.responseCode == 204
            } finally {
                connection.disconnect()
            }
        }.getOrDefault(false).also { lastReached = it }
    }
}
