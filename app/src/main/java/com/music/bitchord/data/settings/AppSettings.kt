package com.music.bitchord.data.settings

import com.music.bitchord.data.connect.ConnectMix
import com.music.bitchord.playback.SharedMix
import com.music.bitchord.playback.adoptedMix
import com.music.bitchord.ui.theme.BuiltInFont
import com.music.bitchord.data.webdav.update
import com.music.bitchord.ui.components.GlassStyle
import com.music.bitchord.ui.components.VideoThumbnails
import com.music.bitchord.ui.haptics.HapticsSettings
import android.content.Context
import android.content.SharedPreferences
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import androidx.media3.common.Player
import com.music.bitchord.BuildConfig
import com.music.bitchord.auth.AuthStore
import com.music.bitchord.data.Http
import com.music.bitchord.data.proxy.ProxyConfig
import com.music.bitchord.data.proxy.ProxyProtocol
import com.music.bitchord.data.proxy.ProxyRouter
import com.music.bitchord.data.canvas.SpotifyToken
import com.music.bitchord.data.scrobbling.ScrobbleRetry
import com.music.bitchord.data.lyrics.LyricsSource
import com.music.bitchord.data.sources.SourceKind
import com.music.bitchord.playback.EqLayout
import com.music.bitchord.playback.EqualizerPreset
import dev.auden.library.lyrics.LyricsFavorites
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.StateFlow


/**
 * Whether a stream started under this ceiling may be served by [kind].
 *
 * Asked per stream rather than written into
 * [SourceConfig.enabled][com.music.bitchord.data.sources.SourceConfig.enabled],
 * which is what this used to do — an `applyQualityPreset` call flipped the
 * module and JioSaavn switches the moment a rung was picked. Two things
 * were wrong with that and both were reported together: picking a rung for
 * *mobile data* turned the sources off while sitting on Wi-Fi, and nothing
 * turned them back on when the connection changed, so a Wi-Fi ceiling of
 * Lossless still had no lossless source to reach. A ceiling is a property
 * of the connection in force; the switches on the Sources screen are the
 * user's standing choice. Storing the first in the second lost the second.
 *
 * [SourceKind.YOUTUBE] is permitted on every rung: it is what [maxKbps]
 * caps, and it is the only source that can answer at all when the ones
 * above it are skipped.
 */
fun AudioQuality.permits(kind: SourceKind): Boolean = when (this) {
    AudioQuality.LOSSLESS -> true
    // No lossless answer is wanted here, and a source that can serve one is
    // the slow half of the list: an addon fronting several catalogues walks
    // all of them before it answers, which is seconds spent to land on a
    // transcode JioSaavn already has at 320.
    AudioQuality.HIGH -> !kind.canServeLossless || kind.askedAtHigh
    AudioQuality.MEDIUM, AudioQuality.LOW -> kind == SourceKind.YOUTUBE
}

/**
 * PCM format requested from Media3's AudioTrack sink.
 *
 * FLOAT_32 is not a cosmetic "hi-res" switch: it makes Media3 convert
 * high-resolution integer PCM to IEEE-754 float and configure AudioTrack for
 * PCM_FLOAT. Android may still route/resample it according to the selected
 * output device, which is why the player exposes the negotiated format.
 */
enum class OutputPcmMode(val label: String) {
    PCM_16("16-bit PCM"),
    FLOAT_32("32-bit float"),
}

/**
 * Which exclusive output, if any, a track is sent to unchanged. Declared in
 * the order the settings picker lists them; persisted by name, so the order
 * can change freely.
 *
 * Bit-perfect output bypasses the equalizer, loudness normalization,
 * crossfade, Automix, playback speed and software volume: any of them would
 * change the samples. Volume belongs to the DAC.
 *
 * See [com.music.bitchord.playback.audio.bitperfect.BitPerfectOutput].
 */
enum class BitPerfectMode {
    OFF,

    /**
     * BitChord's own USB Audio Class driver on libusb: any Android version,
     * volume set on the DAC itself. Requires USB permission.
     */
    USB_DIRECT,

    /** An AAudio exclusive stream to a built-in DAC, for digital audio players. */
    DAP_EXCLUSIVE,

    /** Android 14's bit-perfect mixer for a USB DAC. */
    USB_ANDROID,
}

/**
 * What to keep when a track is saved to the device.
 *
 * Deliberately not [AudioQuality]. That enum budgets a *stream*, and is priced
 * per hour because the same bytes are spent again on every replay. A download is
 * the opposite trade — paid for once, kept, played from disk forever after — so
 * the figure that decides it is what one track costs, and the rung worth
 * defaulting to is the top one rather than the cheap one.
 *
 * The rungs themselves differ too. On the YouTube fallback path a download is
 * Opus-in-WebM (see
 * [StreamResolver.resolveForDownload][com.music.bitchord.data.innertube.StreamResolver.resolveForDownload]),
 * while configured sources can supply their own AAC or lossless copy. And
 * [LOSSLESS] has no streaming counterpart at all: it is the only rung that lets
 * a configured source's bit-exact file end up as a file on disk.
 */
enum class DownloadQuality(
    /** Ceiling for the YouTube Opus ladder. [Int.MAX_VALUE] means "whichever rung is best". */
    val maxKbps: Int,
    val label: String,
    val detail: String,
    /** Roughly what one four-minute track costs at this rung, sans unit context. */
    val perTrack: String,
    /** Whether a source's bit-exact file is worth keeping, or a transcode will do. */
    val keepsLossless: Boolean,
) {
    STANDARD(128, "Standard", "~128 kbps Opus · fits more on the device", "~4 MB", false),
    HIGH(Int.MAX_VALUE, "High", "Best audio on offer; source quality first", "~8 MB", false),
    LOSSLESS(
        Int.MAX_VALUE,
        "Lossless",
        "Bit-exact if a source has it, best Opus if not",
        "~35 MB",
        true,
    ),
}

enum class ThemeMode(val label: String) {
    SYSTEM("System"), LIGHT("Light"), DARK("Dark")
}

/**
 * Which of the equaliser's two tabs is driving the sound.
 *
 * One at a time rather than both at once: they are two ways of describing the
 * same curve, and summing them would mean a tone pad sitting at dead centre
 * still quietly altering whatever the sliders said.
 */
enum class EqualizerMode {
    /** The tone pad: tilt, contour, and how wide each is. */
    DYNAMIC,

    /** Seven sliders and a preset list. */
    MANUAL,
}

/** Stable persisted ordering for each on-device music library. */
enum class LocalMusicSort {
    TITLE_ASC,
    TITLE_DESC,
    DATE_ADDED,
    DATE_MODIFIED,
    DATE_ADDED_OLDEST,
    DATE_MODIFIED_OLDEST,
}

/**
 * Ordering for the track list on an album or playlist page — the same idea as
 * the Downloads folder's sort, with a date option for the one thing a
 * catalogue row can still be dated by: the position it sits at. A playlist's
 * running order is the order songs were added in — YouTube Music appends each
 * addition at the foot — so read backwards it *is* a date order, newest first.
 * DetailScreen.kt holds the sort itself. Persisted app-wide rather than per
 * page: one choice, kept until the user makes another.
 */
enum class SongSort {
    DEFAULT,

    /**
     * By the file's own track-number tag — only offered on a page whose rows
     * carry one, which in practice means an album off the device's files.
     */
    TRACK_NUMBER,
    TITLE_ASC,
    TITLE_DESC,
    DATE_ADDED_ASC,
    DATE_ADDED_DESC,
}

/**
 * App settings, backed by SharedPreferences and exposed as flows.
 *
 * PlaybackService runs in the same process as the UI, so it observes these
 * same flows and applies changes to the live ExoPlayer instance immediately —
 * no restart, no rebinding.
 */
object AppSettings {

    private lateinit var prefs: SharedPreferences

    /** Only for the Discord, WebDAV and SMB secrets — everything else on here is plain prefs. */
    private lateinit var authStore: AuthStore

    /**
     * Quality ceilings, one per kind of connection — the point of the split is
     * that Wi-Fi can stay on Lossless while mobile data is capped. Both
     * default to Lossless; the mobile plan is the user's to budget, not ours
     * to assume.
     */
    val audioQualityWifi = MutableStateFlow(AudioQuality.LOSSLESS)
    val audioQualityCellular = MutableStateFlow(AudioQuality.LOSSLESS)

    private val mutableProxyConfig = MutableStateFlow(ProxyConfig())
    val proxyConfigFlow: StateFlow<ProxyConfig> = mutableProxyConfig
    val proxyConfig: ProxyConfig get() = mutableProxyConfig.value

    /** Allowed duration difference when replacing a playing stream with one from a source. */
    val upgradeLengthSlackSeconds = MutableStateFlow(DEFAULT_UPGRADE_LENGTH_SLACK_SECONDS)

    /**
     * What a saved file should be, answered on its own terms.
     *
     * Kept apart from the two ceilings above on purpose. Those are about what
     * this minute's connection costs, and a download outlives the minute it was
     * started in — capping a permanent file at whichever network happened to be
     * in hand bakes a temporary decision into a lasting artefact, and the
     * reverse (a High ceiling on Wi-Fi implying 35MB FLACs of everything) is
     * just as wrong in the other direction.
     *
     * Data spend on a download is [wifiOnlyDownloads]' problem, not this
     * setting's, which is what lets this one be purely about the file.
     *
     * Defaults to [DownloadQuality.LOSSLESS] because that is what the download
     * path already did on an uncapped connection, and [migrateDownloadQuality]
     * keeps it that way for the people it didn't.
     */
    val downloadQuality = MutableStateFlow(DownloadQuality.LOSSLESS)

    /**
     * Refuse to start a download while the connection charges for data.
     *
     * Metered rather than literally-Wi-Fi, the same test [effectiveAudioQuality]
     * makes, because the thing worth protecting is the bill and not the radio: a
     * tethered hotspot is Wi-Fi that costs money, and an unmetered home
     * connection is worth using whether or not it arrives over Wi-Fi.
     *
     * On by default, and that is a deliberate change of behaviour for anyone
     * updating. [downloadQuality] defaulting to Lossless means a tap that used
     * to spend four megabytes of mobile data can now spend thirty-five, and of
     * the two ways to get that wrong — silently overspending a data plan, or
     * refusing with a sentence naming the switch that would allow it — only the
     * second is recoverable by the person it happens to.
     */
    val wifiOnlyDownloads = MutableStateFlow(true)

    /**
     * Keep ordinary downloads in Music/BitChord where other music apps can see
     * them. Off (the default) keeps downloads in this app's private storage.
     * HLS downloads always stay private because they are a playlist package,
     * not one portable audio file.
     */
    val exportDownloads = MutableStateFlow(false)

    /** How many tracks may download at once, 1 to 4. */
    val downloadConcurrency = MutableStateFlow(4)

    /** Where a downloaded track goes below the download folder; see [com.music.bitchord.download.DownloadLayout]. */
    val downloadTemplate = MutableStateFlow(com.music.bitchord.download.DownloadLayout.DEFAULT_TEMPLATE)
    /**
     * Download the songs a playlist downloaded whole gains in the library — added
     * by hand, or by a refresh from its source the listener asked for — in the
     * background. Only the library is looked at: nothing is read from YouTube
     * Music or Spotify for it. On by default, so a downloaded playlist stays
     * downloaded; Wi-Fi only downloads still apply.
     * See [com.music.bitchord.download.PlaylistSync].
     */
    val syncDownloadedPlaylists = MutableStateFlow(true)

    /**
     * Keep each downloaded song's Spotify Canvas, and its animated cover, on the phone with it: two switches, off until
     * asked for, as a clip weighs about as much as the song. See [com.music.bitchord.data.canvas.CanvasDownloads].
     */
    val downloadCanvas = MutableStateFlow(false)

    /** What is listened to here told to the YouTube Music account (see dev.auden.ytmusic.YtMusicListens). */
    val ytMusicListens = MutableStateFlow(false)
    val downloadAnimatedCovers = MutableStateFlow(false)

    /** Whether the active network charges for data. `null` while offline. */
    val meteredConnection = MutableStateFlow<Boolean?>(null)

    // `losslessAudio` used to live here, behind a "Prefer lossless" switch on
    // the Sources screen. It is gone: sources are asked for their best and each
    // degrades on its own terms, so the switch's only real effect was to ask a
    // module for a worse file than it was holding. See
    // [SourceResolver.requestForNow][com.music.bitchord.data.sources.SourceResolver.requestForNow],
    // which now reads [effectiveAudioQuality] and nothing else.

    val crossfadeSeconds = MutableStateFlow(0)

    /**
     * Lets Automix's analyzer decide the transition's timing and length
     * from each track's tempo, energy and structure, replacing the fixed
     * [crossfadeSeconds] window rather than needing it set to anything first
     * — [crossfadeSeconds] only matters here as a fallback while a pair is
     * still being analysed. Off by default: analysis costs a background
     * decode per track.
     *
     * See [com.music.bitchord.playback.smart.TransitionPlanner].
     */
    val smartFadeEnabled = MutableStateFlow(false)

    /**
     * Auden's own haptic switch. On by default, like the controls that were
     * already buzzing; the system touch-feedback switch still has to be on too.
     */
    val hapticFeedbackEnabled = MutableStateFlow(true)

    /** The CPU budget used by Beat This! and vocal analysis for Automix. */
    val automixPerformanceMode = MutableStateFlow(AutomixPerformanceMode.BALANCED)

    /** The transition Automix makes between songs: its own choice, or always the same one where the pair can take it. */
    val automixTransition = MutableStateFlow(MixChoice.AUTO)

    /** One chosen for the next transition alone, from the mix view. Not kept: it goes with the pair. */
    val pairMix = MutableStateFlow<PairMix?>(null)

    /** What was asked for between these two queue items. */
    fun mixChoiceFor(outgoing: String, incoming: String): MixChoice =
        pairMix.value?.takeIf { it.outgoing == outgoing && it.incoming == incoming }?.choice ?: automixTransition.value
    val skipSilence = MutableStateFlow(false)

    /** Requested PCM representation at the Android AudioTrack boundary. */
    val outputPcmMode = MutableStateFlow(OutputPcmMode.PCM_16)

    /** Prefer an attached USB audio output over the system's normal route. */
    val preferUsbDac = MutableStateFlow(false)

    /** Unprocessed output to a DAC; see [BitPerfectMode]. */
    val bitPerfectMode = MutableStateFlow(BitPerfectMode.OFF)

    /**
     * Lets direct USB play to a DAC with no volume control BitChord can set:
     * full scale, with the DAC's own knob (if any) the only volume. Off unless
     * the listener accepts a second warning.
     */
    val usbAllowFixedVolume = MutableStateFlow(false)

    /**
     * Lets the exclusive output convert a track its DAC can't take as it is, to
     * the DAC's highest format. Off, such a track goes to normal output and no
     * sample on the exclusive path is ever changed.
     */
    val convertForLimitedDac = MutableStateFlow(false)

    /**
     * Level every track to the same loudness, using YouTube's own
     * normalization figure for it — see
     * [com.music.bitchord.playback.PlaybackService.setupLoudnessEnhancer].
     *
     * On by default, which is the one genuinely contentious thing about it.
     * The case for it: a queue drawn from several sources is a queue of
     * several mastering eras, and the gap between a 1980s CD transfer and a
     * modern master is routinely fifteen decibels — loud enough that the
     * listener's own volume control is the wrong tool, because the setting
     * that suits one track hurts at the next. Every streaming service
     * normalizes by default for the same reason.
     *
     * The case against it is that a constant gain is still a multiplication,
     * so this is the first thing in BitChord that is *on* out of the box and
     * alters samples. Rather than hide that, the Audio Pipeline readout names
     * it: its Bit-exact row reports the first stage in the chain that is
     * altering samples, and switching this off is the first thing a listener
     * chasing an untouched signal would do.
     */
    val loudnessNormalization = MutableStateFlow(true)

    /** Skip loudness normalization while the active output is the phone's own speaker. */
    val loudnessOffOnSpeaker = MutableStateFlow(true)

    /**
     * Whether a source offering a Dolby Atmos rendition is allowed to serve it.
     *
     * On by default: where the device can decode it, Atmos is the premium
     * rendition the catalogue holds and the one most people are paying a
     * subscription for.
     *
     * Off is a real preference and not just a safety valve. Atmos is E-AC-3,
     * which is *lossy* — a track with an Atmos master is frequently also held
     * as a FLAC, and someone listening on wired headphones may well prefer the
     * bit-exact stereo copy to a spatial mix their output can't render. Turning
     * this off is how they say so; see
     * [ModuleSource.unplayable][com.music.bitchord.data.sources.ModuleSource],
     * which is where the refusal is applied.
     *
     * Independent of whether the device *can* decode it — that question is
     * [DeviceCodecs.playsDolbyAtmos][com.music.bitchord.data.sources.DeviceCodecs],
     * and the two are deliberately not folded together: this one is the
     * listener's answer, is persisted, and must survive being read on a phone
     * that cannot honour it (a restored backup, a swapped device) without
     * quietly rewriting itself.
     */
    val dolbyAtmos = MutableStateFlow(true)

    /**
     * Play a YouTube-queued track straight from an addon ranked above YouTube,
     * rather than starting it on YouTube and swapping up mid-song.
     *
     * Also narrows read-ahead to the next track only, and only once the
     * playing one is within [DirectSourceGate.WINDOW_MS][com.music.bitchord.playback.DirectSourceGate.WINDOW_MS]
     * of its transition — see [DirectSourceGate][com.music.bitchord.playback.DirectSourceGate].
     * Automix analysis is untouched: it keeps reading its own YouTube Opus copy.
     */
    val directSourceStream = MutableStateFlow(false)

    /**
     * The listener's word that their YouTube account has Premium, and that
     * YouTube playback should take the signed-in route that reaches Premium's
     * ~256kbps Opus (itag 774) instead of the anonymous 251 — the route
     * age-restricted tracks already take. See
     * [InnerTubeXResolver.extract][com.music.bitchord.data.innertube.InnerTubeXResolver.extract].
     *
     * Off by default and asked rather than detected: nothing InnerTubeX
     * exposes confirms the entitlement, and claiming it for an account
     * without Premium only costs that account the faster anonymous route.
     */
    val youtubePremiumAudio = MutableStateFlow(false)

    /** Offline mode turned on by hand from the account sheet, whether or not there is a connection. See `OfflineMode`. */
    val offlineForced = MutableStateFlow(false)
    /** Offline mode, by choice: streaming music not on the device is still shown and played. */
    val offlineStreaming = MutableStateFlow(false)
    /** Offline mode: lyrics are looked up by themselves; off, they are looked up from the lyrics page when asked. */
    val offlineLyrics = MutableStateFlow(true)
    /** Offline mode: Top Picks are made of songs that can be played with no connection only. */
    val offlineTopPicks = MutableStateFlow(false)
    /** Offline mode: the DJ works from the music on the device alone. */
    val offlineDj = MutableStateFlow(false)


    /**
     * Widens stereo output via [com.music.bitchord.playback.SpatialAudioProcessor],
     * a stereo widening + cross-feed effect running inside ExoPlayer's own
     * pipeline. Not true object-based spatial audio — YouTube only ever hands
     * us a stereo stream, so there's no Atmos-style source to render.
     */
    val spatialAudio = MutableStateFlow(false)

    /**
     * The app's own equaliser, master switch.
     *
     * Separate from the system equaliser row beside it, which is still there and
     * still opens the device's panel. The two stack rather than compete — this
     * one runs inside ExoPlayer before the sink, that one hangs off the audio
     * session after it — so someone who prefers their OEM's can leave this off
     * and lose nothing.
     */
    val equalizerEnabled = MutableStateFlow(false)

    /** Which tab is driving it. */
    val equalizerMode = MutableStateFlow(EqualizerMode.DYNAMIC)

    /** Tone pad, horizontal: warm at -5, bright at +5. */
    val equalizerToneX = MutableStateFlow(0)

    /** Tone pad, vertical: scooped at -5, mid-forward at +5. */
    val equalizerToneY = MutableStateFlow(0)

    /** Tone pad bandwidth: Broad when false, Focused when true. */
    val equalizerFocused = MutableStateFlow(false)

    /** Left/right trim, -1 hard left to +1 hard right. Applies to both tabs. */
    val equalizerBalance = MutableStateFlow(0f)

    /** The manual tab's seven gains, in decibels, low to high. */
    val equalizerBands = MutableStateFlow(EqualizerPreset.FLAT.bands)

    /**
     * Which preset the bands currently are, or [EqualizerPreset.CUSTOM].
     *
     * Derived from [equalizerBands] rather than independent of it — see
     * [setEqualizerBands] — so a slider dragged back to where a preset left it
     * makes the row say that preset's name again instead of "Custom" forever.
     */
    val equalizerPreset = MutableStateFlow(EqualizerPreset.FLAT)

    val playbackSpeed = MutableStateFlow(1.0f)
    val themeMode = MutableStateFlow(ThemeMode.SYSTEM)
    /** The face the app is set in: a [com.music.bitchord.ui.theme.BuiltInFont] id, or an imported one's. */
    val appFont = MutableStateFlow(BuiltInFont.INTER.id)
    /** Draws the original heavy weights. */
    val appFontBold = MutableStateFlow(false)

    /** Keep playing similar music once the queue runs out. */
    val autoplay = MutableStateFlow(true)

    /** Whether the queue is held in shuffled order (Mix button). */
    val shuffleEnabled = MutableStateFlow(false)

    /** Repeat mode for the player — Off, All, or One. */
    val repeatMode = MutableStateFlow(Player.REPEAT_MODE_OFF)

    /** Put the playing track's codec, bitrate and sample rate on the player. */
    val showNerdStats = MutableStateFlow(false)

    /** Auden Connect as a whole: on a phone, talking to its linked computers; on a TV, joining the account's devices. */
    val connectEnabled = MutableStateFlow(true)

    /** Phone only, under [connectEnabled]: let playback move to, and be controlled from, the linked computers. */
    val connectPlayback = MutableStateFlow(true)

    /** Freezes the main player's mesh gradient instead of letting it drift/crossfade. */
    val reduceAnimation = MutableStateFlow(false)

    /** How much the Continuation backdrop moves: not at all, drifting, or drifting with the music. */
    val backdropMotion = MutableStateFlow(BackdropMotion.REACTIVE)

    /**
     * Whether the welcome pages (party name, then YouTube sign-in) have been
     * through. Absent rather than true for anyone updating from a build that
     * had no onboarding, so they get it once too — they have no party name yet.
     */
    val onboardingComplete = MutableStateFlow(false)

    /** Whether the one-time Diwali 2026 greeting has been seen and dismissed. */
    val diwaliGreetingShown = MutableStateFlow(false)

    /** Requests a sustained high-refresh UI. Off keeps Android's automatic policy. */
    val highPerformanceMode = MutableStateFlow(false)

    /** Preferred UI refresh rate while [highPerformanceMode] is enabled. */
    val performanceRefreshRate = MutableStateFlow(DEFAULT_PERFORMANCE_REFRESH_RATE)

    /** Stop playback when the app is swiped away from the recent apps screen. */
    val stopOnTaskRemoved = MutableStateFlow(true)

    /** Hides the volume slider on the main player, leaving the rest of the layout to reflow. */
    val hideVolumeBar = MutableStateFlow(false)

    /** Resumes playback when a Bluetooth audio device connects, unless the listener paused it on purpose. */
    val autoPlayOnBluetoothConnection = MutableStateFlow(false)

    /** Hides the drag handle at the top of the main player; dragging down still closes it. */
    val hidePlayerHandle = MutableStateFlow(false)

    /** Keeps the screen awake while the Now Playing sheet is open; the device's own timeout is left alone. */
    val keepScreenOn = MutableStateFlow(false)

    /**
     * Hides the one-line synced lyric above the scrubber on the main player. The room it
     * took is shared out among the controls, so the player is as tall as before and the
     * title stays where it was.
     */
    val hideMiniLyrics = MutableStateFlow(true)

    /** Hides the device status bar (clock, battery, notifications) while the main player is open. */
    val hideStatusBarInPlayer = MutableStateFlow(false)

    /** Hides the "Playing from" / "Played by" caption at the top of the main player. */
    val hideSongStatus = MutableStateFlow(false)

    /** Draws the Auden mark at the top of a shared lyrics card. */
    val lyricsCardLogo = MutableStateFlow(true)

    val showQueueHistory = MutableStateFlow(false)

    /** Swiping a song row plays it next instead of adding it to the end of the queue. */
    val swipeToPlayNext = MutableStateFlow(false)

    /** Swiping the cover in the main player skips to the next or previous song. */
    val swipeCoverToSkip = MutableStateFlow(true)

    /** Once a song has been suggested or played this session, AutoPlay won't offer it again. */
    val dontRepeatSuggestions = MutableStateFlow(false)

    /** Music videos play as their audio version — see [com.music.bitchord.playback.MusicOnlyPlayback]. */
    /** Replace music videos with matching addon audio when available, then YouTube Music audio. */
    val preferMusicOnly = MutableStateFlow(false)

    /** Home's Recents shelf. */
    val hideRecents = MutableStateFlow(false)

    /** Music videos come off the Home feed, along with any shelf left with nothing else on it. */
    val hideHomeVideos = MutableStateFlow(false)

    /** Home's Top Picks for You shelf. */
    val hideTopPicks = MutableStateFlow(false)

    /** Home's Find Your Mood shelf. Explore's moods are a page the listener opened, so they stay. */
    val hideHomeMoods = MutableStateFlow(false)

    /** Music videos are square wherever they show — see [com.music.bitchord.ui.components.VideoThumbnails]. */
    val squareVideoThumbnails = MutableStateFlow(false)

    /** Analyzes audio waveform/envelope to align matching playback moment between versions. */
    val smartVersionAlignment = MutableStateFlow(true)

    /** Drops haze blur (status bar, mini player, bottom fade, lyrics focus) for a solid-fill look. */
    val reduceDynamicBlur = MutableStateFlow(false)

    /** Whether the material is Solid rather than glass. Without its blur that is [reduceDynamicBlur]; with it, it is not. */
    val solidMaterial = MutableStateFlow(false)

    /** Whether what is behind the solid material shows through it, blurred. */
    val solidTransparency = MutableStateFlow(false)

    /**
     * Draws the player's glyphs and text, and the dark menus' rows, in plain white
     * over what is behind them instead of blending the artwork's colour into them.
     */
    val disableBlendEffects = MutableStateFlow(false)

    /** Whether the updater offers GitHub's pre-releases too; on by default in a beta build, which follows them. */
    val betaUpdates = MutableStateFlow('-' in com.music.bitchord.BuildConfig.VERSION_NAME)

    /**
     * How opaque the glass's film is, against the default (1 = the opacity it was designed at; the slider shows it out of 1.5, and starts at 0.6 of that, 0.9): a lower value lets more of the page
     * show through, a higher one makes the glass milkier.
     */
    val glassOpacity = MutableStateFlow(0.9f)

    /** Which of the two glasses the app is made of. */
    val glassStyle = MutableStateFlow(GlassStyle.LIQUID)

    /** Whether that glass is worked out the short way: see `leanGlass`. */
    val lightGlass = MutableStateFlow(false)

    /** Whether the material, glass or solid, takes the accent's colour. */
    val glassAccentTint = MutableStateFlow(false)

    /** Blurs unfocused lyric lines, keeping the active line sharp. */
    val lyricsBlur = MutableStateFlow(true)

    /** A DJ button in the middle of the navigation bar. */
    val showDjTab = MutableStateFlow(true)

    /** The Statistics banner at the top of the Library: off until asked for. */
    val showLibraryStats = MutableStateFlow(false)

    /** What was played lately, by where it was played from — a playlist, an album, an artist — newest first. */
    val recentSources = MutableStateFlow<List<RecentSource>>(emptyList())

    /** The Library's folder rows in the order they were left in, by id; ones not named stand after them. */
    val libraryLinkOrder = MutableStateFlow<List<String>>(emptyList())

    /** The Library's folder rows that are ticked off, by id. */
    val libraryHiddenLinks = MutableStateFlow<Set<String>>(emptySet())

    /** What the Library's grid under the sections shows; chosen from its title while the sections are edited. */
    val libraryRecentsMode = MutableStateFlow(com.music.bitchord.ui.screens.LibraryRecentsMode.RECENTS)

    /** How strong the blur on unfocused lyrics is, in percent: 75 is the strength the table in PlayerLyrics was tuned at; the default is a little under it. */
    val lyricsBlurAmount = MutableStateFlow(DEFAULT_LYRICS_BLUR_AMOUNT)

    /** The colour the app wears as its accent; see [com.music.bitchord.ui.components.AppAccent]. */
    val accentColor = MutableStateFlow(com.music.bitchord.ui.components.AccentChoice.BLUE)

    /** Positive values delay synced lyrics; negative values bring them forward. */
    val lyricsOffsetMs = MutableStateFlow(0)

    /**
     * Which language the lyrics translate button translates *into*.
     *
     * Blank — the default — means "whatever the app is set to", and is stored
     * as blank rather than resolved once: someone who has never touched this
     * has expressed no preference, and switching the app to Spanish should
     * carry their lyrics with it rather than leaving them on the English they
     * happened to be reading the day the setting was written.
     */
    val translationLanguage = MutableStateFlow("")

    /**
     * Plays a looping video behind the cover art on the player when one is
     * published for the track — Spotify's Canvas, Apple's motion artwork.
     *
     * Costs a video stream on top of the audio one and reaches three
     * services that have nothing to do with playback, so it stays a switch —
     * but it is the better default, and most tracks resolve to no canvas at
     * all. See [CanvasRepository][com.music.bitchord.data.canvas.CanvasRepository].
     */
    val animatedCanvas = MutableStateFlow(true)

    /**
     * Spotify's Canvas: the short vertical video that plays behind the player.
     * Split from [animatedCover][animatedCanvas], which covers the square motion
     * artwork of Apple, Tidal and the community index. Starts from whatever the
     * single switch was set to before the two were separated.
     */
    val backgroundVideo = MutableStateFlow(true)

    /** Either kind of clip allowed: what the player asks before looking one up. */
    val anyCanvas = MutableStateFlow(true)

    /**
     * Whether [animatedCanvas] is allowed to actually stream on a metered
     * connection, as distinct from the switch that turns the feature off
     * altogether.
     *
     * Off by default. A canvas clip loops for as long as its track plays,
     * and every loop past the first re-fetches the same few seconds of video
     * — see [CanvasCache][com.music.bitchord.data.canvas.CanvasCache] for why
     * that costs network at all rather than being answered from a buffer —
     * so a few-second clip behind a four-minute track on cellular is not a
     * flat video cost, it is that cost repeated dozens of times per song.
     * That is the shape of the reported 8GB day: still art costs nothing
     * here and stays up regardless of this setting.
     */
    val canvasOverCellular = MutableStateFlow(false)

    /** Automatically collapses the lower controls after Spotify Canvas settles. */
    val spotifyCanvasAutoHide = MutableStateFlow(true)

    /** Tries Spotify before Apple Music and the other animated-art providers. */
    val prioritizeSpotifyCanvas = MutableStateFlow(false)

    /**
     * Secondary artist art: a user-hosted artist-signature API used only when
     * Apple Music has no title logo. Blank URL means unconfigured and the
     * lookup is skipped entirely — there is no hosted default.
     */
    val signatureApiEnabled = MutableStateFlow(false)
    val signatureApiUrl = MutableStateFlow("")

    /**
     * Whether the player's cover is a square card or a full-bleed banner running off the top of the screen, or
     * whichever the song's cover calls for. Phones only — see the hero notes in
     * [NowPlayingScreen][com.music.bitchord.ui.player.NowPlayingScreen].
     */
    val coverMode = MutableStateFlow(CoverMode.FULL)

    /** Which of Home's local shelves are on, by [dev.auden.home.LocalShelfKind] name. All, until chosen. */
    val homeLocalShelves = MutableStateFlow(dev.auden.home.LocalShelfKind.entries.map { it.name }.toSet())

    /** How much of Home is the listener's own, 0 (all YouTube Music) to 100 (all local); see [dev.auden.home.HomeComposer]. */
    /** Whether the DJ talks between blocks; off, it still chooses and queues. */
    val djVoice = MutableStateFlow(true)

    /** What the DJ speaks and writes: "es" or "en". The device's language when it is Spanish, English otherwise, until chosen. */
    val djLanguage = MutableStateFlow(if (java.util.Locale.getDefault().language == "es") "es" else "en")

    /** Whether the DJ also says a word about a song partway through a block. */
    val djChatty = MutableStateFlow(false)

    /** Songs per DJ set, 5 to 12. */
    val djBlockSize = MutableStateFlow(8)

    val homeLocalWeight = MutableStateFlow(dev.auden.home.HomeSettings.DEFAULT_WEIGHT)
    /**
     * The album and playlist page's answer to [coverMode]: the sleeve
     * runs edge to edge off the top of the screen and dissolves into the page
     * colour, instead of sitting framed in the middle. Everything under it —
     * the page colour, title, credit and buttons — stays as it is. Off by
     * default, the framed sleeve being the page's own look.
     */
    val fullBleedDetailArtwork = MutableStateFlow(false)

    /**
     * What the main player stands on below the artwork.
     *
     * [PlayerTheme.DEFAULT] because that is the look people asked to have back,
     * and because the alternatives each give something up: see
     * [ArtworkMesh][com.music.bitchord.ui.player.ArtworkMesh] for what
     * [PlayerTheme.LEGACY]'s quantiser does to a cover that is nine-tenths black
     * with a red stripe (a red screen), and
     * [ArtworkMeshBackdrop][com.music.bitchord.ui.player.ArtworkMeshBackdrop] for
     * its cost (blobs that drift are a full-screen blur redrawn while they move,
     * where a mesh is drawn once per track and then composited).
     */
    val playerTheme = MutableStateFlow(PlayerTheme.DEFAULT)

    /** Restores the expanded player to the surface the listener left open. */
    val lastPlayerScreen = MutableStateFlow(LastPlayerScreen.MAIN)

    /**
     * Time-synced lyrics on the player, lit up as they are sung.
     *
     * On by default — it is most of the point of the player screen — but it
     * reaches third-party lyric databases for every track played, so it stays
     * a switch, and [lyricsSources] narrows which of them get asked.
     */
    val syncedLyrics = MutableStateFlow(true)

    /** The databases [syncedLyrics] may ask. Empty is the same as off. */
    val lyricsSources = MutableStateFlow(LyricsSource.offered.toSet())

    /** Providers whose lyrics are also kept, as extra choices, whenever a song is downloaded. */
    val lyricsDownloadExtras = MutableStateFlow<Set<LyricsSource>>(emptySet())

    /**
     * The order [lyricsSources] are asked in — see [LyricsRepository][com.music.bitchord.data.lyrics.LyricsRepository]:
     * every enabled source is asked at once, but a higher-priority one still
     * pending is never preempted by a lower one that happened to answer first.
     * Reordered from Settings, so this is a full permutation of
     * [LyricsSource.offered] rather than a subset — enabling and ordering are
     * independent choices.
     */
    val lyricsSourceOrder = MutableStateFlow<List<LyricsSource>>(LyricsSource.offered)

    /**
     * Off, the highest-priority source to answer at all is taken as the
     * lyrics, word-synced or not. On, a merely line-synced answer is held as
     * a fallback while the rest of [lyricsSourceOrder] is still checked for a
     * word-synced one — worth the extra network calls to some, not to others,
     * which is why it defaults off rather than being how [LyricsRepository]
     * always behaved.
     */
    val prioritizeSyllableSync = MutableStateFlow(false)

    /** Song key (videoId) to the provider marked as that song's favourite. See [LyricsFavorites]. */
    val lyricsFavorites = MutableStateFlow<Map<String, LyricsSource>>(emptyMap())

    /**
     * Disk budget for cached audio. [AudioCache][com.music.bitchord.playback.AudioCache] evicts past it.
     * [UNLIMITED_CACHE_LIMIT_BYTES] means no ceiling of the app's own.
     */
    val audioCacheLimitBytes = MutableStateFlow(DEFAULT_CACHE_LIMIT_BYTES)

    /**
     * Whether Library's "On device" shelf carries the Cached songs folder —
     * the YouTube and JioSaavn tracks the song cache is holding. Off by
     * default: the cache is an implementation detail most people never need
     * to look inside.
     */
    val showCacheFolder = MutableStateFlow(false)

    // ── Replay ──────────────────────────────────────────────────────────────

    /**
     * Whether Replay may work out a genre chart.
     *
     * Its own switch because it is the one part of Replay that isn't purely
     * local: everything else on that page is counted on this device and never
     * leaves it, while a genre has to be looked up by artist name — see
     * [ArtistFacts][com.music.bitchord.data.stats.ArtistFacts]. On by default,
     * since it sends a name and nothing else and the answer is what makes a
     * quarter of the page exist; off, the genre chart simply isn't drawn.
     */
    val replayGenres = MutableStateFlow(true)

    // ── Library ─────────────────────────────────────────────────────────────

    /** Hides short clips, recorder output and non-music formats from Local Music. */
    val filterNonMusicAudio = MutableStateFlow(true)

    val localMusicSort = MutableStateFlow(LocalMusicSort.TITLE_ASC)
    val downloadedMusicSort = MutableStateFlow(LocalMusicSort.TITLE_ASC)
    val localMusicViewType = MutableStateFlow(LibraryViewType.LIST)
    val downloadedMusicViewType = MutableStateFlow(LibraryViewType.LIST)

    /**
     * Which of the three kinds of song the Downloads list holds are shown: downloaded, in the cache, or on the device.
     * All of them to begin with; the list is never left with none.
     */
    /** The Downloads list's technical line (format, bitrate) and the mark of where each song came from: off until asked. */
    val downloadsTechnical = MutableStateFlow(false)
    /** Library: Local music and Cached songs are folders of their own again, and Downloads holds only what was downloaded. */
    val separateLocalFolders = MutableStateFlow(false)
    /** Library: the Songs / Artists / Albums selector (and the grid) is back on Downloads, as on the other folders. */
    val filterLocalMusic = MutableStateFlow(false)
    /** What the Downloads list shows until the listener chooses: what was downloaded and the device's own music, not the cache. */
    val DEFAULT_DOWNLOADS_SOURCES: Set<DownloadsSource> = setOf(DownloadsSource.DOWNLOADED, DownloadsSource.LOCAL)
    val downloadsSources = MutableStateFlow(DEFAULT_DOWNLOADS_SOURCES)

    /**
     * List or grid for every Library section (Playlists, Artists, Albums, Podcasts), one choice for all of them so
     * the sections look alike; a list until the listener picks the grid.
     */
    val librarySectionViewType = MutableStateFlow(LibraryViewType.LIST)
    /** Layout used by the Recents shelf on Play; compact tracks are the default. */
    val librarySort = MutableStateFlow(LibrarySort.DEFAULT)

    /**
     * Each album/playlist page's track-list order, keyed by browse id —
     * Spotify-style, every page keeps its own. A page never touched reads as
     * [SongSort.DEFAULT].
     */
    val detailSongSorts = MutableStateFlow<Map<String, SongSort>>(emptyMap())

    /** Empty means every MediaStore folder; otherwise this is a persisted SAF tree URI. */
    val localMusicFolderUri = MutableStateFlow("")

    // ── WebDAV ────────────────────────────────────────────────────────────

    /**
     * Remote music library over WebDAV (e.g. Nextcloud's Music folder).
     *
     * The URL and username live in plain prefs like every other setting; the
     * password is mirrored out of [AuthStore] so it stays encrypted at rest
     * and out of backup exports — see [exportPrefs]. Empty URL means
     * unconfigured, and the library simply reads as empty.
     */
    val webdavUrl = MutableStateFlow("")
    val webdavUsername = MutableStateFlow("")
    val webdavPassword = MutableStateFlow("")

    // ── SMB ───────────────────────────────────────────────────────────────

    /**
     * Remote music library on an SMB file share (a NAS, a Windows box).
     *
     * Stored like the WebDAV settings: host, share, base folder and username
     * in plain prefs, the password mirrored out of [AuthStore] so it stays
     * encrypted at rest and out of backup exports. Empty host or share means
     * unconfigured, and the library simply reads as empty.
     */
    val smbHost = MutableStateFlow("")
    val smbShare = MutableStateFlow("")
    val smbBasePath = MutableStateFlow("")
    val smbUsername = MutableStateFlow("")
    val smbPassword = MutableStateFlow("")

    /**
     * Browse ids of the playlists pinned to the top of the Library tab, in the
     * order they were pinned.
     *
     * A [List] rather than a [Set]: pin order is part of what a pin means here —
     * the whole point is a small, hand-picked front row, and a set would leave
     * that order to hash iteration. Capped at [MAX_PINNED_PLAYLISTS] by
     * [togglePinnedPlaylist], the only way this is ever written.
     */
    val pinnedPlaylists = MutableStateFlow<List<String>>(emptyList())

    /**
     * Ids of the library playlists kept up to date from their source on their own: each time the app is opened they are
     * read again and what changed there is merged in, as "Update from its source" does by hand. See
     * [dev.auden.transfer.PlaylistAutoRefresh].
     */
    val autoRefreshPlaylists = MutableStateFlow<Set<String>>(emptySet())

    /** How many playlists [pinnedPlaylists] can hold at once. */
    const val MAX_PINNED_PLAYLISTS = 6

    // ── Scrobbling ──────────────────────────────────────────────────────

    /** One release gate shared by the settings UI and the playback service. */
    val scrobblingAvailable = true

    val lastfmEnabled = MutableStateFlow(false)
    val lastfmUsername = MutableStateFlow("")
    val lastfmSessionKey = MutableStateFlow("")
    val lastfmApiKey = MutableStateFlow("")
    val lastfmSecret = MutableStateFlow("")
    val lastfmEndpoint = MutableStateFlow("")
    val lastfmScrobbleEnabled = MutableStateFlow(false)
    val lastfmNowPlaying = MutableStateFlow(false)
    val lastfmPrimaryArtistOnly = MutableStateFlow(false)
    val scrobbleMinDuration = MutableStateFlow(30)
    val scrobbleDelayPercent = MutableStateFlow(0.5f)
    val scrobbleDelaySeconds = MutableStateFlow(180)
    val listenBrainzEnabled = MutableStateFlow(false)
    val listenBrainzToken = MutableStateFlow("")
    val listenBrainzPrimaryArtistOnly = MutableStateFlow(false)
    val resonanceEnabled = MutableStateFlow(false)
    val resonanceServer = MutableStateFlow("")
    val resonanceUsername = MutableStateFlow("")
    val resonanceApiKey = MutableStateFlow("")
    val resonancePrimaryArtistOnly = MutableStateFlow(false)
    val resonanceThresholdPercent = MutableStateFlow(DEFAULT_RESONANCE_THRESHOLD_PERCENT)
    val spotifySpdcToken = MutableStateFlow("")

    /** The signed-in Spotify account's stable username, read once for Auden Connect's room; blank until then. */
    val spotifyAccountId = MutableStateFlow("")

    // ── Discord Rich Presence ───────────────────────────────────────────

    /**
     * The connected Discord account's token, mirrored out of [AuthStore] so
     * [PlaybackService][com.music.bitchord.playback.PlaybackService] can pick
     * up a login without polling for one. Empty means not connected.
     *
     * Only the mirror is here — the persisted copy is encrypted, because unlike
     * a scrobbler key this one is the account itself.
     */
    val discordToken = MutableStateFlow("")

    /**
     * Who the token belongs to, cached at login. Kept so the settings screen
     * can show the account without a round trip every time it opens, and can
     * still show it offline.
     */
    val discordUsername = MutableStateFlow("")
    val discordName = MutableStateFlow("")
    val discordAvatar = MutableStateFlow("")

    val discordRpcEnabled = MutableStateFlow(true)

    /** Put the track title on the bold profile line, in place of the artist. */
    val discordUseDetails = MutableStateFlow(false)

    /** Show measured Hi-Res, Lossless, or Dolby specs on the presence card. */
    val discordShowAudioQuality = MutableStateFlow(true)

    /** Reveals the presence-shape controls: status, activity type/name, buttons. */
    val discordAdvancedMode = MutableStateFlow(false)

    val discordStatus = MutableStateFlow("online")
    val discordActivityType = MutableStateFlow("listening")

    /** Overrides the "Listening to ___" line; empty means the app's own name. */
    val discordActivityName = MutableStateFlow("")

    val discordButton1Text = MutableStateFlow("")
    val discordButton1Visible = MutableStateFlow(true)
    val discordButton2Text = MutableStateFlow("")
    val discordButton2Visible = MutableStateFlow(true)

    /** The notice about what connecting an account actually does has been read. */
    val discordInfoDismissed = MutableStateFlow(false)

    /** Published by PlaybackService so the UI can open the system equalizer. */
    val audioSessionId = MutableStateFlow(0)

    /**
     * True only while a Automix transition that is actually *mixing* is
     * audible — one that beat-matched, cued the incoming track into its
     * arrangement, or rode a filter.
     *
     * Deliberately not "a crossfade is running". The fallback case, where
     * neither track was analysed in time and the incoming one starts from 0:00
     * under a plain equal-power fade, is exactly what this must stay dark for:
     * the whole point is that seeing it means the analysis landed and did
     * something a plain crossfade could not.
     */
    val smartMixInProgress = MutableStateFlow(false)

    /**
     * The Automix blend in flight — its progress and the beat it runs on — or
     * null between blends. Published by the crossfade controller every fade
     * tick; read it in draw, not in composition.
     */
    val smartMixBlend = MutableStateFlow<MixBlend?>(null)

    /** The Automix blend in flight laid out for the mix popup, or null between blends. */
    val smartMixView = MutableStateFlow<MixTransitionView?>(null)

    /** How far through [smartMixView]'s blend playback is, 0..1. Read it in draw. */
    val smartMixProgress = MutableStateFlow(0f)

    /**
     * The *next* Automix transition laid out for the mix popup, as the plan
     * stands right now — for a popup opened by hand from the player's menu
     * between blends. Only published while [mixViewOpen], and null whenever
     * [smartMixView] has a blend to show instead.
     */
    val smartMixPreview = MutableStateFlow<MixTransitionView?>(null)

    /** The mix popup is up. Written by the player; tells the crossfade controller someone is looking. */
    val mixViewOpen = MutableStateFlow(false)

    /**
     * True while a version switch is fetching and analysing the other cut
     * before playback actually moves. Drains into the loading bar drawn along
     * the scrubber itself — `ThinSlider.loading` — so the wait reads as work
     * in progress rather than as a player frozen on a version that is about to
     * change, and lights the toggle button's spinner through the half of the
     * switch that has nothing else showing.
     */
    val versionAlignmentInProgress = MutableStateFlow(false)

    /**
     * How much of the *upcoming* transition has been analysed, for stats for
     * nerds. Published by the crossfade controller, which is the only thing
     * that knows which two tracks the next transition is between.
     */
    val smartAnalysis = MutableStateFlow(SmartAnalysis())

    /**
     * Automix's detailed line for stats for nerds: each song's analysis while
     * it waits, then the planned mix (a loop mix's loops and tempo ramp, a
     * blend's length and stretch, or why the pair isn't beatmatched). Published
     * by the crossfade controller; null while Automix is off.
     */
    val automixDetail = MutableStateFlow<String?>(null)

    /**
     * Where on the *playing* track the next transition is planned to happen, as
     * fractions of its duration, or null when there is nothing worth drawing.
     *
     * Only published once both tracks are measured. Before that the planner is
     * still working from a fallback window that moves as evidence arrives, and
     * a marker that slides around the bar would be worse than no marker.
     */
    val smartTransitionWindow = MutableStateFlow<TransitionWindow?>(null)

    /**
     * A temporary cap on [effectiveAudioQuality], for as long as something other
     * than this phone's own speaker is playing — the BitChord watch app, whose
     * audio goes over a Bluetooth link that cannot keep up with lossless. Never
     * persisted, never shown: the listener's own settings are untouched, and
     * apply again the moment the phone takes the music back.
     */
    val streamCeilingOverride = MutableStateFlow<AudioQuality?>(null)

    /** The ceiling that applies to a stream started right now. */
    val effectiveAudioQuality: AudioQuality
        get() = ceilingFor(
            wifi = audioQualityWifi.value,
            cellular = audioQualityCellular.value,
            metered = meteredConnection.value,
            override = streamCeilingOverride.value,
        )

    /**
     * [effectiveAudioQuality] from values a caller already holds — a screen
     * that collected the four flows so it recomposes when any of them moves.
     */
    fun ceilingFor(
        wifi: AudioQuality,
        cellular: AudioQuality,
        metered: Boolean?,
        override: AudioQuality?,
    ): AudioQuality {
        val chosen = if (metered == true) cellular else wifi
        val cap = override ?: return chosen
        return if (chosen.ordinal > cap.ordinal) cap else chosen
    }

    /**
     * Whether a download may start on the connection in hand.
     *
     * A null [meteredConnection] means there is no active network, and that is
     * deliberately allowed through: a download with nothing to download over
     * fails on the network and says so, which is true, where refusing it here
     * would blame a Wi-Fi setting for an outage.
     */
    val downloadsAllowedNow: Boolean
        get() = !wifiOnlyDownloads.value || meteredConnection.value != true

    /**
     * [authStore] is the application's own, passed in rather than opened again:
     * each open of the encrypted store is a keystore round trip, and a second
     * one here was a measurable slice of cold start.
     */
    fun init(context: Context, authStore: AuthStore) {
        prefs = context.getSharedPreferences("bitchord_settings", Context.MODE_PRIVATE)
        this.authStore = authStore
        seedNewInstall(context)
        moveSecretsOutOfSettings()
        com.music.bitchord.data.spotify.LocalPlaylistStore.init(context)
        com.music.bitchord.data.YtPlaylistSync.init(context)
        com.music.bitchord.data.OfflinePlaylists.init(
            context,
            likedTitle = context.getString(com.music.bitchord.R.string.my_favorites),
        )
        com.music.bitchord.data.PlaylistLocalFiles.init(context)
        dev.auden.library.PlaylistNotes.init(context)
        readAll()
        watchConnection(context)
    }

    /**
     * Writes down the defaults that are only for someone new. A file with nothing in it is a new install: any earlier run
     * left its version and more in it, and so does a backup restored by the system. Written rather than read as a default,
     * so that nobody updating is moved to them, and so that a backup imported later brings its own look back.
     */
    private fun seedNewInstall(context: Context) {
        if (prefs.all.isNotEmpty()) return
        val editor = prefs.edit().putString(KEY_COVER_MODE, CoverMode.FOR_NEW_INSTALLS.name)
        if (DevicePreset.isFor(context)) editor.putLook(DevicePreset.recommended(context).applied(DeviceLook()))
        editor.apply()
    }

    /**
     * Re-reads every setting off disk.
     *
     * The one caller is an import ([Backup][com.music.bitchord.data.stats.Backup]),
     * which writes the whole preference file underneath these flows. Nothing
     * else in the app changes a preference without going through the setter
     * beside it, so nothing else has a reason to ask.
     *
     * Deliberately not re-registering the network callback: that watches the
     * device, not the preferences, and a second one would have both firing.
     */
    fun reload() {
        if (!this::prefs.isInitialized) return
        readAll()
    }

    fun setProxyConfig(config: ProxyConfig) {
        if (!this::prefs.isInitialized) return
        val normalized = config.normalized()
        val previous = proxyConfig
        putSecret(KEY_PROXY_PASSWORD, normalized.password)
        prefs.edit()
            .putBoolean(KEY_PROXY_ENABLED, normalized.enabled)
            .putString(KEY_PROXY_PROTOCOL, normalized.protocol.name)
            .putString(KEY_PROXY_HOST, normalized.host)
            .putInt(KEY_PROXY_PORT, normalized.port)
            .putString(KEY_PROXY_USERNAME, normalized.username)
            .apply()
        ProxyRouter.setGlobal(normalized)
        if (previous != normalized) Http.evictConnections()
        mutableProxyConfig.value = normalized
    }

    fun clearProxy() = setProxyConfig(ProxyConfig())

    /**
     * Credentials ([SECRETS]) live in [authStore]'s encrypted file, not this one: this file is in Android's
     * Auto Backup, so a scrobbler session key or the Spotify cookie kept here was copied to the cloud in plain
     * text and came back on any phone restored from it.
     *
     * Older versions kept them here, so they are moved once — and also after an Auto Backup restore from such
     * a version, which writes them back. A value already in the encrypted store wins: it is the one written since.
     */
    private fun moveSecretsOutOfSettings() {
        val stale = SECRETS.filter { prefs.contains(it) }
        if (stale.isEmpty()) return
        stale.forEach { key ->
            val value = prefs.getString(key, null)
            if (!value.isNullOrEmpty() && !authStore.hasSettingSecret(key)) {
                authStore.setSettingSecret(key, value)
            }
        }
        prefs.edit().apply { stale.forEach { remove(it) } }.apply()
    }

    private fun secret(key: String): String = authStore.settingSecret(key).orEmpty()

    private fun putSecret(key: String, value: String) = authStore.setSettingSecret(key, value)

    private fun readAll() {
        val config = ProxyConfig(
            enabled = prefs.getBoolean(KEY_PROXY_ENABLED, false),
            protocol = runCatching {
                ProxyProtocol.valueOf(prefs.getString(KEY_PROXY_PROTOCOL, null).orEmpty())
            }.getOrDefault(ProxyProtocol.HTTP),
            host = prefs.getString(KEY_PROXY_HOST, "").orEmpty(),
            port = prefs.getInt(KEY_PROXY_PORT, 0),
            username = prefs.getString(KEY_PROXY_USERNAME, "").orEmpty(),
            password = secret(KEY_PROXY_PASSWORD),
        )
        ProxyRouter.setGlobal(config)
        mutableProxyConfig.value = config
        migrateSingleQuality()
        audioQualityWifi.value = readQuality(KEY_QUALITY_WIFI)
        audioQualityCellular.value = readQuality(KEY_QUALITY_CELLULAR)
        upgradeLengthSlackSeconds.value = prefs.getInt(
            KEY_UPGRADE_LENGTH_SLACK_SECONDS,
            DEFAULT_UPGRADE_LENGTH_SLACK_SECONDS,
        ).coerceIn(MIN_UPGRADE_LENGTH_SLACK_SECONDS, MAX_UPGRADE_LENGTH_SLACK_SECONDS)
        migrateDownloadQuality()
        downloadQuality.value = readDownloadQuality()
        wifiOnlyDownloads.value = prefs.getBoolean(KEY_WIFI_ONLY_DOWNLOADS, true)
        exportDownloads.value = prefs.getBoolean(KEY_EXPORT_DOWNLOADS, false)
        downloadConcurrency.value = prefs.getInt(KEY_DOWNLOAD_CONCURRENCY, 4).coerceIn(1, 4)
        downloadTemplate.value = prefs.getString(KEY_DOWNLOAD_TEMPLATE, null)
            ?.takeIf(com.music.bitchord.download.DownloadLayout::valid)
            ?: com.music.bitchord.download.DownloadLayout.DEFAULT_TEMPLATE
        syncDownloadedPlaylists.value = prefs.getBoolean(KEY_SYNC_DOWNLOADED_PLAYLISTS, true)
        downloadCanvas.value = prefs.getBoolean(KEY_DOWNLOAD_CANVAS, false)
        ytMusicListens.value = prefs.getBoolean(KEY_YTMUSIC_LISTENS, false)
        downloadAnimatedCovers.value = prefs.getBoolean(KEY_DOWNLOAD_ANIMATED_COVERS, false)
        crossfadeSeconds.value = prefs.getInt(KEY_CROSSFADE, 0)
        smartFadeEnabled.value = prefs.getBoolean(KEY_SMART_FADE, false)
        hapticFeedbackEnabled.value = prefs.getBoolean(KEY_HAPTIC_FEEDBACK, true)
        HapticsSettings.enabled = hapticFeedbackEnabled.value
        automixTransition.value = MixChoice.entries.firstOrNull { it.name == prefs.getString(KEY_AUTOMIX_TRANSITION, null) }
            ?: MixChoice.AUTO
        automixPerformanceMode.value = runCatching {
            AutomixPerformanceMode.valueOf(
                prefs.getString(KEY_AUTOMIX_PERFORMANCE_MODE, null) ?: AutomixPerformanceMode.BALANCED.name,
            )
        }.getOrDefault(AutomixPerformanceMode.BALANCED)
        skipSilence.value = prefs.getBoolean(KEY_SKIP_SILENCE, false)
        outputPcmMode.value = runCatching {
            OutputPcmMode.valueOf(
                prefs.getString(KEY_OUTPUT_PCM_MODE, OutputPcmMode.PCM_16.name)
                    ?: OutputPcmMode.PCM_16.name,
            )
        }.getOrDefault(OutputPcmMode.PCM_16)
        preferUsbDac.value = prefs.getBoolean(KEY_PREFER_USB_DAC, false)
        bitPerfectMode.value = runCatching {
            BitPerfectMode.valueOf(prefs.getString(KEY_BIT_PERFECT_MODE, null) ?: BitPerfectMode.OFF.name)
        }.getOrDefault(BitPerfectMode.OFF)
        usbAllowFixedVolume.value = prefs.getBoolean(KEY_USB_ALLOW_FIXED_VOLUME, false)
        convertForLimitedDac.value = prefs.getBoolean(KEY_CONVERT_FOR_LIMITED_DAC, false)
        loudnessNormalization.value = prefs.getBoolean(KEY_LOUDNESS_NORMALIZATION, true)
        loudnessOffOnSpeaker.value = prefs.getBoolean(KEY_LOUDNESS_OFF_ON_SPEAKER, true)
        dolbyAtmos.value = prefs.getBoolean(KEY_DOLBY_ATMOS, true)
        directSourceStream.value = prefs.getBoolean(KEY_DIRECT_SOURCE_STREAM, false)
        youtubePremiumAudio.value = prefs.getBoolean(KEY_YOUTUBE_PREMIUM_AUDIO, false)
        offlineForced.value = prefs.getBoolean(KEY_OFFLINE_FORCED, false)
        // The offline mode's options start from their defaults once, whatever was chosen while they were being tried:
        // streaming off, lyrics on, offline Top Picks off, offline DJ only off.
        if (!prefs.getBoolean(KEY_OFFLINE_DEFAULTS_SET, false)) {
            prefs.edit()
                .remove(KEY_OFFLINE_STREAMING).remove(KEY_OFFLINE_LYRICS).remove(KEY_OFFLINE_TOP_PICKS).remove(KEY_OFFLINE_DJ)
                .putBoolean(KEY_OFFLINE_DEFAULTS_SET, true)
                .apply()
        }
        offlineStreaming.value = prefs.getBoolean(KEY_OFFLINE_STREAMING, false)
        offlineLyrics.value = prefs.getBoolean(KEY_OFFLINE_LYRICS, true)
        offlineTopPicks.value = prefs.getBoolean(KEY_OFFLINE_TOP_PICKS, false)
        offlineDj.value = prefs.getBoolean(KEY_OFFLINE_DJ, false)
        lyricsCardLogo.value = prefs.getBoolean(KEY_LYRICS_CARD_LOGO, true)
        spatialAudio.value = prefs.getBoolean(KEY_SPATIAL_AUDIO, false)
        equalizerEnabled.value = prefs.getBoolean(KEY_EQ_ENABLED, false)
        equalizerMode.value = runCatching {
            EqualizerMode.valueOf(prefs.getString(KEY_EQ_MODE, null) ?: EqualizerMode.DYNAMIC.name)
        }.getOrDefault(EqualizerMode.DYNAMIC)
        equalizerToneX.value = prefs.getInt(KEY_EQ_TONE_X, 0).coerceIn(-EqLayout.TONE_STEPS, EqLayout.TONE_STEPS)
        equalizerToneY.value = prefs.getInt(KEY_EQ_TONE_Y, 0).coerceIn(-EqLayout.TONE_STEPS, EqLayout.TONE_STEPS)
        equalizerFocused.value = prefs.getBoolean(KEY_EQ_FOCUSED, false)
        equalizerBalance.value = prefs.getFloat(KEY_EQ_BALANCE, 0f).coerceIn(-1f, 1f)
        equalizerBands.value = readEqualizerBands()
        equalizerPreset.value = EqualizerPreset.matching(equalizerBands.value)
        playbackSpeed.value = prefs.getFloat(KEY_SPEED, 1.0f)
        themeMode.value = runCatching {
            ThemeMode.valueOf(prefs.getString(KEY_THEME, null) ?: "SYSTEM")
        }.getOrDefault(ThemeMode.SYSTEM)
        // Before there were faces to choose, the setting held DEFAULT or LEGACY, the latter being the heavy weights.
        val savedFont = prefs.getString(KEY_APP_FONT, null)
        appFont.value = savedFont?.takeUnless { it == "DEFAULT" || it == "LEGACY" } ?: BuiltInFont.INTER.id
        appFontBold.value = prefs.getBoolean(KEY_APP_FONT_BOLD, savedFont == "LEGACY")
        autoplay.value = prefs.getBoolean(KEY_AUTOPLAY, true)
        shuffleEnabled.value = prefs.getBoolean(KEY_SHUFFLE_ENABLED, false)
        repeatMode.value = prefs.getInt(KEY_REPEAT_MODE, Player.REPEAT_MODE_OFF)
        showNerdStats.value = prefs.getBoolean(KEY_NERD_STATS, false)
        connectEnabled.value = prefs.getBoolean(KEY_CONNECT_ENABLED, true)
        connectPlayback.value = prefs.getBoolean(KEY_CONNECT_PLAYBACK, true)
        reduceAnimation.value = prefs.getBoolean(KEY_REDUCE_ANIMATION, false)
        // The old reactive switch answers until a motion has been picked: off was drifting, on was following.
        backdropMotion.value = runCatching {
            BackdropMotion.valueOf(prefs.getString(KEY_BACKDROP_MOTION, null).orEmpty())
        }.getOrElse {
            if (prefs.getBoolean(KEY_REACTIVE_BACKDROP, true)) BackdropMotion.REACTIVE else BackdropMotion.ANIMATED
        }
        onboardingComplete.value = prefs.getBoolean(KEY_ONBOARDING_COMPLETE, false)
        diwaliGreetingShown.value = prefs.getBoolean(KEY_DIWALI_GREETING_SHOWN, false)
        highPerformanceMode.value = prefs.getBoolean(KEY_HIGH_PERFORMANCE_MODE, false)
        performanceRefreshRate.value = normalizePerformanceRefreshRate(
            prefs.getInt(KEY_PERFORMANCE_REFRESH_RATE, DEFAULT_PERFORMANCE_REFRESH_RATE),
        )
        stopOnTaskRemoved.value = prefs.getBoolean(KEY_STOP_ON_TASK_REMOVED, true)
        hideVolumeBar.value = prefs.getBoolean(KEY_HIDE_VOLUME_BAR, false)
        autoPlayOnBluetoothConnection.value = prefs.getBoolean(KEY_AUTO_PLAY_ON_BLUETOOTH_CONNECTION, false)
        hidePlayerHandle.value = prefs.getBoolean(KEY_HIDE_PLAYER_HANDLE, false)
        keepScreenOn.value = prefs.getBoolean(KEY_KEEP_SCREEN_ON, false)
        hideMiniLyrics.value = prefs.getBoolean(KEY_HIDE_MINI_LYRICS, true)
        hideStatusBarInPlayer.value = prefs.getBoolean(KEY_HIDE_STATUS_BAR_IN_PLAYER, false)
        hideSongStatus.value = prefs.getBoolean(KEY_HIDE_SONG_STATUS, false)
        showQueueHistory.value = prefs.getBoolean(KEY_SHOW_QUEUE_HISTORY, false)
        swipeToPlayNext.value = prefs.getBoolean(KEY_SWIPE_TO_PLAY_NEXT, false)
        swipeCoverToSkip.value = prefs.getBoolean(KEY_SWIPE_COVER_TO_SKIP, true)
        dontRepeatSuggestions.value = prefs.getBoolean(KEY_DONT_REPEAT_SUGGESTIONS, false)
        preferMusicOnly.value = prefs.getBoolean(KEY_PREFER_MUSIC_ONLY, false)
        hideRecents.value = prefs.getBoolean(KEY_HIDE_RECENTS, false)
        hideHomeVideos.value = prefs.getBoolean(KEY_HIDE_HOME_VIDEOS, false)
        hideTopPicks.value = prefs.getBoolean(KEY_HIDE_TOP_PICKS, false)
        hideHomeMoods.value = prefs.getBoolean(KEY_HIDE_HOME_MOODS, false)
        squareVideoThumbnails.value = prefs.getBoolean(KEY_SQUARE_VIDEO_THUMBNAILS, false)
        VideoThumbnails.square = squareVideoThumbnails.value
        smartVersionAlignment.value = prefs.getBoolean(KEY_SMART_VERSION_ALIGNMENT, true)
        solidMaterial.value = prefs.getBoolean(KEY_REDUCE_BLUR, false)
        solidTransparency.value = prefs.getBoolean(KEY_SOLID_TRANSPARENCY, false)
        disableBlendEffects.value = prefs.getBoolean(KEY_DISABLE_BLEND_EFFECTS, false)
        glassOpacity.value = prefs.getFloat(KEY_GLASS_OPACITY, 0.9f).coerceIn(0f, 1.5f)
        glassStyle.value = prefs.getString(KEY_GLASS_STYLE, null)
            ?.let { name -> GlassStyle.entries.firstOrNull { it.name == name } } ?: GlassStyle.LIQUID
        lightGlass.value = prefs.getBoolean(KEY_LIGHT_GLASS, false)
        com.music.bitchord.ui.components.GlassChoice.style = glassStyle.value
        glassAccentTint.value = prefs.getBoolean(KEY_GLASS_ACCENT_TINT, false)
        betaUpdates.value = prefs.getBoolean(KEY_BETA_UPDATES, '-' in com.music.bitchord.BuildConfig.VERSION_NAME)
        com.music.bitchord.ui.components.GlassTint.on = glassAccentTint.value
        showDjTab.value = prefs.getBoolean(KEY_SHOW_DJ_TAB, true)
        showLibraryStats.value = prefs.getBoolean(KEY_SHOW_LIBRARY_STATS, false)
        recentSources.value = runCatching {
            val array = org.json.JSONArray(prefs.getString(KEY_RECENT_SOURCES, "[]"))
            (0 until array.length()).mapNotNull { i ->
                val o = array.getJSONObject(i)
                val id = o.optString("id").takeIf { it.isNotBlank() } ?: return@mapNotNull null
                // The device-music and cache folders are gone from the Library (Downloads holds them) unless they were asked back.
                if ((id == "local:all" || id == "local:cache") && !separateLocalFolders.value) return@mapNotNull null
                RecentSource(id, o.optString("title"), o.optString("thumb").takeIf { it.isNotBlank() }, o.optLong("at", 0L))
            }
        }.getOrDefault(emptyList())
        libraryLinkOrder.value = prefs.getString(KEY_LIBRARY_LINK_ORDER, null)?.split(",")?.filter { it.isNotBlank() }.orEmpty()
        libraryHiddenLinks.value = prefs.getString(KEY_LIBRARY_HIDDEN_LINKS, null)?.split(",")?.filter { it.isNotBlank() }?.toSet().orEmpty()
        libraryRecentsMode.value = com.music.bitchord.ui.screens.LibraryRecentsMode.entries
            .firstOrNull { it.name == prefs.getString(KEY_LIBRARY_RECENTS_MODE, null) }
            ?: com.music.bitchord.ui.screens.LibraryRecentsMode.RECENTS
        lyricsBlur.value = prefs.getBoolean(KEY_LYRICS_BLUR, true)
        lyricsBlurAmount.value = prefs.getInt(KEY_LYRICS_BLUR_AMOUNT, DEFAULT_LYRICS_BLUR_AMOUNT).coerceIn(0, 100)
        accentColor.value = com.music.bitchord.ui.components.AccentChoice.fromKey(prefs.getString(KEY_ACCENT_COLOR, null))
        com.music.bitchord.ui.components.AppAccent.set(accentColor.value)
        com.music.bitchord.ui.components.GlassTint.accent = accentColor.value
        lyricsOffsetMs.value = prefs.getInt(KEY_LYRICS_OFFSET_MS, 0)
            .coerceIn(MIN_LYRICS_OFFSET_MS, MAX_LYRICS_OFFSET_MS)
        translationLanguage.value = prefs.getString(KEY_TRANSLATION_LANGUAGE, "").orEmpty()
        if (highPerformanceMode.value) {
            reduceAnimation.value = false
            solidMaterial.value = false
        }
        applyMaterial()
        animatedCanvas.value = prefs.getBoolean(KEY_ANIMATED_CANVAS, true)
        backgroundVideo.value = prefs.getBoolean(KEY_BACKGROUND_VIDEO, animatedCanvas.value)
        anyCanvas.value = animatedCanvas.value || backgroundVideo.value
        canvasOverCellular.value = prefs.getBoolean(KEY_CANVAS_OVER_CELLULAR, false)
        spotifyCanvasAutoHide.value = prefs.getBoolean(KEY_SPOTIFY_CANVAS_AUTO_HIDE, true)
        prioritizeSpotifyCanvas.value = prefs.getBoolean(KEY_PRIORITIZE_SPOTIFY_CANVAS, false)
        signatureApiEnabled.value = prefs.getBoolean(KEY_SIGNATURE_API_ENABLED, false)
        signatureApiUrl.value = normalizeSignatureApiUrl(prefs.getString(KEY_SIGNATURE_API_URL, "").orEmpty())
        // The old full-screen switch answers until a mode has been picked.
        coverMode.value = CoverMode.of(prefs.getString(KEY_COVER_MODE, null), prefs.getBoolean(KEY_FULL_BLEED_ARTWORK, true))
        homeLocalShelves.value = prefs.getStringSet(KEY_HOME_LOCAL_SHELVES, null)?.toSet()
            ?: dev.auden.home.LocalShelfKind.entries.map { it.name }.toSet()
        djVoice.value = prefs.getBoolean(KEY_DJ_VOICE, true)
        djChatty.value = prefs.getBoolean(KEY_DJ_CHATTY, false)
        djLanguage.value = prefs.getString(KEY_DJ_LANGUAGE, null)?.takeIf { it == "es" || it == "en" } ?: djLanguage.value
        djBlockSize.value = prefs.getInt(KEY_DJ_BLOCK_SIZE, 8).coerceIn(5, 12)
        homeLocalWeight.value = prefs.getInt(KEY_HOME_LOCAL_WEIGHT, dev.auden.home.HomeSettings.DEFAULT_WEIGHT).coerceIn(0, 100)
        fullBleedDetailArtwork.value = prefs.getBoolean(KEY_FULL_BLEED_DETAIL_ARTWORK, false)
        // The old legacy mesh switch answers until a theme has been picked.
        playerTheme.value = runCatching {
            PlayerTheme.valueOf(prefs.getString(KEY_PLAYER_THEME, null).orEmpty())
        }.getOrElse {
            if (prefs.getBoolean(KEY_LEGACY_MESH_GRADIENT, false)) PlayerTheme.LEGACY else PlayerTheme.DEFAULT
        }
        lastPlayerScreen.value = runCatching {
            LastPlayerScreen.valueOf(
                prefs.getString(KEY_LAST_PLAYER_SCREEN, null) ?: LastPlayerScreen.MAIN.name,
            )
        }.getOrDefault(LastPlayerScreen.MAIN)
        syncedLyrics.value = prefs.getBoolean(KEY_SYNCED_LYRICS, true)
        lyricsSources.value = readLyricsSources()
        lyricsDownloadExtras.value = (prefs.getString(KEY_LYRICS_DOWNLOAD_EXTRAS, null) ?: "")
            .split(',').mapNotNull { name -> LyricsSource.entries.firstOrNull { it.name == name } }.toSet()
        lyricsSourceOrder.value = readLyricsSourceOrder()
        lyricsFavorites.value = LyricsFavorites.decode(prefs.getString(KEY_LYRICS_FAVORITES, null))
        prioritizeSyllableSync.value = prefs.getBoolean(KEY_PRIORITIZE_SYLLABLE_SYNC, false)
        audioCacheLimitBytes.value = clampCacheLimit(prefs.getLong(KEY_CACHE_LIMIT, DEFAULT_CACHE_LIMIT_BYTES))
        showCacheFolder.value = prefs.getBoolean(KEY_SHOW_CACHE_FOLDER, false)
        lastfmEnabled.value = prefs.getBoolean(KEY_LASTFM_ENABLED, false)
        lastfmUsername.value = prefs.getString(KEY_LASTFM_USERNAME, "").orEmpty()
        lastfmSessionKey.value = secret(KEY_LASTFM_SESSION_KEY)
        lastfmApiKey.value = secret(KEY_LASTFM_API_KEY).ifBlank { BuildConfig.LASTFM_API_KEY }
        lastfmSecret.value = secret(KEY_LASTFM_SECRET).ifBlank { BuildConfig.LASTFM_SECRET }
        lastfmEndpoint.value = prefs.getString(KEY_LASTFM_ENDPOINT, "").orEmpty()
        lastfmScrobbleEnabled.value = prefs.getBoolean(KEY_LASTFM_SCROBBLE_ENABLED, false)
        lastfmNowPlaying.value = prefs.getBoolean(KEY_LASTFM_NOW_PLAYING, false) && lastfmScrobbleEnabled.value
        lastfmPrimaryArtistOnly.value = prefs.getBoolean(KEY_LASTFM_PRIMARY_ARTIST_ONLY, false)
        scrobbleMinDuration.value = prefs.getInt(KEY_SCROBBLE_MIN_DURATION, 30)
        scrobbleDelayPercent.value = prefs.getFloat(KEY_SCROBBLE_DELAY_PERCENT, 0.5f)
        scrobbleDelaySeconds.value = prefs.getInt(KEY_SCROBBLE_DELAY_SECONDS, 180)
        listenBrainzEnabled.value = prefs.getBoolean(KEY_LISTENBRAINZ_ENABLED, false)
        listenBrainzToken.value = secret(KEY_LISTENBRAINZ_TOKEN)
        listenBrainzPrimaryArtistOnly.value = prefs.getBoolean(KEY_LISTENBRAINZ_PRIMARY_ARTIST_ONLY, false)
        resonanceEnabled.value = prefs.getBoolean(KEY_RESONANCE_ENABLED, false)
        resonanceServer.value = prefs.getString(KEY_RESONANCE_SERVER, "").orEmpty()
        resonanceUsername.value = prefs.getString(KEY_RESONANCE_USERNAME, "").orEmpty()
        resonanceApiKey.value = secret(KEY_RESONANCE_API_KEY)
        resonancePrimaryArtistOnly.value = prefs.getBoolean(KEY_RESONANCE_PRIMARY_ARTIST_ONLY, false)
        resonanceThresholdPercent.value = prefs.getInt(
            KEY_RESONANCE_THRESHOLD_PERCENT,
            DEFAULT_RESONANCE_THRESHOLD_PERCENT,
        ).coerceIn(MIN_RESONANCE_THRESHOLD_PERCENT, MAX_RESONANCE_THRESHOLD_PERCENT)
        spotifySpdcToken.value = secret(KEY_SPOTIFY_SPDC_TOKEN)
        spotifyAccountId.value = prefs.getString(KEY_SPOTIFY_ACCOUNT_ID, "").orEmpty()
        replayGenres.value = prefs.getBoolean(KEY_REPLAY_GENRES, true)
        filterNonMusicAudio.value = prefs.getBoolean(KEY_FILTER_NON_MUSIC_AUDIO, true)
        localMusicSort.value = readLocalMusicSort(KEY_LOCAL_MUSIC_SORT)
        downloadedMusicSort.value = readLocalMusicSort(KEY_DOWNLOADED_MUSIC_SORT)
        localMusicViewType.value = readLibraryViewType(KEY_LOCAL_MUSIC_VIEW_TYPE)
        downloadedMusicViewType.value = readLibraryViewType(KEY_DOWNLOADED_MUSIC_VIEW_TYPE)
        downloadsTechnical.value = prefs.getBoolean(KEY_DOWNLOADS_TECHNICAL, false)
        separateLocalFolders.value = prefs.getBoolean(KEY_SEPARATE_LOCAL_FOLDERS, false)
        filterLocalMusic.value = prefs.getBoolean(KEY_FILTER_LOCAL_MUSIC, false)
        downloadsSources.value = prefs.getString(KEY_DOWNLOADS_SOURCES, null)
            ?.split(",")?.mapNotNull { name -> DownloadsSource.entries.firstOrNull { it.name == name } }?.toSet()
            ?.takeIf { it.isNotEmpty() } ?: DEFAULT_DOWNLOADS_SOURCES
        librarySectionViewType.value = readLibraryViewType(KEY_LIBRARY_SECTION_VIEW_TYPE)
        librarySort.value = prefs.getString(KEY_LIBRARY_SORT, null)
            ?.let { saved -> LibrarySort.entries.firstOrNull { it.name == saved } }
            ?: LibrarySort.DEFAULT
        detailSongSorts.value = readDetailSongSorts()
        localMusicFolderUri.value = prefs.getString(KEY_LOCAL_MUSIC_FOLDER_URI, "").orEmpty()
        webdavUrl.value = prefs.getString(KEY_WEBDAV_URL, "").orEmpty()
        webdavUsername.value = prefs.getString(KEY_WEBDAV_USERNAME, "").orEmpty()
        webdavPassword.value = authStore.webdavPassword.orEmpty()
        smbHost.value = prefs.getString(KEY_SMB_HOST, "").orEmpty()
        smbShare.value = prefs.getString(KEY_SMB_SHARE, "").orEmpty()
        smbBasePath.value = prefs.getString(KEY_SMB_BASE_PATH, "").orEmpty()
        smbUsername.value = prefs.getString(KEY_SMB_USERNAME, "").orEmpty()
        smbPassword.value = authStore.smbPassword.orEmpty()
        com.music.bitchord.data.smb.SmbAuth.update(
            smbHost.value,
            smbShare.value,
            smbBasePath.value,
            smbUsername.value,
            smbPassword.value,
        )
        com.music.bitchord.data.webdav.WebDavAuth.update(
            webdavUrl.value,
            webdavUsername.value,
            webdavPassword.value,
        )
        pinnedPlaylists.value = readPinnedPlaylists()
        autoRefreshPlaylists.value = prefs.getString(KEY_AUTO_REFRESH_PLAYLISTS, null)?.split(",")?.filter { it.isNotBlank() }?.toSet().orEmpty()
        discordToken.value = authStore.discordToken.orEmpty()
        discordUsername.value = prefs.getString(KEY_DISCORD_USERNAME, "").orEmpty()
        discordName.value = prefs.getString(KEY_DISCORD_NAME, "").orEmpty()
        discordAvatar.value = prefs.getString(KEY_DISCORD_AVATAR, "").orEmpty()
        discordRpcEnabled.value = prefs.getBoolean(KEY_DISCORD_RPC_ENABLED, true)
        discordUseDetails.value = prefs.getBoolean(KEY_DISCORD_USE_DETAILS, false)
        discordShowAudioQuality.value = prefs.getBoolean(KEY_DISCORD_SHOW_AUDIO_QUALITY, true)
        discordAdvancedMode.value = prefs.getBoolean(KEY_DISCORD_ADVANCED_MODE, false)
        discordStatus.value = prefs.getString(KEY_DISCORD_STATUS, "online").orEmpty()
        discordActivityType.value = prefs.getString(KEY_DISCORD_ACTIVITY_TYPE, "listening").orEmpty()
        discordActivityName.value = prefs.getString(KEY_DISCORD_ACTIVITY_NAME, "").orEmpty()
        discordButton1Text.value = prefs.getString(KEY_DISCORD_BUTTON_1_TEXT, "").orEmpty()
        discordButton1Visible.value = prefs.getBoolean(KEY_DISCORD_BUTTON_1_VISIBLE, true)
        discordButton2Text.value = prefs.getString(KEY_DISCORD_BUTTON_2_TEXT, "").orEmpty()
        discordButton2Visible.value = prefs.getBoolean(KEY_DISCORD_BUTTON_2_VISIBLE, true)
        discordInfoDismissed.value = prefs.getBoolean(KEY_DISCORD_INFO_DISMISSED, false)
    }

    /**
     * True the first time this is called after [currentVersionCode] rises above
     * whatever was last recorded — i.e. once per update, on the first launch
     * after it installs. A fresh install has nothing to compare against, so
     * the very first call seeds the stored value from [currentVersionCode]
     * rather than reporting an update.
     *
     * BitChord ships sideloaded (see [com.music.bitchord.data.AppUpdateChecker]),
     * so installing a new APK over the old one is the only "update" there is —
     * app data, this pref included, survives it exactly like a Play Store
     * update. Call once per process start, before anything reads a cache that
     * an update should invalidate.
     */
    fun consumeVersionUpdate(currentVersionCode: Int): Boolean {
        val last = prefs.getInt(KEY_LAST_VERSION_CODE, currentVersionCode)
        if (last != currentVersionCode) {
            prefs.edit().putInt(KEY_LAST_VERSION_CODE, currentVersionCode).apply()
        }
        return currentVersionCode > last
    }

    /**
     * A ceiling saved when there was only one applies to both connections.
     * Someone who picked Low to protect a data plan would not thank us for
     * quietly putting Wi-Fi *and* mobile back on High.
     */
    private fun migrateSingleQuality() {
        val legacy = prefs.getString(KEY_QUALITY_LEGACY, null) ?: return
        prefs.edit()
            .putString(KEY_QUALITY_WIFI, legacy)
            .putString(KEY_QUALITY_CELLULAR, legacy)
            .remove(KEY_QUALITY_LEGACY)
            .apply()
    }

    private fun readQuality(key: String): AudioQuality {
        val stored = prefs.getString(key, null) ?: return AudioQuality.LOSSLESS
        return runCatching { AudioQuality.valueOf(stored) }.getOrDefault(AudioQuality.LOSSLESS)
    }

    /**
     * Write down what the download path was already doing, before it starts
     * being asked instead.
     *
     * Download quality used to be derived rather than chosen: a lossless copy
     * was kept when `SourceResolver.requestForNow()` said Lossless, which meant
     * a download quietly turned on the lossless preference and off again with
     * it. Someone who switched that off on the Sources screen was getting AAC
     * downloads on purpose, and defaulting them to Lossless now would answer a
     * question they had already answered — with thirty-five megabytes a track.
     *
     * The ceilings are deliberately *not* consulted. They were only in that
     * derivation because there was nowhere else to say "not on mobile data",
     * and [wifiOnlyDownloads] is now where that is said.
     */
    private fun migrateDownloadQuality() {
        if (prefs.contains(KEY_QUALITY_DOWNLOAD)) return
        // Was derived from the old `losslessAudio` switch, which defaulted to
        // on; LOSSLESS is what that produced for all but the few installs that
        // had turned it off, and is the default a fresh install gets anyway.
        prefs.edit().putString(KEY_QUALITY_DOWNLOAD, DownloadQuality.LOSSLESS.name).apply()
    }

    private fun readDownloadQuality(): DownloadQuality {
        val stored = prefs.getString(KEY_QUALITY_DOWNLOAD, null) ?: return DownloadQuality.LOSSLESS
        return runCatching { DownloadQuality.valueOf(stored) }.getOrDefault(DownloadQuality.LOSSLESS)
    }

    /**
     * Track the active network so [effectiveAudioQuality] can answer without
     * touching ConnectivityManager. Stream resolution happens off the main
     * thread mid-playback; a callback keeps that lookup off the hot path and
     * lets the settings page show which ceiling is currently in force.
     */
    private fun watchConnection(context: Context) {
        val manager = context.getSystemService(ConnectivityManager::class.java) ?: return
        val refresh = {
            meteredConnection.value = runCatching {
                if (manager.activeNetwork == null) null else manager.isActiveNetworkMetered
            }.getOrNull()
        }
        refresh()
        runCatching {
            manager.registerDefaultNetworkCallback(
                object : ConnectivityManager.NetworkCallback() {
                    override fun onAvailable(network: Network) = refresh()
                    override fun onLost(network: Network) = refresh()
                    override fun onCapabilitiesChanged(
                        network: Network,
                        capabilities: NetworkCapabilities,
                    ) = refresh()
                },
            )
        }
    }

    fun setAutoplay(value: Boolean) {
        autoplay.value = value
        prefs.edit().putBoolean(KEY_AUTOPLAY, value).apply()
    }

    fun setShuffleEnabled(value: Boolean) {
        shuffleEnabled.value = value
        prefs.edit().putBoolean(KEY_SHUFFLE_ENABLED, value).apply()
    }

    fun setRepeatMode(value: Int) {
        repeatMode.value = value
        prefs.edit().putInt(KEY_REPEAT_MODE, value).apply()
    }

    fun setAudioQualityWifi(value: AudioQuality) {
        audioQualityWifi.value = value
        prefs.edit().putString(KEY_QUALITY_WIFI, value.name).apply()
    }

    fun setAudioQualityCellular(value: AudioQuality) {
        audioQualityCellular.value = value
        prefs.edit().putString(KEY_QUALITY_CELLULAR, value.name).apply()
    }

    fun setUpgradeLengthSlackSeconds(value: Int) {
        val normalized = value.coerceIn(
            MIN_UPGRADE_LENGTH_SLACK_SECONDS,
            MAX_UPGRADE_LENGTH_SLACK_SECONDS,
        )
        upgradeLengthSlackSeconds.value = normalized
        prefs.edit().putInt(KEY_UPGRADE_LENGTH_SLACK_SECONDS, normalized).apply()
    }

    fun setDownloadQuality(value: DownloadQuality) {
        downloadQuality.value = value
        prefs.edit().putString(KEY_QUALITY_DOWNLOAD, value.name).apply()
    }

    fun setWifiOnlyDownloads(value: Boolean) {
        wifiOnlyDownloads.value = value
        prefs.edit().putBoolean(KEY_WIFI_ONLY_DOWNLOADS, value).apply()
    }

    fun setCrossfadeSeconds(value: Int) {
        if (value != crossfadeSeconds.value) SharedMix.tell(ConnectMix(crossfade = value))
        writeCrossfade(value)
    }

    private fun writeCrossfade(value: Int) {
        crossfadeSeconds.value = value
        prefs.edit().putInt(KEY_CROSSFADE, value).apply()
    }

    /**
     * Turning Automix on needs its engine, which is not in the APK: without it this raises the offer to download it
     * (see [com.music.bitchord.playback.smart.AutomixEngine]) and leaves Automix off, and the engine turns it on itself
     * when it arrives. [force] is for the engine's own calls.
     */
    fun setSmartFadeEnabled(value: Boolean, force: Boolean = false) {
        // While mirroring, the switch is the playing device's: it is told, and a phone without the engine neither raises
        // the offer nor changes its own setting.
        if (!force && SharedMix.tell(ConnectMix(on = value))) {
            if (com.music.bitchord.playback.smart.AutomixEngine.isReady) writeSmartFade(value)
            return
        }
        if (value && !force && !com.music.bitchord.playback.smart.AutomixEngine.requestOn()) return
        writeSmartFade(value)
    }

    private fun writeSmartFade(value: Boolean) {
        smartFadeEnabled.value = value
        prefs.edit().putBoolean(KEY_SMART_FADE, value).apply()
    }

    fun setHapticFeedbackEnabled(value: Boolean) {
        hapticFeedbackEnabled.value = value
        HapticsSettings.enabled = value
        prefs.edit().putBoolean(KEY_HAPTIC_FEEDBACK, value).apply()
    }

    fun setAutomixPerformanceMode(value: AutomixPerformanceMode) {
        automixPerformanceMode.value = value
        prefs.edit().putString(KEY_AUTOMIX_PERFORMANCE_MODE, value.name).apply()
    }

    fun setAutomixTransition(value: MixChoice) {
        SharedMix.tell(ConnectMix(transition = value.name))
        writeAutomixTransition(value)
    }

    /** Another device's AutoMix settings, written here and never sent back. */
    fun adoptMix(change: ConnectMix) {
        val own = ConnectMix(smartFadeEnabled.value, automixTransition.value.name, crossfadeSeconds.value)
        val write = adoptedMix(change, own, com.music.bitchord.playback.smart.AutomixEngine.isReady)
        write.on?.let(::writeSmartFade)
        write.transition?.let { writeAutomixTransition(MixChoice.valueOf(it)) }
        write.crossfade?.let(::writeCrossfade)
    }

    private fun writeAutomixTransition(value: MixChoice) {
        automixTransition.value = value
        // The last word: one chosen before for the pair coming up no longer stands.
        pairMix.value = null
        prefs.edit().putString(KEY_AUTOMIX_TRANSITION, value.name).apply()
    }

    fun setSkipSilence(value: Boolean) {
        skipSilence.value = value
        prefs.edit().putBoolean(KEY_SKIP_SILENCE, value).apply()
    }

    fun setDolbyAtmos(value: Boolean) {
        dolbyAtmos.value = value
        prefs.edit().putBoolean(KEY_DOLBY_ATMOS, value).apply()
    }

    fun setOfflineStreaming(value: Boolean) {
        offlineStreaming.value = value
        prefs.edit().putBoolean(KEY_OFFLINE_STREAMING, value).apply()
    }

    fun setOfflineLyrics(value: Boolean) {
        offlineLyrics.value = value
        prefs.edit().putBoolean(KEY_OFFLINE_LYRICS, value).apply()
    }

    fun setOfflineTopPicks(value: Boolean) {
        offlineTopPicks.value = value
        prefs.edit().putBoolean(KEY_OFFLINE_TOP_PICKS, value).apply()
    }

    fun setOfflineDj(value: Boolean) {
        offlineDj.value = value
        prefs.edit().putBoolean(KEY_OFFLINE_DJ, value).apply()
    }

    fun setOfflineForced(value: Boolean) {
        offlineForced.value = value
        prefs.edit().putBoolean(KEY_OFFLINE_FORCED, value).apply()
    }

    fun setYoutubePremiumAudio(value: Boolean) {
        youtubePremiumAudio.value = value
        prefs.edit().putBoolean(KEY_YOUTUBE_PREMIUM_AUDIO, value).apply()
        // Remembered URLs were picked under the old route; the next play asks again.
        com.music.bitchord.data.innertube.StreamResolver.forgetResolved()
    }

    fun setDirectSourceStream(value: Boolean) {
        directSourceStream.value = value
        prefs.edit().putBoolean(KEY_DIRECT_SOURCE_STREAM, value).apply()
    }

    fun setSpatialAudio(value: Boolean) {
        spatialAudio.value = value
        prefs.edit().putBoolean(KEY_SPATIAL_AUDIO, value).apply()
    }

    fun setEqualizerEnabled(value: Boolean) {
        equalizerEnabled.value = value
        prefs.edit().putBoolean(KEY_EQ_ENABLED, value).apply()
    }

    fun setEqualizerMode(value: EqualizerMode) {
        equalizerMode.value = value
        prefs.edit().putString(KEY_EQ_MODE, value.name).apply()
    }

    fun setEqualizerTone(x: Int, y: Int) {
        val steps = EqLayout.TONE_STEPS
        val clampedX = x.coerceIn(-steps, steps)
        val clampedY = y.coerceIn(-steps, steps)
        equalizerToneX.value = clampedX
        equalizerToneY.value = clampedY
        prefs.edit().putInt(KEY_EQ_TONE_X, clampedX).putInt(KEY_EQ_TONE_Y, clampedY).apply()
    }

    fun setEqualizerFocused(value: Boolean) {
        equalizerFocused.value = value
        prefs.edit().putBoolean(KEY_EQ_FOCUSED, value).apply()
    }

    fun setEqualizerBalance(value: Float) {
        val clamped = value.coerceIn(-1f, 1f)
        equalizerBalance.value = clamped
        prefs.edit().putFloat(KEY_EQ_BALANCE, clamped).apply()
    }

    /**
     * Writes the manual tab's seven gains, and renames the preset row to suit.
     *
     * Stored as text rather than seven keys of their own so that a backup
     * carries them: [exportPrefs] copies the preference file as it stands, and
     * one string is one thing to keep in step rather than seven.
     */
    fun setEqualizerBands(values: List<Float>) {
        val clamped = List(EqLayout.MANUAL_COUNT) {
            values.getOrElse(it) { 0f }.coerceIn(-EqLayout.MANUAL_RANGE_DB, EqLayout.MANUAL_RANGE_DB)
        }
        equalizerBands.value = clamped
        equalizerPreset.value = EqualizerPreset.matching(clamped)
        prefs.edit().putString(KEY_EQ_BANDS, clamped.joinToString(",")).apply()
    }

    /** Applies a preset's curve. [EqualizerPreset.CUSTOM] carries none, so it does nothing. */
    fun setEqualizerPreset(preset: EqualizerPreset) {
        if (preset == EqualizerPreset.CUSTOM) return
        setEqualizerBands(preset.bands)
    }

    private fun readEqualizerBands(): List<Float> {
        val stored = prefs.getString(KEY_EQ_BANDS, null)
            ?.split(",")
            ?.mapNotNull { it.trim().toFloatOrNull() }
            .orEmpty()
        // Padded rather than rejected: a backup written by a build with a
        // different number of bands should restore the ones it does have.
        return List(EqLayout.MANUAL_COUNT) {
            stored.getOrElse(it) { 0f }.coerceIn(-EqLayout.MANUAL_RANGE_DB, EqLayout.MANUAL_RANGE_DB)
        }
    }

    fun setPlaybackSpeed(value: Float) {
        playbackSpeed.value = value
        prefs.edit().putFloat(KEY_SPEED, value).apply()
    }

    fun setShowNerdStats(value: Boolean) {
        showNerdStats.value = value
        prefs.edit().putBoolean(KEY_NERD_STATS, value).apply()
    }

    fun setConnectEnabled(value: Boolean) {
        connectEnabled.value = value
        prefs.edit().putBoolean(KEY_CONNECT_ENABLED, value).apply()
    }

    fun setConnectPlayback(value: Boolean) {
        connectPlayback.value = value
        prefs.edit().putBoolean(KEY_CONNECT_PLAYBACK, value).apply()
    }

    fun setThemeMode(value: ThemeMode) {
        themeMode.value = value
        prefs.edit().putString(KEY_THEME, value.name).apply()
    }

    fun setAppFontBold(value: Boolean) {
        appFontBold.value = value
        prefs.edit().putBoolean(KEY_APP_FONT_BOLD, value).apply()
    }

    fun setAppFont(id: String) {
        appFont.value = id
        // Written with it, so that a saved LEGACY is not read as "bold" again once the face has been changed.
        prefs.edit().putString(KEY_APP_FONT, id).putBoolean(KEY_APP_FONT_BOLD, appFontBold.value).apply()
    }

    fun setBackdropMotion(value: BackdropMotion) {
        backdropMotion.value = value
        prefs.edit().putString(KEY_BACKDROP_MOTION, value.name).apply()
    }

    fun setReduceAnimation(value: Boolean) {
        reduceAnimation.value = value
        if (value) highPerformanceMode.value = false
        val editor = prefs.edit().putBoolean(KEY_REDUCE_ANIMATION, value)
        if (value) editor.putBoolean(KEY_HIGH_PERFORMANCE_MODE, false)
        editor.apply()
    }

    fun setOnboardingComplete() {
        onboardingComplete.value = true
        prefs.edit().putBoolean(KEY_ONBOARDING_COMPLETE, true).apply()
    }

    fun setDiwaliGreetingShown() {
        diwaliGreetingShown.value = true
        prefs.edit().putBoolean(KEY_DIWALI_GREETING_SHOWN, true).apply()
    }

    fun setStopOnTaskRemoved(value: Boolean) {
        stopOnTaskRemoved.value = value
        prefs.edit().putBoolean(KEY_STOP_ON_TASK_REMOVED, value).apply()
    }

    fun setHideVolumeBar(value: Boolean) {
        hideVolumeBar.value = value
        prefs.edit().putBoolean(KEY_HIDE_VOLUME_BAR, value).apply()
    }

    fun setHidePlayerHandle(value: Boolean) {
        hidePlayerHandle.value = value
        prefs.edit().putBoolean(KEY_HIDE_PLAYER_HANDLE, value).apply()
    }

    fun setAutoPlayOnBluetoothConnection(value: Boolean) {
        autoPlayOnBluetoothConnection.value = value
        prefs.edit().putBoolean(KEY_AUTO_PLAY_ON_BLUETOOTH_CONNECTION, value).apply()
    }

    fun setKeepScreenOn(value: Boolean) {
        keepScreenOn.value = value
        prefs.edit().putBoolean(KEY_KEEP_SCREEN_ON, value).apply()
    }

    fun setHideMiniLyrics(value: Boolean) {
        hideMiniLyrics.value = value
        prefs.edit().putBoolean(KEY_HIDE_MINI_LYRICS, value).apply()
    }

    fun setHideStatusBarInPlayer(value: Boolean) {
        hideStatusBarInPlayer.value = value
        prefs.edit().putBoolean(KEY_HIDE_STATUS_BAR_IN_PLAYER, value).apply()
    }

    fun setHideSongStatus(value: Boolean) {
        hideSongStatus.value = value
        prefs.edit().putBoolean(KEY_HIDE_SONG_STATUS, value).apply()
    }

    fun setLyricsCardLogo(value: Boolean) {
        lyricsCardLogo.value = value
        prefs.edit().putBoolean(KEY_LYRICS_CARD_LOGO, value).apply()
    }

    fun setShowQueueHistory(value: Boolean) {
        showQueueHistory.value = value
        prefs.edit().putBoolean(KEY_SHOW_QUEUE_HISTORY, value).apply()
    }

    fun setSwipeCoverToSkip(value: Boolean) {
        swipeCoverToSkip.value = value
        prefs.edit().putBoolean(KEY_SWIPE_COVER_TO_SKIP, value).apply()
    }

    fun setSwipeToPlayNext(value: Boolean) {
        swipeToPlayNext.value = value
        prefs.edit().putBoolean(KEY_SWIPE_TO_PLAY_NEXT, value).apply()
    }

    fun setDontRepeatSuggestions(value: Boolean) {
        dontRepeatSuggestions.value = value
        prefs.edit().putBoolean(KEY_DONT_REPEAT_SUGGESTIONS, value).apply()
    }

    fun setPreferMusicOnly(value: Boolean) {
        preferMusicOnly.value = value
        prefs.edit().putBoolean(KEY_PREFER_MUSIC_ONLY, value).apply()
    }

    fun setHideRecents(value: Boolean) {
        hideRecents.value = value
        prefs.edit().putBoolean(KEY_HIDE_RECENTS, value).apply()
    }

    fun setHideHomeVideos(value: Boolean) {
        hideHomeVideos.value = value
        prefs.edit().putBoolean(KEY_HIDE_HOME_VIDEOS, value).apply()
    }

    fun setHideTopPicks(value: Boolean) {
        hideTopPicks.value = value
        prefs.edit().putBoolean(KEY_HIDE_TOP_PICKS, value).apply()
    }

    fun setHideHomeMoods(value: Boolean) {
        hideHomeMoods.value = value
        prefs.edit().putBoolean(KEY_HIDE_HOME_MOODS, value).apply()
    }

    fun setSquareVideoThumbnails(value: Boolean) {
        squareVideoThumbnails.value = value
        VideoThumbnails.square = value
        prefs.edit().putBoolean(KEY_SQUARE_VIDEO_THUMBNAILS, value).apply()
    }

    fun setSmartVersionAlignment(value: Boolean) {
        smartVersionAlignment.value = value
        prefs.edit().putBoolean(KEY_SMART_VERSION_ALIGNMENT, value).apply()
    }

    fun setDisableBlendEffects(value: Boolean) {
        disableBlendEffects.value = value
        prefs.edit().putBoolean(KEY_DISABLE_BLEND_EFFECTS, value).apply()
    }

    /** The material, as everything that draws or records for it reads it. */
    private fun applyMaterial() {
        com.music.bitchord.ui.components.GlassChoice.solid = solidMaterial.value
        com.music.bitchord.ui.components.GlassChoice.seeThrough = solidTransparency.value
        com.music.bitchord.ui.components.GlassChoice.light = lightGlass.value
        reduceDynamicBlur.value = solidMaterial.value && !solidTransparency.value
    }

    /** The settings a [DevicePreset] is made of, as they are. */
    val deviceLook: Flow<DeviceLook> = combine(
        combine(solidMaterial, solidTransparency, lightGlass, ::Triple),
        combine(reduceAnimation, disableBlendEffects, ::Pair),
        combine(animatedCanvas, backgroundVideo, lyricsBlur, ::Triple),
    ) { (solid, seeThrough, light), (still, plain), (covers, video, blur) ->
        DeviceLook(solid, seeThrough, light, still, plain, covers, video, blur)
    }

    fun currentLook() = DeviceLook(
        solidMaterial.value, solidTransparency.value, lightGlass.value, reduceAnimation.value, disableBlendEffects.value,
        animatedCanvas.value, backgroundVideo.value, lyricsBlur.value,
    )

    fun applyPreset(preset: DevicePreset) {
        val look = preset.applied(currentLook())
        if (look.solid || look.reduceAnimation) highPerformanceMode.value = false
        solidMaterial.value = look.solid
        solidTransparency.value = look.solidTransparency
        lightGlass.value = look.lightGlass
        applyMaterial()
        reduceAnimation.value = look.reduceAnimation
        disableBlendEffects.value = look.plainInk
        animatedCanvas.value = look.animatedCovers
        backgroundVideo.value = look.backgroundVideo
        anyCanvas.value = look.animatedCovers || look.backgroundVideo
        lyricsBlur.value = look.lyricsBlur
        prefs.edit().putLook(look).putBoolean(KEY_HIGH_PERFORMANCE_MODE, highPerformanceMode.value).apply()
    }

    private fun android.content.SharedPreferences.Editor.putLook(look: DeviceLook) = this
        .putBoolean(KEY_REDUCE_BLUR, look.solid)
        .putBoolean(KEY_SOLID_TRANSPARENCY, look.solidTransparency)
        .putBoolean(KEY_LIGHT_GLASS, look.lightGlass)
        .putBoolean(KEY_REDUCE_ANIMATION, look.reduceAnimation)
        .putBoolean(KEY_DISABLE_BLEND_EFFECTS, look.plainInk)
        .putBoolean(KEY_ANIMATED_CANVAS, look.animatedCovers)
        .putBoolean(KEY_BACKGROUND_VIDEO, look.backgroundVideo)
        .putBoolean(KEY_LYRICS_BLUR, look.lyricsBlur)

    fun setSolidTransparency(value: Boolean) {
        solidTransparency.value = value
        applyMaterial()
        prefs.edit().putBoolean(KEY_SOLID_TRANSPARENCY, value).apply()
    }

    fun setLightGlass(value: Boolean) {
        lightGlass.value = value
        applyMaterial()
        prefs.edit().putBoolean(KEY_LIGHT_GLASS, value).apply()
    }

    fun setSolidMaterial(value: Boolean) {
        solidMaterial.value = value
        applyMaterial()
        if (value) highPerformanceMode.value = false
        val editor = prefs.edit().putBoolean(KEY_REDUCE_BLUR, value)
        if (value) editor.putBoolean(KEY_HIGH_PERFORMANCE_MODE, false)
        editor.apply()
    }

    /**
     * Whether the what's-new welcome is to be shown on this launch: once, on the first launch after the update that
     * brought it, and never on a fresh install (an app that has never been updated has nothing new to tell). Asking
     * answers for good: the install case is marked seen on the spot, the update case when [markWelcomeSeen] is called.
     */
    fun shouldShowWelcome(context: Context): Boolean {
        if (prefs.getString(KEY_WELCOME_SEEN, null) == WELCOME_ID) return false
        // Someone who has not been through the first-run setup is new to Auden: the setup is their welcome, and the
        // page about what changed in an update has nothing to tell them.
        if (!prefs.getBoolean(KEY_ONBOARDING_COMPLETE, false)) {
            markWelcomeSeen()
            return false
        }
        val info = runCatching { context.packageManager.getPackageInfo(context.packageName, 0) }.getOrNull()
        val freshInstall = info != null && info.firstInstallTime == info.lastUpdateTime
        if (freshInstall) {
            markWelcomeSeen()
            return false
        }
        return true
    }

    /**
     * Whether the note about the merged Downloads folder is shown on this launch: once, on the first launch after the update
     * that brought it, and never on a fresh install (an app that was never updated has no old folders to explain). Asking
     * answers for good for the cases that need no showing; [markLibraryNoticeSeen] closes the other.
     */
    fun shouldShowLibraryNotice(context: Context): Boolean {
        if (prefs.getBoolean(KEY_LIBRARY_NOTICE_SEEN, false)) return false
        if (!prefs.getBoolean(KEY_ONBOARDING_COMPLETE, false)) {
            markLibraryNoticeSeen()
            return false
        }
        val info = runCatching { context.packageManager.getPackageInfo(context.packageName, 0) }.getOrNull()
        if (info != null && info.firstInstallTime == info.lastUpdateTime) {
            markLibraryNoticeSeen()
            return false
        }
        return true
    }

    fun markLibraryNoticeSeen() {
        prefs.edit().putBoolean(KEY_LIBRARY_NOTICE_SEEN, true).apply()
    }

    fun markWelcomeSeen() {
        prefs.edit().putString(KEY_WELCOME_SEEN, WELCOME_ID).apply()
    }

    fun setBetaUpdates(value: Boolean) {
        betaUpdates.value = value
        prefs.edit().putBoolean(KEY_BETA_UPDATES, value).apply()
    }

    fun setGlassStyle(value: GlassStyle) {
        glassStyle.value = value
        com.music.bitchord.ui.components.GlassChoice.style = value
        prefs.edit().putString(KEY_GLASS_STYLE, value.name).apply()
    }

    fun setGlassAccentTint(value: Boolean) {
        glassAccentTint.value = value
        com.music.bitchord.ui.components.GlassTint.on = value
        prefs.edit().putBoolean(KEY_GLASS_ACCENT_TINT, value).apply()
    }

    fun setGlassOpacity(value: Float) {
        val clamped = value.coerceIn(0f, 1.5f)
        glassOpacity.value = clamped
        prefs.edit().putFloat(KEY_GLASS_OPACITY, clamped).apply()
    }

    fun setHighPerformanceMode(value: Boolean) {
        highPerformanceMode.value = value
        if (value) {
            reduceAnimation.value = false
            solidMaterial.value = false
            applyMaterial()
        }
        val editor = prefs.edit().putBoolean(KEY_HIGH_PERFORMANCE_MODE, value)
        if (value) {
            editor.putBoolean(KEY_REDUCE_ANIMATION, false)
            editor.putBoolean(KEY_REDUCE_BLUR, false)
        }
        editor.apply()
    }

    fun setPerformanceRefreshRate(value: Int) {
        val normalized = normalizePerformanceRefreshRate(value)
        performanceRefreshRate.value = normalized
        prefs.edit().putInt(KEY_PERFORMANCE_REFRESH_RATE, normalized).apply()
    }

    /** Puts [source] first among what was played lately, once. */
    fun recordRecentSource(played: RecentSource) {
        if ((played.id == "local:all" || played.id == "local:cache") && !separateLocalFolders.value) return
        // Dated when it is played, so Recents can be mixed with what was saved (see LibraryOrder.recents).
        val source = if (played.at > 0) played else played.copy(at = System.currentTimeMillis())
        // Already first with a picture, and the one it has: nothing to write. (A different one — an artist's own,
        // where a song's cover was kept before — replaces it.)
        recentSources.value.firstOrNull()?.let { first ->
            if (first.id == source.id && first.at > 0 && source.at - first.at < 5 * 60_000L && first.thumbnailUrl != null && (source.thumbnailUrl == null || source.thumbnailUrl == first.thumbnailUrl)) return
        }
        val updated = (listOf(source) + recentSources.value.filter { it.id != source.id }).take(MAX_RECENT_SOURCES)
        recentSources.value = updated
        val array = org.json.JSONArray()
        updated.forEach { r ->
            array.put(org.json.JSONObject().put("id", r.id).put("title", r.title).put("thumb", r.thumbnailUrl.orEmpty()).put("at", r.at))
        }
        prefs.edit().putString(KEY_RECENT_SOURCES, array.toString()).apply()
    }

    fun setLibraryLinkOrder(ids: List<String>) {
        libraryLinkOrder.value = ids
        prefs.edit().putString(KEY_LIBRARY_LINK_ORDER, ids.joinToString(",")).apply()
    }

    fun toggleLibraryLink(id: String) {
        val updated = libraryHiddenLinks.value.let { if (id in it) it - id else it + id }
        libraryHiddenLinks.value = updated
        prefs.edit().putString(KEY_LIBRARY_HIDDEN_LINKS, updated.joinToString(",")).apply()
    }

    fun setLibraryRecentsMode(mode: com.music.bitchord.ui.screens.LibraryRecentsMode) {
        libraryRecentsMode.value = mode
        prefs.edit().putString(KEY_LIBRARY_RECENTS_MODE, mode.name).apply()
    }

    fun setShowLibraryStats(value: Boolean) {
        showLibraryStats.value = value
        prefs.edit().putBoolean(KEY_SHOW_LIBRARY_STATS, value).apply()
    }

    fun setShowDjTab(value: Boolean) {
        showDjTab.value = value
        prefs.edit().putBoolean(KEY_SHOW_DJ_TAB, value).apply()
    }

    fun setAccentColor(choice: com.music.bitchord.ui.components.AccentChoice) {
        accentColor.value = choice
        com.music.bitchord.ui.components.AppAccent.set(choice)
        com.music.bitchord.ui.components.GlassTint.accent = choice
        prefs.edit().putString(KEY_ACCENT_COLOR, choice.key).apply()
    }

    fun setLyricsBlurAmount(percent: Int) {
        val value = percent.coerceIn(0, 100)
        lyricsBlurAmount.value = value
        prefs.edit().putInt(KEY_LYRICS_BLUR_AMOUNT, value).apply()
    }

    fun setLyricsBlur(value: Boolean) {
        lyricsBlur.value = value
        prefs.edit().putBoolean(KEY_LYRICS_BLUR, value).apply()
    }

    fun setLyricsOffsetMs(value: Int) {
        val normalized = value.coerceIn(MIN_LYRICS_OFFSET_MS, MAX_LYRICS_OFFSET_MS)
        if (lyricsOffsetMs.value == normalized) return
        lyricsOffsetMs.value = normalized
        prefs.edit().putInt(KEY_LYRICS_OFFSET_MS, normalized).apply()
    }

    /** Blank restores "follow the app language"; see [translationLanguage]. */
    fun setTranslationLanguage(value: String) {
        translationLanguage.value = value
        prefs.edit().putString(KEY_TRANSLATION_LANGUAGE, value).apply()
    }

    fun setSyncedLyrics(value: Boolean) {
        syncedLyrics.value = value
        prefs.edit().putBoolean(KEY_SYNCED_LYRICS, value).apply()
    }

    fun setLyricsDownloadExtras(value: Set<LyricsSource>) {
        lyricsDownloadExtras.value = value
        prefs.edit().putString(KEY_LYRICS_DOWNLOAD_EXTRAS, value.joinToString(",") { it.name }).apply()
    }

    fun setLyricsSources(value: Set<LyricsSource>) {
        lyricsSources.value = value
        prefs.edit()
            .putString(KEY_LYRICS_SOURCES, value.joinToString(",") { it.name })
            // Everything that was on the list this choice was made from, so a
            // later build can tell a source the user turned off from one they
            // have never been shown. See [readLyricsSources].
            .putString(KEY_LYRICS_SOURCES_SEEN, LyricsSource.offered.joinToString(",") { it.name })
            .apply()
    }

    /**
     * Stored as a joined list of names rather than a string set: a name that
     * no longer exists — a source dropped in a later build — has to fall out
     * quietly, and the default when nothing has been saved is "all of them",
     * which a missing key and an empty set would otherwise be unable to tell
     * apart.
     *
     * A source *added* by an upgrade is enabled rather than left out. Absence
     * from a saved list is a decision only about the sources that list was
     * chosen from; a new one was never on it, so its absence says nothing, and
     * treating it as "off" would ship a source nobody could discover without
     * first going and looking for it. [KEY_LYRICS_SOURCES_SEEN] is what makes
     * the two cases distinguishable — before it existed, [LEGACY_SOURCES]
     * stands in as the list of everything there was to have an opinion about.
     */
    private fun readLyricsSources(): Set<LyricsSource> {
        val stored = prefs.getString(KEY_LYRICS_SOURCES, null)
            ?: return LyricsSource.offered.toSet()
        val chosen = stored.split(",").toSources()
        val seen = prefs.getString(KEY_LYRICS_SOURCES_SEEN, null)
            ?.split(",")?.toSources()
            ?: LEGACY_SOURCES
        return (chosen + LyricsSource.entries.filter { it !in seen }).filterNot { it.hidden }.toSet()
    }

    private fun List<String>.toSources(): Set<LyricsSource> =
        mapNotNull { name -> LyricsSource.entries.firstOrNull { it.name == name } }.toSet()

    /**
     * The sources that existed before [KEY_LYRICS_SOURCES_SEEN] was written.
     * Fixed forever: it describes what an old build could have saved, so it
     * does not grow when [LyricsSource] does.
     */
    private val LEGACY_SOURCES = setOf(
        LyricsSource.LYRICS_PLUS,
        LyricsSource.BETTER_LYRICS,
        LyricsSource.SIMP_MUSIC,
        LyricsSource.KUGOU,
        LyricsSource.LRCLIB,
        LyricsSource.GENIUS,
    )

    fun setLyricsSourceOrder(value: List<LyricsSource>) {
        lyricsSourceOrder.value = value
        prefs.edit().putString(KEY_LYRICS_SOURCE_ORDER, value.joinToString(",") { it.name }).apply()
    }

    /**
     * A named source dropped from the stored order — an upgrade removed or
     * hid it since it was saved — falls out on read; one added since slots in
     * after its declared neighbour (see [LyricsSource.ordered]), so a fresh
     * install and an upgraded one agree on where a new source lands until the
     * user says otherwise.
     */
    private fun readLyricsSourceOrder(): List<LyricsSource> {
        val stored = prefs.getString(KEY_LYRICS_SOURCE_ORDER, null)
            ?: return LyricsSource.offered
        val saved = stored.split(",")
            .mapNotNull { name -> LyricsSource.entries.firstOrNull { it.name == name } }
        return LyricsSource.ordered(saved)
    }

    /** Marks [source] as the favourite of the song [songKey], or removes its favourite when null. */
    fun setLyricsFavorite(songKey: String, source: LyricsSource?) {
        val favorites = lyricsFavorites.value
        val next = if (source == null) favorites - songKey else favorites + (songKey to source)
        lyricsFavorites.value = next
        prefs.edit().putString(KEY_LYRICS_FAVORITES, LyricsFavorites.encode(next)).apply()
    }

    fun setPrioritizeSyllableSync(value: Boolean) {
        prioritizeSyllableSync.value = value
        prefs.edit().putBoolean(KEY_PRIORITIZE_SYLLABLE_SYNC, value).apply()
    }

    /**
     * Puts the source list, its order and [prioritizeSyllableSync] back the
     * way a fresh install finds them. [syncedLyrics] itself is left alone —
     * this is "start over on *which* lyrics", not "turn lyrics off".
     */
    fun resetLyricsSourceSettings() {
        setLyricsSources(LyricsSource.offered.toSet())
        setLyricsSourceOrder(LyricsSource.offered)
        setPrioritizeSyllableSync(false)
    }

    fun setBackgroundVideo(value: Boolean) {
        backgroundVideo.value = value
        anyCanvas.value = animatedCanvas.value || value
        prefs.edit().putBoolean(KEY_BACKGROUND_VIDEO, value).apply()
    }

    fun setAnimatedCanvas(value: Boolean) {
        animatedCanvas.value = value
        anyCanvas.value = value || backgroundVideo.value
        prefs.edit().putBoolean(KEY_ANIMATED_CANVAS, value).apply()
    }

    fun setCanvasOverCellular(value: Boolean) {
        canvasOverCellular.value = value
        prefs.edit().putBoolean(KEY_CANVAS_OVER_CELLULAR, value).apply()
    }

    fun setSpotifyCanvasAutoHide(value: Boolean) {
        spotifyCanvasAutoHide.value = value
        prefs.edit().putBoolean(KEY_SPOTIFY_CANVAS_AUTO_HIDE, value).apply()
    }

    fun setPrioritizeSpotifyCanvas(value: Boolean) {
        prioritizeSpotifyCanvas.value = value
        prefs.edit().putBoolean(KEY_PRIORITIZE_SPOTIFY_CANVAS, value).apply()
    }

    fun setSignatureApiEnabled(value: Boolean) {
        signatureApiEnabled.value = value
        prefs.edit().putBoolean(KEY_SIGNATURE_API_ENABLED, value).apply()
    }

    /** Normalizes (trim + strip trailing slash); blank forgets the provider. */
    fun setSignatureApiUrl(value: String) {
        val normalized = normalizeSignatureApiUrl(value)
        signatureApiUrl.value = normalized
        prefs.edit().putString(KEY_SIGNATURE_API_URL, normalized).apply()
    }

    fun setHomeLocalShelf(kind: dev.auden.home.LocalShelfKind, on: Boolean) {
        val next = if (on) homeLocalShelves.value + kind.name else homeLocalShelves.value - kind.name
        homeLocalShelves.value = next
        prefs.edit().putStringSet(KEY_HOME_LOCAL_SHELVES, next).apply()
    }

    fun setDjVoice(value: Boolean) {
        djVoice.value = value
        prefs.edit().putBoolean(KEY_DJ_VOICE, value).apply()
    }

    fun setDjLanguage(value: String) {
        val clean = if (value == "es") "es" else "en"
        djLanguage.value = clean
        prefs.edit().putString(KEY_DJ_LANGUAGE, clean).apply()
    }

    fun setDjChatty(value: Boolean) {
        djChatty.value = value
        prefs.edit().putBoolean(KEY_DJ_CHATTY, value).apply()
    }

    fun setDjBlockSize(value: Int) {
        val clean = value.coerceIn(5, 12)
        djBlockSize.value = clean
        prefs.edit().putInt(KEY_DJ_BLOCK_SIZE, clean).apply()
    }

    fun setHomeLocalWeight(value: Int) {
        val clean = value.coerceIn(0, 100)
        homeLocalWeight.value = clean
        prefs.edit().putInt(KEY_HOME_LOCAL_WEIGHT, clean).apply()
    }

    fun setCoverMode(value: CoverMode) {
        coverMode.value = value
        prefs.edit().putString(KEY_COVER_MODE, value.name).apply()
    }

    fun setFullBleedDetailArtwork(value: Boolean) {
        fullBleedDetailArtwork.value = value
        prefs.edit().putBoolean(KEY_FULL_BLEED_DETAIL_ARTWORK, value).apply()
    }

    fun setPlayerTheme(value: PlayerTheme) {
        playerTheme.value = value
        prefs.edit().putString(KEY_PLAYER_THEME, value.name).apply()
    }

    fun setLastPlayerScreen(value: LastPlayerScreen) {
        if (lastPlayerScreen.value == value) return
        lastPlayerScreen.value = value
        prefs.edit().putString(KEY_LAST_PLAYER_SCREEN, value.name).apply()
    }

    /**
     * Clamped to [DEFAULT_CACHE_LIMIT_BYTES]..[MAX_CACHE_LIMIT_BYTES] — the floor is the default, not zero.
     * Anything past [MAX_CACHE_LIMIT_BYTES] is [UNLIMITED_CACHE_LIMIT_BYTES].
     */
    fun setAudioCacheLimitBytes(value: Long) {
        val clamped = clampCacheLimit(value)
        audioCacheLimitBytes.value = clamped
        prefs.edit().putLong(KEY_CACHE_LIMIT, clamped).apply()
    }

    private fun clampCacheLimit(value: Long): Long =
        if (value > MAX_CACHE_LIMIT_BYTES) UNLIMITED_CACHE_LIMIT_BYTES
        else value.coerceAtLeast(DEFAULT_CACHE_LIMIT_BYTES)

    fun setShowCacheFolder(value: Boolean) {
        showCacheFolder.value = value
        prefs.edit().putBoolean(KEY_SHOW_CACHE_FOLDER, value).apply()
    }

    fun setLastfmEnabled(value: Boolean) {
        lastfmEnabled.value = value
        prefs.edit().putBoolean(KEY_LASTFM_ENABLED, value).apply()
    }

    fun setLastfmUsername(value: String) {
        lastfmUsername.value = value
        prefs.edit().putString(KEY_LASTFM_USERNAME, value).apply()
    }

    fun setLastfmSessionKey(value: String) {
        lastfmSessionKey.value = value
        putSecret(KEY_LASTFM_SESSION_KEY, value)
        // Disconnecting is a sign-out: the listens waiting to be delivered belong to the account that just
        // left and must not be sent under the next one, nor left on disk for it to find.
        if (value.isBlank()) ScrobbleRetry.clearLastFm()
    }

    fun setLastfmApiKey(value: String) {
        lastfmApiKey.value = value
        putSecret(KEY_LASTFM_API_KEY, value)
    }

    fun setLastfmSecret(value: String) {
        lastfmSecret.value = value
        putSecret(KEY_LASTFM_SECRET, value)
    }

    fun setLastfmEndpoint(value: String) {
        lastfmEndpoint.value = value
        prefs.edit().putString(KEY_LASTFM_ENDPOINT, value).apply()
    }

    fun setSpotifySpdcToken(value: String) {
        spotifySpdcToken.value = value
        // Another session may be another account: the id read for the last one no longer stands.
        spotifyAccountId.value = ""
        putSecret(KEY_SPOTIFY_SPDC_TOKEN, value)
        prefs.edit().remove(KEY_SPOTIFY_ACCOUNT_ID).apply()
        SpotifyToken.invalidate()
    }

    fun setSpotifyAccountId(value: String) {
        spotifyAccountId.value = value
        prefs.edit().putString(KEY_SPOTIFY_ACCOUNT_ID, value).apply()
    }

    fun setLastfmScrobbleEnabled(value: Boolean) {
        lastfmScrobbleEnabled.value = value
        if (!value) lastfmNowPlaying.value = false
        prefs.edit()
            .putBoolean(KEY_LASTFM_SCROBBLE_ENABLED, value)
            .putBoolean(KEY_LASTFM_NOW_PLAYING, if (value) lastfmNowPlaying.value else false)
            .apply()
    }

    fun setLastfmNowPlaying(value: Boolean) {
        if (!lastfmScrobbleEnabled.value && value) return
        lastfmNowPlaying.value = value
        prefs.edit().putBoolean(KEY_LASTFM_NOW_PLAYING, value).apply()
    }

    fun setOutputPcmMode(value: OutputPcmMode) {
        outputPcmMode.value = value
        prefs.edit().putString(KEY_OUTPUT_PCM_MODE, value.name).apply()
    }

    fun setPreferUsbDac(value: Boolean) {
        preferUsbDac.value = value
        prefs.edit().putBoolean(KEY_PREFER_USB_DAC, value).apply()
    }

    fun setBitPerfectMode(value: BitPerfectMode) {
        bitPerfectMode.value = value
        prefs.edit().putString(KEY_BIT_PERFECT_MODE, value.name).apply()
    }

    fun setUsbAllowFixedVolume(value: Boolean) {
        usbAllowFixedVolume.value = value
        prefs.edit().putBoolean(KEY_USB_ALLOW_FIXED_VOLUME, value).apply()
    }

    fun setConvertForLimitedDac(value: Boolean) {
        convertForLimitedDac.value = value
        prefs.edit().putBoolean(KEY_CONVERT_FOR_LIMITED_DAC, value).apply()
    }

    fun setLoudnessOffOnSpeaker(value: Boolean) {
        loudnessOffOnSpeaker.value = value
        prefs.edit().putBoolean(KEY_LOUDNESS_OFF_ON_SPEAKER, value).apply()
    }

    fun setLoudnessNormalization(value: Boolean) {
        loudnessNormalization.value = value
        prefs.edit().putBoolean(KEY_LOUDNESS_NORMALIZATION, value).apply()
    }

    fun setDownloadTemplate(value: String) {
        if (!com.music.bitchord.download.DownloadLayout.valid(value)) return
        downloadTemplate.value = value
        prefs.edit().putString(KEY_DOWNLOAD_TEMPLATE, value).apply()
    }

    fun setDownloadConcurrency(value: Int) {
        downloadConcurrency.value = value.coerceIn(1, 4)
        prefs.edit().putInt(KEY_DOWNLOAD_CONCURRENCY, downloadConcurrency.value).apply()
    }

    fun setExportDownloads(value: Boolean) {
        exportDownloads.value = value
        prefs.edit().putBoolean(KEY_EXPORT_DOWNLOADS, value).apply()
    }

    fun setSyncDownloadedPlaylists(value: Boolean) {
        syncDownloadedPlaylists.value = value
        prefs.edit().putBoolean(KEY_SYNC_DOWNLOADED_PLAYLISTS, value).apply()
    }

    fun setYtMusicListens(value: Boolean) {
        ytMusicListens.value = value
        prefs.edit().putBoolean(KEY_YTMUSIC_LISTENS, value).apply()
        if (!value) dev.auden.ytmusic.YtMusicListens.forgetKept()
    }

    fun setDownloadCanvas(value: Boolean) {
        downloadCanvas.value = value
        prefs.edit().putBoolean(KEY_DOWNLOAD_CANVAS, value).apply()
    }

    fun setDownloadAnimatedCovers(value: Boolean) {
        downloadAnimatedCovers.value = value
        prefs.edit().putBoolean(KEY_DOWNLOAD_ANIMATED_COVERS, value).apply()
    }

    fun setLastfmPrimaryArtistOnly(value: Boolean) {
        lastfmPrimaryArtistOnly.value = value
        prefs.edit().putBoolean(KEY_LASTFM_PRIMARY_ARTIST_ONLY, value).apply()
    }

    fun setScrobbleMinDuration(value: Int) {
        scrobbleMinDuration.value = value
        prefs.edit().putInt(KEY_SCROBBLE_MIN_DURATION, value).apply()
    }

    fun setScrobbleDelayPercent(value: Float) {
        scrobbleDelayPercent.value = value
        prefs.edit().putFloat(KEY_SCROBBLE_DELAY_PERCENT, value).apply()
    }

    fun setScrobbleDelaySeconds(value: Int) {
        scrobbleDelaySeconds.value = value
        prefs.edit().putInt(KEY_SCROBBLE_DELAY_SECONDS, value).apply()
    }

    fun setListenBrainzEnabled(value: Boolean) {
        listenBrainzEnabled.value = value
        prefs.edit().putBoolean(KEY_LISTENBRAINZ_ENABLED, value).apply()
    }

    fun setListenBrainzToken(value: String) {
        listenBrainzToken.value = value
        putSecret(KEY_LISTENBRAINZ_TOKEN, value)
        if (value.isBlank()) ScrobbleRetry.clearListenBrainz()
    }

    fun setListenBrainzPrimaryArtistOnly(value: Boolean) {
        listenBrainzPrimaryArtistOnly.value = value
        prefs.edit().putBoolean(KEY_LISTENBRAINZ_PRIMARY_ARTIST_ONLY, value).apply()
    }

    fun setResonanceEnabled(value: Boolean) {
        resonanceEnabled.value = value
        prefs.edit().putBoolean(KEY_RESONANCE_ENABLED, value).apply()
    }

    fun setResonanceServer(value: String) {
        val normalized = value.trim().trimEnd('/')
        resonanceServer.value = normalized
        prefs.edit().putString(KEY_RESONANCE_SERVER, normalized).apply()
    }

    fun setResonanceUsername(value: String) {
        val normalized = value.trim()
        resonanceUsername.value = normalized
        prefs.edit().putString(KEY_RESONANCE_USERNAME, normalized).apply()
    }

    fun setResonanceApiKey(value: String) {
        resonanceApiKey.value = value
        putSecret(KEY_RESONANCE_API_KEY, value)
        if (value.isBlank()) ScrobbleRetry.clearResonance()
    }

    fun setResonancePrimaryArtistOnly(value: Boolean) {
        resonancePrimaryArtistOnly.value = value
        prefs.edit().putBoolean(KEY_RESONANCE_PRIMARY_ARTIST_ONLY, value).apply()
    }

    fun setResonanceThresholdPercent(value: Int) {
        val clamped = value.coerceIn(MIN_RESONANCE_THRESHOLD_PERCENT, MAX_RESONANCE_THRESHOLD_PERCENT)
        resonanceThresholdPercent.value = clamped
        prefs.edit().putInt(KEY_RESONANCE_THRESHOLD_PERCENT, clamped).apply()
    }

    fun clearResonance() {
        setResonanceEnabled(false)
        setResonanceServer("")
        setResonanceUsername("")
        setResonanceApiKey("")
    }

    /** Writes through to the encrypted store; pass "" to disconnect. */
    fun setDiscordToken(value: String) {
        discordToken.value = value
        authStore.discordToken = value.ifEmpty { null }
    }

    fun setDiscordAccount(username: String, name: String, avatar: String?) {
        discordUsername.value = username
        discordName.value = name
        discordAvatar.value = avatar.orEmpty()
        prefs.edit()
            .putString(KEY_DISCORD_USERNAME, username)
            .putString(KEY_DISCORD_NAME, name)
            .putString(KEY_DISCORD_AVATAR, avatar.orEmpty())
            .apply()
    }

    fun setDiscordRpcEnabled(value: Boolean) {
        discordRpcEnabled.value = value
        prefs.edit().putBoolean(KEY_DISCORD_RPC_ENABLED, value).apply()
    }

    fun setDiscordUseDetails(value: Boolean) {
        discordUseDetails.value = value
        prefs.edit().putBoolean(KEY_DISCORD_USE_DETAILS, value).apply()
    }

    fun setDiscordShowAudioQuality(value: Boolean) {
        discordShowAudioQuality.value = value
        prefs.edit().putBoolean(KEY_DISCORD_SHOW_AUDIO_QUALITY, value).apply()
    }

    fun setDiscordAdvancedMode(value: Boolean) {
        discordAdvancedMode.value = value
        prefs.edit().putBoolean(KEY_DISCORD_ADVANCED_MODE, value).apply()
    }

    fun setDiscordStatus(value: String) {
        discordStatus.value = value
        prefs.edit().putString(KEY_DISCORD_STATUS, value).apply()
    }

    fun setDiscordActivityType(value: String) {
        discordActivityType.value = value
        prefs.edit().putString(KEY_DISCORD_ACTIVITY_TYPE, value).apply()
    }

    fun setDiscordActivityName(value: String) {
        discordActivityName.value = value
        prefs.edit().putString(KEY_DISCORD_ACTIVITY_NAME, value).apply()
    }

    fun setDiscordButton1Text(value: String) {
        discordButton1Text.value = value
        prefs.edit().putString(KEY_DISCORD_BUTTON_1_TEXT, value).apply()
    }

    fun setDiscordButton1Visible(value: Boolean) {
        discordButton1Visible.value = value
        prefs.edit().putBoolean(KEY_DISCORD_BUTTON_1_VISIBLE, value).apply()
    }

    fun setDiscordButton2Text(value: String) {
        discordButton2Text.value = value
        prefs.edit().putString(KEY_DISCORD_BUTTON_2_TEXT, value).apply()
    }

    fun setDiscordButton2Visible(value: Boolean) {
        discordButton2Visible.value = value
        prefs.edit().putBoolean(KEY_DISCORD_BUTTON_2_VISIBLE, value).apply()
    }

    fun setDiscordInfoDismissed(value: Boolean) {
        discordInfoDismissed.value = value
        prefs.edit().putBoolean(KEY_DISCORD_INFO_DISMISSED, value).apply()
    }

    fun setReplayGenres(value: Boolean) {
        replayGenres.value = value
        prefs.edit().putBoolean(KEY_REPLAY_GENRES, value).apply()
    }

    fun setFilterNonMusicAudio(value: Boolean) {
        filterNonMusicAudio.value = value
        prefs.edit().putBoolean(KEY_FILTER_NON_MUSIC_AUDIO, value).apply()
    }

    fun setLocalMusicSort(value: LocalMusicSort) {
        localMusicSort.value = value
        prefs.edit().putString(KEY_LOCAL_MUSIC_SORT, value.name).apply()
    }

    fun setDownloadedMusicSort(value: LocalMusicSort) {
        downloadedMusicSort.value = value
        prefs.edit().putString(KEY_DOWNLOADED_MUSIC_SORT, value.name).apply()
    }

    fun setLibrarySort(value: LibrarySort) {
        librarySort.value = value
        prefs.edit().putString(KEY_LIBRARY_SORT, value.name).apply()
    }

    fun setDetailSongSort(browseId: String, value: SongSort) {
        detailSongSorts.value = detailSongSorts.value + (browseId to value)
        prefs.edit().putString(
            KEY_DETAIL_SONG_SORTS,
            detailSongSorts.value.entries.joinToString(",") { (id, sort) -> "$id=${sort.name}" },
        ).apply()
    }

    fun setLocalMusicViewType(value: LibraryViewType) {
        localMusicViewType.value = value
        prefs.edit().putString(KEY_LOCAL_MUSIC_VIEW_TYPE, value.name).apply()
    }

    fun setLibrarySectionViewType(value: LibraryViewType) {
        librarySectionViewType.value = value
        prefs.edit().putString(KEY_LIBRARY_SECTION_VIEW_TYPE, value.name).apply()
    }

    /** Shows or hides one kind of song in the Downloads list; the last one showing cannot be hidden. */
    fun setSeparateLocalFolders(value: Boolean) {
        separateLocalFolders.value = value
        prefs.edit().putBoolean(KEY_SEPARATE_LOCAL_FOLDERS, value).apply()
    }

    fun setFilterLocalMusic(value: Boolean) {
        filterLocalMusic.value = value
        prefs.edit().putBoolean(KEY_FILTER_LOCAL_MUSIC, value).apply()
    }

    fun toggleDownloadsTechnical() {
        val next = !downloadsTechnical.value
        downloadsTechnical.value = next
        prefs.edit().putBoolean(KEY_DOWNLOADS_TECHNICAL, next).apply()
    }

    /** Every kind of song showing again. */
    fun resetDownloadsSources() {
        downloadsSources.value = DEFAULT_DOWNLOADS_SOURCES
        prefs.edit().remove(KEY_DOWNLOADS_SOURCES).apply()
    }

    fun toggleDownloadsSource(source: DownloadsSource) {
        val current = downloadsSources.value
        val next = if (source in current) current - source else current + source
        if (next.isEmpty()) return
        downloadsSources.value = next
        prefs.edit().putString(KEY_DOWNLOADS_SOURCES, next.joinToString(",") { it.name }).apply()
    }

    fun setDownloadedMusicViewType(value: LibraryViewType) {
        downloadedMusicViewType.value = value
        prefs.edit().putString(KEY_DOWNLOADED_MUSIC_VIEW_TYPE, value.name).apply()
    }

    fun setLocalMusicFolderUri(value: String) {
        localMusicFolderUri.value = value
        dev.auden.library.folder.SongFolder.forget()
        com.music.bitchord.data.LocalCovers.bump()
        prefs.edit().putString(KEY_LOCAL_MUSIC_FOLDER_URI, value).apply()
    }

    fun setWebDavUrl(value: String) {
        val normalized = value.trim().trimEnd('/')
        webdavUrl.value = normalized
        prefs.edit().putString(KEY_WEBDAV_URL, normalized).apply()
        publishWebDavAuth()
    }

    fun setWebDavUsername(value: String) {
        val normalized = value.trim()
        webdavUsername.value = normalized
        prefs.edit().putString(KEY_WEBDAV_USERNAME, normalized).apply()
        publishWebDavAuth()
    }

    /** Writes through to the encrypted store; pass "" to forget. */
    fun setWebDavPassword(value: String) {
        webdavPassword.value = value
        authStore.webdavPassword = value.ifEmpty { null }
        publishWebDavAuth()
    }

    fun clearWebDav() {
        setWebDavUrl("")
        setWebDavUsername("")
        setWebDavPassword("")
    }

    fun setSmbHost(value: String) {
        val normalized = value.trim()
        smbHost.value = normalized
        prefs.edit().putString(KEY_SMB_HOST, normalized).apply()
        publishSmbAuth()
    }

    fun setSmbShare(value: String) {
        val normalized = value.trim().trim('/')
        smbShare.value = normalized
        prefs.edit().putString(KEY_SMB_SHARE, normalized).apply()
        publishSmbAuth()
    }

    fun setSmbBasePath(value: String) {
        val normalized = value.trim().trim('/')
        smbBasePath.value = normalized
        prefs.edit().putString(KEY_SMB_BASE_PATH, normalized).apply()
        publishSmbAuth()
    }

    fun setSmbUsername(value: String) {
        val normalized = value.trim()
        smbUsername.value = normalized
        prefs.edit().putString(KEY_SMB_USERNAME, normalized).apply()
        publishSmbAuth()
    }

    /** Writes through to the encrypted store; pass "" to forget. */
    fun setSmbPassword(value: String) {
        smbPassword.value = value
        authStore.smbPassword = value.ifEmpty { null }
        publishSmbAuth()
    }

    fun clearSmb() {
        setSmbHost("")
        setSmbShare("")
        setSmbBasePath("")
        setSmbUsername("")
        setSmbPassword("")
    }

    private fun publishSmbAuth() {
        if (!this::prefs.isInitialized || !this::authStore.isInitialized) return
        com.music.bitchord.data.smb.SmbAuth.update(
            smbHost.value,
            smbShare.value,
            smbBasePath.value,
            smbUsername.value,
            smbPassword.value,
        )
    }

    private fun publishWebDavAuth() {
        if (!this::prefs.isInitialized || !this::authStore.isInitialized) return
        com.music.bitchord.data.webdav.WebDavAuth.update(
            webdavUrl.value,
            webdavUsername.value,
            webdavPassword.value,
        )
    }

    private fun readLocalMusicSort(key: String): LocalMusicSort =
        prefs.getString(key, null)
            ?.let { saved -> LocalMusicSort.entries.firstOrNull { it.name == saved } }
            ?: LocalMusicSort.TITLE_ASC

    private fun readLibraryViewType(key: String): LibraryViewType =
        prefs.getString(key, null)
            ?.let { saved -> LibraryViewType.entries.firstOrNull { it.name == saved } }
            ?: LibraryViewType.LIST

    /**
     * Pins or unpins [browseId], returning whether it is pinned afterwards.
     *
     * Pinning past [MAX_PINNED_PLAYLISTS] is refused rather than evicting the
     * oldest pin: a silent swap would mean a playlist someone pinned on purpose
     * disappears from the row without them ever having touched it, the moment
     * they pin a sixth. Unpinning always succeeds.
     */
    fun togglePinnedPlaylist(browseId: String): Boolean {
        val current = pinnedPlaylists.value
        val updated = when {
            browseId in current -> current - browseId
            current.size >= MAX_PINNED_PLAYLISTS -> return false
            else -> current + browseId
        }
        pinnedPlaylists.value = updated
        prefs.edit().putString(KEY_PINNED_PLAYLISTS, updated.joinToString(",")).apply()
        return browseId in updated
    }

    /** False until [init]: the pins (and every other setting) are still their defaults. */
    val isReady: Boolean get() = this::prefs.isInitialized

    /**
     * A linked device's pins: [change] is handed the pins as they are now and returns the new ones, which are on
     * disk when this returns; false when they could not be written.
     */
    fun changePinnedPlaylists(change: (List<String>) -> List<String>): Boolean {
        if (!isReady) return false
        var updated = emptyList<String>()
        pinnedPlaylists.update { change(it).also { next -> updated = next } }
        return prefs.edit().putString(KEY_PINNED_PLAYLISTS, updated.joinToString(",")).commit()
    }

    private fun readDetailSongSorts(): Map<String, SongSort> =
        prefs.getString(KEY_DETAIL_SONG_SORTS, null)
            ?.split(",")
            ?.mapNotNull { entry ->
                val id = entry.substringBefore('=', "")
                val sort = SongSort.entries.firstOrNull { it.name == entry.substringAfter('=', "") }
                if (id.isBlank() || sort == null) null else id to sort
            }
            ?.toMap()
            ?: emptyMap()

    private fun readPinnedPlaylists(): List<String> {
        val stored = prefs.getString(KEY_PINNED_PLAYLISTS, null) ?: return emptyList()
        return stored.split(",").filter { it.isNotBlank() }
    }

    /** Forgets the account: token and cached profile. */
    fun clearDiscordAccount() {
        setDiscordToken("")
        setDiscordAccount("", "", null)
    }

    // ── Backup ──────────────────────────────────────────────────────────────

    /**
     * Every stored preference, for an export.
     *
     * Read off the preference file wholesale rather than assembled from the
     * flows above, so a setting added in a later build is in the backup the day
     * it is added instead of the day somebody remembers to list it here. What is
     * *left out* is therefore the part worth stating explicitly, and it is
     * [SECRETS]: an export is a file the user is about to put in Drive or a
     * chat, and a scrobbler session key or an API secret in it is a credential
     * that has left the device in plain text. Signing back in after a restore is
     * a minute; a leaked session key is not recoverable at all.
     *
     * The Discord token is not here for the same reason and one more: it never
     * reaches this file. It lives in the encrypted store — see [AuthStore] — and
     * so does the YouTube cookie, which means neither can be exported by
     * accident.
     */
    fun exportPrefs(): Map<String, Any?> {
        if (!this::prefs.isInitialized) return emptyMap()
        return prefs.all.filterKeys { it !in SECRETS && it !in DEVICE_LOCAL }
    }

    /**
     * Replaces the preference file with [values] and re-reads it.
     *
     * A replace, not a merge: a partial restore leaves a device holding half of
     * one configuration and half of another, which is the one outcome nobody
     * asked for. Keys in [SECRETS] survive untouched — they were never in the
     * file being restored from, and clearing them would sign the user out of
     * services the backup has nothing to say about.
     */
    fun importPrefs(values: Map<String, Any?>) {
        if (!this::prefs.isInitialized) return
        val kept = prefs.all.filterKeys { it in SECRETS || it in DEVICE_LOCAL }
        prefs.edit().apply {
            clear()
            val incoming = values.filterKeys { it !in SECRETS && it !in DEVICE_LOCAL }
            (kept + incoming).forEach { (key, value) ->
                when (value) {
                    is Boolean -> putBoolean(key, value)
                    is Int -> putInt(key, value)
                    is Long -> putLong(key, value)
                    is Float -> putFloat(key, value)
                    is String -> putString(key, value)
                    is Set<*> -> putStringSet(key, value.filterIsInstance<String>().toSet())
                    else -> Unit
                }
            }
        }.apply()
        reload()
    }

    /**
     * Preferences an export must not carry — credentials, not configuration.
     * See [exportPrefs].
     */
    private val SECRETS = setOf(
        KEY_LASTFM_SESSION_KEY,
        KEY_LASTFM_API_KEY,
        KEY_LASTFM_SECRET,
        KEY_LISTENBRAINZ_TOKEN,
        KEY_RESONANCE_API_KEY,
        KEY_SPOTIFY_SPDC_TOKEN,
        KEY_PROXY_PASSWORD,
    )

    /**
     * Preferences that describe *this device* rather than this configuration,
     * and so are neither exported nor overwritten by an import.
     *
     * [Downloads][com.music.bitchord.download.Downloads] keeps its record of
     * what is saved in this same preference file, and that record is a list of
     * files on this phone's storage. Carrying it into a backup would restore a
     * folder full of tracks that are not here; clearing it on import would leave
     * the files on disk with nothing pointing at them, which is worse — the
     * Downloads page would read as empty while the space stayed used.
     */
    private val DEVICE_LOCAL = setOf(
        "downloaded_tracks",
        "downloaded_tracks_metadata",
        "downloaded_collections",
        KEY_LOCAL_MUSIC_FOLDER_URI,
        KEY_LAST_VERSION_CODE,
        KEY_ONBOARDING_COMPLETE,
        // Jobs waiting on this device's files and network; QueueStore owns the key.
        "download_queue_v1",
    )

    const val DEFAULT_CACHE_LIMIT_BYTES = 512L * 1024 * 1024
    const val MAX_CACHE_LIMIT_BYTES = 10L * 1024 * 1024 * 1024

    /** The cache limit with no ceiling: only free storage bounds it. */
    const val UNLIMITED_CACHE_LIMIT_BYTES = Long.MAX_VALUE

    const val MIN_LYRICS_OFFSET_MS = -5_000
    const val MAX_LYRICS_OFFSET_MS = 5_000

    const val DEFAULT_UPGRADE_LENGTH_SLACK_SECONDS = 5
    const val MIN_UPGRADE_LENGTH_SLACK_SECONDS = 0
    const val MAX_UPGRADE_LENGTH_SLACK_SECONDS = 10

    private const val DEFAULT_PERFORMANCE_REFRESH_RATE = 120

    private fun normalizePerformanceRefreshRate(value: Int): Int =
        value.takeIf { it in 50..240 } ?: DEFAULT_PERFORMANCE_REFRESH_RATE

    fun normalizeSignatureApiUrl(raw: String): String =
        raw.trim().trimEnd('/').take(500)

    private const val KEY_QUALITY_LEGACY = "audio_quality"
    private const val KEY_QUALITY_WIFI = "audio_quality_wifi"
    private const val KEY_QUALITY_CELLULAR = "audio_quality_cellular"
    private const val KEY_UPGRADE_LENGTH_SLACK_SECONDS = "upgrade_length_slack_seconds"
    private const val KEY_QUALITY_DOWNLOAD = "audio_quality_download"
    private const val KEY_WIFI_ONLY_DOWNLOADS = "wifi_only_downloads"
    private const val KEY_EXPORT_DOWNLOADS = "export_downloads"
    private const val KEY_DOWNLOAD_TEMPLATE = "download_template"
    private const val KEY_LYRICS_DOWNLOAD_EXTRAS = "lyrics_download_extras"
    private const val KEY_DOWNLOAD_CONCURRENCY = "download_concurrency"
    private const val KEY_LOSSLESS = "lossless_audio"
    private const val KEY_SYNC_DOWNLOADED_PLAYLISTS = "sync_downloaded_playlists"
    private const val KEY_DOWNLOAD_CANVAS = "download_canvas"
    private const val KEY_YTMUSIC_LISTENS = "ytmusic_listens"
    private const val KEY_DOWNLOAD_ANIMATED_COVERS = "download_animated_covers"
    private const val KEY_CROSSFADE = "crossfade_seconds"
    private const val KEY_SMART_FADE = "smart_fade_enabled"
    private const val KEY_HAPTIC_FEEDBACK = "haptic_feedback_enabled"
    private const val KEY_AUTOMIX_TRANSITION = "automix_transition"
    private const val KEY_AUTOMIX_PERFORMANCE_MODE = "automix_performance_mode"
    private const val KEY_SKIP_SILENCE = "skip_silence"
    private const val KEY_OUTPUT_PCM_MODE = "output_pcm_mode"
    private const val KEY_PREFER_USB_DAC = "prefer_usb_dac"
    private const val KEY_BIT_PERFECT_MODE = "bit_perfect_mode"
    private const val KEY_USB_ALLOW_FIXED_VOLUME = "usb_allow_fixed_volume"
    private const val KEY_CONVERT_FOR_LIMITED_DAC = "convert_for_limited_dac"
    private const val KEY_LOUDNESS_NORMALIZATION = "loudness_normalization"
    private const val KEY_LOUDNESS_OFF_ON_SPEAKER = "loudness_off_on_speaker"
    private const val KEY_DOLBY_ATMOS = "dolby_atmos"
    private const val KEY_DIRECT_SOURCE_STREAM = "direct_source_stream"
    private const val KEY_YOUTUBE_PREMIUM_AUDIO = "youtube_premium_audio"
    private const val KEY_OFFLINE_FORCED = "offline_forced"
    private const val KEY_OFFLINE_DEFAULTS_SET = "offline_defaults_set"
    private const val KEY_OFFLINE_STREAMING = "offline_streaming"
    private const val KEY_OFFLINE_LYRICS = "offline_lyrics"
    private const val KEY_OFFLINE_TOP_PICKS = "offline_top_picks"
    private const val KEY_OFFLINE_DJ = "offline_dj"
    private const val KEY_LYRICS_CARD_LOGO = "lyrics_card_logo"
    private const val KEY_SPATIAL_AUDIO = "spatial_audio"
    private const val KEY_EQ_ENABLED = "equalizer_enabled"
    private const val KEY_EQ_MODE = "equalizer_mode"
    private const val KEY_EQ_TONE_X = "equalizer_tone_x"
    private const val KEY_EQ_TONE_Y = "equalizer_tone_y"
    private const val KEY_EQ_FOCUSED = "equalizer_focused"
    private const val KEY_EQ_BALANCE = "equalizer_balance"
    private const val KEY_EQ_BANDS = "equalizer_bands"
    private const val KEY_SPEED = "playback_speed"
    private const val KEY_THEME = "theme_mode"
    private const val KEY_APP_FONT = "app_font"
    private const val KEY_APP_FONT_BOLD = "app_font_bold"
    private const val KEY_AUTOPLAY = "autoplay"
    private const val KEY_SHUFFLE_ENABLED = "shuffle_enabled"
    private const val KEY_REPEAT_MODE = "repeat_mode"
    private const val KEY_NERD_STATS = "show_nerd_stats"
    private const val KEY_CONNECT_ENABLED = "connect_enabled"
    private const val KEY_CONNECT_PLAYBACK = "connect_playback"
    private const val KEY_CACHE_LIMIT = "audio_cache_limit_bytes"
    private const val KEY_BACKDROP_MOTION = "backdrop_motion"
    // Read only, to carry the old switch's answer over.
    private const val KEY_REACTIVE_BACKDROP = "reactive_backdrop"
    private const val KEY_REDUCE_ANIMATION = "reduce_animation"
    private const val KEY_ONBOARDING_COMPLETE = "onboarding_complete"
    private const val KEY_DIWALI_GREETING_SHOWN = "diwali_greeting_2026_shown"
    private const val KEY_HIGH_PERFORMANCE_MODE = "high_performance_mode"
    private const val KEY_PERFORMANCE_REFRESH_RATE = "performance_refresh_rate"
    private const val KEY_STOP_ON_TASK_REMOVED = "stop_on_task_removed"
    private const val KEY_HIDE_VOLUME_BAR = "hide_volume_bar"
    private const val KEY_AUTO_PLAY_ON_BLUETOOTH_CONNECTION = "auto_play_on_bluetooth_connection"
    private const val KEY_HIDE_PLAYER_HANDLE = "hide_player_handle"
    private const val KEY_KEEP_SCREEN_ON = "keep_screen_on"
    private const val KEY_HIDE_MINI_LYRICS = "hide_mini_lyrics"
    private const val KEY_HIDE_STATUS_BAR_IN_PLAYER = "hide_status_bar_in_player"
    private const val KEY_HIDE_SONG_STATUS = "hide_song_status"
    private const val KEY_SHOW_QUEUE_HISTORY = "show_queue_history"
    private const val KEY_SWIPE_TO_PLAY_NEXT = "swipe_to_play_next"
    private const val KEY_SWIPE_COVER_TO_SKIP = "swipe_cover_to_skip"
    private const val KEY_DONT_REPEAT_SUGGESTIONS = "dont_repeat_suggestions"
    private const val KEY_PREFER_MUSIC_ONLY = "prefer_music_only"
    private const val KEY_HIDE_RECENTS = "hide_recents"
    private const val KEY_HIDE_HOME_VIDEOS = "hide_home_videos"
    private const val KEY_HIDE_TOP_PICKS = "hide_top_picks"
    private const val KEY_HIDE_HOME_MOODS = "hide_home_moods"
    private const val KEY_SQUARE_VIDEO_THUMBNAILS = "square_video_thumbnails"
    private const val KEY_SMART_VERSION_ALIGNMENT = "smart_version_alignment"
    private const val KEY_REDUCE_BLUR = "reduce_dynamic_blur"
    private const val KEY_DISABLE_BLEND_EFFECTS = "disable_blend_effects"
    private const val KEY_GLASS_OPACITY = "glass_opacity"
    private const val KEY_GLASS_ACCENT_TINT = "glass_accent_tint"
    private const val KEY_GLASS_STYLE = "glass_style"
    private const val KEY_SOLID_TRANSPARENCY = "solid_transparency"
    private const val KEY_LIGHT_GLASS = "light_glass"
    private const val KEY_BETA_UPDATES = "beta_updates"
    private const val KEY_WELCOME_SEEN = "welcome_seen"
    private const val KEY_LIBRARY_NOTICE_SEEN = "library_notice_seen"

    /** Names the welcome in the saved setting: a new welcome for a later update is a new id. */
    private const val WELCOME_ID = "rebrand-2"
    private const val KEY_LYRICS_BLUR = "lyrics_blur"
    private const val KEY_SHOW_DJ_TAB = "show_dj_tab"
    private const val KEY_SHOW_LIBRARY_STATS = "show_library_stats"
    private const val KEY_RECENT_SOURCES = "recent_sources"
    /** Kept well past the dozen Recents shows, so "My playlists" can be ordered by when each was last played. */
    private const val MAX_RECENT_SOURCES = 100
    private const val KEY_LIBRARY_LINK_ORDER = "library_link_order"
    private const val KEY_LIBRARY_HIDDEN_LINKS = "library_hidden_links"
    private const val KEY_LIBRARY_RECENTS_MODE = "library_recents_mode"
    private const val KEY_LYRICS_BLUR_AMOUNT = "lyrics_blur_amount"
    private const val KEY_ACCENT_COLOR = "accent_color"
    const val DEFAULT_LYRICS_BLUR_AMOUNT = 65
    private const val KEY_LYRICS_OFFSET_MS = "lyrics_offset_ms"
    private const val KEY_TRANSLATION_LANGUAGE = "translation_language"
    private const val KEY_ANIMATED_CANVAS = "animated_canvas"
    private const val KEY_BACKGROUND_VIDEO = "background_video"
    private const val KEY_CANVAS_OVER_CELLULAR = "canvas_over_cellular"
    private const val KEY_SPOTIFY_CANVAS_AUTO_HIDE = "spotify_canvas_auto_hide"
    private const val KEY_PRIORITIZE_SPOTIFY_CANVAS = "prioritize_spotify_canvas"
    private const val KEY_SIGNATURE_API_ENABLED = "signature_api_enabled"
    private const val KEY_SIGNATURE_API_URL = "signature_api_url"
    private const val KEY_COVER_MODE = "cover_mode"
    private const val KEY_FULL_BLEED_ARTWORK = "full_bleed_artwork"
    private const val KEY_HOME_LOCAL_SHELVES = "home_local_shelves"
    private const val KEY_HOME_LOCAL_WEIGHT = "home_local_weight"
    private const val KEY_DJ_VOICE = "dj_voice"
    private const val KEY_DJ_CHATTY = "dj_chatty"
    private const val KEY_DJ_LANGUAGE = "dj_language"
    private const val KEY_DJ_BLOCK_SIZE = "dj_block_size"
    private const val KEY_FULL_BLEED_DETAIL_ARTWORK = "full_bleed_detail_artwork"
    private const val KEY_PLAYER_THEME = "player_theme"
    private const val KEY_LEGACY_MESH_GRADIENT = "legacy_mesh_gradient"
    private const val KEY_LAST_PLAYER_SCREEN = "last_player_screen"
    private const val KEY_SYNCED_LYRICS = "synced_lyrics"
    private const val KEY_LYRICS_SOURCES = "lyrics_sources"
    private const val KEY_LYRICS_SOURCES_SEEN = "lyrics_sources_seen"
    private const val KEY_LYRICS_SOURCE_ORDER = "lyrics_source_order"
    private const val KEY_LYRICS_FAVORITES = "lyrics_favorites"
    private const val KEY_PRIORITIZE_SYLLABLE_SYNC = "prioritize_syllable_sync"
    private const val KEY_REPLAY_GENRES = "replay_genres"
    private const val KEY_FILTER_NON_MUSIC_AUDIO = "filter_non_music_audio"
    private const val KEY_SHOW_CACHE_FOLDER = "show_cache_folder"
    private const val KEY_LOCAL_MUSIC_SORT = "local_music_sort"
    private const val KEY_DOWNLOADED_MUSIC_SORT = "downloaded_music_sort"
    private const val KEY_DOWNLOADS_SOURCES = "downloads_sources"
    private const val KEY_DOWNLOADS_TECHNICAL = "downloads_technical"
    private const val KEY_SEPARATE_LOCAL_FOLDERS = "separate_local_folders"
    private const val KEY_FILTER_LOCAL_MUSIC = "filter_local_music"
    private const val KEY_LIBRARY_SORT = "library_sort"
    private const val KEY_LIBRARY_SECTION_VIEW_TYPE = "library_section_view_type"
    private const val KEY_DETAIL_SONG_SORTS = "detail_song_sorts"
    private const val KEY_LOCAL_MUSIC_VIEW_TYPE = "local_music_view_type"
    private const val KEY_DOWNLOADED_MUSIC_VIEW_TYPE = "downloaded_music_view_type"
    private const val KEY_LOCAL_MUSIC_FOLDER_URI = "local_music_folder_uri"
    private const val KEY_WEBDAV_URL = "webdav_url"
    private const val KEY_WEBDAV_USERNAME = "webdav_username"
    private const val KEY_SMB_HOST = "smb_host"
    private const val KEY_SMB_SHARE = "smb_share"
    private const val KEY_SMB_BASE_PATH = "smb_base_path"
    private const val KEY_SMB_USERNAME = "smb_username"
    private const val KEY_PROXY_ENABLED = "proxy_enabled"
    private const val KEY_PROXY_PROTOCOL = "proxy_protocol"
    private const val KEY_PROXY_HOST = "proxy_host"
    private const val KEY_PROXY_PORT = "proxy_port"
    private const val KEY_PROXY_USERNAME = "proxy_username"
    private const val KEY_PROXY_PASSWORD = "proxy_password"
    /** Turns keeping [playlistId] up to date from its source on or off; returns whether it is on afterwards. */
    fun toggleAutoRefreshPlaylist(playlistId: String): Boolean {
        val current = autoRefreshPlaylists.value
        val updated = if (playlistId in current) current - playlistId else current + playlistId
        autoRefreshPlaylists.value = updated
        prefs.edit().putString(KEY_AUTO_REFRESH_PLAYLISTS, updated.joinToString(",")).apply()
        return playlistId in updated
    }

    private const val KEY_AUTO_REFRESH_PLAYLISTS = "auto_refresh_playlists"

    /** Takes [ids] out of the pins: lists that no longer show anywhere must not count against the limit. */
    fun unpinAll(ids: Collection<String>) {
        val updated = pinnedPlaylists.value.filterNot { it in ids }
        if (updated.size == pinnedPlaylists.value.size) return
        pinnedPlaylists.value = updated
        prefs.edit().putString(KEY_PINNED_PLAYLISTS, updated.joinToString(",")).apply()
    }

    private const val KEY_PINNED_PLAYLISTS = "pinned_playlists"

    private const val KEY_LASTFM_ENABLED = "lastfm_enabled"
    private const val KEY_LASTFM_USERNAME = "lastfm_username"
    private const val KEY_LASTFM_SESSION_KEY = "lastfm_session_key"
    private const val KEY_LASTFM_API_KEY = "lastfm_api_key"
    private const val KEY_LASTFM_SECRET = "lastfm_secret"
    private const val KEY_LASTFM_ENDPOINT = "lastfm_endpoint"
    private const val KEY_LASTFM_SCROBBLE_ENABLED = "lastfm_scrobble_enabled"
    private const val KEY_LASTFM_NOW_PLAYING = "lastfm_now_playing"
    private const val KEY_LASTFM_PRIMARY_ARTIST_ONLY = "lastfm_primary_artist_only"
    private const val KEY_SCROBBLE_MIN_DURATION = "scrobble_min_duration"
    private const val KEY_SCROBBLE_DELAY_PERCENT = "scrobble_delay_percent"
    private const val KEY_SCROBBLE_DELAY_SECONDS = "scrobble_delay_seconds"
    private const val KEY_LISTENBRAINZ_ENABLED = "listenbrainz_enabled"
    private const val KEY_LISTENBRAINZ_TOKEN = "listenbrainz_token"
    private const val KEY_LISTENBRAINZ_PRIMARY_ARTIST_ONLY = "listenbrainz_primary_artist_only"
    private const val KEY_RESONANCE_ENABLED = "resonance_enabled"
    private const val KEY_RESONANCE_SERVER = "resonance_server"
    private const val KEY_RESONANCE_USERNAME = "resonance_username"
    private const val KEY_RESONANCE_API_KEY = "resonance_api_key"
    private const val KEY_RESONANCE_PRIMARY_ARTIST_ONLY = "resonance_primary_artist_only"
    private const val KEY_RESONANCE_THRESHOLD_PERCENT = "resonance_threshold_percent"
    private const val KEY_SPOTIFY_SPDC_TOKEN = "spotify_spdc_token"

    const val DEFAULT_RESONANCE_THRESHOLD_PERCENT = 45
    const val MIN_RESONANCE_THRESHOLD_PERCENT = 10
    const val MAX_RESONANCE_THRESHOLD_PERCENT = 100
    private const val KEY_SPOTIFY_ACCOUNT_ID = "spotify_account_id"

    private const val KEY_DISCORD_USERNAME = "discord_username"
    private const val KEY_DISCORD_NAME = "discord_name"
    private const val KEY_DISCORD_AVATAR = "discord_avatar"
    private const val KEY_DISCORD_RPC_ENABLED = "discord_rpc_enabled"
    private const val KEY_DISCORD_USE_DETAILS = "discord_use_details"
    private const val KEY_DISCORD_SHOW_AUDIO_QUALITY = "discord_show_audio_quality"
    private const val KEY_DISCORD_ADVANCED_MODE = "discord_advanced_mode"
    private const val KEY_DISCORD_STATUS = "discord_status"
    private const val KEY_DISCORD_ACTIVITY_TYPE = "discord_activity_type"
    private const val KEY_DISCORD_ACTIVITY_NAME = "discord_activity_name"
    private const val KEY_DISCORD_BUTTON_1_TEXT = "discord_button_1_text"
    private const val KEY_DISCORD_BUTTON_1_VISIBLE = "discord_button_1_visible"
    private const val KEY_DISCORD_BUTTON_2_TEXT = "discord_button_2_text"
    private const val KEY_DISCORD_BUTTON_2_VISIBLE = "discord_button_2_visible"
    private const val KEY_DISCORD_INFO_DISMISSED = "discord_info_dismissed"
    private const val KEY_LAST_VERSION_CODE = "last_version_code"
}




/** Somewhere music was played from: its page's id, its name, and the cover of the track that was playing. */
data class RecentSource(val id: String, val title: String, val thumbnailUrl: String?, val at: Long = 0L)
