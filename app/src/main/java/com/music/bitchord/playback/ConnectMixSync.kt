package com.music.bitchord.playback

import com.music.bitchord.data.connect.ConnectMix
import com.music.bitchord.data.settings.AppSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

/**
 * AutoMix as one state on every linked device (docs/AUDEN_CONNECT.md, "AutoMix"). A setting changed here while this
 * phone mirrors goes to the playing device through [elsewhere]; what that device says is written with
 * [AppSettings.adoptMix], which never sends it back.
 */
object SharedMix {
    /** Sends a change to the playing device; false when there is none that shares its AutoMix. Set by [ConnectSync]. */
    var elsewhere: ((ConnectMix) -> Boolean)? = null

    /** Whether the playing device has AutoMix on, while this phone mirrors one that says so; null otherwise. */
    val remoteOn = MutableStateFlow<Boolean?>(null)

    /**
     * What every AutoMix switch shows: the playing device's while mirroring, this phone's own otherwise. The two differ
     * only where the engine is not here, and then this phone's setting is left alone.
     */
    val shownOn: StateFlow<Boolean> by lazy {
        combine(AppSettings.smartFadeEnabled, remoteOn) { own, remote -> remote ?: own }
            .stateIn(CoroutineScope(SupervisorJob() + Dispatchers.Unconfined), SharingStarted.Eagerly, AppSettings.smartFadeEnabled.value)
    }

    fun tell(change: ConnectMix): Boolean = elsewhere?.invoke(change) == true
}

/**
 * The part of [change] that has to be written over [own]: what differs, and not AutoMix on where its engine is not
 * installed ([engine]), which would raise the offer to download it or claim a mix this phone cannot make.
 */
internal fun adoptedMix(change: ConnectMix, own: ConnectMix, engine: Boolean) = ConnectMix(
    on = change.on?.takeIf { it != own.on && engine },
    transition = change.transition?.takeIf { it != own.transition },
    crossfade = change.crossfade?.takeIf { it != own.crossfade },
)
