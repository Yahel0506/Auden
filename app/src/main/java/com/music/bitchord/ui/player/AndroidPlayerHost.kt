package com.music.bitchord.ui.player

import com.music.bitchord.R
import kotlinx.coroutines.flow.distinctUntilChanged
import com.music.bitchord.data.connect.ConnectSource
import androidx.compose.ui.graphics.luminance
import com.music.bitchord.ui.components.backdrop.backdrops.rememberCombinedBackdrop
import com.music.bitchord.ui.components.backdrop.backdrops.rememberLayerBackdrop
import com.music.bitchord.ui.components.backdrop.backdrops.layerBackdrop
import com.music.bitchord.ui.components.backdrop.backdrops.LayerBackdrop
import com.music.bitchord.ui.components.backdrop.Backdrop
import com.music.bitchord.ui.components.backdrop.drawPlainBackdrop
import com.music.bitchord.ui.components.backdrop.effects.blur
import com.music.bitchord.ui.components.GlassFlex
import com.music.bitchord.ui.components.dropsGlass
import com.music.bitchord.ui.components.glassFlex
import com.music.bitchord.ui.components.glassFlexTouch
import com.music.bitchord.ui.components.glassSurface
import com.music.bitchord.ui.components.tinted
import com.music.bitchord.ui.components.rememberGlassFlex
import androidx.compose.foundation.shape.CircleShape
import com.music.bitchord.BuildConfig
import dev.auden.connect.link.LinkManager
import dev.auden.connect.link.LinkedDevice
import dev.auden.connect.ui.LinkFlow
import com.music.bitchord.wear.WatchOutputState
import com.music.bitchord.wear.WearBridge
import android.content.Context
import android.database.ContentObserver
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.data.canvas.CanvasArtwork
import com.music.bitchord.data.canvas.CanvasRepository
import com.music.bitchord.data.connect.Command
import com.music.bitchord.data.connect.CommandAction
import com.music.bitchord.data.connect.ConnectManager
import com.music.bitchord.data.connect.ConnectStatus
import com.music.bitchord.data.connect.DeviceEntry
import com.music.bitchord.data.connect.RemoteSession
import com.music.bitchord.data.listentogether.ListenTogether
import com.music.bitchord.data.lyrics.LyricLine
import com.music.bitchord.data.lyrics.LyricsTranslation
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.lyrics.LyricsSource
import com.music.bitchord.data.settings.MixChoice
import com.music.bitchord.data.settings.MixMenu
import com.music.bitchord.data.settings.PairMix
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.data.settings.LastPlayerScreen
import com.music.bitchord.playback.MusicOnlyPlayback
import com.music.bitchord.playback.AudioOutputStatus
import com.music.bitchord.playback.AudioRouting
import com.music.bitchord.playback.audio.bitperfect.BitPerfectOutput
import com.music.bitchord.playback.audio.bitperfect.DacVolume
import com.music.bitchord.playback.cast.CastController
import com.music.bitchord.ui.components.backdrop.backdrops.SnapshotBackdrop
import com.music.bitchord.ui.components.backdrop.backdrops.rememberSnapshotBackdrop
import com.music.bitchord.ui.components.backdrop.backdrops.snapshotBackdropSource
import com.music.bitchord.ui.components.alertTint
import com.music.bitchord.ui.components.isGlassSupported
import com.music.bitchord.ui.components.NAV_GLASS_RIM
import com.music.bitchord.ui.components.liquidGlassRim
import com.music.bitchord.ui.components.glassPress
import com.music.bitchord.ui.components.menuBackdropFrost
import com.music.bitchord.ui.components.optimizedHazeEffect
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import java.util.Locale
import kotlin.math.roundToInt

/**
 * The phone's answers to [PlayerHost]: AppSettings, the Media3 Canvas decoder,
 * AudioRouting and the music stream's volume, the party, and the lyric
 * translation endpoint — each exactly what the player read directly before it
 * moved into the shared module.
 */
class AndroidPlayerHost(context: Context) : PlayerHost {
    private val app = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val main = Handler(Looper.getMainLooper())

    override val settings: PlayerSettingsSource = object : PlayerSettingsSource {
        override val animatedCanvas get() = AppSettings.anyCanvas
        override val audioQualityCellular get() = AppSettings.audioQualityCellular
        override val audioQualityWifi get() = AppSettings.audioQualityWifi
        override val canvasOverCellular get() = AppSettings.canvasOverCellular
        override val coverMode get() = AppSettings.coverMode
        override val hideSongStatus get() = AppSettings.hideSongStatus
        override val showQueueHistory get() = AppSettings.showQueueHistory
        override val hideVolumeBar get() = AppSettings.hideVolumeBar
        override val hidePlayerHandle get() = AppSettings.hidePlayerHandle
        override val hideMiniLyrics get() = AppSettings.hideMiniLyrics
        override val swipeCoverToSkip get() = AppSettings.swipeCoverToSkip
        override val hideStatusBar get() = AppSettings.hideStatusBarInPlayer
        override val lastPlayerScreen get() = AppSettings.lastPlayerScreen
        override val playerTheme get() = AppSettings.playerTheme
        override val lyricsBlur get() = AppSettings.lyricsBlur
        override val lyricsBlurAmount get() = AppSettings.lyricsBlurAmount
        override val lyricsOffsetMs get() = dev.auden.library.lyrics.SongLyricsOffset.effective
        override val lyricsOffsetPerSong get() = dev.auden.library.lyrics.SongLyricsOffset.perSong
        override val storedLyricsProviders get() = dev.auden.library.lyrics.CurrentLyrics.stored
        override val downloadingLyricsProviders get() = dev.auden.library.lyrics.CurrentLyrics.downloading
        override val lyricsSourceOrder get() = AppSettings.lyricsSourceOrder
        override val meteredConnection get() = AppSettings.meteredConnection
        override val streamCeilingOverride get() = AppSettings.streamCeilingOverride
        override val preferUsbDac get() = AppSettings.preferUsbDac
        override val prioritizeSpotifyCanvas get() = AppSettings.prioritizeSpotifyCanvas
        override val reduceAnimation get() = AppSettings.reduceAnimation
        override val backdropMotion get() = AppSettings.backdropMotion
        override fun musicLevel(): Float = com.music.bitchord.playback.audio.MusicLevel.read()
        override fun setMusicLevelMeter(on: Boolean) {
            com.music.bitchord.playback.audio.MusicLevel.active = on
        }
        override val reduceDynamicBlur get() = AppSettings.reduceDynamicBlur
        override val disableBlendEffects get() = AppSettings.disableBlendEffects
        override val showNerdStats get() = AppSettings.showNerdStats
        override val smartAnalysis get() = AppSettings.smartAnalysis
        override val automixDetail get() = AppSettings.automixDetail
        override val smartFadeEnabled get() = com.music.bitchord.playback.SharedMix.shownOn
        override val smartMixInProgress get() = AppSettings.smartMixInProgress
        override val smartMixBlend get() = AppSettings.smartMixBlend
        override val smartMixView get() = AppSettings.smartMixView
        override val smartMixProgress get() = AppSettings.smartMixProgress
        override val smartMixPreview get() = AppSettings.smartMixPreview
        override val smartTransitionWindow get() = AppSettings.smartTransitionWindow
        override val spotifyCanvasAutoHide get() = AppSettings.spotifyCanvasAutoHide
        override val syncedLyrics get() = AppSettings.syncedLyrics
        override val translationLanguage get() = AppSettings.translationLanguage
        override val versionAlignmentInProgress get() = AppSettings.versionAlignmentInProgress

        override fun setLastPlayerScreen(value: LastPlayerScreen) = AppSettings.setLastPlayerScreen(value)
        override fun setLyricsOffsetMs(value: Int) = dev.auden.library.lyrics.SongLyricsOffset.set(value)
        override fun setLyricsOffsetPerSong(enabled: Boolean) = dev.auden.library.lyrics.SongLyricsOffset.setPerSong(enabled)
        override fun downloadLyricsProvider(source: LyricsSource) = dev.auden.library.lyrics.CurrentLyrics.onDownload(source)
        override fun removeStoredLyrics(source: LyricsSource) = dev.auden.library.lyrics.CurrentLyrics.onRemove(source)
        override fun setSmartFadeEnabled(value: Boolean) = AppSettings.setSmartFadeEnabled(value)
        override fun setPairMix(menu: MixMenu, choice: MixChoice) {
            AppSettings.pairMix.value = PairMix(menu.outgoing, menu.incoming, choice)
        }

        override fun setMixViewOpen(open: Boolean) {
            AppSettings.mixViewOpen.value = open
        }
    }

    override fun cachedCanvas(song: Song): CanvasArtwork? = CanvasRepository.cached(song)

    override fun savedCanvas(song: Song): CanvasArtwork? =
        com.music.bitchord.data.canvas.CanvasDownloads.saved(song, settledOnly = false)

    override suspend fun canvasFor(song: Song): CanvasArtwork? = CanvasRepository.canvasFor(song)

    @Composable
    override fun CanvasVideo(spec: CanvasVideoSpec, modifier: Modifier) = AndroidCanvasVideo(spec, modifier)

    override val musicVideoSupported: Boolean get() = true

    @Composable
    override fun MusicVideo(videoId: String, fit: Boolean, onRenderedChanged: (Boolean) -> Unit, modifier: Modifier) =
        AndroidMusicVideo(videoId, fit, onRenderedChanged, modifier)

    override fun showsMusicVideoPicture(videoId: String): Boolean = MusicOnlyPlayback.showsPicture(videoId)

    override val musicVideoAspect: StateFlow<Float> get() = MusicVideoEngine.aspect

    override val musicVideoQuality: StateFlow<MusicVideoQualityUi> get() = MusicVideoEngine.quality

    override fun setMusicVideoQuality(height: Int?) = MusicVideoEngine.setQuality(height)

    @Composable
    override fun rememberRemoteArtworkUrl(song: Song?): String? =
        com.music.bitchord.ui.components.rememberRemoteArtworkUrl(song)

    // Lazy, all three: the player is not the first thing the process does, and
    // none of these objects should be woken for a launch that never opens it.
    override val volume: SystemVolume by lazy { CastAwareVolume(MusicStreamVolume(app), scope) }

    @Composable
    override fun rememberAudioOutputs(): List<AudioOutputDevice> {
        val outputs = rememberAndroidAudioOutputs()
        val cast by CastController.state.collectAsStateWithLifecycle()
        val watch by WearBridge.watchOutput.collectAsStateWithLifecycle()
        val mirroring by ConnectManager.shared.mirroring.collectAsStateWithLifecycle()
        // While a receiver is the speaker no output of this phone is the one
        // playing, so none of them is lit; the Cast or watch row is. The same
        // while this phone only mirrors another of the account's devices.
        return if (cast.casting || watch.active || mirroring) outputs.map { it.copy(isActive = false) } else outputs
    }

    @Composable
    override fun rememberOutputPicker(onOpen: () -> Unit): () -> Unit = rememberAndroidOutputPicker(onOpen)

    override fun selectAudioOutput(id: Int?) {
        // Picking an output of this phone while it mirrors another device is picking this phone: the session
        // is handed over to it (the same transfer as tapping its row in the device list).
        main.post {
            val manager = ConnectManager.shared
            if (manager.isMirroring) manager.switchTo(manager.myId)
        }
        // Picking an output of this phone is picking this phone: the receiver
        // is let go of, and the music carries on here if it was playing.
        if (CastController.state.value.casting) CastController.disconnect(resumeHere = true)
        AudioRouting.select(id)
        WearBridge.leaveWatchOutput()
    }

    override val watchOutput: StateFlow<WatchOutputUi> by lazy {
        WearBridge.watchOutput
            .map { WatchOutputUi(available = it.available, name = it.name, active = it.active) }
            .stateIn(scope, SharingStarted.Eagerly, WatchOutputUi())
    }

    override fun refreshWatchOutput() = WearBridge.refreshWatchOutput(app)

    override fun selectWatchOutput() {
        // One speaker at a time: a receiver lets go first, quietly, and the
        // watch picks the queue up from where the phone's player is.
        if (CastController.state.value.casting) CastController.disconnect(resumeHere = false)
        WearBridge.selectWatchOutput()
    }

    override val connect: StateFlow<ConnectUi> by lazy {
        val manager = ConnectManager.shared
        LinkManager.init(app)
        val phone = BuildConfig.CONNECT_PLATFORM == "android"
        val others = combine(
            manager.status,
            manager.devices,
            manager.activeDeviceId,
            // A TV has no playback switch of its own.
            combine(AppSettings.connectEnabled, AppSettings.connectPlayback) { on, playback -> on && (playback || !phone) },
            combine(LinkManager.devices, LinkManager.ownName, ::Pair),
        ) { status, devices, active, enabled, (others, ownName) ->
            // By the names the network has for them: what one calls itself in the room may be older.
            val names = others.associate { it.id to it.name } + listOfNotNull(ownName?.let { manager.myId to it })
            toConnectUi(manager.myId, enabled && status != ConnectStatus.OFF, devices, active, names)
                .withNetwork(phone, enabled, others)
        }
        val dj = manager.remote.map { it?.now?.source?.type == ConnectSource.Types.DJ }.distinctUntilChanged()
        combine(others, dj) { ui, playing -> if (playing) ui.withDj(app.getString(R.string.dj_title)) else ui }
            .stateIn(scope, SharingStarted.Eagerly, ConnectUi())
    }

    override fun openLinkDevice() {
        main.post { LinkFlow.open(app) }
    }

    override fun connectSwitchTo(deviceId: String) {
        main.post { ConnectManager.shared.switchTo(deviceId) }
    }

    override val outputFormat: StateFlow<OutputFormatUi> by lazy {
        combine(AudioOutputStatus.current, BitPerfectOutput.status) { status, bitPerfect ->
            status.toOutputFormat(bitPerfect)
        }.stateIn(
            scope,
            SharingStarted.Eagerly,
            AudioOutputStatus.current.value.toOutputFormat(BitPerfectOutput.status.value),
        )
    }

    override val party: StateFlow<PartyUi> by lazy {
        ListenTogether.state
            .map { it.toPartyUi() }
            .stateIn(scope, SharingStarted.Eagerly, ListenTogether.state.value.toPartyUi())
    }

    override suspend fun translateLyrics(
        trackId: String,
        lines: List<LyricLine>,
        targetLanguageTag: String,
    ): LyricsTranslationResult =
        when (val result = LyricsTranslation.translate(trackId, lines, targetLanguageTag)) {
            is LyricsTranslation.Result.Translated -> LyricsTranslationResult.Translated(result.lines)
            is LyricsTranslation.Result.SameLanguage -> LyricsTranslationResult.SameLanguage(result.language)
            LyricsTranslation.Result.Unavailable -> LyricsTranslationResult.Unavailable
        }

    override suspend fun romanizeLyrics(
        trackId: String,
        lines: List<LyricLine>,
        targetLanguageTag: String,
    ): LyricsRomanizationResult =
        when (val result = LyricsTranslation.romanize(trackId, lines, targetLanguageTag)) {
            is LyricsTranslation.RomanizationResult.Romanized -> LyricsRomanizationResult.Romanized(result.lines)
            LyricsTranslation.RomanizationResult.AlreadyRomanized -> LyricsRomanizationResult.AlreadyRomanized
            LyricsTranslation.RomanizationResult.Unavailable -> LyricsRomanizationResult.Unavailable
        }

    override fun showMessage(message: String) {
        main.post { Toast.makeText(app, message, Toast.LENGTH_SHORT).show() }
    }

    override val castState: StateFlow<CastUi> by lazy {
        CastController.ensureStarted(app)
        CastController.state
            .map { CastUi(supported = it.supported, connectedName = it.connectedName, connecting = it.connecting) }
            .stateIn(scope, SharingStarted.Eagerly, CastUi())
    }

    @Composable
    override fun CastDialog(hazeState: HazeState, onDismiss: () -> Unit) =
        com.music.bitchord.ui.components.CastDialog(hazeState = hazeState, onDismiss = onDismiss)

    @Composable
    override fun VideoQuality(hazeState: HazeState, onDismiss: () -> Unit) = VideoQualityAlert(hazeState, this, onDismiss)

    @Composable
    override fun LyricsOffset(hazeState: HazeState, onDismiss: () -> Unit) = LyricsOffsetAlert(hazeState, settings, onDismiss)

    @Composable
    override fun PartyMembers(hazeState: HazeState, onDismiss: () -> Unit, onManage: () -> Unit) =
        PartyMembersAlert(hazeState, this, onDismiss, onManage)

    @Composable
    override fun AudioPipelineDialog(hazeState: HazeState, isPlaying: Boolean, onDismiss: () -> Unit) =
        com.music.bitchord.ui.components.AudioPipelineDialog(
            hazeState = hazeState,
            onDismiss = onDismiss,
            isPlaying = isPlaying,
        )

    @Composable
    override fun QualityInfo(hazeState: HazeState, song: Song, onDismiss: () -> Unit) =
        com.music.bitchord.ui.components.QualityInfoAlert(hazeState = hazeState, song = song, onDismiss = onDismiss)

    @Composable
    override fun MixChoiceDialog(
        hazeState: HazeState,
        menu: MixMenu,
        chosen: MixChoice,
        onChoose: (MixChoice) -> Unit,
        onDismiss: () -> Unit,
    ) = MixChoiceAlert(hazeState, menu, chosen, onChoose, onDismiss)

    // The Automix mix view, as one of the app's alerts: the same card, glass and capsule to close it, over the
    // player's own still.
    @Composable
    override fun MixViewDialog(
        hazeState: HazeState,
        visible: Boolean,
        onDismiss: () -> Unit,
        content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit,
    ) {
        // Composed only while open: the card plays its own entrance, and closes through its own exit.
        if (!visible) return
        com.music.bitchord.ui.components.AlertScaffold(
            hazeState = hazeState,
            onDismiss = onDismiss,
            width = 360.dp,
            fitScreen = true,
        ) {
            Column(Modifier.padding(top = 14.dp), content = content)
            com.music.bitchord.ui.components.AlertGap()
            com.music.bitchord.ui.components.AlertAction(
                label = androidx.compose.ui.res.stringResource(com.music.bitchord.R.string.done),
                emphasised = true,
                onClick = com.music.bitchord.ui.components.animatedExit(onDismiss),
            )
        }
    }

    // The alerts' glass in their dark palette, blurred live off the haze: the bar is inside what the player's
    // frost takes its still of, so that can't be used.
    @OptIn(dev.chrisbanes.haze.ExperimentalHazeApi::class)
    @Composable
    override fun Modifier.alertBarGlass(shape: CornerBasedShape, hazeState: HazeState): Modifier {
        val reduceDynamicBlur by AppSettings.reduceDynamicBlur.collectAsStateWithLifecycle()
        val solid = Color(0xFF1C1C1E)
        if (reduceDynamicBlur || !isGlassSupported()) return clip(shape).background(solid.tinted())
        val style = HazeStyle(
            backgroundColor = solid,
            tints = listOf(HazeTint(alertTint(dark = true))),
            blurRadius = 14.dp,
            noiseFactor = 0f,
            fallbackTint = HazeTint(solid),
        )
        return clip(shape)
            // Every source of the player's: it sits inside the app's own haze source, which would otherwise
            // leave these out. The bar is in none of them.
            .optimizedHazeEffect(state = hazeState, style = style) { canDrawArea = { true } }
            .liquidGlassRim(shape, NAV_GLASS_RIM)
    }

    // The ⋯ menu's own material: a still of the player, blurred under each
    // panel exactly as [menuBackdropFrost] blurs it under the menu. Below
    // Android 12 there is no RenderEffect to blur it with.
    @Composable
    override fun rememberPlayerFrost(live: Boolean): PlayerFrost? {
        if (!isGlassSupported()) return null
        val still = rememberSnapshotBackdrop()
        val moving = rememberLayerBackdrop(isCoarse = true)
        return remember(still, moving, live) { BackdropPlayerFrost(still, moving.takeIf { live }) }
    }

    @Composable
    override fun rememberPlayerGlass(): PlayerGlass? {
        if (!isGlassSupported()) return null
        val behind = rememberLayerBackdrop()
        val words = rememberLayerBackdrop()
        val both = rememberCombinedBackdrop(behind, words)
        return remember(behind, words, both) { BackdropPlayerGlass(behind, words, both) }
    }

    // The phone is the platform that can turn picked lyrics into a picture: a
    // bitmap, a canvas, the gallery and the chooser are all Android's here. The
    // desktop has no answer to it, so it never sees the pick mode at all.
    override val lyricsShareAvailable: Boolean get() = true

    @Composable
    override fun LyricsShareSheet(
        hazeState: HazeState,
        request: LyricsShareRequest,
        onDismiss: () -> Unit,
    ) = AndroidLyricsShareSheet(hazeState = hazeState, request = request, onDismiss = onDismiss)
}

/**
 * The output's format line, and whether the track is reaching the DAC
 * bit-perfect. On the exclusive output the format is the one written to
 * the DAC, not the ordinary AudioTrack's, which is idle meanwhile.
 */
private fun AudioOutputStatus.Snapshot.toOutputFormat(bitPerfect: BitPerfectOutput.Status): OutputFormatUi {
    val encoding = if (bitPerfect.active) "${bitPerfect.outputBits}-bit PCM" else AudioOutputStatus.encodingLabel(this)
    val rate = (if (bitPerfect.active) bitPerfect.sampleRateHz else actualSampleRateHz)?.takeIf { it > 0 }
    val format = if (rate == null) {
        encoding
    } else {
        "$encoding · ${"%.1f".format(Locale.ROOT, rate / 1000f).removeSuffix(".0")} kHz"
    }
    val dacLimited = bitPerfect.active && bitPerfect.dacLimited
    return OutputFormatUi(
        summary = if (dacLimited) "$format · DAC max" else format,
        bitPerfect = bitPerfect.active && bitPerfect.exact,
        dacLimited = dacLimited,
    )
}

private fun ListenTogether.State.toPartyUi() = PartyUi(
    inParty = inParty,
    controlsLocked = controlsLocked,
    members = members,
    you = you,
    code = code,
)

/**
 * The volume bar's level: the receiver's while the music is on one, the DAC's
 * own while direct USB output drives it, the music stream's otherwise. The two are different numbers on different devices, and
 * the bar must never show one while moving the other.
 */
private class CastAwareVolume(
    private val system: SystemVolume,
    scope: CoroutineScope,
) : SystemVolume {
    override val level: StateFlow<Float> = combine(
        system.level,
        CastController.volume,
        CastController.state.map { it.casting },
        WearBridge.watchOutput,
        DacVolume.level,
        ConnectManager.shared.mirroring,
        ConnectManager.shared.remote,
    ) { values ->
        val phone = values[0] as Float
        val receiver = values[1] as Float
        val casting = values[2] as Boolean
        val watch = values[3] as WatchOutputState
        val dac = values[4] as Float?
        val mirroring = values[5] as Boolean
        val remote = values[6] as RemoteSession?
        when {
            // Mirroring another device of the account: its volume is the one that means anything.
            mirroring -> (remote?.state?.volume ?: 0.0).toFloat()
            casting -> receiver
            watch.active -> watch.volume
            // Direct USB: the music stream no longer reaches the DAC, so its
            // own hardware volume is the only one that means anything.
            dac != null -> dac
            else -> phone
        }
    }
        .stateIn(scope, SharingStarted.Eagerly, system.level.value)

    override fun set(level: Float) {
        when {
            ConnectManager.shared.isMirroring ->
                ConnectManager.shared.remoteCommand(Command.volume(level.toDouble().coerceIn(0.0, 1.0)))
            CastController.state.value.casting -> CastController.setVolume(level)
            WearBridge.watchOutput.value.active -> WearBridge.setWatchVolume(level)
            DacVolume.level.value != null -> DacVolume.set(level)
            else -> system.set(level)
        }
    }

    override fun refresh() = system.refresh()
}

/**
 * The music stream's volume. Hardware keys and the system panel change it
 * behind the app's back, so Settings is watched and the level follows.
 */
private class MusicStreamVolume(private val context: Context) : SystemVolume {
    private val manager = context.getSystemService(AudioManager::class.java)
    private val _level = MutableStateFlow(read())
    override val level: StateFlow<Float> = _level.asStateFlow()

    init {
        context.contentResolver.registerContentObserver(
            Settings.System.CONTENT_URI,
            true,
            object : ContentObserver(Handler(Looper.getMainLooper())) {
                override fun onChange(selfChange: Boolean) = refresh()
            },
        )
    }

    private fun max(): Int = manager?.getStreamMaxVolume(AudioManager.STREAM_MUSIC)?.coerceAtLeast(1) ?: 15

    private fun read(): Float =
        (manager?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: 0).toFloat() / max()

    override fun set(level: Float) {
        manager?.setStreamVolume(AudioManager.STREAM_MUSIC, (level * max()).roundToInt(), 0)
    }

    override fun refresh() {
        _level.value = read()
    }
}

/** The player's glass over a [still] of it, or over the player as it plays where there is a [live] recording of it. */
internal class BackdropPlayerFrost(
    private val still: SnapshotBackdrop,
    private val live: LayerBackdrop? = null,
) : PlayerFrost {
    val backdrop: Backdrop get() = live ?: still

    @Composable
    override fun Modifier.frostSource(): Modifier = if (live != null) layerBackdrop(live) else snapshotBackdropSource(still)

    override fun capture() {
        if (live == null) still.capture()
    }

    override fun release() = still.release()

    override fun Modifier.frostPanel(shape: Shape, fill: Color): Modifier = menuBackdropFrost(backdrop, shape, fill)

    @Composable
    override fun Modifier.frostPress(shape: Shape): Modifier =
        glassPress(shape, dark = androidx.compose.material3.MaterialTheme.colorScheme.surface.luminance() <= 0.5f)
}

private class BackdropPlayerGlass(
    private val behind: LayerBackdrop,
    private val words: LayerBackdrop,
    private val both: Backdrop,
) : PlayerGlass {
    override fun Modifier.glassBehind(): Modifier = layerBackdrop(behind)

    override fun Modifier.glassWords(): Modifier = layerBackdrop(words)

    // Dark whatever the theme, as everything on the player.
    @Composable
    override fun Modifier.glassButton(shape: Shape): Modifier {
        val opacity by AppSettings.glassOpacity.collectAsStateWithLifecycle()
        return glassPress(shape, dark = true)
            .glassSurface(both, shape as? CornerBasedShape ?: CircleShape, dark = true, opacity = opacity)
    }

    override fun Modifier.frosted(shape: Shape, fill: Color): Modifier = drawPlainBackdrop(
        backdrop = both,
        shape = { shape },
        effects = { blur(18.dp.toPx()) },
        onDrawSurface = { drawRect(fill) },
    )

    @Composable
    override fun rememberDrops(count: Int): PlayerDrops {
        val flexes = List(count) { rememberGlassFlex() }
        return remember(flexes, both) { BackdropPlayerDrops(both, flexes) }
    }
}

private class BackdropPlayerDrops(private val both: Backdrop, private val flexes: List<GlassFlex>) : PlayerDrops {
    @Composable
    override fun Modifier.glassDrops(rects: () -> List<Rect?>, reach: () -> Float): Modifier {
        val opacity by AppSettings.glassOpacity.collectAsStateWithLifecycle()
        return dropsGlass(both, flexes, opacity, dark = true, rects = rects, reach = reach)
    }

    @Composable
    override fun Modifier.drop(index: Int): Modifier =
        glassFlexTouch(flexes[index]).glassFlex(flexes[index], CircleShape, dark = true)
}

/** Auden Connect as the output drawer draws it: the account's devices, with this one and the playing one marked. */
/** [this] with the playing device, when it is another one, marked as playing a DJ session called [title]. */
internal fun ConnectUi.withDj(title: String): ConnectUi =
    copy(devices = devices.map { if (it.isActive && !it.isThisDevice) it.copy(dj = title) else it })

internal fun toConnectUi(
    myId: String,
    visible: Boolean,
    devices: List<DeviceEntry>,
    activeId: String?,
    names: Map<String, String> = emptyMap(),
): ConnectUi {
    if (!visible || devices.isEmpty()) return ConnectUi()
    val rows = devices.map {
        ConnectDeviceUi(
            id = it.deviceId,
            name = names[it.deviceId] ?: it.name,
            platform = it.platform,
            isThisDevice = it.deviceId == myId,
            isActive = it.deviceId == activeId,
        )
    }
    return ConnectUi(visible = true, devices = rows)
}

/**
 * What the network adds to the drawer, on a phone: an offer to add a device while there is no other, and a word about
 * the rest while none of them is here. Anywhere else the list is left as it is.
 */
internal fun ConnectUi.withNetwork(phone: Boolean, enabled: Boolean, others: List<LinkedDevice>): ConnectUi = when {
    !phone -> this
    others.isEmpty() -> ConnectUi(offerLink = true)
    else -> copy(othersOffline = enabled && others.none { it.online } && devices.all { it.isThisDevice })
}
