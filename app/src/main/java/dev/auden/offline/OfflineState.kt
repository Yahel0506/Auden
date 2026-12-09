package dev.auden.offline

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Why the app is, or is not, in offline mode. */
enum class OfflineReason {
    /** Connected and reaching the internet. */
    ONLINE,

    /** Turned on by hand, whatever the connection. */
    MANUAL,

    /** The device has no network at all (airplane mode, no signal, no Wi-Fi). */
    NO_NETWORK,

    /** There is a network, but the internet is not reachable through it (captive portal, dead uplink). */
    UNREACHABLE,
}

/**
 * The state behind [OfflineMode], free of Android so it can be tested: it is told whether the device has a network,
 * whether the listener forced offline, and how to check, for real, that the internet is reachable.
 *
 * Offline is always detected by itself — no network, or a network that [probe] cannot get through — and is left again
 * by itself the moment [probe] succeeds. [forced] only adds to that: it keeps the app offline while there is a connection.
 *
 * While the network is up and not forced, [probe] runs forever: every [recheckOkMs] while it succeeds, and while it fails
 * at a growing delay from [backoffStartMs] up to [backoffMaxMs]. It takes [failuresToGoOffline] failed probes in a row to
 * give up on a network that was working, so one slow answer does not flip the whole app. A network that has just come
 * back is probed at once.
 */
class OfflineState(
    scope: CoroutineScope,
    networkUp: Flow<Boolean>,
    forced: Flow<Boolean>,
    private val probe: suspend () -> Boolean,
    private val failuresToGoOffline: Int = 2,
    private val recheckOkMs: Long = 20_000,
    private val backoffStartMs: Long = 2_000,
    private val backoffMaxMs: Long = 10_000,
) {
    private val network: StateFlow<Boolean> =
        networkUp.distinctUntilChanged().stateIn(scope, SharingStarted.Eagerly, true)
    private val manual: StateFlow<Boolean> =
        forced.distinctUntilChanged().stateIn(scope, SharingStarted.Eagerly, false)

    /** Whether the last probes got through. Starts true: a network that is up is trusted until a probe says otherwise. */
    private val reachable = MutableStateFlow(true)

    /** Asks for a probe now, ahead of schedule: a request that failed on the network says it may be gone. */
    private val nudge = MutableStateFlow(0)

    val reason: StateFlow<OfflineReason> =
        combine(network, manual, reachable) { up, force, reached ->
            when {
                force -> OfflineReason.MANUAL
                !up -> OfflineReason.NO_NETWORK
                !reached -> OfflineReason.UNREACHABLE
                else -> OfflineReason.ONLINE
            }
        }.stateIn(scope, SharingStarted.Eagerly, OfflineReason.ONLINE)

    /** The device really has no way to the internet, whatever the listener chose: no network, or one that gets nowhere. */
    val disconnected: StateFlow<Boolean> =
        combine(network, reachable) { up, reached -> !up || !reached }.stateIn(scope, SharingStarted.Eagerly, false)

    val offline: StateFlow<Boolean> =
        reason.map { it != OfflineReason.ONLINE }.stateIn(scope, SharingStarted.Eagerly, false)

    init {
        scope.launch {
            // Watched whenever there is a network, chosen offline or not: whether the internet really answers is what locks the
            // switches and shows the banner, and it has to be known the moment it changes.
            combine(network, nudge) { up, _ -> up }
                .collectLatest { watching ->
                    if (!watching) {
                        // No network: offline at once, and the next network is probed before it is believed.
                        if (!network.value) reachable.value = false
                        return@collectLatest
                    }
                    var failures = 0
                    var backoff = backoffStartMs
                    while (true) {
                        if (probe()) {
                            failures = 0
                            backoff = backoffStartMs
                            reachable.value = true
                            delay(recheckOkMs)
                        } else {
                            failures++
                            // A network that was down is not trusted on one failure either, but it is already offline.
                            if (failures >= failuresToGoOffline || !reachable.value) reachable.value = false
                            delay(backoff)
                            backoff = (backoff * 2).coerceAtMost(backoffMaxMs)
                        }
                    }
                }
        }
    }

    /** Re-checks reachability now, restarting the backoff. */
    fun recheck() {
        nudge.value++
    }
}
