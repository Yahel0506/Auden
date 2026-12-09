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
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

/**
 * The one place the app asks whether it is offline. Offline is detected on its own — the device has no network, or has
 * one the internet cannot be reached through (checked for real, with a short timeout, not read off the network's flag)
 * — and is left again by itself on reconnecting. The account sheet's switch only adds to it ([setManual]).
 *
 * Screens read [offline] and show only what works without a connection: the local library, downloads and the cache.
 * Nothing waits on a request while it is on.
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

    /**
     * Offline, and with no way to the internet the app may use: false while the listener chose offline mode and let
     * streaming through ([AppSettings.offlineStreaming]). Everything that asks YouTube Music or any server reads this;
     * what shows the device's own music reads [isOffline].
     */
    val remoteBlocked: Boolean get() = isOffline && !(manual.value && AppSettings.offlineStreaming.value)

    /** The DJ is the offline one — no internet, or the listener's choice of it: it takes no requests, and its lines are the downloaded ones. */
    val djOffline: StateFlow<Boolean> by lazy {
        kotlinx.coroutines.flow.combine(disconnected, AppSettings.offlineDj) { off, only -> off || only }
            .stateIn(
                CoroutineScope(SupervisorJob() + Dispatchers.Default),
                kotlinx.coroutines.flow.SharingStarted.Eagerly,
                disconnected.value || AppSettings.offlineDj.value,
            )
    }

    /** [remoteBlocked] as one flow, made once: a screen collecting a new flow on each draw would never get past its first value. */
    val remoteBlockedFlow: StateFlow<Boolean> by lazy {
        kotlinx.coroutines.flow.combine(offline, manual, AppSettings.offlineStreaming) { off, by, streaming -> off && !(by && streaming) }
            .stateIn(
                CoroutineScope(SupervisorJob() + Dispatchers.Default),
                kotlinx.coroutines.flow.SharingStarted.Eagerly,
                remoteBlocked,
            )
    }

    /** Offline by the listener's choice, which stays until they turn it off. */
    val manual: StateFlow<Boolean> get() = AppSettings.offlineForced

    fun setManual(value: Boolean) = AppSettings.setOfflineForced(value)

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

    private suspend fun reachInternet(): Boolean = withContext(Dispatchers.IO) {
        // Nothing is asked of the network while the app is out of sight: it is checked again the moment it is back, and the
        // system's own word on the connection (see [networkUp]) still arrives. A request every few seconds from the
        // background keeps the radio awake for nothing.
        val foreground = withContext(Dispatchers.Main) {
            androidx.lifecycle.ProcessLifecycleOwner.get().lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)
        }
        if (!foreground) return@withContext lastReached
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
