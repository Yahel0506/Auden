package com.music.bitchord

import com.music.bitchord.ui.components.continuous
import com.music.bitchord.ui.components.CoverTravelSlot
import com.music.bitchord.ui.components.SquirclePillShape
import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import android.view.View
import android.widget.Toast
import androidx.activity.compose.BackHandler
import com.music.bitchord.ui.components.morphStillSource
import com.music.bitchord.ui.components.recedingPage
import com.music.bitchord.ui.navigation.StackPushSpec
import com.music.bitchord.ui.navigation.draggedOff
import com.music.bitchord.ui.navigation.PredictivePageBack
import com.music.bitchord.ui.navigation.PredictiveSlideBack
import com.music.bitchord.ui.navigation.destinationAfterBack
import com.music.bitchord.ui.navigation.rememberDestinationState
import com.music.bitchord.ui.navigation.rememberShownState
import androidx.compose.animation.core.ExperimentalTransitionApi
import androidx.compose.animation.core.SeekableTransitionState
import androidx.compose.animation.core.rememberTransition
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.ui.layout.layout
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.lazy.LazyListState
import kotlinx.coroutines.Job
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.LocalOverscrollFactory
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.GraphicEq
import com.music.bitchord.ui.components.LocalActionRowStyle
import com.music.bitchord.ui.components.ActionRowStyle
import com.music.bitchord.ui.components.ActionRow
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.PhoneIphone
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.IosShare
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Sort
import androidx.compose.material.icons.rounded.Upgrade
import com.music.bitchord.data.listentogether.ServerConnectionState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.Surface
import com.music.bitchord.ui.components.alertGlass
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.zIndex
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.positionOnScreen
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.music.bitchord.auth.DiscordLoginScreen
import com.music.bitchord.auth.SpotifyLoginScreen
import com.music.bitchord.auth.CapturedSession
import com.music.bitchord.auth.WebSessionMode
import com.music.bitchord.auth.YtMusicLoginScreen
import com.music.bitchord.data.AppUpdateChecker
import com.music.bitchord.data.LocalMediaRepository
import com.music.bitchord.data.listentogether.JamInviteLink
import com.music.bitchord.data.listentogether.ListenTogether
import com.music.bitchord.data.listentogether.partyQueueIndexOf
import com.music.bitchord.data.NerdStats
import com.music.bitchord.data.TrackLog
import com.music.bitchord.data.innertube.InnertubeParser
import com.music.bitchord.data.model.BrowseType
import com.music.bitchord.data.model.HomeShelf
import com.music.bitchord.data.model.LikeStatus
import com.music.bitchord.data.model.PlaybackSourceType
import com.music.bitchord.data.model.SearchFilter
import com.music.bitchord.data.model.SearchResult
import com.music.bitchord.data.model.ShelfItem
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.isUnresolvedSpotify
import com.music.bitchord.data.model.UiState
import com.music.bitchord.data.model.PlaylistPrivacy
import com.music.bitchord.data.model.withoutVideos
import com.music.bitchord.data.model.UserPlaylist
import com.music.bitchord.data.model.isMatchMissing
import com.music.bitchord.data.model.isMatchPending
import com.music.bitchord.data.spotify.LocalPlaylist
import com.music.bitchord.data.model.EntityType
import com.music.bitchord.data.model.SearchHistoryEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.music.bitchord.data.model.durationMillis
import com.music.bitchord.data.scrobbling.LastFM
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.data.settings.BitPerfectMode
import com.music.bitchord.ui.AddonBlockedAlert
import com.music.bitchord.data.settings.LibrarySort
import com.music.bitchord.data.settings.ThemeMode
import com.music.bitchord.ui.components.AccountSheet
import com.music.bitchord.ui.components.ProfileSelectorAlert
import com.music.bitchord.ui.components.DacVolumeHud
import com.music.bitchord.ui.components.DacVolumeKeys
import com.music.bitchord.ui.components.LocalPlayingBarsMotion
import com.music.bitchord.ui.components.handleDacVolumeKey
import com.music.bitchord.ui.components.VolumeHud
import com.music.bitchord.ui.navigation.AppDestination
import com.music.bitchord.ui.navigation.AppRoute
import com.music.bitchord.ui.components.AppSongSelection
import com.music.bitchord.ui.components.ConfirmAlert
import com.music.bitchord.ui.components.animatedExit
import com.music.bitchord.ui.components.SheetAction
import com.music.bitchord.ui.components.FullSheet
import com.music.bitchord.ui.components.NewPlaylistFlow
import com.music.bitchord.ui.components.PlaylistDestination
import com.music.bitchord.ui.components.EditPlaylistSheet
import com.music.bitchord.ui.components.CoverCropper
import com.music.bitchord.ui.components.SelectionActionsMenu
import com.music.bitchord.ui.components.SelectionConfirm
import com.music.bitchord.ui.components.SongSelectionBar
import com.music.bitchord.ui.components.selectionKey
import com.music.bitchord.ui.isDeviceFile
import com.music.bitchord.ui.screens.EqualizerPresetPage
import com.music.bitchord.ui.screens.SettingsChoicePage
import com.music.bitchord.ui.components.SpotifyImportAlert
import com.music.bitchord.ui.components.SpotifyMatchSheet
import com.music.bitchord.ui.screens.WearOsScreen
import com.music.bitchord.ui.components.clearQueueWithUndo
import com.music.bitchord.ui.components.removeQueueRowWithUndo
import com.music.bitchord.ui.screens.DriveBackupAlertsHost
import com.music.bitchord.ui.screens.DriveBackupPages
import com.music.bitchord.ui.screens.isDriveRoute
import com.music.bitchord.ui.screens.IntegrationAsk
import com.music.bitchord.ui.screens.IntegrationPages
import com.music.bitchord.ui.screens.label
import com.music.bitchord.ui.screens.TransferPage
import com.music.bitchord.ui.screens.DiscordDialog
import com.music.bitchord.ui.screens.DiscordDialogHost
import com.music.bitchord.ui.screens.DiscordScreen
import com.music.bitchord.ui.screens.EqualizerScreen
import com.music.bitchord.ui.screens.HistoryScreen
import com.music.bitchord.ui.screens.rememberFolderItems
import com.music.bitchord.ui.screens.LibraryBackupBanner
import com.music.bitchord.ui.screens.LibraryReplayEntry
import com.music.bitchord.ui.screens.libraryAlbumItems
import com.music.bitchord.ui.screens.libraryDeviceItems
import com.music.bitchord.ui.screens.libraryLinks
import com.music.bitchord.ui.screens.CACHE_FOLDER_BROWSE_ID
import com.music.bitchord.ui.screens.DjScreen
import com.music.bitchord.ui.screens.ListenTogetherScreen
import com.music.bitchord.ui.screens.PartyServerEditor
import com.music.bitchord.ui.screens.SignatureApiEditor
import com.music.bitchord.ui.screens.SettingsScreen
import com.music.bitchord.ui.screens.labelRes
import com.music.bitchord.ui.components.shown
import com.music.bitchord.ui.components.GlobalProxyEditorAlert
import com.music.bitchord.ui.components.SourceProxyEditorAlert
import com.music.bitchord.ui.screens.SourceEditorAlert
import com.music.bitchord.ui.screens.SourcesScreen
import com.music.bitchord.data.sources.TrackMatcher
import com.music.bitchord.ui.screens.SpotifyCanvasAuthScreen
import com.music.bitchord.data.spotify.SPOTIFY_PAGE_PREFIX
import com.music.bitchord.playback.AudioCache
import com.music.bitchord.playback.LinkRequest
import com.music.bitchord.playback.MusicLink
import com.music.bitchord.playback.OriginalVersion
import com.music.bitchord.playback.PlayerDeepLink
import com.music.bitchord.playback.QueueBuilder
import com.music.bitchord.playback.QueueCoordinator
import com.music.bitchord.playback.QueueCoordinator.asQueueEntry
import com.music.bitchord.playback.QueueShuffle
import com.music.bitchord.playback.QueueSource
import com.music.bitchord.playback.cast.CastController
import com.music.bitchord.data.model.QueueTier
import com.music.bitchord.playback.autoplayEnabledFor
import com.music.bitchord.playback.autoplaySectionStart
import com.music.bitchord.playback.beginRadioQueue
import com.music.bitchord.playback.commitRadioQueue
import com.music.bitchord.playback.fromAutoplay
import com.music.bitchord.playback.hasYouTubeOriginal
import com.music.bitchord.playback.loadAutoplayTracks
import com.music.bitchord.playback.playSongs
import com.music.bitchord.playback.BoundedQueuePlanner
import com.music.bitchord.playback.playBoundedContext
import com.music.bitchord.playback.contextEntryKey
import com.music.bitchord.playback.toMediaItem
import com.music.bitchord.playback.toSong
import com.music.bitchord.playback.toDirectYouTubeMediaItem
import com.music.bitchord.playback.toggleAutoplay
import com.music.bitchord.playback.toggleShuffle
import com.music.bitchord.playback.upgradeQuality
import com.music.bitchord.playback.revertToOriginal
import com.music.bitchord.playback.swapToVersion
import com.music.bitchord.playback.smart.VersionAudioAligner
import com.music.bitchord.download.DownloadSession
import com.music.bitchord.download.DownloadStore
import com.music.bitchord.download.MediaTagger
import com.music.bitchord.download.MetadataRepair
import com.music.bitchord.download.DownloadTarget
import com.music.bitchord.download.Downloads
import com.music.bitchord.ui.components.BrowseActionsMenu
import com.music.bitchord.ui.components.BrowseTarget
import com.music.bitchord.ui.components.ConfirmationAlert
import com.music.bitchord.ui.components.CornerReveal
import com.music.bitchord.ui.components.DjAskMenu
import com.music.bitchord.ui.components.keepHeightUnderKeyboard
import dev.auden.dj.DjSession
import dev.auden.dj.DjUiState
import com.music.bitchord.ui.player.DjNowPlayingScreen
import com.music.bitchord.ui.components.InfoAlert
import com.music.bitchord.ui.components.DeleteRequest
import com.music.bitchord.ui.components.FrostedDeleteConfirm
import com.music.bitchord.ui.components.FrostedExportPicker
import com.music.bitchord.ui.components.MetadataRepairDialog
import com.music.bitchord.ui.components.YtSyncRowState
import com.music.bitchord.ui.icons.SfIcons
import com.music.bitchord.ui.components.DownloadManagerPage
import com.music.bitchord.ui.components.PlaylistPickerSheet
import com.music.bitchord.data.spotify.realPlaylists
import com.music.bitchord.ui.components.ReorderPlaylistPage
import com.music.bitchord.ui.components.LongPressOrigin
import com.music.bitchord.ui.components.MenuAnchor
import com.music.bitchord.ui.components.menuAnchor
import com.music.bitchord.ui.components.IosMenuPopover
import com.music.bitchord.ui.components.SongActionsMenu
import com.music.bitchord.ui.components.HeldContextMenu
import com.music.bitchord.ui.components.HeldItem
import androidx.media3.session.MediaController
import com.music.bitchord.playback.QualityUpgrade
import com.music.bitchord.playback.rememberMediaController
import com.music.bitchord.playback.rememberPlayerState
import com.music.bitchord.playback.setQueueDragActive
import com.music.bitchord.ui.MainViewModel
import com.music.bitchord.ui.SearchSource
import com.music.bitchord.ui.components.BottomFadeScrim
import com.music.bitchord.ui.components.TopFadeBlur
import com.music.bitchord.ui.components.FloatingBarsTapGuard
import com.music.bitchord.ui.components.BottomTab
import com.music.bitchord.ui.components.FLOATING_BAR_MAX_WIDTH
import com.music.bitchord.ui.components.FloatingBottomBar
import com.music.bitchord.ui.components.GlassNavBar
import com.music.bitchord.ui.components.floatingtabbar.rememberFloatingTabBarScrollConnection
import com.music.bitchord.ui.components.FrostedTopBar
import com.music.bitchord.ui.components.LastfmLoginAlert
import com.music.bitchord.ui.components.LocalAppBackdrop
import com.music.bitchord.ui.components.backdrop.backdrops.LayerBackdrop
import com.music.bitchord.ui.components.backdrop.backdrops.layerBackdrop
import com.music.bitchord.ui.components.backdrop.backdrops.rememberLayerBackdrop
import com.music.bitchord.ui.components.backdrop.backdrops.rememberSnapshotBackdrop
import com.music.bitchord.ui.components.backdrop.backdrops.snapshotBackdropSource
import com.music.bitchord.ui.components.isGlassSupported
import com.music.bitchord.data.sources.SourceConfig
import com.music.bitchord.data.sources.SourceKind
import com.music.bitchord.data.sources.SourceRegistry
import com.music.bitchord.ui.components.ChoiceAlert
import com.music.bitchord.ui.components.ListenBrainzTokenAlert
import com.music.bitchord.ui.components.ResonanceLoginDialog
import com.music.bitchord.ui.components.MiniPlayer
import com.music.bitchord.ui.components.QueueActionNotice
import com.music.bitchord.ui.components.QueueActionNoticeHost
import com.music.bitchord.ui.components.TopBarAccountButton
import com.music.bitchord.ui.screens.SegmentedControl
import com.music.bitchord.ui.components.SearchField
import com.music.bitchord.sharedui.resources.Res as SharedRes
import com.music.bitchord.sharedui.resources.search_hint
import com.music.bitchord.sharedui.resources.search_addons_hint
import com.music.bitchord.sharedui.resources.search_library_hint
import com.music.bitchord.ui.components.TopBarDownloadButton
import com.music.bitchord.ui.components.optimizedHazeEffect
import com.music.bitchord.ui.components.topBarContentPadding
import com.music.bitchord.ui.components.topBarHeight
import com.music.bitchord.ui.components.TopBarContentHeight
import com.music.bitchord.ui.components.AppLanguageDialog
import com.music.bitchord.ui.components.TranslationLanguageDialog
import com.music.bitchord.ui.components.LyricsSourcesDialog
import com.music.bitchord.ui.components.ServerEditorHost
import com.music.bitchord.ui.screens.SettingsCategory
import com.music.bitchord.ui.update.UpdateActions
import com.music.bitchord.ui.update.UpdateScreen
import com.music.bitchord.ui.icons.UpdateIcon
import com.music.bitchord.ui.components.WebDavConflictAlert
import com.music.bitchord.ui.components.FieldConfig
import com.music.bitchord.ui.icons.BitChordIcons
import androidx.media3.common.Player
import com.music.bitchord.data.YtMusicRepository
import com.music.bitchord.data.TopPicks
import com.music.bitchord.data.model.TopPick
import com.music.bitchord.data.model.TopPickKind
import com.music.bitchord.data.model.TopPickMood
import com.music.bitchord.ui.screens.MoodGridPage
import com.music.bitchord.ui.components.AudioOutputMenu
import com.music.bitchord.ui.components.AudioOutputMenuWidth
import com.music.bitchord.ui.player.AudioOutputAction
import com.music.bitchord.ui.player.AudioOutputMenuState
import com.music.bitchord.ui.player.LyricsProviderMenuState
import com.music.bitchord.ui.player.NowPlayingScreen
import com.music.bitchord.ui.screens.playereditor.PlayerEditorOption
import com.music.bitchord.ui.screens.playereditor.PlayerEditorScreen
import com.music.bitchord.ui.screens.playereditor.PlayerEditorZone
import com.music.bitchord.ui.screens.playereditor.rememberPlayerPreviewData
import com.music.bitchord.ui.player.MixViewRequest
import com.music.bitchord.ui.player.MusicVideoEngine
import com.music.bitchord.ui.player.PlayerSheetMotion
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.window.DialogWindowProvider
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.Density
import androidx.compose.material3.SheetState
import androidx.compose.material3.SheetValue
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.IntOffset
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.ui.layout.onSizeChanged
import com.music.bitchord.ui.player.LocalPlayerDock
import com.music.bitchord.ui.player.PlayerDock
import com.music.bitchord.ui.screens.DetailScreen
import com.music.bitchord.ui.screens.sortedForDetail
import com.music.bitchord.ui.screens.ExploreScreen
import com.music.bitchord.ui.screens.LocalFolder
import com.music.bitchord.ui.screens.LocalFolderState
import com.music.bitchord.ui.screens.LocalFolderTab
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.ui.graphics.vector.ImageVector
import com.music.bitchord.ui.screens.localizedLabel
import com.music.bitchord.data.LocalGroups
import com.music.bitchord.data.sortedForLibrary
import com.music.bitchord.data.OfflinePlaylists
import com.music.bitchord.data.toGroup
import com.music.bitchord.data.settings.DownloadsSource
import com.music.bitchord.data.settings.LibraryViewType
import com.music.bitchord.data.settings.LocalMusicSort
import com.music.bitchord.ui.screens.HomeScreen
import com.music.bitchord.ui.screens.LibraryGridPage
import com.music.bitchord.ui.screens.LibraryListPage
import com.music.bitchord.ui.screens.LibraryOtherPage
import com.music.bitchord.ui.screens.OTHER_SHELVES
import com.music.bitchord.ui.screens.LibraryEditing
import com.music.bitchord.ui.screens.LibraryEditMode
import com.music.bitchord.ui.screens.LibraryScreen
import com.music.bitchord.ui.screens.MoodGenrePlaylistsScreen
import com.music.bitchord.ui.screens.SearchScreen
import com.music.bitchord.data.settings.SongSort
import com.music.bitchord.ui.onboarding.OnboardingScreen
import com.music.bitchord.ui.festive.DiwaliGate
import com.music.bitchord.ui.festive.DiwaliGreetingScreen
import com.music.bitchord.ui.replay.ReplayScreen
import com.music.bitchord.ui.replay.cards
import com.music.bitchord.ui.replay.ReplayStoryPage
import com.music.bitchord.ui.replay.rememberReplayState
import com.music.bitchord.ui.theme.BitChordTheme
import com.music.bitchord.ui.theme.rememberArtworkPalette
import com.music.bitchord.data.canvas.AppleArtistArtRepository
import com.music.bitchord.data.canvas.keyColors
import com.music.bitchord.ui.theme.SystemBarIcons
import com.music.bitchord.ui.utils.guardSheetFromContentTouches
import com.music.bitchord.ui.utils.rememberIosOverscrollFactory
import com.music.bitchord.ui.performance.resolvePerformanceRefreshRate
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.materials.ExperimentalHazeMaterialsApi
import dev.chrisbanes.haze.materials.HazeMaterials
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import java.util.Locale
import dev.auden.metadata.ui.reopen

/** A full first screen of a native YouTube Music radio before AutoPlay tops it up. */
/** How much of an artist page's header scrolls away before the top fade begins. */
/** What the player sheet is handed when the DJ is asked for with nothing loaded: only its own screen shows. */
private val DjPendingSong = Song(videoId = "dj:pending", title = "", artist = "", thumbnailUrl = null)

/** How long the DJ's player takes to spread over the usual one from the DJ button's corner. */
private const val DJ_REVEAL_MS = 650

private const val TOP_FADE_START = 0.55f

/** How much of the header's height the fade takes to reach full strength. */
private const val TOP_FADE_RAMP = 0.3f

private const val INITIAL_RADIO_TRACKS = 24

/**
 * [shown] keeps [page]'s own order: every entry is the page's, in the page's
 * sequence, though a search may have left some out. A sort breaks that, and
 * then the page snapshot can't stand in for the list on screen (#1141).
 */
internal fun inPageOrder(shown: List<String>, page: List<String>): Boolean {
    val rest = page.iterator()
    return shown.all { key -> rest.asSequence().any { it == key } }
}

/**
 * The tracks a release page's own menu can act on as they stand: all of them
 * once the page has loaded its last page, none while a continuation is still
 * to come. None makes the menu fetch the whole list itself, so Download, Play
 * Next and Add to Queue never stop at however far the page had scrolled in
 * (#1178).
 */
internal fun <T> loadedWhole(songs: List<T>, continuation: String?): List<T> =
    if (continuation == null) songs else emptyList()

/** The Library page's content: Auden's own, with no shelf read from an account. */
private val LOCAL_LIBRARY = UiState.Success(com.music.bitchord.data.model.LibraryPage(emptyList(), emptyList(), emptyList()))

class MainActivity : AppCompatActivity() {
    /** An alert comes out of what was pressed to open it, whatever that was. */
    override fun dispatchTouchEvent(event: android.view.MotionEvent): Boolean {
        com.music.bitchord.ui.components.PressOrigin.follow(event)
        return super.dispatchTouchEvent(event)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Before the composition, so a cold launch from a widget's artwork has
        // the request already standing by the time BitChordApp first reads it.
        PlayerDeepLink.consume(intent)
        JamInviteLink.consume(intent)
        // Likewise for a link tapped or shared from another app — see [MusicLink].
        MusicLink.consume(intent)
        // A computer's link, asked about and never followed on its own. Not on a rebuilt activity, whose intent is old.
        if (savedInstanceState == null) dev.auden.connect.ui.LinkFlow.consume(this, intent)
        setContent {
            val theme by AppSettings.themeMode.collectAsStateWithLifecycle()
            val appFont by AppSettings.appFont.collectAsStateWithLifecycle()
            val appFontBold by AppSettings.appFontBold.collectAsStateWithLifecycle()
            val highPerformance by AppSettings.highPerformanceMode.collectAsStateWithLifecycle()
            val iosOverscrollFactory = rememberIosOverscrollFactory()
            val performanceRefreshRate by AppSettings.performanceRefreshRate.collectAsStateWithLifecycle()
            val composeView = LocalView.current
            LaunchedEffect(highPerformance, performanceRefreshRate, composeView) {
                applyPerformanceMode(highPerformance, performanceRefreshRate, composeView)
            }
            val darkTheme = when (theme) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            com.music.bitchord.ui.components.VoiceDictationHost {
            BitChordTheme(darkTheme = darkTheme, font = appFont, boldFont = appFontBold) {
                // The glass surfaces sample this layer, and a layer records only
                // what is drawn into it — which, for BitChord, is a page that
                // paints no background of its own. Everywhere a page is not
                // showing artwork the recording is transparent, so the glass had
                // nothing to blur there and you saw straight through it to the
                // sharp page underneath: album art came through the bar blurred
                // and text came through it untouched. The window's background is
                // the floor the pages have always been drawn against, so it is
                // laid down here too and the recording is opaque like the screen.
                val windowBackground = MaterialTheme.colorScheme.background
                val paintBackdrop: ContentDrawScope.() -> Unit = remember(windowBackground) {
                    {
                        drawRect(windowBackground)
                        drawContent()
                    }
                }
                val appBackdrop = rememberLayerBackdrop(onDraw = paintBackdrop)
                CompositionLocalProvider(
                    com.music.bitchord.ui.components.LocalPinnedTitleHost provides com.music.bitchord.ui.components.AppPinnedTitleHost,
                    LocalOverscrollFactory provides iosOverscrollFactory,
                    LocalAppBackdrop provides appBackdrop,
                    com.music.bitchord.ui.components.LocalSignInBannerBackground provides { m, motion ->
                        com.music.bitchord.ui.components.SignInBannerBackground(m, motion)
                    },
                    com.music.bitchord.ui.screens.LocalReplayBannerBackground provides { m, motion ->
                        com.music.bitchord.ui.components.SignInBannerBackground(m, motion, forceDark = true, doubled = true)
                    },
                    com.music.bitchord.ui.components.LocalSongSelection provides AppSongSelection,
                ) {
                // The window's width, measured rather than asked for.
                //
                // `Configuration.screenWidthDp` is the wrong question here: in a
                // freeform or desktop window it can report the display rather
                // than the window it is actually in, and it lands a beat late
                // when that window is dragged. The layout downstream splits in
                // two on the strength of this number and sizes both halves from
                // it, so a stale one is a player pane sized for a window that no
                // longer exists and a page squeezed to a sliver to pay for it.
                // A measured constraint cannot be stale — it is the very width
                // the split is about to be laid out in.
                // Once per launch: saved with the instance, so a rotation does not play it again. The app is composed
                // under it from just after the video's first frame (see LaunchSplash), so it is ready when the splash goes.
                var splashing by rememberSaveable { mutableStateOf(true) }
                // The app's first composition is built in steps under the splash: set when the last one is in and drawn.
                var appSettled by remember { mutableStateOf(false) }
                // The splash's way out comes up to the app: 0 when it starts, 1 when the app stands as it is. Resting at 1.
                val splashReveal = remember { androidx.compose.animation.core.Animatable(1f) }
                // From the first frame of the way out until the splash is gone, not only while the reveal runs: at its end the app
                // would drop under the splash for a frame, and the last frame of the video would flash.
                var wayOutStarted by remember { mutableStateOf(false) }
                // (Read through a derived state: only its flips recompose this, not every frame of the reveal.)
                val revealMoving by remember { androidx.compose.runtime.derivedStateOf { splashReveal.value < 1f } }
                if (revealMoving) wayOutStarted = true
                val appOverSplash = splashing && wayOutStarted
                var appStarted by rememberSaveable { mutableStateOf(false) }
                // Once, on the first launch after the update that brought it; never on a fresh install.
                var welcoming by rememberSaveable { mutableStateOf(AppSettings.shouldShowWelcome(this@MainActivity)) }
                // The app's first composition holds the screen for a couple of seconds, so it is not done while the
                // splash or the welcome is playing: it starts when the welcome is dismissed, and the welcome stays
                // up until it is in, then fades away over a finished app.
                var welcomeDone by rememberSaveable { mutableStateOf(false) }
                // Once, after the update that merged the device folders into Downloads; never on a fresh install.
                var libraryNotice by rememberSaveable { mutableStateOf(AppSettings.shouldShowLibraryNotice(this@MainActivity)) }
                androidx.compose.runtime.LaunchedEffect(welcomeDone) {
                    if (!welcomeDone) return@LaunchedEffect
                    repeat(4) { androidx.compose.runtime.withFrameNanos { } }
                    welcoming = false
                }
                androidx.compose.foundation.layout.Box(Modifier.fillMaxSize()) {
                    if ((welcomeDone || !welcoming) && (!splashing || appStarted)) {
                        // With no internet for real, the app gives up a strip at the top to a banner, and its corners round.
                        // It is always laid out this way, the strip closed while there is a connection, so the app is the same
                        // composition with and without the banner.
                        val noInternet by dev.auden.offline.OfflineMode.disconnected.collectAsStateWithLifecycle()
                        val bannerOpen by androidx.compose.animation.core.animateFloatAsState(
                            targetValue = if (noInternet) 1f else 0f,
                            animationSpec = androidx.compose.animation.core.tween(320, easing = FastOutSlowInEasing),
                            label = "no internet banner",
                        )
                        val bannerDensity = androidx.compose.ui.platform.LocalDensity.current
                        val statusTop = WindowInsets.statusBars.getTop(bannerDensity)
                        val bodyPx = with(bannerDensity) { NO_INTERNET_BODY.toPx() }
                        val stripPx = (statusTop + bodyPx) * bannerOpen
                        // Not the whole status bar is hidden under the banner: what is left is the gap between the rounded edge and the bars.
                        val shiftPx = Math.round(((statusTop - with(bannerDensity) { NO_INTERNET_GAP.toPx() }).coerceAtLeast(0f)) * bannerOpen)
                        val corner = NO_INTERNET_CORNER * bannerOpen
                        // While the splash is up the app is composed but must not be seen by a screen reader.
                        Box(
                            Modifier
                                .fillMaxSize()
                                // While it comes up the app is drawn over the splash (the video's surface is behind the
                                // window and cannot fade), and under it the rest of the time.
                                .zIndex(if (appOverSplash) 1f else 0f)
                                // As the splash goes the app comes up to it from further in: a little larger and out of
                                // focus, settling to its size. Nothing at all once it has (and while the splash is still up).
                                .graphicsLayer {
                                    val p = splashReveal.value
                                    if (p < 1f) {
                                        alpha = p
                                        val k = com.music.bitchord.ui.splash.APP_SCALE_FROM
                                        val scale = k - (k - 1f) * p
                                        scaleX = scale
                                        scaleY = scale
                                        val r = com.music.bitchord.ui.splash.APP_BLUR_FROM_DP * (1f - p) * density
                                        if (r > 0.5f && android.os.Build.VERSION.SDK_INT >= 31) {
                                            renderEffect = androidx.compose.ui.graphics.BlurEffect(r, r, androidx.compose.ui.graphics.TileMode.Clamp)
                                        }
                                    }
                                }
                                .then(if (splashing) Modifier.clearAndSetSemantics { } else Modifier),
                        ) {
                            // Behind the app, reaching down past its rounded corners: they are cut out of the banner's colour.
                            if (bannerOpen > 0f) Box(
                                Modifier
                                    .align(Alignment.TopCenter)
                                    .fillMaxWidth()
                                    .height(with(bannerDensity) { stripPx.toDp() } + corner)
                                    .background(com.music.bitchord.ui.components.accentColor()),
                            )
                            Box(
                                Modifier
                                    .fillMaxSize()
                                    .padding(top = with(bannerDensity) { stripPx.toDp() })
                                    .clip(androidx.compose.foundation.shape.RoundedCornerShape(topStart = corner, topEnd = corner))
                                    .layout { measurable, constraints ->
                                        // Laid out as a screen as tall as it was, its status bar above the cut: what is drawn
                                        // under the banner is the part of the app that the banner already stands for.
                                        val placeable = measurable.measure(
                                            constraints.copy(
                                                minHeight = constraints.maxHeight + shiftPx,
                                                maxHeight = constraints.maxHeight + shiftPx,
                                            ),
                                        )
                                        layout(constraints.maxWidth, constraints.maxHeight) { placeable.place(0, -shiftPx) }
                                    },
                            ) {
                                BoxWithConstraints(Modifier.fillMaxSize()) {
                                    BitChordApp(
                                        stagedStart = splashing,
                                        onStartSettled = { appSettled = true },
                                        darkTheme = darkTheme,
                                        windowWidth = maxWidth,
                                        windowHeight = maxHeight,
                                        appBackdrop = appBackdrop,
                                    )
                                }
                            }
                            if (bannerOpen > 0f) {
                                val accent = com.music.bitchord.ui.components.accentColor()
                                val onAccent = if (accent.luminance() > 0.5f) Color.Black else Color.White
                                Row(
                                    Modifier
                                        .align(Alignment.TopCenter)
                                        .fillMaxWidth()
                                        .height(with(bannerDensity) { stripPx.toDp() })
                                        .clipToBounds()
                                        .padding(top = with(bannerDensity) { statusTop.toDp() }),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center,
                                ) {
                                    Icon(
                                        com.music.bitchord.ui.icons.SfIcons.CloudOff,
                                        contentDescription = null,
                                        tint = onAccent,
                                        modifier = Modifier.size(15.dp),
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        stringResource(R.string.no_internet_banner),
                                        color = onAccent,
                                        fontSize = 12.sp,
                                        fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }
                    androidx.compose.animation.AnimatedVisibility(
                        visible = welcoming && appStarted,
                        enter = androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(420)),
                        exit = androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(300)),
                    ) {
                        com.music.bitchord.ui.welcome.WelcomeScreen(playing = !splashing, onDone = {
                            AppSettings.markWelcomeSeen()
                            welcomeDone = true
                        })
                    }
                    if (libraryNotice && !welcoming && !splashing && appStarted) {
                        com.music.bitchord.ui.components.LibraryNotice(onDone = { libraryNotice = false })
                    }
                    if (splashing) {
                        com.music.bitchord.ui.splash.LaunchSplash(
                            dark = darkTheme,
                            appReady = appSettled,
                            reveal = splashReveal,
                            onStatic = { appStarted = true },
                            onDone = { splashing = false },
                        )
                    }
                }
                }
            }
            }
        }
    }

    /**
     * The volume keys move the DAC's own volume while direct USB output owns
     * it: Android's music stream no longer reaches that DAC, so the system
     * volume would change nothing anyone hears. Handled here rather than left
     * to the media session so the app's own HUD answers instead of Android's
     * remote-volume panel; in the background the session takes them. A sheet
     * in a window of its own asks the same through [DacVolumeKeys].
     */
    override fun dispatchKeyEvent(event: KeyEvent): Boolean =
        handleDacVolumeKey(event) || super.dispatchKeyEvent(event)

    /**
     * Requests a window refresh rate without forcing a display mode or
     * resolution. Android may still lower it for temperature, battery state or
     * hardware limits, which is why Settings describes this as a preference.
     */
    private fun applyPerformanceMode(enabled: Boolean, refreshRate: Int, composeView: View) {
        val supportedRefreshRate = composeView.display.resolvePerformanceRefreshRate(refreshRate)
        window.attributes = window.attributes.apply {
            preferredRefreshRate = if (enabled) supportedRefreshRate.toFloat() else 0f
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            window.setFrameRatePowerSavingsBalanced(!enabled)
            composeView.requestedFrameRate = if (enabled) {
                supportedRefreshRate.toFloat()
            } else {
                View.REQUESTED_FRAME_RATE_CATEGORY_DEFAULT
            }
        }
    }

    /**
     * The other half of the relay. This activity is `singleTask`, so once it is
     * running a second tap on the widget does not rebuild anything — it arrives
     * here, and [onCreate] never runs again.
     */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // Replaces what getIntent() returns, so the extra this consumes is the
        // one that just arrived and not the one the task was started with.
        setIntent(intent)
        PlayerDeepLink.consume(intent)
        JamInviteLink.consume(intent)
        MusicLink.consume(intent)
        dev.auden.connect.ui.LinkFlow.consume(this, intent)
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalTransitionApi::class)
@Composable
private fun BitChordApp(
    darkTheme: Boolean,
    /** The width of the window this is laid out in — see the call site. */
    windowWidth: Dp,
    /**
     * The window's height, measured the same way and for the same reason as
     * [windowWidth] — and needed alongside it for exactly one thing: telling
     * a portrait window apart from a landscape one. Width alone can't; a
     * big tablet's portrait width comfortably clears a phone's landscape
     * width, so the two-column player (see [landscapePlayerAvailable])
     * would fire in portrait too if it only ever asked about width.
     */
    windowHeight: Dp,
    appBackdrop: LayerBackdrop,
    /**
     * Whether the app opens under the launch splash. Its first composition is too much for one frame, and it lands
     * while the splash's video is still moving: so it is cut into steps, the page, then the top bar, then the bottom
     * bars, each on frames of its own (see [startStage]). False on every composition after the first launch's.
     */
    stagedStart: Boolean = false,
    /** Called once the steps above are all in and drawn: what the splash waits for before it dissolves. */
    onStartSettled: () -> Unit = {},
    viewModel: MainViewModel = viewModel(),
) {
    val context = LocalContext.current
    val startStage = com.music.bitchord.ui.rememberStartStage(stagedStart, onStartSettled)
    val clipboard = LocalClipboardManager.current
    val hazeState = remember { HazeState() }
    // Recording the backdrop layer costs a draw pass, so it only runs when a
    // liquid-glass surface (the nav bar or artwork-page back button) can sample it.
    val glassActive = isGlassSupported()
    // "Reduce dynamic blur" keeps the glass bar's *shape* — the folding
    // now-playing-and-tabs component is a layout, not an effect, and dropping
    // back to the two stacked bars would be answering a question about material
    // with a different screen. What it drops is the sampling: the surfaces fill
    // solid (see [Modifier.liquidGlass]) and the whole-page layer recording
    // below goes with them, which is the part that costs a draw pass.
    val reduceDynamicBlur by AppSettings.reduceDynamicBlur.collectAsStateWithLifecycle()
    val glassSamplesBackdrop = glassActive && !reduceDynamicBlur
    // What folds [GlassNavBar] between its expanded and inline shapes. Held here
    // rather than inside the bar because the page's scroll is what drives it,
    // and the page is a sibling of the bar rather than a child.
    // Apple Music folds its bar after only a little scrolling: 12dp rather than the library's 50.
    val navBarScroll = rememberFloatingTabBarScrollConnection(scrollThreshold = 90.dp)
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    // Explore loads the first time it's shown, not at launch beside Home.
    LaunchedEffect(selectedTab) {
        if (selectedTab == TAB_EXPLORE) viewModel.onExploreShown()
    }
    /**
     * Whether the player's sheet is up. The player is always a full-screen
     * take-over raised over the page, on every window size — the library
     * stays full-screen behind a mini player rather than losing a lane to a
     * permanent pane.
     */
    var showNowPlaying by remember { mutableStateOf(false) }
    // The DAC's own volume while direct USB output owns it; the full player
    // has its own bar for that, so the HUD stays out of its way.
    androidx.compose.runtime.SideEffect { VolumeHud.suppressed = showNowPlaying }
    DisposableEffect(showNowPlaying) {
        com.music.bitchord.ui.components.AppMixCoverVideos.hold("player", showNowPlaying)
        onDispose { com.music.bitchord.ui.components.AppMixCoverVideos.hold("player", false) }
    }
    // The Top Picks and mood artwork loop forever; nobody sees it with the
    // app in the background or Now Playing pulled up over the page.
    val appForeground = com.music.bitchord.ui.rememberIsForeground()
    val artworkMotion = appForeground && !showNowPlaying
    // Top Picks turns over each hour; coming back to the app after a
    // turn-over is an open too.
    LaunchedEffect(appForeground) {
        if (appForeground) viewModel.refreshTopPicksIfStale()
    }
    // Playlists marked "Keep updated" are read from their source each time the app is opened.
    val appContext = androidx.compose.ui.platform.LocalContext.current.applicationContext
    LaunchedEffect(appForeground) {
        if (appForeground) {
            kotlinx.coroutines.delay(6_000)
            dev.auden.transfer.PlaylistAutoRefresh.runIfDue(appContext)
            // And the photos of the artists of what can be played offline, kept for seeing them with no connection.
            dev.auden.offline.ArtistPhotoStore.syncIfDue(appContext)
        }
    }
    // The library kept in step with YouTube Music, for whoever turned that on: on opening the app, and while it is open.
    LaunchedEffect(appForeground) {
        while (appForeground) {
            kotlinx.coroutines.delay(8_000)
            dev.auden.ytmusic.YtMusicSync.runIfDue()
            kotlinx.coroutines.delay(30 * 60_000L)
        }
    }
    // Where the two ends of opening and closing the player meet: the mini
    // player's cover reports itself here, the sheet its offset, and the player
    // flies its artwork between them — see [PlayerDock].
    val playerDock = remember { PlayerDock() }
    // Who moves the player sheet when the app does rather than M3: a tap's
    // open, the pull up from the mini player, and every close — see
    // [PlayerSheetMotion].
    val playerSheetScope = rememberCoroutineScope()
    val playerSheetMotion = remember {
        PlayerSheetMotion(
            scope = playerSheetScope,
            dock = playerDock,
            shown = { showNowPlaying },
            setShown = { showNowPlaying = it },
        )
    }
    playerSheetMotion.windowInfo = LocalWindowInfo.current
    com.music.bitchord.ui.components.FramePace(com.music.bitchord.ui.components.Rest.SYSTEM) {
        playerSheetMotion.holding || playerSheetMotion.leaving
    }
    DisposableEffect(playerSheetMotion) {
        com.music.bitchord.ui.player.AmbientMotion.playerMoves = { playerSheetMotion.holding || playerSheetMotion.leaving }
        onDispose { com.music.bitchord.ui.player.AmbientMotion.playerMoves = { false } }
    }
    // Whether a portrait player fully up has the page covered. Derived, so the
    // page's draw below hears when that flips rather than on every frame of the
    // sheet's travel: read straight off the fraction, each of those frames
    // redrew the page's whole window behind the player, glass and blurs and all.
    // The player sheet's content box, for the morph's glass to know where the player stands on screen.
    val playerSheetBox = remember { arrayOfNulls<LayoutCoordinates>(1) }
    val coveredByPlayer by remember {
        derivedStateOf {
            // The sheet's real place, not the morph's fraction: a finger sliding the player down shows the page.
            val sliding = !playerSheetMotion.holding && (playerSheetMotion.position().takeUnless { it.isNaN() } ?: 0f) > 0.5f
            // Nor while the app moves it (the morph): the page shows round the player from its first frame.
            showNowPlaying && playerDock.attached && playerDock.openFraction() >= 1f && !sliding && !playerSheetMotion.holding
        }
    }
    // "Reduce animation" keeps the player as it always was: M3's own slide up
    // and down, its own scrim and window animations, no pull from the mini
    // player and no artwork flying between the two. Everything below that
    // takes part in the docking asks for [activeDock] / this, never for the
    // dock or the motion directly.
    val reducePlayerMotion by AppSettings.reduceAnimation.collectAsStateWithLifecycle()
    val activeDock = playerDock.takeIf { !reducePlayerMotion }
    // How the app takes the player down, whatever for: a back press, or a page
    // opened from inside it. Set straight to false, the sheet left in one frame
    // on its window's own exit animation — the old fast drop, with a copy of the
    // artwork slipping down out of the mini player's cover after it.
    val dismissPlayer: () -> Unit = {
        if (reducePlayerMotion) showNowPlaying = false else playerSheetMotion.close()
    }
    // The far end of the relay from a widget's artwork. Cleared here rather than
    // where it was set, so the request is spent by being served — see
    // [PlayerDeepLink.handled]. The sheet itself is gated on there being a track,
    // so on a cold launch this simply arms it and it opens as the controller
    // connects.
    val openPlayerRequested by PlayerDeepLink.pending.collectAsStateWithLifecycle()
    LaunchedEffect(openPlayerRequested) {
        if (openPlayerRequested) {
            showNowPlaying = true
            PlayerDeepLink.handled()
        }
    }
    /**
     * What the in-app browser is open for, or null while it is closed —
     * signing in, or picking a channel in YouTube Music's own Accounts list.
     */
    var webSession by remember { mutableStateOf<WebSessionMode?>(null) }
    // Replay: the page (a route on the back stack — see [AppNavigator]), the
    // stories over it, and the share alert over those. Closing one has to
    // reveal what it was opened from.
    // Library cards use the same Replay page as every other entry point, but
    // category cards ask it to start at their matching ranked section.
    var replayLandingPage by rememberSaveable { mutableStateOf(ReplayStoryPage.INTRO) }
    var replayStory by rememberSaveable { mutableStateOf<ReplayStoryPage?>(null) }
    var showReplayShare by rememberSaveable { mutableStateOf(false) }
    /** Which story card the share sheet is for, or null for the whole Replay. */
    var replaySharePage by rememberSaveable { mutableStateOf<ReplayStoryPage?>(null) }
    var showSpotifyCanvasAuth by remember { mutableStateOf(false) }
    // Offline mode, detected on its own: what needs the internet is not offered while it is on.
    val offlineNow = com.music.bitchord.ui.components.rememberOffline()
    // Back online, everything that was left to the device is read again.
    var wasOffline by remember { mutableStateOf(offlineNow) }
    LaunchedEffect(offlineNow) {
        if (wasOffline && !offlineNow) {
            viewModel.loadHome()
            viewModel.loadLibrary()
        } else if (!wasOffline && offlineNow) {
            // The connection went: Home is the device's own from this moment, not at the next pull.
            viewModel.loadHome()
        }
        wasOffline = offlineNow
    }

    // Hosted here rather than inside SourcesScreen so its frosted card has
    // something to blur: that screen is drawn inside the `hazeSource` subtree,
    // and a haze effect sampling the layer it is itself part of renders with no
    // background at all. Hosting it here also puts the scrim over the tab bar
    // and the mini player, like every other alert in the app.
    var editingSource by remember { mutableStateOf<SourceConfig?>(null) }
    var editingSourceProxy by remember { mutableStateOf<SourceConfig?>(null) }
    var showProxyEditor by remember { mutableStateOf(false) }
    var choosingSourceQuality by remember { mutableStateOf<SourceConfig?>(null) }
    /** An addon whose "Outdated addon" line was tapped; see [SourceConfig.needsAddonUpdate]. */
    var explainingOutdatedAddon by remember { mutableStateOf<SourceConfig?>(null) }
    var deleteRequest by remember { mutableStateOf<DeleteRequest?>(null) }
    var confirmJioSaavn by remember { mutableStateOf(false) }
    var confirmBitPerfect by remember { mutableStateOf<BitPerfectMode?>(null) }
    var confirmFixedVolume by remember { mutableStateOf(false) }
    /** An addon search row tapped while the quality setting skips its addon; see [AddonBlockedAlert]. */
    var blockedAddonSong by remember { mutableStateOf<com.music.bitchord.data.model.Song?>(null) }
    /** An addon a download just went ahead without, and why; see [SourceRegistry.addonsLeftOutOfDownloads]. */
    var addonLeftOutOfDownload by remember {
        mutableStateOf<Pair<String, SourceRegistry.DownloadExclusion>?>(null)
    }
    var editingPartyServer by remember { mutableStateOf(false) }
    var editingSignatureApi by remember { mutableStateOf(false) }
    var showLyricsSources by remember { mutableStateOf(false) }
    var showAppLanguage by remember { mutableStateOf(false) }
    var showTranslationLanguage by remember { mutableStateOf(false) }
    var showAccentPicker by remember { mutableStateOf(false) }
    var showAccountSelector by remember { mutableStateOf(false) }
    var showAccountSheet by remember { mutableStateOf(false) }
    // The account sheet stands on the page that was up when it opened, and screens opened from it are stacked on that page.
    var sheetOwnerKey by remember { mutableStateOf<Any?>(null) }
    var sheetOwnerDepth by remember { mutableIntStateOf(0) }
    val sheetProgress = remember { androidx.compose.animation.core.Animatable(0f) }
    var showListenBrainzLogin by remember { mutableStateOf(false) }
    var showLastfmLogin by remember { mutableStateOf(false) }
    var showResonanceLogin by remember { mutableStateOf(false) }
    var showWebDavEditor by remember { mutableStateOf(false) }
    var showSmbEditor by remember { mutableStateOf(false) }
    // Discord Rich Presence: its own page under Account & integrations (a
    // route), its own full-screen sign-in, and one slot for whichever of its
    // alerts is open. The alerts live out here rather than on the page because
    // their scrim has to cover the tab bar and mini player, which are drawn
    // after it.
    var showDiscordLogin by remember { mutableStateOf(false) }
    var showSpotifyLogin by remember { mutableStateOf(false) }
    var discordDialog by remember { mutableStateOf<DiscordDialog?>(null) }
    var songActions by remember { mutableStateOf<Song?>(null) }
    // The app's multi-selection of songs, and the menu its bar's ⋮ opens: a song's menu, for all of them.
    val songSelection = AppSongSelection
    var selectionMenuOpen by remember { mutableStateOf(false) }
    var selectionMenuAnchor by remember { mutableStateOf<Rect?>(null) }
    /** Asked before a selection is taken out of playlists, or its files off the device. */
    var selectionConfirm by remember { mutableStateOf<SelectionConfirm?>(null) }
    var showLyricsOffset by remember { mutableStateOf(false) }
    /**
     * Whether the track menu that is up was opened from the player.
     *
     * Its copy of the menu carries rows nothing else offers — a sleep timer,
     * the track log, share — and until now "opened from the player" and "the
     * player is on screen" were the same sentence, because the player was a
     * sheet and nothing else could be up behind it. On a tablet the player is
     * never *the* thing on screen: it is always beside whatever is, so the
     * question has to be answered by whoever opened the menu.
     */
    var menuFromPlayer by remember { mutableStateOf(false) }
    /** Whether the track menu was opened from the History screen. */
    var menuFromHistory by remember { mutableStateOf(false) }
    /**
     * The row or card that was held to open the track menu, or null when it
     * was opened any other way. Non-null turns that item into
     * [HeldContextMenu]; null hangs the menu off [songMenuAnchor] instead —
     * which is what the ⋮ on the very same row opens.
     */
    var songMenuOrigin by remember { mutableStateOf<HeldItem?>(null) }
    /** The ⋮ or ⋯ the track menu was opened from, for [IosMenuPopover] to hang off. */
    var songMenuAnchor by remember { mutableStateOf<Rect?>(null) }
    /**
     * A still of the player for its ⋯ menu to blur — see the player's sheet
     * below. Up here so the tap that opens the menu can ask for it: asked any
     * later, the picture is read back on a frame of the menu's spring.
     */
    val playerBackdrop = rememberSnapshotBackdrop()
    /**
     * The player live instead, while it is a full-screen Spotify Canvas: that
     * keeps playing under the ⋯ menu, and a still of it would freeze under the
     * panel. Recorded only while that is the case — see the player's sheet.
     */
    val livePlayerBackdrop = rememberLayerBackdrop(isCoarse = true)
    var playerLiveCanvas by remember { mutableStateOf(false) }
    /**
     * The same for a ⋮ or ⋯ menu over a page: a still of everything under it —
     * the page, its bars, the mini player — blurred under the panel. The
     * page's live haze, under a panel growing on a spring, was re-cut and
     * rescaled with it on every frame: the blur swam against the panel's
     * growth, and the whole page was rendered again for it each time.
     */
    val pageBackdrop = rememberSnapshotBackdrop()
    /** Holding a row anywhere but the player — the menu without the player's rows. */
    val openSongMenu: (Song) -> Unit = { song ->
        menuFromPlayer = false
        songMenuOrigin = LongPressOrigin.consume()
        songMenuAnchor = MenuAnchor.consume()
        songActions = song
    }
    /** Holding the navigation bar's player: the song's menu, with the song's card at the top of it. */
    val openPlayerBarMenu: (Song, Rect) -> Unit = { song, bounds ->
        menuFromPlayer = false
        songMenuOrigin = LongPressOrigin.heldBubble(bounds)
        songMenuAnchor = null
        songActions = song
    }
    // Whether the player's album/artist lookup (below, for the current track)
    // is still in flight — read by the long-press sheet so it can show a
    // loading row instead of the two just being absent while it waits.
    var linksLoading by remember { mutableStateOf(false) }
    // Which track the playlist picker is adding, or null when it's closed.
    // Separate from [songActions] so the menu can close behind it — the picker
    // is the next step, not a second sheet stacked on the first.
    var playlistTarget by remember { mutableStateOf<Song?>(null) }
    // The same picker over several songs at once: a selection, or a whole album or folder.
    var playlistTargets by remember { mutableStateOf<List<Song>>(emptyList()) }
    var offlinePlaylistTargets by remember { mutableStateOf<List<Song>>(emptyList()) }
    // The device playlist a cover is being picked for, and the picture picked, while it is framed.
    var coverPickTarget by rememberSaveable { mutableStateOf<String?>(null) }
    var croppingCover by remember { mutableStateOf<Pair<String, Uri>?>(null) }
    // The playlist whose name, cover and description are being edited, in the edit sheet.
    var editingList by remember { mutableStateOf<EditingList?>(null) }
    // The device playlist (browse id, name) whose cover is being made in the cover creator.
    var creatingCover by remember { mutableStateOf<Pair<String, String>?>(null) }
    val coverPicker = rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        val target = coverPickTarget
        coverPickTarget = null
        if (target != null && uri != null) croppingCover = target to uri
    }
    // The picker opened from the Library tab, where there is no track and
    // creating the playlist is the whole errand.
    var creatingPlaylist by remember { mutableStateOf(false) }
    // The place picked there; null keeps every option in the form.
    var newPlaylistOptions by remember { mutableStateOf<List<PlaylistPrivacy>?>(null) }
    // The Spotify row whose YouTube Music match is being corrected.
    var fixingSpotifyMatch by remember { mutableStateOf<Song?>(null) }
    // The same two, over the device's own playlists — for a track that is a
    // file on it, and for "New playlist" on Local Music's Playlists tab.
    var offlinePlaylistTarget by remember { mutableStateOf<Song?>(null) }
    var creatingOfflinePlaylist by remember { mutableStateOf(false) }
    var showSpotifyImportDialog by remember { mutableStateOf(false) }
    var showNewPlaylistTypes by remember { mutableStateOf(false) }
    // Where a Spotify import was asked to go, decided before its alert is opened.
    var spotifyImportPrivacy by remember { mutableStateOf<PlaylistPrivacy?>(null) }
    // Which album or playlist the collection menu is open on, or null when it
    // is shut. One slot for every surface that can open it — the shelves on
    // three tabs, the search rows, the artist page's carousels, the release
    // page's own overflow — because only one of them can be held at a time.
    var browseActions by remember { mutableStateOf<BrowseTarget?>(null) }
    /** The card held to open [browseActions] — see [songMenuOrigin]. */
    var browseMenuOrigin by remember { mutableStateOf<HeldItem?>(null) }
    /** The ⋯ [browseActions] was opened from — see [songMenuAnchor]. */
    var browseMenuAnchor by remember { mutableStateOf<Rect?>(null) }
    /** Rename asked for from the menu, which hands it on to a sheet holding only the form. */
    /** The playlist being rearranged, or null when the reorder page is shut. */
    var reorderTarget by remember { mutableStateOf<UserPlaylist?>(null) }
    /** Its entries as YouTube has them now — fetched fresh when the sheet opens. */
    var reorderEntries by remember { mutableStateOf<UiState<List<Song>>>(UiState.Loading) }
    var reorderSaving by remember { mutableStateOf(false) }
    /** An album or playlist: lifted when it was a hold, else hung off the ⋯ that was tapped. */
    val openBrowseMenu: (BrowseTarget) -> Unit = { target ->
        browseMenuOrigin = LongPressOrigin.consume()
        browseMenuAnchor = MenuAnchor.consume()
        browseActions = target
    }
    val autoplay by AppSettings.autoplay.collectAsStateWithLifecycle()
    val partyState by ListenTogether.state.collectAsStateWithLifecycle()
    // The same answer the playback service acts on, rather than a second one
    // derived here — see [autoplayEnabledFor]. Drawing the local preference in
    // a party made the toggle lie in both directions: a listener whose own
    // switch was on sat under "AutoPlay on" in a party that had it off, got no
    // suggestions, and pressing the button appeared to do nothing, because it
    // turned the party's setting on while the label already said so.
    val autoplayEnabled = autoplayEnabledFor(partyState, autoplay)
    val partyServerStatus by ListenTogether.serverConnectionState.collectAsStateWithLifecycle()
    val listenBrainzToken by AppSettings.listenBrainzToken.collectAsStateWithLifecycle()
    // Set each time the search tab is tapped, which SearchScreen uses as a
    // signal to focus the input field.
    var searchFocusRequested by remember { mutableStateOf(false) }
    val searchFieldFocus = remember { FocusRequester() }
    // Invalidates an in-flight radio lookup when a later play request wins.
    var playRequestGeneration by remember { mutableIntStateOf(0) }
    // Starting radio from the item already playing must not replace that media
    // item just to add UI metadata. This temporary label covers that seed; all
    // following radio items carry radioName in their MediaItem extras.
    var activeRadioSeed by remember { mutableStateOf<Pair<String, String>?>(null) }

    // The modal player owns light status glyphs and its own contrast scrim.
    // Every other surface follows the theme; Replay's page and stories remain
    // dark artwork either way. So is the welcome, drawn over all of it.
    val onboardingComplete by AppSettings.onboardingComplete.collectAsStateWithLifecycle()
    var onboardingAuthOrigin by rememberSaveable { mutableStateOf(false) }
    var onboardingSpotifyOrigin by rememberSaveable { mutableStateOf(false) }
    var confirmOnboardingBackup by remember { mutableStateOf(false) }
    var onboardingBackupStatus by remember { mutableStateOf<String?>(null) }
    var onboardingImportBusy by remember { mutableStateOf(false) }
    var onboardingRequestedMediaPermission by remember { mutableStateOf(false) }
    // Held through the slide away as well, so the glyphs don't turn dark over
    // the mesh while it is still on its way off the screen.
    val onboardingShown = remember { MutableTransitionState(!onboardingComplete) }
    onboardingShown.targetState = !onboardingComplete
    val onboardingVisible = onboardingShown.currentState || onboardingShown.targetState
    // The update page (from the top bar's icon, or once at launch) and "What's new" from Settings: both dark pages.
    var showUpdateDialog by remember { mutableStateOf(false) }
    var showWhatsNew by rememberSaveable { mutableStateOf(false) }

    // ---- Diwali (greeting once after the welcome, golden home wordmark) ----
    // Indian users only, by the device timezone alone, and only on Diwali
    // itself (see DiwaliGate). Asked again each time the app comes to the
    // front, so one left open overnight into the day still greets — and one
    // left open past it lets the gold go.
    // Auden: off. BitChord's own greeting and branding; the code stays so merges stay clean.
    // Auden: off. BitChord's own greeting and branding; the code stays so merges stay clean.
    val diwaliFestive = remember(appForeground) {
        AUDEN_FESTIVE_GREETINGS && DiwaliGate.isIndianTimezone() && DiwaliGate.isDiwaliDay()
    }
    var showDiwali by rememberSaveable { mutableStateOf(false) }
    var diwaliAutoShown by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(diwaliFestive, onboardingComplete) {
        if (diwaliFestive && onboardingComplete && !diwaliAutoShown) {
            diwaliAutoShown = true
            if (!AppSettings.diwaliGreetingShown.value) showDiwali = true
        }
    }

    // ---- Navigation ----
    // One back stack for every page: the routes pushed over the tabs, and the
    // album / artist / playlist pages interleaved with them — see
    // [AppNavigator]. Whatever was opened last is what is on screen, and back
    // (the gesture or the bar's button alike) undoes exactly that.
    val navigator = viewModel.navigator
    val detailStack by viewModel.detailStack.collectAsStateWithLifecycle()
    val topEntry = navigator.visibleEntry(detailStack.size)
    // An artist's open shelf is drawn by the artist page itself, so it is not a
    // route the page area switches to — only the shelf the page is showing.
    val artistShelfRoute = topEntry?.route as? AppRoute.ArtistShelf
    val visibleEntry = topEntry?.takeIf { artistShelfRoute == null }
    val detailActiveShelf = artistShelfRoute?.shelf
    /** The route on screen, or null when a release page or a tab is. */
    val route = visibleEntry?.route
    /**
     * The release page at the top of its stack, whether or not a route
     * covers it. Most things want [detail] — the one actually on screen.
     */
    val playlistLocalFiles by com.music.bitchord.data.PlaylistLocalFiles.files.collectAsStateWithLifecycle()
    val playlistNotes by dev.auden.library.PlaylistNotes.notes.collectAsStateWithLifecycle()
    // Without source music (offline, in Local, or on a Library that lists the device alone) what has nothing to play on
    // the device is unavailable, hidden or dimmed as the profile says. [hereIds] is what can be played from the device.
    val profile by dev.auden.profile.Profiles.answersFlow.collectAsStateWithLifecycle()
    val hideStreaming = profile.sourcesBlocked || (selectedTab == TAB_LIBRARY && !profile.libraryUsesSources)
    val savedForHere by Downloads.saved.collectAsStateWithLifecycle()
    // The files tied to streamed songs by what they are change when the library is indexed again: the rows check again then.
    val linksRevision by dev.auden.library.links.LocalLinks.revision.collectAsStateWithLifecycle()
    val hereIds by androidx.compose.runtime.produceState(emptySet<String>(), hideStreaming, profile.usesSources, savedForHere.size, linksRevision) {
        value = if (hideStreaming) runCatching { dev.auden.offline.OfflineSearch.availableIds(context) }.getOrDefault(emptySet()) else emptySet()
    }
    // What cannot be played here is dimmed or left out by the rows themselves, as the profile chooses (see [LocalOfflineBlocked]).
    val onlyHereSongs: (com.music.bitchord.data.model.DetailPage) -> com.music.bitchord.data.model.DetailPage = { it }
    val offlineBlocked = remember(hideStreaming, profile.hidesHere, hereIds, savedForHere.size, linksRevision) {
        val contentHere = java.util.concurrent.ConcurrentHashMap<String, Boolean>()
        if (!hideStreaming) null
        else com.music.bitchord.ui.components.OfflineBlocked(
            song = { !dev.auden.offline.OfflineSearch.isHere(it, hereIds) },
            item = { item ->
                if (item.videoId != null) {
                    !(item.localUri != null || item.videoId in hereIds ||
                        dev.auden.library.links.LocalLinks.has(
                            com.music.bitchord.data.model.Song(item.videoId!!, item.title, item.subtitle, null),
                        ))
                } else {
                    // Asked by every card at each composition, and a list is searched song by song: answered once per list.
                    val key = item.browseId.orEmpty()
                    contentHere.getOrPut(key) { dev.auden.offline.OfflineSearch.hasContentHere(item.browseId, hereIds) }.not()
                }
            },
            hide = profile.hidesHere,
        )
    }
    // What the listener wrote about a playlist of their own shows as its description. Applied to every page that is
    // drawn, not only the top one: the page itself is read off the stack, which does not hold the note.
    val withNote: (com.music.bitchord.data.model.DetailPage) -> com.music.bitchord.data.model.DetailPage = { page ->
        // A list Auden made says what it is made of, in a line of its own.
        val mix = if (page.browseId.startsWith(dev.auden.home.GeneratedMixes.PAGE_PREFIX)) dev.auden.home.GeneratedMixes.get(page.browseId) else null
        if (mix != null) {
            val text = when (mix.kind) {
                TopPickKind.IN_LOOP -> context.getString(R.string.mix_desc_in_loop)
                TopPickKind.GENRE_MIX -> context.getString(R.string.mix_desc_genre, mix.title)
                TopPickKind.NEW_FOR_YOU -> context.getString(R.string.mix_desc_new)
                TopPickKind.REDISCOVER -> context.getString(R.string.mix_desc_rediscover)
                TopPickKind.LIKES_MIX -> context.getString(R.string.mix_desc_likes)
                TopPickKind.DEEP_CUTS -> context.getString(R.string.mix_desc_deep_cuts, mix.title)
                TopPickKind.ONE_YEAR_AGO -> context.getString(R.string.mix_desc_one_year_ago, mix.title)
                else -> context.getString(R.string.mix_desc_because, mix.title)
            }
            page.copy(description = text)
        } else
        playlistNotes[page.browseId.removePrefix("local:playlist:").removePrefix("local:offline:")]
            ?.takeIf { page.browseId.startsWith("local:playlist:") || OfflinePlaylists.isOfflinePlaylist(page.browseId) }
            ?.let { page.copy(description = it) } ?: page
    }
    val topDetail = detailStack.lastOrNull()?.let { page ->
        val extra = playlistLocalFiles[page.browseId]
        val songs = page.songs
        val noted = withNote(page)
        val shown = if (extra.isNullOrEmpty() || songs !is UiState.Success) noted
        else {
            val have = songs.data.mapTo(HashSet()) { it.localUri }
            noted.copy(songs = UiState.Success(songs.data + extra.filter { it.localUri !in have }))
        }
        onlyHereSongs(shown)
    }
    /** The release page on screen, or null when a route or a tab is. */
    val detail = topDetail?.takeIf { visibleEntry == null }
    // The reorder list lives on its playlist's page; leaving that page by any
    // route — Back, a tab, another page over it — puts the list away with it.
    LaunchedEffect(detail?.browseId) {
        if (reorderTarget?.browseId != detail?.browseId) reorderTarget = null
    }
    // A selection belongs to the list it was made on: any other page or tab puts it away.
    LaunchedEffect(route, detail?.browseId, selectedTab) {
        songSelection.clear()
        selectionMenuOpen = false
    }

    // Debug builds only: open the player editor straight away, for looking at it. `--ez auden.openPlayerEditor true`,
    // with `--es auden.playerEditorScreen lyrics` for the lyrics screen and `--es auden.playerEditorZone cover` for a panel.
    if (BuildConfig.DEBUG) {
        val debugIntent = (context as? android.app.Activity)?.intent
        LaunchedEffect(Unit) {
            if (debugIntent?.getBooleanExtra("auden.openPlayerEditor", false) == true) {
                delay(1500)
                val zone = debugIntent.getStringExtra("auden.playerEditorZone")
                    ?.let { name -> PlayerEditorZone.entries.firstOrNull { it.name.equals(name, ignoreCase = true) } }
                val option = if (debugIntent.getStringExtra("auden.playerEditorScreen") == "lyrics") PlayerEditorOption.SYNCED_LYRICS else null
                navigator.push(AppRoute.PlayerEditor(zone, option))
            }
        }
    }

    SystemBarIcons(
        // The link screen is a page in the theme's colours over whatever is under it.
        dark = !darkTheme && (dev.auden.connect.ui.LinkFlow.isOpen ||
            !showNowPlaying && route != AppRoute.Replay && route !is AppRoute.PlayerEditor && replayStory == null && !onboardingVisible && !showDiwali),
    )

    // The glass menu off the DJ's button in the player, and the button it hangs from.
    var djMenuUp by remember { mutableStateOf(false) }
    // The audio output menu hung off the player's output button — see [AudioOutputMenu].
    val audioOutputMenu = remember { AudioOutputMenuState() }
    // The lyrics provider alert asked for by the player's button — see [LyricsProviderAlert].
    val lyricsProviderMenu = remember { LyricsProviderMenuState() }
    var djMenuAnchor by remember { mutableStateOf<Rect?>(null) }
    // A hold on that button turns the player into the DJ's, spreading from the button's corner:
    // [djReveal] counts the holds, [djRevealing] says the old player is still wanted underneath,
    // [djRevealProgress] is how far the DJ's has spread (0 to 1) and [djRevealOrigin] where from.
    var djReveal by remember { mutableIntStateOf(0) }
    var djRevealing by remember { mutableStateOf(false) }
    val djRevealProgress = remember { mutableFloatStateOf(1f) }
    var djRevealOrigin by remember { mutableStateOf<Offset?>(null) }
    LaunchedEffect(djReveal) {
        if (djReveal == 0) return@LaunchedEffect
        animate(0f, 1f, animationSpec = tween(durationMillis = DJ_REVEAL_MS, easing = FastOutSlowInEasing)) { value, _ ->
            djRevealProgress.floatValue = value
        }
        djRevealing = false
    }
    val djStarted by DjSession.state.collectAsStateWithLifecycle()
    // The menu is the DJ's: it goes when the DJ does.
    LaunchedEffect(djStarted.active) { if (!djStarted.active) djMenuUp = false }
    val homeState by viewModel.homeComposed.collectAsStateWithLifecycle()
    val localHomeTitles by viewModel.localShelfTitles.collectAsStateWithLifecycle()
    val hideRecents by AppSettings.hideRecents.collectAsStateWithLifecycle()
    val hideHomeVideos by AppSettings.hideHomeVideos.collectAsStateWithLifecycle()
    val hideTopPicks by AppSettings.hideTopPicks.collectAsStateWithLifecycle()
    val hideHomeMoods by AppSettings.hideHomeMoods.collectAsStateWithLifecycle()
    // Only what Home draws: Top Picks reads the unfiltered feed from the view model.
    val visibleHomeState = remember(homeState, hideHomeVideos, hideRecents) {
        val loaded = homeState as? UiState.Success
        if (loaded != null && (hideHomeVideos || hideRecents)) {
            var shelves = loaded.data
            if (hideRecents) shelves = shelves.filterNot { it.title == YtMusicRepository.RECENT_TITLE }
            if (hideHomeVideos) shelves = shelves.withoutVideos()
            UiState.Success(shelves)
        } else {
            homeState
        }
    }
    val homeLoadingMore by viewModel.homeLoadingMore.collectAsStateWithLifecycle()
    val homeRecentlyPlayedLoading by viewModel.homeRecentlyPlayedLoading.collectAsStateWithLifecycle()
    val allTopPicks by viewModel.topPicks.collectAsStateWithLifecycle()
    // Offline with streaming left off, only the lists made for the listener that have songs here.
    val topPicks = allTopPicks
    val topPicksLoading by viewModel.topPicksLoading.collectAsStateWithLifecycle()

    // The top bar's icon is the quiet, always-there nudge; this is the
    // once-per-launch popup version of the same news. `updateDialogShown`
    // rides out configuration changes on rememberSaveable so a rotation
    // doesn't bring it back — only a fresh launch does.
    var updateDialogShown by rememberSaveable { mutableStateOf(false) }
    val updateAvailable by viewModel.updateAvailable.collectAsStateWithLifecycle()

    /**
     * The single gate both surfaces read, so the icon can't announce the update
     * a beat before the popup does — they're one piece of news, and staggering
     * them made the top bar look like it had caught something the app hadn't.
     */
    val updateNotice = updateAvailable

    LaunchedEffect(updateNotice) {
        if (updateNotice != null && !updateDialogShown) {
            updateDialogShown = true
            showUpdateDialog = true
        }
    }
    val query by viewModel.query.collectAsStateWithLifecycle()
    val results by viewModel.results.collectAsStateWithLifecycle()
    val exploreState by viewModel.explore.collectAsStateWithLifecycle()
    val selectedMoodGenre by viewModel.selectedMoodGenre.collectAsStateWithLifecycle()
    val moodGenreShelves by viewModel.moodGenreShelves.collectAsStateWithLifecycle()
    val libraryState by viewModel.library.collectAsStateWithLifecycle()
    val filter by viewModel.filter.collectAsStateWithLifecycle()
    // Collected rather than read once, so addon rows in search re-dim the
    // moment the quality setting, the connection or the watch's cap moves.
    val addonCeiling = AppSettings.ceilingFor(
        wifi = AppSettings.audioQualityWifi.collectAsStateWithLifecycle().value,
        cellular = AppSettings.audioQualityCellular.collectAsStateWithLifecycle().value,
        metered = AppSettings.meteredConnection.collectAsStateWithLifecycle().value,
        override = AppSettings.streamCeilingOverride.collectAsStateWithLifecycle().value,
    )
    val signedIn by viewModel.signedIn.collectAsStateWithLifecycle()
    val incomingJamInvite by JamInviteLink.pending.collectAsStateWithLifecycle()
    var activeJamInviteCode by rememberSaveable { mutableStateOf<String?>(null) }
    var activeJamInviteServer by rememberSaveable { mutableStateOf<String?>(null) }

    // An invite is navigation and an action: reveal the Jam settings page now,
    // then let that page join once an account is available. Keeping the code
    // here lets a sign-in round trip return to the invite it started from.
    LaunchedEffect(incomingJamInvite) {
        val invite = incomingJamInvite ?: return@LaunchedEffect
        activeJamInviteCode = invite.code
        activeJamInviteServer = invite.serverUrl
        dismissPlayer()
        replayStory = null
        showReplayShare = false
        webSession = null
        navigator.reset(AppRoute.Settings, AppRoute.ListenTogether)
        JamInviteLink.handled()
    }
    LaunchedEffect(signedIn, activeJamInviteCode) {
        if (signedIn && activeJamInviteCode != null) {
            navigator.pushAll(AppRoute.Settings, AppRoute.ListenTogether)
        }
    }
    val account by viewModel.account.collectAsStateWithLifecycle()
    // Who is listening is the Auden profile: its photo and name are what the app shows of the account, not a service's.
    val audenProfile = dev.auden.profile.rememberProfileDisplay()
    val selectedChannelName by viewModel.selectedChannelName.collectAsStateWithLifecycle()
    val googleAccounts by viewModel.googleAccounts.collectAsStateWithLifecycle()
    val activeAccountId by viewModel.activeAccountId.collectAsStateWithLifecycle()
    val activeProfileId by viewModel.activeProfileId.collectAsStateWithLifecycle()
    val historyState by viewModel.history.collectAsStateWithLifecycle()
    val lyrics by viewModel.lyrics.collectAsStateWithLifecycle()
    val lyricsSource by viewModel.lyricsSource.collectAsStateWithLifecycle()
    val lyricsChecked by viewModel.lyricsChecked.collectAsStateWithLifecycle()
    val lyricsProviderStates by viewModel.lyricsProviderStates.collectAsStateWithLifecycle()
    val searchHistory by viewModel.searchHistory.collectAsStateWithLifecycle()
    val searchSuggestions by viewModel.suggestions.collectAsStateWithLifecycle()
    val searchLoadingMore by viewModel.searchLoadingMore.collectAsStateWithLifecycle()
    val searchScrollReset by viewModel.searchScrollReset.collectAsStateWithLifecycle()
    val releaseLibrary by viewModel.releaseLibrary.collectAsStateWithLifecycle()
    // Local Music, Downloads and the other device folders draw as release
    // pages, but they have no artwork to wash the top inset in, so they keep
    // the plain bar; their top bar trades the overflow for a sort-and-view
    // menu, and keeps the account photo.
    //
    // A downloaded playlist's page is under `local:` too and is none of that: it
    // has a cover and a track list, so it takes the bar every other release page
    // takes — as does an album or artist opened out of a folder. Hence the
    // folder question rather than the prefix.
    val isLocalDetail = detail?.browseId.isDeviceFolder()
    // An album or playlist page: the one whose top bar carries its search,
    // sort and overflow controls.
    val isReleaseDetail = detail != null && !isLocalDetail && detail.type != BrowseType.ARTIST
    // Not keyed on the browse id and not remembered here: each page's choice
    // lives in AppSettings keyed by that page — Spotify-style, one playlist's
    // order never imposes itself on another, and every page keeps its own
    // across visits.
    val detailSongSorts by AppSettings.detailSongSorts.collectAsStateWithLifecycle()
    val songSort = topDetail?.browseId?.let { detailSongSorts[it] } ?: SongSort.DEFAULT
    var songSortMenuOpen by remember { mutableStateOf(false) }
    // A device folder's equivalents — its sort and whether it is a grid —
    // kept apart for Downloads and shared by every other folder, as they
    // always were. Up here because both the page and the top bar's menu read
    // them.
    val downloadedMusicSort by AppSettings.downloadedMusicSort.collectAsStateWithLifecycle()
    val localMusicSort by AppSettings.localMusicSort.collectAsStateWithLifecycle()
    val downloadedMusicViewType by AppSettings.downloadedMusicViewType.collectAsStateWithLifecycle()
    val localMusicViewType by AppSettings.localMusicViewType.collectAsStateWithLifecycle()
    val folderSortOf: (String) -> LocalMusicSort = { id ->
        if (id == "local:downloads") downloadedMusicSort else localMusicSort
    }
    val folderViewTypeOf: (String) -> LibraryViewType = { id ->
        if (id == "local:downloads") downloadedMusicViewType else localMusicViewType
    }
    var folderMenuOpen by remember { mutableStateOf(false) }
    var folderFilterOpen by remember { mutableStateOf(false) }
    // Whether the open release page's filter box is up. Held out here with the
    // sort control because the button that opens it sits in the top bar beside
    // it, and reset with the page so a filter never follows you to the next one.
    var detailSearching by rememberSaveable(topDetail?.browseId) { mutableStateOf(false) }
    val likeStatuses by viewModel.likeStatuses.collectAsStateWithLifecycle()
    // A device file's heart is the device's Liked playlist, not a YouTube
    // rating: the file has no identity there to rate. One rule for every
    // surface that draws a heart — the player and the track menu alike.
    val offlineLiked by OfflinePlaylists.liked.collectAsStateWithLifecycle()
    val accountLikedIds by viewModel.accountLikedIds.collectAsStateWithLifecycle()
    val offlinePlaylists by OfflinePlaylists.playlists.collectAsStateWithLifecycle()
    val offlinePlaylistGroups = remember(offlinePlaylists) { offlinePlaylists.map { it.toGroup() } }
    val likeStatusOf: (Song) -> LikeStatus = { song ->
        val uri = song.localUri
        when {
            uri != null -> if (uri in offlineLiked) LikeStatus.LIKE else LikeStatus.INDIFFERENT
            else -> likeStatuses[song.videoId] ?: LikeStatus.INDIFFERENT
        }
    }
    val toggleLikeOf: (Song) -> Unit = { song ->
        // A file's heart is the device's own; a stream's is the device's too, and the account's when one is signed in.
        if (song.localUri != null) OfflinePlaylists.toggleLike(song) else viewModel.toggleLike(song)
    }
    // Which tracks are being held on YouTube's own upload, so the player's menu
    // offers the way back out of a revert rather than the revert again.
    val pinnedToOriginal by OriginalVersion.pinned.collectAsStateWithLifecycle()
    val qualityUpgradesInFlight by NerdStats.racingLossless.collectAsStateWithLifecycle()
    val playlists by viewModel.playlists.collectAsStateWithLifecycle()
    val playlistsLoading by viewModel.playlistsLoading.collectAsStateWithLifecycle()

    // The Downloads page is a snapshot of the folder, taken when it was opened.
    // Saving a track or deleting one while it is on screen changes what belongs
    // on it — and now that the page groups by artist and album, a stale list is
    // stale counts and a missing row in three places rather than one. So it is
    // taken again whenever the record of what's on disk changes.
    val savedDownloads by Downloads.saved.collectAsStateWithLifecycle()
    val localMusicRules by com.music.bitchord.data.local.LocalMusicSettings.rules.collectAsStateWithLifecycle()
    val webdavUrl by AppSettings.webdavUrl.collectAsStateWithLifecycle()
    val smbHost by AppSettings.smbHost.collectAsStateWithLifecycle()
    val librarySort by AppSettings.librarySort.collectAsStateWithLifecycle()
    val followedArtistIds by dev.auden.library.FollowedArtists.followedIds(LocalContext.current)
        .collectAsStateWithLifecycle(emptySet())
    val followedArtistCards by dev.auden.library.FollowedArtists.items(LocalContext.current)
        .collectAsStateWithLifecycle(emptyList())
    // The releases those files were asked for as — read here rather than in the
    // page so the Downloads folder recomposes when one is added, the same way it
    // does when a file is.
    val savedCollections by Downloads.collections.collectAsStateWithLifecycle()
    // The playlists and albums among them, for the Library page's On Device
    // shelf. Read off both records: the collection record is what says a
    // release was downloaded whole, and what is on disk is what says it still
    // has anything left to open.
    val downloadedReleases = remember(savedCollections, savedDownloads) {
        Downloads.savedReleases()
    }
    // Playlists imported without (or instead of) a YouTube Music account live
    // in the app's own store, and sit on the same shelf as the downloaded ones.
    val localPlaylists by com.music.bitchord.data.spotify.LocalPlaylistStore.playlists.collectAsStateWithLifecycle()
    val coverRevision by dev.auden.library.PlaylistCovers.revision.collectAsStateWithLifecycle()
    // The offline player's own playlists (Liked first) sit with the rest of what is kept on this device.
    // A pin whose list no longer shows anywhere (a deleted playlist, an old id form) is dropped once everything
    // it could be has loaded, so it cannot count against the limit unseen.
    val pinnedNow by AppSettings.pinnedPlaylists.collectAsStateWithLifecycle()
    LaunchedEffect(pinnedNow, downloadedReleases, localPlaylists, offlinePlaylists) {
        if (pinnedNow.isEmpty()) return@LaunchedEffect
        // The library is Auden's own, all on the device: it is judged once the local store has loaded, so an empty
        // list that has simply not arrived yet does not unpin everything.
        dev.auden.library.LocalPlaylists.awaitLoaded()
        val known = HashSet<String>()
        localPlaylists.forEach { known += it.browseId }
        offlinePlaylists.forEach { known += it.browseId }
        downloadedReleases.forEach { known += com.music.bitchord.download.Downloads.pageIdFor(it.id) }
        // The Downloads list, a row of the Library of its own, can be pinned too.
        known += "local:downloads"
        // A pin of a YouTube Music playlist the listener has brought over moves to its copy, which is what the
        // library shows now; Spotify's are read from its own cache elsewhere and never judged here.
        val moved = pinnedNow.filter { it !in known && !it.startsWith(SPOTIFY_PAGE_PREFIX) }.mapNotNull { pin ->
            dev.auden.library.LocalPlaylists.bySource(pin.removePrefix("VL"))?.browseId
                ?.takeIf { it in known && it !in pinnedNow }
        }
        AppSettings.unpinAll(pinnedNow.filter { it !in known && !it.startsWith(SPOTIFY_PAGE_PREFIX) })
        moved.forEach { AppSettings.togglePinnedPlaylist(it) }
    }
    // Built once per change of the lists, not on every recomposition of the app: each cover asks for a hash and the disk.
    val playlistSubtitleFormat = stringResource(R.string.local_playlist_subtitle, 0)
    val offlinePlaylistItems = remember(offlinePlaylists, playlistSubtitleFormat) {
        offlinePlaylists.filter { it.songs.isNotEmpty() }.map { playlist ->
            ShelfItem(
                title = playlist.title,
                subtitle = context.getString(R.string.local_playlist_subtitle, playlist.songs.size),
                thumbnailUrl = playlist.songs.firstNotNullOfOrNull { it.thumbnailUrl },
                videoId = null,
                browseId = playlist.browseId,
            )
        }
    }
    val localPlaylistItems = remember(localPlaylists, coverRevision, playlistSubtitleFormat) {
        localPlaylists.map { playlist ->
            // The library is Auden's own: a list brought from Spotify or YouTube Music is just a list here, with no
            // mark of where it came from (that stays a hidden hint, for "Update from its source").
            ShelfItem(
                title = playlist.title,
                subtitle = context.getString(R.string.local_playlist_subtitle, playlist.songs.size),
                thumbnailUrl = dev.auden.library.PlaylistCovers.coverFor(context, playlist)
                    ?: playlist.songs.firstOrNull { !it.thumbnailUrl.isNullOrBlank() }?.thumbnailUrl,
                videoId = null,
                browseId = playlist.browseId,
                addedAt = playlist.updatedAt,
            )
        }
    }
    // What a browse id is recorded under in Downloads.collections, when it names
    // a release downloaded whole — see BrowseTarget.downloadId. A downloaded
    // playlist's own page and its card both carry the id under the
    // `local:playlist:` prefix; a release still reachable by its real id (an
    // album's own page, a search hit) is looked up directly under that instead.
    val downloadIdFor: (String?) -> String? = { id ->
        // A library copy of an album or playlist answers for the download of the page it was saved from.
        val copied = id?.let { dev.auden.library.LocalPlaylists.get(it)?.sourceId }
        (copied?.takeIf { source -> savedCollections.keys.any { it.removePrefix("VL") == source } }
            ?.let { source -> savedCollections.keys.first { it.removePrefix("VL") == source } })
            // A library list downloaded from its own page is recorded under its own id.
            ?: id?.takeIf { it in savedCollections }
            ?: id?.let { Downloads.recordIdOf(it) ?: it }?.takeIf { it in savedCollections }
    }
    // A list that is the library's own: a playlist or album copy, a device playlist, or a release downloaded whole.
    val isLibraryList: (String) -> Boolean = { id ->
        dev.auden.library.LocalPlaylists.get(id) != null || OfflinePlaylists.isOfflinePlaylist(id) ||
            Downloads.recordIdOf(id) != null
    }
    LaunchedEffect(savedDownloads, savedCollections, topDetail?.browseId, localPlaylists) {
        val openPage = topDetail ?: return@LaunchedEffect
        val open = openPage.browseId
        // A downloaded playlist's page is a snapshot of the same folder and goes
        // stale for the same reasons — and it is the one page a delete can empty
        // out entirely, which is worth saying rather than leaving rows behind
        // that play nothing.
        // An album or artist out of one of those folders goes stale with it.
        val folder = LocalGroups.folderOf(open) ?: open
        if (openPage.songs !is UiState.Loading &&
            (folder == "local:downloads" || folder == CACHE_FOLDER_BROWSE_ID || Downloads.recordIdOf(open) != null ||
                com.music.bitchord.data.spotify.LocalPlaylistStore.getPlaylist(open) != null)
        ) {
            viewModel.reloadLocalDetail(open)
        }
    }
    // An offline playlist's page is the store's, and follows it: a track
    // removed from its menu, or a like from the player, leaves no stale row.
    // Apart from the effect above so a like never re-lists the Downloads folder.
    LaunchedEffect(topDetail?.browseId, offlinePlaylists) {
        val openPage = topDetail ?: return@LaunchedEffect
        if (openPage.songs !is UiState.Loading && OfflinePlaylists.isOfflinePlaylist(openPage.browseId)) {
            viewModel.reloadLocalDetail(openPage.browseId)
        }
    }
    LaunchedEffect(localMusicRules) {
        val open = topDetail?.browseId
        if (open == "local:all" || LocalGroups.folderOf(open) == "local:all") {
            viewModel.reloadLocalDetail(open!!)
        }
    }
    LaunchedEffect(webdavUrl) {
        if (topDetail?.browseId == com.music.bitchord.data.webdav.WebDavConfig.BROWSE_ID) {
            viewModel.reloadLocalDetail(com.music.bitchord.data.webdav.WebDavConfig.BROWSE_ID)
        }
    }
    LaunchedEffect(smbHost) {
        if (topDetail?.browseId == com.music.bitchord.data.smb.SmbConfig.BROWSE_ID) {
            viewModel.reloadLocalDetail(com.music.bitchord.data.smb.SmbConfig.BROWSE_ID)
        }
    }
    val controller = rememberMediaController()
    val player = rememberPlayerState(controller)
    // A music video's picture follows this controller's clock — see [MusicVideoEngine].
    DisposableEffect(controller) {
        MusicVideoEngine.attach(controller)
        onDispose { MusicVideoEngine.attach(null) }
    }
    // A resume in a party is performed on the instant the server schedules, not
    // when it was pressed, and nothing about the player moves in between — so
    // the transport spends that round trip drawn as though the tap never landed.
    // Folded into the buffering flag every play button already answers to, since
    // to a listener the two are the same fact: it is coming, wait.
    val awaitingPartyStart by ListenTogether.awaitingStart.collectAsStateWithLifecycle()
    val playPauseBusy = player.isLoading || awaitingPartyStart
    // Listening in a party whose host has taken the controls. Read once here
    // and handed to every surface, so the player, the mini player and the glass
    // bar can never disagree about whether this device may drive the music.
    val controlsLocked = partyState.controlsLocked
    var queueNotice by remember { mutableStateOf<QueueActionNotice?>(null) }
    var queueNoticeId by remember { mutableIntStateOf(0) }
    val showQueueNotice: (String) -> Unit = { message ->
        queueNoticeId += 1
        queueNotice = QueueActionNotice(queueNoticeId, message)
    }
    // Straight into the DJ's player, which waits for the first words: no notice, no menu to get past.
    val startDj: () -> Unit = startDj@{
        showNowPlaying = true
        DjSession.start(context, "")
    }
    // A start that could not happen says so on the strip the app already answers with.
    LaunchedEffect(djStarted.problem) {
        val message = when (djStarted.problem) {
            DjUiState.Problem.TOO_FEW_SONGS -> R.string.dj_too_few
            DjUiState.Problem.NO_PLAYER -> R.string.dj_no_player
            null -> return@LaunchedEffect
        }
        // The notice strip is drawn under the player's window, so the player comes down for it: and
        // with it the DJ-shaped hole it was raised into.
        showNowPlaying = false
        showQueueNotice(context.getString(message))
    }
    LaunchedEffect(queueNotice?.id) {
        val shown = queueNotice ?: return@LaunchedEffect
        delay(3_000)
        if (queueNotice?.id == shown.id) queueNotice = null
    }
    // Why a control did nothing, on the same strip above the mini player that
    // already answers "added to queue". Reached from every surface that had a
    // control taken away — see [ListenTogether.State.controlsLocked].
    val hostOnlyMessage = stringResource(R.string.listen_together_host_only_notice)
    val showHostOnlyNotice: () -> Unit = { showQueueNotice(hostOnlyMessage) }

    /**
     * Whether the host has taken the music, and say so if they have.
     *
     * Every way the app starts or reorders playback funnels through one of the
     * lambdas below, and each asks this first. Checked here rather than left to
     * the player: the service refuses these actions anyway, but by then the tap
     * has already been half-applied — a queue swapped with nothing to play it,
     * or a resume of whatever the party was on — which is what a listener saw
     * as the music flickering on and off.
     */
    val refusedByHost: () -> Boolean = {
        val locked = ListenTogether.state.value.controlsLocked
        if (locked) showHostOnlyNotice()
        locked
    }

    /**
     * The one play/pause every surface presses.
     *
     * In a locked party this still works — it stops and starts *this* device
     * without touching the party, which is the whole of what a listener is
     * left with. The exception is a party that is itself paused: there is
     * nothing to join and nothing to hold out of, so the tap says why instead
     * of starting a second of audio that [PartySync] then has to stop.
     */
    val togglePlayPause: () -> Unit = {
        controller?.let { c ->
            val party = ListenTogether.state.value
            if (party.controlsLocked && !party.playback.isPlaying && !c.isPlaying) {
                showHostOnlyNotice()
            } else if (c.isPlaying) {
                c.pause()
            } else {
                c.play()
            }
        }
    }
    val shuffleEnabled by QueueShuffle.enabled.collectAsStateWithLifecycle()
    // For the version switch's "there is no other version" notice.
    val versionContext = LocalContext.current
    // Tracks whose other cut a switch looked for and didn't find: their menu
    // row reads "not found" from then on instead of offering it again.
    val missingVersions = remember { mutableStateListOf<String>() }
    // A conversion is deliberately scoped to the current listening session.
    // Keeping the complete original row here lets Revert restore the exact
    // video upload, including its title and playlist identity, rather than
    // trying to reconstruct it from the catalogue match.
    var convertedFromVideo by remember { mutableStateOf<Song?>(null) }
    var convertedAudioId by remember { mutableStateOf<String?>(null) }
    var switchingAudioVersion by remember { mutableStateOf(false) }
    // Revert is an explicit choice for this occurrence of the track. Without
    // remembering it, the automatic preference would see the restored video
    // as a fresh item and immediately convert it again.
    var keepVideoId by remember { mutableStateOf<String?>(null) }
    // Track conversion from audio to video (inverse of above)
    var convertedFromAudio by remember { mutableStateOf<Song?>(null) }
    var convertedVideoId by remember { mutableStateOf<String?>(null) }
    // Optimistically updated track for instant UI updates when switching versions
    var optimisticVersionSong by remember { mutableStateOf<Song?>(null) }

    // Lyrics follow whatever is playing; duration lands a beat after the track.
    // Keyed on the lyric settings too, so turning a source on or off, reordering
    // them or changing the syllable preference applies to the track already
    // playing rather than only the next one.
    val syncedLyricsEnabled by AppSettings.syncedLyrics.collectAsStateWithLifecycle()
    val lyricsSources by AppSettings.lyricsSources.collectAsStateWithLifecycle()
    val lyricsSourceOrder by AppSettings.lyricsSourceOrder.collectAsStateWithLifecycle()
    val prioritizeSyllableSync by AppSettings.prioritizeSyllableSync.collectAsStateWithLifecycle()
    LaunchedEffect(
        player.song?.videoId,
        player.durationMs,
        player.song?.localUri,
        player.song?.localLyricsUri,
        syncedLyricsEnabled,
        lyricsSources,
        lyricsSourceOrder,
        prioritizeSyllableSync,
    ) {
        player.song?.let {
            viewModel.loadLyrics(
                videoId = it.videoId,
                title = it.title,
                artist = it.artist,
                durationMs = player.durationMs.takeIf { ms -> ms > 0L } ?: it.durationMillis(),
                album = it.albumName,
                localUri = it.localUri,
                localLyricsUri = it.localLyricsUri,
                localLyricsSource = it.localLyricsSource,
                localLyricsFormat = it.localLyricsFormat,
            )
        }
    }

    val homeListState = rememberLazyListState()
    val exploreListState = rememberLazyListState()
    val moodGenreListState = rememberLazyListState()
    val libraryListState = rememberLazyListState()
    val djListState = rememberLazyListState()
    val historyListState = rememberLazyListState()
    val libraryShowAllGridState = rememberLazyGridState()
    val moodsGridState = rememberLazyGridState()
    val searchListState = rememberLazyListState()
    val currentListState = when (selectedTab) {
        TAB_HOME -> homeListState
        TAB_EXPLORE -> if (selectedMoodGenre == null) exploreListState else moodGenreListState
        TAB_LIBRARY -> libraryListState
        else -> searchListState
    }

    // Pull-to-refresh: the drag lives with the feed, but the indicator is the
    // line under the top bar, so the state has to be visible to both.
    val homePull = rememberPullToRefreshState()
    val explorePull = rememberPullToRefreshState()
    val libraryPull = rememberPullToRefreshState()
    val refreshing by viewModel.refreshing.collectAsStateWithLifecycle()
    val currentFeed = when {
        route != null || detail != null -> null
        selectedTab == TAB_HOME -> MainViewModel.Feed.HOME
        selectedTab == TAB_EXPLORE -> MainViewModel.Feed.EXPLORE
        selectedTab == TAB_LIBRARY -> MainViewModel.Feed.LIBRARY
        else -> null
    }
    // The lead shelf is listening history, so opening Home after playing
    // something is exactly when it needs re-fetching.
    LaunchedEffect(currentFeed) {
        if (currentFeed == MainViewModel.Feed.HOME) viewModel.onHomeShown()
        // Likewise for Library: a playlist created or a song liked since it
        // was last fetched is a change to exactly this page.
        if (currentFeed == MainViewModel.Feed.LIBRARY) viewModel.onLibraryShown()
    }

    val currentPull = when (currentFeed) {
        MainViewModel.Feed.HOME -> homePull
        MainViewModel.Feed.EXPLORE -> explorePull
        MainViewModel.Feed.LIBRARY -> libraryPull
        null -> null
    }
    val scrolled by remember(currentListState) {
        derivedStateOf {
            currentListState.firstVisibleItemIndex > 0 ||
                currentListState.firstVisibleItemScrollOffset > 24
        }
    }

    // A pushed album/artist/playlist page has a large header of its own — the
    // sleeve, or an artist's photo running edge to edge — which owns the title
    // until it is scrolled away, exactly as a tab's big heading does. The state
    // is hoisted because the bar lives beside that page rather than inside it,
    // and is rebuilt per page: pushing a second one must not inherit the
    // first's scroll offset.
    // As [detailListState], for Replay: its own large heading owns the title
    // until it is scrolled away, and the bar lives out here rather than on the
    // page. Rebuilt per opening so reopening starts at the top, but kept while
    // that opening is on the stack, so back from a page opened off it returns
    // to where it was.
    val replayEntryId = navigator.entries.lastOrNull { it.route == AppRoute.Replay }?.id
    val replayListState = remember(replayEntryId, replayLandingPage) { LazyListState() }
    val replayScrolled by remember(replayListState) {
        derivedStateOf {
            replayListState.firstVisibleItemIndex > 0 ||
                replayListState.firstVisibleItemScrollOffset > 24
        }
    }
    val replayTopEdge = remember { com.music.bitchord.ui.replay.ReplayTopEdge() }

    // AnimatedContent keeps the outgoing page composed during its fade. A
    // single state remembered from only the *current* detail id is therefore
    // handed to both the outgoing and incoming LazyColumns for that interval.
    // Compose lazy state is one-layout state: sharing it between those lists
    // can leave the incoming album attached to the disappearing artist/grid
    // layout and unable to consume scroll gestures. Keep one state per page
    // while it is on the navigation stack instead.
    val detailListStates = remember { mutableMapOf<String, LazyListState>() }
    val detailListState = topDetail?.browseId?.let { browseId ->
        detailListStates.getOrPut(browseId) { LazyListState() }
    } ?: remember { LazyListState() }
    // A device folder's tab and selection, kept the same way and for the same
    // reason: an album opened from the folder replaces its page until Back.
    val localFolderStates = remember { mutableMapOf<String, LocalFolderState>() }
    LaunchedEffect(detailStack.map { it.browseId }) {
        val open = detailStack.mapTo(HashSet()) { it.browseId }
        detailListStates.keys.retainAll(open)
        localFolderStates.keys.retainAll(open)
    }
    // Each pushed page's saved state (see the page switcher below), held while
    // the page is on the stack and dropped as it leaves it, so the next visit
    // to the same route starts fresh.
    val pageStates = rememberSaveableStateHolder()
    val pageKeysSeen = remember { mutableSetOf<String>() }
    val livePageKeys = navigator.entries.map { AppDestination.Route(it).key } +
        detailStack.map { AppDestination.Release(it.browseId).key }
    LaunchedEffect(livePageKeys) {
        val gone = pageKeysSeen.filter { it !in livePageKeys }
        gone.forEach(pageStates::removeState)
        pageKeysSeen.removeAll(gone.toSet())
    }
    val detailTitleDrop = with(LocalDensity.current) { DETAIL_TITLE_DROP.toPx() }
    val detailScrolled by remember(detailListState, detailTitleDrop) {
        derivedStateOf {
            detailListState.firstVisibleItemIndex > 0 ||
                detailListState.firstVisibleItemScrollOffset > detailTitleDrop
        }
    }

    // Held, not rebuilt. `listOf` hands back a new instance on every pass, and a
    // List is not a type the compiler can call stable, so under strong skipping
    // the bar this is handed to compares it by identity, never matches, and so
    // can never skip. This composable re-runs on every frame of a scroll — it
    // reads [scrolled] — which made the whole floating bar, both of its states
    // and every glass surface on them recompose once per frame for the length of
    // a fold. Keyed on the labels so a locale change still rebuilds it.
    val homeLabel = stringResource(R.string.home)
    val playLabel = stringResource(R.string.play)
    val exploreLabel = stringResource(R.string.explore)
    val libraryLabel = stringResource(R.string.library)
    val searchLabel = stringResource(R.string.search)
    val historyLabel = stringResource(R.string.history)
    val replayLabel = stringResource(R.string.auden_stats)
    val queueLabel = stringResource(R.string.queue)
    val sharedLinkLabel = stringResource(R.string.shared_link)
    val openedFileLabel = stringResource(R.string.opened_file)
    val tabs = remember(homeLabel, exploreLabel, libraryLabel, searchLabel) {
        listOf(
            BottomTab(homeLabel, BitChordIcons.Home),
            BottomTab(exploreLabel, BitChordIcons.TabExplore),
            BottomTab(libraryLabel, BitChordIcons.TabLibrary),
            BottomTab(searchLabel, BitChordIcons.TabSearch),
        )
    }

    val scope = rememberCoroutineScope()
    // Saving a cloud playlist or album into the device library, or dropping the copy.
    // A copy that exists is only removed after asking: it may hold the
    // listener's own changes, which the original can't give back.
    var removingDeviceCopyOf by remember { mutableStateOf<String?>(null) }
    val savingToDevice by viewModel.savingToDevice.collectAsStateWithLifecycle()
    val toggleDeviceCopy: (String, String, String?) -> Unit = { browseId, title, thumbnail ->
        if (viewModel.deviceCopyOf(browseId) != null) {
            removingDeviceCopyOf = browseId
        } else {
            // Progress and the outcome are on a notification and on the button itself.
            viewModel.saveToDevice(browseId, title, thumbnail)
        }
    }
    // Playlist files: the system file dialog does the picking, so Auden never
    // needs storage access of its own for them.
    var exportingPlaylistId by remember { mutableStateOf<String?>(null) }
    var pendingExport by remember { mutableStateOf<Pair<LocalPlaylist, dev.auden.library.io.PlaylistFormat>?>(null) }
    val exportLauncher = rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.CreateDocument("*/*"),
    ) { uri ->
        val (playlist, format) = pendingExport ?: return@rememberLauncherForActivityResult
        pendingExport = null
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val ok = dev.auden.library.io.PlaylistTransfer.export(context, playlist, format, uri).isSuccess
            showQueueNotice(context.getString(if (ok) R.string.playlist_exported else R.string.playlist_export_failed))
        }
    }
    // Where the import being picked was asked to go, from the new-playlist flow.
    var pendingImportDestination by remember { mutableStateOf(PlaylistDestination.DEVICE) }
    val importLauncher = rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            dev.auden.library.io.PlaylistTransfer.import(context, uri, searchOnline = true).fold(
                onSuccess = {
                    showQueueNotice(context.getString(R.string.playlist_imported, it.name, it.local + it.online, it.total))
                    // Meant for the account: the import is made here, then sent up as the playlist it is.
                    if (pendingImportDestination == PlaylistDestination.YT_MUSIC) {
                        dev.auden.library.LocalPlaylists.playlists.value.firstOrNull()?.let { made ->
                            com.music.bitchord.data.YtPlaylistSync.start(context, made.browseId)
                        }
                    }
                },
                onFailure = { showQueueNotice(context.getString(R.string.playlist_import_failed)) },
            )
        }
    }

    // Copies tracks to the WebDAV server, leaving the local files alone.
    // A clash suspends the batch on WebDavUploads.conflict until the dialog
    // above answers it, so this needs nothing more than the summary.
    fun uploadToWebDav(songs: List<Song>) {
        scope.launch {
            val summary = com.music.bitchord.data.webdav.WebDavUploads.upload(context, songs)
            if (summary.total > 0) {
                showQueueNotice(
                    context.getString(
                        R.string.webdav_upload_summary,
                        summary.uploaded,
                        summary.skipped,
                        summary.failed,
                    ),
                )
            }
            if (summary.uploaded > 0 &&
                topDetail?.browseId == com.music.bitchord.data.webdav.WebDavConfig.BROWSE_ID
            ) {
                viewModel.reloadLocalDetail(com.music.bitchord.data.webdav.WebDavConfig.BROWSE_ID)
            }
        }
    }

    /**
     * Resolve and apply the catalogue release without replacing the video row
     * up front. That makes the video's title/artwork visible immediately and
     * leaves it in place as the fallback if matching fails.
     *
     * Automatic requests temporarily hold playback because the music-only
     * preference is the version the listener asked to hear. Manual requests
     * preserve the old behaviour and let the video keep playing meanwhile.
     */
    suspend fun switchToMusicOnly(song: Song, pauseWhileResolving: Boolean) {
        val c = controller ?: return
        val index = c.currentMediaItemIndex
        if (index !in 0 until c.mediaItemCount ||
            c.currentMediaItem?.mediaId != song.videoId ||
            switchingAudioVersion
        ) return

        val resumeAfterResolution = pauseWhileResolving && c.playWhenReady
        switchingAudioVersion = true
        keepVideoId = null
        val holdUntilAligned = AppSettings.smartVersionAlignment.value
        if (holdUntilAligned) AppSettings.versionAlignmentInProgress.value = true
        if (pauseWhileResolving) c.pause()
        try {
            TrackLog.d("Player", "audio switch requested for '${song.title}'", song.videoId)
            val audio = runCatching { YtMusicRepository.resolveAudio(song) }.getOrNull()
            val stillCurrent = c.currentMediaItemIndex == index &&
                c.currentMediaItem?.mediaId == song.videoId

            // The original MediaItem was never removed, so failure only needs
            // to release the loading state and resume it immediately.
            if (audio == null || audio.videoId == song.videoId) {
                TrackLog.w("Player", "audio switch found no distinct official song", song.videoId)
                // The switch is always offered now, so say when there was nothing to switch to.
                if (song.videoId !in missingVersions) missingVersions += song.videoId
                if (stillCurrent) showQueueNotice(versionContext.getString(R.string.no_audio_version))
                if (stillCurrent && resumeAfterResolution) c.play()
                return
            }
            if (!stillCurrent) {
                TrackLog.d("Player", "audio switch discarded; listener changed track", song.videoId)
                return
            }

            convertedFromVideo = song
            convertedAudioId = audio.videoId
            TrackLog.d("Player", "audio switch applying '${audio.title}' (${audio.videoId})", song.videoId)
            val target = audio.copy(
                isVideoOrigin = true,
                queueTier = song.queueTier,
                queueEntryId = song.queueEntryId,
                radioName = song.radioName,
                playbackSource = song.playbackSource,
                playbackSourceType = song.playbackSourceType,
                playbackSourceId = song.playbackSourceId,
            )
            if (!holdUntilAligned ||
                VersionAudioAligner.getCachedOffsetMs(song.videoId, target.videoId) != null ||
                YtMusicRepository.versionTimeMap(song.videoId, target.videoId) != null
            ) {
                optimisticVersionSong = target
            }
            // Let go of the bar *before* the command goes out: the service
            // raises it again the moment its own job starts, and releasing
            // first is what makes the handover correct whichever way that
            // command dispatches — inline or on the next turn of the loop.
            // The same line in the finally is the catch-all for every path
            // that never got this far, where nothing else would release it.
            if (holdUntilAligned) AppSettings.versionAlignmentInProgress.value = false
            c.swapToVersion(target)
        } finally {
            if (holdUntilAligned) AppSettings.versionAlignmentInProgress.value = false
            switchingAudioVersion = false
        }
    }

    /**
     * Resolve and apply the video version without replacing the audio row
     * up front. This is the inverse of switchToMusicOnly.
     */
    suspend fun switchToVideo(song: Song, pauseWhileResolving: Boolean) {
        val c = controller ?: return
        val index = c.currentMediaItemIndex
        if (index !in 0 until c.mediaItemCount ||
            c.currentMediaItem?.mediaId != song.videoId ||
            switchingAudioVersion
        ) return

        val resumeAfterResolution = pauseWhileResolving && c.playWhenReady
        switchingAudioVersion = true
        // Mirrors the music-only path: the bar lights up for the resolve and
        // the service keeps it lit through the measure-and-cut, and the row
        // stays on the audio version until that swap actually commits — see
        // [alignmentPending] at the toggle.
        val holdUntilAligned = AppSettings.smartVersionAlignment.value
        if (holdUntilAligned) AppSettings.versionAlignmentInProgress.value = true
        if (pauseWhileResolving) c.pause()
        try {
            TrackLog.d("Player", "video switch requested for '${song.title}'", song.videoId)
            val video = runCatching { YtMusicRepository.resolveVideo(song) }.getOrNull()
            val stillCurrent = c.currentMediaItemIndex == index &&
                c.currentMediaItem?.mediaId == song.videoId

            if (video == null || video.videoId == song.videoId) {
                TrackLog.w("Player", "video switch found no distinct video", song.videoId)
                if (song.videoId !in missingVersions) missingVersions += song.videoId
                if (stillCurrent) showQueueNotice(versionContext.getString(R.string.no_video_version))
                if (stillCurrent && resumeAfterResolution) c.play()
                return
            }
            if (!stillCurrent) {
                TrackLog.d("Player", "video switch discarded; listener changed track", song.videoId)
                return
            }

            convertedFromAudio = song
            convertedVideoId = video.videoId
            TrackLog.d("Player", "video switch applying '${video.title}' (${video.videoId})", song.videoId)
            val target = video.copy(
                queueTier = song.queueTier,
                queueEntryId = song.queueEntryId,
                radioName = song.radioName,
                playbackSource = song.playbackSource,
                playbackSourceType = song.playbackSourceType,
                playbackSourceId = song.playbackSourceId,
            )
            // Not while an alignment is still owed: claiming the video here
            // would show a version the player is not playing yet, and would
            // make the switch look finished before it had begun.
            if (!holdUntilAligned ||
                VersionAudioAligner.getCachedOffsetMs(song.videoId, target.videoId) != null ||
                YtMusicRepository.versionTimeMap(song.videoId, target.videoId) != null
            ) {
                optimisticVersionSong = target
            }
            // Released before the handover for the same reason as the
            // music-only path above: the service owns the flag from here, and
            // the finally only exists for the paths that never send.
            if (holdUntilAligned) AppSettings.versionAlignmentInProgress.value = false
            c.swapToVersion(target)
        } finally {
            if (holdUntilAligned) AppSettings.versionAlignmentInProgress.value = false
            switchingAudioVersion = false
        }
    }

    fun playFrom(
        allSongs: List<Song>,
        allIndex: Int,
        source: QueueSource,
        boundedContext: Boolean = false,
        continuationToken: String? = null,
    ) {
        // A Spotify page lists songs it has not found on YouTube Music yet (or
        // never will); those can't be queued, so play the rest in their order.
        if (allSongs.getOrNull(allIndex)?.isUnresolvedSpotify == true) return
        // Offline, the songs that stand blocked in the list are not queued: the rest play in their order.
        if (allSongs.getOrNull(allIndex)?.let { offlineBlocked?.song?.invoke(it) } == true) return
        val songs = allSongs.filterNot { it.isUnresolvedSpotify || offlineBlocked?.song?.invoke(it) == true }
        val index = songs.indexOf(allSongs.getOrNull(allIndex)).coerceAtLeast(0)
        playRequestGeneration++
        activeRadioSeed = null
        scope.launch {
            if (refusedByHost()) return@launch
            val c = controller ?: return@launch
            // Anything played by hand ends the DJ, and it gives the player back as it found it first.
            DjSession.leave()
            val currentTimeline = player.queue.takeIf { it.size == c.mediaItemCount }
                ?: (0 until c.mediaItemCount).map { c.getMediaItemAt(it).toSong() }
            val currentIndex = c.currentMediaItemIndex

            if (ListenTogether.state.value.inParty) {
                val selectedSong = songs.getOrNull(index) ?: return@launch
                val party = ListenTogether.state.value
                val partyQueue = party.queue.items
                val partyIndex = partyQueueIndexOf(party.queue, party.playback, party.playback.track?.videoId)
                val upcomingPartyTracks = if (partyIndex >= 0) {
                    partyQueue.drop(partyIndex + 1)
                } else {
                    emptyList()
                }
                val timeline = QueueCoordinator.buildPartyPlaybackQueue(
                    tappedSong = selectedSong,
                    source = source,
                    upcomingPartyTracks = upcomingPartyTracks,
                )
                c.playSongs(timeline, 0)
            } else {
                // A Cast session still owns the full queue on the phone so the
                // receiver can follow its existing queue semantics. The bounded
                // service path is local-player-only; the service repeats this
                // guard for commands that race a newly connected receiver.
                //
                // Any list too long to fit the window goes this way too, whatever
                // page it came from: a whole library in the player is a whole
                // library re-sent to every media controller on each queue edit.
                val bounded = boundedContext || songs.size > BoundedQueuePlanner.MAX_PHYSICAL_CONTEXT
                if (bounded && !CastController.state.value.casting) {
                    c.playBoundedContext(songs, index, source, continuationToken)
                } else {
                    val result = QueueCoordinator.buildContextQueue(
                        currentTimeline = currentTimeline,
                        currentIndex = currentIndex,
                        newContextSongs = songs,
                        selectedIndex = index,
                        contextSource = source,
                    )
                    c.playSongs(result.timeline, result.startIndex)
                }
            }
            // Start playback in the mini-player; the user opens the full view by tapping it.
        }
    }
    // Kept for entry points whose rows already carry their origin (notably a
    // collection action fetched before this callback). The explicit wrappers
    // below are preferred because a track's album is not necessarily where it
    // was played from.
    val play: (List<Song>, Int) -> Unit = { songs, index ->
        val first = songs.getOrNull(index)
        val source = QueueSource(
            title = first?.playbackSource ?: first?.albumName ?: queueLabel,
            type = first?.playbackSourceType ?: PlaybackSourceType.QUEUE,
            id = first?.playbackSourceId,
        )
        playFrom(songs, index, source)
    }
    LaunchedEffect(player.song?.videoId) {
        if (optimisticVersionSong?.videoId == player.song?.videoId ||
            (optimisticVersionSong != null && player.song?.videoId != convertedAudioId && player.song?.videoId != convertedVideoId && player.song?.videoId != keepVideoId)
        ) {
            optimisticVersionSong = null
        }
        if (activeRadioSeed?.first != player.song?.videoId) activeRadioSeed = null
        if (keepVideoId != player.song?.videoId) keepVideoId = null
        if (player.song?.videoId != convertedAudioId) {
            convertedFromVideo = null
            convertedAudioId = null
            switchingAudioVersion = false
        }
        if (player.song?.videoId != convertedVideoId) {
            convertedFromAudio = null
            convertedVideoId = null
            switchingAudioVersion = false
        }
    }

    /**
     * A song picked on its own — off a home card or a search hit — starts a
     * station rather than queueing the list it was shown in. Searching
     * "Perfect" and tapping the top hit otherwise queues twenty covers and
     * remixes of the same song. Album, artist and playlist pages keep [play],
     * where the surrounding list *is* the thing the user asked for.
     */
    val playRadio: (Song, QueueSource) -> Unit = { song, source ->
        playRequestGeneration++
        activeRadioSeed = null
        scope.launch {
            if (refusedByHost()) return@launch
            val c = controller ?: return@launch
            // Anything played by hand ends the DJ, and it gives the player back as it found it first.
            DjSession.leave()
            val currentTimeline = player.queue.takeIf { it.size == c.mediaItemCount }
                ?: (0 until c.mediaItemCount).map { c.getMediaItemAt(it).toSong() }
            val currentIndex = c.currentMediaItemIndex
            val oneOffQueue = QueueCoordinator.buildOneOffQueue(
                currentTimeline = currentTimeline,
                currentIndex = currentIndex,
                tappedSong = song,
                source = source,
            )
            c.playSongs(oneOffQueue, 0)
            // Start radio in the mini-player; the user opens the full view by tapping it.
        }
    }

    /**
     * Starts the explicit station offered by every song overflow menu.
     *
     * The related tracks come from YouTube Music's own RDAMVM watch queue.
     * Loading happens before the player is touched so a failed request cannot
     * destroy the queue already playing. Once ready, the whole old queue is
     * replaced in one Media3 operation.
     */
    val startRadio: (Song) -> Unit = { song ->
        val originalController = controller
        if (originalController != null && !refusedByHost()) {
            val request = ++playRequestGeneration
            // Ignore AutoPlay's tail: it may legitimately grow while the
            // request is in flight and does not mean the listener chose a
            // different queue. A new album/song queue does.
            val originalManualQueue = (0 until originalController.mediaItemCount)
                .map { originalController.getMediaItemAt(it) }
                .filterNot { it.fromAutoplay }
                .map { it.mediaId }
            scope.launch {
                val seed = song.copy(
                    radioName = song.title,
                    playbackSource = song.title,
                    playbackSourceType = PlaybackSourceType.SHARED_LINK,
                    playbackSourceId = song.videoId,
                )
                val related = loadAutoplayTracks(
                    context = context,
                    existing = listOf(seed),
                    seedSong = seed,
                    limit = INITIAL_RADIO_TRACKS,
                ).getOrElse {
                    if (request == playRequestGeneration) {
                        Toast.makeText(context, R.string.couldnt_load_tracks, Toast.LENGTH_SHORT).show()
                    }
                    return@launch
                }
                if (related.isEmpty()) {
                    if (request == playRequestGeneration) {
                        Toast.makeText(context, R.string.couldnt_load_tracks, Toast.LENGTH_SHORT).show()
                    }
                    return@launch
                }
                val activeController = controller
                val activeManualQueue = (0 until activeController.mediaItemCount)
                    .map { activeController.getMediaItemAt(it) }
                    .filterNot { it.fromAutoplay }
                    .map { it.mediaId }
                if (request != playRequestGeneration || activeManualQueue != originalManualQueue) {
                    return@launch
                }
                // Cancel any armed crossfade/AutoPlay work and erase the old
                // cold-start snapshot before the visible queue is replaced.
                DjSession.leave()
                activeController.beginRadioQueue()
                val currentIndex = activeController.currentMediaItemIndex
                val currentItem = activeController.currentMediaItem
                if (currentIndex >= 0 && currentItem?.mediaId == song.videoId) {
                    // Keep the current MediaItem itself untouched. Replacing it,
                    // even with the same song, reparses the source at position
                    // zero and audibly stops/restarts the track.
                    // Station first, old tail after: removing first leaves the
                    // current track briefly last, and AutoPlay answers that by
                    // appending this same radio a second time.
                    activeController.addMediaItems(currentIndex + 1, related.map { it.toMediaItem() })
                    val oldTail = currentIndex + 1 + related.size
                    if (oldTail < activeController.mediaItemCount) {
                        activeController.removeMediaItems(oldTail, activeController.mediaItemCount)
                    }
                    if (currentIndex > 0) activeController.removeMediaItems(0, currentIndex)
                    activeRadioSeed = song.videoId to song.title
                } else {
                    activeRadioSeed = null
                    activeController.playSongs(listOf(seed) + related, 0)
                }
                // Make this station — never the queue from before it — what a
                // fresh process restores, even if it is killed immediately.
                activeController.commitRadioQueue()
                Toast.makeText(
                    context,
                    context.getString(R.string.radio_started, song.title),
                    Toast.LENGTH_SHORT,
                ).show()
            }
        }
    }
    /**
     * A Top Picks card: opens the release, or starts the station behind it.
     *
     * A station is YouTube Music's own queue for it — the Supermix, the
     * artist's Mix, a mood playlist's radio — fetched only now, on the tap,
     * and loaded before the player is touched so a failed request leaves the
     * current queue playing. It then replaces the queue the way [startRadio]
     * does, and AutoPlay carries it on past its last track.
     */
    // What one of the lists made each day is called, in the listener's language.
    val mixTitle: (TopPick) -> String = { pick ->
        when (pick.kind) {
            TopPickKind.IN_LOOP -> context.getString(R.string.mix_in_loop)
            TopPickKind.GENRE_MIX -> context.getString(R.string.mix_genre, pick.title)
            TopPickKind.NEW_FOR_YOU -> context.getString(R.string.mix_new)
            TopPickKind.REDISCOVER -> context.getString(R.string.mix_rediscover)
            TopPickKind.LIKES_MIX -> context.getString(R.string.mix_likes)
            TopPickKind.DEEP_CUTS -> context.getString(R.string.mix_deep_cuts, pick.title)
            TopPickKind.ONE_YEAR_AGO -> context.getString(R.string.mix_one_year_ago)
            else -> context.getString(R.string.mix_because, pick.title)
        }
    }
    val playMix: (TopPick) -> Unit = { pick ->
        val mix = pick.browseId?.let { dev.auden.home.GeneratedMixes.get(it) }
        val songs = if (hideStreaming) mix?.songs?.filter { dev.auden.offline.OfflineSearch.isHere(it, hereIds) } else mix?.songs
        if (mix != null && !songs.isNullOrEmpty()) {
            playFrom(songs, 0, QueueSource(mixTitle(pick), PlaybackSourceType.BROWSE, mix.pageId))
        }
    }
    val openTopPick: (TopPick, String) -> Unit = { pick, label ->
        val browseId = pick.browseId
        if (pick.kind.isGeneratedList && browseId != null) {
            // A list made for the listener: its page, with its songs and the same moving cover; the play button on its
            // card is what starts it without opening it.
            viewModel.openDetail(
                browseId = browseId,
                title = mixTitle(pick),
                subtitle = pick.subtitle,
                thumbnailUrl = null,
                type = BrowseType.PLAYLIST,
            )
        } else if (pick.kind == TopPickKind.LATEST_RELEASE && browseId != null) {
            viewModel.openDetail(
                browseId = browseId,
                title = pick.title,
                subtitle = pick.artistName.orEmpty(),
                thumbnailUrl = pick.images.firstOrNull(),
            )
        } else if (controller != null && !refusedByHost()) {
            val request = ++playRequestGeneration
            scope.launch {
                val songs = TopPicks.queue(pick).getOrNull().orEmpty()
                if (request != playRequestGeneration) return@launch
                val activeController = controller ?: return@launch
                if (songs.isEmpty()) {
                    Toast.makeText(context, R.string.couldnt_load_tracks, Toast.LENGTH_SHORT).show()
                    return@launch
                }
                val sourceId = pick.watch?.playlistId ?: pick.mood?.name
                val station = songs.map {
                    it.copy(
                        radioName = label,
                        playbackSource = label,
                        playbackSourceType = PlaybackSourceType.HOME,
                        playbackSourceId = sourceId,
                    )
                }
                activeRadioSeed = null
                DjSession.leave()
                activeController.beginRadioQueue()
                activeController.playSongs(station, 0)
                activeController.commitRadioQueue()
            }
        }
    }
    /**
     * A Find Your Mood tile, on Home or on its Show all grid: that mood's
     * station, steered by the same scene words the Mood for You card was
     * built with.
     */
    val playMood: (TopPickMood, String) -> Unit = { mood, title ->
        val hints = topPicks?.firstOrNull { it.kind == TopPickKind.MOOD }?.hints
        openTopPick(
            if (hints != null) TopPicks.moodStation(mood, hints) else TopPicks.moodStation(mood),
            title,
        )
    }
    val addToQueue: (Song) -> Unit = { song ->
        scope.launch {
            if (refusedByHost()) return@launch
            // The end of what the user queued, not the end of the queue: a song
            // asked for by name outranks whatever AutoPlay lined up behind it.
            controller?.let {
                if (ListenTogether.state.value.inParty) {
                    val upcoming = (it.mediaItemCount - (it.currentMediaItemIndex + 1)).coerceAtLeast(0)
                    if (upcoming >= 25) {
                        showQueueNotice(context.getString(R.string.party_queue_full, 25))
                        return@launch
                    }
                }
                val current = it.currentMediaItem?.toSong()
                val timeline = player.queue.takeIf { q -> q.size == it.mediaItemCount }
                    ?: (0 until it.mediaItemCount).map { idx -> it.getMediaItemAt(idx).toSong() }
                val at = QueueCoordinator.findUserQueueInsertionIndex(
                    timeline = timeline,
                    currentIndex = it.currentMediaItemIndex,
                    isNext = false,
                )
                val queued = song.copy(
                    radioName = current?.radioName,
                    playbackSource = current?.playbackSource ?: queueLabel,
                    playbackSourceType = current?.playbackSourceType ?: PlaybackSourceType.QUEUE,
                    playbackSourceId = current?.playbackSourceId,
                ).asQueueEntry(QueueTier.USER_QUEUE)
                it.addMediaItem(at, queued.toMediaItem())
                showQueueNotice(context.getString(R.string.song_added_to_queue))
            }
        }
    }
    val playNext: (Song) -> Unit = { song ->
        scope.launch {
            if (refusedByHost()) return@launch
            controller?.let {
                if (ListenTogether.state.value.inParty) {
                    val upcoming = (it.mediaItemCount - (it.currentMediaItemIndex + 1)).coerceAtLeast(0)
                    if (upcoming >= 25) {
                        showQueueNotice(context.getString(R.string.party_queue_full, 25))
                        return@launch
                    }
                }
                val current = it.currentMediaItem?.toSong()
                val timeline = player.queue.takeIf { q -> q.size == it.mediaItemCount }
                    ?: (0 until it.mediaItemCount).map { idx -> it.getMediaItemAt(idx).toSong() }
                val at = QueueCoordinator.findUserQueueInsertionIndex(
                    timeline = timeline,
                    currentIndex = it.currentMediaItemIndex,
                    isNext = true,
                )
                val queued = song.copy(
                    radioName = current?.radioName,
                    playbackSource = current?.playbackSource ?: queueLabel,
                    playbackSourceType = current?.playbackSourceType ?: PlaybackSourceType.QUEUE,
                    playbackSourceId = current?.playbackSourceId,
                ).asQueueEntry(QueueTier.USER_QUEUE)
                it.addMediaItem(at, queued.toMediaItem())
                showQueueNotice(context.getString(R.string.song_will_play_next))
            }
        }
    }
    val onSongSwipe: (Song) -> Unit = { song ->
        if (AppSettings.swipeToPlayNext.value) playNext(song) else addToQueue(song)
    }

    /**
     * Opens an artist or release page given its browse id — or, failing that,
     * its name.
     *
     * Replay's charts are the reason this exists. An artist there is counted by
     * *name*, because a name is the only thing every track carries: a browse id
     * rides along only when the row that queued the track happened to have one,
     * which for a home-feed card or an AutoPlay suggestion it does not. So half
     * the rows on a chart would have nothing to open, and a row that does
     * nothing when tapped is worse than a row that isn't tappable — it reads as
     * the app having failed rather than as the app not offering.
     *
     * Searching for the name is what the user would do next anyway, and it is
     * what the app already does to find a video's catalogue release (see
     * [YtMusicRepository.resolveAudio]). A search that finds nothing says so,
     * which is at least an answer.
     */
    fun openByName(
        browseId: String?,
        name: String,
        subtitle: String?,
        type: BrowseType,
        artwork: String? = null,
    ) {
        if (browseId != null) {
            val credit = subtitle ?: context.getString(
                if (type == BrowseType.ARTIST) R.string.artist else R.string.album,
            )
            viewModel.openDetail(browseId, name, credit, artwork, type)
            return
        }
        scope.launch {
            val filter = if (type == BrowseType.ARTIST) {
                SearchFilter.ARTISTS
            } else {
                SearchFilter.ALBUMS
            }
            val query = listOfNotNull(name, subtitle).joinToString(" ")
            val hit = YtMusicRepository.search(query, filter).getOrNull()
                ?.filterIsInstance<SearchResult.Browse>()
                ?.firstOrNull()
                ?.item
            if (hit == null) {
                Toast.makeText(
                    context,
                    context.getString(R.string.couldnt_find, name),
                    Toast.LENGTH_SHORT,
                ).show()
            } else {
                viewModel.openDetail(
                    hit.browseId,
                    hit.title,
                    hit.subtitle,
                    hit.thumbnailUrl ?: artwork,
                    hit.type,
                )
            }
        }
    }

    /**
     * A whole album, playlist or library list onto the queue in one go.
     *
     * [next] picks which of the two positions the single-track menu already
     * offers it lands in — straight after the current track, or behind
     * everything else the user queued but still ahead of AutoPlay (see
     * [addToQueue]). The list keeps its own running order either way: this
     * *adds* a release, it doesn't start one, so [QueueShuffle] has no say here.
     *
     * There is usually nothing on screen to show for it — the queue panel is
     * shut, the current track carries on — so the count is said out loud, the
     * same way a batch download is.
     */
    val queueSongs: (List<Song>, Boolean) -> Unit = { songs, next ->
        if (songs.isNotEmpty()) {
            scope.launch {
                if (refusedByHost()) return@launch
                val c = controller
                if (c == null || c.mediaItemCount == 0) {
                    // Nothing to queue behind. "Add to queue" on a silent
                    // player can only mean start here — and adding without
                    // preparing would leave the list sitting in a player that
                    // never gets round to it.
                    play(songs, 0)
                } else {
                    val toAdd = if (ListenTogether.state.value.inParty) {
                        val upcoming = (c.mediaItemCount - (c.currentMediaItemIndex + 1)).coerceAtLeast(0)
                        val slotsLeft = (25 - upcoming).coerceAtLeast(0)
                        if (slotsLeft <= 0) {
                            showQueueNotice(context.getString(R.string.party_queue_full, 25))
                            return@launch
                        }
                        songs.take(slotsLeft)
                    } else {
                        songs
                    }
                    val timeline = player.queue.takeIf { q -> q.size == c.mediaItemCount }
                        ?: (0 until c.mediaItemCount).map { idx -> c.getMediaItemAt(idx).toSong() }
                    val at = QueueCoordinator.findUserQueueInsertionIndex(
                        timeline = timeline,
                        currentIndex = c.currentMediaItemIndex,
                        isNext = next,
                    )
                    val current = c.currentMediaItem?.toSong()
                    c.addMediaItems(
                        at,
                        toAdd.map {
                            it.copy(
                                radioName = current?.radioName,
                                playbackSource = current?.playbackSource ?: queueLabel,
                                playbackSourceType = current?.playbackSourceType
                                    ?: PlaybackSourceType.QUEUE,
                                playbackSourceId = current?.playbackSourceId,
                            ).asQueueEntry(QueueTier.USER_QUEUE).toMediaItem()
                        },
                    )
                    val message = context.resources.getQuantityString(
                        if (next) R.plurals.songs_will_play_next else R.plurals.songs_added_to_queue,
                        toAdd.size,
                        toAdd.size,
                    )
                    showQueueNotice(message)
                }
            }
        }
    }
    val addSongsToQueue: (List<Song>) -> Unit = { songs -> queueSongs(songs, false) }
    val playSongsNext: (List<Song>) -> Unit = { songs -> queueSongs(songs, true) }

    // ---- Links from outside the app ----

    /**
     * A YouTube Music link tapped elsewhere on the device, a link shared into
     * BitChord, or "play something" said to the assistant — see [MusicLink].
     *
     * Keyed on the controller as well as the request, because a link is as
     * often as not what cold-starts the app: the session it has to play into is
     * still connecting the first time this runs, and returning empty-handed
     * without spending the request is what lets the second run serve it.
     */
    val linkRequest by MusicLink.pending.collectAsStateWithLifecycle()
    LaunchedEffect(linkRequest, controller) {
        val request = linkRequest ?: return@LaunchedEffect
        // Nothing here can be served without somewhere to play it — even the
        // branches that only push a page are a beat away from a tap on one of
        // its rows, and half-serving a request would spend it.
        val session = controller ?: return@LaunchedEffect
        when (request) {
            is LinkRequest.Track -> {
                val song = YtMusicRepository.trackLinks(request.videoId).getOrNull()
                if (song == null) {
                    Toast.makeText(
                        context,
                        context.getString(R.string.couldnt_open_link),
                        Toast.LENGTH_SHORT,
                    ).show()
                } else {
                    // A link is one song named on purpose, which is exactly the
                    // case [playRadio] exists for: play it and let AutoPlay
                    // carry on, rather than queueing something around it.
                    playRadio(
                        song,
                        QueueSource(sharedLinkLabel, PlaybackSourceType.SHARED_LINK, song.videoId),
                    )
                }
            }
            is LinkRequest.Page -> {
                dismissPlayer()
                // Titled by the page itself once it lands — a link carries a
                // browse id and nothing else. See MainViewModel.openDetail.
                viewModel.openDetail(request.browseId, title = "")
            }
            is LinkRequest.Search -> {
                val songs = if (!request.play) null else {
                    YtMusicRepository.search(request.query, SearchFilter.SONGS).getOrNull()
                        ?.filterIsInstance<SearchResult.Track>()
                }
                val top = songs?.firstOrNull()?.song
                if (top != null) {
                    playRadio(top, QueueSource(searchLabel, PlaybackSourceType.SEARCH))
                } else {
                    // Either the link was a search to look at, or "play X"
                    // found nothing to start — and the results are a better
                    // answer to a spoken request than silence is.
                    dismissPlayer()
                    navigator.clear()
                    selectedTab = TAB_SEARCH
                    viewModel.searchFor(request.query)
                }
            }
            // "Play music", nothing named. The playback service restores its
            // bounded queue before the controller connects, so this resumes
            // both a live session and one recovered after process death.
            LinkRequest.Resume -> if (session.mediaItemCount > 0) session.play()
            // A file from a file manager. The read grant that came with the
            // intent lasts as long as this task; a persistable one, when the
            // sender offered it, keeps the track playable after a restart.
            is LinkRequest.LocalFile -> {
                runCatching {
                    context.contentResolver.takePersistableUriPermission(
                        request.uri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION,
                    )
                }
                val song = LocalMediaRepository.songFromUri(context, request.uri)
                playFrom(
                    listOf(song),
                    0,
                    QueueSource(openedFileLabel, PlaybackSourceType.SHARED_LINK, song.localUri),
                )
                showNowPlaying = true
            }
        }
        MusicLink.handled()
    }

    // ---- Album / playlist menu ----

    /**
     * Holding an album or playlist card, wherever one is drawn.
     *
     * Artists are left out. An artist page is a selection of their work rather
     * than a running order, and "add Radiohead to the queue" has no answer that
     * isn't a guess — so holding an artist card does nothing, as it did before.
     */
    val onBrowseLongPress: (ShelfItem) -> Unit = { item ->
        val id = item.browseId
        val type = id?.let { viewModel.browseTypeOf(it) }
        if (id != null) {
            openBrowseMenu(
                BrowseTarget(
                    browseId = id,
                    title = item.title,
                    subtitle = item.subtitle,
                    thumbnailUrl = item.thumbnailUrl,
                    type = type ?: BrowseType.OTHER,
                    downloadId = downloadIdFor(id),
                ),
            )
        }
    }

    /**
     * The track a song card stands for, or null if the card is a collection.
     *
     * The card's own subtitle is billed as "Song • Chelsea Wolfe"; only the
     * credit belongs in the field the player, mini player and everything
     * downstream read.
     */
    val shelfSong: (ShelfItem) -> Song? = { item ->
        item.videoId?.let { videoId ->
            Song(
                videoId = videoId,
                title = item.title,
                artist = InnertubeParser.artistFromSubtitle(item.subtitle),
                thumbnailUrl = item.thumbnailUrl,
                localUri = item.localUri,
                isVideo = item.isVideo,
            )
        }
    }

    /**
     * Holding a card on a feed whose shelves mix tracks with collections —
     * Quick picks and Recently played are songs, Listen again is either.
     *
     * [onBrowseLongPress] alone answered only half of them: a track card
     * carries a videoId and no browse id, so holding one fell through its
     * null check and nothing opened. Dispatched on the same test as the tap
     * below, so a card that plays a song offers the track menu and a card that
     * opens a page offers the album / playlist one.
     */
    val onShelfLongPress: (ShelfItem) -> Unit = { item ->
        val song = shelfSong(item)
        if (song != null) openSongMenu(song) else onBrowseLongPress(item)
    }

    /**
     * Hands [action] the target's whole track list.
     *
     * A card has no tracks behind it — its page was never opened — so the
     * listing is fetched first, all of it, and the menu that asked has already
     * closed by the time it lands. A release page's overflow passes the rows it
     * is already showing and this is immediate.
     *
     * Album rows arrive with no album name of their own, the same way they do on
     * the page (see `withAlbum` below), so the title is stamped on here too —
     * otherwise a track queued from an album card reaches the player and the
     * download folder with nothing to file it under.
     */
    val withBrowseSongs: (BrowseTarget, (List<Song>) -> Unit) -> Unit = { target, action ->
        val stamp: (List<Song>) -> Unit = { songs ->
            action(
                songs.map { song ->
                    song.copy(
                        albumName = if (target.type == BrowseType.ALBUM) {
                            song.albumName ?: target.title
                        } else {
                            song.albumName
                        },
                        playbackSource = target.title,
                        playbackSourceType = PlaybackSourceType.BROWSE,
                        playbackSourceId = target.browseId,
                    )
                },
            )
        }
        when {
            target.songs.isNotEmpty() -> stamp(target.songs)
            target.browseId == null ->
                Toast.makeText(context, context.getString(R.string.no_tracks_here), Toast.LENGTH_SHORT).show()
            else -> viewModel.collectSongs(target.browseId, target.thumbnailUrl) { result ->
                result.fold(
                    onSuccess = stamp,
                    onFailure = {
                        val message = it.message ?: context.getString(R.string.couldnt_load_tracks)
                        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                    },
                )
            }
        }
    }

    // ---- Downloads ----
    // Two permissions, and never both on one device: writing to the shared
    // Music folder needs storage access below API 29 and none at all from
    // 29 on, where MediaStore grants an app its own rows; notifications are
    // only asked for from API 33. So the branches below are mutually exclusive
    // by SDK level, and nothing here can stack two dialogs on each other.
    var downloadPending by remember { mutableStateOf<List<Song>>(emptyList()) }
    /**
     * What the pending batch was asked for as, held alongside it for the same
     * reason: the storage-permission dialog is a round trip through another
     * process, and the release has to survive it or a whole album granted
     * permission arrives as forty loose tracks.
     */
    var downloadPendingFrom by remember { mutableStateOf<DownloadTarget?>(null) }
    val notifyPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { /* Refusing costs the progress notification, not the download. */ }
    val storagePermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        val songs = downloadPending
        val from = downloadPendingFrom
        downloadPending = emptyList()
        downloadPendingFrom = null
        when {
            songs.isEmpty() -> Unit
            granted && from != null && dev.auden.toppicks.TopPickSync.isPick(from.id) ->
                dev.auden.toppicks.TopPickSync.subscribe(context, from.id)
            granted -> {
                songs.forEach { Downloads.enqueue(context, it, from?.title) }
                if (from != null) Downloads.markRequested(from.id, songs.map { it.videoId })
            }
            // The one case where refusing is fatal: below API 29 there is no
            // other way to reach the Music folder.
            else -> Toast
                .makeText(context, context.getString(R.string.storage_required_save), Toast.LENGTH_SHORT)
                .show()
        }
    }
    val mediaPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            viewModel.reloadLocalDetail("local:all")
            viewModel.reloadLocalDetail("local:downloads")
            viewModel.loadLibrarySongs()
        } else {
            Toast.makeText(context, context.getString(if (onboardingRequestedMediaPermission) R.string.setup_permission_declined else R.string.storage_required_read), Toast.LENGTH_SHORT).show()
        }
        onboardingRequestedMediaPermission = false
    }
    val mediaPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Manifest.permission.READ_MEDIA_AUDIO
    } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
    }
    val onboardingPlaylistPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            onboardingImportBusy = true
            try {
                dev.auden.library.io.PlaylistTransfer.import(context, uri, searchOnline = true).fold(
                    onSuccess = { showQueueNotice(context.getString(R.string.playlist_imported, it.name, it.local + it.online, it.total)) },
                    onFailure = { showQueueNotice(context.getString(R.string.playlist_import_failed)) },
                )
            } finally { onboardingImportBusy = false }
        }
    }
    val onboardingBackupPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            onboardingImportBusy = true
            try {
                com.music.bitchord.data.stats.Backup.importFrom(context, uri).fold(
                    onSuccess = {
                        onboardingBackupStatus = context.getString(R.string.import_succeeded, it.months.toString(), it.from)
                        viewModel.loadLibrarySongs()
                    },
                    onFailure = { onboardingBackupStatus = context.getString(R.string.import_failed, it.message ?: context.getString(R.string.unknown_error)) },
                )
            } finally { onboardingImportBusy = false }
        }
    }
    // The gallery, then a cropper, then the photo: see rememberProfilePhotoPicker.
    val onboardingPhotoPicker = dev.auden.profile.rememberProfilePhotoPicker(
        onBusy = { onboardingImportBusy = it },
        onFailed = { showQueueNotice(context.getString(R.string.setup_photo_failed)) },
    )
    // Shared by the Library tab itself and by a shelf's "Show all" page, so a
    // card opens the same way from either.
    // The Library's "new playlist" tile. With an account there are two places to put it, so the tile lifts
    // into a menu to ask; without one there is only the device and the form opens directly.
    val openNewPlaylist: () -> Unit = {
        com.music.bitchord.ui.components.LongPressOrigin.consume()
        showNewPlaylistTypes = true
    }
    // The device folder opened from its row on the Library page: its page is pushed over the page it came from
    // instead of fading in, and slides back out the same way. Cleared once the folder has left the stack.
    var pushedFolder by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(detailStack) {
        val open = pushedFolder
        if (open != null && detailStack.none { it.browseId == open }) {
            // Not before the page has finished sliding out: it is still drawn, opaque, until then.
            kotlinx.coroutines.delay(700)
            if (detailStack.none { it.browseId == open }) pushedFolder = null
        }
    }
    val onLibraryItemClick: (ShelfItem) -> Unit = { item ->
        item.browseId?.let { id ->
            if ((id == "local:all" || id == "local:downloads") && !LocalMediaRepository.hasStoragePermission(context)) {
                mediaPermissionLauncher.launch(mediaPermission)
            }
            // Opened from a shelf's "Show all" page, it stacks over the grid
            // exactly as one opened from the Library tab stacks over that, so
            // back from the release lands on the grid rather than skipping
            // past it.
            viewModel.openDetail(
                browseId = id,
                title = item.title,
                subtitle = item.subtitle,
                thumbnailUrl = item.thumbnailUrl,
            )
        }
    }
    // Takes a list so a single tap on an album/playlist header can queue the
    // whole thing — the permission dance only needs to happen once for the
    // batch, not once per track.
    //
    // [from] is what the list *is*, when it is a release rather than a
    // selection: an album or a playlist. It is recorded whole, so the Downloads
    // page can offer the thing that was tapped back rather than the forty rows
    // it decomposed into — see [Downloads.rememberCollection]. Null for a single
    // track, which is not a release however many of them are asked for one at a
    // time.
    val startDownload: (List<Song>, DownloadTarget?) -> Unit = start@{ requested, from ->
        val saved = Downloads.saved.value
        if (from != null && dev.auden.toppicks.TopPickSync.isPick(from.id)) {
            // A Top pick is downloaded to be followed, not once: see TopPickSync.
            if (!AppSettings.downloadsAllowedNow) {
                Toast.makeText(context, context.getString(R.string.wifi_only_download_refusal), Toast.LENGTH_LONG).show()
                return@start
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            ) {
                notifyPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
            if (AppSettings.exportDownloads.value && DownloadStore.needsLegacyPermission() &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED
            ) {
                downloadPending = requested
                downloadPendingFrom = from
                storagePermission.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
            } else {
                dev.auden.toppicks.TopPickSync.subscribe(context, from.id)
            }
            return@start
        }
        // Asked for by the listener, the ones already here too: no longer only a Top pick's.
        dev.auden.toppicks.TopPickStore.claim(requested.map { it.videoId }, saved)
        // Already on disk, and already queued or running: neither needs asking
        // again. What's left is what a tap on "Download" actually means.
        //
        // The release's cover is stamped onto any row that hasn't got one, as a
        // last check before the tap becomes a file.
        //
        // An album page bills its artwork once, in the header — its track rows
        // carry no thumbnail at all, see [InnertubeParser.parseResponsiveListItem]
        // — and a row that reaches [MediaTagger.artworkFor] with a null url is a
        // track saved with no cover in the file and none in [SavedSongMetadata]
        // either, so nothing downstream can draw one afterwards.
        // `MainViewModel.withArtwork` normally fills those in as a page loads and
        // covers the usual route here; this is the backstop for a list that
        // reached this function some other way, and it is worth having precisely
        // because the failure is silent and permanent — the file is written
        // without a cover, and re-downloading adopts the untagged copy rather
        // than replacing it.
        val songs = requested
            // Files already on the device and unmatched Spotify rows have nothing to fetch.
            .filter {
                (it.videoId !in saved || Downloads.verifiedSavedUri(it.videoId) == null) && it.localUri == null && !it.isMatchPending && !it.isMatchMissing &&
                    // A file on the device already is this song.
                    !dev.auden.library.links.LocalLinks.has(it)
            }
            .map { song ->
                val cover = from?.thumbnailUrl
                if (song.thumbnailUrl.isNullOrBlank() && !cover.isNullOrBlank()) {
                    song.copy(thumbnailUrl = cover)
                } else {
                    song
                }
            }
        // Asked here as well as inside [Downloads.enqueue] — not instead of it.
        // Enqueue is the invariant and has to refuse whoever calls it, including
        // the storage-permission continuation below, which resumes long enough
        // after this check for the connection to have changed under it. This is
        // the one place that knows the tap was for forty tracks and can say so
        // once, rather than leaving forty identical failed rows to be read.
        // A copy out of the song cache spends no data, so Wi-Fi only does not
        // refuse a batch that has one — [Downloads.enqueue] still refuses the
        // tracks in it that would need the network.
        val blocked = songs.isNotEmpty() && !AppSettings.downloadsAllowedNow &&
            songs.none { Downloads.servableFromCache(it.videoId) }
        if (songs.isNotEmpty() && !blocked) {
            val needsStorage = AppSettings.exportDownloads.value && DownloadStore.needsLegacyPermission() &&
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.WRITE_EXTERNAL_STORAGE,
                ) != PackageManager.PERMISSION_GRANTED

            // Asked for here rather than at launch because here is where it means
            // something: a download is the first thing this app does that the user
            // is expected to walk away from.
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS,
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                notifyPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            }

            if (needsStorage) {
                downloadPending = songs
                downloadPendingFrom = from
                storagePermission.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
            } else {
                songs.forEach { Downloads.enqueue(context, it, from?.title) }
                if (from != null) Downloads.markRequested(from.id, songs.map { it.videoId })
            }
            // Said once per addon and reason per session, and only for a batch
            // that will reach the sources at all — a copy out of the song cache
            // never asks them. Without it the addon was passed over in silence
            // and the file simply arrived from JioSaavn or YouTube.
            if (!songs.all { Downloads.servableFromCache(it.videoId) }) {
                SourceRegistry.addonsLeftOutOfDownloads()
                    .firstOrNull { (config, why) -> explainedDownloadExclusions.add("${config.id}:$why") }
                    ?.let { (config, why) -> addonLeftOutOfDownload = config.displayName to why }
            }
        }
        // Recorded for everything that was asked for, not just what still has to
        // be fetched: a release whose tracks are already on the device is still
        // that release, and the point of the record is to group them. Skipped
        // only when the whole batch was refused, since then there will be
        // nothing on disk for it to group.
        if (from != null && !blocked) {
            // Downloading a whole album or playlist keeps it: it is added to the library as the Add button would, so
            // it is there, dated, once the files are. A list that is already the library's (its own id is `local:`)
            // or already has its copy is left alone.
            if (!from.id.startsWith("local:") && viewModel.deviceCopyOf(from.id) == null) {
                viewModel.saveToDevice(from.id, from.title, from.thumbnailUrl)
            }
            // A device playlist is a list of the library already and answers for its own downloads off its songs: a
            // record of it as a downloaded release would show it twice, there and in the library's sections.
            if (!from.id.startsWith(OfflinePlaylists.PREFIX)) {
                Downloads.rememberCollection(from, requested)
                // An album keeps its whole track list, in its order, so its page shows every track offline.
                if (!from.playlist) Downloads.rememberTracklist(from.id, requested)
            }
            // A collection cover is not part of any audio file. Cache the
            // header image separately so its Downloads card still has artwork
            // with no connection, then atomically replace the remote URL in
            // the persisted collection record.
            if (!from.thumbnailUrl.isNullOrBlank() && !from.id.startsWith(OfflinePlaylists.PREFIX)) {
                scope.launch(Dispatchers.IO) {
                    MediaTagger.cacheArtwork(context.applicationContext, from.thumbnailUrl)
                        ?.let { Downloads.rememberCollectionArtwork(from.id, it) }
                }
            }
        }
        when {
            // The row's own icon reports a queued download, so a single tap
            // normally needs no toast — but a refused one leaves the row exactly
            // as it was, and a button that visibly does nothing is worse than a
            // long message. So this one is said whatever the count.
            blocked -> Toast.makeText(
                context,
                context.getString(R.string.wifi_only_download_refusal),
                Toast.LENGTH_LONG,
            ).show()
            requested.size > 1 -> {
                val message = if (songs.isEmpty()) {
                    context.getString(R.string.already_downloaded)
                } else {
                    context.resources.getQuantityString(
                        R.plurals.downloading_song_count,
                        songs.size,
                        songs.size,
                    )
                }
                Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
            }
        }
    }
    // The Cached songs folder's download buttons. The song cache already holds
    // these tracks, so they are saved from its copy — no data spent, no
    // connection needed — rather than fetched afresh at the Download quality
    // setting. See [Downloads.preferCachedCopy]. The folder's own second line
    // ("YouTube · 4.2 MB") is the cache's, not the file's, and stays behind.
    val downloadFromCache: (List<Song>) -> Unit = { songs ->
        val cleaned = songs.map { it.copy(downloadFormat = null, localDateAddedSeconds = null) }
        Downloads.preferCachedCopy(cleaned.map { it.videoId })
        startDownload(cleaned, null)
    }
    val removedFromCacheMessage = stringResource(R.string.removed_from_cache)
    // Takes tracks out of the song cache — the folder's selection, or one
    // song's menu. The open folder re-reads itself off [AudioCache.contentsChanged].
    val removeFromCache: (List<Song>) -> Unit = { songs ->
        scope.launch {
            val removed = songs.sumOf { AudioCache.remove(it.videoId) }
            if (removed > 0) showQueueNotice(removedFromCacheMessage)
        }
    }
    /**
     * One track on its own, which is never a release.
     *
     * A track reached through AutoPlay or a radio queue often has no duration
     * string at all — YouTube's watch-queue rows don't always send
     * `lengthText` — while the player itself knows exactly how long the same
     * track runs once it has loaded. Backfilled from there when it's the song
     * on screen, so downloading it isn't handed a duration of zero and
     * silently skipped for lyrics — see [LyricsTag.forTrack].
     */
    val downloadSong: (Song) -> Unit = { song ->
        val withDuration = if (song.durationMillis() <= 0L &&
            player.song?.videoId == song.videoId && player.durationMs > 0L
        ) {
            song.copy(durationText = formatDurationText(player.durationMs))
        } else {
            song
        }
        startDownload(listOf(withDuration), null)
    }

    // Content padding leaves room for the frosted bar above and the tab bar
    // (plus mini player) below, so nothing is ever trapped under the glass.
    //
    // The top is measured off the bar rather than guessed at: the bar is pinned
    // under the status bar inset, and that inset varies by device and by window,
    // so a fixed number only ever lines up on the one device it was picked on.
    // See [topBarContentPadding].
    val listPadding = PaddingValues(
        top = topBarContentPadding(),
        bottom = if (player.song != null) 210.dp else 140.dp,
    )

    // The four main tabs (Home, Explore, Library, DJ) carry their title as the first row of the list, as tall as the
    // bar's row, so the list starts right under the status bar and the title sits level with the account pill.
    val titledListPadding = PaddingValues(
        top = topBarHeight() - TopBarContentHeight,
        bottom = listPadding.calculateBottomPadding(),
    )

    // What colour the page currently under the bars is. The fades either end
    // of the screen are flat colour wherever their blur has least to say, so
    // handing them the theme's background puts a black band on a page that is
    // washed in an artwork's colour instead. Off a detail page this resolves
    // to the theme's background anyway, which is exactly right there.
    //
    // An artist page is coloured from Apple's art when it has some, so this has
    // to read the same source the page does or the bars stay the YouTube photo's
    // colour while the page beneath them has moved on.
    val appleArtVersion by AppleArtistArtRepository.updates.collectAsStateWithLifecycle()
    val detailApple = remember(topDetail?.browseId, topDetail?.type, appleArtVersion) {
        topDetail?.takeIf { it.type == BrowseType.ARTIST }
            ?.let { AppleArtistArtRepository.cached(it.browseId) }
    }
    val detailPalette = rememberArtworkPalette(
        imageUrl = detailApple?.heroUrl ?: topDetail?.thumbnailUrl,
        keyColors = detailApple?.keyColors(),
    )

    // One set of numbers for the cards, the page, the stories and the shared
    // picture, so they cannot disagree. Read while any of them is on screen —
    // which includes the Library tab, since the cards live at the top of it.
    // See [rememberReplayState].
    val replayYear = com.music.bitchord.ui.replay.year.rememberReplayYearEntry(
        homeShown = selectedTab == TAB_HOME,
        controller = controller,
    )
    val replayOpen = route == AppRoute.Replay || replayStory != null || showReplayShare ||
        (selectedTab == TAB_LIBRARY && detail == null && route == null)
    val (replay, setReplayPeriod) = rememberReplayState(replayOpen)
    val replayCards = remember(replay.summary) {
        replay.summary?.takeUnless { it.isEmpty }?.cards(context).orEmpty()
    }

    // ---- The track in the player ----
    // Whatever started this track knew its title and its artwork, but rarely
    // which album or artist page it belongs to. Fill that in while the player
    // is actually up — when the sheet is raised, so playing an album from the
    // mini player still costs nothing.
    val playerShowing = showNowPlaying
    var links by remember { mutableStateOf<Song?>(null) }
    LaunchedEffect(player.song?.videoId, playerShowing) {
        links = null
        linksLoading = false
        if (!playerShowing) return@LaunchedEffect
        val current = player.song ?: return@LaunchedEffect
        if (current.albumId != null && current.artistId != null) return@LaunchedEffect
        linksLoading = true
        links = YtMusicRepository.trackLinks(current.videoId).getOrNull()
        linksLoading = false
    }
    val playerSong = player.song?.let { current ->
        val extra = links?.takeIf { it.videoId == current.videoId } ?: return@let current
        current.copy(
            artistId = current.artistId ?: extra.artistId,
            albumId = current.albumId ?: extra.albumId,
            albumName = current.albumName ?: extra.albumName,
        )
    }
    // The three-dot menu snapshots the track into songActions when it's opened,
    // so a menu opened before the lookup above resolves would otherwise be
    // stuck without album/artist rows even after the ids come in. Keep it in
    // sync while it's showing this track.
    LaunchedEffect(playerSong) {
        if (playerSong != null && songActions?.videoId == playerSong.videoId) {
            songActions = playerSong
        }
    }

    // The player's whole parameter list, kept apart from the sheet that
    // mounts it so the sheet's own setup reads on its own.
    val nowPlaying: @Composable (Song) -> Unit = { song ->
        val effectiveSong = optimisticVersionSong?.takeIf {
            it.videoId == convertedAudioId || it.videoId == convertedVideoId || it.videoId == keepVideoId ||
            it.videoId == YtMusicRepository.cachedAudioVersion(song.videoId)?.videoId ||
            it.videoId == YtMusicRepository.cachedVideoVersion(song.videoId)?.videoId
        } ?: song
        val displayedSong = activeRadioSeed
            ?.takeIf { (videoId, _) -> effectiveSong.radioName == null && videoId == effectiveSong.videoId }
            ?.let { (videoId, name) ->
                effectiveSong.copy(
                    radioName = name,
                    playbackSource = name,
                    playbackSourceType = PlaybackSourceType.SHARED_LINK,
                    playbackSourceId = videoId,
                )
            }
            ?: effectiveSong
        val playedBy = partyState
            .takeIf {
                it.inParty && it.playback.track?.videoId == displayedSong.videoId
            }
            ?.playback
            ?.let { playback ->
                playback.startedByName?.takeIf(String::isNotBlank)
                    ?: partyState.members.firstOrNull {
                        it.memberId == playback.startedBy
                    }?.displayName?.takeIf(String::isNotBlank)
            }
        // The DJ's own player while it is on and speaking, or choosing: its line, its waveform, and the way
        // to ask for more. While a song of the set plays, the player is the usual one, without a queue.
        val djRunning by DjSession.state.collectAsStateWithLifecycle()
        val djScreen = djRunning.pending || (djRunning.running && displayedSong.isDjClip)
        val openDjMenu: () -> Unit = {
            djMenuAnchor = MenuAnchor.consume()
            djMenuUp = true
            // Taken on the frame the menu opens on, like the ⋯ menu's.
            if (!AppSettings.reduceDynamicBlur.value && !playerLiveCanvas) playerBackdrop.capture()
        }
        val djSurprise: () -> Unit = {
            if (!djScreen) {
                // The player as it is stays under the DJ's while that spreads from the button.
                djRevealOrigin = MenuAnchor.consume()?.center
                djRevealProgress.floatValue = 0f
                djRevealing = true
                djReveal++
            }
            DjSession.request(context, "")
        }
        Box(Modifier.fillMaxSize()) {
        if (!djScreen || djRevealing) NowPlayingScreen(
            song = displayedSong,
            playedBy = playedBy,
            accountName = audenProfile.name.takeIf { !audenProfile.isPlaceholder },
            windowWidth = windowWidth,
            windowHeight = windowHeight,
            // A canvas under the ⋯ menu holds still. Asked, not passed — see
            // the parameter.
            menuOpen = { songActions != null && menuFromPlayer && songMenuOrigin == null },
            onLiveCanvasChanged = { playerLiveCanvas = it },
            isPlaying = player.isPlaying,
            isLoading = playPauseBusy,
            position = player.position,
            durationMs = player.durationMs,
            audioVersionSwitching = switchingAudioVersion,
            qualityUpgraded = player.isQualityUpgraded,
            onPlayPause = {
                togglePlayPause()
            },
            onNext = { controller?.seekToNextMediaItem() },
            onPrevious = { controller?.seekToPrevious() },
            onBlockedControl = showHostOnlyNotice,
            onSeekFraction = { fraction ->
                controller?.let { player ->
                    // Read at the moment of the seek, not from the
                    // polled snapshot the screen draws with: a track
                    // change updates the current item before it updates
                    // the duration, so a fraction dropped seconds after
                    // a transition would otherwise be scaled by the
                    // previous song's length.
                    val duration = player.duration
                    if (duration > 0) {
                        player.seekTo(
                            (fraction * duration).toLong()
                                .coerceIn(0L, (duration - SEEK_END_GUARD_MS).coerceAtLeast(0L)),
                        )
                    }
                }
            },
            onSeek = { target ->
                controller?.let { player ->
                    // Clamped here rather than at each caller because
                    // not every caller can clamp. The scrubber's target
                    // is a fraction of the duration and cannot overrun,
                    // but a tapped lyric line seeks to a timestamp from
                    // whichever transcription matched on title, artist
                    // and duration — and a match against a slightly
                    // longer master puts every line late, so a tap near
                    // the end asks for a position past the end of this
                    // stream. Media3 answers that by clamping to the
                    // final millisecond, which ends the track and starts
                    // the next one: tapping the last line of a song
                    // skipped it.
                    val duration = player.duration
                    player.seekTo(
                        if (duration > 0) {
                            target.coerceIn(0L, (duration - SEEK_END_GUARD_MS).coerceAtLeast(0L))
                        } else {
                            target.coerceAtLeast(0L)
                        },
                    )
                }
            },
            queue = if (djRunning.active) emptyList() else player.queue,
            queueIndex = player.queueIndex,
            hasPrevious = player.hasPrevious,
            hasNext = player.hasNext,
            repeatMode = player.repeatMode,
            shuffleEnabled = shuffleEnabled,
            autoplayEnabled = autoplayEnabled,
            signedIn = signedIn,
            likeStatus = likeStatusOf(song),
            onToggleLike = { toggleLikeOf(song) },
            // The service owns both the queue and the Shuffle state. Keeping
            // the toggle on that side prevents the UI from changing the icon
            // before its asynchronous reorder command has actually landed.
            onToggleShuffle = { controller?.toggleShuffle() },
            onCycleRepeat = {
                controller?.let {
                    val next = when (it.repeatMode) {
                        Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
                        Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                        else -> Player.REPEAT_MODE_OFF
                    }
                    // Persist the new repeat mode so it survives app restarts.
                    AppSettings.setRepeatMode(next)
                    // Nothing else to do here: PlaybackService watches the
                    // repeat mode itself and takes AutoPlay's tracks out of
                    // the queue for the duration of repeat-all — and, unlike
                    // this screen, is still around to put them back when the
                    // loop ends.
                    it.repeatMode = next
                }
            },
            onToggleAutoplay = {
                // PlaybackService owns the setting and queue extension so
                // this path and the notification use exactly one loader.
                if (!refusedByHost()) controller?.toggleAutoplay()
            },
            onJumpTo = { index ->
                controller?.let { c ->
                    // The session applies the jump plan to its own player (see
                    // its seekTo override); editing the queue from here would
                    // round-trip every item through the controller and lose
                    // their bounded-window metadata.
                    c.seekTo(index, 0L)
                    c.play()
                }
            },
            onRemoveFromQueue = { controller?.removeQueueRowWithUndo(it) },
            onMoveInQueue = { from, to -> controller?.moveMediaItem(from, to) },
            onQueueDragActiveChange = { active -> controller?.setQueueDragActive(active) },
            // The enriched copy, not player.song — otherwise the menu
            // hides the album and artist rows even once their browse
            // ids have been resolved.
            // The DJ's button only exists while the DJ is on, where it takes the queue's place; otherwise
            // this player has no trace of the DJ.
            onOpenDj = if (djRunning.active) openDjMenu else null,
            onDjSurprise = if (djRunning.active) djSurprise else null,
            onOpenMenu = {
                menuFromPlayer = true
                songMenuOrigin = null
                songMenuAnchor = MenuAnchor.consume()
                songActions = song
                // Taken on the frame the menu opens on, which is long anyway,
                // rather than on one of its spring's.
                if (!AppSettings.reduceDynamicBlur.value && !playerLiveCanvas) playerBackdrop.capture()
            },
            // Pushed over whatever page is under the player, so back from it
            // returns there.
            onOpenAlbum = { id ->
                dismissPlayer()
                viewModel.openDetail(
                    id,
                    song.albumName ?: song.title,
                    song.artist,
                    song.thumbnailUrl,
                    BrowseType.ALBUM,
                )
            },
            // A credit with a channel id opens that channel straight away.
            // YouTube does not give one to every credited artist - on a two-artist
            // track it linked only the first, and neither the byline nor the
            // album header had the second - so the rest go by name, through a
            // lookup that opens a page only when the answer is that name
            // exactly. Otherwise nothing opens, which beats opening a stranger.
            //
            // No artwork: this track's cover isn't the artist's
            // picture, and the page fills its own in once loaded.
            onOpenArtist = { id, name ->
                dismissPlayer()
                if (id != null) {
                    viewModel.openDetail(
                        id,
                        name,
                        context.getString(R.string.artist),
                        null,
                        BrowseType.ARTIST,
                    )
                } else {
                    scope.launch {
                        // Without source music nothing is looked up there: the artist the music on this device has under
                        // that name is the one to open.
                        val blocked = dev.auden.profile.Profiles.sourcesBlocked
                        val here = if (blocked) {
                            runCatching { dev.auden.offline.OfflineSearch.savedArtistByName(context, name) }.getOrNull()
                        } else {
                            null
                        }
                        if (here != null) {
                            viewModel.openDetail(here, name, context.getString(R.string.artist), null, BrowseType.ARTIST)
                            return@launch
                        }
                        val found = if (blocked) null else YtMusicRepository.findArtistPageId(name).getOrNull()
                        if (found != null) {
                            viewModel.openDetail(
                                found,
                                name,
                                context.getString(R.string.artist),
                                null,
                                BrowseType.ARTIST,
                            )
                        } else {
                            Toast.makeText(
                                context,
                                context.getString(R.string.couldnt_find, name),
                                Toast.LENGTH_SHORT,
                            ).show()
                        }
                    }
                }
            },
            onOpenPlaybackSource = openSource@{
                val sourceType = displayedSong.playbackSourceType ?: PlaybackSourceType.QUEUE
                val sourceTitle = displayedSong.playbackSource
                    ?: displayedSong.albumName
                    ?: queueLabel
                val sourceId = displayedSong.playbackSourceId

                // A context link is navigation, not another page stacked over
                // Now Playing. Clear the current route before restoring it.
                dismissPlayer()
                navigator.clear()

                when (sourceType) {
                    PlaybackSourceType.BROWSE -> {
                        val id = sourceId ?: return@openSource
                        viewModel.closeMoodGenre()
                        viewModel.openDetail(id, sourceTitle)
                    }
                    PlaybackSourceType.HOME -> {
                        viewModel.closeMoodGenre()
                        selectedTab = TAB_HOME
                    }
                    PlaybackSourceType.SEARCH -> {
                        viewModel.closeMoodGenre()
                        selectedTab = TAB_SEARCH
                    }
                    PlaybackSourceType.HISTORY -> {
                        navigator.push(AppRoute.History)
                        viewModel.loadHistory()
                    }
                    PlaybackSourceType.REPLAY -> {
                        replayLandingPage = ReplayStoryPage.INTRO
                        navigator.push(AppRoute.Replay)
                    }
                    PlaybackSourceType.EXPLORE -> selectedTab = TAB_EXPLORE
                    PlaybackSourceType.SHARED_LINK -> {
                        val id = sourceId ?: return@openSource
                        context.startActivity(
                            Intent(
                                Intent.ACTION_VIEW,
                                Uri.parse("https://music.youtube.com/watch?v=$id"),
                            ),
                        )
                    }
                    // Handled inside NowPlayingScreen by opening its queue.
                    PlaybackSourceType.QUEUE -> Unit
                }
            },
            lyrics = lyrics,
            lyricsSource = lyricsSource,
            lyricsProviderStates = lyricsProviderStates,
            onSelectLyricsProvider = viewModel::selectLyricsProvider,
            lyricsUnavailable = lyricsChecked && lyrics.isNullOrEmpty(),
            lyricsOffsetOpen = showLyricsOffset,
            onDismissLyricsOffset = { showLyricsOffset = false },
            onListenTogether = {
                // The player is a sheet over the page, so it has to come down
                // for the page to be read at all.
                dismissPlayer()
                navigator.pushAll(AppRoute.Settings, AppRoute.ListenTogether)
            },
            audioOutputMenu = audioOutputMenu,
            lyricsProviderMenu = lyricsProviderMenu,
            onClearQueue = {
                // Keep what's playing and context/autoplay; drop user-queued tracks.
                controller?.clearQueueWithUndo()
            },
        )
        if (djScreen) {
            val djClip = DjSession.clipOf(displayedSong.videoId)
            var origin by remember { mutableStateOf(Offset.Zero) }
            Box(
                Modifier
                    .fillMaxSize()
                    .onGloballyPositioned { origin = it.positionInWindow() }
                    .then(
                        if (djRevealing) {
                            // Read in the layer, not here: the spread moves every frame, and the player
                            // under it should not recompose for each of them.
                            Modifier.graphicsLayer {
                                val spread = djRevealProgress.floatValue
                                alpha = (spread * 2f).coerceIn(0f, 1f)
                                clip = true
                                val from = djRevealOrigin?.let { it - origin } ?: Offset(size.width, size.height)
                                shape = CornerReveal(spread, from)
                            }
                        } else {
                            Modifier
                        },
                    ),
            ) {
                DjNowPlayingScreen(
                    words = djClip?.text,
                    // While it chooses, what was asked for, not what the last set was about.
                    theme = if (djRunning.pending) djRunning.request.ifBlank { null } else djRunning.theme,
                    envelope = djClip?.envelope ?: FloatArray(0),
                    isPlaying = player.isPlaying,
                    position = player.position,
                    durationMs = player.durationMs,
                    onPlayPause = { togglePlayPause() },
                    onSkip = { controller?.seekToNextMediaItem() },
                    onAsk = openDjMenu,
                    loading = djRunning.pending,
                    onSurprise = djSurprise,
                    note = djRunning.speechError?.let { stringResource(R.string.dj_speech_error, it) },
                )
            }
        }
        }
    }

    // One step back, from anywhere: the page on top of the stack, then a mood
    // or genre opened inside Explore, then any tab but Home back to Home. Only
    // Home itself hands back to the system, which is what actually closes or
    // minimizes the app. The gesture and the bar's back button both come here,
    // so they can never disagree about what is on top.
    val canGoBack = navigator.entries.isNotEmpty() || detailStack.isNotEmpty() ||
        selectedMoodGenre != null || selectedTab != TAB_HOME
    val goBack: () -> Unit = {
        if (!navigator.pop() && !viewModel.closeMoodGenre()) selectedTab = TAB_HOME
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            // Nothing of the page under a portrait player that is fully up:
            // that player is its own window, opaque from edge to edge, and
            // this one drawing on behind it — the page, the glass bar and the
            // blurs that sample it, a now-playing row's bars — is GPU time
            // taken from the player on every frame for nothing anyone can see.
            // The same test the player's own dim skips itself on. Composition
            // and layout carry on, so the page is current the moment the
            // player starts to come down and this draws again.
            .drawWithContent {
                if (!coveredByPlayer) drawContent()
            },
    ) {
        // A pushed page replaces the tab content but leaves the tab bar and
        // mini player in place.
        //
        // Back handlers answer newest-registered first, so the order below is
        // the order of precedence, lowest first: the page stack, then what is
        // drawn over a page, then the alerts drawn over everything. Each sheet
        // and dialog further down registers its own handler as it opens, and
        // so outranks all of these while it is up.
        // What is on top of the back stack — see [AppNavigator].
        val destinationNow: AppDestination = when {
            visibleEntry != null -> AppDestination.Route(visibleEntry)
            detail != null -> AppDestination.Release(detail.browseId)
            else -> AppDestination.Tab(selectedTab)
        }
        // The page area is a transition that can be scrubbed, so a back gesture drags the page on top away and
        // shows the one under it as it goes: see [PredictiveBackHandler] below.
        val destinationState = rememberDestinationState(destinationNow)
        val stackedPages = navigator.entries.isNotEmpty() || detailStack.isNotEmpty()
        // A mood opened in Explore, or a tab that is not Home, is not a pushed page: those keep the plain back.
        BackHandler(enabled = canGoBack && !stackedPages, onBack = goBack)
        PredictivePageBack(
            enabled = stackedPages,
            state = destinationState,
            current = destinationNow,
            target = { destinationAfterBack(navigator.entries, detailStack.map { it.browseId }, selectedTab) },
            onBack = goBack,
        )
        // Back closes a selection before it leaves the page it was made on.
        BackHandler(enabled = songSelection.selecting) { songSelection.clear() }
        // Replay's stories and their share alert are drawn over everything, and
        // unwind in the order they were opened: the alert handles its own back,
        // with its exit, then this closes the story. Only while there is a summary
        // to draw them from — otherwise back would spend a step closing
        // something that never appeared.
        val replayDrawable = replay.summary?.isEmpty == false
        BackHandler(enabled = replayDrawable && replayStory != null && !showReplayShare) { replayStory = null }
        // What's new slides in over the account sheet; its back gesture drags it off.
        val whatsNewState = rememberShownState(showWhatsNew)
        PredictiveSlideBack(enabled = showWhatsNew, state = whatsNewState) { showWhatsNew = false }
        BackHandler(enabled = showUpdateDialog && !showWhatsNew) {
            showUpdateDialog = false
        }
        BackHandler(enabled = showListenBrainzLogin) { showListenBrainzLogin = false }
        BackHandler(enabled = showLastfmLogin) { showLastfmLogin = false }
        BackHandler(enabled = showResonanceLogin) { showResonanceLogin = false }
        BackHandler(enabled = discordDialog != null) { discordDialog = null }
        BackHandler(enabled = editingSource != null) { editingSource = null }
        BackHandler(enabled = choosingSourceQuality != null) { choosingSourceQuality = null }
        BackHandler(enabled = explainingOutdatedAddon != null) { explainingOutdatedAddon = null }
        BackHandler(enabled = editingPartyServer) { editingPartyServer = false }
        BackHandler(enabled = editingSignatureApi) { editingSignatureApi = false }

        // Settings' pages, in the light theme, are drawn as the account sheet is: the grouped grey of the page, and the
        // groups white on it. In the dark theme they are as they were.
        val lightTheme = MaterialTheme.colorScheme.background.luminance() > 0.5f
        val groupedRoutes = route.isSettingsRoute()
        // The sheet stands over the bars: they are left as they are, and it rises over them. A screen opened from it is
        // stacked on the page it stands on, and the sheet then goes under that page, inside it, until it is taken off.
        val sheetPresent by remember { derivedStateOf { showAccountSheet || sheetProgress.value > 0.001f } }
        val stackedOnSheet = showAccountSheet && sheetOwnerKey != null && (destinationNow.key != sheetOwnerKey || showWhatsNew)
        val navShrink = com.music.bitchord.ui.rememberNavBarShrink(navBarScroll)
        val sheetStack = com.music.bitchord.ui.rememberAccountSheetStack(stackedOnSheet)
        val chromeAlpha = sheetStack.chromeAlpha
        val wasStacked = sheetStack.wasStacked
        val chromeStarted = sheetStack.chromeStarted
        // The tab bar and the mini player are not on a screen opened from the sheet.
        val hideNavbar = stackedOnSheet || wasStacked
        val sheetInSlot = sheetPresent && (stackedOnSheet || wasStacked)
        val sheetInOverlay = sheetPresent && !sheetInSlot && destinationNow.key == sheetOwnerKey
        // Taken off the page it stood on — another tab chosen, the stack cleared — the sheet goes with it.
        LaunchedEffect(destinationNow.key, navigator.entries.size) {
            if (showAccountSheet && destinationNow.key != sheetOwnerKey && navigator.entries.size <= sheetOwnerDepth) {
                showAccountSheet = false
            }
        }
        val profileAlert: @Composable () -> Unit = {
            BackHandler { showAccountSelector = false }
            ProfileSelectorAlert(
                accounts = googleAccounts,
                activeAccountId = activeAccountId,
                activeProfileId = activeProfileId,
                hazeState = hazeState,
                onSelect = { selected, profile -> viewModel.selectProfile(selected.accountId, profile.profileId) },
                onAddAccount = {
                    showAccountSelector = false
                    showAccountSheet = false
                    webSession = WebSessionMode.SIGN_IN
                },
                onRemoveAccount = { selected ->
                    viewModel.removeAccount(selected.accountId)
                    showAccountSelector = false
                },
                onDismiss = { showAccountSelector = false },
            )
        }
        // Drawn inside the page it stands on, over it, so a screen opened from it slides in over the page and the sheet
        // together, and taken off again leaves the sheet where it was.
        val accountSheetHost: @Composable () -> Unit = {
            val partyForSheet by com.music.bitchord.data.listentogether.ListenTogether.state.collectAsStateWithLifecycle()
            val auden = dev.auden.profile.rememberProfileDisplay()
            AccountSheet(
                open = showAccountSheet,
                onDismiss = { showAccountSheet = false },
                accountName = auden.name,
                accountPhoto = auden.photo,
                partyCode = partyForSheet.code,
                onAccount = { navigator.push(AppRoute.AccountScrobbling) },
                onTransfer = { navigator.push(AppRoute.Transfer) },
                onStatistics = {
                    replayLandingPage = ReplayStoryPage.INTRO
                    navigator.push(AppRoute.Replay)
                },
                onListenTogether = { navigator.push(AppRoute.ListenTogether) },
                onSettings = { navigator.push(AppRoute.Settings) },
                version = "v" + com.music.bitchord.data.AppVersion.number(BuildConfig.VERSION_NAME),
                beta = com.music.bitchord.data.AppVersion.beta(BuildConfig.VERSION_NAME),
                onAbout = { showWhatsNew = true },
                progress = sheetProgress,
                backEnabled = !stackedOnSheet,
            )
        }

        // On a tablet the page and the player stand side by side rather than
        // one over the other: everything a phone stacks in a single column —
        // the feed, the frosted bars, the tab row — becomes the left half of
        // a row, and the player is the right. Off a tablet the row has the
        // one child it always had and changes nothing.
        //
        // Everything a page's menu floats over, and so what [pageBackdrop]
        // takes its still of; the menus themselves are drawn outside it. On the
        // window's background, which the pages don't paint: see `paintBackdrop`.
        Row(
            Modifier
                .fillMaxSize()
                .snapshotBackdropSource(pageBackdrop, floor = MaterialTheme.colorScheme.background)
                .morphStillSource(MaterialTheme.colorScheme.background),
        ) {
            Box(Modifier.weight(1f).fillMaxHeight()) {
                // The page and what is laid over it, standing back while the player is over it. Not the bars under
                // it: the player lands on them.
                Box(
                    Modifier
                        .fillMaxSize()
                        .recedingPage(MaterialTheme.colorScheme.background) {
                            if (reducePlayerMotion || !showNowPlaying) 0f else playerSheetMotion.pageAway()
                        },
                ) {
                // A list's page flies out of the card it is opened from: see [CoverTravel].
                // What the glass over the page samples is recorded here, around the pages.
                com.music.bitchord.ui.components.CoverTravelArea(
                    Modifier
                        .hazeSource(hazeState)
                        .then(
                            if (glassActive && glassSamplesBackdrop) Modifier.layerBackdrop(appBackdrop) else Modifier,
                        ),
                ) {
                rememberTransition(destinationState, label = "content").AnimatedContent(
                    // A route's entry is copied when the release pages under it
                    // change, which is not a different page.
                    contentKey = { it.key },
                    // Tabs swap outright; everything else crossfades.
                    //
                    // A tab is not a place you travel to — the bar is the whole
                    // navigation and it carries its own movement — so a fade
                    // between two of them only ever reads as a stutter. And it
                    // cannot read as anything else: neither page paints a
                    // background, so a crossfade dissolves both through to the
                    // window and the switch dips through a dimmer frame in the
                    // middle. Pushing a page or raising Settings is a real
                    // change of context and keeps the fade.
                    //
                    // "Show all" swapping with the Library tab underneath it is
                    // the same case as a tab swap, not a pushed page: it's still
                    // that tab, just laid out as a grid instead of a row, sharing
                    // its background rather than painting its own — so this one
                    // pair gets the tab's no-fade swap too, in both directions, or
                    // the dip through a dim frame shows up on every hold of a
                    // card there. A card opened *from* the grid is a real page
                    // and keeps the fade, same as one opened from the row.
                    transitionSpec = {
                        val initial = initialState
                        val target = targetState
                        val owner = sheetOwnerKey
                        var move: com.music.bitchord.ui.components.CoverMove? = null
                        // A screen opened from the account sheet is stacked on the page the sheet stands on, as a screen
                        // is in any app: it slides in from the right over it, and slides out again to leave it as it was.
                        val transform = if (showAccountSheet && owner != null && initial.key == owner && target.key != owner) {
                            // The platform's push: the new screen in from the right, the one under it carried a third of
                            // the way off to the left at the same pace.
                            (slideInHorizontally(StackPushSpec) { it } togetherWith slideOutHorizontally(StackPushSpec) { -it / 3 })
                                .apply { targetContentZIndex = com.music.bitchord.ui.navigation.pushZ() }
                        } else if (showAccountSheet && owner != null && target.key == owner && initial.key != owner) {
                            com.music.bitchord.ui.navigation.popSlide()
                        } else if (pushedFolder != null && (initial.isPushedFolder(pushedFolder) != target.isPushedFolder(pushedFolder))) {
                            // A device folder opened from its row is a pushed screen: in from the right over the page it
                            // came from, and back out the same way.
                            if (target.isPushedFolder(pushedFolder)) {
                                (slideInHorizontally(StackPushSpec) { it } togetherWith slideOutHorizontally(StackPushSpec) { -it / 3 })
                                    .apply { targetContentZIndex = com.music.bitchord.ui.navigation.pushZ() }
                            } else {
                                com.music.bitchord.ui.navigation.popSlide()
                            }
                        } else if ((initial as? AppDestination.Route)?.entry?.route is AppRoute.PlayerEditor ||
                            (target as? AppDestination.Route)?.entry?.route is AppRoute.PlayerEditor
                        ) {
                            // The editor brings its own motion, over the window; the page it stands in is empty.
                            EnterTransition.None togetherWith ExitTransition.None
                        } else if ((initial.isLibrarySection() || target.isLibrarySection()) &&
                            planCoverFlight(initial, target).also { move = it } != null
                        ) {
                            // A list opened from one of the Library's sections flies out of its card there, as from anywhere.
                            coverFlightTransform(move)
                        } else if (initial.isSettingsPage() || target.isSettingsPage()) {
                            // Every settings screen is stacked as one is on the platform, opened or left.
                            if (target.stackOrder() > initial.stackOrder()) {
                                (slideInHorizontally(StackPushSpec) { it } togetherWith slideOutHorizontally(StackPushSpec) { -it / 3 })
                                    .apply { targetContentZIndex = com.music.bitchord.ui.navigation.pushZ() }
                            } else {
                                com.music.bitchord.ui.navigation.popSlide()
                            }
                        } else {
                        val tabSwap = initial is AppDestination.Tab && target is AppDestination.Tab
                        val libraryTab = AppDestination.Tab(TAB_LIBRARY)
                        fun AppDestination.isShowAll() =
                            (this as? AppDestination.Route)?.entry?.route is AppRoute.LibraryShowAll
                        val libraryShowAllSwap = (initial.isShowAll() && target == libraryTab) ||
                            (target.isShowAll() && initial == libraryTab)
                        if (tabSwap && (initial as AppDestination.Tab).index != (target as AppDestination.Tab).index) {
                            // The way Mochy Music moves between tabs: each page slides an eighth of the width in the
                            // direction of the tab bar while the two fade across, 200 ms.
                            val forward = target.index > initial.index
                            (slideInHorizontally(tween(200)) { if (forward) it / 8 else -it / 8 } + fadeIn(tween(200))) togetherWith
                                (slideOutHorizontally(tween(200)) { if (forward) -it / 8 else it / 8 } + fadeOut(tween(200)))
                        } else if (tabSwap || (libraryShowAllSwap && !com.music.bitchord.ui.navigation.predictiveBackInFlight)) {
                            EnterTransition.None togetherWith ExitTransition.None
                        } else if (planCoverFlight(initial, target).also { move = it } != null) {
                            // The page brings its own motion: see [CoverTravelSlot].
                            coverFlightTransform(move)
                        } else if (com.music.bitchord.ui.navigation.predictiveBackInFlight) {
                            // A back gesture drags the page on top over the one under it.
                            com.music.bitchord.ui.navigation.popSlide()
                        } else {
                            fadeIn(tween(180)) togetherWith fadeOut(tween(180))
                        }
                        }
                        if (move == null) com.music.bitchord.ui.components.CoverTravel.ground()
                        transform
                    },
                    modifier = if (glassActive) {
                        // Every page's scroll passes through here, so the glass bar collapses on all of them without
                        // each one having to know about it.
                        Modifier.nestedScroll(navBarScroll)
                    } else {
                        Modifier
                    },
                ) { destination ->
                    // Every branch below reads `destination` rather than the
                    // stack that produced it. The two are the same thing only
                    // for the page being entered: the one on its way out is
                    // still composed, and asking it what is on top *now* has it
                    // redraw itself as its own replacement — which then fades
                    // out from under the identical copy fading in behind it.
                    val key = destination.key
                    val pageRoute = (destination as? AppDestination.Route)?.entry?.route
                    val live = (destination as? AppDestination.Release)?.let { release ->
                        // Found anywhere on the stack, not only on top: while a back gesture is
                        // dragged the page under the top one is already on screen.
                        detailStack.lastOrNull { it.browseId == release.browseId }
                    }
                    // Held for the same reason, one step further on: a popped
                    // page is off the stack before it has finished animating
                    // out, so `live` goes null under it and it would spend its
                    // exit drawing whatever is underneath instead of itself.
                    // Per slot, since each is remembered against its own key.
                    val held = remember(key) { mutableStateOf(live) }
                    if (live != null) held.value = live
                    val page = held.value?.let(withNote)?.let(onlyHereSongs)
                    // This state belongs to this AnimatedContent slot, not to
                    // whichever detail happens to be at the top of the stack
                    // while the slot is fading out.
                    val pageDetailListState = remember(key) {
                        detailListStates.getOrPut(key) { LazyListState() }
                    }
                    // The covers and loops on a page hold still while it is sliding or fading in or out: both pages are alive for
                    // those frames, and their motion would be drawn twice over for nobody to see.
                    val pageMotion = artworkMotion && transition.currentState == EnterExitState.Visible &&
                        transition.targetState == EnterExitState.Visible
                    val pageContent: @Composable () -> Unit = {
                        if (pageRoute == AppRoute.History) {
                            HistoryScreen(
                                state = historyState,
                                listState = historyListState,
                                currentSong = player.song,
                                isPlaying = player.isPlaying,
                                onSongClick = { songs, index ->
                                    playFrom(songs, index, QueueSource(historyLabel, PlaybackSourceType.HISTORY))
                                },
                                onSongLongPress = { song ->
                                    menuFromHistory = true
                                    openSongMenu(song)
                                },
                                onSongSwipe = onSongSwipe,
                                onRetry = viewModel::loadHistory,
                                contentPadding = listPadding,
                            )
                        } else if (pageRoute is AppRoute.LibraryOther) {
                            LibraryOtherPage(
                                shelves = pageRoute.shelves,
                                onItemClick = onLibraryItemClick,
                                onItemLongPress = onBrowseLongPress,
                                onShowAll = { shelf -> navigator.push(AppRoute.LibraryShowAll(shelf)) },
                                contentPadding = listPadding,
                            )
                        } else if (pageRoute is AppRoute.LibraryShowAll) {
                            pageRoute.shelf.let { shelf ->
                                LibraryListPage(
                                    shelf = shelf,
                                    onItemClick = onLibraryItemClick,
                                    onItemLongPress = onBrowseLongPress,
                                    // Clear of the top bar's buttons and the blur under them: a pushed page's title starts below them.
                                    contentPadding = listPadding,
                                    emptyMessage = stringResource(R.string.library_section_empty),
                                    viewType = AppSettings.librarySectionViewType.collectAsStateWithLifecycle().value,
                                )
                            }
                        } else if (pageRoute == AppRoute.Dj) {
                            // The DJ works offline too: from the library, or from the device alone (see the offline settings).
                            DjScreen(
                                listState = djListState,
                                contentPadding = titledListPadding,
                                onOpenPlayer = { showNowPlaying = true },
                            )
                        } else if (pageRoute == AppRoute.Moods) {
                            MoodGridPage(
                                gridState = moodsGridState,
                                onClick = playMood,
                                contentPadding = listPadding,
                            )
                        } else if (pageRoute == AppRoute.Replay) {
                            ReplayScreen(
                                state = replay,
                                holder = account?.name.orEmpty(),
                                onPeriodChange = setReplayPeriod,
                                onOpenStory = { replayStory = it },
                                // A track tapped on a chart is one the user already
                                // knows they like, so it starts a station off itself
                                // rather than queueing the chart it was on — the
                                // same reading [playRadio] makes of a search hit.
                                onPlaySong = { song ->
                                    playRadio(song, QueueSource(replayLabel, PlaybackSourceType.REPLAY))
                                },
                                // Pushed over Replay, so back returns to it.
                                onOpenArtist = { id, name ->
                                    openByName(id, name, null, BrowseType.ARTIST)
                                },
                                onOpenAlbum = { id, title, artist, art ->
                                    openByName(id, title, artist, BrowseType.ALBUM, art)
                                },
                                onShare = {
                                    replaySharePage = null
                                    showReplayShare = true
                                },
                                viewModel = viewModel,
                                contentPadding = listPadding,
                                listState = replayListState,
                                topEdge = replayTopEdge,
                                landingPage = replayLandingPage,
                            )
                        } else if (pageRoute == AppRoute.Discord) {
                            DiscordScreen(
                                song = player.song,
                                positionMs = player.position.positionMs,
                                durationMs = player.durationMs,
                                onOpenLogin = { showDiscordLogin = true },
                                onOpenDialog = { discordDialog = it },
                                contentPadding = listPadding,
                            )
                        } else if (pageRoute == AppRoute.AccountScrobbling || pageRoute == AppRoute.YtMusicSync || pageRoute is AppRoute.Integration) {
                            IntegrationPages(
                                route = pageRoute,
                                ytConnected = signedIn,
                                ytProfile = selectedChannelName,
                                onOpen = navigator::push,
                                onAsk = { ask ->
                                    when (ask) {
                                        IntegrationAsk.CONNECT_YT -> webSession = WebSessionMode.SIGN_IN
                                        IntegrationAsk.SWITCH_YT_PROFILE -> {
                                            viewModel.loadChannels()
                                            showAccountSelector = true
                                        }
                                        IntegrationAsk.SIGN_OUT_YT -> viewModel.signOut()
                                        IntegrationAsk.CONNECT_SPOTIFY -> showSpotifyLogin = true
                                        IntegrationAsk.LASTFM -> showLastfmLogin = true
                                        IntegrationAsk.LISTENBRAINZ -> showListenBrainzLogin = true
                                        IntegrationAsk.RESONANCE -> showResonanceLogin = true
                                    }
                                },
                                contentPadding = listPadding,
                            )
                        } else if (pageRoute == AppRoute.Transfer) {
                            TransferPage(
                                ytConnected = signedIn,
                                ytChannelName = selectedChannelName,
                                onSwitchYtAccount = {
                                    viewModel.loadChannels()
                                    showAccountSelector = true
                                },
                                onSignOutYt = { viewModel.signOut() },
                                onConnectYt = {
                                    navigator.clear()
                                    webSession = WebSessionMode.SIGN_IN
                                },
                                onConnectSpotify = { showSpotifyLogin = true },
                                onOpenImportFlow = { showNewPlaylistTypes = true },
                                contentPadding = listPadding,
                            )
                        } else if (pageRoute == AppRoute.Sources) {
                            SourcesScreen(
                                contentPadding = listPadding,
                                onEditSource = { editingSource = it },
                                onEditSourceProxy = { editingSourceProxy = it },
                                onEditProxy = { showProxyEditor = true },
                                onChooseSourceQuality = { choosingSourceQuality = it },
                                onExplainOutdatedAddon = { explainingOutdatedAddon = it },
                                onEditWebDav = { showWebDavEditor = true },
                                onEditSmb = { showSmbEditor = true },
                                onConfirmJioSaavn = { confirmJioSaavn = true },
                            )
                        } else if (pageRoute == AppRoute.Downloads) {
                            DownloadManagerPage(
                                onCleared = { navigator.pop() },
                                contentPadding = listPadding,
                            )
                        } else if (pageRoute == AppRoute.WearOs) {
                            WearOsScreen(contentPadding = listPadding)
                        } else if (pageRoute.isDriveRoute()) {
                            DriveBackupPages(pageRoute, navigator, listPadding)
                        } else if (pageRoute == AppRoute.ListenTogether && offlineNow) {
                            // Listening together is the internet; it is back by itself with the connection.
                            com.music.bitchord.ui.components.OfflineNotice(contentPadding = listPadding)
                        } else if (pageRoute == AppRoute.ListenTogether) {
                            ListenTogetherScreen(
                                signedIn = signedIn,
                                inviteCode = activeJamInviteCode,
                                inviteServer = activeJamInviteServer,
                                onInviteHandled = {
                                    activeJamInviteCode = null
                                    activeJamInviteServer = null
                                },
                                onSignIn = {
                                    navigator.clear()
                                    webSession = WebSessionMode.SIGN_IN
                                },
                                contentPadding = listPadding,
                                onEditServer = { editingPartyServer = true },
                            )
                        } else if (pageRoute == AppRoute.Equalizer) {
                            EqualizerScreen(
                                contentPadding = listPadding,
                                onOpenPresets = { navigator.push(AppRoute.EqualizerPresets) },
                            )
                        } else if (pageRoute == AppRoute.EqualizerPresets) {
                            EqualizerPresetPage(
                                onChosen = { navigator.pop() },
                                contentPadding = listPadding,
                            )
                        } else if (pageRoute is AppRoute.SettingsChoice) {
                            SettingsChoicePage(
                                choice = pageRoute.choice,
                                onChosen = { navigator.pop() },
                                onConfirmBitPerfect = { confirmBitPerfect = it },
                                onConfirmDelete = { deleteRequest = it },
                                contentPadding = listPadding,
                            )
                        } else if (pageRoute is AppRoute.PlayerEditor) {
                            // The editor is mounted over the whole window, bars and all; see where it is.
                            Box(Modifier.fillMaxSize())
                        } else if (pageRoute == AppRoute.Settings || pageRoute is AppRoute.SettingsSection) {
                            // The main page and every category's page are the
                            // one screen, each showing its own share of the rows.
                            val settingsSection = (pageRoute as? AppRoute.SettingsSection)?.category
                            SettingsScreen(
                                section = settingsSection,
                                currentSong = player.song,
                                playerPreview = if (settingsSection == SettingsCategory.APPEARANCE) {
                                    rememberPlayerPreviewData(
                                        song = player.song,
                                        isPlaying = false,
                                        position = player.position,
                                        durationMs = player.durationMs,
                                        queue = player.queue,
                                        queueIndex = player.queueIndex,
                                        lyrics = lyrics,
                                        lyricsSource = lyricsSource,
                                        lyricsProviderStates = lyricsProviderStates,
                                        lyricsChecked = lyricsChecked,
                                    )
                                } else {
                                    null
                                },
                                onOpenPlayerEditor = { zone, option -> navigator.push(AppRoute.PlayerEditor(zone, option)) },
                                onOpenSection = {
                                    when (it) {
                                        // "What's new" is its own page, shared with the update screen.
                                        SettingsCategory.WHATS_NEW -> showWhatsNew = true
                                        // The player's pages are the editor now.
                                        SettingsCategory.NOW_PLAYING -> navigator.push(AppRoute.PlayerEditor(PlayerEditorZone.COVER))
                                        SettingsCategory.LYRICS -> navigator.push(AppRoute.PlayerEditor(option = PlayerEditorOption.SYNCED_LYRICS))
                                        else -> navigator.push(AppRoute.SettingsSection(it))
                                    }
                                },
                                onOpenChoice = { navigator.push(AppRoute.SettingsChoice(it)) },
                                windowWidth = windowWidth,
                                signedIn = signedIn,
                                channelName = selectedChannelName,
                                onSwitchYtAccount = {
                                    viewModel.loadChannels()
                                    showAccountSelector = true
                                },
                                account = account,
                                onSignIn = {
                                    navigator.clear()
                                    webSession = WebSessionMode.SIGN_IN
                                },
                                onSignOut = { viewModel.signOut() },
                                onAccountScrobbling = { navigator.push(AppRoute.AccountScrobbling) },
                                onEqualizer = { navigator.push(AppRoute.Equalizer) },
                                onOpenReplay = {
                                    replayLandingPage = ReplayStoryPage.INTRO
                                    navigator.push(AppRoute.Replay)
                                },
                                onLyricsSources = { showLyricsSources = true },
                                onTranslationLanguage = { showTranslationLanguage = true },
                                onAccentColor = { showAccentPicker = true },
                                onSources = { navigator.push(AppRoute.Sources) },
                                onListenTogether = { navigator.push(AppRoute.ListenTogether) },
                                onWearOs = { navigator.push(AppRoute.WearOs) },
                                onDriveBackup = { navigator.push(AppRoute.DriveBackup) },
                                onSpotifyCanvasAuth = { showSpotifyCanvasAuth = true },
                                onAppLanguage = { showAppLanguage = true },
                                onEditSignatureApi = { editingSignatureApi = true },
                                onConfirmBitPerfect = { confirmBitPerfect = it },
                                onConfirmFixedVolume = { confirmFixedVolume = true },
                                contentPadding = listPadding,
                            )
                        } else if (page != null) {
                            // Local Music, Downloads and the other device folders are
                            // this same release page: the header any playlist has, then
                            // Songs / Artists / Albums under it. An album or artist
                            // picked there opens as a page of its own — see LocalGroups.
                            val folder = if (page.browseId.isDeviceFolder()) {
                                val isDownloads = page.browseId == "local:downloads"
                                val isCache = page.browseId == CACHE_FOLDER_BROWSE_ID
                                // The whole device: the one folder that is an offline
                                // player in its own right, with playlists of its own
                                // and the directories the files are kept in.
                                val isDevice = page.browseId == "local:all"
                                val folderSongs = (page.songs as? UiState.Success)?.data.orEmpty()
                                // Only the Downloads folder has releases behind it: Local
                                // Music is files this app never asked for, so there is
                                // nothing on record about how they were grouped. Keyed on
                                // the record as well as the list, so downloading an album
                                // while its folder is open adds the folder rather than
                                // waiting for the page to be reopened.
                                val downloadCollections = remember(folderSongs, savedCollections, isDownloads) {
                                    if (isDownloads) Downloads.collectionsAmong(folderSongs) else emptyList()
                                }
                                val downloadsTechnical by AppSettings.downloadsTechnical.collectAsStateWithLifecycle()
                                val filterLocalMusic by AppSettings.filterLocalMusic.collectAsStateWithLifecycle()
                                LocalFolder(
                                    libraryTabs = page.browseId == "local:all",
                                    state = localFolderStates.getOrPut(page.browseId) { LocalFolderState() },
                                    sort = folderSortOf(page.browseId),
                                    // The Downloads list is a plain list, as any playlist is: no grid.
                                    viewType = if (isDownloads && !filterLocalMusic) LibraryViewType.LIST else folderViewTypeOf(page.browseId),
                                    collections = downloadCollections,
                                    selectable = isDownloads || isCache,
                                    technical = if (isDownloads) downloadsTechnical else null,
                                    originIconOf = if (isDownloads) { song ->
                                        when {
                                            song.videoId in Downloads.saved.value -> SfIcons.Download
                                            song.localUri != null -> SfIcons.Folder
                                            else -> SfIcons.Storage
                                        }
                                    } else null,
                                    selection = songSelection,
                                    onOpenGroup = viewModel::openLocalGroup,
                                    onGroupLongPress = { group ->
                                        openBrowseMenu(
                                            BrowseTarget(
                                                browseId = group.browseId,
                                                title = group.title,
                                                subtitle = group.subtitle,
                                                thumbnailUrl = group.thumbnailUrl,
                                                type = group.type,
                                                songs = group.songs,
                                                downloadId = group.downloadId,
                                            ),
                                        )
                                    },
                                    onDownload = if (isCache) downloadFromCache else null,
                                    tabs = when {
                                        isDevice -> LocalFolderTab.DEVICE
                                        // Downloaded, cached and on-device songs, all in one list: no tabs to choose between,
                                        // unless the selector was asked back in the Library settings.
                                        isDownloads && !filterLocalMusic -> listOf(LocalFolderTab.SONGS)
                                        else -> LocalFolderTab.BASIC
                                    },
                                    playlists = if (isDevice) offlinePlaylistGroups else emptyList(),
                                    onCreatePlaylist = if (isDevice) ({ creatingOfflinePlaylist = true }) else null,
                                )
                            } else {
                                null
                            }
                            // An album page's rows carry no album name of their own — the
                            // release is billed once, in the header the rows hang under — so
                            // the page title is stamped on as they leave for the download
                            // queue or the track menu. Without it every track saved from an
                            // album arrives in the Downloads folder with nothing to group it
                            // under, and its Albums tab stays empty however much is in it.
                            val withAlbum: (Song) -> Song = { song ->
                                if (page.type == BrowseType.ALBUM) {
                                    song.copy(albumName = song.albumName ?: page.title)
                                } else {
                                    song
                                }
                            }
                            // The visible list can be one render behind the page
                            // while fill-in is completing. For a local release
                            // handoff, cancel that fill and use the newest complete
                            // page snapshot; Cast deliberately keeps the old full
                            // queue path.
                            fun playDetailSongs(songs: List<Song>, index: Int) {
                                // Do not cancel a page's fill-in merely because a
                                // listener tapped while the host owns playback.
                                if (ListenTogether.state.value.controlsLocked) {
                                    refusedByHost()
                                    return
                                }
                                val source = QueueSource(
                                    page.title,
                                    PlaybackSourceType.BROWSE,
                                    page.browseId,
                                )
                                val selected = songs.getOrNull(index)
                                val pageKeys =
                                    (page.songs as? UiState.Success)?.data.orEmpty().map { it.contextEntryKey() }
                                val pageSongKeys = pageKeys.toHashSet()
                                val useBounded =
                                    (page.type == BrowseType.ALBUM || page.type == BrowseType.PLAYLIST) &&
                                        selected?.contextEntryKey()?.let(pageSongKeys::contains) == true &&
                                        // A sorted list plays as sorted, not in the page's order.
                                        inPageOrder(songs.map { it.contextEntryKey() }, pageKeys) &&
                                        !CastController.state.value.casting
                                val latestPage = if (useBounded) {
                                    viewModel.takePlaybackContext(page.browseId)
                                } else {
                                    null
                                }
                                val latestSongs = latestPage
                                    ?.let { (it.songs as? UiState.Success)?.data.orEmpty() }
                                    ?.map(withAlbum)
                                    ?.takeIf { it.isNotEmpty() }
                                val queue = latestSongs ?: songs.map(withAlbum)
                                if (queue.isEmpty()) return
                                val queueIndex = selected?.let { tapped ->
                                    queue.indexOfFirst { it.contextEntryKey() == tapped.contextEntryKey() }
                                }?.takeIf { it >= 0 } ?: index
                                playFrom(
                                    queue,
                                    queueIndex.coerceIn(queue.indices),
                                    source,
                                    boundedContext = useBounded,
                                    continuationToken = latestPage?.continuation ?: page.continuation,
                                )
                            }
                            // This page's songs being rearranged, drawn in place of its list.
                            val reordering = reorderTarget?.takeIf { it.browseId == page.browseId }
                            DetailScreen(
                                page = if (page.type == BrowseType.ARTIST) {
                                    page.copy(subscription = com.music.bitchord.data.model.SubscriptionState(page.browseId, page.browseId in followedArtistIds))
                                } else {
                                    page
                                },
                                currentSong = player.song,
                                isPlaying = player.isPlaying,
                                listState = pageDetailListState,
                                activeShelf = detailActiveShelf,
                                onActiveShelfChange = { shelf ->
                                    if (shelf != null) navigator.push(AppRoute.ArtistShelf(page.browseId, shelf))
                                    else navigator.pop()
                                },
                                // Album/playlist playback hands the page snapshot to
                                // the service, which then owns continuation loading.
                                onSongClick = ::playDetailSongs,
                                // Play starts the page in order, even with shuffle on in the player — as
                                // Shuffle turns it on.
                                onPlayAll = { songs ->
                                    if (songs.isNotEmpty()) {
                                        QueueShuffle.disableForNextQueue()
                                        playDetailSongs(songs, 0)
                                    }
                                },
                                onSongLongPress = { openSongMenu(withAlbum(it)) },
                                onSongSwipe = { onSongSwipe(withAlbum(it)) },
                                onShuffle = { songs ->
                                    if (songs.isNotEmpty()) {
                                        // Shuffle goes on first so the queue is built shuffled
                                        // as it is set — the random pick here only decides
                                        // which track leads it.
                                        QueueShuffle.enableForNextQueue()
                                        playDetailSongs(songs, songs.indices.random())
                                    }
                                },
                                onSectionItemClick = { item ->
                                    val video = shelfSong(item)?.takeIf { item.browseId == null }
                                    if (video != null) {
                                        // An artist's Videos shelf plays, from the page it is on.
                                        playRadio(video, QueueSource(page.title, PlaybackSourceType.BROWSE, page.browseId))
                                    } else {
                                        item.browseId?.let { id ->
                                            viewModel.openDetail(
                                                browseId = id,
                                                title = item.title,
                                                subtitle = item.subtitle,
                                                thumbnailUrl = item.thumbnailUrl,
                                                type = BrowseType.ALBUM,
                                            )
                                        }
                                    }
                                },
                                onSectionItemLongPress = onShelfLongPress,
                                // Only the page on its way in answers to the bar's
                                // search button; one fading out keeps its list whole.
                                searching = detailSearching && page.browseId == detail?.browseId,
                                onSearchingChange = { detailSearching = it },
                                onArtistClick = { id, name ->
                                    viewModel.openDetail(id, name, "Artist", null, BrowseType.ARTIST)
                                },
                                onAddSuggested = { song -> viewModel.addSuggestedSong(page.browseId, song) },
                                // Saving is an account action, so it isn't offered to a
                                // guest at all — same as the like and add-to-playlist rows
                                // in the track menu.
                                onToggleLibrary = if (signedIn) {
                                    { viewModel.toggleLibrary(page.browseId) }
                                } else {
                                    null
                                },
                                // Cloud playlists and albums can be kept on the device whether
                                // or not there is an account to save them to.
                                onToggleDevice = if (
                                    !page.browseId.startsWith("local:") &&
                                    (page.type == BrowseType.PLAYLIST || page.type == BrowseType.ALBUM)
                                ) {
                                    { toggleDeviceCopy(page.browseId, page.title, page.thumbnailUrl) }
                                } else {
                                    null
                                },
                                savedOnDevice = localPlaylists.any { it.sourceId == page.browseId.removePrefix("VL") },
                                savingOnDevice = page.browseId.removePrefix("VL") in savingToDevice,
                                // A list of the library downloads itself from its own page: Download takes the place Add has
                                // on a list that is not in it yet.
                                onDownloadList = if (isLibraryList(page.browseId) || dev.auden.toppicks.TopPickSync.isPick(page.browseId)) {
                                    { songs ->
                                        startDownload(
                                            songs,
                                            DownloadTarget(
                                                id = page.browseId,
                                                title = page.title,
                                                subtitle = page.subtitle,
                                                thumbnailUrl = page.thumbnailUrl,
                                                playlist = page.type != BrowseType.ALBUM,
                                            ),
                                        )
                                    }
                                } else {
                                    null
                                },
                                onStopDownload = { ids ->
                                    if (dev.auden.toppicks.TopPickSync.isPick(page.browseId)) dev.auden.toppicks.TopPickSync.stop(page.browseId, ids)
                                    else ids.forEach(Downloads::cancel)
                                },
                                onDeleteListDownload = { songs ->
                                    val pick = dev.auden.toppicks.TopPickSync.isPick(page.browseId)
                                    deleteRequest = DeleteRequest(
                                        title = context.getString(R.string.delete_download_question, page.title),
                                        message = context.getString(if (pick) R.string.top_pick_delete_warning else R.string.delete_download_warning),
                                    ) {
                                        scope.launch {
                                            if (pick) {
                                                dev.auden.toppicks.TopPickSync.unsubscribe(context, page.browseId)
                                                return@launch
                                            }
                                            val saved = Downloads.saved.value
                                            // A downloaded Top pick holds its songs too.
                                            val held = Downloads.collections.value.values
                                                .filter { dev.auden.toppicks.TopPickSync.isPick(it.id) }
                                                .flatMapTo(HashSet()) { it.videoIds }
                                            songs.distinctBy { it.videoId }.filter { it.videoId in saved && it.videoId !in held }
                                                .forEach { Downloads.delete(context, it.videoId) }
                                            Downloads.forgetCollection(page.browseId)
                                        }
                                    }
                                },
                                // The artist page's star follows the artist in Auden's own library: it needs no account.
                                // Where an account's channel subscription is on offer too it is kept in step, never the
                                // other way round — the star shows what Auden holds.
                                onToggleSubscription = if (page.type == BrowseType.ARTIST) {
                                    {
                                        val followed = page.browseId in followedArtistIds
                                        scope.launch {
                                            if (followed) dev.auden.library.FollowedArtists.unfollow(context, page.browseId)
                                            else dev.auden.library.FollowedArtists.follow(context, page.browseId, page.title, page.thumbnailUrl)
                                        }
                                        if (signedIn && page.subscription?.subscribed == followed) {
                                            viewModel.toggleSubscription(page.browseId)
                                        }
                                    }
                                } else if (signedIn) {
                                    { viewModel.toggleSubscription(page.browseId) }
                                } else {
                                    null
                                },
                                releaseLibrary = releaseLibrary,
                                onLoadReleaseLibrary = viewModel::loadReleaseLibrary,
                                onToggleReleaseLibrary = if (signedIn) {
                                    viewModel::toggleReleaseLibrary
                                } else {
                                    null
                                },
                                songSort = songSort,
                                folder = folder,
                                contentPadding = listPadding,
                                reorder = if (reordering != null) {
                                    { palette ->
                                        ReorderPlaylistPage(
                                            playlist = reordering,
                                            entries = reorderEntries,
                                            saving = reorderSaving,
                                            palette = palette,
                                            contentPadding = PaddingValues(
                                                bottom = listPadding.calculateBottomPadding(),
                                            ),
                                            onClose = { reorderTarget = null },
                                            onSave = { reordered ->
                                                val original = (reorderEntries as? UiState.Success)?.data.orEmpty()
                                                reorderSaving = true
                                                viewModel.reorderPlaylist(reordering, original, reordered) { saved ->
                                                    reorderSaving = false
                                                    showQueueNotice(
                                                        context.getString(
                                                            if (saved) R.string.playlist_reordered else R.string.reorder_failed,
                                                        ),
                                                    )
                                                    if (saved && reorderTarget == reordering) reorderTarget = null
                                                }
                                            },
                                        )
                                    }
                                } else {
                                    null
                                },
                            )
                        } else when ((destination as? AppDestination.Tab)?.index ?: selectedTab) {
                            TAB_HOME -> if (startStage >= com.music.bitchord.ui.START_STAGE_PAGE) HomeScreen(
                                state = visibleHomeState,
                                listState = homeListState,
                                currentSong = player.song,
                                isPlaying = player.isPlaying,
                                title = stringResource(R.string.listen_now),
                                festiveLogo = diwaliFestive,
                                replayYear = replayYear.badge,
                                onFestiveLogoClick = { showDiwali = true },
                                // Home is built from what has been played here: no sign-in prompt, and when there is
                                // nothing yet it says so and points at Transfer your music.
                                emptyContent = { com.music.bitchord.ui.components.HomeEmptyCard { navigator.push(AppRoute.Transfer) } },
                                onItemClick = { item, shelfTitle ->
                                    val song = shelfSong(item)
                                    // Hoisted because ShelfItem lives in :shared, and
                                    // Kotlin will not smart-cast a public nullable
                                    // property declared in another module.
                                    val browseId = item.browseId
                                    // A song on one of the shelves built from the device plays that
                                    // shelf, from the song tapped: a station off a file or a mix would
                                    // not be the thing the shelf promised.
                                    val localShelfSongs = if (shelfTitle in localHomeTitles && song != null) {
                                        (homeState as? UiState.Success)?.data
                                            ?.firstOrNull { it.title == shelfTitle }
                                            ?.items?.mapNotNull(shelfSong)
                                    } else null
                                    val localIndex = localShelfSongs?.indexOfFirst { it.videoId == song?.videoId } ?: -1
                                    when {
                                        localShelfSongs != null && localIndex >= 0 -> playFrom(
                                            localShelfSongs,
                                            localIndex,
                                            QueueSource(shelfTitle, PlaybackSourceType.HOME),
                                        )
                                        song != null -> playRadio(
                                            song,
                                            QueueSource(shelfTitle, PlaybackSourceType.HOME),
                                        )
                                        browseId != null -> viewModel.openDetail(
                                            browseId = browseId,
                                            title = item.title,
                                            subtitle = item.subtitle,
                                            thumbnailUrl = item.thumbnailUrl,
                                        )
                                    }
                                },
                                onItemLongPress = onShelfLongPress,
                                onRetry = viewModel::loadHome,
                                onOpenDj = {
                                    // The DJ opens straight into its player, on a surprise: no menu to get past.
                                    if (DjSession.state.value.active) showNowPlaying = true else startDj()
                                },
                                refreshing = MainViewModel.Feed.HOME in refreshing,
                                onRefresh = { viewModel.refresh(MainViewModel.Feed.HOME) },
                                pullState = homePull,
                                contentPadding = titledListPadding,
                                onLoadMore = viewModel::loadMoreHome,
                                loadingMore = homeLoadingMore,
                                recentlyPlayedLoading = homeRecentlyPlayedLoading && !hideRecents,
                                topPicks = topPicks,
                                topPicksLoading = topPicksLoading,
                                listenerName = audenProfile.name.takeIf { !audenProfile.isPlaceholder },
                                // Neither shelf is drawn without its callback.
                                onTopPickClick = openTopPick.takeUnless { hideTopPicks },
                                onTopPickPlay = playMix.takeUnless { hideTopPicks },
                                onMoodClick = playMood.takeUnless { hideHomeMoods },
                                onMoodsShowAll = { navigator.push(AppRoute.Moods) },
                                // Nothing on Home is seen while the greeting covers it.
                                artworkMotion = pageMotion && !showDiwali,
                                onTopPickLongPress = { pick ->
                                    pick.browseId?.let { browseId ->
                                        onShelfLongPress(
                                            ShelfItem(
                                                title = pick.title,
                                                subtitle = pick.artistName.orEmpty(),
                                                thumbnailUrl = pick.images.firstOrNull(),
                                                videoId = null,
                                                browseId = browseId,
                                            ),
                                        )
                                    }
                                },
                            )
                            TAB_EXPLORE -> if (offlineNow) {
                                com.music.bitchord.ui.components.OfflineNotice(contentPadding = titledListPadding)
                            } else selectedMoodGenre?.let { category ->
                                MoodGenrePlaylistsScreen(
                                    title = category.title,
                                    state = moodGenreShelves,
                                    listState = moodGenreListState,
                                    onItemClick = { item ->
                                        item.videoId?.let { videoId ->
                                            playRadio(
                                                Song(
                                                    videoId = videoId,
                                                    title = item.title,
                                                    artist = InnertubeParser.artistFromSubtitle(item.subtitle),
                                                    thumbnailUrl = item.thumbnailUrl,
                                                    isVideo = item.isVideo,
                                                ),
                                                QueueSource(
                                                    category.title,
                                                    PlaybackSourceType.EXPLORE,
                                                    category.browseId,
                                                ),
                                            )
                                        } ?: item.browseId?.let { browseId ->
                                            viewModel.openDetail(
                                                browseId = browseId,
                                                title = item.title,
                                                subtitle = item.subtitle,
                                                thumbnailUrl = item.thumbnailUrl,
                                            )
                                        }
                                    },
                                    onRetry = { viewModel.openMoodGenre(category) },
                                    contentPadding = listPadding,
                                )
                            } ?: ExploreScreen(
                                state = exploreState,
                                listState = exploreListState,
                                onCategoryClick = viewModel::openMoodGenre,
                                onRetry = viewModel::loadExplore,
                                refreshing = MainViewModel.Feed.EXPLORE in refreshing,
                                onRefresh = { viewModel.refresh(MainViewModel.Feed.EXPLORE) },
                                pullState = explorePull,
                                contentPadding = titledListPadding,
                            )
                            // Offline it searches what is on the phone — downloads, device music, cached songs.
                            TAB_SEARCH -> SearchScreen(
                                query = query,
                                onQueryChange = viewModel::onQueryChange,
                                filter = filter,
                                currentSong = player.song,
                                isPlaying = player.isPlaying,
                                onFilterChange = viewModel::onFilterChange,
                                results = results,
                                loadingMore = searchLoadingMore,
                                onLoadMore = viewModel::loadMoreSearchResults,
                                listState = searchListState,
                                scrollResetTrigger = searchScrollReset,
                                focusRequested = searchFocusRequested,
                                onFocusHandled = { searchFocusRequested = false },
                                // Search hits are alternatives to each other, not a running
                                // order — play the one tapped and build a station from it.
                                onSongClick = { songs, index ->
                                    songs.getOrNull(index)?.let { song ->
                                        viewModel.recordEntity(SearchHistoryEntity(
                                            id = song.videoId,
                                            title = song.title,
                                            subtitle = song.artist.ifEmpty { "" },
                                            artworkUrl = song.thumbnailUrl,
                                            entityType = EntityType.TRACK,
                                        ))
                                        playRadio(song, QueueSource(searchLabel, PlaybackSourceType.SEARCH))
                                    }
                                },
                                onSongLongPress = openSongMenu,
                                onSongSwipe = onSongSwipe,
                                onTopResultPlay = { song ->
                                    viewModel.recordEntity(SearchHistoryEntity(
                                        id = song.videoId,
                                        title = song.title,
                                        subtitle = song.artist.ifEmpty { "" },
                                        artworkUrl = song.thumbnailUrl,
                                        entityType = EntityType.TRACK,
                                    ))
                                    playRadio(song, QueueSource(searchLabel, PlaybackSourceType.SEARCH))
                                },
                                onTopResultPlaylist = { song ->
                                    viewModel.recordEntity(SearchHistoryEntity(
                                        id = song.videoId,
                                        title = song.title,
                                        subtitle = song.artist.ifEmpty { "" },
                                        artworkUrl = song.thumbnailUrl,
                                        entityType = EntityType.TRACK,
                                    ))
                                    viewModel.loadPlaylists()
                                    playlistTarget = song
                                },
                                onBrowseClick = { item ->
                                    viewModel.recordEntity(SearchHistoryEntity(
                                        id = item.browseId ?: "",
                                        title = item.title,
                                        subtitle = item.subtitle.ifBlank { "" },
                                        artworkUrl = item.thumbnailUrl,
                                        entityType = when (item.type) {
                                            BrowseType.ALBUM -> EntityType.ALBUM
                                            BrowseType.ARTIST -> EntityType.ARTIST
                                            BrowseType.PLAYLIST -> EntityType.PLAYLIST
                                            BrowseType.OTHER -> EntityType.OTHER
                                        },
                                    ))
                                    viewModel.openDetail(
                                        browseId = item.browseId,
                                        title = item.title,
                                        subtitle = item.subtitle,
                                        thumbnailUrl = item.thumbnailUrl,
                                        type = item.type,
                                    )
                                },
                                onBrowseLongPress = { item ->
                                    // A search row does say what it is, so its own type is
                                    // better than what the browse id can be read to mean.
                                    if (item.type != BrowseType.ARTIST) {
                                        openBrowseMenu(
                                            BrowseTarget(
                                                browseId = item.browseId,
                                                title = item.title,
                                                subtitle = item.subtitle,
                                                thumbnailUrl = item.thumbnailUrl,
                                                type = item.type,
                                                downloadId = downloadIdFor(item.browseId),
                                            ),
                                        )
                                    }
                                },
                                history = searchHistory,
                                suggestions = searchSuggestions,
                                typeaheadResults = viewModel.typeaheadResults.collectAsStateWithLifecycle().value,
                                onSubmit = viewModel::submitSearch,
                                // Suggestions land in search history via searchFor → recordSearch.
                                // History items (onHistoryClick) navigate/play without re-logging.
                                onSuggestionClick = viewModel::searchFor,
                                onHistoryClick = { entity ->
                                    // Tap a history entity: navigate to it or play it directly.
                                    // Do NOT recordEntity here — tapping an existing history item
                                    // must not update its timestamp and push it to the top.
                                    when (entity.entityType) {
                                        EntityType.TRACK -> {
                                            // Play the track by its video id
                                            playRadio(
                                                com.music.bitchord.data.model.Song(
                                                    videoId = entity.id,
                                                    title = entity.title,
                                                    artist = entity.subtitle,
                                                    thumbnailUrl = entity.artworkUrl,
                                                ),
                                                QueueSource(entity.title, PlaybackSourceType.SEARCH),
                                            )
                                        }
                                        EntityType.ALBUM, EntityType.ARTIST, EntityType.PLAYLIST, EntityType.OTHER -> {
                                            viewModel.openDetail(
                                                browseId = entity.id,
                                                title = entity.title,
                                                subtitle = entity.subtitle,
                                                thumbnailUrl = entity.artworkUrl,
                                            )
                                        }
                                    }
                                },
                                onHistoryRemove = viewModel::removeSearch,
                                onHistoryClear = viewModel::clearSearchHistory,
                                onTypeaheadLongPress = openSongMenu,
                                contentPadding = listPadding,
                                // Snug under the bar rather than a page's breathing
                                // gap below it: the field is in the bar (see the bar's
                                // accessory), so what comes next is the field's own
                                // suggestions and filters, and a gap reads as a break.
                                topPadding = topBarHeight() + 4.dp,
                                showField = false,
                                isBlocked = { song ->
                                    val configId = SourceRegistry.parseTrackKey(song.videoId)?.first
                                    !SourceRegistry.permitsForPlayback(configId, addonCeiling)
                                },
                                onBlockedSongClick = { song -> blockedAddonSong = song },
                                addonHistory =viewModel.addonSearchHistory.collectAsStateWithLifecycle().value,
                                onAddonHistoryClick = { term ->
                                    viewModel.onQueryChange(term)
                                    viewModel.submitSearch()
                                },
                                onAddonHistoryRemove = viewModel::removeAddonSearch,
                                onAddonHistoryClear = viewModel::clearAddonSearchHistory,
                                // The same queue opening the Local Music folder and
                                // tapping the row there would give.
                                onLibrarySongClick = { songs, index ->
                                    playFrom(
                                        songs,
                                        index,
                                        QueueSource(
                                            context.getString(R.string.local_music),
                                            PlaybackSourceType.BROWSE,
                                            "local:all",
                                        ),
                                    )
                                },
                            )
                            else -> {
                                // Worked out once for as long as what they are made of stays the same, not on every pass: this branch
                                // is recomposed for each change of the page, and these lists are the bulk of what it costs.
                                val notCopied = remember(downloadedReleases, localPlaylists) {
                                    downloadedReleases.filterNot { release ->
                                        localPlaylists.any {
                                            // Downloaded from the page it was copied from, or from the copy itself.
                                            it.sourceId == release.id.removePrefix("VL") ||
                                                it.browseId == release.id ||
                                                it.id == release.id
                                        }
                                    }
                                }
                                // An album brought over or downloaded is in the Albums section, not among the playlists.
                                val albumCopies = remember(localPlaylists) {
                                    localPlaylists.filter { dev.auden.library.LibraryKind.isAlbum(it.kind) }.mapTo(HashSet()) { it.browseId }
                                }
                                val likedMusicTitle = stringResource(R.string.liked_music)
                                val releaseDeviceItems = libraryDeviceItems(notCopied.filter { it.playlist })
                                val releaseAlbumItems = libraryAlbumItems(notCopied)
                                val (albumItemsNow, deviceItemsNow) = remember(
                                    releaseDeviceItems, releaseAlbumItems, albumCopies, localPlaylistItems, offlinePlaylistItems,
                                    signedIn, libraryState, likedMusicTitle,
                                ) {
                                    val deviceItemsBase = releaseDeviceItems +
                                        offlinePlaylistItems + localPlaylistItems.filter { it.browseId !in albumCopies }
                                    val albums = localPlaylistItems.filter { it.browseId in albumCopies } + releaseAlbumItems
                                    // The account's Liked Music is a playlist like any other: it has its place in the
                                    // Playlists section, which is the only way in to it.
                                    val likedMusicItem = likedMusicShelfItem(signedIn, libraryState, likedMusicTitle)
                                    val devices = deviceItemsBase + listOfNotNull(likedMusicItem)
                                    albums to devices
                                }
                                val recentSources = AppSettings.recentSources.collectAsStateWithLifecycle().value
                                val recentsMode by AppSettings.libraryRecentsMode.collectAsStateWithLifecycle()
                                val libraryRecents = remember(
                                    recentsMode, recentSources, localPlaylistItems, localPlaylists, followedArtistCards,
                                    offlinePlaylistItems, deviceItemsNow,
                                ) {
                                    val played = recentSources.map { r ->
                                        ShelfItem(title = r.title, subtitle = "", thumbnailUrl = r.thumbnailUrl.takeUnless { com.music.bitchord.ui.components.folderCoverStyle(r.id) != null }, videoId = null, browseId = r.id, addedAt = r.at)
                                    }
                                    // Dated by when each was saved: a library list by its creation, a device playlist by
                                    // the time its id was made from, an artist by when it was followed.
                                    val saved = localPlaylistItems.zip(localPlaylists) { item, list -> item.copy(addedAt = list.addedAt) } +
                                        offlinePlaylistItems.map { item ->
                                            item.copy(addedAt = com.music.bitchord.data.OfflinePlaylists.createdAt(item.browseId) ?: 0L)
                                        } +
                                        followedArtistCards.filter { it.browseId != null }
                                    when (recentsMode) {
                                        com.music.bitchord.ui.screens.LibraryRecentsMode.RECENTS ->
                                            dev.auden.library.LibraryOrder.recents(played = played, saved = saved, limit = 12)
                                        com.music.bitchord.ui.screens.LibraryRecentsMode.ADDED ->
                                            dev.auden.library.LibraryOrder.recentlyAdded(saved, limit = 12)
                                        com.music.bitchord.ui.screens.LibraryRecentsMode.PLAYED ->
                                            dev.auden.library.LibraryOrder.recentlyPlayed(played, limit = 12)
                                        // Every playlist the Playlists section holds, the albums kept there aside.
                                        com.music.bitchord.ui.screens.LibraryRecentsMode.PLAYLISTS ->
                                            dev.auden.library.LibraryOrder.playlistsByPlay(deviceItemsNow, played)
                                    }
                                }
                                LibraryScreen(
                                // Auden's library is its own: what YouTube Music and Spotify hold comes in from
                                // "Transfer your music", never read live into this page.
                                signedIn = true,
                                state = LOCAL_LIBRARY,
                                // Albums and followed artists are cards of the Library too, and can be pinned: without
                                // them here a pinned one counted against the limit and showed nowhere.
                                pinnableLists = listOf(
                                    ShelfItem(
                                        title = stringResource(R.string.downloads),
                                        subtitle = "",
                                        thumbnailUrl = null,
                                        videoId = null,
                                        browseId = "local:downloads",
                                    ),
                                ) + albumItemsNow + followedArtistCards.filter { it.browseId != null },
                                listState = libraryListState,
                                onShelfItemClick = onLibraryItemClick,
                                // Every shelf here has a menu behind it now — the account's
                                // own playlists get rename and delete on top of what a saved
                                // album or a Liked Music card gets. Holding an artist still
                                // does nothing; see [onBrowseLongPress].
                                onShelfItemLongPress = onBrowseLongPress,
                                onShowAll = { shelf -> navigator.push(AppRoute.LibraryShowAll(shelf)) },
                                onSignIn = { webSession = WebSessionMode.SIGN_IN },
                                onRetry = viewModel::loadLibrary,
                                refreshing = MainViewModel.Feed.LIBRARY in refreshing,
                                onRefresh = viewModel::refreshLibraryPage,
                                pullState = libraryPull,
                                contentPadding = titledListPadding,
                                showReplay = AppSettings.showLibraryStats.collectAsStateWithLifecycle().value,
                                hiddenLinks = AppSettings.libraryHiddenLinks.collectAsStateWithLifecycle().value,
                                onToggleLink = AppSettings::toggleLibraryLink,
                                onReorderLinks = AppSettings::setLibraryLinkOrder,
                                onUnpin = { id -> AppSettings.togglePinnedPlaylist(id) },
                                replay = {
                                    LibraryReplayEntry(
                                        cards = replayCards,
                                        loading = replay.loading,
                                        holder = dev.auden.profile.rememberProfileDisplay().name,
                                        memberSince = replay.memberSince,
                                        onOpenReplay = { page ->
                                            replayLandingPage = page
                                            navigator.push(AppRoute.Replay)
                                        },
                                    )
                                },
                                links = libraryLinks(
                                    deviceItems = deviceItemsNow,
                                    albumItems = albumItemsNow,
                                    onOpenShelf = { shelf -> navigator.push(AppRoute.LibraryShowAll(shelf)) },
                                    onOpenFolder = { item ->
                                        // From its row a folder slides in over the Library like any pushed screen.
                                        pushedFolder = item.browseId
                                        // No card was touched: a Recents card of the same folder, touched earlier, must
                                        // not fly its cover in — that is how it opens from Recents, and only from there.
                                        com.music.bitchord.ui.components.CoverTransitionTarget.key = null
                                        onLibraryItemClick(item)
                                    },
                                ),
                                // What was played and what was saved, one row, by the date of whichever happened last.
                                recents = libraryRecents,
                                recentsMode = recentsMode,
                                onRecentsModeChange = AppSettings::setLibraryRecentsMode,
                                topPicks = topPicks.orEmpty(),
                                // An album kept on the device and then downloaded is one album: its copy in
                                // the library is the card, not the download's record beside it.
                                deviceItems = deviceItemsNow,
                            )
                            }
                        }
                    }
                    // A pushed page keeps its saved state — a scroll position,
                    // a search typed into Settings — for as long as it is on
                    // the stack, so coming back to it finds it as it was left.
                    // Tabs keep theirs hoisted above, as they always have.
                    //
                    // The playing bars hold still with the player up, the app in
                    // the background, or this page on its way out: each frame of
                    // them redraws the page under the glass, for nobody.
                    val barsMotion = artworkMotion && transition.targetState == EnterExitState.Visible
                    val nowPlayingList = remember(player.song?.playbackSourceId, player.isPlaying) {
                        com.music.bitchord.ui.components.NowPlayingList(player.song?.playbackSourceId, player.isPlaying)
                    }
                    // A screen stacked on the account sheet's page is opaque: the sheet is under it.
                    val slotStacked = (showAccountSheet && sheetOwnerKey != null && key != sheetOwnerKey) ||
                        destination.isPushedFolder(pushedFolder)
                    val slotSettings = destination.isSettingsPage()
                    val slotGrouped = lightTheme && pageRoute.isSettingsRoute()
                    CoverTravelSlot((destination as? AppDestination.Release)?.browseId) {
                    val dragged = draggedOff(if (slotGrouped) GroupedLightPage else MaterialTheme.colorScheme.background) {
                        com.music.bitchord.ui.components.CoverTravel.activePage != null
                    }
                    Box(
                        if (slotStacked) {
                            dragged
                                .fillMaxSize()
                                // The shadow the leading edge of a stacked screen throws on what it covers.
                                .drawWithContent {
                                    val width = 28.dp.toPx()
                                    drawRect(
                                        brush = androidx.compose.ui.graphics.Brush.horizontalGradient(
                                            0f to Color.Transparent,
                                            1f to Color.Black.copy(alpha = 0.22f),
                                            startX = -width,
                                            endX = 0f,
                                        ),
                                        topLeft = Offset(-width, 0f),
                                        size = androidx.compose.ui.geometry.Size(width, size.height),
                                    )
                                    drawContent()
                                }
                                .background(if (slotGrouped) GroupedLightPage else MaterialTheme.colorScheme.background)
                        } else if (slotGrouped) {
                            dragged.fillMaxSize().background(GroupedLightPage)
                        } else if (slotSettings) {
                            // Opaque: it slides over the page it was opened from.
                            dragged.fillMaxSize().background(MaterialTheme.colorScheme.background)
                        } else {
                            dragged
                        },
                    ) {
                      MaterialTheme(
                        colorScheme = if (slotGrouped) {
                            MaterialTheme.colorScheme.copy(background = GroupedLightPage, surfaceVariant = Color.White)
                        } else {
                            MaterialTheme.colorScheme
                        },
                        typography = MaterialTheme.typography,
                        shapes = MaterialTheme.shapes,
                      ) {
                        CompositionLocalProvider(
                            LocalPlayingBarsMotion provides barsMotion,
                            com.music.bitchord.ui.components.LocalNowPlayingList provides nowPlayingList,
                            com.music.bitchord.ui.components.LocalOfflineBlocked provides offlineBlocked,
                            com.music.bitchord.ui.components.LocalAnchorLeaving provides remember(transition) { { transition.targetState == EnterExitState.PostExit } },
                        ) {
                            // A tab's is never dropped: its rows are found where they were left, with the card a page goes back to.
                            if (destination !is AppDestination.Tab) pageKeysSeen += key
                            pageStates.SaveableStateProvider(key, pageContent)
                        }
                        if (key == sheetOwnerKey && sheetInSlot) accountSheetHost()
                      }
                    }
                    }
                }
                }

                Box(Modifier.fillMaxSize().graphicsLayer { alpha = if (stackedOnSheet && !chromeStarted) 0f else chromeAlpha.value }) {
                // The top-bar footprint is transparent on every page so the
                // shared app-level gradient is continuous; its controls float
                // as separate circles in both the glass and blur materials.
                val isDetailVisible = detail != null &&
                    (detail.type == BrowseType.ALBUM ||
                        detail.type == BrowseType.PLAYLIST ||
                        detail.type == BrowseType.ARTIST) &&
                    !isLocalDetail
                val chromePageColor = if (isDetailVisible) {
                    detailPalette.background
                } else if (lightTheme && groupedRoutes) {
                    GroupedLightPage
                } else {
                    MaterialTheme.colorScheme.background
                }
                // Apple's scroll edge: what passes up under the status bar and the
                // controls is blurred — hardest at the top, none just below the
                // controls — rather than faded out to the page colour. It is a
                // Liquid Glass option: with glass off, the Progressive Blur setting
                // off, or under reduce dynamic blur, the bottom floor's own fade
                // stands in, turned upside down, so both edges share its curve
                // and colour.
                // On an artist page the photograph and logo run up under the status
                // bar, and either across them would only muddy them. It comes in as
                // the page scrolls past that header, when content starts passing
                // under the bar and needs the cover.
                //
                // Home's wordmark sits up there too, lifted under the bar by
                // HOME_TITLE_LIFT, and at rest the fade washed it out. It is held
                // off the same way, from the first pixel of scroll rather than
                // partway through, since the wordmark is the top of its heading.
                // Held off the same way on a playlist's or an album's page, whose cover runs up under the bar too.
                val artistListState = detail
                    ?.takeIf { isDetailVisible && (it.type == BrowseType.ARTIST || it.type == BrowseType.PLAYLIST || it.type == BrowseType.ALBUM) }
                    ?.let { detailListStates.getOrPut(it.browseId) { LazyListState() } }
                // Replay's heading too, over its glow. A page opened off it has no route, so this is Replay itself on show.
                val onReplay = route == AppRoute.Replay
                // The four main tabs carry their title in the list, level with the account pill: the top fade
                // is held off until that list scrolls, so the title is crisp at rest.
                val tabHeadingList = when {
                    route == AppRoute.Dj -> djListState
                    onReplay -> replayListState
                    route == null && detail == null -> when (selectedTab) {
                        TAB_HOME -> homeListState
                        TAB_EXPLORE -> exploreListState
                        TAB_LIBRARY -> libraryListState
                        else -> null
                    }
                    else -> null
                }
                dev.auden.perf.SlowFrames.OnScreen(screenName(showNowPlaying, route, detail?.type, selectedTab))
                TopScrollEdge(
                    header = artistListState ?: tabHeadingList,
                    overArtwork = artistListState != null,
                    heading = artistListState == null && tabHeadingList != null && !onReplay,
                    // Only over Replay is there a glow to match.
                    glow = replayTopEdge.takeIf { onReplay },
                    hazeState = hazeState,
                    blurred = !reduceDynamicBlur && glassActive,
                    pageColor = chromePageColor,
                    modifier = Modifier.align(Alignment.TopCenter),
                )

                // The tabs' pinned titles, above the scroll-edge blur and under the bar's own controls.
                // Fades out as another page is pushed over the tab: the tab itself lingers under the transition, and its
                // title would stay on show beneath the back button until the tab is finally let go.
                val onTabPage = (route == null || route == AppRoute.Dj) && detail == null && selectedMoodGenre == null
                val pinnedAlpha by animateFloatAsState(
                    // A tab that hands over no title (Search) must not keep showing the last one: the host is
                    // emptied when the page that set it goes, and what is remembered below is only for the fade.
                    targetValue = if (onTabPage && com.music.bitchord.ui.components.AppPinnedTitleHost.content != null) 1f else 0f,
                    animationSpec = tween(if (onTabPage) 200 else 220, easing = FastOutSlowInEasing),
                    label = "pinnedTitleAlpha",
                )
                // Kept while it fades: the page that owned it may already be gone.
                var lastPinned by remember { mutableStateOf<(@Composable () -> Unit)?>(null) }
                com.music.bitchord.ui.components.AppPinnedTitleHost.content?.let { lastPinned = it }
                if (pinnedAlpha > 0.01f) {
                    lastPinned?.let { title ->
                        Box(Modifier.align(Alignment.TopStart).fillMaxWidth().graphicsLayer { alpha = pinnedAlpha }) { title() }
                    }
                }
                com.music.bitchord.ui.components.PageTitlesInBar(route.isSettingsRoute() || route is AppRoute.SettingsChoice)
                val homeFeedback = com.music.bitchord.ui.feedback.isBetaBuild && com.music.bitchord.data.feedback.FeedbackClient.configured &&
                    route == null && detail == null && selectedTab == TAB_HOME && !stackedOnSheet && !wasStacked
                if (startStage >= com.music.bitchord.ui.START_STAGE_TOP_BAR) FrostedTopBar(
                    title = when (route) {
                        AppRoute.Downloads -> stringResource(R.string.downloads)
                        AppRoute.Discord -> "Discord"
                        AppRoute.History -> stringResource(R.string.history)
                        AppRoute.Dj -> stringResource(R.string.dj_home_title)
                        is AppRoute.LibraryShowAll -> route.shelf.title
                        is AppRoute.LibraryOther -> stringResource(R.string.library_other)
                        is AppRoute.ArtistShelf -> route.shelf.title
                        AppRoute.Moods -> stringResource(R.string.find_your_mood)
                        AppRoute.AccountScrobbling -> stringResource(R.string.account_integrations)
                        is AppRoute.Integration -> route.which.label()
                        AppRoute.YtMusicSync -> stringResource(R.string.ytsync_header)
                        AppRoute.Transfer -> stringResource(R.string.transfer_title)
                        AppRoute.Sources -> stringResource(R.string.sources)
                        AppRoute.ListenTogether -> stringResource(R.string.listen_together)
                        AppRoute.WearOs -> stringResource(R.string.wear_os_page_title)
                        AppRoute.DriveBackup -> stringResource(R.string.drive_backup_title)
                        AppRoute.DriveDevices -> stringResource(R.string.drive_devices_title)
                        AppRoute.Equalizer -> stringResource(R.string.equalizer)
                        AppRoute.Settings -> stringResource(R.string.settings)
                        is AppRoute.SettingsSection -> com.music.bitchord.ui.screens.settingsPageTitle(route.category)
                        is AppRoute.PlayerEditor -> stringResource(R.string.edit_player)
                        is AppRoute.SettingsChoice -> stringResource(route.choice.title)
                        AppRoute.EqualizerPresets -> stringResource(R.string.equalizer_preset)
                        AppRoute.Replay -> stringResource(R.string.auden_stats)
                        null -> when {
                            detail != null && detailActiveShelf != null -> detailActiveShelf?.title.orEmpty()
                            detail != null -> detail.title
                            selectedMoodGenre != null -> selectedMoodGenre?.title.orEmpty()
                            else -> tabs[selectedTab].let {
                                if (it.label == "Play") stringResource(R.string.listen_now) else it.label
                            }
                        }
                    },
                    // Every page, in either material, uses separated floating
                    // circles over the shared gradient — no full-width pane.
                    transparentBackdrop = true,
                    artworkPageChrome = true,
                    backButtonHazeState = hazeState,
                    trailingTitle = if (detail != null && detailActiveShelf != null) detail.title else null,
                    // Search has no large in-list header to hand the title back to —
                    // the field takes that space — so its bar title is always up.
                    scrolled = {
                        when {
                            // The page leads with its own large "Auden Stats", so the bar
                            // stays out of the way until that has been scrolled off.
                            route == AppRoute.Replay -> replayScrolled
                            // The DJ's page leads with its own large title, like a tab's page.
                            route == AppRoute.Dj -> false
                            route != null -> true
                            detail != null && detailActiveShelf != null -> true
                            detail != null -> detailScrolled
                            selectedMoodGenre != null -> true
                            // Home, Explore and Library keep their large title pinned, so the bar has none to add.
                            else -> selectedTab == TAB_SEARCH
                        }
                    },
                    refreshing = currentFeed != null && currentFeed in refreshing,
                    pullFraction = { currentPull?.distanceFraction ?: 0f },
                    // The same step the back gesture takes — see [goBack] —
                    // offered on anything pushed over a tab.
                    onBack = when {
                        // A page of the bar, like Home and Library: the bar's selector is how it is left.
                        route == AppRoute.Dj && detail == null && selectedMoodGenre == null -> null
                        route != null || detail != null || selectedMoodGenre != null -> goBack
                        else -> null
                    },
                    modifier = Modifier.align(Alignment.TopCenter),
                    // Only on the Search tab itself, not on anything pushed over it.
                    accessory = if (
                        selectedTab == TAB_SEARCH && route == null && detail == null && selectedMoodGenre == null
                    ) {
                        {
                            // The search field lives up here in the bar, beside the
                            // account photo, so it answers the nav bar's Search tap
                            // itself: focus and keyboard, the way the page used to.
                            val keyboard = LocalSoftwareKeyboardController.current
                            LaunchedEffect(searchFocusRequested) {
                                if (searchFocusRequested) {
                                    searchFieldFocus.requestFocus()
                                    keyboard?.show()
                                    searchFocusRequested = false
                                }
                            }
                            SearchField(
                                query = query,
                                onQueryChange = viewModel::onQueryChange,
                                onSubmit = viewModel::submitSearch,
                                focusRequester = searchFieldFocus,
                                placeholder = org.jetbrains.compose.resources.stringResource(SharedRes.string.search_hint),
                            )
                        }
                    } else null,
                    actions = {
                        // This is intentionally scoped to Listen together: the
                        // round-trip time is meaningful while coordinating a
                        // party, but would be noise in the rest of the app.
                        if (route == AppRoute.ListenTogether) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 8.dp),
                            ) {
                                when (val state = partyServerStatus) {
                                    is ServerConnectionState.CustomFallback -> {
                                        Icon(
                                            Icons.Rounded.CloudOff,
                                            contentDescription = stringResource(R.string.listen_together_top_bar_fallback, stringResource(R.string.listen_together_ping, state.latencyMs)),
                                            tint = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.size(14.dp),
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Text(
                                            text = stringResource(R.string.listen_together_ping, state.latencyMs),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.error,
                                            maxLines = 1,
                                        )
                                    }
                                    is ServerConnectionState.CustomOnline -> {
                                        Text(
                                            text = stringResource(R.string.listen_together_ping, state.latencyMs),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                        )
                                    }
                                    is ServerConnectionState.DefaultOnline -> {
                                        Text(
                                            text = stringResource(R.string.listen_together_ping, state.latencyMs),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                        )
                                    }
                                    ServerConnectionState.Checking -> {
                                        Text(
                                            text = stringResource(R.string.listen_together_server_checking),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                        )
                                    }
                                    ServerConnectionState.Offline -> {
                                        Text(
                                            text = stringResource(R.string.listen_together_server_offline_dash),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.error,
                                            maxLines = 1,
                                        )
                                    }
                                }
                            }
                        }
                        // Only worth surfacing where there's room for it and it won't
                        // be mistaken for a per-page action — Home, at rest.
                        if (route == null && detail == null && selectedTab == TAB_HOME) {
                            updateNotice?.let { update ->
                                UpdateAvailableAction(
                                    version = update.version,
                                    onClick = { showUpdateDialog = true },
                                )
                            }
                        }
                        // None on Settings or the pages opened from it: those are
                        // about the account, and the photo would only reopen them.
                        if (!(route != null && AppRoute.Settings in navigator)) {
                            // Left of the account photo, and only on Library itself:
                            // a history is a record of what was played, which reads
                            // as that tab's business rather than every tab's.
                            if (route == null && detail == null && selectedTab == TAB_LIBRARY) {
                                if (LibraryEditing.mode != LibraryEditMode.NONE) {
                                    // Editing: the one control is the one that ends it.
                                    IconButton(onClick = { LibraryEditing.mode = LibraryEditMode.NONE }) {
                                        Icon(
                                            Icons.Rounded.Check,
                                            contentDescription = stringResource(R.string.done),
                                            tint = com.music.bitchord.ui.components.accentColor(),
                                        )
                                    }
                                } else {
                                    IconButton(onClick = { showNewPlaylistTypes = true }, modifier = Modifier.menuAnchor()) {
                                        Icon(
                                            Icons.Rounded.Add,
                                            contentDescription = stringResource(R.string.new_playlist),
                                            tint = MaterialTheme.colorScheme.onSurface,
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            LibraryEditing.anchor = MenuAnchor.consume()
                                            LibraryEditing.optionsOpen = true
                                        },
                                        modifier = Modifier.menuAnchor(),
                                    ) {
                                        Icon(
                                            Icons.Rounded.MoreHoriz,
                                            contentDescription = stringResource(R.string.more),
                                            tint = MaterialTheme.colorScheme.onSurface,
                                        )
                                    }
                                }
                            }
                            // Left of the account photo, and only on a Library
                            // "Show all" grid — the same control the Downloads
                            // folder offers (see `LocalSearchField`), adapted to
                            // the one thing a playlist or album card carries: a
                            // title.
                            if (route is AppRoute.LibraryShowAll) {
                                // List | grid, the list on the left and the one a section opens on; one choice for every section.
                                val sectionView by AppSettings.librarySectionViewType.collectAsStateWithLifecycle()
                                Row(
                                    Modifier.clip(SquirclePillShape()).background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = .6f)),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    listOf(
                                        Triple(com.music.bitchord.data.settings.LibraryViewType.LIST, BitChordIcons.ListView, R.string.library_view_list),
                                        Triple(com.music.bitchord.data.settings.LibraryViewType.GRID, BitChordIcons.GridView, R.string.library_view_grid),
                                    ).forEach { (type, icon, label) ->
                                        val selected = type == sectionView
                                        IconButton(
                                            onClick = { AppSettings.setLibrarySectionViewType(type) },
                                            modifier = Modifier.size(36.dp).clip(SquirclePillShape()).background(
                                                if (selected) MaterialTheme.colorScheme.onSurface.copy(alpha = .14f) else Color.Transparent,
                                            ),
                                        ) {
                                            Icon(
                                                icon,
                                                contentDescription = stringResource(label),
                                                tint = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(20.dp),
                                            )
                                        }
                                    }
                                }
                                IconButton(onClick = ::openLibrarySortMenu, modifier = Modifier.menuAnchor()) {
                                    Icon(
                                        Icons.Rounded.Sort,
                                        contentDescription = stringResource(R.string.sort_library),
                                        tint = MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                            }
                            // Sort, only on an album or playlist page or a device
                            // folder — an artist page has no single track list to
                            // reorder. A folder's opens its own menu: its sort
                            // orders, and list or grid for its tabs.
                            //
                            // Search and the overflow flank it, as the share and
                            // "…" pair do on Apple Music's album page: the header
                            // below is left with just the sleeve, the title and
                            // Shuffle / Play / Add.
                            if ((isReleaseDetail || isLocalDetail) && detail != null) {
                                val releaseSongs = (detail.songs as? UiState.Success)?.data.orEmpty()
                                if (releaseSongs.isNotEmpty()) {
                                    IconButton(onClick = { detailSearching = !detailSearching }) {
                                        Icon(
                                            if (detailSearching) Icons.Rounded.Close else BitChordIcons.Search,
                                            contentDescription = stringResource(
                                                if (detailSearching) R.string.close_search else R.string.search_this_list,
                                            ),
                                            tint = MaterialTheme.colorScheme.onSurface,
                                        )
                                    }
                                }
                                // The menu itself is [FrostedSortMenu], composed
                                // with the app's other frosted overlays further
                                // down — in the main hierarchy, where the haze
                                // can see the content it blurs.
                                if (isLocalDetail && detail.browseId == "local:downloads" && !AppSettings.separateLocalFolders.value) {
                                    IconButton(onClick = { folderFilterOpen = true }, modifier = Modifier.menuAnchor()) {
                                        Icon(
                                            Icons.Rounded.FilterList,
                                            contentDescription = stringResource(R.string.filter_music),
                                            tint = MaterialTheme.colorScheme.onSurface,
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = { if (isLocalDetail) folderMenuOpen = true else songSortMenuOpen = true },
                                    modifier = Modifier.menuAnchor(),
                                ) {
                                    Icon(
                                        Icons.Rounded.Sort,
                                        contentDescription = stringResource(
                                            if (isLocalDetail) R.string.sort_music else R.string.sort_songs,
                                        ),
                                        tint = MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                                if (isLocalDetail && detail.browseId == "local:downloads" && releaseSongs.isNotEmpty()) {
                                    // The Downloads list has the menu any playlist has — less what it cannot do (download,
                                    // delete, duplicate, export): its songs are the ones in the list, in the order shown.
                                    IconButton(
                                        modifier = Modifier.menuAnchor(),
                                        onClick = {
                                            openBrowseMenu(BrowseTarget(
                                                browseId = detail.browseId,
                                                title = detail.title,
                                                subtitle = detail.subtitle,
                                                thumbnailUrl = detail.thumbnailUrl,
                                                type = BrowseType.PLAYLIST,
                                                songs = releaseSongs.sortedForLibrary(folderSortOf(detail.browseId)),
                                                fromCard = false,
                                                downloadId = null,
                                            ))
                                        },
                                    ) {
                                        Icon(
                                            Icons.Rounded.MoreHoriz,
                                            contentDescription = stringResource(R.string.more),
                                            tint = MaterialTheme.colorScheme.onSurface,
                                        )
                                    }
                                }
                                if (isReleaseDetail && releaseSongs.isNotEmpty()) {
                                    // The page's own tracks, in the order the page
                                    // shows them, so the sheet has them already and
                                    // Play, Shuffle and Open are the buttons beside
                                    // the one that opened it rather than rows on it.
                                    // Download lives in the sheet too — and the
                                    // tracks arrive stamped with the album they came
                                    // off, which is what the download record groups
                                    // them under.
                                    IconButton(
                                        modifier = Modifier.menuAnchor(),
                                        onClick = {
                                            openBrowseMenu(BrowseTarget(
                                                browseId = detail.browseId,
                                                title = detail.title,
                                                subtitle = detail.subtitle,
                                                thumbnailUrl = detail.thumbnailUrl,
                                                type = detail.type,
                                                songs = loadedWhole(releaseSongs, detail.continuation).sortedForDetail(songSort, detail.browseId).map { song ->
                                                    if (detail.type == BrowseType.ALBUM) {
                                                        song.copy(albumName = song.albumName ?: detail.title)
                                                    } else {
                                                        song
                                                    }
                                                },
                                                fromCard = false,
                                                downloadId = downloadIdFor(detail.browseId),
                                            ))
                                        },
                                    ) {
                                        Icon(
                                            Icons.Rounded.MoreHoriz,
                                            contentDescription = stringResource(R.string.more),
                                            tint = MaterialTheme.colorScheme.onSurface,
                                        )
                                    }
                                }
                            }
                            // Left of the account photo, on an artist page: iOS's
                            // share glyph, sending the artist's channel link — the
                            // one YouTube Music itself shares for an artist.
                            if (detail != null && !isLocalDetail && detail.type == BrowseType.ARTIST &&
                                detailActiveShelf == null && detail.browseId.startsWith("UC")
                            ) {
                                IconButton(
                                    onClick = {
                                        val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(
                                                Intent.EXTRA_TEXT,
                                                "https://music.youtube.com/channel/${detail.browseId}",
                                            )
                                        }
                                        context.startActivity(Intent.createChooser(sendIntent, detail.title))
                                    },
                                ) {
                                    Icon(
                                        Icons.Rounded.IosShare,
                                        contentDescription = stringResource(R.string.share),
                                        tint = MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                            }
                            // Left of the account photo, and only there while
                            // there is a batch to report on — see
                            // [TopBarDownloadButton], which decides that for
                            // itself rather than being told. Not on the page it
                            // opens, where it would only lead back to itself.
                            if (route != AppRoute.Downloads) {
                                TopBarDownloadButton(onClick = { navigator.push(AppRoute.Downloads) })
                            }
                            // Not on a release page, whose pill already carries
                            // three of its own controls — Apple Music leaves the
                            // profile off its album pages too.
                            // Nor on a screen opened from the account sheet: it would open the sheet it came from.
                            // On the Library the photo has a bubble of its own (the bar's `profile`).
                            // Nor on a list kept on this device: its pill is for the list's own options.
                            // Home on a beta: the way to send feedback, with the photo in a bubble of its own past it.
                            if (homeFeedback) {
                                IconButton(onClick = { com.music.bitchord.ui.feedback.FeedbackUi.open = true }) {
                                    Icon(
                                        com.music.bitchord.ui.icons.SfIcons.Bug,
                                        contentDescription = stringResource(R.string.feedback_title),
                                        tint = MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                            }
                            if (!homeFeedback && !(route == null && detail == null && selectedTab == TAB_LIBRARY) &&
                                !isReleaseDetail && !isLocalDetail && !stackedOnSheet && !wasStacked) TopBarAccountButton(
                                name = audenProfile.name.takeIf { !audenProfile.isPlaceholder },
                                photo = audenProfile.photo,
                                onClick = {
                                    sheetOwnerKey = destinationNow.key
                                    sheetOwnerDepth = navigator.entries.size
                                    showAccountSheet = true
                                },
                                onSwipeProfile = { forward -> viewModel.stepProfile(forward) },
                            )
                        }
                    },
                    profile = if (route == null && detail == null &&
                        (selectedTab == TAB_LIBRARY && LibraryEditing.mode == LibraryEditMode.NONE || homeFeedback) &&
                        !stackedOnSheet && !wasStacked) {
                        {
                            TopBarAccountButton(
                                name = audenProfile.name.takeIf { !audenProfile.isPlaceholder },
                                photo = audenProfile.photo,
                                onClick = {
                                    sheetOwnerKey = destinationNow.key
                                    sheetOwnerDepth = navigator.entries.size
                                    showAccountSheet = true
                                },
                                onSwipeProfile = { forward -> viewModel.stepProfile(forward) },
                            )
                        }
                    } else null,
                )

                // The selection's bar, under the top bar of whatever page songs are being picked on.
                Isolated {
                    if (songSelection.selecting) {
                        SongSelectionBar(
                            state = songSelection,
                            onMore = {
                                selectionMenuAnchor = MenuAnchor.consume()
                                selectionMenuOpen = true
                            },
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .padding(top = topBarContentPadding() + 4.dp, start = 16.dp, end = 16.dp),
                        )
                    }
                }

                // Drawn before the bars so their own glass reads on top of it.
                if (!hideNavbar) BottomFadeScrim(
                    withMiniPlayer = player.song != null,
                    // Not the wash: by the foot of the screen the page has finished
                    // easing out of it and into this, so this is what is actually
                    // under the tab bar.
                    pageColor = chromePageColor,
                    modifier = Modifier.align(Alignment.BottomCenter),
                )
                }

                // Whichever bar is drawing reports its height here, for the
                // guard to read at layout — never in composition, see the guard.
                val floatingBarsHeight = remember { mutableIntStateOf(0) }
                FloatingBarsTapGuard(
                    barsHeight = { if (hideNavbar) 0 else floatingBarsHeight.intValue },
                    modifier = Modifier.align(Alignment.BottomCenter),
                )

                // The DJ's button in the middle of the bar: a button, not a page. The rest of the app counts
                // its four tabs as it always has, so the bars are handed this list with the DJ slotted in at
                // the middle and the selection and the taps translated across.
                val showDjTabSetting by AppSettings.showDjTab.collectAsStateWithLifecycle()
                // The DJ stays offline: it works from the library, or from the device alone.
                val showDjTab = showDjTabSetting
                val djLabel = stringResource(R.string.dj_nav_tab)
                // Explore is all source music and has nothing to show without it: its tab leaves the bar. The
                // rest of the app keeps counting its four tabs; [shownTabs] says which of them the bar draws, in order.
                val noExplore = profile.sourcesBlocked
                val shownTabs = remember(noExplore) { listOf(TAB_HOME, TAB_EXPLORE, TAB_LIBRARY, TAB_SEARCH).filter { !(noExplore && it == TAB_EXPLORE) } }
                LaunchedEffect(noExplore) { if (noExplore && selectedTab == TAB_EXPLORE) selectedTab = TAB_HOME }
                // Always just before Library, as it is with Explore in the bar.
                val djSlot = shownTabs.indexOf(TAB_LIBRARY).coerceAtLeast(0)
                val navTabs = remember(tabs, showDjTab, djLabel, shownTabs) {
                    val base = shownTabs.map { tabs[it] }
                    if (showDjTab) {
                        base.toMutableList().apply { add(djSlot, BottomTab(djLabel, BitChordIcons.DjRing)) }
                    } else {
                        base
                    }
                }
                // The DJ's page is a place of the bar like the others: the selector rests on it while it is open,
                // and leaves it when another tab is chosen (which clears the page).
                val navSelected = when {
                    showDjTab && route == AppRoute.Dj -> djSlot
                    else -> shownTabs.indexOf(selectedTab).coerceAtLeast(0).let { at -> if (showDjTab && at >= djSlot) at + 1 else at }
                }

                // One tab handler, whichever bar is drawing it.
                // A tab is a fresh start: everything pushed over the old one —
                // routes and release pages alike — goes with it.
                val onTabSelected: (Int) -> Unit = { index ->
                    navigator.clear()
                    viewModel.closeMoodGenre()
                    selectedTab = index

                    // Every search tab tap resets the field, focuses it, and opens
                    // the keyboard through SearchScreen's focus request.
                    if (index == TAB_SEARCH) {
                        viewModel.onQueryChange("")
                        searchFocusRequested = true
                    }
                }

                // Tapping the tab that is already open takes its list back to the top; any other tap opens it.
                val tabScrollScope = rememberCoroutineScope()
                var tabScrollJob by remember { mutableStateOf<Job?>(null) }
                val navTabTapped: (Int) -> Unit = { tab ->
                    if (tab == selectedTab && tab != TAB_SEARCH && route == null && detail == null &&
                        selectedMoodGenre == null
                    ) {
                        tabScrollJob?.cancel()
                        tabScrollJob = tabScrollScope.launch { currentListState.scrollToTopEased() }
                    } else {
                        onTabSelected(tab)
                    }
                }
                val onNavTabSelected: (Int) -> Unit = { index ->
                    when {
                        showDjTab && index == djSlot ->
                            // The DJ's page: where a set is asked for. Where the player opens is its own business.
                            if (route != AppRoute.Dj) {
                                navigator.clear()
                                viewModel.closeMoodGenre()
                                navigator.push(AppRoute.Dj)
                            }
                        showDjTab && index > djSlot -> navTabTapped(shownTabs[index - 1])
                        else -> navTabTapped(shownTabs[index])
                    }
                }

                if (!hideNavbar && startStage >= com.music.bitchord.ui.START_STAGE_BOTTOM_BARS) if (glassActive) Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .widthIn(max = FLOATING_BAR_MAX_WIDTH)
                        .fillMaxWidth()
                        // Scrolling toward the end of the page takes the whole expanded bar down in size, about its foot,
                        // so it keeps its distance from the screen's edge, until it folds; scrolling back gives it again.
                        .graphicsLayer {
                            val scale = 1f - NAV_SHRINK * navShrink()
                            scaleX = scale
                            scaleY = scale
                            transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 1f)
                        }
                        .onSizeChanged { floatingBarsHeight.intValue = it.height },
                ) {
                    // The guard under the bars is as tall as they last were. Taken off the screen (a page opened from the
                    // account sheet, say) they report nothing more, and the guard went on swallowing every touch in a strip
                    // the height of a bar that is no longer there: so the height goes back to nothing as they go.
                    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { floatingBarsHeight.intValue = 0 } }
                    QueueActionNoticeHost(queueNotice)
                    // Liquid glass replaces the two stacked bars with the single
                    // component they are stacked to imitate: the now playing
                    // controls dock into the tab bar rather than riding above it,
                    // and the pair folds together on scroll. See [GlassNavBar].
                    GlassNavBar(
                        tabs = navTabs,
                        selectedIndex = navSelected,
                        onTabSelected = onNavTabSelected,
                        scrollConnection = navBarScroll,
                        song = player.song,
                        isPlaying = player.isPlaying,
                        isLoading = playPauseBusy,
                        onPlayPause = {
                            togglePlayPause()
                        },
                        onNext = { controller?.seekToNextMediaItem() },
                        onPrevious = { controller?.seekToPrevious() },
                        onExpand = if (reducePlayerMotion) {
                            { showNowPlaying = true }
                        } else {
                            playerSheetMotion::open
                        },
                        onLongPress = { bounds -> player.song?.let { openPlayerBarMenu(it, bounds) } },
                        controlsLocked = controlsLocked,
                        onBlockedControl = showHostOnlyNotice,
                        dock = activeDock,
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        // Capped and centred rather than run to the page's edges
                        // — see [FLOATING_BAR_MAX_WIDTH]. It sits on the Column
                        // rather than on each bar so the two are held to the same
                        // width and keep the shared left and right edge they have
                        // on a phone. Before fillMaxWidth, so the fill has
                        // already been bounded by the time it is applied.
                        .widthIn(max = FLOATING_BAR_MAX_WIDTH)
                        .fillMaxWidth()
                        .onSizeChanged { floatingBarsHeight.intValue = it.height },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    // The guard under the bars is as tall as they last were. Taken off the screen (a page opened from the
                    // account sheet, say) they report nothing more, and the guard went on swallowing every touch in a strip
                    // the height of a bar that is no longer there: so the height goes back to nothing as they go.
                    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { floatingBarsHeight.intValue = 0 } }
                    QueueActionNoticeHost(queueNotice)
                    player.song?.let { song ->
                        MiniPlayer(
                            song = song,
                            isPlaying = player.isPlaying,
                            isLoading = playPauseBusy,
                            hazeState = hazeState,
                            onPlayPause = {
                                togglePlayPause()
                            },
                            onNext = { controller?.seekToNextMediaItem() },
                            onPrevious = { controller?.seekToPrevious() },
                            onExpand = if (reducePlayerMotion) {
                                { showNowPlaying = true }
                            } else {
                                playerSheetMotion::open
                            },
                            onLongPress = { bounds -> openPlayerBarMenu(song, bounds) },
                            controlsLocked = controlsLocked,
                            onBlockedControl = showHostOnlyNotice,
                            dock = activeDock,
                            // Over the tab bar, which the card it opens into covers.
                            modifier = Modifier.zIndex(1f).fillMaxWidth(),
                        )
                        Spacer(Modifier.height(8.dp))
                    }
                    FloatingBottomBar(
                        tabs = navTabs,
                        selectedIndex = navSelected,
                        hazeState = hazeState,
                        onTabSelected = onNavTabSelected,
                    )
                }
                }
            }

        }

        // The DJ can be asked for with nothing loaded: its player is up while it chooses.
        val playerRaised = showNowPlaying && (playerSong != null || djStarted.pending)
        // Closing the player takes with it whatever was opened from it: the alerts and the menus it drew, and the
        // song's information and the Automix view, which are held outside it and would otherwise be left up (or turn
        // up over the page).
        // What is played is remembered by where it was played from, for the Library's recents.
        com.music.bitchord.data.TrackRecentSources(player.song, player.isPlaying)
        // The song's information stands alone: the menu it was opened from goes.
        LaunchedEffect(com.music.bitchord.ui.components.SongInfoRequest.pending != null) {
            if (com.music.bitchord.ui.components.SongInfoRequest.pending != null) songActions = null
        }
        LaunchedEffect(dev.auden.metadata.ui.SongEditorRequest.pending != null) {
            if (dev.auden.metadata.ui.SongEditorRequest.pending != null) {
                songActions = null
            }
        }
        LaunchedEffect(playerRaised) {
            if (!playerRaised) {
                com.music.bitchord.ui.components.SongInfoRequest.close()
                MixViewRequest.open = false
                showLyricsSources = false
                audioOutputMenu.open = false
                lyricsProviderMenu.open = false
                djMenuUp = false
            }
        }

        // ---- The page's still, for a menu hung over it ----
        // Taken as a ⋮ or ⋯ menu opens over a page, let go once it has played
        // its way out — see [pageBackdrop]. Read in a scope of its own, as
        // the menus are below, so a menu opening recomposes only this.
        Isolated {
            val pageMenuUp =
                (songActions != null && !(menuFromPlayer && playerRaised)) || browseActions != null ||
                    selectionMenuOpen || LibraryEditing.optionsOpen ||
                    songSortMenuOpen || folderMenuOpen || folderFilterOpen ||
                    com.music.bitchord.ui.components.AppMenu.request != null ||
                    com.music.bitchord.ui.screens.LibraryRecentsMenu.request != null
            LaunchedEffect(pageMenuUp, reduceDynamicBlur) {
                if (pageMenuUp && !reduceDynamicBlur && isGlassSupported()) {
                    pageBackdrop.capture()
                } else {
                    delay(SNAPSHOT_RELEASE_DELAY_MS)
                    pageBackdrop.release()
                }
            }
        }

        // ---- Long-press track actions ----
        // One body for every frame the track menu comes in: the panel hung off
        // a ⋮ or the player's ⋯, and the one a held row lifts into. Every
        // callback below is the same in each; only the frame differs.
        val songMenuBody: @Composable (Song) -> Unit = { heldSong ->
            // Set by whoever opened it — see [menuFromPlayer]. It cannot be
            // read off the player's own visibility any more, because on a
            // tablet the player is visible whatever the menu was opened from.
            val fromPlayer = menuFromPlayer
            // A row from search results, recents or a feed rarely knows which
            // album or artist page it belongs to, which left the menu with no
            // way to get there. Ask as the menu opens, the way the player
            // backfills its own track — the player's copy is already kept in
            // sync above, so it is left alone here.
            val needsLinks = !fromPlayer && heldSong.localUri == null &&
                heldSong.videoId.isNotBlank() &&
                (heldSong.albumId == null || heldSong.artistId == null)
            var menuLinks by remember(heldSong.videoId) { mutableStateOf<Song?>(null) }
            var menuLinksLoading by remember(heldSong.videoId) { mutableStateOf(needsLinks) }
            LaunchedEffect(heldSong.videoId, needsLinks) {
                if (!needsLinks) return@LaunchedEffect
                menuLinksLoading = true
                menuLinks = YtMusicRepository.trackLinks(heldSong.videoId).getOrNull()
                menuLinksLoading = false
            }
            val song = menuLinks?.takeIf { needsLinks && it.videoId == heldSong.videoId }?.let { extra ->
                heldSong.copy(
                    artistId = heldSong.artistId ?: extra.artistId,
                    albumId = heldSong.albumId ?: extra.albumId,
                    albumName = heldSong.albumName ?: extra.albumName,
                )
            } ?: heldSong
            val share: () -> Unit = {
                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, "https://music.youtube.com/watch?v=${song.videoId}")
                }
                context.startActivity(Intent.createChooser(sendIntent, song.title))
                songActions = null
            }
            // Navigating has to take the player down with the sheet, or the
            // page it opens lands behind a still-covering player.
            // The track's cover stands in for an album's, but never for an
            // artist's picture — that page loads its own.
            val openPage: (String, String, String, BrowseType) -> Unit = { id, title, sub, type ->
                songActions = null
                dismissPlayer()
                val art = song.thumbnailUrl.takeUnless { type == BrowseType.ARTIST }
                viewModel.openDetail(id, title, sub, art, type)
            }
            // Video vs audio, moved here from the player's own controls: it is
            // the same kind of choice as Revert to original / Upgrade
            // quality just above it — which recording is playing — so it now
            // sits in the same list rather than as a control of its own.
            //
            // Mirrors what the pill used to compute, keyed to this sheet's
            // own [song] rather than a `nowPlaying` lambda parameter: an
            // in-flight optimistic swap is still read off [optimisticVersionSong]
            // so a menu opened mid-switch describes the version actually
            // becoming current, not the one about to be left.
            val versionEffectiveSong = optimisticVersionSong?.takeIf {
                it.videoId == convertedAudioId || it.videoId == convertedVideoId || it.videoId == keepVideoId ||
                    it.videoId == YtMusicRepository.cachedAudioVersion(song.videoId)?.videoId ||
                    it.videoId == YtMusicRepository.cachedVideoVersion(song.videoId)?.videoId
            } ?: song
            fun versionAlignmentPending(targetId: String): Boolean =
                AppSettings.smartVersionAlignment.value &&
                    VersionAudioAligner.getCachedOffsetMs(song.videoId, targetId) == null &&
                    YtMusicRepository.versionTimeMap(song.videoId, targetId) == null
            val menuIsAudioVersion = if (optimisticVersionSong != null) {
                !optimisticVersionSong!!.isVideo
            } else {
                !song.isVideo && convertedVideoId != song.videoId
            }
            // Offered for the playing track wherever its menu is opened,
            // whether or not the other version has been found yet: the
            // switch looks it up, and says so when there isn't one.
            val onToggleVersion: (() -> Unit)? = if (
                controller?.currentMediaItem?.mediaId == song.videoId
            ) {
                toggle@{
                    songActions = null
                    // A party plays one cut for everyone in it — see
                    // [PlaybackService.smoothSwapCurrentTrackVersion].
                    if (partyState.inParty) {
                        showQueueNotice(versionContext.getString(R.string.version_switch_in_party))
                        return@toggle
                    }
                    if (switchingAudioVersion) return@toggle
                    val c = controller
                    val original = convertedFromVideo
                    val originalAudio = convertedFromAudio
                    when {
                        c == null -> Unit
                        original != null && (
                            convertedAudioId == song.videoId ||
                                convertedAudioId == versionEffectiveSong.videoId ||
                                convertedAudioId == optimisticVersionSong?.videoId
                            ) -> {
                            keepVideoId = original.videoId
                            convertedFromVideo = null
                            convertedAudioId = null
                            if (!versionAlignmentPending(original.videoId)) optimisticVersionSong = original
                            c.swapToVersion(original)
                        }
                        originalAudio != null && (
                            convertedVideoId == song.videoId ||
                                convertedVideoId == versionEffectiveSong.videoId ||
                                convertedVideoId == optimisticVersionSong?.videoId
                            ) -> {
                            convertedFromAudio = null
                            convertedVideoId = null
                            if (!versionAlignmentPending(originalAudio.videoId)) optimisticVersionSong = originalAudio
                            c.swapToVersion(originalAudio)
                        }
                        versionEffectiveSong.isVideo || song.isVideo -> {
                            val cached = YtMusicRepository.cachedAudioVersion(song.videoId)
                                ?: YtMusicRepository.cachedAudioVersion(versionEffectiveSong.videoId)
                            if (cached != null && cached.videoId != song.videoId &&
                                !versionAlignmentPending(cached.videoId)
                            ) {
                                optimisticVersionSong = cached.copy(
                                    isVideoOrigin = true,
                                    queueTier = song.queueTier,
                                    queueEntryId = song.queueEntryId,
                                    radioName = song.radioName,
                                    playbackSource = song.playbackSource,
                                    playbackSourceType = song.playbackSourceType,
                                    playbackSourceId = song.playbackSourceId,
                                )
                            }
                            scope.launch { switchToMusicOnly(song, pauseWhileResolving = false) }
                        }
                        else -> {
                            val cached = YtMusicRepository.cachedVideoVersion(song.videoId)
                                ?: YtMusicRepository.cachedVideoVersion(versionEffectiveSong.videoId)
                            if (cached != null && cached.videoId != song.videoId &&
                                !versionAlignmentPending(cached.videoId)
                            ) {
                                optimisticVersionSong = cached.copy(
                                    queueTier = song.queueTier,
                                    queueEntryId = song.queueEntryId,
                                    radioName = song.radioName,
                                    playbackSource = song.playbackSource,
                                    playbackSourceType = song.playbackSourceType,
                                    playbackSourceId = song.playbackSourceId,
                                )
                            }
                            scope.launch { switchToVideo(song, pauseWhileResolving = false) }
                        }
                    }
                }
            } else {
                null
            }
            // The library toggle needs tokens only YouTube can mint, and the
            // rating it comes back with is more authoritative than anything
            // the library feed knew — so the menu asks as it opens.
            LaunchedEffect(song.videoId) { viewModel.loadSongMenu(song.videoId) }
            // "Remove from this playlist" is only a sentence on a playlist
            // page the account can actually edit, and only for a row that
            // carries the per-entry id a removal is expressed in.
            val editable = viewModel.editablePlaylist(detail?.browseId)
                ?.takeIf { !fromPlayer && (it.isOnDevice || song.setVideoId != null) }
            val automixOn by AppSettings.smartFadeEnabled.collectAsStateWithLifecycle()
            SongActionsMenu(
                // The row as its list has it: that is the row the tick goes on.
                onSelect = if (fromPlayer) {
                    null
                } else {
                    {
                        songActions = null
                        songSelection.start(heldSong)
                    }
                },
                onFixSpotifyMatch = song.spotifyId?.let { { songActions = null; fixingSpotifyMatch = song } },
                // Offered for a song that is a file: a download, or a file on the device.
                onRepairMetadata = if (song.localUri != null || song.videoId in Downloads.savedMetadata.value) {
                    {
                        songActions = null
                        MetadataRepair.start(context, listOf(song))
                    }
                } else {
                    null
                },
                playingUri = player.song?.takeIf { it.videoId == song.videoId }?.localUri,
                song = song,
                signedIn = signedIn,
                likeStatus = likeStatusOf(song),
                onPlayNext = { playNext(song); songActions = null },
                onAddToQueue = { addToQueue(song); songActions = null },
                onStartRadio = { startRadio(song); songActions = null },
                // Stays open: the row it replaces itself with is the
                // progress, and closing the sheet would hide the only
                // answer to "did that work?".
                // From the Cached songs folder, the cache's own copy is the
                // download — the same as the row's download button there.
                onDownload = {
                    if (!fromPlayer && detail?.browseId == CACHE_FOLDER_BROWSE_ID) {
                        downloadFromCache(listOf(song))
                    } else {
                        downloadSong(song)
                    }
                },
                // The other direction: a device file going up to the
                // server. Closed first, unlike a download — progress and
                // the summary notice live outside the sheet.
                onUploadToWebDav =
                    if (com.music.bitchord.data.webdav.WebDavConfig.isConfigured(webdavUrl) &&
                        com.music.bitchord.data.webdav.WebDavUploads.isUploadable(song)
                    ) {
                        {
                            songActions = null
                            uploadToWebDav(listOf(song))
                        }
                    } else {
                        null
                    },
                // The sheet stays up for a rating: it shows the new state
                // in place, and people often thumb a song and then queue it.
                onToggleLike = { toggleLikeOf(song) },
                onAddToPlaylist = {
                    songActions = null
                    if (song.localUri != null && (song.videoId.startsWith("content://") || song.videoId.startsWith("file://"))) {
                        offlinePlaylistTarget = song
                    } else {
                        viewModel.loadPlaylists()
                        playlistTarget = song
                    }
                },
                onRemoveFromPlaylist = editable?.let {
                    {
                        songActions = null
                        viewModel.removeFromPlaylist(it.browseId, song)
                    }
                } ?: detail?.browseId
                    ?.takeIf { !fromPlayer && com.music.bitchord.data.PlaylistLocalFiles.has(it, song) }
                    ?.let { id ->
                        {
                            songActions = null
                            com.music.bitchord.data.PlaylistLocalFiles.remove(id, song)
                        }
                    } ?: detail?.browseId
                    ?.takeIf { !fromPlayer && song.localUri != null && OfflinePlaylists.isOfflinePlaylist(it) }
                    ?.let { id ->
                        {
                            songActions = null
                            OfflinePlaylists.remove(id, song)
                        }
                    },
                onRemoveFromHistory = song.feedbackToken?.takeIf { menuFromHistory }?.let { token ->
                    {
                        songActions = null
                        viewModel.removeFromHistory(token, onFailure = {
                            Toast.makeText(context, R.string.remove_from_history_failed, Toast.LENGTH_SHORT).show()
                        })
                    }
                },
                onOpenAlbum = { id ->
                    openPage(
                        id,
                        song.albumName ?: song.title,
                        song.artist,
                        BrowseType.ALBUM,
                    )
                },
                onOpenArtist = { id ->
                    openPage(id, song.artist, context.getString(R.string.artist), BrowseType.ARTIST)
                },
                // The player backfills its own track; any other row is
                // looked up as the menu opens — see `needsLinks` above.
                resolvingLinks = if (fromPlayer) linksLoading else needsLinks && menuLinksLoading,
                showSleepTimer = fromPlayer,
                // Offered for every playing track with a YouTube upload
                // behind it, not only for one an upgrade visibly swapped:
                // a source ranked above YouTube can be playing its own
                // idea of the song from the first second, and a wrong
                // match sounds like a wrong match whether or not anything
                // announced itself. See [Song.hasYouTubeOriginal].
                onRollbackToOriginal = if (fromPlayer &&
                    song.hasYouTubeOriginal() &&
                    // Nothing to revert *from*: the listener is hearing a
                    // file they saved, not a stream anything chose.
                    song.localUri == null &&
                    // Already there, and the menu says so with the row
                    // below instead.
                    song.videoId !in pinnedToOriginal &&
                    // And the same for a track that got back here without
                    // the listener asking: an upgrade that failed to prove
                    // itself is reverted automatically and pins nothing, so
                    // this row was being offered for a track already on
                    // YouTube's own stream, where it does nothing.
                    !playingYouTubesOwn(song.videoId, controller) &&
                    controller?.currentMediaItem?.mediaId == song.videoId
                ) {
                    {
                        controller?.revertToOriginal()
                        songActions = null
                    }
                } else {
                    null
                },
                // The way back, and for a pinned track the only one: it is
                // held off the automatic search on purpose, so nothing but
                // this will ever offer it a better copy again. Also shown
                // for a track whose upgrade failed and was reverted, which
                // is likewise sitting on YouTube's own stream with nothing
                // due to look at it again — [QualityUpgrade.refuseUpgrades]
                // takes a broken track off the automatic path for the rest
                // of the session, and `askByHand` is what clears that.
                onUpgradeQuality = if (fromPlayer &&
                    controller?.currentMediaItem?.mediaId == song.videoId &&
                    (
                        // A download, on Wi-Fi: it is streamed from here on and
                        // a better copy is looked for, so the listener can hear
                        // the superior version over Wi-Fi.
                        (song.videoId in Downloads.savedMetadata.value && AppSettings.meteredConnection.value == false) ||
                            (
                                (song.videoId in pinnedToOriginal || playingYouTubesOwn(song.videoId, controller)) &&
                                    // A track playing off a file the listener saved is not
                                    // playing a stream anything could upgrade — the pin on
                                    // it is only waiting for the day it is streamed again.
                                    song.localUri == null
                                )
                        )
                ) {
                    {
                        controller.upgradeQuality()
                        songActions = null
                    }
                } else {
                    null
                },
                upgradeQualityInProgress = fromPlayer && song.videoId in qualityUpgradesInFlight,
                onToggleAudioVersion = onToggleVersion,
                isAudioVersion = menuIsAudioVersion,
                audioVersionMissing = song.videoId in missingVersions,
                // Hidden outright when there's no real YouTube id behind
                // this row to build a link from. SongActionsMenu applies
                // the same guard, so a finished download — which keeps its
                // video id — shares its link, while a device-only file hides it.
                onShare = share.takeIf { song.videoId.isNotBlank() },
                onCopyLog = if (fromPlayer) {
                    {
                        songActions = null
                        scope.launch {
                            val text = TrackLog.forTrack(song, NerdStats.current.value)
                            clipboard.setText(AnnotatedString(text))
                            // The line count, not just "copied": it is the
                            // one thing the system's own paste confirmation
                            // doesn't say, and an empty log is a real
                            // outcome worth seeing rather than a silent one.
                            Toast.makeText(
                                context,
                                context.resources.getQuantityString(
                                    R.plurals.log_copied_line_count,
                                    text.lineSequence().count(),
                                    text.lineSequence().count(),
                                ),
                                Toast.LENGTH_SHORT,
                            ).show()
                        }
                    }
                } else {
                    null
                },
                onLyricsOffset = if (fromPlayer) {
                    {
                        songActions = null
                        showLyricsOffset = true
                    }
                } else {
                    null
                },
                // The popup lives in the player, so the menu only has to close
                // and ask for it; it lays the next transition out on its own.
                onAutomixOverview = if (fromPlayer && automixOn) {
                    {
                        songActions = null
                        MixViewRequest.open = true
                    }
                } else {
                    null
                },
            )
        }
        // ---- Now Playing ----
        if (playerRaised) {
            val keepScreenOn by AppSettings.keepScreenOn.collectAsStateWithLifecycle()
            // What rememberModalBottomSheetState builds, but able to start open,
            // and with every hide routed through [playerSheetMotion] — a drag
            // released low, a back press, a tap on the scrim. Refused here and
            // carried out there, on a curve slow enough to watch the artwork
            // fly home on, rather than on the sheet's own.
            val sheetDensity = LocalDensity.current
            val confirmSheetValue: (SheetValue) -> Boolean = { value ->
                // Read when asked, not when the sheet was made: the setting
                // can change while the player is up.
                if (value == SheetValue.Hidden && !reducePlayerMotion) {
                    playerSheetMotion.close()
                    false
                } else {
                    true
                }
            }
            val nowPlayingSheetState = rememberSaveable(
                saver = SheetState.Saver(
                    skipPartiallyExpanded = true,
                    confirmValueChange = confirmSheetValue,
                    density = sheetDensity,
                    skipHiddenState = false,
                ),
            ) {
                SheetState(
                    skipPartiallyExpanded = true,
                    density = sheetDensity,
                    // Already open when the app is the one raising it: its
                    // content is held down, and slid up, by the motion.
                    initialValue = if (playerSheetMotion.holding) SheetValue.Expanded else SheetValue.Hidden,
                    confirmValueChange = confirmSheetValue,
                )
            }
            DisposableEffect(nowPlayingSheetState) {
                playerSheetMotion.sheet = nowPlayingSheetState
                playerDock.sheetOffset = playerSheetMotion::position
                // The morph — see [PlayerSheetMotion.morphFraction]. Not under reduced player motion, where
                // the sheet is M3's own.
                if (!reducePlayerMotion) {
                    playerDock.fractionOverride = playerSheetMotion::morphFraction
                    playerDock.placementOverride = { playerSheetMotion.morphPlacement() }
                    playerDock.leaving = { playerSheetMotion.leaving }
                    playerDock.artOverride = playerSheetMotion::artFraction
                    playerDock.morphBase = playerSheetMotion::morphBase
                    playerDock.rising = { playerSheetMotion.rising }
                    playerDock.morphing = { playerSheetMotion.holding }
                    playerSheetMotion.miniTop = { playerDock.miniContainerOnScreen()?.top }
                    playerDock.morphCard = card@{
                        val t = playerDock.openFraction()
                        val bar = playerDock.miniContainerOnScreen()
                        val box = playerSheetBox[0]?.takeIf { it.isAttached }
                        if (!playerSheetMotion.holding || t >= 1f || bar == null || box == null) return@card null
                        // The very card the player is clipped to (see the sheet's drawWithContent), on screen. Where the
                        // player stands is worked out, not read off its box: this is asked for from the page's window,
                        // which may be laid out before the player's is this frame.
                        val window = box.findRootCoordinates().positionOnScreen()
                        // No bigger than where the player over it is opaque: the page's window can be a frame behind
                        // the player's, and a surface still following it there showed round the player's edge.
                        val k = t.coerceAtMost(com.music.bitchord.ui.player.MORPH_PLAYER_OPAQUE)
                        val sides = if (k < t) k else playerDock.artFraction()
                        val origin = Offset(window.x, window.y + (playerSheetMotion.morphPlacement(k) ?: 0f))
                        morphCard(bar.translate(-origin.x, -origin.y), box.size.width.toFloat(), box.size.height - origin.y, sides, morphFloor(k, sides, playerDock.morphBase() > 0f))
                            .translate(origin.x, origin.y)
                    }
                    playerDock.morphCorner = {
                        val bar = playerDock.miniContainerOnScreen()
                        if (bar == null) 0f else morphCorner(bar.height, with(sheetDensity) { PLAYER_SHEET_CORNER.toPx() }, playerDock.openFraction().coerceAtMost(com.music.bitchord.ui.player.MORPH_PLAYER_OPAQUE))
                    }
                }
                onDispose {
                    playerDock.fractionOverride = null
                    playerDock.placementOverride = null
                    playerDock.artOverride = null
                    playerDock.flyingArt = null
                    playerDock.morphing = { false }
                    playerDock.leaving = { false }
                    playerDock.morphCard = { null }
                    playerDock.sheetOffset = null
                    playerSheetMotion.onSheetGone()
                }
            }
            ModalBottomSheet(
                onDismissRequest = { showNowPlaying = false },
                sheetState = nowPlayingSheetState,
                // None of M3's: it follows the sheet's own animation, which is
                // no longer what moves the player. The player draws its own,
                // off where the player actually is — see the content below.
                scrimColor = if (reducePlayerMotion) BottomSheetDefaults.ScrimColor else Color.Transparent,
                // The player fills the screen and paints its own background to
                // the very top, so the sheet's default 28.dp top corners would
                // only cut two notches out of the artwork behind the status bar.
                // Square, and not clipped along its top — see [PlayerSheetShape].
                shape = PlayerSheetShape,
                containerColor = Color.Transparent,
                dragHandle = null,
                contentWindowInsets = { WindowInsets(0, 0, 0, 0) },
                // M3 caps a bottom sheet at [BottomSheetDefaults.SheetMaxWidth]
                // (640.dp) and centres it once the window is wider than that —
                // built for a sheet that's meant to look like a sheet next to
                // visible content either side. This one is the whole player;
                // capped at 640dp on a tablet it renders as a narrow card with
                // the page it's supposed to be covering visible down both
                // sides. Unspecified opts out of the cap entirely, so the
                // sheet always spans the full window this app draws it for.
                sheetMaxWidth = Dp.Unspecified,
                // Back is the app's to carry out, like every other close — see
                // the handler below. Left to M3, a back press is the one close
                // that never asks `confirmValueChange`: the sheet hides itself
                // straight away on its own curve, then the window leaves on its
                // exit animation with the artwork still drawn in it.
                properties = ModalBottomSheetProperties(shouldDismissOnBackPress = reducePlayerMotion),
            ) {
                // The flag goes on the sheet's own window view, so it holds only
                // while the player is up and is cleared the moment it leaves.
                val playerView = LocalView.current
                DisposableEffect(playerView, keepScreenOn) {
                    playerView.keepScreenOn = keepScreenOn
                    onDispose { playerView.keepScreenOn = false }
                }
                com.music.bitchord.ui.components.FramePace(com.music.bitchord.ui.components.Rest.SMOOTH) {
                    playerSheetMotion.holding || playerSheetMotion.leaving
                }
                // With M3's own back off, the dialog's dispatcher ends here.
                // Composed ahead of the player, so the player's own handlers —
                // the lyrics and the queue putting themselves away first — are
                // newer and are asked before this one.
                BackHandler(enabled = !reducePlayerMotion) { playerSheetMotion.close() }
                // Keeps a sheet still "settling" after a lyrics or queue
                // scroll from taking the next touch meant for that list.
                // See [PlayerSheetMotion.attachWindow].
                val sheetWindow = (LocalView.current.parent as? DialogWindowProvider)?.window
                // The player's window holds focus while it is up, so the volume
                // keys reach it rather than the activity.
                DacVolumeKeys()
                DisposableEffect(sheetWindow, reducePlayerMotion) {
                    if (!reducePlayerMotion) playerSheetMotion.attachWindow(sheetWindow)
                    onDispose { }
                }
                Box(
                    with(com.music.bitchord.ui.components.PressOrigin) { Modifier.followPresses() }
                        // Where the app is holding the player, if it is — see
                        // [PlayerSheetMotion.contentOffsetPx]. Placement only.
                        .offset { IntOffset(0, playerSheetMotion.contentOffsetPx()) }
                        .onGloballyPositioned { playerSheetBox[0] = it }
                        // The morph's surface: the mini player's shape growing into the whole player and back,
                        // the player drawn only inside it. The artwork and the credits fly within it.
                        .drawWithContent {
                            val t = playerDock.openFraction()
                            val bar = playerDock.miniContainerOnScreen()
                            val box = playerSheetBox[0]?.takeIf { it.isAttached }
                            if (!reducePlayerMotion && playerSheetMotion.holding && t < 1f && bar != null && box != null) {
                                val origin = box.positionOnScreen()
                                val card = morphCard(bar.translate(-origin.x, -origin.y), size.width, size.height - origin.y, playerDock.artFraction(), morphFloor(t, playerDock.artFraction(), playerDock.morphBase() > 0f))
                                val dim = pageDim(origin.y, bar.top)
                                val path = com.music.bitchord.ui.components.morphPath(
                                    card, morphCorner(bar.height, PLAYER_SHEET_CORNER.toPx(), t),
                                )
                                // The page, darker the further up the card is over it.
                                clipPath(path, androidx.compose.ui.graphics.ClipOp.Difference) {
                                    drawRect(Color.Black, -origin, Size(size.width, size.height + origin.y), alpha = dim)
                                }
                                // Trailing the card, the artwork can stand out of its top.
                                playerDock.flyingArt?.takeIf { it.top < card.top }?.let { art ->
                                    path.addRoundRect(
                                        androidx.compose.ui.geometry.RoundRect(art, androidx.compose.ui.geometry.CornerRadius(4.dp.toPx())),
                                    )
                                }
                                clipPath(path) { this@drawWithContent.drawContent() }
                            } else {
                                // Slid by a finger, the player is a sheet: its top corners round off as it leaves the top.
                                val at = playerSheetMotion.position()
                                // Held by the app but not yet morphing (the frame a finger lets go, while the morph's fraction is
                                // still 1): the player stands where the finger left it, and keeps the corners it had under it.
                                // Without this it was drawn square for that one frame.
                                val slid = if (playerSheetMotion.holding) {
                                    playerSheetMotion.morphPlacement()?.takeUnless { it.isNaN() } ?: 0f
                                } else if (!at.isNaN()) {
                                    at
                                } else {
                                    0f
                                }
                                if (!reducePlayerMotion && slid > 0.5f) {
                                    val top = playerDock.miniContainerOnScreen()?.top
                                    if (top != null) {
                                        drawRect(Color.Black, Offset(0f, -slid), Size(size.width, size.height), alpha = pageDim(slid, top))
                                    }
                                    val radius = PLAYER_SHEET_CORNER.toPx() * (slid / PLAYER_SHEET_CORNER_RAMP.toPx()).coerceIn(0f, 1f)
                                    val path = androidx.compose.ui.graphics.Path().apply {
                                        addRoundRect(
                                            androidx.compose.ui.geometry.RoundRect(
                                                rect = Rect(Offset.Zero, size),
                                                topLeft = androidx.compose.ui.geometry.CornerRadius(radius),
                                                topRight = androidx.compose.ui.geometry.CornerRadius(radius),
                                            ),
                                        )
                                    }
                                    clipPath(path) { this@drawWithContent.drawContent() }
                                } else {
                                    drawContent()
                                }
                            }
                        }
                        .guardSheetFromContentTouches(nowPlayingSheetState)
                        // The sheet fills the window, so its height is the
                        // whole of its travel: hidden sits that far down.
                        .onSizeChanged {
                            playerDock.sheetTravel = it.height.toFloat()
                            playerSheetMotion.laidOut = true
                        }
                        // The sheet is padded by the keyboard (M3 does it to every modal sheet); the player
                        // and its menus are laid out as they are without one.
                        .keepHeightUnderKeyboard(),
                ) {
                    // The still the ⋯ menu below blurs under its panel — taken
                    // by the tap that opens it (see onOpenMenu), not the player
                    // live, which re-rendered all of it under the panel on every
                    // frame anything in it moved (see [SnapshotBackdrop]). Let
                    // go once the menu has played its way out. Drawn in this
                    // sheet's own window, as the menu has to be to sit above
                    // the player. Not under "reduce dynamic blur": the panel
                    // is opaque then.
                    val songInfoUp = com.music.bitchord.ui.components.SongInfoRequest.pending != null
                    val automixOffer by com.music.bitchord.playback.smart.AutomixEngine.offering.collectAsStateWithLifecycle()
                    val playerAlertUp = songInfoUp || lyricsProviderMenu.open || automixOffer || addonLeftOutOfDownload != null
                    val playerMenuUp = (songActions != null && songMenuOrigin == null && menuFromPlayer) || djMenuUp ||
                        audioOutputMenu.open || playerAlertUp
                    // Taken as the output menu opens, like the ⋯'s (see onOpenMenu), for its glass to blur.
                    LaunchedEffect(audioOutputMenu.open) {
                        if (audioOutputMenu.open && !AppSettings.reduceDynamicBlur.value && !playerLiveCanvas) {
                            playerBackdrop.capture()
                        }
                    }
                    LaunchedEffect(playerMenuUp, reduceDynamicBlur) {
                        if (!playerMenuUp || reduceDynamicBlur) {
                            delay(SNAPSHOT_RELEASE_DELAY_MS)
                            playerBackdrop.release()
                        }
                    }
                    Box(
                        when {
                            reduceDynamicBlur -> Modifier
                            playerLiveCanvas -> Modifier.layerBackdrop(livePlayerBackdrop)
                            else -> Modifier.snapshotBackdropSource(playerBackdrop)
                        },
                    ) {
                        CompositionLocalProvider(LocalPlayerDock provides activeDock) {
                            nowPlaying(playerSong ?: DjPendingSong)
                        }
                    }
                    IosMenuPopover(
                        item = songActions?.takeIf { songMenuOrigin == null && menuFromPlayer },
                        anchor = songMenuAnchor,
                        onDismiss = { songActions = null },
                        backdrop = if (playerLiveCanvas) livePlayerBackdrop else playerBackdrop,
                    ) { song ->
                        songMenuBody(song)
                    }
                    dev.auden.perf.SlowFrames.WatchThisWindow()
                    // The audio output's: the same glass, centred across the player and hung at the output
                    // button's height, growing out of it.
                    IosMenuPopover(
                        item = if (audioOutputMenu.open) Unit else null,
                        anchor = audioOutputMenu.anchor,
                        onDismiss = { audioOutputMenu.open = false },
                        backdrop = if (playerLiveCanvas) livePlayerBackdrop else playerBackdrop,
                        centered = true,
                        menuWidth = AudioOutputMenuWidth,
                        // Its cover is a picture: added onto the glass it came out far too bright.
                        additive = false,
                    ) {
                        AudioOutputMenu(
                            song = playerSong,
                            accountName = audenProfile.name.takeIf { !audenProfile.isPlaceholder },
                            onParty = { audioOutputMenu.request(AudioOutputAction.PARTY) },
                            onCast = { audioOutputMenu.request(AudioOutputAction.CAST) },
                            onPipeline = { audioOutputMenu.request(AudioOutputAction.PIPELINE) },
                            onDismiss = { audioOutputMenu.open = false },
                        )
                    }
                    // The song's information and the lyrics provider chooser, as alerts over the player: drawn in this
                    // window, the one above it, and over the still of the player taken as it opens, as the menus above are.
                    LaunchedEffect(playerAlertUp) {
                        if (playerAlertUp && !AppSettings.reduceDynamicBlur.value && !playerLiveCanvas) playerBackdrop.capture()
                    }
                    val infoFrost = if (!playerLiveCanvas && !reduceDynamicBlur && isGlassSupported()) {
                        remember(playerBackdrop) { com.music.bitchord.ui.player.BackdropPlayerFrost(playerBackdrop) }
                    } else {
                        null
                    }
                    CompositionLocalProvider(
                        com.music.bitchord.ui.player.LocalPlayerFrost provides infoFrost,
                        // Over a live canvas there is no still: the glass samples the player live, not the page.
                        LocalAppBackdrop provides if (playerLiveCanvas) livePlayerBackdrop else LocalAppBackdrop.current,
                    ) {
                        PlayerAlerts(hazeState, lyricsProviderMenu, playerSong, lyricsSource, viewModel)
                        SharedAlerts(hazeState, addonLeftOutOfDownload) { addonLeftOutOfDownload = null }
                    }
                    // The DJ's: the same glass, hung off the DJ's button.
                    IosMenuPopover(
                        item = if (djMenuUp) Unit else null,
                        anchor = djMenuAnchor,
                        onDismiss = { djMenuUp = false },
                        backdrop = if (playerLiveCanvas) livePlayerBackdrop else playerBackdrop,
                    ) {
                        DjAskMenu(
                            askable = !dev.auden.profile.Profiles.answers.djDownloaded,
                            canSteer = djStarted.running && DjSession.isDjSong(playerSong?.videoId),
                            onSend = { text ->
                                djMenuUp = false
                                DjSession.request(context, text)
                            },
                            onMore = { djMenuUp = false; DjSession.more() },
                            onLess = { djMenuUp = false; DjSession.less() },
                            onStop = { djMenuUp = false; DjSession.stop() },
                        )
                    }
                }
            }
        }

        // ---- The player editor ----
        // Over the window, bars and all: it is a stage of its own, not a page. It comes in on a spring as a screen
        // being opened, and goes the same way; the page under it is the one it was opened from.
        run {
            val editorRoute = route as? AppRoute.PlayerEditor
            var lastEditor by remember { mutableStateOf(editorRoute) }
            if (editorRoute != null) lastEditor = editorRoute
            val editorMotion = if (AppSettings.reduceAnimation.value) snap<Float>() else spring<Float>(dampingRatio = 1f, stiffness = 300f)
            // The same spring drives the way in and the way out. It is held here, apart from the route, so the editor
            // stays composed until it has finished leaving: the route is gone the moment it is closed.
            val editorShown = editorRoute != null
            val editorProgress = remember { androidx.compose.animation.core.Animatable(if (editorShown) 1f else 0f) }
            LaunchedEffect(editorShown) { editorProgress.animateTo(if (editorShown) 1f else 0f, editorMotion) }
            if (editorShown || editorProgress.value > 0.001f) {
                lastEditor?.let { open ->
                    Box(
                        Modifier.graphicsLayer {
                            val p = editorProgress.value.coerceIn(0f, 1f)
                            alpha = p
                            // In from 0.9, out to 0.94: as before, a screen being opened and let go.
                            val scale = if (editorShown) 0.9f + 0.1f * p else 0.94f + 0.06f * p
                            scaleX = scale
                            scaleY = scale
                        },
                    ) {
                        PlayerEditorScreen(
                            data = rememberPlayerPreviewData(
                                song = player.song,
                                isPlaying = player.isPlaying,
                                position = player.position,
                                durationMs = player.durationMs,
                                queue = player.queue,
                                queueIndex = player.queueIndex,
                                lyrics = lyrics,
                                lyricsSource = lyricsSource,
                                lyricsProviderStates = lyricsProviderStates,
                                lyricsChecked = lyricsChecked,
                            ),
                            initialZone = open.zone,
                            initialOption = open.option,
                            onClose = { navigator.pop() },
                            onLyricsSources = { showLyricsSources = true },
                            onTranslationLanguage = { showTranslationLanguage = true },
                            onSpotifyCanvasAuth = { showSpotifyCanvasAuth = true },
                        )
                    }
                }
            }
        }

        // ---- Replay year story ----
        // Mounted over the window like the Replay story, for the same reason.
        com.music.bitchord.ui.replay.year.ReplayYearHost(
            year = replayYear.year,
            open = replayYear.open,
            onClose = replayYear.close,
        )

        // ---- Replay stories and their share alert ----
        // Mounted out here rather than inside the pane above, because a story
        // covers the window: on a tablet the page is only the left half of the
        // row, and a story laid out inside it would run alongside the player
        // instead of over it.
        com.music.bitchord.ui.replay.ReplayStoryHost(
            hazeState = hazeState,
            summary = replay.summary,
            holder = account?.name.orEmpty(),
            story = replayStory,
            sharing = showReplayShare,
            sharePage = replaySharePage,
            onCloseStory = { replayStory = null },
            onShareCard = { card ->
                replaySharePage = card
                showReplayShare = true
            },
            onCloseShare = { showReplayShare = false },
        )

        // ---- Track menu ----
        // In a recompose scope of its own: whether a menu is up is read in
        // here, and read in the app's own body it recomposed all of the app
        // on the frame the menu starts to grow — the stutter at the start of
        // its spring, blur or no blur.
        Isolated {
            // Drawn over everything, tab bar and mini player included, and kept
            // composed through its own exit — so it is not gated on songActions.
            HeldContextMenu(
                item = songActions,
                held = songMenuOrigin,
                backdrop = pageBackdrop,
                onDismiss = { songActions = null },
                // Tapping the track at the top opens its album, as Apple Music's does.
                header = { song ->
                    com.music.bitchord.ui.components.HeldSongHeader(
                        song,
                        song.albumId?.let { id ->
                            {
                                songActions = null
                                viewModel.openDetail(id, song.albumName ?: song.title, song.artist, song.thumbnailUrl, BrowseType.ALBUM)
                            }
                        },
                    )
                },
            ) { song ->
                songMenuBody(song)
            }
            // A tap on a ⋮ — or on the player's ⋯ while the player is part of the
            // page, as on a tablet — hangs the same menu off that button. While the
            // player is a sheet the sheet draws its own (above), so it can sit
            // over the player and blur it.
            // A player menu goes with the player: left up, it would carry on here,
            // over the page.
            LaunchedEffect(playerRaised) {
                if (!playerRaised && menuFromPlayer) songActions = null
            }
            IosMenuPopover(
                item = songActions?.takeIf { songMenuOrigin == null && !(menuFromPlayer && playerRaised) },
                anchor = songMenuAnchor,
                onDismiss = { songActions = null },
                backdrop = pageBackdrop,
            ) { song ->
                songMenuBody(song)
            }
            // The song's information, from a page. Raised, the player is a sheet in a window of its own that nothing
            // drawn here can be over, and the sheet draws it itself (above).
            if (!playerRaised) PlayerAlerts(hazeState, lyricsProviderMenu, player.song, lyricsSource, viewModel)
            // A closed menu forgets where it was held and what it hung off, so
            // whatever opens it next starts from nothing.
            LaunchedEffect(songActions == null) {
                if (songActions == null) {
                    songMenuOrigin = null
                    songMenuAnchor = null
                    menuFromHistory = false
                }
            }
        }

        // ---- A selection's menu ----
        // A song's menu for every picked song, hung off the selection bar's ⋮.
        // Several songs, one picker: files go to the device's own playlists, anything streamed to the
        // account's and the library's, where a file among them is kept beside the playlist.
        val fileIntoPlaylists: (List<Song>) -> Unit = { songs ->
            if (songs.isNotEmpty()) {
                if (songs.all { it.isDeviceFile }) {
                    offlinePlaylistTargets = songs
                } else {
                    viewModel.loadPlaylists()
                    playlistTargets = songs
                }
            }
        }
        Isolated {
            IosMenuPopover(
                item = if (selectionMenuOpen && songSelection.count > 0) Unit else null,
                anchor = selectionMenuAnchor,
                onDismiss = { selectionMenuOpen = false },
                backdrop = pageBackdrop,
            ) {
                // As picked when the menu opened: a row that closes the selection must not empty the
                // menu it is drawn on while that plays its way out.
                val songs = remember { songSelection.ordered() }
                // Closes the menu, and the selection with it: the action is what it was made for.
                val act: (() -> Unit) -> () -> Unit = { action ->
                    {
                        selectionMenuOpen = false
                        songSelection.clear()
                        action()
                    }
                }
                val pageId = detail?.browseId
                val editable = viewModel.editablePlaylist(pageId)
                val attached = pageId != null && songs.any { com.music.bitchord.data.PlaylistLocalFiles.has(pageId, it) }
                val offlinePage = pageId?.takeIf { OfflinePlaylists.isOfflinePlaylist(it) }
                val removable = songs.filter { song ->
                    (editable != null && (editable.isOnDevice || song.setVideoId != null)) ||
                        (pageId != null && com.music.bitchord.data.PlaylistLocalFiles.has(pageId, song)) ||
                        (offlinePage != null && song.localUri != null)
                }
                val removeFromPage: () -> Unit = {
                    val (files, rows) = removable.partition {
                        pageId != null && com.music.bitchord.data.PlaylistLocalFiles.has(pageId, it)
                    }
                    files.forEach { com.music.bitchord.data.PlaylistLocalFiles.remove(pageId.orEmpty(), it) }
                    when {
                        rows.isEmpty() -> Unit
                        editable != null -> viewModel.removeFromPlaylist(editable.browseId, rows)
                        offlinePage != null -> rows.forEach { OfflinePlaylists.remove(offlinePage, it) }
                    }
                    showQueueNotice(context.getString(R.string.song_removed_from_playlist))
                }
                val inCacheFolder = pageId == CACHE_FOLDER_BROWSE_ID
                val inDownloads = pageId == "local:downloads"
                val streamed = songs.filter { it.localUri == null }
                val uploadable = if (com.music.bitchord.data.webdav.WebDavConfig.isConfigured(webdavUrl)) {
                    songs.filter { com.music.bitchord.data.webdav.WebDavUploads.isUploadable(it) }
                } else {
                    emptyList()
                }
                val files = songs.filter { it.localUri != null || it.videoId in Downloads.savedMetadata.value }
                val historyTokens = if (route == AppRoute.History) songs.mapNotNull { it.feedbackToken } else emptyList()
                val allLiked = songs.all { likeStatusOf(it) == LikeStatus.LIKE }
                SelectionActionsMenu(
                    count = songs.size,
                    allLiked = allLiked,
                    // Every heart works: the device's own, and the account's too when one is signed in.
                    onToggleLike = run {
                        act {
                            // Liking takes every song that is not liked yet; with all of them liked, it takes the like back.
                            val targets = if (allLiked) songs else songs.filter { likeStatusOf(it) != LikeStatus.LIKE }
                            scope.launch {
                                targets.forEach { song ->
                                    toggleLikeOf(song)
                                    // One at a time: each is a request of its own to the account.
                                    if (song.localUri == null) delay(150)
                                }
                            }
                        }
                    },
                    // The selection stays until the picker is confirmed, so backing out of it loses nothing.
                    onAddToPlaylist = {
                        selectionMenuOpen = false
                        fileIntoPlaylists(songs)
                    },
                    onRemoveFromPlaylist = if (removable.isNotEmpty()) {
                        act {
                            if (removable.size > 1) {
                                selectionConfirm = SelectionConfirm(
                                    title = context.resources.getQuantityString(
                                        R.plurals.remove_songs_question, removable.size, removable.size,
                                    ),
                                    message = context.getString(R.string.remove_songs_from_this_playlist, detail?.title.orEmpty()),
                                    confirmLabel = context.getString(R.string.remove),
                                    onConfirm = removeFromPage,
                                )
                            } else {
                                removeFromPage()
                            }
                        }
                    } else {
                        null
                    },
                    onPlayNext = act { playSongsNext(songs) },
                    onAddToQueue = act { addSongsToQueue(songs) },
                    // From the Cached songs folder the cache's own copy is the download, as on its rows.
                    onDownload = when {
                        inCacheFolder -> act { downloadFromCache(songs) }
                        streamed.isNotEmpty() -> act { startDownload(streamed, null) }
                        else -> null
                    },
                    onUploadToWebDav = if (uploadable.isNotEmpty()) act { uploadToWebDav(uploadable) } else null,
                    onRepairMetadata = if (files.isNotEmpty()) act { MetadataRepair.start(context, files) } else null,
                    onRemoveFromCache = if (inCacheFolder) act { removeFromCache(songs) } else null,
                    onRemoveFromHistory = if (historyTokens.isNotEmpty()) {
                        act {
                            scope.launch {
                                historyTokens.forEach { token ->
                                    viewModel.removeFromHistory(token)
                                    delay(150)
                                }
                            }
                        }
                    } else {
                        null
                    },
                    onDeleteDownloads = if (inDownloads) {
                        act {
                            val delete: () -> Unit = {
                                scope.launch { songs.forEach { Downloads.delete(context, it.videoId) } }
                            }
                            if (songs.size > 1) {
                                selectionConfirm = SelectionConfirm(
                                    title = context.resources.getQuantityString(
                                        R.plurals.delete_downloads_question, songs.size, songs.size,
                                    ),
                                    message = context.getString(R.string.delete_download_warning),
                                    confirmLabel = context.getString(R.string.delete),
                                    onConfirm = delete,
                                )
                            } else {
                                delete()
                            }
                        }
                    } else {
                        null
                    },
                )
            }
        }

        // The playlist, cover and import dialogs, in a scope of their own: BitChordApp is at the JVM's method limit.
        Isolated {
            selectionConfirm?.let { request ->
                val dismiss = {
                    selectionConfirm = null
                    request.onCancel()
                }
                BackHandler(onBack = dismiss)
                ConfirmAlert(
                    hazeState = hazeState,
                    title = request.title,
                    message = request.message,
                    confirmLabel = request.confirmLabel,
                    onConfirm = {
                        selectionConfirm = null
                        request.onConfirm()
                    },
                    onDismiss = dismiss,
                )
            }

            creatingCover?.let { (browseId, name) ->
                com.music.bitchord.ui.cover.CoverCreator(
                    title = name,
                    songCount = dev.auden.library.LocalPlaylists.get(browseId)?.songs?.size ?: 0,
                    onCancel = { creatingCover = null },
                    onSave = { picture ->
                        creatingCover = null
                        scope.launch {
                            val saved = dev.auden.library.CustomPlaylistCovers.save(
                                context, browseId.removePrefix("local:playlist:"), picture,
                            )
                            if (saved != null) viewModel.setLocalPlaylistCover(browseId, saved)
                            showQueueNotice(context.getString(if (saved != null) R.string.cover_updated else R.string.cover_failed))
                        }
                    },
                )
            }

            croppingCover?.let { (browseId, uri) ->
                CoverCropper(
                    uri = uri,
                    outputSide = dev.auden.library.CustomPlaylistCovers.MAX_SIDE,
                    onCancel = { croppingCover = null },
                    onFailed = {
                        croppingCover = null
                        showQueueNotice(context.getString(R.string.cover_failed))
                    },
                    onCropped = { cropped ->
                        croppingCover = null
                        scope.launch {
                            val saved = dev.auden.library.CustomPlaylistCovers.save(
                                context, browseId.removePrefix("local:playlist:"), cropped,
                            )
                            if (saved != null) viewModel.setLocalPlaylistCover(browseId, saved)
                            showQueueNotice(context.getString(if (saved != null) R.string.cover_updated else R.string.cover_failed))
                        }
                    },
                )
            }

            // ---- Add to playlist / new playlist ----
            // One sheet for both, because they are one decision: the list of
            // playlists with a way to make another. `creatingPlaylist` opens it
            // straight onto the form, which is what the Library tile means.
            if (playlistTarget != null || playlistTargets.isNotEmpty() || creatingPlaylist) {
                // One song from its own menu, or several from a selection or a whole release.
                val targets = playlistTarget?.let(::listOf) ?: playlistTargets
                val target = targets.singleOrNull()
                val dismiss = {
                    playlistTarget = null
                    playlistTargets = emptyList()
                    creatingPlaylist = false
                    newPlaylistOptions = null
                }
                val deviceRows = localPlaylists.realPlaylists().map {
                    UserPlaylist(
                        playlistId = MainViewModel.DEVICE_PLAYLIST_PREFIX + it.id,
                        title = it.title,
                        subtitle = context.getString(R.string.local_playlist_subtitle, it.songs.size),
                        thumbnailUrl = it.songs.firstOrNull { s -> !s.thumbnailUrl.isNullOrBlank() }?.thumbnailUrl,
                    )
                }
                val pickerRows = deviceRows + playlists
                // Which of these already hold the song, read as the sheet opens
                // and again if the account's list arrives after it.
                val membership by viewModel.membership.collectAsStateWithLifecycle()
                LaunchedEffect(targets.map { it.selectionKey }, pickerRows.map { it.playlistId }) {
                    if (targets.isNotEmpty()) viewModel.loadMembership(targets, pickerRows)
                }
                DisposableEffect(Unit) { onDispose { viewModel.clearMembership() } }
                PlaylistPickerSheet(
                    playlists = pickerRows,
                    signedIn = signedIn,
                    loading = playlistsLoading,
                    song = target,
                    songs = targets,
                    startCreating = targets.isEmpty(),
                    privacyOptions = if (targets.isEmpty()) newPlaylistOptions else null,
                    present = membership.filterValues { it is MainViewModel.Member.Has && it.present }.keys,
                    checking = membership.filterValues { it is MainViewModel.Member.Checking }.keys,
                    onDismiss = dismiss,
                    onApply = { add, remove ->
                        if (targets.isNotEmpty()) {
                            // Read now: the picker's own copy is cleared as it closes, and a question may come first.
                            val members = membership
                            val apply: (List<UserPlaylist>) -> Unit = { removing ->
                                viewModel.applyPlaylistChanges(targets, add, removing, members) { added, removed, failed ->
                                    // One line for the whole batch, saying what changed.
                                    (
                                        when {
                                            added > 0 && removed > 0 -> context.getString(R.string.playlists_updated_notice)
                                            added > 1 -> context.resources.getQuantityString(
                                                R.plurals.added_to_playlists_notice, added, added,
                                            )
                                            added == 1 -> context.getString(R.string.song_added_to_playlist)
                                            removed > 0 -> context.getString(R.string.song_removed_from_playlist)
                                            failed > 0 -> context.getString(R.string.failed)
                                            else -> null
                                        }
                                        )?.let(showQueueNotice)
                                }
                            }
                            songSelection.clear()
                            // Taking several songs out of a playlist at once is asked about first; a "no"
                            // still files them into the playlists that were ticked.
                            if (targets.size > 1 && remove.isNotEmpty()) {
                                selectionConfirm = SelectionConfirm(
                                    title = context.resources.getQuantityString(
                                        R.plurals.remove_songs_question, targets.size, targets.size,
                                    ),
                                    message = context.getString(
                                        R.string.remove_songs_from_playlists, remove.joinToString(", ") { it.title },
                                    ),
                                    confirmLabel = context.getString(R.string.remove),
                                    onCancel = { if (add.isNotEmpty()) apply(emptyList()) },
                                    onConfirm = { apply(remove) },
                                )
                            } else {
                                apply(remove)
                            }
                        }
                    },
                    onCreate = { title, privacy ->
                        viewModel.createPlaylist(title, privacy, targets)
                        if (targets.size > 1) {
                            songSelection.clear()
                            showQueueNotice(context.getString(R.string.song_added_to_playlist))
                        }
                    },
                )
            }

            // ---- Add to a device playlist / new device playlist ----
            // The sheet above over the offline player's own playlists, for a track
            // that is a file on this device. Nothing here waits on a network, so
            // there is no loading state and the outcome is known on the tap.
            if (offlinePlaylistTarget != null || offlinePlaylistTargets.isNotEmpty() || creatingOfflinePlaylist) {
                val targets = offlinePlaylistTarget?.let(::listOf) ?: offlinePlaylistTargets
                val target = targets.singleOrNull()
                val dismiss = {
                    offlinePlaylistTarget = null
                    offlinePlaylistTargets = emptyList()
                    creatingOfflinePlaylist = false
                }
                // Which lists hold every file being filed already: those start ticked, and unticking one
                // takes the files out of it.
                val holding = remember(targets, offlinePlaylists, localPlaylists) {
                    if (targets.isEmpty()) {
                        emptySet()
                    } else {
                        val wanted = targets.mapNotNullTo(HashSet()) { it.localUri }
                        fun List<Song>.holdsAll() = mapNotNullTo(HashSet()) { it.localUri }.containsAll(wanted)
                        (localPlaylists.realPlaylists().filter { it.songs.holdsAll() }.map { it.id } +
                            offlinePlaylists.filter { it.songs.holdsAll() }.map { it.id }).toSet()
                    }
                }
                // Every list kept on this device: the offline player's own, and the library's (saved copies, imports,
                // lists made here), which hold streamed songs too — so a file can sit among them.
                val choices = remember(offlinePlaylists, localPlaylists) {
                    localPlaylists.realPlaylists().map { playlist ->
                        UserPlaylist(
                            playlistId = playlist.id,
                            title = playlist.title,
                            subtitle = context.resources.getQuantityString(
                                R.plurals.song_count_plural,
                                playlist.songs.size,
                                playlist.songs.size,
                            ),
                            thumbnailUrl = playlist.coverUrl ?: playlist.songs.firstNotNullOfOrNull { it.thumbnailUrl },
                        )
                    } + offlinePlaylists.map { playlist ->
                        UserPlaylist(
                            playlistId = playlist.id,
                            title = playlist.title,
                            subtitle = context.resources.getQuantityString(
                                R.plurals.song_count_plural,
                                playlist.songs.size,
                                playlist.songs.size,
                            ),
                            thumbnailUrl = playlist.songs.firstNotNullOfOrNull { it.thumbnailUrl }
                                .takeUnless { playlist.isLiked },
                        )
                    }
                }
                PlaylistPickerSheet(
                    playlists = choices,
                    loading = false,
                    song = target,
                    songs = targets,
                    startCreating = targets.isEmpty(),
                    offline = true,
                    present = holding,
                    onDismiss = dismiss,
                    onApply = { picked, unpicked ->
                        if (targets.isNotEmpty()) {
                            val libraryIds = localPlaylists.realPlaylists().mapTo(HashSet()) { it.id }
                            val apply: (List<UserPlaylist>) -> Unit = { removing ->
                                val (libraryPicked, offlinePicked) = picked.partition { it.playlistId in libraryIds }
                                val result = OfflinePlaylists.add(offlinePicked.mapTo(HashSet()) { it.playlistId }, targets)
                                var added = result.added
                                var alreadyThere = result.alreadyThere
                                libraryPicked.forEach { list ->
                                    if (dev.auden.library.LocalPlaylists.add(list.playlistId, targets) > 0) added++ else alreadyThere++
                                }
                                removing.forEach { list ->
                                    if (list.playlistId in libraryIds) {
                                        targets.forEach { dev.auden.library.LocalPlaylists.removeMatching(list.playlistId, it) }
                                    } else {
                                        targets.forEach { OfflinePlaylists.remove(list.playlistId, it) }
                                    }
                                }
                                showQueueNotice(
                                    when {
                                        added > 0 && removing.isNotEmpty() -> context.getString(R.string.playlists_updated_notice)
                                        added > 1 -> context.resources.getQuantityString(
                                            R.plurals.added_to_playlists_notice, added, added,
                                        )
                                        added == 1 -> context.getString(R.string.song_added_to_playlist)
                                        removing.isNotEmpty() -> context.getString(R.string.song_removed_from_playlist)
                                        alreadyThere > 0 -> context.getString(R.string.song_already_in_playlist)
                                        else -> context.getString(R.string.failed)
                                    },
                                )
                            }
                            songSelection.clear()
                            if (targets.size > 1 && unpicked.isNotEmpty()) {
                                selectionConfirm = SelectionConfirm(
                                    title = context.resources.getQuantityString(
                                        R.plurals.remove_songs_question, targets.size, targets.size,
                                    ),
                                    message = context.getString(
                                        R.string.remove_songs_from_playlists, unpicked.joinToString(", ") { it.title },
                                    ),
                                    confirmLabel = context.getString(R.string.remove),
                                    onCancel = { if (picked.isNotEmpty()) apply(emptyList()) },
                                    onConfirm = { apply(unpicked) },
                                )
                            } else {
                                apply(unpicked)
                            }
                        }
                    },
                    onCreate = { title, _ ->
                        OfflinePlaylists.create(title, targets)
                        if (targets.isNotEmpty()) {
                            songSelection.clear()
                            showQueueNotice(context.getString(R.string.song_added_to_playlist))
                        }
                    },
                )
            }

            fixingSpotifyMatch?.let { row ->
                SpotifyMatchSheet(row = row, onDismiss = { fixingSpotifyMatch = null }, onPick = { chosen ->
                    viewModel.applySpotifyCorrection(row, chosen)
                    fixingSpotifyMatch = null
                })
            }

            removingDeviceCopyOf?.let { id ->
                BackHandler { removingDeviceCopyOf = null }
                ConfirmAlert(
                    hazeState = hazeState,
                    title = stringResource(R.string.remove_device_copy_title),
                    message = stringResource(R.string.remove_device_copy_message),
                    confirmLabel = stringResource(R.string.remove),
                    onConfirm = {
                        viewModel.removeFromDevice(id)
                        removingDeviceCopyOf = null
                    },
                    onDismiss = { removingDeviceCopyOf = null },
                )
            }

            if (showNewPlaylistTypes) {
                BackHandler { showNewPlaylistTypes = false }
                // The account's lists, for importing one of them.
                LaunchedEffect(Unit) { viewModel.loadPlaylists() }
                NewPlaylistFlow(
                    hazeState = hazeState,
                    signedIn = signedIn,
                    accountPlaylists = playlists,
                    onCreate = { name, destination, privacy ->
                        // Picking YouTube Music here is the listener's own request to make it there.
                        if (destination == PlaylistDestination.DEVICE) {
                            viewModel.createPlaylist(name, PlaylistPrivacy.DEVICE, emptyList<Song>())
                        } else {
                            viewModel.createPlaylistWithVideoIds(name, privacy, emptyList())
                        }
                    },
                    onImportFile = { destination, _ ->
                        pendingImportDestination = destination
                        importLauncher.launch(arrayOf("*/*"))
                    },
                    onImportSpotify = { destination, privacy ->
                        spotifyImportPrivacy = if (destination == PlaylistDestination.DEVICE) PlaylistPrivacy.DEVICE else privacy
                        showSpotifyImportDialog = true
                    },
                    onImportYouTubeMusic = { playlist, destination, privacy ->
                        if (destination == PlaylistDestination.DEVICE) {
                            // A synced copy, kept up to date as the original is.
                            if (viewModel.deviceCopyOf(playlist.browseId) == null) {
                                viewModel.saveToDevice(playlist.browseId, playlist.title, playlist.thumbnailUrl)
                            } else {
                                showQueueNotice(context.getString(R.string.song_already_in_playlist))
                            }
                        } else {
                            scope.launch {
                                val songs = YtMusicRepository.allSongs(playlist.browseId).getOrNull().orEmpty()
                                if (songs.isEmpty()) {
                                    showQueueNotice(context.getString(R.string.failed))
                                } else {
                                    viewModel.createPlaylistWithVideoIds(playlist.title, privacy, songs.map { it.videoId }, songs) { _, title, _ ->
                                        showQueueNotice(context.getString(R.string.spotify_import_done, title))
                                    }
                                }
                            }
                        }
                    },
                    onImportYouTubeLink = { browseId, destination, privacy ->
                        scope.launch {
                            val (title, songs) = YtMusicRepository.linkedRelease(browseId).getOrNull() ?: (null to emptyList())
                            if (songs.isEmpty()) {
                                showQueueNotice(context.getString(R.string.failed))
                            } else {
                                viewModel.createPlaylistWithVideoIds(
                                    title ?: songs.firstOrNull()?.albumName ?: context.getString(R.string.new_playlist),
                                    if (destination == PlaylistDestination.DEVICE) PlaylistPrivacy.DEVICE else privacy,
                                    songs.map { it.videoId },
                                    songs,
                                    // The page it came from, kept as the copy's hidden source: an album link is saved as an
                                    // album (not a playlist), and the same link again tops the copy up instead of doubling it.
                                    sourceId = dev.auden.library.CloudSaver.sourceId(browseId),
                                ) { id, pTitle, _ ->
                                    showQueueNotice(context.getString(R.string.spotify_import_done, pTitle))
                                    id?.let { viewModel.openDetail(it, pTitle, "${songs.size} songs", songs.firstOrNull()?.thumbnailUrl) }
                                }
                            }
                        }
                    },
                    onDismiss = { showNewPlaylistTypes = false },
                )
            }

            if (showSpotifyImportDialog) {
                BackHandler { showSpotifyImportDialog = false }
                SpotifyImportAlert(
                    hazeState = hazeState,
                    signedIn = signedIn,
                    fixedPrivacy = spotifyImportPrivacy,
                    onImported = { title, privacy, songs, sourceId ->
                        // How many went in, when some did not: the notice and the page speak of that, not of the list.
                        var partial: Pair<Int, Int>? = null
                        viewModel.createPlaylistWithVideoIds(
                            title,
                            privacy,
                            songs.map { it.videoId },
                            songs,
                            sourceId,
                            onIncomplete = { added, total -> partial = added to total },
                        ) { browseId, pTitle, savedLocally ->
                            val missed = partial
                            showQueueNotice(
                                if (missed != null && !savedLocally) {
                                    context.getString(R.string.spotify_import_partial, missed.first, missed.second)
                                } else context.getString(
                                    if (savedLocally && signedIn && privacy != PlaylistPrivacy.DEVICE) R.string.spotify_import_local_fallback
                                    else R.string.spotify_import_done,
                                    pTitle,
                                ),
                            )
                            browseId?.let { id ->
                                viewModel.openDetail(id, pTitle, "${partial?.first ?: songs.size} songs", songs.firstOrNull()?.thumbnailUrl)
                            }
                        }
                    },
                    onDismiss = { showSpotifyImportDialog = false },
                )
            }
        }

        // ---- Album / playlist actions ----
        // Opened by holding a card on any tab, or from the release page's own
        // overflow. What a track's long-press menu is to one song, this is to
        // the whole release — the queue rows above all.
        // One body for every frame alike — see songMenuBody.
        val browseMenuBody: @Composable (BrowseTarget) -> Unit = { target ->
            // Every row here closes the menu first: the tracks may still have to
            // be fetched, and leaving the sheet up over a request nothing on it
            // reports on reads as a tap that didn't land.
            val act: ((List<Song>) -> Unit) -> () -> Unit = { action ->
                {
                    browseActions = null
                    withBrowseSongs(target, action)
                }
            }
            // Whose playlist this is, asked here rather than carried in by
            // whatever opened the sheet.
            //
            // Only the playlist's own page states it (see
            // InnertubeParser.parsePlaylistOwned), so a card has to send for the
            // answer and the sheet is already up by the time it lands — hence
            // read as state rather than settled once when the target was built.
            // Rename and Delete are absent until the answer says they apply, so
            // the sheet's worst moment is a beat without them on the user's own
            // playlist, rather than offering to delete a stranger's.
            LaunchedEffect(target.browseId) {
                viewModel.resolvePlaylistOwnership(target.browseId)
            }
            // Spelt out here rather than left to MainViewModel.editablePlaylist,
            // which is the same rule over the same two lists: that reads them as
            // plain values, which is right for a click handler and invisible to
            // Compose. Both are read from collected state so this sheet actually
            // recomposes when the answer arrives.
            val ownedPlaylists by viewModel.playlistOwned.collectAsStateWithLifecycle()
            // A playlist made on this device can be sent to YouTube Music and kept equal to
            // it. One that came from YouTube Music is the dependent side, so it has no row.
            val ytLinks by com.music.bitchord.data.YtPlaylistSync.links.collectAsStateWithLifecycle()
            val ytProgress by com.music.bitchord.data.YtPlaylistSync.progress.collectAsStateWithLifecycle()
            val ytFailures by com.music.bitchord.data.YtPlaylistSync.failures.collectAsStateWithLifecycle()
            val ytSkipped by com.music.bitchord.data.YtPlaylistSync.skipped.collectAsStateWithLifecycle()
            val autoRefreshIds by AppSettings.autoRefreshPlaylists.collectAsStateWithLifecycle()
            val syncLocalId = target.browseId?.takeIf { it.startsWith("local:playlist:") }?.removePrefix("local:playlist:")
            val syncable = syncLocalId != null && dev.auden.library.LocalPlaylists.get(syncLocalId)
                ?.sourceId.let { it == null || it.startsWith(SPOTIFY_PAGE_PREFIX) }
            val playlist = target.browseId?.let { viewModel.editablePlaylist(it).takeIf { _ -> it.startsWith("local:playlist:") } }
                ?: target.browseId
                    ?.takeIf { signedIn && ownedPlaylists[it] == true }
                    ?.let { id -> playlists.firstOrNull { it.browseId == id } }
            val remote = target.browseId?.startsWith("local:") == false
            // Spotify playlists saved on this device ("local:playlist:sp_local_…")
            // carry real YouTube video ids, so they download like a remote
            // playlist — but they have no YouTube Music page, so Share stays
            // on [remote] alone. The device-folder ids ("local:downloads",
            // "local:all", …) are neither.
            val downloadable = remote ||
                target.browseId?.startsWith("local:playlist:sp_local_") == true
            val pinnedPlaylists by AppSettings.pinnedPlaylists.collectAsStateWithLifecycle()
            // Device playlists and directories have nowhere on the Library
            // page to be pinned to that would still mean anything off-device.
            // Anything the Library can show as a card — playlists, albums, artists, podcasts, and the lists kept on this
            // device — but not the device's own folders.
            val pinnableId = target.browseId?.takeIf {
                !it.startsWith("local:") || it.startsWith("local:playlist:") || it.startsWith(OfflinePlaylists.PREFIX) ||
                    it == "local:downloads"
            }
            // One of the offline player's own playlists, which are the user's
            // to rename and delete — all but Liked, which is the app's.
            val offlineEditable = OfflinePlaylists.get(target.browseId)?.takeUnless { it.isLiked }
            // One of the lists made each day: its menu offers to animate its cover, or to make it again.
            val generatedMix = target.browseId?.let { dev.auden.home.GeneratedMixes.get(it) }
                ?.takeIf { com.music.bitchord.ui.screens.mixCoverPeriodMs(it.kind) > 0 }
            val topPickId = target.browseId?.takeIf { dev.auden.toppicks.TopPickSync.isPick(it) }
            BrowseActionsMenu(
                onSaveAsPlaylist = topPickId?.let { id ->
                    {
                        browseActions = null
                        // A card's title is the bare genre or artist: the playlist takes the name the list goes by.
                        val name = dev.auden.home.GeneratedMixes.get(id)
                            ?.let { dev.auden.toppicks.topPickTitle(context, it.kind, it.title) } ?: target.title
                        dev.auden.library.CloudSaver.save(context, id, name, target.thumbnailUrl)
                    }
                },
                animateCover = generatedMix?.let { com.music.bitchord.ui.components.AnimateCover(it.kind, it.images, it.title) },
                // The live answer, not the one the target was built with.
                target = target.copy(
                    playlist = playlist ?: offlineEditable?.let {
                        UserPlaylist(playlistId = it.id, title = it.title, subtitle = "", thumbnailUrl = null)
                    },
                ),
                onEditPlaylist = if (playlist != null || offlineEditable != null) {
                    {
                        browseActions = null
                        editingList = when {
                            playlist != null && playlist.isOnDevice -> EditingList(playlist.browseId, playlist.title, EditingKind.DEVICE, playlist)
                            playlist != null -> EditingList(playlist.browseId, playlist.title, EditingKind.ACCOUNT, playlist)
                            else -> offlineEditable?.let { EditingList(it.browseId, it.title, EditingKind.OFFLINE, null) }
                        }
                    }
                } else {
                    null
                },
                onPlayNext = act(playSongsNext),
                onAddToQueue = act(addSongsToQueue),
                onPlay = act { songs ->
                    QueueShuffle.disableForNextQueue()
                    play(songs, 0)
                }.takeIf { target.fromCard },
                onShuffle = act { songs ->
                    // As on a release page: shuffle goes on before the queue
                    // is built, so it is built shuffled rather than played
                    // out of order.
                    QueueShuffle.enableForNextQueue()
                    play(songs, songs.indices.random())
                }.takeIf { target.fromCard },
                onOpen = target.browseId
                    ?.takeIf { target.fromCard }
                    ?.let { id ->
                        {
                            browseActions = null
                            viewModel.openDetail(
                                browseId = id,
                                title = target.title,
                                subtitle = target.subtitle,
                                thumbnailUrl = target.thumbnailUrl,
                                type = target.type,
                            )
                        }
                    },
                // The one place a whole release is asked for, from a card and
                // from the release's own page alike — its header spends that
                // spot on the search now. Nothing on this device needs
                // fetching to be on it, so a local page is the exception.
                // What the target carries that the tracks don't is the
                // release's own name and cover, which is exactly what the
                // record wants.
                // Every playlist and folder has it: the files among its songs are
                // checked, and a song that only streams is left alone.
                onRepairMetadata = act { songs -> MetadataRepair.start(context, songs) },
                // Always offered on a list that was brought in, whatever its source: when that source cannot be read
                // (an album Spotify lists no songs for, a signed-out service) the dialog says why.
                keepUpdated = syncLocalId != null && syncLocalId in autoRefreshIds,
                keepUpdatedService = syncLocalId?.let { dev.auden.library.PlaylistOrigin.of(dev.auden.library.LocalPlaylists.get(it)?.sourceId)?.service },
                onToggleKeepUpdated = syncLocalId?.takeIf {
                    dev.auden.transfer.PlaylistRefresher.canRefresh(dev.auden.library.LocalPlaylists.get(it)?.sourceId)
                }?.let { id ->
                    {
                        // Turned on, it reads the source once at once, as the hand-made update would.
                        if (AppSettings.toggleAutoRefreshPlaylist(id)) dev.auden.transfer.PlaylistAutoRefresh.runNow(context, id)
                    }
                },
                onRefreshFromOrigin = syncLocalId?.takeIf {
                    dev.auden.library.LocalPlaylists.get(it)?.sourceId != null
                }?.let { id ->
                    {
                        browseActions = null
                        com.music.bitchord.ui.components.TransferDialogs.refresh.value =
                            com.music.bitchord.ui.components.TransferDialogs.Refresh(id, target.title)
                    }
                },
                onSyncYtMusic = if (syncable) {
                    {
                        if (signedIn) {
                            // Sending a playlist to YouTube Music is asked about first: what it will do there is shown.
                            com.music.bitchord.ui.components.TransferDialogs.export.value =
                                com.music.bitchord.ui.components.TransferDialogs.Export(target.browseId.orEmpty(), target.title)
                        } else {
                            Toast.makeText(context, R.string.yt_sync_sign_in, Toast.LENGTH_SHORT).show()
                        }
                    }
                } else {
                    null
                },
                ytSync = YtSyncRowState(
                    percent = syncLocalId?.let { ytProgress[it] },
                    associated = syncLocalId != null && syncLocalId in ytLinks,
                    error = syncLocalId?.let { ytFailures[it] },
                    skipped = syncLocalId?.let { ytSkipped[it] } ?: 0,
                ),
                onDownloadAll = act { songs ->
                    startDownload(
                        songs,
                        target.browseId
                            ?.takeIf { target.type != BrowseType.ARTIST }
                            ?.let { id ->
                                DownloadTarget(
                                    id = id,
                                    title = target.title,
                                    subtitle = target.subtitle,
                                    thumbnailUrl = target.thumbnailUrl,
                                    playlist = target.type == BrowseType.PLAYLIST,
                                )
                            },
                    )
                }.takeIf { downloadable },
                // The same link a share off YouTube Music's own overflow
                // gives — built from the browse id rather than fetched,
                // since nothing about it depends on the tracks or the
                // account. Left off an artist card (Share there is a
                // channel link, not a release, and nobody asked for it)
                // and off anything with no real browse id behind it.
                onShare = target.browseId
                    ?.takeIf { remote && (target.type == BrowseType.ALBUM || target.type == BrowseType.PLAYLIST) }
                    ?.let { id ->
                        {
                            val url = if (target.type == BrowseType.PLAYLIST) {
                                "https://music.youtube.com/playlist?list=${id.removePrefix("VL")}"
                            } else {
                                "https://music.youtube.com/browse/$id"
                            }
                            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, url)
                            }
                            context.startActivity(Intent.createChooser(sendIntent, target.title))
                            browseActions = null
                        }
                    },
                isPinned = pinnableId != null && pinnableId in pinnedPlaylists,
                technicalData = AppSettings.downloadsTechnical.collectAsStateWithLifecycle().value,
                onToggleTechnicalData = if (target.browseId == "local:downloads") {
                    { AppSettings.toggleDownloadsTechnical() }
                } else null,
                onTogglePin = pinnableId?.let { id ->
                    {
                        val nowPinned = AppSettings.togglePinnedPlaylist(id)
                        if (!nowPinned && id !in pinnedPlaylists) {
                            Toast.makeText(
                                context,
                                context.getString(
                                    R.string.pinned_playlist_limit,
                                    AppSettings.MAX_PINNED_PLAYLISTS,
                                ),
                                Toast.LENGTH_SHORT,
                            ).show()
                        }
                        browseActions = null
                    }
                },
                onReorder = playlist?.let { p ->
                    {
                        browseActions = null
                        // Rearranged on the playlist's own page: open it first
                        // when the menu was raised from anywhere else.
                        if (detail?.browseId != p.browseId) {
                            viewModel.openDetail(
                                browseId = p.browseId,
                                title = p.title,
                                subtitle = p.subtitle,
                                thumbnailUrl = p.thumbnailUrl,
                                type = BrowseType.PLAYLIST,
                            )
                        }
                        detailSearching = false
                        reorderTarget = p
                        reorderEntries = UiState.Loading
                        reorderSaving = false
                        viewModel.loadPlaylistEntries(p) { result ->
                            if (reorderTarget != p) return@loadPlaylistEntries
                            reorderEntries = result.fold(
                                onSuccess = { UiState.Success(it) },
                                onFailure = { UiState.Error(context.getString(R.string.failed)) },
                            )
                        }
                    }
                },
                onDelete = playlist?.let { p ->
                    {
                        browseActions = null
                        deleteRequest = DeleteRequest(
                            title = context.getString(R.string.delete_playlist_question, target.title),
                            message = context.getString(R.string.delete_playlist_warning),
                        ) { viewModel.deletePlaylist(p) }
                    }
                } ?: offlineEditable?.let { p ->
                    {
                        browseActions = null
                        deleteRequest = DeleteRequest(
                            title = context.getString(R.string.delete_playlist_question, target.title),
                            message = context.getString(R.string.delete_playlist_warning),
                        ) {
                            // Its page has nothing left to show; take it away too.
                            if (detail?.browseId == p.browseId) viewModel.closeDetail()
                            OfflinePlaylists.delete(p.browseId)
                        }
                    }
                },
                onToggleDevice = target.browseId
                    ?.takeIf { remote && (target.type == BrowseType.PLAYLIST || target.type == BrowseType.ALBUM) }
                    ?.let { id ->
                        {
                            browseActions = null
                            toggleDeviceCopy(id, target.title, target.thumbnailUrl)
                        }
                    },
                savedOnDevice = target.browseId?.let { id -> localPlaylists.any { it.sourceId == id.removePrefix("VL") } } == true,
                savingOnDevice = target.browseId?.removePrefix("VL") in savingToDevice,
                // A whole album, playlist or folder into playlists at once.
                onAddToPlaylist = act(fileIntoPlaylists).takeIf { target.type != BrowseType.ARTIST },
                onSelectSongs = if (!target.fromCard && target.browseId != null && target.browseId == detail?.browseId) {
                    {
                        browseActions = null
                        songSelection.start()
                    }
                } else {
                    null
                },
                onFetchLyrics = act { songs -> dev.auden.library.lyrics.LyricsBatch.start(context, songs, target.title) }
                    .takeIf { target.type == BrowseType.PLAYLIST || target.type == BrowseType.ALBUM },
                onDuplicate = playlist?.takeIf { it.isOnDevice }?.let { p ->
                    {
                        browseActions = null
                        dev.auden.library.LocalPlaylists.duplicate(
                            p.playlistId,
                            context.getString(R.string.playlist_copy_suffix, p.title),
                        )
                    }
                },
                onExport = playlist?.takeIf { it.isOnDevice }?.let { p ->
                    {
                        browseActions = null
                        exportingPlaylistId = p.playlistId
                    }
                },
                onDeleteDownload = target.downloadId?.let { id ->
                    {
                        browseActions = null
                        deleteRequest = DeleteRequest(
                            title = context.getString(R.string.delete_download_question, target.title),
                            message = context.getString(
                                if (dev.auden.toppicks.TopPickSync.isPick(id)) R.string.top_pick_delete_warning else R.string.delete_download_warning,
                            ),
                        ) { scope.launch { Downloads.deleteCollection(context, id) } }
                    }
                },
            )
        }
        // In a recompose scope of its own, as the track menu's is.
        Isolated {
            // The playlist's editor: its name, cover and description, on a sheet of its own — a text field and
            // its keyboard have no place on a menu floating over the page.
            editingList?.let { target ->
                val library = localPlaylists.firstOrNull { it.browseId == target.browseId }
                val notes by dev.auden.library.PlaylistNotes.notes.collectAsStateWithLifecycle()
                val coverRevision by dev.auden.library.PlaylistCovers.revision.collectAsStateWithLifecycle()
                coverRevision
                EditPlaylistSheet(
                    name = library?.title ?: target.title,
                    description = notes[target.browseId.removePrefix("local:playlist:").removePrefix("local:offline:")].orEmpty(),
                    coverUrl = library?.let {
                        dev.auden.library.PlaylistCovers.coverFor(context, it)
                            ?: it.songs.firstOrNull { s -> !s.thumbnailUrl.isNullOrBlank() }?.thumbnailUrl
                    },
                    canEditCover = target.kind == EditingKind.DEVICE,
                    hasCustomCover = dev.auden.library.CustomPlaylistCovers.isCustom(library?.coverUrl),
                    canEditDescription = target.kind != EditingKind.ACCOUNT,
                    onChoosePhoto = {
                        coverPickTarget = target.browseId
                        coverPicker.launch(
                            androidx.activity.result.PickVisualMediaRequest(
                                androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly,
                            ),
                        )
                    },
                    onCreateCover = { creatingCover = target.browseId to (library?.title ?: target.title) },
                    onRemoveCover = {
                        viewModel.setLocalPlaylistCover(target.browseId, null)
                        showQueueNotice(context.getString(R.string.cover_removed))
                    },
                    onSave = { name, note ->
                        val renamed = name.trim() != (library?.title ?: target.title).trim()
                        when (target.kind) {
                            EditingKind.OFFLINE -> if (renamed) {
                                OfflinePlaylists.rename(target.browseId, name)
                                viewModel.retitleDetail(target.browseId, name.trim())
                            }
                            else -> if (renamed) target.playlist?.let { viewModel.renamePlaylist(it, name) }
                        }
                        if (target.kind != EditingKind.ACCOUNT) dev.auden.library.PlaylistNotes.set(target.browseId, note)
                        editingList = null
                    },
                    onCancel = { editingList = null },
                )
            }
            HeldContextMenu(
                item = browseActions,
                held = browseMenuOrigin,
                backdrop = pageBackdrop,
                onDismiss = { browseActions = null },
                // Tapping the card at the top opens it, as a tap on it in the list
                // would have. Not for a Local Music grouping, which has no page.
                header = { target ->
                    com.music.bitchord.ui.components.HeldBrowseHeader(
                        target,
                        target.browseId?.let { id ->
                            {
                                browseActions = null
                                viewModel.openDetail(
                                    browseId = id,
                                    title = target.title,
                                    subtitle = target.subtitle,
                                    thumbnailUrl = target.thumbnailUrl,
                                    type = target.type,
                                )
                            }
                        },
                    )
                },
            ) { target ->
                browseMenuBody(target)
            }
            // A tap on a ⋯ — the release page's own — hangs the menu off it.
            IosMenuPopover(
                item = browseActions?.takeIf { browseMenuOrigin == null },
                anchor = browseMenuAnchor,
                onDismiss = { browseActions = null },
                backdrop = pageBackdrop,
            ) { target ->
                browseMenuBody(target)
            }
            LaunchedEffect(browseActions == null) {
                if (browseActions == null) {
                    browseMenuOrigin = null
                    browseMenuAnchor = null
                }
            }
            // The Library's ⋯, hung off it as the playlists' is.
            IosMenuPopover(
                item = if (LibraryEditing.optionsOpen) Unit else null,
                anchor = LibraryEditing.anchor,
                onDismiss = { LibraryEditing.optionsOpen = false },
                backdrop = pageBackdrop,
            ) {
                com.music.bitchord.ui.components.LibraryOptionsMenu(
                    onEditPinned = {
                        LibraryEditing.optionsOpen = false
                        LibraryEditing.mode = LibraryEditMode.PINNED
                    },
                    onEditSections = {
                        LibraryEditing.optionsOpen = false
                        LibraryEditing.mode = LibraryEditMode.SECTIONS
                    },
                )
            }
        }

        // ---- Welcome (once; under the sign-in WebView it can open) ----
        // There from the first frame, so no way in; on the way out it drops
        // like a dismissed sheet onto the app it was standing in front of.
        com.music.bitchord.ui.components.OnboardingBackupAlerts(
            asking = confirmOnboardingBackup,
            onAsked = { confirmOnboardingBackup = false },
            onChooseFile = { onboardingBackupPicker.launch(arrayOf("application/json", "text/plain", "*/*")) },
            status = onboardingBackupStatus,
            onStatusSeen = { onboardingBackupStatus = null },
        )
        val spotifyToken by AppSettings.spotifySpdcToken.collectAsStateWithLifecycle()
        val smartFade by com.music.bitchord.playback.SharedMix.shownOn.collectAsStateWithLifecycle()
        val solidMaterial by AppSettings.solidMaterial.collectAsStateWithLifecycle()
        val profile by dev.auden.profile.ProfileStore.profile.collectAsStateWithLifecycle()
        AnimatedVisibility(
            visibleState = onboardingShown,
            enter = EnterTransition.None,
            exit = slideOutVertically(
                tween<IntOffset>(durationMillis = 560, easing = OnboardingDismissEasing),
            ) { it },
        ) {
            OnboardingScreen(
                initialName = profile?.let { if (it.nameIsDefault) "" else it.name }.orEmpty(),
                initialPhoto = profile?.photo,
                spotifyConnected = spotifyToken.isNotBlank(),
                youtubeConnected = signedIn,
                authInProgress = (onboardingAuthOrigin && webSession == WebSessionMode.SIGN_IN) || (onboardingSpotifyOrigin && showSpotifyLogin),
                smartFade = smartFade,
                solid = solidMaterial,
                reduceMotion = reducePlayerMotion,
                importBusy = onboardingImportBusy,
                onConnectSpotify = { onboardingSpotifyOrigin = true; showSpotifyLogin = true },
                onConnectYoutube = { onboardingAuthOrigin = true; webSession = WebSessionMode.SIGN_IN },
                onImportBackup = { confirmOnboardingBackup = true },
                onImportPlaylist = { onboardingPlaylistPicker.launch(arrayOf("audio/x-mpegurl", "audio/mpegurl", "application/vnd.apple.xspf+xml", "application/json", "text/plain")) },
                onRequestMusicPermission = { onboardingRequestedMediaPermission = true; mediaPermissionLauncher.launch(mediaPermission) },
                onChoosePhoto = onboardingPhotoPicker,
                onSaveName = dev.auden.profile.ProfileStore::setName,
                onSaveSmartFade = AppSettings::setSmartFadeEnabled,
                onSaveSolid = AppSettings::setSolidMaterial,
                onFinish = { selectedTab = TAB_HOME; AppSettings.setOnboardingComplete() },
            )
        }

        // ---- Apple Music and Tidal sign-in: a sheet over the app, shown while a screen asks for it ----
        com.music.bitchord.ui.components.ServiceCaptureHost()

        // ---- Google sign-in WebView ----
        webSession?.let { mode ->
            WebSignInSheet(
                mode = mode,
                initialCookie = if (mode == WebSessionMode.SWITCH_CHANNEL) {
                    googleAccounts.firstOrNull { it.accountId == activeAccountId }?.cookie
                } else null,
                onDismiss = { webSession = null; onboardingAuthOrigin = false },
                onSession = { session, done -> viewModel.onWebSession(session, mode) { accepted -> done(accepted) } },
                onAccepted = {
                    webSession = null
                    if (AppRoute.AccountScrobbling in navigator && !onboardingAuthOrigin) {
                        // Connected from "Account & integrations": on to what can be done with it, not away from there.
                        if (mode == WebSessionMode.SIGN_IN) navigator.push(AppRoute.Integration(com.music.bitchord.ui.screens.Integration.YT_MUSIC))
                    } else if (mode == WebSessionMode.SIGN_IN && !onboardingAuthOrigin) {
                        navigator.clear()
                        selectedTab = TAB_LIBRARY
                    }
                    onboardingAuthOrigin = false
                },
            )
        }

        // ---- Diwali greeting, the update page and What's new: full-screen pages over everything ----
        DiwaliGreeting(visible = showDiwali, onDismiss = { showDiwali = false })
        UpdateAvailablePage(
            visible = showUpdateDialog && onboardingComplete && !showDiwali && updateNotice != null,
            update = updateNotice,
            onBack = { showUpdateDialog = false },
        )
        WhatsNewPage(whatsNewState, onBack = { showWhatsNew = false }, onUpdateFound = { showWhatsNew = false; showUpdateDialog = true })

        // Dialogs and alerts, in a scope of their own: BitChordApp had outgrown the JVM's method limit.
        Isolated {
            com.music.bitchord.ui.components.TransferActionBar()
            com.music.bitchord.ui.components.TransferDialogsHost(hazeState)
            com.music.bitchord.ui.components.TransferNoticeHost(
                signedIn = signedIn,
                enabled = onboardingComplete && !showDiwali && !showUpdateDialog,
                hazeState = hazeState,
                onOpenTransfer = { navigator.push(AppRoute.Transfer) },
            )
            com.music.bitchord.ui.components.AppMenuHost(pageBackdrop)
            com.music.bitchord.ui.screens.LibraryRecentsMenuHost(pageBackdrop)
            if (showLyricsSources) {
                BackHandler { showLyricsSources = false }
                LyricsSourcesDialog(
                    hazeState = hazeState,
                    onDismiss = { showLyricsSources = false },
                )
            }

            if (detail != null) {
                FrostedSortMenu(
                    open = songSortMenuOpen,
                    backdrop = pageBackdrop,
                    selected = songSort,
                    // Only a page whose files carry track tags — a local album —
                    // has anything to sort by track number.
                    offerTrackNumber = (detail?.songs as? UiState.Success)?.data
                        .orEmpty()
                        .any { it.trackNumber != null },
                    onSelect = { option ->
                        detail?.browseId?.let { AppSettings.setDetailSongSort(it, option) }
                        songSortMenuOpen = false
                    },
                    // A direction row sets its sort and leaves the menu up, so the arrow is seen to turn.
                    onSetSort = { option -> detail?.browseId?.let { AppSettings.setDetailSongSort(it, option) } },
                    // Flipping the date direction deliberately leaves the menu up:
                    // closing it here would cut the arrow's rotation animation off
                    // before it played, and the open menu lets the direction flip
                    // read against the list reordering behind the frost.
                    onFlipDateDirection = {
                        detail?.browseId?.let { browseId ->
                            val next = when (songSort) {
                                SongSort.DATE_ADDED_DESC -> SongSort.DATE_ADDED_ASC
                                SongSort.DATE_ADDED_ASC -> SongSort.DATE_ADDED_DESC
                                else -> SongSort.DATE_ADDED_DESC
                            }
                            AppSettings.setDetailSongSort(browseId, next)
                        }
                    },
                    onDismiss = { songSortMenuOpen = false },
                )
            }

            val menuFolder = detail?.browseId?.takeIf { it.isDeviceFolder() }
            if (menuFolder != null) {
                val downloadsFolder = menuFolder == "local:downloads"
                val viewType = folderViewTypeOf(menuFolder)
                FrostedFolderMenu(
                    open = folderMenuOpen,
                    backdrop = pageBackdrop,
                    sort = folderSortOf(menuFolder),
                    viewType = viewType,
                    downloads = downloadsFolder && !AppSettings.filterLocalMusic.value,
                    onSort = { option ->
                        if (downloadsFolder) AppSettings.setDownloadedMusicSort(option)
                        else AppSettings.setLocalMusicSort(option)
                    },
                    onToggleViewType = {
                        val next = if (viewType == LibraryViewType.GRID) LibraryViewType.LIST else LibraryViewType.GRID
                        if (downloadsFolder) AppSettings.setDownloadedMusicViewType(next)
                        else AppSettings.setLocalMusicViewType(next)
                        folderMenuOpen = false
                    },
                    onRepairMetadata = {
                        folderMenuOpen = false
                        val folderSongs = (detail?.songs as? UiState.Success)?.data.orEmpty()
                        MetadataRepair.start(context, folderSongs)
                    },
                    onDismiss = { folderMenuOpen = false },
                )
            }

            if (menuFolder == "local:downloads") {
                val sources by AppSettings.downloadsSources.collectAsStateWithLifecycle()
                FrostedFilterMenu(
                    open = folderFilterOpen,
                    backdrop = pageBackdrop,
                    sources = sources,
                    onToggleSource = { source ->
                        AppSettings.toggleDownloadsSource(source)
                        // The list is read again with the kinds now showing.
                        viewModel.reloadLocalDetail("local:downloads")
                    },
                    onClear = {
                        AppSettings.resetDownloadsSources()
                        viewModel.reloadLocalDetail("local:downloads")
                    },
                    onDismiss = { folderFilterOpen = false },
                )
            }

            // The account sheet, over the page and its bars; with a screen stacked on it, it is under that screen instead.
            if (sheetInOverlay) accountSheetHost()
            // The YouTube Music account picker, from Transfer and from Audio quality: over the page as any other.
            if (showAccountSelector) profileAlert()
            BackHandler(enabled = LibraryEditing.mode != LibraryEditMode.NONE) { LibraryEditing.mode = LibraryEditMode.NONE }

            if (showAppLanguage) {
                BackHandler { showAppLanguage = false }
                AppLanguageDialog(
                    hazeState = hazeState,
                    onDismiss = { showAppLanguage = false },
                )
            }

            if (showTranslationLanguage) {
                BackHandler { showTranslationLanguage = false }
                TranslationLanguageDialog(
                    hazeState = hazeState,
                    onDismiss = { showTranslationLanguage = false },
                )
            }

            if (showAccentPicker) {
                BackHandler { showAccentPicker = false }
                val currentAccent by AppSettings.accentColor.collectAsStateWithLifecycle()
                com.music.bitchord.ui.components.ChoiceAlert(
                    hazeState = hazeState,
                    title = stringResource(R.string.accent_color),
                    message = null,
                    options = com.music.bitchord.ui.components.AccentChoice.entries.toList(),
                    selected = currentAccent,
                    label = { choice -> context.getString(choice.labelRes()) },
                    leading = { choice ->
                        Box(
                            Modifier
                                .size(20.dp)
                                .clip(androidx.compose.foundation.shape.CircleShape)
                                .background(choice.shown()),
                        )
                    },
                    onSelect = { choice ->
                        AppSettings.setAccentColor(choice)
                        showAccentPicker = false
                    },
                    onDismiss = { showAccentPicker = false },
                )
            }

            if (showListenBrainzLogin) {
                var tokenInput by remember { mutableStateOf(listenBrainzToken) }
                ListenBrainzTokenAlert(
                    hazeState = hazeState,
                    tokenInput = tokenInput,
                    onTokenInputChange = { tokenInput = it },
                    onSave = {
                        AppSettings.setListenBrainzToken(tokenInput.trim())
                        showListenBrainzLogin = false
                    },
                    onDismiss = { showListenBrainzLogin = false },
                )
            }

            if (showResonanceLogin) {
                ResonanceLoginDialog(
                    hazeState = hazeState,
                    onClose = { showResonanceLogin = false },
                )
            }

            if (showLastfmLogin) {
                var usernameInput by remember { mutableStateOf("") }
                var passwordInput by remember { mutableStateOf("") }
                var lastfmError by remember { mutableStateOf<String?>(null) }
                var lastfmLoading by remember { mutableStateOf(false) }
                LastfmLoginAlert(
                    hazeState = hazeState,
                    usernameInput = usernameInput,
                    onUsernameInputChange = { usernameInput = it },
                    passwordInput = passwordInput,
                    onPasswordInputChange = { passwordInput = it },
                    error = lastfmError,
                    loading = lastfmLoading,
                    onSignIn = {
                        lastfmLoading = true
                        lastfmError = null
                        scope.launch {
                            try {
                                LastFM.initialize(
                                    apiKey = AppSettings.lastfmApiKey.value,
                                    secret = AppSettings.lastfmSecret.value,
                                )
                                LastFM.getMobileSession(usernameInput.trim(), passwordInput)
                                    .onSuccess { auth ->
                                        AppSettings.setLastfmSessionKey(auth.session.key)
                                        AppSettings.setLastfmUsername(auth.session.name)
                                        AppSettings.setLastfmEnabled(true)
                                        showLastfmLogin = false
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
                    onDismiss = { if (!lastfmLoading) showLastfmLogin = false },
                )
            }

            if (showWebDavEditor) {
                BackHandler { showWebDavEditor = false }
                ServerEditorHost(
                    hazeState = hazeState,
                    title = stringResource(R.string.webdav),
                    description = stringResource(R.string.webdav_description),
                    fields = listOf(
                        FieldConfig(
                            initial = AppSettings.webdavUrl.value,
                            placeholder = stringResource(R.string.webdav_server_url_hint),
                            keyboardType = KeyboardType.Uri,
                        ),
                        FieldConfig(
                            initial = AppSettings.webdavUsername.value,
                            placeholder = stringResource(R.string.username),
                        ),
                        FieldConfig(
                            initial = AppSettings.webdavPassword.value,
                            placeholder = stringResource(R.string.password),
                            keyboardType = KeyboardType.Password,
                            isPassword = true,
                        ),
                    ),
                    canSubmit = { it[0].isNotBlank() },
                    testFailedRes = R.string.webdav_test_failed,
                    onTest = { (url, username, password) ->
                        com.music.bitchord.data.webdav.WebDavRepository.testConnection(
                            url.trim(),
                            username.trim(),
                            password,
                        )
                    },
                    onSave = { (url, username, password) ->
                        AppSettings.setWebDavUrl(url.trim())
                        AppSettings.setWebDavUsername(username.trim())
                        AppSettings.setWebDavPassword(password)
                        showWebDavEditor = false
                    },
                    onDismiss = { showWebDavEditor = false },
                )
            }

            if (showSmbEditor) {
                BackHandler { showSmbEditor = false }
                ServerEditorHost(
                    hazeState = hazeState,
                    title = stringResource(R.string.smb),
                    description = stringResource(R.string.smb_description),
                    fields = listOf(
                        FieldConfig(
                            initial = AppSettings.smbHost.value,
                            placeholder = stringResource(R.string.smb_server_hint),
                            keyboardType = KeyboardType.Uri,
                        ),
                        FieldConfig(
                            initial = AppSettings.smbShare.value,
                            placeholder = stringResource(R.string.smb_share_hint),
                        ),
                        FieldConfig(
                            initial = AppSettings.smbBasePath.value,
                            placeholder = stringResource(R.string.smb_folder_hint),
                        ),
                        FieldConfig(
                            initial = AppSettings.smbUsername.value,
                            placeholder = stringResource(R.string.username),
                        ),
                        FieldConfig(
                            initial = AppSettings.smbPassword.value,
                            placeholder = stringResource(R.string.password),
                            keyboardType = KeyboardType.Password,
                            isPassword = true,
                        ),
                    ),
                    canSubmit = { it[0].isNotBlank() && it[1].isNotBlank() },
                    testFailedRes = R.string.smb_test_failed,
                    onTest = { (host, share, folder, username, password) ->
                        com.music.bitchord.data.smb.SmbRepository.testConnection(
                            host.trim(),
                            share.trim(),
                            folder.trim(),
                            username.trim(),
                            password,
                        )
                    },
                    onSave = { (host, share, folder, username, password) ->
                        AppSettings.setSmbHost(host.trim())
                        AppSettings.setSmbShare(share.trim())
                        AppSettings.setSmbBasePath(folder.trim())
                        AppSettings.setSmbUsername(username.trim())
                        AppSettings.setSmbPassword(password)
                        showSmbEditor = false
                    },
                    onDismiss = { showSmbEditor = false },
                )
            }

            // A clash mid-upload, answered here so the scrim covers the tab bar
            // and mini player like every other alert. Backing out is a skip —
            // leaving the batch suspended on a dismissed dialog would hang the
            // upload with no way to reach the question again.
            val uploadConflict by com.music.bitchord.data.webdav.WebDavUploads.conflict.collectAsStateWithLifecycle()
            uploadConflict?.let { req ->
                var applyToAll by remember(req) { mutableStateOf(false) }
                val answer: (com.music.bitchord.data.webdav.WebDavUploads.Choice) -> Unit = { choice ->
                    req.answer.complete(
                        com.music.bitchord.data.webdav.WebDavUploads.Resolution(choice, applyToAll),
                    )
                }
                BackHandler { answer(com.music.bitchord.data.webdav.WebDavUploads.Choice.SKIP) }
                WebDavConflictAlert(
                    hazeState = hazeState,
                    fileName = req.fileName,
                    showApplyToAll = req.remaining > 0,
                    applyToAll = applyToAll,
                    onApplyToAllChange = { applyToAll = it },
                    onOverwrite = { answer(com.music.bitchord.data.webdav.WebDavUploads.Choice.OVERWRITE) },
                    onKeepBoth = { answer(com.music.bitchord.data.webdav.WebDavUploads.Choice.KEEP_BOTH) },
                    onSkip = { answer(com.music.bitchord.data.webdav.WebDavUploads.Choice.SKIP) },
                    onDismiss = { answer(com.music.bitchord.data.webdav.WebDavUploads.Choice.SKIP) },
                )
            }

            // ---- Discord sign-in WebView ----
            if (showDiscordLogin) {
                FullSheet(
                    onDismiss = { showDiscordLogin = false },
                    title = stringResource(R.string.sign_in_to, "Discord"),
                    web = true,
                ) {
                    val close = animatedExit { showDiscordLogin = false }
                    DiscordLoginScreen(
                        modifier = Modifier.weight(1f),
                        onTokenCaptured = { token ->
                            AppSettings.setDiscordToken(token)
                            close()
                        },
                    )
                }
            }

            // ---- Spotify sign-in WebView ----
            // Out here with Discord's rather than on the Spotify page itself: see
            // SpotifyLoginScreen for what the blurred content tree does to a WebView.
            if (showSpotifyLogin) {
                FullSheet(
                    onDismiss = { showSpotifyLogin = false; onboardingSpotifyOrigin = false },
                    title = stringResource(R.string.spotify_sign_in),
                    web = true,
                ) {
                    val close = animatedExit { showSpotifyLogin = false }
                    SpotifyLoginScreen(
                        modifier = Modifier.weight(1f),
                        onConnected = { token ->
                            AppSettings.setSpotifySpdcToken(token)
                            onboardingSpotifyOrigin = false
                            close()
                        },
                    )
                }
            }

            if (showSpotifyCanvasAuth) {
                BackHandler { showSpotifyCanvasAuth = false }
                SpotifyCanvasAuthScreen(
                    onNavigateUp = { showSpotifyCanvasAuth = false }
                )
            }

            discordDialog?.let { which ->
                DiscordDialogHost(
                    which = which,
                    hazeState = hazeState,
                    onDismiss = { discordDialog = null },
                )
            }

            // At the root with the source editor, and for the same two reasons: it
            // is a haze card that has to sample the backdrop it is *not* inside,
            // and a full-window scrim that has to be full-window.
            if (editingPartyServer) {
                PartyServerEditor(
                    hazeState = hazeState,
                    onDismiss = { editingPartyServer = false },
                )
            }

            if (editingSignatureApi) {
                SignatureApiEditor(
                    hazeState = hazeState,
                    onDismiss = { editingSignatureApi = false },
                )
            }

            editingSource?.let { config ->
                SourceEditorAlert(
                    hazeState = hazeState,
                    config = config,
                    onDismiss = { editingSource = null },
                    onSaved = { editingSource = null },
                    onDelete = {
                        SourceRegistry.remove(config.id)
                        editingSource = null
                    },
                    scope = scope,
                )
            }

            if (showProxyEditor) {
                GlobalProxyEditorAlert(
                    hazeState = hazeState,
                    onDismiss = { showProxyEditor = false },
                )
            }

            editingSourceProxy?.let { config ->
                SourceProxyEditorAlert(
                    hazeState = hazeState,
                    config = config,
                    onDismiss = { editingSourceProxy = null },
                    onSaved = { editingSourceProxy = null },
                )
            }

            choosingSourceQuality?.let { config ->
                ChoiceAlert(
                    hazeState = hazeState,
                    title = stringResource(R.string.audio_quality),
                    message = null,
                    options = config.qualityOptions,
                    selected = config.activeQuality,
                    label = { it?.label.orEmpty() },
                    onSelect = { option ->
                        // Off the stored config, not the one this list opened with:
                        // a probe may have refreshed it since.
                        SourceRegistry.config(config.id)?.let {
                            SourceRegistry.update(it.copy(pickedQuality = option?.value))
                        }
                        choosingSourceQuality = null
                    },
                    onDismiss = { choosingSourceQuality = null },
                )
            }

            MetadataRepairDialog(hazeState)

            exportingPlaylistId?.let { id ->
                FrostedExportPicker(
                    hazeState = hazeState,
                    onPick = { format ->
                        exportingPlaylistId = null
                        dev.auden.library.LocalPlaylists.get(id)?.let { local ->
                            pendingExport = local to format
                            exportLauncher.launch(dev.auden.library.io.PlaylistTransfer.fileNameFor(local, format))
                        }
                    },
                    onDismiss = { exportingPlaylistId = null },
                )
            }

            deleteRequest?.let { request ->
                FrostedDeleteConfirm(hazeState = hazeState, request = request, onDismiss = { deleteRequest = null })
            }

            explainingOutdatedAddon?.let { config ->
                InfoAlert(
                    hazeState = hazeState,
                    title = config.displayName,
                    description = stringResource(R.string.source_needs_update),
                    onDismiss = { explainingOutdatedAddon = null },
                )
            }

            if (confirmJioSaavn) {
                ConfirmationAlert(
                    hazeState = hazeState,
                    title = stringResource(R.string.enable_jiosaavn),
                    description = stringResource(R.string.jiosaavn_mismatch_warning),
                    confirmLabel = stringResource(R.string.enable_anyway),
                    onConfirm = {
                        SourceRegistry.configs.value
                            .firstOrNull { it.kind == SourceKind.JIOSAAVN }
                            ?.let { SourceRegistry.setEnabled(it.id, true) }
                        confirmJioSaavn = false
                    },
                    onDismiss = { confirmJioSaavn = false },
                )
            }

            confirmBitPerfect?.let { mode ->
                ConfirmationAlert(
                    hazeState = hazeState,
                    title = stringResource(R.string.bit_perfect_confirm_title),
                    description = stringResource(R.string.bit_perfect_confirm_message),
                    confirmLabel = stringResource(R.string.enable),
                    onConfirm = {
                        AppSettings.setBitPerfectMode(mode)
                        confirmBitPerfect = null
                    },
                    onDismiss = { confirmBitPerfect = null },
                )
            }

            // Google Drive backup's questions; see DriveBackupAlertsHost.
            DriveBackupAlertsHost(
                hazeState = hazeState,
                onRestoreStarted = { if (navigator.visibleRoute() == AppRoute.DriveDevices) navigator.pop() },
            )

            if (confirmFixedVolume) {
                ConfirmationAlert(
                    hazeState = hazeState,
                    title = stringResource(R.string.usb_allow_fixed_volume_confirm_title),
                    description = stringResource(R.string.usb_allow_fixed_volume_confirm_message),
                    confirmLabel = stringResource(R.string.enable),
                    onConfirm = {
                        AppSettings.setUsbAllowFixedVolume(true)
                        confirmFixedVolume = false
                    },
                    onDismiss = { confirmFixedVolume = false },
                )
            }

            // Over the page and its frosted bars, under nothing but the alerts.
            DacVolumeHud(hazeState)

            blockedAddonSong?.let { song ->
                AddonBlockedAlert(
                    hazeState = hazeState,
                    song = song,
                    onDismiss = { blockedAddonSong = null },
                )
            }

            if (!playerRaised) SharedAlerts(hazeState, addonLeftOutOfDownload) { addonLeftOutOfDownload = null }
            com.music.bitchord.ui.screens.ProfilePrompts(hazeState) { navigator.push(AppRoute.Sources) }

            // Feedback's sheet and the shake that asks for it, and the first beta's invitation to the Discord.
            com.music.bitchord.ui.feedback.FeedbackHost(inSettings = route.isSettingsRoute(), ready = onboardingComplete)
            com.music.bitchord.ui.feedback.BetaDiscordAlert(
                enabled = onboardingComplete && !showDiwali && !showUpdateDialog && !showWhatsNew,
            )

            // The link screen, unlinking and the note about Auden Desktop, which waits its turn behind the rest.
            dev.auden.connect.ui.LinkHost(
                hazeState = hazeState,
                onboardingComplete = onboardingComplete,
                somethingElseUp = {
                    onboardingVisible || showDiwali || showUpdateDialog || showWhatsNew || showAccountSheet || playerRaised ||
                        webSession != null || showSpotifyLogin ||
                        (signedIn && dev.auden.transfer.TransferNotice.pending(context))
                },
                onOpening = { if (showNowPlaying) dismissPlayer() },
            )

            // "Edit info": a sheet over everything it can be opened from, the player too.
            dev.auden.metadata.ui.SongEditorHost(
                onRewritten = { uri, audioInPlace -> if (!audioInPlace) controller?.reopen(uri) },
            )
        }

    }
}

/**
 * The addon exclusions already explained this session, as `configId:reason` —
 * see [SourceRegistry.addonsLeftOutOfDownloads]. Process-wide rather than
 * remembered by the composition, so turning the phone doesn't say it again.
 */
private val explainedDownloadExclusions = java.util.Collections.synchronizedSet(mutableSetOf<String>())

/** UIKit's sheet curve: leaves at once, settles long — a sheet let go of, not pushed. */
private val OnboardingDismissEasing = CubicBezierEasing(0.32f, 0.72f, 0f, 1f)

private fun tween(durationMillis: Int) =
    androidx.compose.animation.core.tween<Float>(durationMillis)

@Composable
private fun LibrarySort.localizedLabel(): String = when (this) {
    LibrarySort.DEFAULT -> stringResource(R.string.sort_default)
    LibrarySort.TITLE_ASC -> stringResource(R.string.sort_title_ascending)
    LibrarySort.TITLE_DESC -> stringResource(R.string.sort_title_descending)
}

/** The Library's sort orders, out of the button they are asked for with. */
private fun openLibrarySortMenu() = com.music.bitchord.ui.components.AppMenu.open {
    val current by AppSettings.librarySort.collectAsStateWithLifecycle()
    LibrarySort.entries.forEach { option ->
        com.music.bitchord.ui.components.MenuChoiceRow(option.localizedLabel(), selected = option == current) {
            AppSettings.setLibrarySort(option)
            com.music.bitchord.ui.components.AppMenu.close()
        }
    }
}

/** The track-list sort menu, out of the top bar's button. */
@Composable
private fun FrostedSortMenu(
    open: Boolean,
    backdrop: com.music.bitchord.ui.components.backdrop.Backdrop,
    selected: SongSort,
    offerTrackNumber: Boolean,
    onSelect: (SongSort) -> Unit,
    onSetSort: (SongSort) -> Unit,
    onFlipDateDirection: () -> Unit,
    onDismiss: () -> Unit,
) {
    com.music.bitchord.ui.components.DropMenu(open = open, onDismiss = onDismiss, backdrop = backdrop) {
        // Title and Date added each take one row with a direction arrow, always shown: bright on the order in
        // use, faint on the others. Up is ascending (A to Z, oldest first) and down descending (Z to A, newest
        // first); a row that is not in use starts newest first or A to Z, and tapping the one in use flips it,
        // the arrow turning with the flip. A direction is only ever the one the arrow shows.
        FrostedMenuRow(
            label = SongSort.DEFAULT.localizedLabel(),
            checked = selected == SongSort.DEFAULT,
            onClick = { onSelect(SongSort.DEFAULT) },
        )
        if (offerTrackNumber) {
            FrostedMenuRow(
                label = SongSort.TRACK_NUMBER.localizedLabel(),
                checked = selected == SongSort.TRACK_NUMBER,
                onClick = { onSelect(SongSort.TRACK_NUMBER) },
            )
        }
        FrostedDirectionRow(
            label = stringResource(R.string.sort_title_toggle),
            active = selected == SongSort.TITLE_ASC || selected == SongSort.TITLE_DESC,
            descending = selected == SongSort.TITLE_DESC,
            onClick = {
                onSetSort(if (selected == SongSort.TITLE_ASC) SongSort.TITLE_DESC else SongSort.TITLE_ASC)
            },
        )
        FrostedDirectionRow(
            label = stringResource(R.string.sort_date_added_toggle),
            active = selected == SongSort.DATE_ADDED_ASC || selected == SongSort.DATE_ADDED_DESC,
            descending = selected != SongSort.DATE_ADDED_ASC,
            onClick = onFlipDateDirection,
        )
    }
}

/**
 * One sort with a direction: the tick column, the label, and an arrow that always shows which way it runs (up
 * ascending, down descending), lit while this sort is the one in use and faint while it is not.
 */
@Composable
private fun FrostedDirectionRow(
    label: String,
    active: Boolean,
    descending: Boolean,
    onClick: () -> Unit,
) {
    val arrowRotation by animateFloatAsState(
        targetValue = if (descending) 180f else 0f,
        animationSpec = tween(durationMillis = 200),
        label = "sortDirectionArrow",
    )
    com.music.bitchord.ui.components.IosMenuRow(
        label = label,
        icon = if (active) Icons.Rounded.Check else null,
        onClick = onClick,
        trailing = {
            Icon(
                Icons.Rounded.ArrowUpward,
                contentDescription = null,
                tint = if (active) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f),
                modifier = Modifier.rotate(arrowRotation),
            )
        },
    )
}

/**
 * A device folder's menu, off the same button: list or grid for its tabs, then
 * its sort orders — the Files app's arrangement, view first and order under it.
 */
@Composable
private fun FrostedFolderMenu(
    open: Boolean,
    backdrop: com.music.bitchord.ui.components.backdrop.Backdrop,
    sort: LocalMusicSort,
    viewType: LibraryViewType,
    onSort: (LocalMusicSort) -> Unit,
    onToggleViewType: () -> Unit,
    onRepairMetadata: () -> Unit,
    onDismiss: () -> Unit,
    /** The Downloads list: its menu is the sort and nothing else (the filter has its own, the rest is on its ⋯). */
    downloads: Boolean = false,
) {
    com.music.bitchord.ui.components.DropMenu(open = open, onDismiss = onDismiss, backdrop = backdrop) {
        if (!downloads) {
            val grid = viewType == LibraryViewType.GRID
            FrostedMenuRow(
                label = stringResource(if (grid) R.string.switch_to_list_view else R.string.switch_to_grid_view),
                checked = false,
                onClick = onToggleViewType,
                icon = if (grid) BitChordIcons.ListView else BitChordIcons.GridView,
            )
            FrostedMenuRow(
                label = stringResource(R.string.metadata_repair),
                checked = false,
                onClick = onRepairMetadata,
                icon = SfIcons.Upgrade,
            )
            com.music.bitchord.ui.components.IosMenuSeparator()
        } else {
            FrostedMenuHeader(stringResource(R.string.sort_section))
        }
        // Each kind of order is one row with its direction arrow: up ascending (A to Z, oldest first), down
        // descending. A row not in use starts at A to Z or newest first; tapping the one in use flips it.
        FrostedDirectionRow(
            label = stringResource(R.string.sort_title_toggle),
            active = sort == LocalMusicSort.TITLE_ASC || sort == LocalMusicSort.TITLE_DESC,
            descending = sort == LocalMusicSort.TITLE_DESC,
            onClick = {
                onSort(if (sort == LocalMusicSort.TITLE_ASC) LocalMusicSort.TITLE_DESC else LocalMusicSort.TITLE_ASC)
            },
        )
        FrostedDirectionRow(
            label = stringResource(R.string.sort_date_added_toggle),
            active = sort == LocalMusicSort.DATE_ADDED || sort == LocalMusicSort.DATE_ADDED_OLDEST,
            descending = sort != LocalMusicSort.DATE_ADDED_OLDEST,
            onClick = {
                onSort(if (sort == LocalMusicSort.DATE_ADDED) LocalMusicSort.DATE_ADDED_OLDEST else LocalMusicSort.DATE_ADDED)
            },
        )
        FrostedDirectionRow(
            label = stringResource(R.string.sort_date_modified_toggle),
            active = sort == LocalMusicSort.DATE_MODIFIED || sort == LocalMusicSort.DATE_MODIFIED_OLDEST,
            descending = sort != LocalMusicSort.DATE_MODIFIED_OLDEST,
            onClick = {
                onSort(if (sort == LocalMusicSort.DATE_MODIFIED) LocalMusicSort.DATE_MODIFIED_OLDEST else LocalMusicSort.DATE_MODIFIED)
            },
        )
    }
}

/** The Downloads list's filter: a tick per kind of song, all on by default, and a way back to that once any is off. */
@Composable
private fun FrostedFilterMenu(
    open: Boolean,
    backdrop: com.music.bitchord.ui.components.backdrop.Backdrop,
    sources: Set<DownloadsSource>,
    onToggleSource: (DownloadsSource) -> Unit,
    onClear: () -> Unit,
    onDismiss: () -> Unit,
) {
    com.music.bitchord.ui.components.DropMenu(open = open, onDismiss = onDismiss, backdrop = backdrop) {
        FrostedMenuHeader(stringResource(R.string.filter_section))
        // The cached songs are not part of the Local mode, so there is nothing to filter them by.
        val profile by dev.auden.profile.Profiles.answersFlow.collectAsStateWithLifecycle()
        listOfNotNull(
            DownloadsSource.DOWNLOADED to R.string.filter_downloaded,
            (DownloadsSource.CACHED to R.string.filter_cached).takeIf { profile.usesSources },
            DownloadsSource.LOCAL to R.string.filter_local,
        ).forEach { (source, label) ->
            FrostedMenuRow(label = stringResource(label), checked = source in sources, onClick = { onToggleSource(source) })
        }
        if (sources != AppSettings.DEFAULT_DOWNLOADS_SOURCES) {
            com.music.bitchord.ui.components.IosMenuSeparator()
            FrostedMenuRow(label = stringResource(R.string.clear_filters), checked = false, onClick = onClear)
        }
    }
}

/** A small heading over a group of rows in a frosted menu. */
@Composable
private fun FrostedMenuHeader(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 2.dp),
    )
}

/** One option on a frosted menu: its label, and a tick or [icon] at the end. */
@Composable
private fun FrostedMenuRow(
    label: String,
    checked: Boolean,
    onClick: () -> Unit,
    icon: ImageVector? = null,
) {
    com.music.bitchord.ui.components.IosMenuRow(
        label = label,
        icon = if (checked) Icons.Rounded.Check else icon,
        onClick = onClick,
    )
}

@Composable
private fun SongSort.localizedLabel(): String = when (this) {
    SongSort.TRACK_NUMBER -> stringResource(R.string.sort_track_number)
    SongSort.DEFAULT -> stringResource(R.string.sort_default)
    SongSort.TITLE_ASC -> stringResource(R.string.sort_title_ascending)
    SongSort.TITLE_DESC -> stringResource(R.string.sort_title_descending)
    SongSort.DATE_ADDED_ASC -> stringResource(R.string.sort_date_added_oldest)
    SongSort.DATE_ADDED_DESC -> stringResource(R.string.sort_date_added)
}

/**
 * Whether this page id is one of the device folders — `local:downloads`,
 * `local:all` and the rest, the pages with Songs / Artists / Albums tabs.
 *
 * Asked rather than `startsWith("local:")` because that prefix covers unlike
 * pages: a folder, one downloaded playlist, and an album or artist grouped out
 * of a folder — the last two plain track listings that want the same chrome
 * every other release page gets. See [Downloads.PLAYLIST_PREFIX] and
 * [LocalGroups.PREFIX] for why they share a namespace at all.
 */
/** Whether this page is the device folder [folder], opened from its row. */
private fun AppDestination.isPushedFolder(folder: String?): Boolean =
    folder != null && (this as? AppDestination.Release)?.browseId == folder

private fun String?.isDeviceFolder(): Boolean =
    this != null && startsWith("local:") &&
        !startsWith(Downloads.PLAYLIST_PREFIX) && !startsWith(LocalGroups.PREFIX) &&
        !startsWith(OfflinePlaylists.PREFIX) &&
        // A list made each day is a list, not a folder to sort into songs, artists and albums.
        !startsWith(dev.auden.home.GeneratedMixes.PAGE_PREFIX)

/**
 * Whether [videoId] is the track playing, and is known to be playing YouTube's
 * own copy — which decides whether the player menu leads with "Revert to
 * original" or with "Upgrade quality".
 *
 * See [QualityUpgrade.isKnownToBePlayingYouTubesOwn] for why "known" is doing
 * real work here: an unresolved track playing off the disk cache is judged by
 * the origin its cache entry was tagged with, and keeps the revert on offer
 * only when the entry has none.
 */
private fun playingYouTubesOwn(videoId: String, controller: MediaController?): Boolean {
    val item = controller?.currentMediaItem?.takeIf { it.mediaId == videoId } ?: return false
    val uri = item.localConfiguration?.uri
    return QualityUpgrade.isKnownToBePlayingYouTubesOwn(
        videoId,
        uri?.let(QualityUpgrade::cacheTag),
        uri?.let(AudioCache::originOf),
    )
}

/** `M:SS`/`H:MM:SS`, the same shape [String?.durationMillis] parses back. */
private fun formatDurationText(ms: Long): String {
    val totalSeconds = ms / 1000
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return "%d:%02d".format(Locale.ROOT, minutes, seconds)
}

/**
 * How far short of the end a seek is allowed to land.
 *
 * Seeking to the final millisecond is indistinguishable from the track running
 * out, so it starts the next song — which is not what anyone dragging to the end
 * of the bar, or tapping the last line of a lyric, is asking for. A second back
 * from the end plays the outro instead.
 */
private const val SEEK_END_GUARD_MS = 1_000L

/**
 * How far a detail page scrolls before its title moves up into the bar.
 *
 * Roughly the height of the sleeve and the credit stacked above the Play pair,
 * so the two titles hand over as the header one leaves rather than sitting on
 * screen together. The bar cross-fades over 220ms, which absorbs the difference
 * between that estimate and a particular page's real header.
 */
private val DETAIL_TITLE_DROP = 320.dp

/**
 * [content] in a recompose scope of its own, so state read inside it
 * recomposes it alone rather than everything it is written in.
 */
/** How much smaller the expanded bar is the moment before it folds. */
private const val NAV_SHRINK = 0.06f

/** Whether a route is one of the settings screens: Settings and the pages opened from it. */
private fun AppRoute?.isSettingsRoute(): Boolean =
    this == AppRoute.Settings || this is AppRoute.SettingsSection || this is AppRoute.PlayerEditor || this == AppRoute.AccountScrobbling || this is AppRoute.Integration || this == AppRoute.YtMusicSync ||
        this == AppRoute.Sources || this == AppRoute.ListenTogether || this == AppRoute.WearOs ||
        this == AppRoute.Equalizer || this == AppRoute.EqualizerPresets || this == AppRoute.Discord || this == AppRoute.Transfer ||
        this.isDriveRoute()

/** The pages of the Library's sections — a shelf in full, the downloads, the history — and the device's folders. */
private fun AppRoute?.isLibrarySectionRoute(): Boolean =
    this is AppRoute.LibraryShowAll || this is AppRoute.LibraryOther || this == AppRoute.Downloads ||
        this == AppRoute.History

private fun AppDestination.isLibrarySection(): Boolean = (this as? AppDestination.Route)?.entry?.route.isLibrarySectionRoute()

/** Pages that are stacked on the one they were opened from: the settings, and the Library's sections. */
private fun AppDestination.isSettingsPage(): Boolean {
    val route = (this as? AppDestination.Route)?.entry?.route
    return route.isSettingsRoute() || route.isLibrarySectionRoute()
}

/** The flight between a list's card and its page, if this step is one. */
private fun planCoverFlight(from: AppDestination, to: AppDestination) = com.music.bitchord.ui.components.CoverTravel.plan(
    from.key, (from as? AppDestination.Release)?.browseId,
    to.key, (to as? AppDestination.Release)?.browseId,
    AppSettings.reduceAnimation.value,
)

/** The page on show, for the log: what kind it is, never which. */
private fun screenName(player: Boolean, route: AppRoute?, page: BrowseType?, tab: Int): String = when {
    player -> "player"
    route != null -> route.toString().substringBefore('(')
    page != null -> page.name.lowercase()
    else -> "tab $tab"
}

/** Nothing moves by itself in a flight; the page on top is the one travelling. */
private fun coverFlightTransform(move: com.music.bitchord.ui.components.CoverMove?) =
    (EnterTransition.None togetherWith ExitTransition.None).apply {
        targetContentZIndex = if (move == com.music.bitchord.ui.components.CoverMove.OPEN) {
            com.music.bitchord.ui.navigation.pushZ()
        } else {
            com.music.bitchord.ui.navigation.backZ()
        }
    }

/** Where a destination stands in the back stack: a tab or a release is under every route, which stand in the order opened. */
private fun AppDestination.stackOrder(): Long = when (this) {
    is AppDestination.Route -> entry.id
    is AppDestination.Release -> -1L
    else -> -2L
}

/** The grouped grey a settings page stands on in the light theme, and the account sheet's. */
private val GroupedLightPage = Color(0xFFF2F2F7)

/**
 * The scroll edge at the top of the page: the blur, or the flat fade where there is none. Held off while [header], the
 * list whose first item is the page's heading, is at rest; always there without one. A function of its own because
 * [BitChordApp] is at the size the class file format allows a method.
 */
@Composable
private fun TopScrollEdge(
    header: LazyListState?,
    overArtwork: Boolean,
    /** The page's title is pinned in the bar, and what scrolls under it has to be gone behind it. */
    heading: Boolean,
    glow: com.music.bitchord.ui.replay.ReplayTopEdge?,
    hazeState: HazeState,
    blurred: Boolean,
    pageColor: Color,
    modifier: Modifier,
) {
    val fadeStart = if (overArtwork) TOP_FADE_START else 0f
    val fadeRamp = if (overArtwork) TOP_FADE_RAMP else 1f
    val fade by remember(header, fadeStart, fadeRamp) {
        derivedStateOf {
            val list = header ?: return@derivedStateOf 1f
            if (list.firstVisibleItemIndex > 0) return@derivedStateOf 1f
            val height = list.layoutInfo.visibleItemsInfo
                .firstOrNull { it.index == 0 }?.size?.toFloat()
                ?: return@derivedStateOf 0f
            ((list.firstVisibleItemScrollOffset - height * fadeStart) / (height * fadeRamp)).coerceIn(0f, 1f)
        }
    }
    if (blurred) {
        val shows by remember(header, fadeStart, fadeRamp) { derivedStateOf { fade > 0f } }
        TopFadeBlur(
            hazeState = hazeState,
            pageColor = { glow?.color?.invoke() ?: pageColor },
            live = glow != null && shows,
            backdrop = LocalAppBackdrop.current,
            heading = heading,
            modifier = modifier.graphicsLayer { alpha = fade },
        )
    } else {
        BottomFadeScrim(
            pageColor = pageColor,
            solid = if (heading) topBarHeight() - TopBarContentHeight / 4 else 0.dp,
            modifier = modifier
                .rotate(180f)
                // A flat colour would paint over the glow, so there it waits for the glow to leave.
                .graphicsLayer { alpha = fade * (glow?.left?.invoke() ?: 1f) },
        )
    }
}

/** The alerts asked for from the player: in its own window while it is raised, over the page otherwise. */
@Composable
private fun PlayerAlerts(
    hazeState: HazeState,
    lyricsProviderMenu: LyricsProviderMenuState,
    song: Song?,
    lyricsSource: com.music.bitchord.data.lyrics.LyricsSource?,
    viewModel: MainViewModel,
) {
    val providerStates by viewModel.lyricsProviderStates.collectAsStateWithLifecycle()
    com.music.bitchord.ui.components.SongInfoAlert(hazeState)
    com.music.bitchord.ui.components.LyricsProviderAlert(
        hazeState = hazeState,
        state = lyricsProviderMenu,
        songTitle = song?.title.orEmpty(),
        songKey = song?.videoId,
        currentSource = lyricsSource,
        states = providerStates,
        onSelect = viewModel::selectLyricsProvider,
    )
}

/**
 * The alerts that answer something done as well in the player as in a page: Automix's engine, which is not in the APK and is
 * offered wherever Automix is switched on (see AutomixEngine), and an addon a download went ahead without. Whichever of the
 * two is on top draws them, the player's sheet being a window of its own.
 */
@Composable
private fun SharedAlerts(hazeState: HazeState, addonLeftOut: Pair<String, SourceRegistry.DownloadExclusion>?, onAddonSeen: () -> Unit) {
    val automixOffer by com.music.bitchord.playback.smart.AutomixEngine.offering.collectAsStateWithLifecycle()
    if (automixOffer) {
        com.music.bitchord.ui.components.AutomixEngineAlert(
            hazeState = hazeState,
            onDismiss = com.music.bitchord.playback.smart.AutomixEngine::dismissOffer,
        )
    }
    addonLeftOut?.let { (addon, why) ->
        InfoAlert(
            hazeState = hazeState,
            title = stringResource(R.string.download_addon_left_out_title, addon),
            description = when (why) {
                SourceRegistry.DownloadExclusion.DOWNLOADS_NOT_ALLOWED ->
                    stringResource(R.string.download_addon_not_allowed, addon)
                SourceRegistry.DownloadExclusion.NEEDS_LOSSLESS_OUTPUT ->
                    stringResource(R.string.download_addon_needs_lossless_output, addon)
            },
            onDismiss = onAddonSeen,
        )
    }
}

@Composable
private fun Isolated(content: @Composable () -> Unit) = content()

/** What kind of playlist the edit sheet is open on: it decides which of the editor's cards are drawn. */
private enum class EditingKind { DEVICE, ACCOUNT, OFFLINE }

private class EditingList(val browseId: String, val title: String, val kind: EditingKind, val playlist: UserPlaylist?)

/** Longer than the ⋯ menu's exit, so its panel keeps its frost on the way out. */
private const val SNAPSHOT_RELEASE_DELAY_MS = 900L

/**
 * The player sheet's shape: square, as [RectangleShape] was, but reaching a
 * whole sheet's height above the sheet's top edge.
 *
 * The sheet's Surface clips its content to this shape, and on the way down to
 * the mini player the artwork travels ahead of the sheet carrying it — up
 * above the sheet's top edge, where a plain rectangle cut it off mid-air,
 * leaving only its lower part to arrive in the bar. Nothing else is drawn
 * outside the sheet (its background is transparent and it casts no shadow),
 * so at rest this is the rectangle it replaces.
 */
private object PlayerSheetShape : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline =
        Outline.Rectangle(Rect(0f, -size.height, size.width, size.height))
}

/** Duration of the smooth scroll-to-top animation in milliseconds. */
private const val SCROLL_TO_TOP_DURATION_MS = 550

/** Number of items above which we treat a list as "far" and do a bounded jump near the top. */
private const val FAR_LIST_THRESHOLD = 15

/**
 * Smoothly scroll a LazyList back to the top with eased deceleration.
 *
 * For near lists (≤ FAR_LIST_THRESHOLD items above), animates the full estimated distance then
 * finishes at exactly index 0. For far lists, does a bounded jump near the top first, then
 * animates the remaining short distance — avoiding long-distance scroll inconsistencies.
 */
private suspend fun LazyListState.scrollToTopEased() {
    val firstIndex = this.firstVisibleItemIndex
    val scrollOffset = this.firstVisibleItemScrollOffset
    if (firstIndex == 0 && scrollOffset == 0) return // already at top

    val visibleItems = this.layoutInfo.visibleItemsInfo
    if (visibleItems.isEmpty()) return // empty list guard

    val avgHeight: Float = visibleItems.sumOf { it.size }.toFloat() / visibleItems.size
    val estimatedDistance: Float = avgHeight * firstIndex + scrollOffset

    if (firstIndex > FAR_LIST_THRESHOLD) {
        // Far list: jump to a bounded index near the top, then animate the remainder.
        val targetIndex = firstIndex - FAR_LIST_THRESHOLD.coerceAtMost(firstIndex)
        this.scrollToItem(targetIndex)
        kotlinx.coroutines.delay(16L) // layout settle after scrollToItem
        val remainingOffset: Float = this.firstVisibleItemScrollOffset.toFloat() +
            (visibleItems.getOrNull(0)?.size?.toFloat() ?: 0f)
        if (remainingOffset > 0) {
            this.animateScrollBy(
                value = -remainingOffset,
                animationSpec = tween(SCROLL_TO_TOP_DURATION_MS, easing = FastOutSlowInEasing),
            )
        }
    } else if (estimatedDistance > 0) {
        // Near distance: animate the full estimated distance.
        this.animateScrollBy(
            value = -estimatedDistance,
            animationSpec = tween(SCROLL_TO_TOP_DURATION_MS, easing = FastOutSlowInEasing),
        )
    }
    // Finish at exactly index 0 with a short settling scroll.
    if (this.firstVisibleItemIndex != 0 || this.firstVisibleItemScrollOffset != 0) {
        this.animateScrollToItem(0)
    }
}

/** The banner shown with no internet: its height under the status bar, and the corners the app takes while it is up. */
private val NO_INTERNET_BODY = 22.dp
private val NO_INTERNET_CORNER = 34.dp

/** How much of the app's own status bar room stays under the rounded edge, so its top bar does not touch it. */
private val NO_INTERNET_GAP = 12.dp

private const val TAB_HOME = 0
private const val TAB_EXPLORE = 1
private const val TAB_LIBRARY = 2
private const val TAB_SEARCH = 3

/** Where the DJ's button sits in the bar: the middle of five. */
private const val DJ_TAB_INDEX = 2

/** Auden doesn't carry BitChord's seasonal greetings. */
private const val AUDEN_FESTIVE_GREETINGS = false

/** The top corners of the player while a finger slides it as a sheet, and how far it takes to round them. */
private val PLAYER_SHEET_CORNER = 38.dp
private val PLAYER_SHEET_CORNER_RAMP = 48.dp

/**
 * The card the mini player becomes, in the pixels of the player it is cut out of, from [bar] (the mini player) to the
 * whole of [width] down to [bottom] (the screen's bottom). Its top is the player's own, which already rides from the one
 * to the other; its sides are [sides] of the way out, and its bottom [floor] of the way down (see [morphFloor]).
 */
internal fun morphCard(bar: Rect, width: Float, bottom: Float, sides: Float, floor: Float): Rect {
    val k = sides.coerceIn(0f, 1f)
    return Rect(
        bar.left * (1f - k),
        0f,
        bar.right + (width - bar.right) * k,
        bar.bottom + (bottom - bar.bottom) * floor.coerceIn(0f, 1f),
    )
}

/**
 * How far down the card's bottom is, [t] into the morph: as far as everything else. [released] by a finger, though, the
 * player is a sheet standing on the screen's bottom, and stays on it until the artwork, at [art], has all but landed.
 */
internal fun morphFloor(t: Float, art: Float, released: Boolean): Float =
    if (released) (art / MORPH_FLOOR_LIFT).coerceIn(0f, 1f) else t

private const val MORPH_FLOOR_LIFT = 0.075f

/** The card's corner: the pill's half height, opening to a sheet's corner, squaring off as it fills the screen. */
internal fun morphCorner(barHeight: Float, sheetCorner: Float, t: Float): Float {
    val k = t.coerceIn(0f, 1f)
    return when {
        k > 0.92f -> sheetCorner * (1f - (k - 0.92f) / 0.08f)
        else -> barHeight / 2f + (sheetCorner - barHeight / 2f) * (k / MORPH_CORNER_SPAN).coerceAtMost(1f)
    }
}

private const val MORPH_CORNER_SPAN = 0.7f

/** How dark the page is with the player's top at [top], the mini player's being at [barTop]. */
private fun pageDim(top: Float, barTop: Float): Float {
    val up = (1f - top / barTop.coerceAtLeast(1f)).coerceIn(0f, 1f)
    return 0.5f * Math.pow(up.toDouble(), 1.6).toFloat()
}

/**
 * "Liked Music" as a row of its own for a signed-in Library whose playlists shelf does not list it, or null when it is
 * listed already or nobody is signed in. Kept out of [BitChordApp], whose body is at the JVM's method-size limit.
 */
private fun likedMusicShelfItem(signedIn: Boolean, libraryState: UiState<*>, title: String): ShelfItem? {
    if (!signedIn) return null
    val page = (libraryState as? UiState.Success<*>)?.data as? com.music.bitchord.data.model.LibraryPage ?: return null
    val shelf = page.shelves.firstOrNull { it.title == com.music.bitchord.data.YtMusicRepository.PLAYLISTS_SHELF }
    val listed = shelf?.items?.any { it.browseId == com.music.bitchord.data.YtMusicRepository.LIKED_MUSIC } == true
    if (listed) return null
    return ShelfItem(
        title = title,
        subtitle = "",
        thumbnailUrl = page.likedSongs.firstOrNull()?.thumbnailUrl,
        videoId = null,
        browseId = com.music.bitchord.data.YtMusicRepository.LIKED_MUSIC,
        addedAt = dev.auden.library.LibraryOrder.ALWAYS_FIRST,
    )
}

/** The festival greeting, shown once. */
@Composable
private fun DiwaliGreeting(visible: Boolean, onDismiss: () -> Unit) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(400)),
        exit = fadeOut(tween(300)),
    ) {
        val dismissDiwali = {
            onDismiss()
            AppSettings.setDiwaliGreetingShown()
        }
        BackHandler(onBack = dismissDiwali)
        DiwaliGreetingScreen(onDismiss = dismissDiwali)
    }
}

/**
 * Update available (once per launch; held until the welcome and Diwali greeting are done). A page, not an alert: the
 * download button stays at its foot, and the download itself runs on the process's own scope, so closing the page keeps
 * it going and reopening it shows where it got to.
 */
@Composable
private fun UpdateAvailablePage(visible: Boolean, update: AppUpdateChecker.UpdateInfo?, onBack: () -> Unit) {
    val context = LocalContext.current
    // Kept so the page can fade out after the update is withdrawn (betas turned off on it).
    var shown by remember { mutableStateOf(update) }
    if (update != null) shown = update
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(260)) + slideInVertically(tween(320)) { it / 12 },
        exit = fadeOut(tween(200)),
    ) {
        shown?.let { update ->
            UpdateScreen(
                version = update.version,
                notes = update.notes,
                onBack = onBack,
                actions = UpdateActions(
                    onDownload = {
                        if (update.apkUrl != null) {
                            AppUpdateChecker.resetDownload()
                            AppUpdateChecker.startDownload(context)
                        } else {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(update.releaseUrl)))
                        }
                    },
                    onCancel = { AppUpdateChecker.cancelDownload() },
                    onInstall = {
                        val ready = AppUpdateChecker.download.value as? AppUpdateChecker.DownloadState.Ready
                        ready?.let { AppUpdateChecker.installApk(context, it.file) }
                    },
                ),
            )
        }
    }
}

/** What's new in this update, stacked over what it was opened from — the account sheet — as a screen is: in from the right, out to it. */
@OptIn(ExperimentalTransitionApi::class)
@Composable
private fun WhatsNewPage(state: SeekableTransitionState<Boolean>, onBack: () -> Unit, onUpdateFound: () -> Unit) {
    rememberTransition(state, label = "whatsNew").AnimatedVisibility(
        visible = { it },
        enter = slideInHorizontally(StackPushSpec) { it },
        // Its own to make: see [draggedOff].
        exit = ExitTransition.None,
    ) {
        val whatsNewContext = LocalContext.current
        UpdateScreen(
            version = BuildConfig.VERSION_NAME,
            notes = remember(whatsNewContext) { com.music.bitchord.data.ReleaseNotes.forInstalledVersion(whatsNewContext) },
            onBack = onBack,
            onUpdateFound = onUpdateFound,
            modifier = draggedOff(MaterialTheme.colorScheme.background, slides = true),
        )
    }
}

/** The Google sign-in browser and the button that takes the session from the page as it now stands. */
@Composable
private fun WebSignInSheet(
    mode: WebSessionMode,
    initialCookie: String?,
    onDismiss: () -> Unit,
    onSession: (CapturedSession, (Boolean) -> Unit) -> Unit,
    /** The session was taken, and the sheet has closed. */
    onAccepted: () -> Unit,
) {
    // Raised by "Use this profile", read by the browser as "take the
    // session from the page as it now stands". A counter rather than a
    // flag so a second tap, after a failed first one, is still a new
    // request rather than a value that was already true.
    var captureRequest by remember(mode) { mutableIntStateOf(0) }
    var captureFailed by remember(mode) { mutableStateOf(false) }
    var pageReady by remember(mode) { mutableStateOf(false) }
    var confirmingProfile by remember(mode) { mutableStateOf(false) }
    FullSheet(
        onDismiss = onDismiss,
        title = stringResource(if (pageReady || mode == WebSessionMode.SWITCH_CHANNEL) R.string.choose_profile else R.string.sign_in_youtube_music),
        done = if (pageReady) {
            SheetAction(
                label = stringResource(if (confirmingProfile) R.string.checking else R.string.use_this_profile),
                icon = null,
                enabled = !confirmingProfile,
                closes = false,
            ) {
                captureFailed = false
                confirmingProfile = true
                captureRequest++
            }
        } else {
            null
        },
        web = true,
    ) {
        val accept = animatedExit(onAccepted)
        if (pageReady) {
            Text(
                text = stringResource(if (captureFailed) R.string.profile_unavailable else R.string.switch_profile_hint),
                modifier = Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, bottom = 10.dp),
                style = MaterialTheme.typography.bodySmall,
                color = if (captureFailed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
        YtMusicLoginScreen(
            mode = mode,
            initialCookie = initialCookie,
            modifier = Modifier.weight(1f),
            captureRequest = captureRequest,
            onPageReady = { pageReady = it },
            onCaptureUnavailable = {
                confirmingProfile = false
                captureFailed = true
            },
            onCaptured = { session ->
                onSession(session) { accepted ->
                    confirmingProfile = false
                    if (accepted) accept() else captureFailed = true
                }
            },
        )
    }
}

/**
 * The top bar's update button. It is its own composable so that the download's
 * progress ticks only recompose this icon and not the whole screen: the state
 * is read here rather than in [BitChordApp].
 *
 * While the APK downloads, the arrow becomes a ring that fills with the percent
 * done.
 */
@Composable
private fun UpdateAvailableAction(version: String, onClick: () -> Unit) {
    val download by AppUpdateChecker.download.collectAsStateWithLifecycle()
    val downloading = download as? AppUpdateChecker.DownloadState.Downloading
    IconButton(onClick = onClick) {
        if (downloading != null) {
            val percent = (downloading.fraction * 100).toInt()
            Box(contentAlignment = Alignment.Center) {
                CircularProgressIndicator(
                    progress = { downloading.fraction },
                    modifier = Modifier.size(26.dp),
                    strokeWidth = 2.5.dp,
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.2f),
                )
                Text(
                    text = "$percent",
                    fontSize = 9.sp,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        } else {
            Icon(
                // A solid disc with a fat arrow cut out of it: filled and round
                // enough to sit with the bar's other controls.
                UpdateIcon.Filled,
                contentDescription = stringResource(R.string.update_available, version),
                tint = MaterialTheme.colorScheme.primary,
            )
        }
    }
}
