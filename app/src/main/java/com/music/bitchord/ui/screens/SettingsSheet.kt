package com.music.bitchord.ui.screens

import com.music.bitchord.ui.components.alertAnswer
import dev.auden.connect.link.LinkManager
import dev.auden.connect.ui.LinkFlow
import dev.auden.connect.ui.deviceKind
import com.music.bitchord.ui.components.menuAnchor
import com.music.bitchord.BuildConfig
import com.music.bitchord.ui.components.SquirclePillShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.CompositionLocalProvider
import com.halilibo.richtext.markdown.Markdown
import com.halilibo.richtext.ui.RichTextStyle
import com.halilibo.richtext.ui.material3.RichText
import com.music.bitchord.data.ReleaseNotes
import com.music.bitchord.ui.icons.BitChordIcons
import com.music.bitchord.ui.icons.SfIcons
import com.music.bitchord.wear.WatchInstaller
import android.content.Context
import androidx.annotation.StringRes
import android.content.Intent
import android.media.AudioFormat
import android.media.audiofx.AudioEffect
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.ScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.VideocamOff
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Timelapse
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.SpeakerNotesOff
import androidx.compose.material.icons.rounded.SdStorage
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Recommend
import androidx.compose.material.icons.rounded.Opacity
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material.icons.rounded.MultipleStop
import androidx.compose.material.icons.rounded.LibraryBooks
import androidx.compose.material.icons.rounded.LabelOff
import androidx.compose.material.icons.rounded.InvertColorsOff
import androidx.compose.material.icons.rounded.HistoryToggleOff
import androidx.compose.material.icons.rounded.HideImage
import androidx.compose.material.icons.rounded.GTranslate
import androidx.compose.material.icons.rounded.FolderSpecial
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.DynamicFeed
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Construction
import androidx.compose.material.icons.rounded.Compress
import androidx.compose.material.icons.rounded.CompareArrows
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.BlurLinear
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.AccountTree
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.automirrored.rounded.Notes
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.rounded.Animation
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BlurOff
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.Brightness4
import androidx.compose.material.icons.rounded.Cached
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.FilterAlt
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.ViewCarousel
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.LocalOffer
import androidx.compose.material.icons.rounded.MusicOff
import androidx.compose.material.icons.rounded.MotionPhotosOff
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Draw
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.SignalCellularAlt
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.SurroundSound
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.WebAssetOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Waves
import androidx.compose.material.icons.rounded.Wifi
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatDelegate
import com.music.bitchord.data.lyrics.translationLanguageName
import com.music.bitchord.ui.components.GlassAlertDialog
import com.music.bitchord.ui.components.GlassStyle
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SwitchDefaults
import com.music.bitchord.ui.components.IosSwitch
import com.music.bitchord.ui.components.LiquidSlider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.unit.sp
import androidx.compose.ui.draw.alpha
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.positionChanged
import kotlin.math.abs
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalHapticFeedback
import com.music.bitchord.ui.haptics.HapticsSettings
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.viewinterop.AndroidView
import com.music.bitchord.AppIcon
import com.music.bitchord.ui.components.AccentChoice
import com.music.bitchord.ui.components.shown
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.SingletonImageLoader
import coil3.compose.AsyncImage
import com.music.bitchord.ui.components.PillSegmentedControl
import com.music.bitchord.ui.components.isGlassSupported
import com.music.bitchord.ui.components.languageDisplayNameRes
import com.music.bitchord.ui.components.MessageState
import com.music.bitchord.ui.components.RemoveRed
import com.music.bitchord.ui.components.SearchField
import com.music.bitchord.ui.components.thumbnailBorder
import com.music.bitchord.ui.performance.resolvePerformanceRefreshRate
import com.music.bitchord.ui.performance.supportedPerformanceRefreshRates
import com.music.bitchord.data.model.Account
import com.music.bitchord.data.LocalMediaRepository
import com.music.bitchord.data.NerdStats
import com.music.bitchord.data.scrobbling.LastFM
import com.music.bitchord.data.listentogether.ListenTogether
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.data.settings.OutputPcmMode
import com.music.bitchord.data.settings.BitPerfectMode
import com.music.bitchord.playback.AudioOutputStatus
import com.music.bitchord.playback.audio.bitperfect.BitPerfectOutput
import com.music.bitchord.data.settings.AutomixPerformanceMode
import com.music.bitchord.R
import com.music.bitchord.data.sources.DeviceCodecs
import com.music.bitchord.data.settings.AudioQuality
import com.music.bitchord.data.canvas.ClipKind
import com.music.bitchord.data.settings.DownloadQuality
import com.music.bitchord.data.settings.MixChoice
import com.music.bitchord.ui.player.description
import com.music.bitchord.ui.player.label
import com.music.bitchord.data.settings.ThemeMode
import com.music.bitchord.data.settings.BackdropMotion
import com.music.bitchord.data.settings.CoverMode
import com.music.bitchord.data.settings.PlayerTheme
import com.music.bitchord.data.stats.Backup
import com.music.bitchord.playback.AudioCache
import com.music.bitchord.data.settings.LastPlayerScreen
import com.music.bitchord.ui.screens.playereditor.PlayerEditorOption
import com.music.bitchord.ui.screens.playereditor.PlayerEditorZone
import com.music.bitchord.ui.screens.playereditor.PlayerPreview
import com.music.bitchord.ui.screens.playereditor.PlayerPreviewData
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import java.util.Locale

/**
 * Grouped settings, in the shape phones have taught people to expect: inset
 * cards of rows, a leading glyph per row, the current value on the right, and a
 * plain-language footer under any group whose effect isn't obvious from its
 * title. Anything with more than two choices opens a sheet rather than pushing
 * a row of chips into the layout.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    /** The window's width, for the gates that depend on it. */
    windowWidth: Dp,
    signedIn: Boolean,
    /** The YouTube Music profile the app listens as, for its row under Audio quality. */
    channelName: String?,
    onSwitchYtAccount: () -> Unit,
    account: Account?,
    onSignIn: () -> Unit,
    onSignOut: () -> Unit,
    onAccountScrobbling: () -> Unit,
    onEqualizer: () -> Unit,
    onOpenReplay: () -> Unit,
    /** Opens [DriveBackupScreen], under Backup and Restore. */
    onDriveBackup: () -> Unit,
    onLyricsSources: () -> Unit,
    onTranslationLanguage: () -> Unit,
    onSources: () -> Unit,
    onListenTogether: () -> Unit,
    onWearOs: () -> Unit,
    onSpotifyCanvasAuth: () -> Unit,
    onAppLanguage: () -> Unit,
    onAccentColor: () -> Unit,
    onEditSignatureApi: () -> Unit,
    /**
     * Asks before [mode] is turned on: it hands volume to the DAC at full
     * scale. Shown in the app's frosted alert, which needs the app's blur.
     */
    onConfirmBitPerfect: (BitPerfectMode) -> Unit,
    /** Asks before a DAC with no settable volume may play at full scale. */
    onConfirmFixedVolume: () -> Unit,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    /**
     * The category this page is, or null for the main page — which lists the
     * categories rather than their rows, until something is typed into its
     * search field.
     */
    section: SettingsCategory? = null,
    /** Opens one category as a page of its own. */
    onOpenSection: (SettingsCategory) -> Unit = {},
    /** Opens a choice with more options than its row can show, as a page. */
    onOpenChoice: (SettingsChoiceKind) -> Unit = {},
    /** The player as it is, for the small preview that opens its editor from Appearance. */
    playerPreview: PlayerPreviewData? = null,
    /** What the material's page shows its glass over. */
    currentSong: com.music.bitchord.data.model.Song? = null,
    /** Opens the player's editor, on one of its parts or, with null, as it stands. */
    onOpenPlayerEditor: (PlayerEditorZone?, PlayerEditorOption?) -> Unit = { _, _ -> },
) {
    val context = LocalContext.current

    val youtubePremiumAudio by AppSettings.youtubePremiumAudio.collectAsStateWithLifecycle()
    val wifiQuality by AppSettings.audioQualityWifi.collectAsStateWithLifecycle()
    val cellularQuality by AppSettings.audioQualityCellular.collectAsStateWithLifecycle()
    val metered by AppSettings.meteredConnection.collectAsStateWithLifecycle()
    val crossfade by AppSettings.crossfadeSeconds.collectAsStateWithLifecycle()
    val smartFade by com.music.bitchord.playback.SharedMix.shownOn.collectAsStateWithLifecycle()
    val hapticFeedback by AppSettings.hapticFeedbackEnabled.collectAsStateWithLifecycle()
    val automixPerformance by AppSettings.automixPerformanceMode.collectAsStateWithLifecycle()
    val skipSilence by AppSettings.skipSilence.collectAsStateWithLifecycle()
    val dolbyAtmos by AppSettings.dolbyAtmos.collectAsStateWithLifecycle()
    val directSourceStream by AppSettings.directSourceStream.collectAsStateWithLifecycle()
    // A property of the hardware, so it is read once rather than remembered
    // against a key that can never change — see [DeviceCodecs.playsDolbyAtmos],
    // which caches the codec-list walk for the life of the process.
    val dolbyAtmosSupported = DeviceCodecs.playsDolbyAtmos
    val spatialAudio by AppSettings.spatialAudio.collectAsStateWithLifecycle()
    val nerdStats by AppSettings.showNerdStats.collectAsStateWithLifecycle()
    val connectEnabled by AppSettings.connectEnabled.collectAsStateWithLifecycle()
    val connectPlayback by AppSettings.connectPlayback.collectAsStateWithLifecycle()
    // Linking is the phone's; a TV still finds its devices by account.
    val linksDevices = BuildConfig.CONNECT_PLATFORM == "android"
    remember { linksDevices.also { if (it) LinkManager.init(context.applicationContext) } }
    val linkedDevices by LinkManager.devices.collectAsStateWithLifecycle()
    val ownDeviceName by LinkManager.ownName.collectAsStateWithLifecycle()
    val librarySync by LinkManager.syncEnabled.collectAsStateWithLifecycle()
    val reduceAnimation by AppSettings.reduceAnimation.collectAsStateWithLifecycle()
    val showDjTab by AppSettings.showDjTab.collectAsStateWithLifecycle()
    val showLibraryStats by AppSettings.showLibraryStats.collectAsStateWithLifecycle()
    val solidMaterial by AppSettings.solidMaterial.collectAsStateWithLifecycle()
    val solidTransparency by AppSettings.solidTransparency.collectAsStateWithLifecycle()
    val disableBlendEffects by AppSettings.disableBlendEffects.collectAsStateWithLifecycle()
    val liquidGlassSupported = isGlassSupported()
    val signatureApiEnabled by AppSettings.signatureApiEnabled.collectAsStateWithLifecycle()
    val signatureApiUrl by AppSettings.signatureApiUrl.collectAsStateWithLifecycle()
    val homeShelfKinds by AppSettings.homeLocalShelves.collectAsStateWithLifecycle()
    val homeWeight by AppSettings.homeLocalWeight.collectAsStateWithLifecycle()
    val djVoice by AppSettings.djVoice.collectAsStateWithLifecycle()
    val djChatty by AppSettings.djChatty.collectAsStateWithLifecycle()
    val djBlockSize by AppSettings.djBlockSize.collectAsStateWithLifecycle()
    val fullBleedDetailArtwork by AppSettings.fullBleedDetailArtwork.collectAsStateWithLifecycle()
    val theme by AppSettings.themeMode.collectAsStateWithLifecycle()
    val accent by AppSettings.accentColor.collectAsStateWithLifecycle()
    val appFont by AppSettings.appFont.collectAsStateWithLifecycle()
    val sessionId by AppSettings.audioSessionId.collectAsStateWithLifecycle()
    val outputPcmMode by AppSettings.outputPcmMode.collectAsStateWithLifecycle()
    val preferUsbDac by AppSettings.preferUsbDac.collectAsStateWithLifecycle()
    val bitPerfectMode by AppSettings.bitPerfectMode.collectAsStateWithLifecycle()
    val bitPerfectStatus by BitPerfectOutput.status.collectAsStateWithLifecycle()
    val bitPerfectReady by BitPerfectOutput.ready.collectAsStateWithLifecycle()
    val dacVolume by BitPerfectOutput.hardwareVolume.collectAsStateWithLifecycle()
    val usbAllowFixedVolume by AppSettings.usbAllowFixedVolume.collectAsStateWithLifecycle()
    val convertForLimitedDac by AppSettings.convertForLimitedDac.collectAsStateWithLifecycle()
    val loudnessNormalization by AppSettings.loudnessNormalization.collectAsStateWithLifecycle()
    val loudnessOffOnSpeaker by AppSettings.loudnessOffOnSpeaker.collectAsStateWithLifecycle()
    val outputStatus by AudioOutputStatus.current.collectAsStateWithLifecycle()
    val playingFormat by NerdStats.current.collectAsStateWithLifecycle()
    val playingDolbyAtmos = playingFormat?.isDolbyAtmos == true
    val cacheLimitBytes by AppSettings.audioCacheLimitBytes.collectAsStateWithLifecycle()
    val showCacheFolder by AppSettings.showCacheFolder.collectAsStateWithLifecycle()
    val downloadQuality by AppSettings.downloadQuality.collectAsStateWithLifecycle()
    val downloadTemplate by AppSettings.downloadTemplate.collectAsStateWithLifecycle()
    val downloadConcurrency by AppSettings.downloadConcurrency.collectAsStateWithLifecycle()
    val lyricsExtras by AppSettings.lyricsDownloadExtras.collectAsStateWithLifecycle()
    val wifiOnlyDownloads by AppSettings.wifiOnlyDownloads.collectAsStateWithLifecycle()
    val exportDownloads by AppSettings.exportDownloads.collectAsStateWithLifecycle()
    val spotifySpdcToken by AppSettings.spotifySpdcToken.collectAsStateWithLifecycle()
    val downloadCanvas by AppSettings.downloadCanvas.collectAsStateWithLifecycle()
    val downloadAnimatedCovers by AppSettings.downloadAnimatedCovers.collectAsStateWithLifecycle()
    val syncDownloadedPlaylists by AppSettings.syncDownloadedPlaylists.collectAsStateWithLifecycle()
    val stopOnTaskRemoved by AppSettings.stopOnTaskRemoved.collectAsStateWithLifecycle()
    val autoPlayOnBluetoothConnection by AppSettings.autoPlayOnBluetoothConnection.collectAsStateWithLifecycle()
    val showQueueHistory by AppSettings.showQueueHistory.collectAsStateWithLifecycle()
    val swipeToPlayNext by AppSettings.swipeToPlayNext.collectAsStateWithLifecycle()
    val dontRepeatSuggestions by AppSettings.dontRepeatSuggestions.collectAsStateWithLifecycle()
    val preferMusicOnly by AppSettings.preferMusicOnly.collectAsStateWithLifecycle()
    val hideRecents by AppSettings.hideRecents.collectAsStateWithLifecycle()
    val hideHomeVideos by AppSettings.hideHomeVideos.collectAsStateWithLifecycle()
    val hideTopPicks by AppSettings.hideTopPicks.collectAsStateWithLifecycle()
    val hideHomeMoods by AppSettings.hideHomeMoods.collectAsStateWithLifecycle()
    val smartVersionAlignment by AppSettings.smartVersionAlignment.collectAsStateWithLifecycle()
    val filterNonMusicAudio by AppSettings.filterNonMusicAudio.collectAsStateWithLifecycle()
    val localMusicFolderUri by AppSettings.localMusicFolderUri.collectAsStateWithLifecycle()
    val highPerformanceMode by AppSettings.highPerformanceMode.collectAsStateWithLifecycle()
    val performanceRefreshRate by AppSettings.performanceRefreshRate.collectAsStateWithLifecycle()
    val currentDisplay = LocalView.current.display
    val supportedRefreshRates = remember(currentDisplay) {
        currentDisplay.supportedPerformanceRefreshRates()
    }
    val selectedPerformanceRefreshRate = remember(currentDisplay, performanceRefreshRate) {
        currentDisplay.resolvePerformanceRefreshRate(performanceRefreshRate)
    }

    LaunchedEffect(selectedPerformanceRefreshRate, performanceRefreshRate) {
        if (selectedPerformanceRefreshRate != performanceRefreshRate) {
            AppSettings.setPerformanceRefreshRate(selectedPerformanceRefreshRate)
        }
    }

    // Scrobbling states
    val lastfmEnabled by AppSettings.lastfmEnabled.collectAsStateWithLifecycle()
    val lastfmUsername by AppSettings.lastfmUsername.collectAsStateWithLifecycle()
    val lastfmSessionKey by AppSettings.lastfmSessionKey.collectAsStateWithLifecycle()
    val lastfmScrobbleEnabled by AppSettings.lastfmScrobbleEnabled.collectAsStateWithLifecycle()
    val lastfmNowPlayingEnabled by AppSettings.lastfmNowPlaying.collectAsStateWithLifecycle()
    val scrobbleMinDuration by AppSettings.scrobbleMinDuration.collectAsStateWithLifecycle()
    val scrobbleDelayPercent by AppSettings.scrobbleDelayPercent.collectAsStateWithLifecycle()
    val scrobbleDelaySeconds by AppSettings.scrobbleDelaySeconds.collectAsStateWithLifecycle()
    val listenBrainzEnabled by AppSettings.listenBrainzEnabled.collectAsStateWithLifecycle()
    val listenBrainzToken by AppSettings.listenBrainzToken.collectAsStateWithLifecycle()

    val replayGenres by AppSettings.replayGenres.collectAsStateWithLifecycle()

    // Read here so the row can say "In a party · ABC123" rather than making
    // somebody open the screen to find out whether they are still in one.
    val party by ListenTogether.state.collectAsStateWithLifecycle()

    // Filters the rows below — see [SettingsSearch]. Blank shows everything,
    // exactly as if the field weren't there.
    // Saveable so a search survives a trip into one of the pages it found.
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var pickingDownloadLayout by remember { mutableStateOf(false) }
    var askingClips by remember { mutableStateOf<ClipKind?>(null) }
    var managingDownloads by remember { mutableStateOf(false) }
    var pickingLyricsExtras by remember { mutableStateOf(false) }
    // The folder the listener opened for lyrics and covers; re-read after the picker or "stop using".
    var libraryFolderRevision by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    val libraryFolderPicker = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocumentTree(),
    ) { tree ->
        if (tree != null) {
            runCatching { com.music.bitchord.download.LibraryFolder.grant(context, tree) }
            libraryFolderRevision++
        }
    }
    // What the last export or import did, shown on the row that did it rather
    // than as a toast: a backup is the one action here whose outcome nobody can
    // check by looking at the app afterwards. Held per direction, or an import's
    // result reports itself under the word "Export".
    var exportStatus by remember { mutableStateOf<String?>(null) }
    var importStatus by remember { mutableStateOf<String?>(null) }
    var confirmImport by remember { mutableStateOf(false) }
    var confirmClearSongCache by remember { mutableStateOf(false) }
    var confirmRemoveDownloads by remember { mutableStateOf(false) }
    var managingDownloadsList by remember { mutableStateOf(false) }
    val savedDownloads by com.music.bitchord.download.Downloads.saved.collectAsStateWithLifecycle()
    // Bumped by what changes the numbers on Storage without the song cache noticing: the image cache being cleared.
    var storageTick by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    val songCacheRevision by AudioCache.contentsChanged.collectAsStateWithLifecycle()
    var showPerformanceWarning by remember { mutableStateOf(false) }
    var showPerformanceConfirmation by remember { mutableStateOf(false) }
    val backupScope = rememberCoroutineScope()

    val batterySettingsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) {
        showPerformanceConfirmation = true
    }
    val localMusicFolderPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree(),
    ) { folder ->
        if (folder == null) return@rememberLauncherForActivityResult
        runCatching {
            context.contentResolver.takePersistableUriPermission(
                folder,
                Intent.FLAG_GRANT_READ_URI_PERMISSION,
            )
        }
        AppSettings.setLocalMusicFolderUri(folder.toString())
    }

    /**
     * Both halves go through the system document picker rather than a path of
     * this app's own choosing. That is what puts the file somewhere the user can
     * actually find it — Drive, Files, a folder they already back up — and it
     * means neither direction needs a storage permission, since the grant
     * arrives with the document they picked.
     */
    val exportPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { target ->
        if (target == null) return@rememberLauncherForActivityResult
        backupScope.launch {
            exportStatus = Backup.exportTo(context, target).fold(
                onSuccess = { months ->
                    context.getString(R.string.export_succeeded, context.countOfMonths(months))
                },
                onFailure = {
                    context.getString(R.string.export_failed, it.message ?: context.getString(R.string.unknown_error))
                },
            )
        }
    }
    val importPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { source ->
        if (source == null) return@rememberLauncherForActivityResult
        backupScope.launch {
            importStatus = Backup.importFrom(context, source).fold(
                onSuccess = {
                    context.getString(R.string.import_succeeded, context.countOfMonths(it.months), it.from)
                },
                onFailure = {
                    context.getString(R.string.import_failed, it.message ?: context.getString(R.string.unknown_error))
                },
            )
        }
    }
    var showListenBrainzTokenDialog by remember { mutableStateOf(false) }
    var showLastfmLoginDialog by remember { mutableStateOf(false) }
    val scrobbleScope = rememberCoroutineScope()

    val version = remember(context) {
        runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        }.getOrNull() ?: "1.0"
    }

    // Made fresh on every pass rather than remembered: it tallies the rows
    // that answered to the query, and that tally has to start from zero each
    // time the query changes.
    //
    // A category page shows all of its rows, so it searches for nothing. The
    // main page searches every category at once: typed into, it lays out the
    // rows that answer from all of them, as the single page Settings once was.
    val search = SettingsSearch(if (section == null) searchQuery else "", inPage = section != null)
    val searching = section == null && searchQuery.isNotBlank()
    fun shows(category: SettingsCategory) = section == category || searching
    val watchAvailable = remember { WatchInstaller.available(context) }

    // What is left after a keystroke is a different list, and the offset the
    // last one was scrolled to means nothing in it.
    val scrollState = rememberSaveable(saver = ScrollState.Saver) { ScrollState(0) }
    var isFirstSearchComposition by remember { mutableStateOf(true) }
    LaunchedEffect(searchQuery) {
        if (isFirstSearchComposition) {
            // Skip the initial composition — on Activity recreation, and on
            // coming back from a page opened here: rememberSaveable already
            // restored the scroll position and the query it belongs to.
            isFirstSearchComposition = false
        } else {
            isFirstSearchComposition = false
            scrollState.scrollTo(0)
        }
    }

    // Its own shape: the preview holds still and only what is under it scrolls.
    if (section == SettingsCategory.MATERIAL) {
        MaterialSettingsPage(currentSong, contentPadding, modifier)
        return
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(scrollState)
            .padding(contentPadding),
    ) {
        SettingsPageTitle(stringResource(section?.title ?: R.string.settings))
        // The two pages that used to be most of Appearance, a tap away at the top of it.
        if (section == SettingsCategory.DOWNLOADS) {
            val storageUsage by androidx.compose.runtime.produceState<StorageUsage?>(
                null, songCacheRevision, storageTick, cacheLimitBytes, managingDownloads,
            ) {
                value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { measureStorage(context) }
            }
            StorageOverview(storageUsage)
            SettingsGroup(topSpacing = 14.dp) {
                DestructiveRow(
                    label = stringResource(R.string.storage_remove_downloads),
                    enabled = savedDownloads.isNotEmpty(),
                    color = RemoveRed,
                    onClick = { confirmRemoveDownloads = true },
                )
                RowDivider(start = ROW_INSET)
                DestructiveRow(
                    label = stringResource(R.string.storage_clear_caches),
                    color = RemoveRed,
                    onClick = { confirmClearSongCache = true },
                )
                RowDivider(start = ROW_INSET)
                DestructiveRow(
                    label = stringResource(R.string.manage_downloads),
                    enabled = savedDownloads.isNotEmpty(),
                    color = MaterialTheme.colorScheme.onBackground,
                    onClick = { managingDownloadsList = true },
                )
            }
        }
        if (section == null) {
            SearchField(
                query = searchQuery,
                onQueryChange = { searchQuery = it },
                onSubmit = {},
                placeholder = stringResource(R.string.settings_search_hint),
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 4.dp),
            )

            if (!searching && linksDevices) {
                ConnectSettingsCard(
                    linkedDevices,
                    onOpenOptions = { onOpenSection(SettingsCategory.CONNECT) },
                    onOpenDevices = { onOpenSection(SettingsCategory.CONNECT_DEVICES) },
                )
            }

            SearchableSettingsGroup(search) {
            }

            // The categories, each a page of its own — until there is a query,
            // when their rows answer here instead (below).
            if (!searching) {
                SettingsCategoryList(onOpen = onOpenSection)
            }
        }

        // The row that used to sit at the top of this group was called
        // "Lossless / HQ Audio" and toggled `SourceRegistry.setModuleEnabled` —
        // it switched the *module source* on and off, not lossless. Sources
        // above lists that as the module's own row now. Lossless itself is no
        // longer a setting at all — see
        // [SourceResolver.requestForNow][com.music.bitchord.data.sources.SourceResolver.requestForNow].
        // YouTube Music's own options live here and in Transfer, not in the account: which of its profiles the app
        // listens as, and whether the signed-in session may reach Premium's higher Opus rung.
        if (shows(SettingsCategory.AUDIO_QUALITY) && signedIn) SearchableSettingsGroup(
            search,
            header = stringResource(R.string.transfer_yt_music),
        ) {
            val listenAsTitle = stringResource(R.string.listen_as)
            row(listenAsTitle, "youtube", "account", "profile", "channel") {
                SettingsRow(
                    icon = SfIcons.SwitchAccount,
                    title = listenAsTitle,
                    subtitle = channelName ?: stringResource(R.string.default_youtube_profile),
                    onClick = onSwitchYtAccount,
                )
            }
            val premiumTitle = stringResource(R.string.youtube_premium_audio)
            row(premiumTitle, "youtube", "premium", "opus", divided = false) {
                SettingsRow(
                    icon = SfIcons.AutoAwesome,
                    title = premiumTitle,
                    subtitle = stringResource(R.string.youtube_premium_audio_subtitle),
                    trailing = {
                        IosSwitch(
                            checked = youtubePremiumAudio,
                            onCheckedChange = AppSettings::setYoutubePremiumAudio,
                        )
                    },
                    onClick = { AppSettings.setYoutubePremiumAudio(!youtubePremiumAudio) },
                )
            }
        }

        if (shows(SettingsCategory.AUDIO_QUALITY)) SearchableSettingsGroup(
        search,
        header = stringResource(R.string.settings_block_aq_streaming),
            dividerStart = ROW_INSET,
    ) {
            val sourceTitle = stringResource(R.string.source)
            val sourceSubtitle = stringResource(R.string.sources_subtitle)
            row(sourceTitle, sourceSubtitle, "addon", "lossless") {
                SettingsRow(
                    title = sourceTitle,
                    onClick = onSources,
                )
            }
            // One line on purpose: it qualifies the row above rather than
            // being a setting of its own, so it reads as part of Sources.
            val directSourceTitle = stringResource(R.string.direct_source_stream)
            // Drawn like the animated-cover cellular line: no icon, no divider.
            row(directSourceTitle, "addon", "direct", "prefetch", "read-ahead", divided = false) {
                // Off for the length of a party: holding every fetch until a
                // track is about to play would leave this phone behind the
                // others at each sync — see [DirectSourceGate.isActive].
                SettingsSubRow(
                    title = directSourceTitle,
                    checked = directSourceStream && !party.inParty,
                    onCheckedChange = AppSettings::setDirectSourceStream,
                    subtitle = stringResource(R.string.direct_source_stream_in_party).takeIf { party.inParty },
                    enabled = !party.inParty,
                )
            }
            val onWifiTitle = stringResource(R.string.on_wifi)
            row(onWifiTitle, "wi-fi", "streaming quality") {
                SettingsRow(
                    title = onWifiTitle,
                    badge = stringResource(R.string.in_use).takeIf { metered == false },
                    value = wifiQuality.localizedLabel(),
                    onClick = { onOpenChoice(SettingsChoiceKind.AUDIO_QUALITY_WIFI) },
                )
            }
            val onMobileDataTitle = stringResource(R.string.on_mobile_data)
            row(onMobileDataTitle, "cellular", "streaming quality") {
                SettingsRow(
                    title = onMobileDataTitle,
                    badge = stringResource(R.string.in_use).takeIf { metered == true },
                    value = cellularQuality.localizedLabel(),
                    onClick = { onOpenChoice(SettingsChoiceKind.AUDIO_QUALITY_CELLULAR) },
                )
            }
            // Sits with the quality ceilings rather than with Playback: it
            // decides which version of a track gets fetched, the same question
            // the two rows above answer, and not how one is played back.
            //
            // Greyed rather than hidden where the device can't decode E-AC-3.
            // A missing row reads as a feature the app doesn't have; a disabled
            // one with a reason under it is the difference between "BitChord
            // has no Atmos" and "this phone has no Dolby decoder", and only the
            // second is true. The stored preference is left untouched either
            // way — see [AppSettings.dolbyAtmos].
            val dolbyAtmosTitle = stringResource(R.string.dolby_atmos)
            row(dolbyAtmosTitle, "surround", "e-ac-3") {
                BypassedByBitPerfect(bitPerfectReady) {
                    SettingsRow(
                        title = dolbyAtmosTitle,
                        subtitle = stringResource(
                            if (dolbyAtmosSupported) {
                                R.string.dolby_atmos_subtitle
                            } else {
                                R.string.dolby_atmos_unavailable
                            },
                        ),
                        enabled = dolbyAtmosSupported,
                        trailing = {
                            IosSwitch(
                                checked = dolbyAtmos && dolbyAtmosSupported,
                                onCheckedChange = AppSettings::setDolbyAtmos,
                                enabled = dolbyAtmosSupported,
                            )
                        },
                        onClick = { AppSettings.setDolbyAtmos(!dolbyAtmos) },
                    )
                }
            }
        }

        if (shows(SettingsCategory.AUDIO_QUALITY)) SearchableSettingsGroup(
            search,
            header = stringResource(R.string.settings_block_aq_downloads),
            dividerStart = ROW_INSET,
        ) {
            val downloadQualityTitle = stringResource(R.string.download_quality)
            row(downloadQualityTitle, "offline", "lossless") {
                SettingsRow(
                    title = downloadQualityTitle,
                    value = downloadQuality.localizedLabel(),
                    onClick = { onOpenChoice(SettingsChoiceKind.DOWNLOAD_QUALITY) },
                )
            }
            // Reads as part of Download quality above it, not as a setting
            // of its own — same treatment as Play animated cover over
            // cellular gets under Animated cover art.
            val downloadWifiOnlyTitle = stringResource(R.string.download_wifi_only)
            row(downloadWifiOnlyTitle, "wi-fi", "cellular", divided = false) {
                SettingsSubRow(
                    title = downloadWifiOnlyTitle,
                    checked = wifiOnlyDownloads,
                    onCheckedChange = AppSettings::setWifiOnlyDownloads,
                    badge = stringResource(R.string.blocking).takeIf { wifiOnlyDownloads && metered == true },
                )
            }
        }

        if (shows(SettingsCategory.AUDIO_QUALITY)) SearchableSettingsGroup(
            search,
            header = stringResource(R.string.settings_block_output),
        ) {
            val outputPrecisionTitle = stringResource(R.string.output_precision)
            row(outputPrecisionTitle, "pcm", "bit depth", "sample rate", "dac") {
                SettingsRow(
                    icon = SfIcons.GraphicEq,
                    title = outputPrecisionTitle,
                    subtitle = buildString {
                        append(outputStatus.sink)
                        append(" · ")
                        append(outputStatus.deviceName)
                        (outputStatus.actualSampleRateHz ?: outputStatus.sampleRatesHz.firstOrNull())
                            ?.let { append(" · ${it / 1000.0} kHz") }
                        append(" · ")
                        append(AudioOutputStatus.encodingLabel(outputStatus))
                    },
                )
                SegmentedControl(
                    options = OutputPcmMode.entries.map(OutputPcmMode::label),
                    selectedIndex = OutputPcmMode.entries.indexOf(outputPcmMode),
                    onSelect = { AppSettings.setOutputPcmMode(OutputPcmMode.entries[it]) },
                    modifier = Modifier.padding(start = TEXT_INSET, end = ROW_INSET, bottom = 14.dp),
                )
            }
            val preferUsbDacTitle = stringResource(R.string.prefer_usb_dac)
            row(preferUsbDacTitle, "headphone", "output") {
                SettingsSubRow(
                    title = preferUsbDacTitle,
                    checked = preferUsbDac,
                    onCheckedChange = AppSettings::setPreferUsbDac,
                    badge = stringResource(R.string.connected).takeIf { outputStatus.isUsb },
                )
            }
            val bitPerfectTitle = stringResource(R.string.bit_perfect_output)
            row(bitPerfectTitle, "usb", "dac", "exclusive", "hi-res", "bitperfect") {
                // The mode and the device it names can both be long, so they
                // go under the title rather than beside it, where they left
                // the title and status no room.
                SettingsRow(
                    icon = SfIcons.Usb,
                    title = bitPerfectTitle,
                    subtitleContent = {
                        Column {
                            Text(
                                text = bitPerfectSubtitle(bitPerfectMode, bitPerfectStatus),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = bitPerfectMode.localizedLabel(),
                                modifier = Modifier.padding(top = 2.dp),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    },
                    onClick = { onOpenChoice(SettingsChoiceKind.BIT_PERFECT) },
                )
            }
            // The DAC's own attenuator: the only volume direct USB has, since
            // nothing upstream may scale a sample. It and the row after it
            // belong to Bit-perfect output, so neither is divided from it.
            dacVolume?.let { volume ->
                val dacVolumeTitle = stringResource(R.string.dac_volume)
                row(dacVolumeTitle, "volume", "usb", "dac", divided = false) {
                    SliderRow(
                        icon = SfIcons.VolumeUp,
                        title = dacVolumeTitle,
                        subtitle = stringResource(R.string.dac_volume_subtitle),
                        value = "%.1f dB".format(volume.currentDb),
                        sliderValue = volume.currentDb.toFloat(),
                        onSliderValue = { BitPerfectOutput.setHardwareVolume(it.toDouble()) },
                        valueRange = volume.minDb.toFloat()..volume.maxDb.toFloat(),
                        steps = 0,
                    )
                }
            }
            if (bitPerfectMode == BitPerfectMode.USB_DIRECT) {
                val fixedVolumeTitle = stringResource(R.string.usb_allow_fixed_volume)
                row(fixedVolumeTitle, "volume", "usb", "dac", divided = false) {
                    SettingsSubRow(
                        title = fixedVolumeTitle,
                        subtitle = stringResource(R.string.usb_allow_fixed_volume_subtitle),
                        checked = usbAllowFixedVolume,
                        onCheckedChange = { on ->
                            if (on) onConfirmFixedVolume() else AppSettings.setUsbAllowFixedVolume(false)
                        },
                    )
                }
            }
            if (bitPerfectMode != BitPerfectMode.OFF && bitPerfectMode.isSupported) {
                val convertTitle = stringResource(R.string.convert_for_limited_dac)
                row(convertTitle, "convert", "resample", "usb", "dac", "bitperfect", divided = false) {
                    SettingsSubRow(
                        title = convertTitle,
                        subtitle = stringResource(R.string.convert_for_limited_dac_subtitle),
                        checked = convertForLimitedDac,
                        onCheckedChange = AppSettings::setConvertForLimitedDac,
                    )
                }
            }
        }

        if (shows(SettingsCategory.AUDIO_QUALITY)) SearchableSettingsGroup(
            search,
            header = stringResource(R.string.settings_block_sound_effects),
            footer = stringResource(R.string.bit_perfect_bypassed_footer).takeIf { bitPerfectReady },
        ) {
            // The system panel is not listed here as well. A device with a
            // Dolby or Dirac panel has something BitChord cannot reproduce and
            // keeps its row — but one level in, at the foot of the equaliser
            // screen, rather than as a second equaliser entry alongside ours.
            val equalizerTitle = stringResource(R.string.equalizer)
            row(equalizerTitle, "eq", "bass", "treble") {
                BypassedByBitPerfect(bitPerfectReady) {
                    SettingsRow(
                        icon = Icons.Rounded.Equalizer,
                        title = equalizerTitle,
                        onClick = onEqualizer,
                    )
                }
            }
            val loudnessTitle = stringResource(R.string.loudness_normalization)
            row(loudnessTitle, "loudness", "volume", "normalize", "replaygain", "lufs") {
                BypassedByBitPerfect(bitPerfectReady) {
                    SettingsRow(
                        icon = Icons.Rounded.Compress,
                        title = loudnessTitle,
                        subtitle = stringResource(R.string.loudness_normalization_subtitle),
                        trailing = {
                            IosSwitch(
                                checked = loudnessNormalization,
                                onCheckedChange = AppSettings::setLoudnessNormalization,
                            )
                        },
                        onClick = { AppSettings.setLoudnessNormalization(!loudnessNormalization) },
                    )
                    val inkColor = MaterialTheme.colorScheme.onSurface
                    IllustrationCard(height = 64.dp) { loudnessPreview(loudnessNormalization, inkColor) }
                }
            }
            val loudnessSpeakerTitle = stringResource(R.string.loudness_off_on_speaker)
            row(loudnessSpeakerTitle, "loudness", "speaker", "normalize") {
                BypassedByBitPerfect(bitPerfectReady) {
                    SettingsSubRow(
                        title = loudnessSpeakerTitle,
                        checked = loudnessOffOnSpeaker,
                        onCheckedChange = AppSettings::setLoudnessOffOnSpeaker,
                    )
                }
            }
            val autoPlayOnBluetoothConnectionTitle = stringResource(R.string.auto_play_on_bluetooth_connection)
            row(autoPlayOnBluetoothConnectionTitle, "bluetooth", "auto", "play") {
                SettingsRow(
                    icon = BitChordIcons.BluetoothBroadcast,
                    title = autoPlayOnBluetoothConnectionTitle,
                    subtitle = stringResource(R.string.auto_play_on_bluetooth_connection_subtitle),
                    trailing = {
                        IosSwitch(
                            checked = autoPlayOnBluetoothConnection,
                            onCheckedChange = AppSettings::setAutoPlayOnBluetoothConnection,
                        )
                    },
                    onClick = { AppSettings.setAutoPlayOnBluetoothConnection(!autoPlayOnBluetoothConnection) },
                )
            }
            val spatialAudioTitle = stringResource(R.string.spatial_audio)
            row(spatialAudioTitle, "surround", "3d") {
                BypassedByBitPerfect(bitPerfectReady) {
                    SettingsRow(
                        icon = SfIcons.SurroundSound,
                        title = spatialAudioTitle,
                        // Widening a JOC stream would fight the object-based mix
                        // Dolby has already spatialized, so the service holds this
                        // off for the duration of an Atmos track — see
                        // `PlaybackService.applySpatialAudioEnabled`. Said on the
                        // row because the switch stays where the listener left it,
                        // and a switch reading "on" over an effect that is not
                        // running is the same silent lie the equaliser screen used
                        // to tell.
                        subtitle = if (playingDolbyAtmos) {
                            stringResource(R.string.spatial_audio_atmos_subtitle)
                        } else {
                            stringResource(R.string.spatial_audio_subtitle)
                        },
                        trailing = {
                            IosSwitch(
                                checked = spatialAudio,
                                onCheckedChange = AppSettings::setSpatialAudio,
                            )
                        },
                        onClick = { AppSettings.setSpatialAudio(!spatialAudio) },
                    )
                }
            }
            val skipSilenceTitle = stringResource(R.string.skip_silence)
            row(skipSilenceTitle, "silence") {
                BypassedByBitPerfect(bitPerfectReady) {
                    SettingsRow(
                        icon = SfIcons.VolumeOff,
                        title = skipSilenceTitle,
                        // Silence skipping is Media3's own processor, and
                        // `DefaultAudioSink.configure` appends that processor list
                        // only on its 16-bit branch — the float branch gets the
                        // format converter and nothing else. So on a float track
                        // this switch really does nothing, and the row says so
                        // rather than letting someone toggle it and wonder. The
                        // equaliser is unaffected: it runs upstream of that sink.
                        subtitle = if (outputStatus.actualEncoding == AudioFormat.ENCODING_PCM_FLOAT) {
                            stringResource(R.string.skip_silence_float_subtitle)
                        } else {
                            stringResource(R.string.skip_silence_subtitle)
                        },
                        trailing = {
                            IosSwitch(
                                checked = skipSilence,
                                onCheckedChange = AppSettings::setSkipSilence,
                            )
                        },
                        onClick = { AppSettings.setSkipSilence(!skipSilence) },
                    )
                    val inkColor = MaterialTheme.colorScheme.onSurface
                    IllustrationCard(height = 56.dp) { skipSilencePreview(skipSilence, inkColor) }
                }
            }
        }

        if (shows(SettingsCategory.PLAYBACK)) SearchableSettingsGroup(
            search,
            header = stringResource(R.string.settings_block_transitions),
        ) {
            // Automix decides its own length from each pair of tracks —
            // tempo, key, structure — so it replaces the manual slider rather
            // than needing it set to anything first.
            if (!smartFade) {
                val crossfadeTitle = stringResource(R.string.crossfade)
                row(crossfadeTitle, "fade", "gapless") {
                    BypassedByBitPerfect(bitPerfectReady) {
                        SliderRow(
                            icon = SfIcons.Waves,
                            title = crossfadeTitle,
                            value = if (crossfade == 0) stringResource(R.string.off) else "${crossfade}s",
                            sliderValue = crossfade.toFloat(),
                            onSliderValue = { AppSettings.setCrossfadeSeconds(it.roundToInt()) },
                            valueRange = 0f..12f,
                            steps = 11,
                        )
                    }
                }
            }
            val automixTitle = stringResource(R.string.automix)
            row(automixTitle, "crossfade", "smart fade", "mix") {
                BypassedByBitPerfect(bitPerfectReady) {
                    SettingsRow(
                        icon = Icons.Rounded.MultipleStop,
                        title = automixTitle,
                        subtitle = if (smartFade) {
                            stringResource(R.string.automix_enabled_subtitle)
                        } else {
                            stringResource(R.string.automix_disabled_subtitle)
                        },
                        trailing = {
                            IosSwitch(
                                checked = smartFade,
                                onCheckedChange = AppSettings::setSmartFadeEnabled,
                            )
                        },
                        onClick = { AppSettings.setSmartFadeEnabled(!smartFade) },
                    )
                    val inkColor = MaterialTheme.colorScheme.onSurface
                    IllustrationCard(height = 72.dp) { transitionPreview(crossfade, smartFade, inkColor) }
                }
            }
            if (smartFade) {
                val transitionTitle = stringResource(R.string.automix_transition)
                row(transitionTitle, "automix", "loop", "filter", "echo", "bass", "crossfade", "gapless", "mix") {
                    BypassedByBitPerfect(bitPerfectReady) {
                        val transition by AppSettings.automixTransition.collectAsStateWithLifecycle()
                        SettingsRow(
                            icon = SfIcons.Waves,
                            title = transitionTitle,
                            value = transition.label(),
                            onClick = { onOpenChoice(SettingsChoiceKind.AUTOMIX_TRANSITION) },
                        )
                    }
                }
            }
            val automixPerformanceTitle = stringResource(R.string.automix_performance)
            row(automixPerformanceTitle, "cpu", "battery") {
                BypassedByBitPerfect(bitPerfectReady) {
                    SettingsRow(
                        icon = SfIcons.Tune,
                        title = automixPerformanceTitle,
                        value = automixPerformance.localizedLabel(),
                        onClick = { onOpenChoice(SettingsChoiceKind.AUTOMIX_PERFORMANCE) },
                    )
                }
            }
        }

        if (shows(SettingsCategory.PLAYBACK)) SearchableSettingsGroup(
            search,
            header = stringResource(R.string.settings_block_queue),
            dividerStart = ROW_INSET,
        ) {
            val playNextOnSwipeTitle = stringResource(R.string.play_next_on_swipe)
            row(playNextOnSwipeTitle, "swipe", "queue") {
                SettingsRow(
                    title = playNextOnSwipeTitle,
                    subtitle = if (swipeToPlayNext) {
                        stringResource(R.string.swipe_plays_next)
                    } else {
                        stringResource(R.string.swipe_adds_to_queue)
                    },
                    trailing = {
                        IosSwitch(
                            checked = swipeToPlayNext,
                            onCheckedChange = AppSettings::setSwipeToPlayNext,
                        )
                    },
                    onClick = { AppSettings.setSwipeToPlayNext(!swipeToPlayNext) },
                )
            }
            val dontRepeatSongsTitle = stringResource(R.string.dont_repeat_songs)
            row(dontRepeatSongsTitle, "radio", "suggestions") {
                SettingsRow(
                    title = dontRepeatSongsTitle,
                    subtitle = stringResource(R.string.dont_repeat_songs_subtitle),
                    trailing = {
                        IosSwitch(
                            checked = dontRepeatSuggestions,
                            onCheckedChange = AppSettings::setDontRepeatSuggestions,
                        )
                    },
                    onClick = { AppSettings.setDontRepeatSuggestions(!dontRepeatSuggestions) },
                )
            }
            val showQueueHistoryTitle = stringResource(R.string.show_queue_history)
            row(showQueueHistoryTitle, "player", "queue", "history", "previously played") {
                SettingsRow(
                    title = showQueueHistoryTitle,
                    trailing = {
                        IosSwitch(
                            checked = showQueueHistory,
                            onCheckedChange = AppSettings::setShowQueueHistory,
                        )
                    },
                    onClick = { AppSettings.setShowQueueHistory(!showQueueHistory) },
                )
            }
            val stopMusicOnCloseTitle = stringResource(R.string.stop_music_on_close)
            row(stopMusicOnCloseTitle, "notification", "background") {
                SettingsRow(
                    title = stopMusicOnCloseTitle,
                    subtitle = stringResource(R.string.stop_music_on_close_subtitle),
                    trailing = {
                        IosSwitch(
                            checked = stopOnTaskRemoved,
                            onCheckedChange = AppSettings::setStopOnTaskRemoved,
                        )
                    },
                    onClick = { AppSettings.setStopOnTaskRemoved(!stopOnTaskRemoved) },
                )
            }
        }

        if (shows(SettingsCategory.PLAYBACK)) SearchableSettingsGroup(
            search,
            header = stringResource(R.string.settings_block_versions),
            dividerStart = ROW_INSET,
        ) {
            val replaceVideosTitle = stringResource(R.string.prefer_music_only)
            row(replaceVideosTitle, "video", "audio", "music video", "convert", "song", "replace", "track") {
                SettingsRow(
                    title = replaceVideosTitle,
                    subtitle = stringResource(R.string.prefer_music_only_subtitle),
                    trailing = {
                        IosSwitch(
                            checked = preferMusicOnly,
                            onCheckedChange = AppSettings::setPreferMusicOnly,
                        )
                    },
                    onClick = { AppSettings.setPreferMusicOnly(!preferMusicOnly) },
                )
            }
            val smartAlignmentTitle = stringResource(R.string.smart_version_alignment)
            row(smartAlignmentTitle, "alignment", "sync", "waveform", "video", "audio", "skit", "intro") {
                SettingsRow(
                    title = smartAlignmentTitle,
                    subtitle = stringResource(R.string.smart_version_alignment_subtitle),
                    trailing = {
                        IosSwitch(
                            checked = smartVersionAlignment,
                            onCheckedChange = AppSettings::setSmartVersionAlignment,
                        )
                    },
                    onClick = { AppSettings.setSmartVersionAlignment(!smartVersionAlignment) },
                )
            }
        }

        if (shows(SettingsCategory.CONNECT) && linksDevices) {
            SearchableSettingsGroup(search, dividerStart = ROW_INSET) {
                val masterTitle = stringResource(R.string.auden_connect)
                row(masterTitle, "auden connect", "connect", "devices", "computer", "desktop", "pc", "equipo") {
                    SettingsRow(
                        title = masterTitle,
                        subtitle = stringResource(R.string.connect_master_subtitle),
                        trailing = {
                            IosSwitch(checked = connectEnabled, onCheckedChange = AppSettings::setConnectEnabled)
                        },
                        onClick = { AppSettings.setConnectEnabled(!connectEnabled) },
                    )
                }
            }
            // Locked with the switch above off, each still showing its own value.
            SearchableSettingsGroup(search, dividerStart = ROW_INSET) {
                val connectTitle = stringResource(R.string.connect_enabled)
                row(connectTitle, "auden connect", "connect", "devices", "other devices", "transfer", "handoff", "remote", "player") {
                    SettingsRow(
                        title = connectTitle,
                        subtitle = stringResource(R.string.connect_enabled_links_subtitle),
                        enabled = connectEnabled,
                        trailing = {
                            IosSwitch(
                                checked = connectPlayback,
                                onCheckedChange = AppSettings::setConnectPlayback,
                                enabled = connectEnabled,
                                dimWhenDisabled = false,
                            )
                        },
                        onClick = { AppSettings.setConnectPlayback(!connectPlayback) },
                    )
                }
                val syncTitle = stringResource(R.string.link_sync_library)
                row(syncTitle, "auden connect", "sync", "library", "playlists", "computer", "desktop", "pc", "sincronizar", "biblioteca") {
                    SettingsRow(
                        title = syncTitle,
                        subtitle = stringResource(R.string.link_sync_library_subtitle),
                        enabled = connectEnabled,
                        trailing = {
                            IosSwitch(
                                checked = librarySync,
                                onCheckedChange = LinkManager::setSyncEnabled,
                                enabled = connectEnabled,
                                dimWhenDisabled = false,
                            )
                        },
                        onClick = { LinkManager.setSyncEnabled(!librarySync) },
                    )
                }
            }
        }

        if (shows(SettingsCategory.CONNECT_DEVICES) && linksDevices) SearchableSettingsGroup(
            search,
            // Its own page is already titled so.
            header = stringResource(R.string.link_devices_header).takeIf { searching },
            dividerStart = ROW_INSET,
        ) {
            val thisDevice = stringResource(R.string.link_this_device)
            val ownName = ownDeviceName
            if (ownName != null) row(ownName, thisDevice, "auden connect", "device", "name", "rename", "dispositivo", "nombre") {
                SettingsRow(
                    title = ownName,
                    subtitle = thisDevice,
                    onClick = { LinkFlow.manageThis(ownName, alone = linkedDevices.isEmpty()) },
                )
            }
            linkedDevices.forEach { device ->
                row(device.name, "auden connect", "device", "computer", "desktop", "pc", "tablet", "phone", "link", "unlink", "rename", "vincular", "desvincular", "dispositivo", "nombre") {
                    SettingsRow(
                        title = device.name,
                        subtitle = stringResource(
                            R.string.connect_card_one,
                            stringResource(deviceKind(device.platform)),
                            stringResource(if (device.online) R.string.connected else R.string.link_not_connected),
                        ),
                        onClick = { LinkFlow.manage(device) },
                    )
                }
            }
            val linkTitle = stringResource(R.string.link_computer)
            row(linkTitle, "auden connect", "link", "device", "computer", "desktop", "pc", "tablet", "phone", "qr", "code", "scan", "vincular", "dispositivo", "computadora") {
                val full = linkedDevices.size + 1 >= LinkManager.MAX_DEVICES
                SettingsRow(
                    title = linkTitle,
                    subtitle = if (full) stringResource(R.string.link_limit, LinkManager.MAX_DEVICES) else null,
                    enabled = !full,
                    onClick = { LinkFlow.open(context) },
                )
            }
        }

        if (shows(SettingsCategory.DJ)) SearchableSettingsGroup(
            search,
            header = stringResource(R.string.offline_dj_section),
            footer = stringResource(R.string.offline_dj_section_footer),
            dividerStart = ROW_INSET,
        ) {
            val djLanguage by AppSettings.djLanguage.collectAsStateWithLifecycle()
            val voiceRevision by dev.auden.dj.voice.OfflineVoice.revision.collectAsStateWithLifecycle()
            val voiceProgress by dev.auden.dj.voice.OfflineVoice.progress.collectAsStateWithLifecycle()
            val voiceContext = LocalContext.current
            val voiceReady = remember(djLanguage, voiceRevision, voiceProgress.running) {
                dev.auden.dj.voice.OfflineVoice.ready(voiceContext, djLanguage)
            }
            // Once the voice is on the device there is nothing to ask; until then, the way to get it.
            if (!voiceReady) row(stringResource(R.string.offline_dj_download), "offline", "dj", "voice") {
                Column(Modifier.fillMaxWidth().padding(horizontal = ROW_INSET, vertical = 12.dp)) {
                    androidx.compose.material3.Button(
                        onClick = { dev.auden.dj.voice.OfflineVoice.download(voiceContext, djLanguage) },
                        enabled = !voiceProgress.running && dev.auden.dj.voice.OfflineVoice.canDownload(djLanguage),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            if (voiceProgress.running) stringResource(R.string.offline_dj_downloading, voiceProgress.done, voiceProgress.total)
                            else stringResource(R.string.offline_dj_download),
                        )
                    }
                    val note = when {
                        !dev.auden.dj.voice.OfflineVoice.canDownload(djLanguage) -> stringResource(R.string.offline_dj_unavailable)
                        voiceProgress.error != null -> stringResource(R.string.offline_dj_error, voiceProgress.error.orEmpty())
                        else -> stringResource(R.string.offline_dj_download_subtitle)
                    }
                    Text(
                        note,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
            } else row(stringResource(R.string.offline_dj_delete), "offline", "dj", "voice") {
                Column(Modifier.fillMaxWidth().padding(horizontal = ROW_INSET, vertical = 12.dp)) {
                    androidx.compose.material3.Button(
                        onClick = { dev.auden.dj.voice.OfflineVoice.remove(voiceContext, djLanguage) },
                        modifier = Modifier.fillMaxWidth(),
                        colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError,
                        ),
                    ) {
                        Text(stringResource(R.string.offline_dj_delete))
                    }
                    Text(
                        stringResource(R.string.offline_dj_ready),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
            }
        }

        if (shows(SettingsCategory.DJ)) SearchableSettingsGroup(
            search,
            header = stringResource(R.string.settings_block_dj_app),
            dividerStart = ROW_INSET,
        ) {
            val djNavTitle = stringResource(R.string.dj_nav_setting)
            row(djNavTitle, "dj", "navigation", "bar", "button", "tab") {
                SettingsRow(
                    title = djNavTitle,
                    trailing = {
                        IosSwitch(
                            checked = showDjTab,
                            onCheckedChange = AppSettings::setShowDjTab,
                        )
                    },
                    onClick = { AppSettings.setShowDjTab(!showDjTab) },
                )
            }
        }

        if (shows(SettingsCategory.DJ)) SearchableSettingsGroup(
            search,
            header = stringResource(R.string.settings_block_dj_voice),
            dividerStart = ROW_INSET,
        ) {
            val djVoiceTitle = stringResource(R.string.dj_setting_voice)
            row(djVoiceTitle, "dj", "voice", "speech", "talk") {
                SettingsRow(
                    title = djVoiceTitle,
                    trailing = {
                        IosSwitch(
                            checked = djVoice,
                            onCheckedChange = AppSettings::setDjVoice,
                        )
                    },
                    onClick = { AppSettings.setDjVoice(!djVoice) },
                )
            }
            val djChattyTitle = stringResource(R.string.dj_setting_chatty)
            row(djChattyTitle, "dj", "comments", "talk") {
                SettingsRow(
                    title = djChattyTitle,
                    trailing = {
                        IosSwitch(
                            checked = djChatty,
                            onCheckedChange = AppSettings::setDjChatty,
                            enabled = djVoice,
                        )
                    },
                    enabled = djVoice,
                    onClick = { AppSettings.setDjChatty(!djChatty) },
                )
            }
            val djLanguage by AppSettings.djLanguage.collectAsStateWithLifecycle()
            val djVoiceState by dev.auden.dj.DjSession.state.collectAsStateWithLifecycle()
            val djLanguageTitle = stringResource(R.string.dj_setting_language)
            row(djLanguageTitle, "dj", "language", "idioma", "spanish", "english", "voice") {
                val voice = djVoiceState.voice
                SettingsRow(
                    title = djLanguageTitle,
                    subtitle = when (voice) {
                        dev.auden.dj.DjUiState.Voice.Unavailable -> stringResource(R.string.dj_voice_none)
                        is dev.auden.dj.DjUiState.Voice.Ready -> stringResource(R.string.dj_voice_ready, voice.name)
                    },
                    value = stringResource(if (djLanguage == "es") R.string.dj_language_es else R.string.dj_language_en),
                    onClick = { AppSettings.setDjLanguage(if (djLanguage == "es") "en" else "es") },
                )
            }
        }

        if (shows(SettingsCategory.DJ)) SearchableSettingsGroup(
            search,
            header = stringResource(R.string.settings_block_dj_sets),
            dividerStart = ROW_INSET,
        ) {
            val djBlockTitle = stringResource(R.string.dj_setting_block)
            row(djBlockTitle, "dj", "set", "block", "songs") {
                SliderRow(
                    title = djBlockTitle,
                    value = djBlockSize.toString(),
                    sliderValue = djBlockSize.toFloat(),
                    onSliderValue = { AppSettings.setDjBlockSize(it.roundToInt()) },
                    valueRange = 5f..12f,
                    steps = 6,
                )
            }
        }

        if (shows(SettingsCategory.DOWNLOADS)) SearchableSettingsGroup(
            search,
            header = stringResource(R.string.settings_block_dl_files),
            dividerStart = ROW_INSET,
        ) {
            val concurrencyTitle = stringResource(R.string.download_concurrency)
            row(concurrencyTitle, "parallel", "simultaneous", "speed", "queue") {
                SettingsRow(
                    title = concurrencyTitle,
                    subtitle = stringResource(R.string.download_concurrency_subtitle),
                )
                SegmentedControl(
                    options = listOf("1", "2", "3", "4"),
                    selectedIndex = downloadConcurrency - 1,
                    onSelect = { AppSettings.setDownloadConcurrency(it + 1) },
                    modifier = Modifier.padding(start = ROW_INSET, end = ROW_INSET, bottom = 14.dp),
                )
            }
            val downloadLayoutTitle = stringResource(R.string.download_folder_structure)
            row(downloadLayoutTitle, "folders", "template", "naming", "organize") {
                SettingsRow(
                    title = downloadLayoutTitle,
                    subtitle = com.music.bitchord.download.DownloadLayout.preview(downloadTemplate),
                    onClick = { pickingDownloadLayout = true },
                )
            }
            val libraryFolderTitle = stringResource(R.string.library_folder_title)
            val libraryFolderLabel = remember(libraryFolderRevision) {
                com.music.bitchord.download.LibraryFolder.takeIf { it.hasAccess(context) }?.label(context)
            }
            row(libraryFolderTitle, "lrc", "lyrics", "cover", "folder", "saf") {
                SettingsRow(
                    title = libraryFolderTitle,
                    subtitle = libraryFolderLabel?.let { stringResource(R.string.library_folder_set, it) }
                        ?: stringResource(R.string.library_folder_none),
                    onClick = { libraryFolderPicker.launch(null) },
                )
            }
            if (libraryFolderLabel != null) {
                val forgetTitle = stringResource(R.string.library_folder_forget)
                row(forgetTitle, "lrc", "folder", divided = false) {
                    DestructiveRow(label = forgetTitle, onClick = {
                        com.music.bitchord.download.LibraryFolder.revoke(context)
                        libraryFolderRevision++
                    })
                }
            }
            val exportDownloadsTitle = stringResource(R.string.export_compatible_downloads)
            row(exportDownloadsTitle, "music folder") {
                SettingsSubRow(
                    title = exportDownloadsTitle,
                    checked = exportDownloads,
                    onCheckedChange = AppSettings::setExportDownloads,
                    subtitle = "Music/${com.music.bitchord.download.DownloadStore.FOLDER}".takeIf { exportDownloads },
                )
            }
            val downloadStorageTitle = stringResource(R.string.storage_title)
            row(downloadStorageTitle, "duplicates", "orphans", "reorganize", "size", "cleanup") {
                SettingsRow(
                    title = downloadStorageTitle,
                    onClick = { managingDownloads = true },
                )
            }
        }

        if (shows(SettingsCategory.DOWNLOADS)) SearchableSettingsGroup(
            search,
            header = stringResource(R.string.settings_block_dl_lyrics),
            dividerStart = ROW_INSET,
        ) {
            val lyricsExtrasTitle = stringResource(R.string.download_lyrics_extras)
            row(lyricsExtrasTitle, "lyrics", "providers", "versions", "download") {
                SettingsRow(
                    title = lyricsExtrasTitle,
                    subtitle = stringResource(R.string.download_lyrics_extras_hint),
                    value = if (lyricsExtras.isEmpty()) {
                        stringResource(R.string.download_lyrics_extras_none)
                    } else {
                        stringResource(R.string.download_lyrics_extras_count, lyricsExtras.size)
                    },
                    onClick = { pickingLyricsExtras = true },
                )
            }
            val clipSongs by com.music.bitchord.data.canvas.CanvasDownloads.songs.collectAsStateWithLifecycle()
            listOf(ClipKind.VIDEO, ClipKind.COVER).forEach { kind ->
                val video = kind == ClipKind.VIDEO
                val clipsTitle = stringResource(if (video) R.string.download_canvas else R.string.download_animated_covers)
                val clipsOn = if (video) downloadCanvas else downloadAnimatedCovers
                val left = clipSongs.values.count { it.slot(kind).wanted }
                val kept = clipSongs.values.count { it.slot(kind).clip != null }
                val turn = { on: Boolean ->
                    if (video) AppSettings.setDownloadCanvas(on) else AppSettings.setDownloadAnimatedCovers(on)
                    if (!on) {
                        com.music.bitchord.data.canvas.CanvasDownloads.stopWanting(kind)
                    } else if (com.music.bitchord.data.canvas.CanvasDownloads.missing(kind) > 0) {
                        askingClips = kind
                    }
                }
                row(clipsTitle, "canvas", "spotify", "animated", "cover", "video", "offline", "download") {
                    SettingsRow(
                        title = clipsTitle,
                        subtitle = when {
                            clipsOn && video && spotifySpdcToken.isBlank() -> stringResource(R.string.download_canvas_needs_spotify)
                            clipsOn && left > 0 -> stringResource(R.string.download_clips_left, left, kept)
                            kept > 0 -> stringResource(R.string.download_clips_kept, kept)
                            else -> stringResource(if (video) R.string.download_canvas_subtitle else R.string.download_animated_covers_subtitle)
                        },
                        trailing = { IosSwitch(checked = clipsOn, onCheckedChange = turn) },
                        onClick = { turn(!clipsOn) },
                    )
                }
            }
        }

        if (shows(SettingsCategory.DOWNLOADS)) SearchableSettingsGroup(
            search,
            header = stringResource(R.string.settings_block_dl_playlists),
            dividerStart = ROW_INSET,
        ) {
            // Only downloads what a downloaded playlist gains in the library; nothing refreshes a copy from its
            // source by itself any more (that is "Refresh from source", on the playlist).
            val syncPlaylistsTitle = stringResource(R.string.sync_downloaded_playlists)
            row(syncPlaylistsTitle, "sync", "playlist", "new songs", "background", "automatic") {
                SettingsRow(
                    title = syncPlaylistsTitle,
                    subtitle = stringResource(R.string.sync_downloaded_playlists_subtitle),
                    trailing = {
                        IosSwitch(
                            checked = syncDownloadedPlaylists,
                            onCheckedChange = AppSettings::setSyncDownloadedPlaylists,
                        )
                    },
                    onClick = { AppSettings.setSyncDownloadedPlaylists(!syncDownloadedPlaylists) },
                )
            }
        }

        if (shows(SettingsCategory.HOME)) SearchableSettingsGroup(
            search,
            header = stringResource(R.string.settings_block_home_sections),
            dividerStart = ROW_INSET,
        ) {
            val hideRecentsTitle = stringResource(R.string.hide_recents)
            row(hideRecentsTitle, "recents", "recent", "history", "feed", "home") {
                SettingsRow(
                    title = hideRecentsTitle,
                    trailing = {
                        IosSwitch(
                            checked = hideRecents,
                            onCheckedChange = AppSettings::setHideRecents,
                        )
                    },
                    onClick = { AppSettings.setHideRecents(!hideRecents) },
                )
            }
            val hideHomeVideosTitle = stringResource(R.string.hide_home_videos)
            row(hideHomeVideosTitle, "video", "music video", "feed", "home") {
                SettingsRow(
                    title = hideHomeVideosTitle,
                    subtitle = stringResource(R.string.hide_home_videos_subtitle),
                    trailing = {
                        IosSwitch(
                            checked = hideHomeVideos,
                            onCheckedChange = AppSettings::setHideHomeVideos,
                        )
                    },
                    onClick = { AppSettings.setHideHomeVideos(!hideHomeVideos) },
                )
            }
            val hideTopPicksTitle = stringResource(R.string.hide_top_picks)
            row(hideTopPicksTitle, "top picks", "recommendations", "feed", "home") {
                SettingsRow(
                    title = hideTopPicksTitle,
                    trailing = {
                        IosSwitch(
                            checked = hideTopPicks,
                            onCheckedChange = AppSettings::setHideTopPicks,
                        )
                    },
                    onClick = { AppSettings.setHideTopPicks(!hideTopPicks) },
                )
            }
            val hideHomeMoodsTitle = stringResource(R.string.hide_home_moods)
            row(hideHomeMoodsTitle, "mood", "moods", "find your mood", "feed", "home") {
                SettingsRow(
                    title = hideHomeMoodsTitle,
                    trailing = {
                        IosSwitch(
                            checked = hideHomeMoods,
                            onCheckedChange = AppSettings::setHideHomeMoods,
                        )
                    },
                    onClick = { AppSettings.setHideHomeMoods(!hideHomeMoods) },
                )
            }
            val libraryStatsTitle = stringResource(R.string.show_library_stats)
            row(libraryStatsTitle, "library", "statistics", "stats", "replay", "banner") {
                SettingsRow(
                    title = libraryStatsTitle,
                    trailing = {
                        IosSwitch(
                            checked = showLibraryStats,
                            onCheckedChange = AppSettings::setShowLibraryStats,
                        )
                    },
                    onClick = { AppSettings.setShowLibraryStats(!showLibraryStats) },
                )
            }
        }

        if (shows(SettingsCategory.HOME)) SearchableSettingsGroup(
            search,
            header = stringResource(R.string.settings_block_home_mix),
            dividerStart = ROW_INSET,
        ) {
            val homeMixTitle = stringResource(R.string.home_mix_title)
            row(homeMixTitle, "home", "local", "library", "algorithm", "shelves") {
                SliderRow(
                    title = homeMixTitle,
                    value = stringResource(R.string.home_mix_value, homeWeight),
                    sliderValue = homeWeight.toFloat(),
                    onSliderValue = { AppSettings.setHomeLocalWeight((it / 5f).roundToInt() * 5) },
                    valueRange = 0f..100f,
                    steps = 19,
                )
            }
            val homeShelvesTitle = stringResource(R.string.home_shelves_title)
            row(homeShelvesTitle, "home", "shelves", "mix", "playlists", "rediscover", "repeat") {
                SettingsRow(
                    title = homeShelvesTitle,
                )
            }
            dev.auden.home.LocalShelfKind.entries.forEach { kind ->
                val kindTitle = stringResource(
                    when (kind) {
                        dev.auden.home.LocalShelfKind.LOOP -> R.string.home_shelf_loop
                        dev.auden.home.LocalShelfKind.REDISCOVER -> R.string.home_shelf_rediscover
                        dev.auden.home.LocalShelfKind.RECENTLY_ADDED -> R.string.home_shelf_recently_added
                        dev.auden.home.LocalShelfKind.PLAYLISTS -> R.string.home_shelf_playlists
                        dev.auden.home.LocalShelfKind.ARTIST_MIX -> R.string.home_shelf_artist_mix_toggle
                        dev.auden.home.LocalShelfKind.LIBRARY_SHUFFLE -> R.string.home_shelf_library
                    },
                )
                val on = kind.name in homeShelfKinds
                row(kindTitle, "home", "shelf") {
                    SettingsRow(
                        title = kindTitle,
                        trailing = {
                            IosSwitch(
                                checked = on,
                                onCheckedChange = { AppSettings.setHomeLocalShelf(kind, it) },
                            )
                        },
                        onClick = { AppSettings.setHomeLocalShelf(kind, !on) },
                    )
                }
            }
        }

        if (shows(SettingsCategory.APPEARANCE)) SearchableSettingsGroup(
            search,
            header = stringResource(R.string.theme),
            dividerStart = ROW_INSET,
        ) {
            val themeTitle = stringResource(R.string.theme)
            row(themeTitle, "dark mode", "light mode") {
                // Named by the block's header: the tiles come straight under it.
                Spacer(Modifier.height(12.dp))
                PreviewTiles(
                    items = ThemeMode.entries.toList(),
                    selected = theme,
                    label = { it.localizedLabel() },
                    onSelect = AppSettings::setThemeMode,
                    preview = { themePreview(it) },
                )
            }
            val accentTitle = stringResource(R.string.accent_color)
            row(accentTitle, "accent", "colour", "color", "tint") {
                SettingsRow(
                    title = accentTitle,
                    value = accent.localizedLabel(),
                    trailing = {
                        Box(Modifier.size(18.dp).clip(CircleShape).background(accent.shown()))
                        Spacer(Modifier.width(8.dp))
                        Chevron()
                    },
                    onClick = onAccentColor,
                )
            }
            val fontTitle = stringResource(R.string.font)
            row(fontTitle, "typeface", "inter", "bold") {
                SettingsRow(
                    title = fontTitle,
                    value = appFontName(context, appFont),
                    onClick = { onOpenChoice(SettingsChoiceKind.FONT) },
                )
            }
        }

        if (shows(SettingsCategory.APPEARANCE)) SearchableSettingsGroup(
            search,
            header = stringResource(R.string.app_icon),
            dividerStart = ROW_INSET,
        ) {
            val appIconTitle = stringResource(R.string.app_icon)
            row(appIconTitle, "icon", "launcher", "logo") {
                var selectedIcon by remember { mutableStateOf(AppIcon.current(context)) }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(start = ROW_INSET, end = ROW_INSET, top = 8.dp, bottom = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    AppIcon.entries.forEach { option ->
                        val selected = option == selectedIcon
                        Column(
                            modifier = Modifier
                                .width(84.dp)
                                .clip(RoundedCornerShape(19.dp))
                                .clickable {
                                    selectedIcon = option
                                    AppIcon.apply(context, option)
                                }
                                .padding(vertical = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            // A glass foreground holds the finished icon in its own shape on the
                            // central 72 of 108 dp: scaled 1.5× it fills the tile as designed.
                            // Only the default goes through an adaptive mask.
                            val preview = option.previewRes
                            if (preview == null) {
                                AndroidView(
                                    factory = { ctx ->
                                        android.widget.ImageView(ctx).apply { setImageResource(option.iconRes) }
                                    },
                                    modifier = Modifier
                                        .size(68.dp)
                                        .clip(RoundedCornerShape(26.dp)),
                                )
                            } else {
                                Image(
                                    painter = painterResource(preview),
                                    contentDescription = null,
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier
                                        .size(68.dp)
                                        .scale(1.5f),
                                )
                            }
                            Text(
                                text = stringResource(option.labelRes),
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (selected) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                modifier = Modifier.padding(top = 6.dp),
                            )
                        }
                    }
                }
            }
        }

        if (shows(SettingsCategory.APPEARANCE)) SearchableSettingsGroup(
            search,
            header = stringResource(R.string.device_preset),
            dividerStart = ROW_INSET,
        ) {
            row(stringResource(R.string.device_preset), "preset", "performance", "lag", "slow", "smooth", "battery", "level", "animation") {
                DevicePresetSlider()
            }
        }

        if (shows(SettingsCategory.APPEARANCE)) SearchableSettingsGroup(
            search,
            header = stringResource(R.string.glass_material),
            // Only why there is no choosing, where there isn't.
            footer = if (liquidGlassSupported) null else stringResource(R.string.liquid_glass_unavailable),
            dividerStart = ROW_INSET,
        ) {
            val materialTitle = stringResource(R.string.glass_material)
            row(materialTitle, "glass", "solid", "blur", "material", "liquid") {
                MaterialRow()
            }
            val configTitle = stringResource(R.string.material_settings)
            row(configTitle, "glass", "solid", "material") {
                SettingsRow(title = configTitle, onClick = { onOpenSection(SettingsCategory.MATERIAL) }, trailing = { Chevron() })
            }
        }

        if (shows(SettingsCategory.MATERIAL)) SearchableSettingsGroup(
            search,
            header = stringResource(R.string.glass_material),
            dividerStart = ROW_INSET,
        ) {
            if (liquidGlassSupported && !solidMaterial) {
                row(stringResource(R.string.glass_style), "glass", "liquid", "dynamic", "uniform", "classic", "old", "legacy") {
                    GlassStyleRow()
                }
                row(stringResource(R.string.light_glass), "glass", "light", "performance", "battery", "lag") { LightGlassRow() }
            }
            if (liquidGlassSupported && solidMaterial) {
                row(stringResource(R.string.solid_transparency), "solid", "transparent", "translucent", "blur", "opaque") { SolidTransparencyRow() }
            }
            if (liquidGlassSupported && (!solidMaterial || solidTransparency)) {
                row(stringResource(R.string.cover_opacity), "glass", "solid", "opacity", "transparency", "tint") { GlassOpacityRow() }
            }
            val glassAccentTitle = stringResource(R.string.glass_accent_tint)
            row(glassAccentTitle, "glass", "accent", "color", "tint") {
                GlassAccentRow()
            }
        }

        // The player, as it is, one tap from its editor: a doorway onto the same dark stage the editor is.
        if (section == SettingsCategory.APPEARANCE && playerPreview != null) {
            SettingsGroup(header = stringResource(R.string.edit_player)) {
                // The player's preview is a whole player to compose and its palette a picture to read: done as the page
                // opens they made it hitch, so they wait for the page to be in place and fade in.
                var previewReady by remember { mutableStateOf(false) }
                LaunchedEffect(Unit) {
                    kotlinx.coroutines.delay(450)
                    previewReady = true
                }
                val previewAlpha by androidx.compose.animation.core.animateFloatAsState(
                    targetValue = if (previewReady) 1f else 0f,
                    animationSpec = androidx.compose.animation.core.tween(280),
                    label = "editorPreviewAlpha",
                )
                val glow = if (previewReady) {
                    com.music.bitchord.ui.theme.rememberArtworkPalette(playerPreview.song.thumbnailUrl, dark = true).accent
                } else {
                    Color.Transparent
                }
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(200.dp)
                        .background(Color(0xFF0B0B0D))
                        .drawBehind {
                            drawRect(
                                Brush.radialGradient(
                                    listOf(glow.copy(alpha = 0.35f), Color.Transparent),
                                    center = Offset(size.width / 2f, size.height * 0.45f),
                                    radius = size.width * 0.6f,
                                ),
                            )
                        }
                        .clickable { onOpenPlayerEditor(null, null) },
                ) {
                    // Taller than the doorway, so the player is going on beyond its bottom edge.
                    if (previewReady) {
                        PlayerPreview(
                            data = playerPreview,
                            screen = LastPlayerScreen.MAIN,
                            height = 250.dp,
                            corner = 22.dp,
                            rim = Color.White.copy(alpha = 0.12f),
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .padding(top = 18.dp)
                                .alpha(previewAlpha),
                        )
                    }
                    Box(
                        Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .height(96.dp)
                            .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xFF0B0B0D).copy(alpha = 0.92f)))),
                    )
                    Row(
                        Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .padding(start = 18.dp, end = 14.dp, bottom = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                stringResource(R.string.edit_player),
                                color = Color.White,
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                stringResource(R.string.edit_player_subtitle),
                                color = Color.White.copy(alpha = 0.6f),
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        Row(
                            Modifier
                                .clip(SquirclePillShape())
                                .background(Color.White.copy(alpha = 0.16f))
                                .padding(start = 12.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(stringResource(R.string.open), color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            Icon(SfIcons.ChevronRight, null, tint = Color.White, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        }

        // The player's options live in its editor now. They stay findable from here: a result is the row's own title
        // and opens the editor on the part it belongs to.
        if (searching) SearchableSettingsGroup(
            search,
            header = stringResource(R.string.edit_player),
            dividerStart = ROW_INSET,
        ) {
            val editor = stringResource(R.string.edit_player)
            fun editorRow(title: String, zone: PlayerEditorZone?, option: PlayerEditorOption?, vararg keywords: String) =
                row(title, *keywords) {
                    SettingsRow(
                        title = title,
                        subtitle = editor,
                        trailing = { Chevron() },
                        onClick = { onOpenPlayerEditor(zone, option) },
                    )
                }
            editorRow(stringResource(R.string.player_theme), PlayerEditorZone.BACKGROUND, null, "background", "player", "mesh", "gradient", "legacy", "simple", "blur")
            editorRow(stringResource(R.string.backdrop_motion), PlayerEditorZone.BACKGROUND, null, "background", "player", "motion", "animated", "reactive", "static", "music")
            editorRow(stringResource(R.string.cover_mode), PlayerEditorZone.COVER, null, "artwork", "player", "full screen", "card", "automatic")
            editorRow(stringResource(R.string.animated_cover_art), PlayerEditorZone.COVER, null, "canvas", "motion", "apple", "tidal")
            editorRow(stringResource(R.string.background_video), PlayerEditorZone.BACKGROUND, null, "canvas", "video", "spotify", "background")
            editorRow(stringResource(R.string.animated_cover_cellular), null, PlayerEditorOption.CELLULAR, "canvas", "cellular")
            editorRow(stringResource(R.string.integrate_spotify_canvas), PlayerEditorZone.BACKGROUND, null, "spotify", "canvas")
            editorRow(stringResource(R.string.square_video_thumbnails), PlayerEditorZone.COVER, null, "video", "thumbnail", "cover", "artwork", "player")
            editorRow(stringResource(R.string.hide_player_handle), PlayerEditorZone.TOP_BAR, null, "handle", "dash", "pill", "grabber", "player")
            editorRow(stringResource(R.string.keep_screen_on), null, PlayerEditorOption.KEEP_SCREEN_ON, "screen", "awake", "display", "timeout", "player")
            editorRow(stringResource(R.string.hide_volume_bar), PlayerEditorZone.VOLUME, null, "volume", "player")
            editorRow(stringResource(R.string.hide_mini_lyrics), PlayerEditorZone.MINI_LYRICS, null, "lyrics", "player", "synced", "line")
            editorRow(stringResource(R.string.swipe_cover_to_skip), null, PlayerEditorOption.SWIPE_COVER, "swipe", "cover", "artwork", "skip", "player")
            editorRow(stringResource(R.string.hide_status_bar_in_player), PlayerEditorZone.TOP_BAR, null, "status bar", "immersive", "fullscreen", "player")
            editorRow(stringResource(R.string.hide_song_status), PlayerEditorZone.TOP_BAR, null, "player", "playing from", "played by")
            editorRow(stringResource(R.string.synced_lyrics), null, PlayerEditorOption.SYNCED_LYRICS, "lyrics", "translation", "lrclib")
            editorRow(stringResource(R.string.blur_unfocused_lyrics), null, PlayerEditorOption.BLUR, "lyrics", "blur")
            editorRow(stringResource(R.string.lyrics_blur_amount), null, PlayerEditorOption.BLUR_AMOUNT, "lyrics", "blur", "amount", "strength")
            editorRow(stringResource(R.string.lyrics_sources), null, PlayerEditorOption.LYRICS_SOURCES, "lyrics", "lrclib")
            editorRow(stringResource(R.string.translation_language), null, PlayerEditorOption.TRANSLATION, "lyrics", "translate")
        }

        if (shows(SettingsCategory.APPEARANCE)) SearchableSettingsGroup(
            search,
            header = stringResource(R.string.settings_block_pages),
            dividerStart = ROW_INSET,
        ) {
            // Listed at every width: the page itself keeps the framed sleeve
            // wherever a square the window's width wouldn't fit — see
            // [ReleaseHeader].
            val fullScreenDetailCoverTitle = stringResource(R.string.full_screen_detail_cover)
            row(fullScreenDetailCoverTitle, "artwork", "album", "playlist", "cover") {
                SettingsRow(
                    title = fullScreenDetailCoverTitle,
                    trailing = {
                        IosSwitch(
                            checked = fullBleedDetailArtwork,
                            onCheckedChange = AppSettings::setFullBleedDetailArtwork,
                        )
                    },
                    onClick = { AppSettings.setFullBleedDetailArtwork(!fullBleedDetailArtwork) },
                )
                val inkColor = MaterialTheme.colorScheme.onSurface
                val panelColor = MaterialTheme.colorScheme.surface
                IllustrationCard(height = 120.dp) { coverModePreview(fullBleedDetailArtwork, inkColor, panelColor) }
            }
            val artistSignaturesTitle = stringResource(R.string.artist_signatures)
            row(artistSignaturesTitle, "signature", "artist", "logo") {
                SettingsRow(
                    title = artistSignaturesTitle,
                    subtitle = stringResource(R.string.artist_signatures_subtitle),
                    trailing = {
                        IosSwitch(
                            checked = signatureApiEnabled,
                            onCheckedChange = AppSettings::setSignatureApiEnabled,
                        )
                    },
                    onClick = { AppSettings.setSignatureApiEnabled(!signatureApiEnabled) },
                )
            }
            if (signatureApiEnabled) {
                val signatureUrlTitle = stringResource(R.string.artist_signatures_url)
                row(signatureUrlTitle, "signature", "api", "url", divided = false) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onEditSignatureApi)
                            .padding(start = ROW_INSET, end = ROW_INSET, top = 4.dp, bottom = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = signatureApiUrl.ifBlank {
                                stringResource(R.string.artist_signatures_unconfigured)
                            },
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Chevron()
                    }
                }
            }
        }

        if (shows(SettingsCategory.APPEARANCE)) SearchableSettingsGroup(
            search,
            header = stringResource(R.string.library),
            dividerStart = ROW_INSET,
        ) {
            val separateFolders by AppSettings.separateLocalFolders.collectAsStateWithLifecycle()
            val separateTitle = stringResource(R.string.separate_local_folders)
            row(separateTitle, "library", "folders", "downloads", "cache", "local music") {
                SettingsRow(
                    title = separateTitle,
                    subtitle = stringResource(R.string.separate_local_folders_subtitle),
                    trailing = { IosSwitch(checked = separateFolders, onCheckedChange = AppSettings::setSeparateLocalFolders) },
                    onClick = { AppSettings.setSeparateLocalFolders(!separateFolders) },
                )
            }
            val filterLocal by AppSettings.filterLocalMusic.collectAsStateWithLifecycle()
            val filterLocalTitle = stringResource(R.string.filter_local_music)
            row(filterLocalTitle, "library", "songs", "artists", "albums", "tabs", "grid") {
                SettingsRow(
                    title = filterLocalTitle,
                    subtitle = stringResource(R.string.filter_local_music_subtitle),
                    trailing = { IosSwitch(checked = filterLocal, onCheckedChange = AppSettings::setFilterLocalMusic) },
                    onClick = { AppSettings.setFilterLocalMusic(!filterLocal) },
                )
            }
        }

        if (shows(SettingsCategory.MISCELLANEOUS)) SearchableSettingsGroup(
            search,
            header = stringResource(R.string.settings_block_app_language),
            dividerStart = ROW_INSET,
        ) {
            val appLanguageTitle = stringResource(R.string.app_language)
            row(appLanguageTitle, "locale", "translate") {
                val selectedLanguage = AppCompatDelegate.getApplicationLocales().get(0)?.toLanguageTag()
                    ?: Locale.getDefault().toLanguageTag()
                SettingsRow(
                    title = appLanguageTitle,
                    subtitle = stringResource(languageDisplayNameRes(selectedLanguage)),
                    onClick = onAppLanguage,
                )
            }
        }

        if (shows(SettingsCategory.MISCELLANEOUS)) SearchableSettingsGroup(
            search,
            header = stringResource(R.string.settings_block_display),
            dividerStart = ROW_INSET,
        ) {
            val highPerformanceModeTitle = stringResource(R.string.high_performance_mode)
            row(highPerformanceModeTitle, "frame rate", "refresh rate", "hz", "battery", "smooth") {
                SettingsRow(
                    title = highPerformanceModeTitle,
                    subtitle = if (highPerformanceMode) {
                        stringResource(R.string.high_performance_active, selectedPerformanceRefreshRate)
                    } else {
                        stringResource(R.string.high_performance_subtitle)
                    },
                    trailing = {
                        IosSwitch(
                            checked = highPerformanceMode,
                            onCheckedChange = { enabled ->
                                if (enabled) {
                                    showPerformanceWarning = true
                                } else {
                                    AppSettings.setHighPerformanceMode(false)
                                }
                            },
                        )
                    },
                    onClick = {
                        if (highPerformanceMode) {
                            AppSettings.setHighPerformanceMode(false)
                        } else {
                            showPerformanceWarning = true
                        }
                    },
                )
            }
            if (highPerformanceMode) {
                val refreshRateTitle = stringResource(R.string.refresh_rate)
                row(refreshRateTitle, "hz", "frame rate") {
                    SettingsRow(
                        title = refreshRateTitle,
                    )
                    SegmentedControl(
                        options = supportedRefreshRates.map { "$it Hz" },
                        selectedIndex = supportedRefreshRates.indexOf(selectedPerformanceRefreshRate),
                        onSelect = { index ->
                            AppSettings.setPerformanceRefreshRate(supportedRefreshRates[index])
                        },
                        modifier = Modifier.padding(
                            start = ROW_INSET,
                            end = ROW_INSET,
                            bottom = 14.dp,
                        ),
                    )
                }
            }
        }

        if (shows(SettingsCategory.MISCELLANEOUS)) SearchableSettingsGroup(
            search,
            header = stringResource(R.string.settings_block_effects),
            dividerStart = ROW_INSET,
        ) {
            val reduceAnimationTitle = stringResource(R.string.reduce_animation)
            row(reduceAnimationTitle, "motion") {
                SettingsRow(
                    title = reduceAnimationTitle,
                    subtitle = stringResource(R.string.reduce_animation_subtitle),
                    trailing = {
                        IosSwitch(
                            checked = reduceAnimation,
                            onCheckedChange = AppSettings::setReduceAnimation,
                        )
                    },
                    onClick = { AppSettings.setReduceAnimation(!reduceAnimation) },
                )
            }
            val disableBlendEffectsTitle = stringResource(R.string.disable_blend_effects)
            row(disableBlendEffectsTitle, "blend", "blending", "colour", "color", "tint", "player", "menu") {
                SettingsRow(
                    title = disableBlendEffectsTitle,
                    subtitle = stringResource(R.string.disable_blend_effects_subtitle),
                    trailing = {
                        IosSwitch(
                            checked = disableBlendEffects,
                            onCheckedChange = AppSettings::setDisableBlendEffects,
                        )
                    },
                    onClick = { AppSettings.setDisableBlendEffects(!disableBlendEffects) },
                )
            }
        }

        val cacheUnlimited = cacheLimitBytes == AppSettings.UNLIMITED_CACHE_LIMIT_BYTES
        // The slider's last stop, one step past the largest fixed size, is
        // "Unlimited" — see [AppSettings.setAudioCacheLimitBytes].
        val cacheLimitMb = if (cacheUnlimited) CACHE_UNLIMITED_STOP_MB else (cacheLimitBytes / (1024 * 1024)).toInt()
        val unlimitedLabel = stringResource(R.string.song_cache_unlimited)
        val cacheLimitLabel = if (cacheUnlimited) unlimitedLabel else formatCacheSize(cacheLimitMb)
        if (shows(SettingsCategory.DOWNLOADS)) SearchableSettingsGroup(
            search,
            header = stringResource(R.string.settings_block_song_cache),
            dividerStart = ROW_INSET,
        ) {
            val showCacheFolderTitle = stringResource(R.string.show_cache_folder)
            row(showCacheFolderTitle, "cache", "cached songs", "library", "folder") {
                SettingsRow(
                    title = showCacheFolderTitle,
                    subtitle = stringResource(R.string.show_cache_folder_subtitle),
                    trailing = {
                        IosSwitch(
                            checked = showCacheFolder,
                            onCheckedChange = AppSettings::setShowCacheFolder,
                        )
                    },
                    onClick = { AppSettings.setShowCacheFolder(!showCacheFolder) },
                )
            }
            val songCacheLimitTitle = stringResource(R.string.song_cache_limit)
            row(songCacheLimitTitle, "cache", "space", "unlimited") {
                SliderRow(
                    title = songCacheLimitTitle,
                    subtitle = when {
                        cacheUnlimited -> stringResource(R.string.song_cache_unlimited_subtitle)
                        cacheLimitMb > CACHE_WARNING_MB ->
                            stringResource(R.string.song_cache_large_subtitle, cacheLimitLabel)
                        else -> stringResource(R.string.song_cache_limit_subtitle)
                    },
                    value = cacheLimitLabel,
                    sliderValue = cacheLimitMb.toFloat(),
                    onSliderValue = {
                        AppSettings.setAudioCacheLimitBytes(it.roundToInt().toLong() * 1024 * 1024)
                    },
                    valueRange = (AppSettings.DEFAULT_CACHE_LIMIT_BYTES / (1024 * 1024)).toFloat()..
                        CACHE_UNLIMITED_STOP_MB.toFloat(),
                    steps = 19,
                )
            }
        }

        if (shows(SettingsCategory.DOWNLOADS)) SearchableSettingsGroup(
            search,
            header = stringResource(R.string.settings_block_local_folders),
            dividerStart = ROW_INSET,
        ) {
            val localMusicFolderTitle = stringResource(R.string.local_music_folder)
            row(localMusicFolderTitle, "folder", "offline", "files") {
                SettingsRow(
                    title = localMusicFolderTitle,
                    subtitle = LocalMediaRepository.selectedFolderLabel(localMusicFolderUri)
                        ?: stringResource(R.string.local_music_folder_hint),
                    onClick = { localMusicFolderPicker.launch(null) },
                )
            }
            if (localMusicFolderUri.isNotBlank()) {
                val useAllAudioFoldersTitle = stringResource(R.string.use_all_audio_folders)
                row(useAllAudioFoldersTitle, "folder") {
                    SettingsRow(
                        title = useAllAudioFoldersTitle,
                        subtitle = stringResource(R.string.use_all_audio_folders_subtitle),
                        onClick = { AppSettings.setLocalMusicFolderUri("") },
                    )
                }
            }
        }

        if (shows(SettingsCategory.DOWNLOADS)) SearchableSettingsGroup(
            search,
            header = stringResource(R.string.settings_block_local_filters),
            dividerStart = ROW_INSET,
        ) {
            val filterNonMusicAudioTitle = stringResource(R.string.filter_non_music_audio)
            row(filterNonMusicAudioTitle, "podcast", "recording") {
                SettingsRow(
                    title = filterNonMusicAudioTitle,
                    subtitle = stringResource(R.string.filter_non_music_audio_subtitle),
                    trailing = {
                        IosSwitch(
                            checked = filterNonMusicAudio,
                            onCheckedChange = AppSettings::setFilterNonMusicAudio,
                        )
                    },
                    onClick = { AppSettings.setFilterNonMusicAudio(!filterNonMusicAudio) },
                )
            }
        }

        if (shows(SettingsCategory.YOUR_DATA)) SearchableSettingsGroup(
            search,
            header = stringResource(R.string.auden_stats),
            dividerStart = ROW_INSET,
        ) {
            val workOutGenresTitle = stringResource(R.string.work_out_genres)
            row(workOutGenresTitle, "genre", "replay", "stats") {
                SettingsRow(
                    title = workOutGenresTitle,
                    subtitle = if (replayGenres) {
                        stringResource(R.string.replay_genres_enabled_subtitle)
                    } else {
                        stringResource(R.string.replay_genres_disabled_subtitle)
                    },
                    trailing = {
                        IosSwitch(
                            checked = replayGenres,
                            onCheckedChange = AppSettings::setReplayGenres,
                        )
                    },
                    onClick = { AppSettings.setReplayGenres(!replayGenres) },
                )
            }
        }

        if (shows(SettingsCategory.YOUR_DATA)) SearchableSettingsGroup(
            search,
            header = stringResource(R.string.settings_block_backup),
            dividerStart = ROW_INSET,
        ) {
            val exportDataTitle = stringResource(R.string.export_data)
            row(exportDataTitle, "backup") {
                SettingsRow(
                    title = exportDataTitle,
                    subtitle = exportStatus,
                    onClick = { exportPicker.launch(Backup.suggestedName()) },
                )
            }
            val importDataTitle = stringResource(R.string.import_data)
            row(importDataTitle, "backup", "restore") {
                SettingsRow(
                    title = importDataTitle,
                    subtitle = importStatus ?: stringResource(R.string.import_data_subtitle),
                    onClick = { confirmImport = true },
                )
            }
            val driveBackupTitle = stringResource(R.string.drive_backup_title)
            row(driveBackupTitle, "backup", "restore", "google", "drive", "cloud") {
                DriveBackupSettingsRow(title = driveBackupTitle, onClick = onDriveBackup)
            }
        }

        if (shows(SettingsCategory.MISCELLANEOUS)) SearchableSettingsGroup(
            search,
            header = stringResource(R.string.settings_block_advanced),
            dividerStart = ROW_INSET,
        ) {
            val hapticFeedbackTitle = stringResource(R.string.haptic_feedback)
            row(hapticFeedbackTitle, "haptic", "vibration", "feedback", "touch", "watch") {
                SettingsRow(
                    title = hapticFeedbackTitle,
                    subtitle = stringResource(R.string.haptic_feedback_subtitle),
                    trailing = {
                        IosSwitch(
                            checked = hapticFeedback,
                            onCheckedChange = AppSettings::setHapticFeedbackEnabled,
                        )
                    },
                    onClick = { AppSettings.setHapticFeedbackEnabled(!hapticFeedback) },
                )
            }
            val showNerdStatsTitle = stringResource(R.string.show_nerd_stats)
            row(showNerdStatsTitle, "debug", "bitrate", "codec") {
                SettingsRow(
                    title = showNerdStatsTitle,
                    subtitle = stringResource(R.string.show_nerd_stats_subtitle),
                    trailing = {
                        IosSwitch(
                            checked = nerdStats,
                            onCheckedChange = AppSettings::setShowNerdStats,
                        )
                    },
                    onClick = { AppSettings.setShowNerdStats(!nerdStats) },
                )
            }
            val crashReportTitle = stringResource(R.string.copy_crash_report)
            val crashReportContext = LocalContext.current
            val crashReportScope = androidx.compose.runtime.rememberCoroutineScope()
            row(crashReportTitle, "crash", "log", "bug", "report") {
                SettingsRow(
                    title = crashReportTitle,
                    subtitle = stringResource(R.string.copy_crash_report_subtitle),
                    onClick = {
                        crashReportScope.launch {
                            val report = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                com.music.bitchord.data.CrashReport.text(crashReportContext)
                            }
                            val clipboard = crashReportContext.getSystemService(android.content.ClipboardManager::class.java)
                            clipboard?.setPrimaryClip(android.content.ClipData.newPlainText("Auden crash report", report))
                            Toast.makeText(crashReportContext, crashReportContext.getString(R.string.crash_report_copied), Toast.LENGTH_SHORT).show()
                        }
                    },
                )
            }
        }

        if (shows(SettingsCategory.MISCELLANEOUS) && watchAvailable) SearchableSettingsGroup(
            search,
            header = stringResource(R.string.settings_block_watch),
            dividerStart = ROW_INSET,
        ) {
            row(stringResource(R.string.wear_os_section), "watch", "wear os", "galaxy watch", "pixel watch", "install") {
                WearOsSettingsRow(onClick = onWearOs)
            }
        }


        // No footer: it only restated the stop-on-close row's own subtitle,
        // which sits four rows above it and says the same thing in fewer words.
        if (shows(SettingsCategory.WHATS_NEW)) SearchableSettingsGroup(search) {
            val whatsNewTitle = stringResource(R.string.whats_new_update)
            row(whatsNewTitle, "changelog", "update", "release notes") {
                // On its own page the page's title is the heading; in the search results the card says what it is.
                WhatsNewSection(title = whatsNewTitle.takeIf { searching })
            }
        }


        val offlineDisconnected by dev.auden.offline.OfflineMode.disconnected.collectAsStateWithLifecycle()
        if (shows(SettingsCategory.OFFLINE)) SearchableSettingsGroup(
            search,
            dividerStart = ROW_INSET,
        ) {
            val offlineTitle = stringResource(R.string.offline_mode)
            val offlineForced by dev.auden.offline.OfflineMode.manual.collectAsStateWithLifecycle()
            row(offlineTitle, "offline", "airplane", "connection") {
                SettingsRow(
                    title = offlineTitle,
                    enabled = !offlineDisconnected,
                    trailing = {
                        // With no internet the mode is on and cannot be turned off.
                        IosSwitch(
                            checked = offlineForced || offlineDisconnected,
                            onCheckedChange = dev.auden.offline.OfflineMode::setManual,
                            enabled = !offlineDisconnected,
                        )
                    },
                    onClick = { dev.auden.offline.OfflineMode.setManual(!offlineForced) },
                )
            }
        }

        if (shows(SettingsCategory.OFFLINE)) SearchableSettingsGroup(
            search,
            // Well apart from the switch above: that one turns the mode on, these shape it.
            topSpacing = 56.dp,
            dividerStart = ROW_INSET,
        ) {
            val streamingTitle = stringResource(R.string.offline_streaming)
            val streamingOn by AppSettings.offlineStreaming.collectAsStateWithLifecycle()
            row(streamingTitle, "offline", "streaming") {
                SettingsRow(
                    title = streamingTitle,
                    subtitle = stringResource(R.string.offline_streaming_subtitle),
                    enabled = !offlineDisconnected,
                    trailing = { IosSwitch(checked = streamingOn, onCheckedChange = AppSettings::setOfflineStreaming, enabled = !offlineDisconnected) },
                    onClick = { AppSettings.setOfflineStreaming(!streamingOn) },
                )
            }
        }

        if (shows(SettingsCategory.OFFLINE)) SearchableSettingsGroup(
            search,
            dividerStart = ROW_INSET,
        ) {
            val lyricsTitle = stringResource(R.string.offline_lyrics)
            val lyricsOn by AppSettings.offlineLyrics.collectAsStateWithLifecycle()
            row(lyricsTitle, "offline", "lyrics") {
                SettingsRow(
                    title = lyricsTitle,
                    subtitle = stringResource(R.string.offline_lyrics_subtitle),
                    enabled = !offlineDisconnected,
                    trailing = { IosSwitch(checked = lyricsOn, onCheckedChange = AppSettings::setOfflineLyrics, enabled = !offlineDisconnected) },
                    onClick = { AppSettings.setOfflineLyrics(!lyricsOn) },
                )
            }
            val topTitle = stringResource(R.string.offline_top)
            val topOn by AppSettings.offlineTopPicks.collectAsStateWithLifecycle()
            row(topTitle, "offline", "recommended", "top picks") {
                SettingsRow(
                    title = topTitle,
                    subtitle = stringResource(R.string.offline_top_subtitle),
                    enabled = !offlineDisconnected,
                    trailing = { IosSwitch(checked = topOn, onCheckedChange = AppSettings::setOfflineTopPicks, enabled = !offlineDisconnected) },
                    onClick = { AppSettings.setOfflineTopPicks(!topOn) },
                )
            }
        }

        if (shows(SettingsCategory.OFFLINE)) SearchableSettingsGroup(
            search,
            dividerStart = ROW_INSET,
        ) {
            val djTitle = stringResource(R.string.offline_dj)
            val djOn by AppSettings.offlineDj.collectAsStateWithLifecycle()
            row(djTitle, "offline", "dj") {
                SettingsRow(
                    title = djTitle,
                    subtitle = stringResource(R.string.offline_dj_subtitle),
                    enabled = !offlineDisconnected,
                    trailing = { IosSwitch(checked = djOn, onCheckedChange = AppSettings::setOfflineDj, enabled = !offlineDisconnected) },
                    onClick = { AppSettings.setOfflineDj(!djOn) },
                )
            }
        }

        // Read after every group above has had its turn at the query, which is
        // what makes this an accurate "nothing here" rather than a guess.
        if (searching && !search.anyMatch) {
            MessageState(stringResource(R.string.settings_search_empty, searchQuery))
        }

        // The version line is the page's colophon, not a setting: it belongs to
        // the whole list, so it goes when the list is narrowed to a few rows.
        if (section == null && searchQuery.isBlank()) {
            if (com.music.bitchord.data.feedback.FeedbackClient.configured) {
                SettingsGroup {
                    SettingsRow(
                        icon = com.music.bitchord.ui.icons.SfIcons.Bug,
                        title = stringResource(R.string.feedback_title),
                        subtitle = stringResource(R.string.feedback_settings_subtitle),
                        onClick = { com.music.bitchord.ui.feedback.FeedbackUi.open = true },
                    )
                }
            }
            SettingsCredits(version)
            com.music.bitchord.ui.feedback.DiscordBanner()
        }
    }

    if (pickingLyricsExtras) {
        LyricsExtrasAlert(lyricsExtras, onDismiss = { pickingLyricsExtras = false })
    }

    // Turned on with songs already downloaded: theirs too, or only of the ones to come.
    askingClips?.let { kind ->
        val count = remember(kind) { com.music.bitchord.data.canvas.CanvasDownloads.missing(kind) }
        GlassAlertDialog(
            onDismissRequest = { askingClips = null },
            title = { Text(stringResource(R.string.download_clips_existing_title)) },
            text = {
                Text(
                    stringResource(
                        if (kind == ClipKind.VIDEO) R.string.download_canvas_existing_message else R.string.download_covers_existing_message,
                        count,
                    ),
                )
            },
            confirmButton = {
                com.music.bitchord.ui.components.AlertTextButton(onClick = {
                    com.music.bitchord.data.canvas.CanvasDownloads.wantForSaved(context, kind)
                    askingClips = null
                }) {
                    Text(stringResource(R.string.download_clips_existing_all))
                }
            },
            dismissButton = {
                com.music.bitchord.ui.components.AlertTextButton(onClick = { askingClips = null }) {
                    Text(stringResource(R.string.download_clips_existing_new))
                }
            },
        )
    }

    if (managingDownloadsList) {
        com.music.bitchord.ui.components.ManageDownloadsSheet(onDone = { managingDownloadsList = false })
    }

    if (managingDownloads) {
        com.music.bitchord.ui.components.DownloadStorageSheet(onDismiss = { managingDownloads = false })
    }

    if (pickingDownloadLayout) {
        DownloadLayoutAlert(
            selected = downloadTemplate,
            onSelect = { template ->
                AppSettings.setDownloadTemplate(template)
                pickingDownloadLayout = false
            },
            onDismiss = { pickingDownloadLayout = false },
        )
    }

    if (confirmRemoveDownloads) {
        GlassAlertDialog(
            onDismissRequest = { confirmRemoveDownloads = false },
            title = { Text(stringResource(R.string.storage_remove_downloads_title)) },
            text = { Text(stringResource(R.string.storage_remove_downloads_message)) },
            confirmButton = {
                com.music.bitchord.ui.components.AlertTextButton(onClick = {
                    confirmRemoveDownloads = false
                    backupScope.launch {
                        com.music.bitchord.download.Downloads.deleteAll(context)
                        storageTick++
                    }
                }) {
                    Text(stringResource(R.string.storage_remove_downloads))
                }
            },
            dismissButton = {
                com.music.bitchord.ui.components.AlertTextButton(onClick = { confirmRemoveDownloads = false }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }

    // Everything in the Cached songs folder goes with it, so say so first.
    if (confirmClearSongCache) {
        GlassAlertDialog(
            onDismissRequest = { confirmClearSongCache = false },
            title = { Text(stringResource(R.string.storage_clear_caches_title)) },
            text = { Text(stringResource(R.string.storage_clear_caches_message)) },
            confirmButton = {
                com.music.bitchord.ui.components.AlertTextButton(onClick = {
                    confirmClearSongCache = false
                    val loader = SingletonImageLoader.get(context)
                    loader.memoryCache?.clear()
                    loader.diskCache?.clear()
                    storageTick++
                    AudioCache.clear {
                        Toast.makeText(context, context.getString(R.string.song_cache_cleared), Toast.LENGTH_SHORT).show()
                    }
                }) {
                    Text(stringResource(R.string.clear))
                }
            },
            dismissButton = {
                com.music.bitchord.ui.components.AlertTextButton(onClick = { confirmClearSongCache = false }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }

    // Asked before the picker opens rather than after a file is chosen: the
    // thing being confirmed is that this device's own history is about to be
    // thrown away, and that is true whichever file gets picked.
    if (confirmImport) {
        GlassAlertDialog(
            onDismissRequest = { confirmImport = false },
            title = { Text(stringResource(R.string.import_backup_title)) },
            text = {
                Text(stringResource(R.string.import_backup_warning))
            },
            confirmButton = {
                com.music.bitchord.ui.components.AlertTextButton(onClick = {
                    confirmImport = false
                    importPicker.launch(arrayOf("application/json", "text/plain", "*/*"))
                }) {
                    Text(stringResource(R.string.choose_file))
                }
            },
            dismissButton = {
                com.music.bitchord.ui.components.AlertTextButton(onClick = { confirmImport = false }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }

    if (showPerformanceWarning) {
        GlassAlertDialog(
            onDismissRequest = { showPerformanceWarning = false },
            title = { Text(stringResource(R.string.high_performance_before_enabling)) },
            text = { Text(stringResource(R.string.high_performance_battery_warning)) },
            confirmButton = {
                com.music.bitchord.ui.components.AlertTextButton(
                    onClick = {
                        showPerformanceWarning = false
                        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                            data = Uri.fromParts("package", context.packageName, null)
                        }
                        val settingsIntent = intent.takeIf {
                            it.resolveActivity(context.packageManager) != null
                        } ?: Intent(Settings.ACTION_SETTINGS)
                        batterySettingsLauncher.launch(settingsIntent)
                    },
                ) {
                    Text(stringResource(R.string.open_battery_settings))
                }
            },
            dismissButton = {
                com.music.bitchord.ui.components.AlertTextButton(onClick = { showPerformanceWarning = false }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }

    if (showPerformanceConfirmation) {
        GlassAlertDialog(
            onDismissRequest = { showPerformanceConfirmation = false },
            title = { Text(stringResource(R.string.enable_high_performance_title)) },
            text = { Text(stringResource(R.string.enable_high_performance_confirmation)) },
            confirmButton = {
                com.music.bitchord.ui.components.AlertTextButton(
                    onClick = {
                        showPerformanceConfirmation = false
                        AppSettings.setHighPerformanceMode(true)
                    },
                ) {
                    Text(stringResource(R.string.enable))
                }
            },
            dismissButton = {
                com.music.bitchord.ui.components.AlertTextButton(onClick = { showPerformanceConfirmation = false }) {
                    Text(stringResource(R.string.not_yet))
                }
            },
        )
    }

    if (showListenBrainzTokenDialog) {
        var tokenInput by remember { mutableStateOf(listenBrainzToken) }
        GlassAlertDialog(
            onDismissRequest = { showListenBrainzTokenDialog = false },
            title = { Text(stringResource(R.string.listenbrainz_token)) },
            text = {
                OutlinedTextField(
                    value = tokenInput,
                    onValueChange = { tokenInput = it },
                    label = { Text(stringResource(R.string.api_token)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                com.music.bitchord.ui.components.AlertTextButton(onClick = {
                    AppSettings.setListenBrainzToken(tokenInput.trim())
                    showListenBrainzTokenDialog = false
                }) {
                    Text(stringResource(R.string.save))
                }
            },
            dismissButton = {
                com.music.bitchord.ui.components.AlertTextButton(onClick = { showListenBrainzTokenDialog = false }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }

    if (showLastfmLoginDialog) {
        var usernameInput by remember { mutableStateOf("") }
        var passwordInput by remember { mutableStateOf("") }
        var lastfmError by remember { mutableStateOf<String?>(null) }
        var lastfmLoading by remember { mutableStateOf(false) }
        GlassAlertDialog(
            onDismissRequest = { if (!lastfmLoading) showLastfmLoginDialog = false },
            title = { Text(stringResource(R.string.lastfm_login)) },
            text = {
                Column {
                    if (lastfmError != null) {
                        Text(
                            text = lastfmError!!,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(bottom = 8.dp),
                        )
                    }
                    OutlinedTextField(
                        value = usernameInput,
                        onValueChange = { usernameInput = it },
                        label = { Text(stringResource(R.string.username)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = passwordInput,
                        onValueChange = { passwordInput = it },
                        label = { Text(stringResource(R.string.password)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        lastfmLoading = true
                        lastfmError = null
                        scrobbleScope.launch {
                            try {
                                // Use the credentials supplied for this build.
                                LastFM.initialize(
                                    apiKey = AppSettings.lastfmApiKey.value,
                                    secret = AppSettings.lastfmSecret.value,
                                )
                                LastFM.getMobileSession(usernameInput.trim(), passwordInput)
                                    .onSuccess { auth ->
                                        AppSettings.setLastfmSessionKey(auth.session.key)
                                        AppSettings.setLastfmUsername(auth.session.name)
                                        AppSettings.setLastfmEnabled(true)
                                        showLastfmLoginDialog = false
                                    }
                                    .onFailure { e ->
                                        lastfmError = e.message ?: context.getString(R.string.login_failed)
                                    }
                            } catch (e: Exception) {
                                lastfmError = e.message ?: context.getString(R.string.login_failed)
                            } finally {
                                lastfmLoading = false
                            }
                        }
                    },
                    enabled = !lastfmLoading && usernameInput.isNotBlank() && passwordInput.isNotBlank(),
                    modifier = Modifier.alertAnswer(),
                ) {
                    Text(stringResource(if (lastfmLoading) R.string.signing_in else R.string.sign_in))
                }
            },
            dismissButton = {
                com.music.bitchord.ui.components.AlertTextButton(onClick = { showLastfmLoginDialog = false }, enabled = !lastfmLoading) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }

}

/** "3 months of listening" — the unit a backup is actually measured in. */
internal fun Context.countOfMonths(months: Int): String = if (months == 0) {
    getString(R.string.no_listening_history)
} else {
    resources.getQuantityString(R.plurals.listening_month_count, months, months)
}

@Composable
private fun AudioQuality.localizedLabel(): String = stringResource(
    when (this) {
        AudioQuality.LOW -> R.string.low
        AudioQuality.MEDIUM -> R.string.medium
        AudioQuality.HIGH -> R.string.high
        AudioQuality.LOSSLESS -> R.string.lossless
    },
)

@Composable
private fun DownloadQuality.localizedLabel(): String = stringResource(
    when (this) {
        DownloadQuality.STANDARD -> R.string.standard
        DownloadQuality.HIGH -> R.string.high
        DownloadQuality.LOSSLESS -> R.string.lossless
    },
)

@Composable
internal fun ThemeMode.localizedLabel(): String = stringResource(
    when (this) {
        ThemeMode.SYSTEM -> R.string.system
        ThemeMode.LIGHT -> R.string.light
        ThemeMode.DARK -> R.string.dark
    },
)

@Composable
internal fun PlayerTheme.localizedLabel(): String = stringResource(
    when (this) {
        PlayerTheme.DEFAULT -> R.string.player_theme_default
        PlayerTheme.LEGACY -> R.string.player_theme_legacy
        PlayerTheme.SIMPLE -> R.string.player_theme_simple
    },
)

@Composable
internal fun CoverMode.localizedLabel(): String = stringResource(
    when (this) {
        CoverMode.AUTO -> R.string.cover_mode_auto
        CoverMode.CARD -> R.string.cover_mode_card
        CoverMode.FULL -> R.string.cover_mode_full
    },
)

@Composable
internal fun BackdropMotion.localizedLabel(): String = stringResource(
    when (this) {
        BackdropMotion.STATIC -> R.string.backdrop_motion_static
        BackdropMotion.ANIMATED -> R.string.backdrop_motion_animated
        BackdropMotion.REACTIVE -> R.string.backdrop_motion_reactive
    },
)

@Composable
private fun BackdropMotion.description(): String = stringResource(
    when (this) {
        BackdropMotion.STATIC -> R.string.backdrop_motion_static_subtitle
        BackdropMotion.ANIMATED -> R.string.backdrop_motion_animated_subtitle
        BackdropMotion.REACTIVE -> R.string.backdrop_motion_reactive_subtitle
    },
)

@Composable
private fun PlayerTheme.description(): String = stringResource(
    when (this) {
        PlayerTheme.DEFAULT -> R.string.player_theme_default_subtitle
        PlayerTheme.LEGACY -> R.string.player_theme_legacy_subtitle
        PlayerTheme.SIMPLE -> R.string.player_theme_simple_subtitle
    },
)


@Composable
private fun AutomixPerformanceMode.localizedLabel(): String = stringResource(
    when (this) {
        AutomixPerformanceMode.EFFICIENT -> R.string.automix_mode_efficient
        AutomixPerformanceMode.BALANCED -> R.string.automix_mode_balanced
        AutomixPerformanceMode.PERFORMANCE -> R.string.automix_mode_performance
    },
)

/**
 * Hands the device's own effect panel this app's audio session.
 *
 * Shared with [EqualizerScreen], which offers the same escape hatch a second
 * time next to the equaliser it might be an alternative to.
 */
internal fun openEqualizer(context: Context, sessionId: Int) {
    val intent = Intent(AudioEffect.ACTION_DISPLAY_AUDIO_EFFECT_CONTROL_PANEL).apply {
        putExtra(AudioEffect.EXTRA_AUDIO_SESSION, sessionId)
        putExtra(AudioEffect.EXTRA_PACKAGE_NAME, context.packageName)
        putExtra(AudioEffect.EXTRA_CONTENT_TYPE, AudioEffect.CONTENT_TYPE_MUSIC)
    }
    runCatching { context.startActivity(intent) }.onFailure {
        Toast.makeText(context, context.getString(R.string.no_equalizer), Toast.LENGTH_SHORT).show()
    }
}

/** Above this, the cache limit slider's subtitle warns rather than reassures. */
private const val CACHE_WARNING_MB = 2048

/**
 * Where the cache limit slider's "Unlimited" stop sits: one 512MB step past
 * [AppSettings.MAX_CACHE_LIMIT_BYTES], so the fixed sizes keep their positions.
 */
private const val CACHE_UNLIMITED_STOP_MB = 10 * 1024 + 512

/** "512 MB", "2 GB", "2.5 GB" — whichever reads more naturally at that size. */
private fun formatCacheSize(mb: Int): String {
    if (mb < 1024) return "$mb MB"
    val gb = mb / 1024f
    return if (gb == gb.toInt().toFloat()) "${gb.toInt()} GB" else "%.1f GB".format(Locale.ROOT, gb)
}

/** Who you're signed in as, straight from YouTube Music's account menu. */
@Composable
internal fun AccountCard(
    signedIn: Boolean,
    account: Account?,
    onSignIn: () -> Unit,
    onClick: (() -> Unit)? = null,
    /** Sits inside a [SettingsGroup] that already supplies the card, so draws none of its own. */
    grouped: Boolean = false,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (grouped) {
                    Modifier
                } else {
                    Modifier
                        .padding(horizontal = GROUP_INSET)
                        .clip(GroupShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                },
            )
            .then(
                when {
                    signedIn && onClick != null -> Modifier.clickable(onClick = onClick)
                    !signedIn -> Modifier.clickable(onClick = onSignIn)
                    else -> Modifier
                },
            )
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (account?.thumbnailUrl != null) {
            AsyncImage(
                model = account.thumbnailUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(52.dp).clip(CircleShape).thumbnailBorder(CircleShape),
            )
        } else {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.outline),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    SfIcons.Person,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = account?.name
                    ?: stringResource(if (signedIn) R.string.signed_in else R.string.not_signed_in),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = account?.email?.takeIf { it.isNotBlank() }
                    ?: stringResource(
                        if (signedIn) R.string.youtube_music_account else R.string.tap_to_sign_in_google,
                    ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (!signedIn) {
            Spacer(Modifier.width(8.dp))
            Chevron()
        }
    }
}

/**
 * A setting the bit-perfect output bypasses, faded and closed to touch while
 * that output is ready. With the mode on but its DAC unplugged the setting
 * works, and looks it.
 *
 * Only the touches that would change something are taken, so the page still
 * scrolls when a swipe starts on one of these rows: the press and the
 * release (no ripple, no click, no switch flip) and a sideways drag (no
 * slider). A vertical drag is left alone, and the list's scrolling still
 * starts from a press that was taken, so it scrolls as from any other row.
 */
@Composable
private fun BypassedByBitPerfect(bypassed: Boolean, content: @Composable () -> Unit) {
    val alpha by animateFloatAsState(if (bypassed) 0.38f else 1f, label = "bypassed")
    // A Column, not a Box: a row can be several stacked pieces (a title row
    // and its control), and a Box would draw them over one another.
    Column(
        Modifier
            .alpha(alpha)
            .then(
                if (bypassed) {
                    Modifier.pointerInput(Unit) {
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial).consume()
                            var sideways: Boolean? = null
                            var travel = Offset.Zero
                            do {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                event.changes.forEach { change ->
                                    when {
                                        change.changedToUpIgnoreConsumed() -> change.consume()
                                        change.positionChanged() -> {
                                            travel += change.positionChange()
                                            if (sideways == null && travel.getDistance() > viewConfiguration.touchSlop / 2) {
                                                sideways = abs(travel.x) > abs(travel.y)
                                            }
                                            if (sideways == true) change.consume()
                                        }
                                    }
                                }
                            } while (event.changes.any { it.pressed })
                        }
                    }
                } else {
                    Modifier
                },
            ),
    ) {
        content()
    }
}

@Composable
private fun BitPerfectMode.localizedLabel(): String = stringResource(
    when (this) {
        BitPerfectMode.OFF -> R.string.off
        BitPerfectMode.USB_ANDROID -> R.string.bit_perfect_mode_usb_android
        BitPerfectMode.DAP_EXCLUSIVE -> R.string.bit_perfect_mode_dap_exclusive
        BitPerfectMode.USB_DIRECT -> R.string.bit_perfect_mode_usb_direct
    },
)

/** Whether this phone can use [this] at all, independent of what is plugged in. */
private val BitPerfectMode.isSupported: Boolean
    get() = when (this) {
        BitPerfectMode.OFF -> true
        BitPerfectMode.USB_ANDROID -> Build.VERSION.SDK_INT >= 34
        BitPerfectMode.DAP_EXCLUSIVE -> Build.VERSION.SDK_INT >= 27
        BitPerfectMode.USB_DIRECT -> true
    }

@Composable
private fun BitPerfectMode.description(): String = stringResource(
    when {
        this == BitPerfectMode.USB_ANDROID && !isSupported -> R.string.bit_perfect_requires_android_14
        this == BitPerfectMode.DAP_EXCLUSIVE && !isSupported -> R.string.bit_perfect_requires_android_8_1
        this == BitPerfectMode.OFF -> R.string.bit_perfect_mode_off_subtitle
        this == BitPerfectMode.USB_ANDROID -> R.string.bit_perfect_mode_usb_android_subtitle
        this == BitPerfectMode.USB_DIRECT -> R.string.bit_perfect_mode_usb_direct_subtitle
        else -> R.string.bit_perfect_mode_dap_exclusive_subtitle
    },
)

/**
 * What the exclusive output is doing now, rather than what was asked of it:
 * a mode can be on while the playing track still goes through the mixer.
 */
@Composable
private fun bitPerfectSubtitle(mode: BitPerfectMode, status: BitPerfectOutput.Status): String = when {
    mode == BitPerfectMode.OFF || !mode.isSupported -> mode.description()
    status.active && status.dacLimited -> stringResource(
        R.string.bit_perfect_status_dac_limited,
        status.deviceName.orEmpty(),
        "%.1f".format(status.sampleRateHz / 1000.0),
        status.outputBits,
    )
    status.active && !status.exact -> stringResource(
        R.string.bit_perfect_status_inexact,
        status.deviceName.orEmpty(),
    )
    status.active -> stringResource(
        R.string.bit_perfect_status_active,
        status.deviceName.orEmpty(),
        "%.1f".format(status.sampleRateHz / 1000.0),
        status.outputBits,
    )
    status.fallbackReason != null -> stringResource(R.string.bit_perfect_status_unavailable, status.fallbackReason)
    else -> stringResource(R.string.bit_perfect_status_waiting)
}

// ---- Building blocks --------------------------------------------------------

internal val GroupShape = RoundedCornerShape(24.dp)
internal val GROUP_INSET = 16.dp
internal val ROW_INSET = 16.dp
internal val ICON_SIZE = 22.dp
internal val ICON_GAP = 14.dp

/** Where a row's text starts — dividers are inset to match, as on iOS. */
internal val TEXT_INSET = ROW_INSET + ICON_SIZE + ICON_GAP

/**
 * What is typed into the field under the Settings title, and whether anything
 * on the screen has answered to it.
 *
 * A blank query matches everything, so the screen with the field untouched is
 * the screen as it was before there was a field. Rows ask [matches] as they
 * are composed; the empty state at the foot of the list reads [anyMatch] after
 * every group has had its turn, which is why this is made fresh on each pass
 * rather than remembered.
 */
private class SettingsSearch(
    query: String,
    /** Drawing one category's page rather than the main one: its top bar names it. */
    val inPage: Boolean = false,
) {
    // Trimmed, because a trailing space is a typo rather than a search for
    // something ending in one — and on a phone keyboard it is one keystroke
    // away from every word typed.
    private val needle = query.trim()

    var anyMatch = false
        private set

    fun matches(vararg keywords: String?): Boolean {
        val hit = needle.isEmpty() ||
            keywords.any { it?.contains(needle, ignoreCase = true) == true }
        if (hit) anyMatch = true
        return hit
    }
}

/** Collects the rows of one group that survived the search. */
private class SettingsGroupScope(
    private val search: SettingsSearch,
    private val header: String?,
) {
    class Entry(val divided: Boolean, val content: @Composable () -> Unit)

    val entries = mutableListOf<Entry>()

    /**
     * One searchable setting. [keywords] is everything somebody might type
     * looking for it: its title at least, plus whatever its subtitle or the
     * controls under it say that the title doesn't — "Spotify", say, for the
     * canvas link that lives under Animated cover art.
     *
     * [divided] is false for the rows drawn as part of the row above them
     * rather than as settings in their own right, so they keep hugging their
     * parent when both survive the filter.
     */
    fun row(
        vararg keywords: String?,
        divided: Boolean = true,
        content: @Composable () -> Unit,
    ) {
        // The header counts for every row beneath it: searching "playback"
        // should turn up the playback group entire, not nothing at all.
        if (search.matches(header, *keywords)) entries += Entry(divided, content)
    }
}

/**
 * A [SettingsGroup] whose rows are filtered by the search field, and which
 * takes itself off the screen when none of them are left. Dividers fall
 * between the rows that survived rather than around the gaps left by the ones
 * that didn't, so a filtered card is indistinguishable from a hand-written one.
 *
 * Inline so [content] is not a restartable lambda of its own. It only collects
 * rows into [SettingsGroupScope.entries], and drawing them happens here: as its
 * own recompose scope, a setting it reads — Automix hiding the crossfade
 * slider, say — re-ran it alone, filling a list nothing redrew, and the row
 * only came or went whenever something else recomposed the screen.
 */
@Composable
private inline fun SearchableSettingsGroup(
    search: SettingsSearch,
    header: String? = null,
    footer: String? = null,
    topSpacing: Dp = 26.dp,
    /** Where the dividers start: under the text, or at the edge for a card of rows with no glyph. */
    dividerStart: Dp = TEXT_INSET,
    content: @Composable SettingsGroupScope.() -> Unit,
) {
    val scope = SettingsGroupScope(search, header)
    scope.content()
    if (scope.entries.isEmpty()) return
    // A category's page is titled by its large heading; the header over its
    // first card would only say the same word again. The card takes the
    // header's place, straight under the heading, as on Account's page.
    // Every block names itself, on a category's page too: a page is several blocks, and the name is how one
    // is told from the next. The space above each is what separates them.
    SettingsGroup(
        header = header,
        footer = footer,
        topSpacing = topSpacing,
    ) {
        scope.entries.forEachIndexed { index, entry ->
            when {
                index > 0 && entry.divided -> RowDivider(start = dividerStart)
                // An undivided row is drawn tight to the top because something
                // it belongs to is usually above it. Filtered down to itself it
                // has nothing to sit under, so it is given that room back.
                index == 0 && !entry.divided -> Spacer(Modifier.height(10.dp))
            }
            entry.content()
        }
    }
}

/**
 * The large heading a Settings page leads with, under the bar's own small one —
 * the main page's "Settings", and every page opened from it. Scrolled out of sight, it goes up into the bar.
 */
@Composable
internal fun SettingsPageTitle(text: String) {
    com.music.bitchord.ui.components.LargePageTitle(com.music.bitchord.ui.components.rememberPageTitle(text))
}

/** Which of the glasses, with what is seen of the one that is set. Side by side: none is another's improvement. */
@Composable
internal fun GlassStyleRow() {
    val style by AppSettings.glassStyle.collectAsStateWithLifecycle()
    val styles = GlassStyle.entries
    Column(Modifier.fillMaxWidth().padding(horizontal = ROW_INSET, vertical = 14.dp)) {
        Text(
            text = stringResource(R.string.glass_style),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
        SegmentedControl(
            options = styles.map { stringResource(it.label) },
            selectedIndex = styles.indexOf(style),
            onSelect = { AppSettings.setGlassStyle(styles[it]) },
            modifier = Modifier.padding(top = 10.dp),
        )
        Text(
            text = stringResource(style.about),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 10.dp),
        )
    }
}

/** Glass or solid. Solid is what "reduce dynamic blur" was: every surface filled instead of sampled. */
@Composable
internal fun MaterialRow() {
    val solid by AppSettings.solidMaterial.collectAsStateWithLifecycle()
    val glass = isGlassSupported()
    SegmentedControl(
        options = listOf(stringResource(R.string.glass_material_glass), stringResource(R.string.glass_material_solid)),
        selectedIndex = if (solid || !glass) 1 else 0,
        onSelect = { AppSettings.setSolidMaterial(it == 1) },
        enabled = glass,
        modifier = Modifier.padding(horizontal = ROW_INSET, vertical = 14.dp),
    )
}

/** Either glass, worked out the short way. */
@Composable
internal fun LightGlassRow() {
    val light by AppSettings.lightGlass.collectAsStateWithLifecycle()
    SwitchRow(stringResource(R.string.light_glass), stringResource(R.string.light_glass_about), light, AppSettings::setLightGlass)
}

/** Whether what is behind the solid material shows through it. It is always blurred: there is no other see-through. */
@Composable
internal fun SolidTransparencyRow() {
    val on by AppSettings.solidTransparency.collectAsStateWithLifecycle()
    SwitchRow(stringResource(R.string.solid_transparency), stringResource(R.string.solid_transparency_about), on, AppSettings::setSolidTransparency)
}

/** What each glass is called, and what is seen of it. */
private val GlassStyle.label: Int
    get() = when (this) {
        GlassStyle.LIQUID -> R.string.glass_style_liquid
        GlassStyle.PRISM -> R.string.glass_style_prism
    }
private val GlassStyle.about: Int
    get() = when (this) {
        GlassStyle.LIQUID -> R.string.glass_style_liquid_about
        GlassStyle.PRISM -> R.string.glass_style_prism_about
    }

@Composable
internal fun GlassAccentRow() {
    val tinted by AppSettings.glassAccentTint.collectAsStateWithLifecycle()
    SettingsRow(
        title = stringResource(R.string.glass_accent_tint),
        trailing = { IosSwitch(checked = tinted, onCheckedChange = AppSettings::setGlassAccentTint) },
    )
}

@Composable
internal fun GlassOpacityRow() {
    val opacity by AppSettings.glassOpacity.collectAsStateWithLifecycle()
    SliderRow(
        title = stringResource(R.string.cover_opacity),
        // Shown as 0-100%: the stored value runs to 1.5 times the designed opacity, and 100% is that top.
        value = "${(opacity / 1.5f * 100).roundToInt()}%",
        sliderValue = opacity / 1.5f,
        onSliderValue = { AppSettings.setGlassOpacity((it * 20).roundToInt() / 20f * 1.5f) },
        valueRange = 0f..1f,
        steps = 19,
    )
}

/**
 * One inset card of rows, with an uppercase header above and an optional
 * plain-language [footer] below. Rows are separated by [RowDivider].
 */
@Composable
internal fun SettingsGroup(
    header: String? = null,
    footer: String? = null,
    /** Room above the card, where there is no [header] to provide it. */
    topSpacing: Dp = 26.dp,
    content: @Composable () -> Unit,
) {
    if (header != null) {
        Text(
            text = header.uppercase(Locale.ROOT),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(
                start = GROUP_INSET + 4.dp,
                end = GROUP_INSET,
                top = 26.dp,
                bottom = 8.dp,
            ),
        )
    } else {
        Spacer(Modifier.height(topSpacing))
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = GROUP_INSET)
            .clip(GroupShape)
            .background(MaterialTheme.colorScheme.surfaceVariant),
    ) {
        content()
    }
    if (footer != null) {
        Text(
            text = footer,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(
                start = GROUP_INSET + 4.dp,
                end = GROUP_INSET + 4.dp,
                top = 8.dp,
            ),
        )
    }
}

@Composable
internal fun RowDivider(start: Dp = TEXT_INSET) {
    HorizontalDivider(
        modifier = Modifier.padding(start = start, end = ROW_INSET),
        thickness = 0.5.dp,
        color = MaterialTheme.colorScheme.outline,
    )
}

/**
 * The standard row: glyph, title, optional subtitle, and on the right either
 * [trailing] (a switch, say) or the current [value] followed by a chevron.
 *
 * [iconPainter] is for the handful of rows whose glyph is a drawable rather
 * than a Material icon — the Dolby double-D, which is a mark and not something
 * to approximate with the nearest speaker outline. Exactly one of it and [icon]
 * is expected; the painter wins where both are given.
 *
 * [iconContent] takes the glyph's place outright — the account row's avatar —
 * and wins over both.
 */
@Composable
internal fun SettingsRow(
    icon: ImageVector? = null,
    title: String,
    subtitle: String? = null,
    subtitleContent: (@Composable () -> Unit)? = null,
    value: String? = null,
    badge: String? = null,
    enabled: Boolean = true,
    iconPainter: Painter? = null,
    iconContent: (@Composable () -> Unit)? = null,
    titleColor: Color = MaterialTheme.colorScheme.onBackground,
    valueColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onClick != null && enabled) Modifier.menuAnchor(stays = true).clickable(onClick = onClick) else Modifier)
            .alpha(if (enabled) 1f else 0.45f)
            .heightIn(min = 52.dp)
            .padding(horizontal = ROW_INSET, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (iconContent != null) {
            iconContent()
        } else if (iconPainter != null) {
            Icon(
                painter = iconPainter,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.size(ICON_SIZE),
            )
        } else if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.size(ICON_SIZE),
            )
        }
        if (icon != null || iconPainter != null || iconContent != null) Spacer(Modifier.width(ICON_GAP))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge,
                    color = titleColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (badge != null) {
                    Spacer(Modifier.width(8.dp))
                    Badge(badge)
                }
            }
            if (subtitleContent != null) {
                subtitleContent()
            } else if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 5,
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        if (trailing != null) {
            trailing()
        } else if (value != null || onClick != null) {
            if (value != null) {
                Text(
                    text = value,
                    style = MaterialTheme.typography.bodyLarge,
                    color = valueColor,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.width(4.dp))
            }
            Chevron()
        }
    }
}

/**
 * A toggle that reads as part of the option above it rather than a setting
 * of its own: no icon, no divider, and pulled up close against its parent
 * instead of getting the same breathing room a full [SettingsRow] gets.
 */
@Composable
internal fun SettingsSubRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    badge: String? = null,
    subtitle: String? = null,
    enabled: Boolean = true,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled) { onCheckedChange(!checked) }
            .alpha(if (enabled) 1f else 0.45f)
            .padding(start = ROW_INSET, end = ROW_INSET, top = 0.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (badge != null) {
                    Spacer(Modifier.width(8.dp))
                    Badge(badge)
                }
            }
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 5,
                )
            }
        }
        IosSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled,
        )
    }
}

/** Marks the connection whose ceiling is actually in force right now. */
@Composable
internal fun Badge(text: String) {
    Text(
        text = text.uppercase(Locale.ROOT),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier
            .clip(RoundedCornerShape(5.dp))
            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f))
            .padding(horizontal = 6.dp, vertical = 2.dp),
    )
}

@Composable
internal fun Chevron() {
    Icon(
        SfIcons.ChevronRight,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
        modifier = Modifier.size(20.dp),
    )
}

/** A continuous setting: label and current value on one line, track beneath. */
@Composable
internal fun SliderRow(
    title: String,
    value: String,
    sliderValue: Float,
    onSliderValue: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    steps: Int,
    subtitle: String? = null,
    icon: ImageVector? = null,
) {
    Column(Modifier.padding(start = ROW_INSET, end = ROW_INSET, top = 12.dp, bottom = 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.size(ICON_SIZE),
                )
                Spacer(Modifier.width(ICON_GAP))
            }
            Column(Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                if (subtitle != null) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        val span = valueRange.endInclusive - valueRange.start
        LiquidSlider(
            value = (sliderValue - valueRange.start) / span,
            onValueChange = { onSliderValue(valueRange.start + it * span) },
            steps = steps,
            modifier = (if (icon != null) Modifier.padding(start = ICON_SIZE + ICON_GAP) else Modifier).padding(vertical = 5.dp),
        )
    }
}

/** Sign out: centered, accent-coloured, no glyph — the shape of a real one. */
@Composable
internal fun DestructiveRow(
    label: String,
    enabled: Boolean = true,
    color: Color = Color.Unspecified,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .menuAnchor(stays = true)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 15.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = color.takeIf { it != Color.Unspecified } ?: MaterialTheme.colorScheme.primary,
        )
    }
}

/**
 * Sliding pill selector, for the handful of settings with two or three states —
 * and the Search tab's source switcher. See [PillSegmentedControl].
 */
@Composable
internal fun SegmentedControl(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    disabled: Set<Int> = emptySet(),
) {
    PillSegmentedControl(options, selectedIndex, onSelect, modifier, enabled, disabled)
}

// ---- Pages ------------------------------------------------------------------

/**
 * The groups of Settings that are pages of their own, in the order the main
 * page lists them. Account, Listen Together and Audio quality aren't here:
 * they stay on the main page, where they always were.
 *
 * Each page holds six to twelve rows. [NOW_PLAYING] and [LYRICS] are not on the
 * main page: they are opened from Appearance, which they used to be the bulk of.
 */
enum class SettingsCategory(@param:StringRes val title: Int) {
    /** The notes of the version running now. Opened from a row of its own at the top of the main page, not from the list. */
    WHATS_NEW(R.string.whats_new_update),

    /** Auden Connect's switches. Opened from its own card at the top of the main page, not from the list. */
    CONNECT(R.string.auden_connect),

    /** The devices of its network, from the same card. */
    CONNECT_DEVICES(R.string.link_devices_header),
    PLAYBACK(R.string.playback),
    AUDIO_QUALITY(R.string.audio_quality),
    DJ(R.string.dj_title),
    APPEARANCE(R.string.appearance),

    /** How the glass is, opened from Appearance's material block. */
    MATERIAL(R.string.material_settings),
    NOW_PLAYING(R.string.now_playing),
    LYRICS(R.string.settings_block_lyrics),
    LIBRARY(R.string.library),
    HOME(R.string.home_section),
    DOWNLOADS(R.string.downloads),
    OFFLINE(R.string.offline_mode),
    YOUR_DATA(R.string.your_data),
    MISCELLANEOUS(R.string.settings_general),
    ;

    /** The glyph of the tile this page is opened from: a door, so the one place a glyph says something. */
    val icon: ImageVector
        get() = when (this) {
            WHATS_NEW -> Icons.Rounded.AutoAwesome
            CONNECT, CONNECT_DEVICES -> Icons.Rounded.Devices
            PLAYBACK -> Icons.Rounded.PlayArrow
            AUDIO_QUALITY -> Icons.Rounded.GraphicEq
            DJ -> BitChordIcons.DjRing
            APPEARANCE, MATERIAL -> Icons.Rounded.Palette
            NOW_PLAYING -> Icons.Rounded.Album
            LYRICS -> Icons.Rounded.Lyrics
            LIBRARY -> androidx.compose.material.icons.Icons.Rounded.LibraryMusic
            HOME -> Icons.Rounded.Home
            DOWNLOADS -> com.music.bitchord.ui.icons.SfIcons.DownloadFill
            OFFLINE -> com.music.bitchord.ui.icons.SfIcons.CloudOff
            YOUR_DATA -> Icons.Rounded.Inventory2
            MISCELLANEOUS -> Icons.Rounded.Settings
        }

    companion object {
        /** The main page's card: every page, in one block. */
        val mainGroups: List<List<SettingsCategory>> = listOf(
            listOf(PLAYBACK, AUDIO_QUALITY, DJ, APPEARANCE, HOME, DOWNLOADS, OFFLINE, YOUR_DATA, MISCELLANEOUS),
        )

    }
}

/** The settings whose options are a page of their own — see [SettingsChoicePage]. */
enum class SettingsChoiceKind(@param:StringRes val title: Int) {
    AUDIO_QUALITY_WIFI(R.string.on_wifi),
    AUDIO_QUALITY_CELLULAR(R.string.on_mobile_data),
    DOWNLOAD_QUALITY(R.string.download_quality),
    AUTOMIX_TRANSITION(R.string.automix_transition),
    AUTOMIX_PERFORMANCE(R.string.automix_performance),
    BIT_PERFECT(R.string.bit_perfect_output),
    FONT(R.string.font),
}

/**
 * The main page's list of categories, in three cards — what is listened to, how the app looks and behaves, and what is
 * kept on the device — each row a tile, a name and a chevron: looking at the page once is enough to know which door
 * an option is behind.
 */
@Composable
private fun SettingsCategoryList(onOpen: (SettingsCategory) -> Unit) {
    SettingsCategory.mainGroups.forEach { group -> SettingsPageCard(group, onOpen) }
}

/** One card of doors to pages. */
@Composable
private fun SettingsPageCard(pages: List<SettingsCategory>, onOpen: (SettingsCategory) -> Unit) {
    SettingsGroup {
        pages.forEachIndexed { index, category ->
            if (index > 0) RowDivider(start = TILE_TEXT_INSET)
            SettingsPageRow(category, onClick = { onOpen(category) })
        }
    }
}

internal val TILE_SIZE = 30.dp
internal val TILE_TEXT_INSET = ROW_INSET + TILE_SIZE + 14.dp

/** A page's name with its glyph — the only place in Settings a glyph precedes a row. */
@Composable
private fun SettingsPageRow(category: SettingsCategory, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .heightIn(min = 52.dp)
            .padding(horizontal = ROW_INSET, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(TILE_SIZE),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = category.icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(24.dp),
            )
        }
        Spacer(Modifier.width(14.dp))
        Text(
            text = stringResource(category.title),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Chevron()
    }
}

/**
 * One of [SettingsChoiceKind]'s settings as a page: its options in a card,
 * the one in force ticked, and what the choice is about in the footer. A pick
 * is saved at once and [onChosen] then leaves the page, as the drawer this
 * replaces closed on one.
 */
@Composable
fun SettingsChoicePage(
    choice: SettingsChoiceKind,
    onChosen: () -> Unit,
    /** Asks before a bit-perfect mode is turned on — see [SettingsScreen]. */
    onConfirmBitPerfect: (BitPerfectMode) -> Unit,
    /** Asks before an imported font is deleted. */
    onConfirmDelete: (com.music.bitchord.ui.components.DeleteRequest) -> Unit = {},
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    // A page that fits does not move: its pull and bounce would take the drags meant for a row that scrolls sideways.
    val scroll = rememberScrollState()
    val overflows by remember { androidx.compose.runtime.derivedStateOf { scroll.maxValue in 1 until Int.MAX_VALUE } }
    Column(
        modifier
            .fillMaxWidth()
            .verticalScroll(scroll, enabled = overflows)
            .padding(contentPadding),
    ) {
        SettingsPageTitle(stringResource(choice.title))
        when (choice) {
            SettingsChoiceKind.AUDIO_QUALITY_WIFI, SettingsChoiceKind.AUDIO_QUALITY_CELLULAR -> {
                val wifi = choice == SettingsChoiceKind.AUDIO_QUALITY_WIFI
                val wifiQuality by AppSettings.audioQualityWifi.collectAsStateWithLifecycle()
                val cellularQuality by AppSettings.audioQualityCellular.collectAsStateWithLifecycle()
                ChoiceGroup(
                    // Best first — the option most people want shouldn't be last.
                    options = AudioQuality.entries.reversed(),
                    selected = if (wifi) wifiQuality else cellularQuality,
                    label = { it.localizedLabel() },
                    detail = { stringResource(R.string.quality_hourly, it.detail, it.hourly) },
                    footer = null,
                ) { quality ->
                    // Writes the one ceiling being edited and nothing else —
                    // which sources a rung consults is read per stream off the
                    // connection in force; see [AudioQuality.permits].
                    if (wifi) AppSettings.setAudioQualityWifi(quality) else AppSettings.setAudioQualityCellular(quality)
                    onChosen()
                }
            }

            // Priced per track rather than per hour, unlike the streaming
            // ceilings: a stream is paid for again on every replay, a download
            // once. Same list, different question.
            SettingsChoiceKind.DOWNLOAD_QUALITY -> {
                val selected by AppSettings.downloadQuality.collectAsStateWithLifecycle()
                ChoiceGroup(
                    options = DownloadQuality.entries.reversed(),
                    selected = selected,
                    label = { it.localizedLabel() },
                    detail = { stringResource(R.string.quality_per_track, it.detail, it.perTrack) },
                    footer = stringResource(R.string.download_quality_dialog_subtitle),
                ) { quality ->
                    AppSettings.setDownloadQuality(quality)
                    onChosen()
                }
            }

            SettingsChoiceKind.AUTOMIX_TRANSITION -> {
                val selected by AppSettings.automixTransition.collectAsStateWithLifecycle()
                ChoiceGroup(
                    options = MixChoice.entries,
                    selected = selected,
                    label = { it.label() },
                    detail = { it.description() },
                    footer = stringResource(R.string.automix_transition_footer),
                ) { choice ->
                    AppSettings.setAutomixTransition(choice)
                    onChosen()
                }
            }

            SettingsChoiceKind.AUTOMIX_PERFORMANCE -> {
                val selected by AppSettings.automixPerformanceMode.collectAsStateWithLifecycle()
                ChoiceGroup(
                    options = AutomixPerformanceMode.entries,
                    selected = selected,
                    label = { it.localizedLabel() },
                    detail = {
                        stringResource(
                            when (it) {
                                AutomixPerformanceMode.EFFICIENT -> R.string.automix_mode_efficient_subtitle
                                AutomixPerformanceMode.BALANCED -> R.string.automix_mode_balanced_subtitle
                                AutomixPerformanceMode.PERFORMANCE -> R.string.automix_mode_performance_subtitle
                            },
                        )
                    },
                    footer = stringResource(R.string.automix_performance_warning),
                ) { mode ->
                    AppSettings.setAutomixPerformanceMode(mode)
                    onChosen()
                }
            }

            SettingsChoiceKind.BIT_PERFECT -> {
                val selected by AppSettings.bitPerfectMode.collectAsStateWithLifecycle()
                ChoiceGroup(
                    options = BitPerfectMode.entries,
                    selected = selected,
                    label = { it.localizedLabel() },
                    detail = { it.description() },
                    footer = stringResource(R.string.bit_perfect_sheet_warning),
                    enabled = { it.isSupported },
                ) { mode ->
                    onChosen()
                    // Leaving the mode needs no warning; entering it hands
                    // volume to the DAC, at full scale.
                    if (mode == BitPerfectMode.OFF) AppSettings.setBitPerfectMode(mode) else onConfirmBitPerfect(mode)
                }
            }

            SettingsChoiceKind.FONT -> FontSettings(onConfirmDelete)
        }
        Spacer(Modifier.height(32.dp))
    }
}

/**
 * A card of options, one of them ticked: the body of every choice page. A
 * label and a dimmer line under it per option; [enabled] greys out the ones
 * this device can't take.
 */
@Composable
internal fun <T> ChoiceGroup(
    options: List<T>,
    selected: T,
    label: @Composable (T) -> String,
    footer: String?,
    detail: (@Composable (T) -> String)? = null,
    enabled: (T) -> Boolean = { true },
    /** Set where the card is one of several on its page rather than the whole of it. */
    header: String? = null,
    onSelect: (T) -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    // Every page it is the body of leads with its large heading — see
    // [SettingsPageTitle], whose own bottom padding is all the room it needs.
    SettingsGroup(header = header, footer = footer, topSpacing = 0.dp) {
        options.forEachIndexed { index, option ->
            if (index > 0) {
                HorizontalDivider(
                    modifier = Modifier.padding(start = ROW_INSET),
                    thickness = 0.5.dp,
                    color = MaterialTheme.colorScheme.outline,
                )
            }
            val available = enabled(option)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(enabled = available) {
                        if (HapticsSettings.enabled) {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                        onSelect(option)
                    }
                    .alpha(if (available) 1f else 0.45f)
                    .heightIn(min = 52.dp)
                    .padding(horizontal = ROW_INSET, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = label(option),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    detail?.let {
                        Text(
                            text = it(option),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (option == selected) {
                    Spacer(Modifier.width(12.dp))
                    Icon(
                        SfIcons.Check,
                        contentDescription = stringResource(R.string.selected),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}

/**
 * The changelog of the version running now, rendered as Markdown, in the app's
 * language. Shipped with the build, so it shows without a connection.
 */
@Composable
private fun WhatsNewSection(title: String?) {
    val context = LocalContext.current
    val notes = remember(context) { ReleaseNotes.forInstalledVersion(context) }
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
        if (title != null) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Spacer(Modifier.height(8.dp))
        }
        if (notes == null) {
            Text(
                text = stringResource(R.string.whats_new_none),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            // One dropdown per module of the app, each closed until its row is pressed.
            com.music.bitchord.ui.components.ChangelogDropdowns(
                notes = notes,
                contentColor = MaterialTheme.colorScheme.onSurface,
                secondaryColor = MaterialTheme.colorScheme.onSurfaceVariant,
                ruleColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
            )
        }
    }
}


/** The string naming this accent. */
internal fun AccentChoice.labelRes(): Int = when (this) {
    AccentChoice.BLUE -> R.string.accent_blue
    AccentChoice.RED -> R.string.accent_red
    AccentChoice.GREEN -> R.string.accent_green
    AccentChoice.LIME -> R.string.accent_lime
    AccentChoice.YELLOW -> R.string.accent_yellow
    AccentChoice.ORANGE -> R.string.accent_orange
    AccentChoice.PINK -> R.string.accent_pink
    AccentChoice.MAGENTA -> R.string.accent_magenta
    AccentChoice.VIOLET -> R.string.accent_violet
    AccentChoice.WHITE -> R.string.accent_white
}

/** The accent's name, in the app's language. */
@Composable
internal fun AccentChoice.localizedLabel(): String = stringResource(labelRes())
