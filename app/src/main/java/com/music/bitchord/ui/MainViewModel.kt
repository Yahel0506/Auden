package com.music.bitchord.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.music.bitchord.R
import com.music.bitchord.auth.AuthStore
import com.music.bitchord.auth.SignedIn
import com.music.bitchord.auth.GoogleAccountSession
import com.music.bitchord.auth.YouTubeProfile
import com.music.bitchord.auth.profileId
import com.music.bitchord.auth.sessionId
import com.music.bitchord.auth.adjacentProfile
import com.music.bitchord.data.AppUpdateChecker
import com.music.bitchord.data.LocalMediaRepository
import com.music.bitchord.data.LikeState
import com.music.bitchord.data.YtMusicRepository
import com.music.bitchord.data.model.DJ_CLIP_PREFIX
import com.music.bitchord.data.TopPicks
import com.music.bitchord.data.AppleArtistPhotos
import com.music.bitchord.data.model.ArtistRef
import com.music.bitchord.data.model.TopPick
import com.music.bitchord.data.stats.ListeningStats
import com.music.bitchord.data.stats.ReplayPeriod
import dev.auden.home.GeneratedMixes
import android.util.Log
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.first
import kotlin.coroutines.cancellation.CancellationException
import com.music.bitchord.data.model.SPOTIFY_MISSING_PREFIX
import com.music.bitchord.data.model.SPOTIFY_PENDING_PREFIX
import com.music.bitchord.data.spotify.SPOTIFY_PAGE_PREFIX
import com.music.bitchord.data.spotify.SpotifyImporter
import com.music.bitchord.data.spotify.SpotifyLibrary
import com.music.bitchord.data.spotify.SpotifyTrack
import com.music.bitchord.data.lyrics.EmbeddedLyrics
import com.music.bitchord.data.lyrics.LyricLine
import com.music.bitchord.data.lyrics.LyricsArtifactFormat
import com.music.bitchord.data.lyrics.LyricsRepository
import com.music.bitchord.data.lyrics.LyricsSource
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.data.settings.DownloadsSource
import com.music.bitchord.ui.navigation.AppNavigator
import com.music.bitchord.data.innertube.Innertube
import com.music.bitchord.data.innertube.StreamResolver
import com.music.bitchord.auth.CapturedSession
import com.music.bitchord.auth.WebSessionMode
import com.music.bitchord.data.model.Account
import com.music.bitchord.data.model.AccountChannel
import com.music.bitchord.data.model.BrowseType
import com.music.bitchord.data.model.DetailPage
import com.music.bitchord.data.model.HomeShelf
import com.music.bitchord.data.model.withoutRepeatsOf
import com.music.bitchord.data.model.LibraryPage
import com.music.bitchord.data.model.LibraryState
import com.music.bitchord.data.model.LikeStatus
import com.music.bitchord.data.model.MoodGenre
import com.music.bitchord.data.model.MoodGenreSection
import com.music.bitchord.data.model.PlaylistPrivacy
import com.music.bitchord.data.model.SearchFilter
import com.music.bitchord.data.model.SearchResult
import com.music.bitchord.data.model.ShelfItem
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.SongMenu
import com.music.bitchord.data.model.SubscriptionState
import com.music.bitchord.data.model.UiState
import com.music.bitchord.data.model.UserPlaylist
import com.music.bitchord.data.model.SearchHistoryEntity
import com.music.bitchord.data.model.EntityType
import com.music.bitchord.data.settings.SearchHistory
import com.music.bitchord.download.Downloads
import com.music.bitchord.download.LyricsSidecarStore
import android.net.Uri
import android.util.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import com.music.bitchord.data.sources.AddonSource
import com.music.bitchord.data.sources.SourceKind
import com.music.bitchord.data.sources.SourceRegistry
import com.music.bitchord.data.sources.SourceResolver
import com.music.bitchord.data.sources.TrackMatcher
import com.music.bitchord.playback.AudioCache
import com.music.bitchord.playback.BoundedContextRequests
import com.music.bitchord.playback.DirectSourceGate
import com.music.bitchord.playback.contextEntryKey
import com.music.bitchord.playback.StreamChoice
import com.music.bitchord.ui.screens.CACHE_FOLDER_BROWSE_ID
import com.music.bitchord.data.LocalGroup
import com.music.bitchord.data.LocalArtistShelves
import com.music.bitchord.data.LocalGroups
import com.music.bitchord.data.OfflinePlaylists
import com.music.bitchord.data.matchesSearch
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

/** What the Search tab searches: YouTube Music, or the Local Music folder on this device. */
enum class SearchSource { YOUTUBE, LIBRARY, ADDONS }

class MainViewModel(app: Application) : AndroidViewModel(app) {

    private val authStore = AuthStore(app)

    // Process-wide, so the playback service offers Like on the same tracks.
    private val _signedIn = SignedIn.state(app)
    val signedIn: StateFlow<Boolean> = _signedIn.asStateFlow()

    private val _home = MutableStateFlow<UiState<List<HomeShelf>>>(UiState.Loading)
    val home: StateFlow<UiState<List<HomeShelf>>> = _home.asStateFlow()

    /**
     * What was played lately, every song in the order it was played, newest first: Home's first shelf, and tapping
     * a song plays the shelf on from it.
     */
    private val _homeRecents = MutableStateFlow<HomeShelf?>(null)

    /** Home's shelves built from the device: listening history, library and playlists. */
    private val _localHomeShelves = MutableStateFlow<List<dev.auden.home.LocalShelf>>(emptyList())

    /** The titles of the shelves above, so a tap on one of their songs plays the shelf. */
    val localShelfTitles: StateFlow<Set<String>> = combine(_localHomeShelves, _homeRecents) { shelves, recents ->
        shelves.map { it.title }.toSet() + listOfNotNull(recents?.title)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptySet())

    /**
     * What Home shows: YouTube Music's feed and the local shelves merged by
     * [dev.auden.home.HomeComposer]. With nothing local to add — or offline with nothing local —
     * it is the feed's own state, untouched, so a loading or failed feed still reads as one.
     */
    /** Recommendations drawn from the app's own listening, for a listener with no account. */
    private val _tasteShelves = MutableStateFlow<List<HomeShelf>>(emptyList())
    private var tasteJob: Job? = null

    /**
     * Builds [_tasteShelves]: recommendations seeded by what the listener has played here (radio and artist cards
     * asked of the catalogue as nobody), whether or not an account is connected — Home is built from the device's
     * own listening, never from an account's feed.
     */
    private fun loadTasteShelves() {
        tasteJob?.cancel()
        // These are the catalogue's songs: none without source music on Home.
        if (!dev.auden.profile.Profiles.answers.homeUsesSources) {
            _tasteShelves.value = emptyList()
            return
        }
        tasteJob = viewModelScope.launch {
            // How much has been heard decides how much of Home is the generic feed: read before the shelves are built.
            runCatching { _listeningDepth.value = ListeningStats.heardTracks().size }
            val shelves = runCatching { dev.auden.home.TasteShelves.build(getApplication()) }.getOrNull().orEmpty()
            _tasteShelves.value = shelves
            // Without the catalogue's feed there is nothing else to wait for: Home is what was just built.
            if (!remoteFeedEnabled && _home.value !is UiState.Success) _home.value = UiState.Success(emptyList())
        }
    }

    /**
     * Whether Home reads YouTube Music's own feed ([home]) and its new releases and explore pages. Asked as nobody,
     * they are the catalogue's generic charts and whatever is pushed at everyone, so they are only the start of Home:
     * how much of them shows follows how little the app has heard of the listener ([genericFeedShare]), and the taste
     * and local shelves and the lists of Top Picks take over as the listening grows.
     */
    @Volatile
    var remoteFeedEnabled = true

    /** False until the shelves built from the device have been read once, so an empty first frame is not "nothing yet". */
    private val _localHomeLoaded = MutableStateFlow(false)

    /**
     * How much the app has heard of the listener, in songs played: what decides how much of Home is YouTube Music's own
     * generic feed (all of it for a new listener, none of it once the listening has grown to be theirs).
     */
    private val _listeningDepth = MutableStateFlow(0)

    private class HomeInputs(val feed: UiState<List<HomeShelf>>, val taste: List<HomeShelf>, val loaded: Boolean, val recents: HomeShelf?, val depth: Int)

    val homeComposed: StateFlow<UiState<List<HomeShelf>>> = combine(
        combine(_home, _tasteShelves, _localHomeLoaded, _homeRecents, _listeningDepth) { feed, taste, loaded, recents, depth -> HomeInputs(feed, taste, loaded, recents, depth) },
        _localHomeShelves,
        AppSettings.homeLocalShelves,
        dev.auden.profile.Profiles.answersFlow,
        AppSettings.meteredConnection,
    ) { inputs, local, kinds, profile, metered ->
        val remote = inputs.feed
        if (!inputs.loaded && remote is UiState.Loading) return@combine UiState.Loading
        val settings = dev.auden.home.HomeSettings(
            enabled = kinds.mapNotNull { runCatching { dev.auden.home.LocalShelfKind.valueOf(it) }.getOrNull() }.toSet(),
            localWeight = profile.homeLocalWeight,
        )
        // YouTube Music's feed, with the shelves the listener's own plays seeded after its first shelf.
        // The generic feed gives way as the listener's own listening grows: all of it at first, none once it is theirs.
        val whole = (remote as? UiState.Success)?.data.orEmpty()
        val feed = whole.take(kotlin.math.ceil(whole.size * genericFeedShare(inputs.depth)).toInt())
        val feedAndTaste = if (inputs.taste.isEmpty()) feed else feed.take(1) + inputs.taste + feed.drop(1)
        val composed = dev.auden.home.HomeComposer.compose(
            remote = feedAndTaste,
            local = local,
            settings = settings,
            // No active network reads as null here; see AppSettings.meteredConnection.
            online = metered != null && profile.homeUsesSources,
        )
        // What was played lately leads, as it was played; then the feed and the device's own shelves.
        val all = listOfNotNull(inputs.recents) + composed
        when {
            all.isNotEmpty() -> UiState.Success(all)
            remote is UiState.Error -> remote
            remote is UiState.Loading -> UiState.Loading
            // Nothing to show is a state of its own: Home says so and points at Transfer your music.
            else -> UiState.Success(emptyList())
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, UiState.Loading)

    /** Rebuilds the local shelves; cheap, and run whenever Home comes into view. */
    fun refreshLocalHome() {
        viewModelScope.launch {
            runCatching { dev.auden.home.HomeLocal.load(getApplication()) }
                .onSuccess { _localHomeShelves.value = it }
            _homeRecents.value = runCatching { recentlyPlayedShelf() }.getOrNull()
            _localHomeLoaded.value = true
            // The taste shelves wait for the first look at the device's own listening.
            if (_tasteShelves.value.isEmpty() && tasteJob?.isActive != true) loadTasteShelves()
        }
    }

    /** The songs played lately, newest first — each once, in the order of its last play. */
    private suspend fun recentlyPlayedShelf(): HomeShelf? {
        val played = ListeningStats.heardTracks()
            .filter { it.title.isNotBlank() && it.last > 0L }
            .sortedByDescending { it.last }
            .take(RECENTS_LIMIT)
        if (played.isEmpty()) return null
        return HomeShelf(
            title = text(R.string.home_recents_title),
            // Drawn as Trending is: columns of song rows, swiped through.
            layout = com.music.bitchord.data.model.ShelfLayout.LIST,
            items = played.map { e ->
                ShelfItem(
                    title = e.title,
                    subtitle = e.artist,
                    thumbnailUrl = e.art,
                    videoId = e.id,
                    browseId = null,
                    localUri = e.id.takeIf { it.startsWith("content://") || it.startsWith("file://") },
                )
            },
        )
    }

    /**
     * Token for the next page of Home shelves; null once there's nothing
     * more. Declared here rather than by [loadMoreHome] because [init] calls
     * [loadHome] synchronously up to its first suspension point — a property
     * declared after [init] would still be null when that runs.
     */
    private var homeContinuation: String? = null

    /** Titles already on screen, so a later page can't repeat a shelf. */
    private val homeSeenTitles = mutableSetOf<String>()

    private val _homeLoadingMore = MutableStateFlow(false)

    /**
     * Requests still filling out the first Play page. The core feed and each
     * supplement browse run in parallel and publish as they land, so the list
     * goes Success while several shelves are still on the wire — counted here
     * so the feed can say more is coming instead of just ending mid-load.
     */
    private val _homePendingShelves = MutableStateFlow(0)

    /** True whenever shelves are still due at the end of the feed, from either source. */
    val homeLoadingMore: StateFlow<Boolean> =
        combine(_homeLoadingMore, _homePendingShelves) { paging, pending -> paging || pending > 0 }
            .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    private val _homeRecentlyPlayedLoading = MutableStateFlow(false)
    val homeRecentlyPlayedLoading: StateFlow<Boolean> = _homeRecentlyPlayedLoading.asStateFlow()
    private val homeLoadGeneration = AtomicLong(0L)

    /**
     * Home's "Top Picks for You" row: null until built, empty if there was
     * nothing to build it from. Declared ahead of [init] for the same reason
     * as [homeContinuation] — [loadHome] reaches it synchronously.
     */
    private val _topPicks = MutableStateFlow<List<TopPick>?>(null)
    val topPicks: StateFlow<List<TopPick>?> = _topPicks.asStateFlow()
    private val _topPicksLoading = MutableStateFlow(false)
    val topPicksLoading: StateFlow<Boolean> = _topPicksLoading.asStateFlow()
    private var topPicksJob: Job? = null

    private val _explore = MutableStateFlow<UiState<List<MoodGenreSection>>>(UiState.Loading)
    val explore: StateFlow<UiState<List<MoodGenreSection>>> = _explore.asStateFlow()

    private val _selectedMoodGenre = MutableStateFlow<MoodGenre?>(null)
    val selectedMoodGenre: StateFlow<MoodGenre?> = _selectedMoodGenre.asStateFlow()

    private val _moodGenreShelves = MutableStateFlow<UiState<List<HomeShelf>>>(UiState.Loading)
    val moodGenreShelves: StateFlow<UiState<List<HomeShelf>>> = _moodGenreShelves.asStateFlow()

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    private val _results = MutableStateFlow<UiState<List<SearchResult>>?>(null)
    val results: StateFlow<UiState<List<SearchResult>>?> = _results.asStateFlow()

    /** The mixed YouTube Music result page is the fast, useful default. */
    private val _filter = MutableStateFlow(SearchFilter.ALL)
    val filter: StateFlow<SearchFilter> = _filter.asStateFlow()

    private val _searchLoadingMore = MutableStateFlow(false)
    val searchLoadingMore: StateFlow<Boolean> = _searchLoadingMore.asStateFlow()

    /** Increments once per first-page request so the UI can reset its list. */
    private val _searchScrollReset = MutableStateFlow(0)
    val searchScrollReset: StateFlow<Int> = _searchScrollReset.asStateFlow()

    /** True while a committed search is in flight — gates suggestion/media callbacks. */
    private var searchSubmitted = false

    /**
     * What the search page offers while a query is being typed, led by the
     * query itself.
     *
     * Non-empty *is* the signal that the field is mid-edit, so the screen
     * needs no second flag: these rows are shown in place of the results
     * whenever there are any, and cleared the moment a search is actually run
     * — see [submitSearch], [searchFor].
     *
     * Element 0 is always the raw text as typed. It's put there by the
     * keystroke itself rather than taken from the response, so the row the
     * thumb is already heading for is correct before the network answers, and
     * stays correct if it never does — YouTube's list never contains the
     * half-typed text, only completions of it.
     */
    private val _suggestions = MutableStateFlow<List<String>>(emptyList())
    val suggestions: StateFlow<List<String>> = _suggestions.asStateFlow()

    /**
     * Live media results shown alongside typeahead suggestions. Populated by a
     * lightweight search that runs in parallel with text completions; the UI
     * renders these as playable track cards and browse items below the text
     * suggestion rows. Cleared when the user commits to a search or empties
     * the field.
     */
    private val _typeaheadResults = MutableStateFlow<List<SearchResult>>(emptyList())
    val typeaheadResults: StateFlow<List<SearchResult>> = _typeaheadResults.asStateFlow()

    /** Where the Search tab looks — see [setSearchSource]. */
    private val _searchSource = MutableStateFlow(SearchSource.YOUTUBE)
    val searchSource: StateFlow<SearchSource> = _searchSource.asStateFlow()

    /**
     * The Addons source's answer for the submitted query: every enabled addon
     * searched at once and their rows interleaved. Null until something has
     * been submitted. These songs carry source track keys, so a tap plays the
     * addon's own stream with no YouTube lookup in between.
     */
    private val _addonResults = MutableStateFlow<UiState<List<Song>>?>(null)
    val addonResults: StateFlow<UiState<List<Song>>?> = _addonResults.asStateFlow()
    private var addonSearchJob: Job? = null

    /** The words typed into the Addons search before, newest first. */
    val addonSearchHistory: StateFlow<List<String>> = SearchHistory.addonRecent

    fun removeAddonSearch(query: String) = SearchHistory.removeAddonQuery(query)

    fun clearAddonSearchHistory() = SearchHistory.clearAddonQueries()

    /** Every track in the Local Music folder, read when the Library source is picked. */
    private val _librarySongs = MutableStateFlow<UiState<List<Song>>>(UiState.Loading)

    /**
     * The Library source's answer for the current query: the Local Music
     * folder narrowed by the same match its own filter box uses, so the two
     * places never disagree about what is on the device. Null while the field
     * is empty — there is nothing asked yet.
     */
    val libraryResults: StateFlow<UiState<List<Song>>?> = combine(_librarySongs, _query) { state, query ->
        val term = query.trim()
        when {
            term.isEmpty() -> null
            state is UiState.Success -> UiState.Success(state.data.filter { it.matchesSearch(term) })
            else -> state
        }
    }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    // The search pipeline's own state. Declared here, above [init], because
    // that is where the collector is started from and a property declared
    // below it would still be null when it runs. See [startSearchPipeline].

    /**
     * Buffered so an emission is never lost to a collector that happens to be
     * mid-search, and [BufferOverflow.DROP_OLDEST] because when two arrive
     * together the later one is the one meant.
     */
    private val searchRequests = MutableSharedFlow<SearchRequest>(
        extraBufferCapacity = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )

    /**
     * The same arrangement as [searchRequests], for the typeahead — where the
     * drop policy earns its keep rather than just being safe: this one really
     * does take a keystroke each, and a fast typist's backlog should collapse
     * to the prefix they ended on instead of being worked through a letter at
     * a time.
     */
    private val suggestRequests = MutableSharedFlow<String>(
        extraBufferCapacity = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )

    private val newestRequestId = AtomicLong(0L)

    /**
     * Results of recent searches, so a query searched before is answered
     * without asking again. That covers the two ways a query is repeated most:
     * a filter tab, which re-runs the same text against a different tab and
     * then usually goes back, and a term tapped out of the recent searches.
     *
     * Its other half is [prefixMatch], which is what the typeahead makes worth
     * keeping: picking "coldplay yellow" off a list is normally preceded by
     * having searched "coldplay", and those results are close enough to leave
     * up for the moment the narrower one takes rather than blanking the page
     * to a spinner.
     */
    private data class SearchCacheEntry(
        val rows: List<SearchResult>,
        val continuation: String?,
    )

    private data class SearchSession(
        val key: String,
        val requestId: Long,
        val filter: SearchFilter,
        val continuation: String?,
    )

    private val searchCache = LruCache<String, SearchCacheEntry>(SEARCH_CACHE_ENTRIES)
    private var searchSession: SearchSession? = null

    /** Synced lyrics for whatever is playing; null while unknown or absent. */
    private val _lyrics = MutableStateFlow<List<LyricLine>?>(null)
    val lyrics: StateFlow<List<LyricLine>?> = _lyrics.asStateFlow()

    /** Which of the four databases [lyrics] came from, for the panel's credit. */
    private val _lyricsSource = MutableStateFlow<LyricsSource?>(null)
    val lyricsSource: StateFlow<LyricsSource?> = _lyricsSource.asStateFlow()

    /**
     * Whether the lookup for the current track has finished. [lyrics] alone
     * can't tell "still looking" apart from "looked, found nothing" — both
     * are null — and the player needs that distinction to show "Lyrics not
     * available" only once it actually means that.
     */
    private val _lyricsChecked = MutableStateFlow(false)
    val lyricsChecked: StateFlow<Boolean> = _lyricsChecked.asStateFlow()

    private var lyricsJob: Job? = null

    init {
        dev.auden.library.lyrics.CurrentLyrics.onDownload = ::downloadLyricsProvider
        dev.auden.library.lyrics.CurrentLyrics.onRemove = ::removeStoredLyrics
        dev.auden.library.lyrics.CurrentLyrics.onOwnFile = ::addOwnLyrics
        // The lyrics of the song on screen were changed from elsewhere (the options sheet): look again.
        viewModelScope.launch {
            dev.auden.library.lyrics.LyricsStore.changes.collect { key ->
                if (currentLyricsRequest?.videoId == key) {
                    refreshStoredProviders(key)
                    val chosen = dev.auden.library.lyrics.LyricsStore.active(getApplication(), key)
                    // The song's favourite is up: a change of its timing must not swap it for another stored variant.
                    val favorite = AppSettings.lyricsFavorites.value[key]
                    if (favorite != null && selectedLyricsSource == favorite &&
                        chosen != null && chosen.provider != favorite
                    ) {
                        return@collect
                    }
                    if (chosen != null) {
                        selectedLyricsSource = chosen.provider
                        showLyricsResult(chosen.result)
                    } else {
                        // The choice was cleared: go back to whatever would have been found.
                        lyricsFor = null
                    }
                }
            }
        }
    }
    private val manualLyricsJobs = mutableMapOf<LyricsSource, Job>()

    private val _lyricsProviderStates = MutableStateFlow(
        LyricsSource.entries.associateWith { LyricsProviderState.NOT_FETCHED },
    )
    val lyricsProviderStates: StateFlow<Map<LyricsSource, LyricsProviderState>> =
        _lyricsProviderStates.asStateFlow()

    /** Completed hits are retained for the playing track so choosing one is instant. */
    private val lyricsProviderResults = ConcurrentHashMap<LyricsSource, LyricsRepository.Result>()

    private data class LyricsRequest(
        val videoId: String,
        val title: String,
        val artist: String,
        val durationMs: Long,
        val album: String?,
    )

    private var currentLyricsRequest: LyricsRequest? = null
    private var lyricsGeneration = 0L
    private var selectedLyricsSource: LyricsSource? = null

    /**
     * What the loaded lyrics are for. Both the track *and* the settings that
     * chose them, so switching a source on or off re-runs the lookup rather
     * than leaving the last answer sitting on a player that would now find a
     * different one.
     */
    private var lyricsFor: List<Any>? = null

    /** The last lookup's call, for one that has to be made anew with nothing changed but what is stored. */
    private var lookUpAgain: (() -> Unit)? = null

    /**
     * Called as the playing track changes; cheap no-op when already loaded.
     *
     * [localUri] is the file this track plays from when it is on the device,
     * and it is tried before the network: a downloaded track had its lyrics
     * fetched once already and written into its own file (see `LyricsTag`), so
     * asking the same servers again is a round trip to arrive at a string that
     * is on disk — and one that fails outright with the connection off, which
     * is what made a downloaded song show nothing offline.
     */
    fun loadLyrics(
        videoId: String,
        title: String,
        artist: String,
        durationMs: Long,
        album: String? = null,
        localUri: String? = null,
        localLyricsUri: String? = null,
        localLyricsSource: String? = null,
        localLyricsFormat: String? = null,
    ) {
        // The DJ's own lines are speech, not a song: nothing to look up.
        if (videoId.startsWith(DJ_CLIP_PREFIX)) return
        val sources = if (AppSettings.syncedLyrics.value) {
            AppSettings.lyricsSources.value
        } else {
            emptySet()
        }
        val key = lyricsLookupKey(
            videoId, sources, AppSettings.lyricsSourceOrder.value, AppSettings.prioritizeSyllableSync.value,
        ) + (localLyricsUri ?: localUri ?: "")
        if (lyricsFor == key) return
        // The duration lands a beat after the track, and a database match needs
        // it. Turned away here rather than inside the job below: claiming the
        // lookup first and giving it up asynchronously means the very re-trigger
        // that carries the duration can arrive while the claim still stands, be
        // dropped as a duplicate, and leave the track marked as being looked up
        // by nobody — which is what left a paused track loading for ever, since
        // pausing is when the duration is most likely to arrive a frame late.
        if (localUri == null && durationMs <= 0L) return
        lyricsFor = key
        lookUpAgain = {
            loadLyrics(videoId, title, artist, durationMs, album, localUri, localLyricsUri, localLyricsSource, localLyricsFormat)
        }
        // Its own timing, if the listener gave it one.
        dev.auden.library.lyrics.SongLyricsOffset.onSongChanged(videoId)
        refreshStoredProviders(videoId)
        lyricsGeneration += 1
        val generation = lyricsGeneration
        currentLyricsRequest = LyricsRequest(videoId, title, artist, durationMs, album)
        selectedLyricsSource = null
        manualLyricsJobs.values.forEach(Job::cancel)
        manualLyricsJobs.clear()
        lyricsProviderResults.clear()
        _lyricsProviderStates.value =
            LyricsSource.entries.associateWith { LyricsProviderState.NOT_FETCHED }
        _lyrics.value = null
        _lyricsSource.value = null
        lyricsJob?.cancel()
        if (sources.isEmpty() && localLyricsUri.isNullOrBlank() && localUri.isNullOrBlank()) {
            // Switched off, or every source unticked. Nothing to look up, and
            // nothing to say about it — the player drops the lyric strip
            // rather than reporting a track with no lyrics.
            _lyricsChecked.value = true
            return
        }
        _lyricsChecked.value = false
        lyricsJob = viewModelScope.launch {
            // The song's favourite provider comes before everything else.
            val favorite = AppSettings.lyricsFavorites.value[videoId]?.takeIf { sources.isNotEmpty() }
            var askedFavorite = false
            // Without the duration it cannot be asked yet: what the device has goes up, and the next call looks again.
            var retryForFavorite = false
            if (favorite != null) {
                val kept = dev.auden.library.lyrics.LyricsStore.variants(getApplication(), videoId)
                    .firstOrNull { it.provider == favorite }
                if (kept != null) {
                    selectedLyricsSource = favorite
                    showLyricsResult(kept.result)
                    return@launch
                }
                if (dev.auden.profile.Profiles.lyricsAuto) {
                    if (durationMs > 0L) {
                        selectedLyricsSource = favorite
                        val result = LyricsRepository.lyrics(
                            videoId, title, artist, durationMs, album,
                            sources = setOf(favorite),
                            order = listOf(favorite),
                            prioritizeSyllableSync = false,
                            onSourceStarted = { source -> providerStarted(generation, source) },
                            onSourceResult = { source, result ->
                                providerFinished(generation, source, result)
                            },
                            onSourceCancelled = { source -> providerCancelled(generation, source) },
                        )
                        if (result != null) {
                            // The listener may have tapped another provider meanwhile.
                            val selected = selectedLyricsSource?.let(lyricsProviderResults::get) ?: result
                            _lyrics.value = selected.lines
                            _lyricsSource.value = selected.source
                            _lyricsChecked.value = true
                            return@launch
                        }
                        askedFavorite = true
                        if (selectedLyricsSource == favorite) selectedLyricsSource = null
                    } else {
                        retryForFavorite = true
                    }
                }
            }

            // 0. The variant the listener chose for this song, kept on the device: no network, and
            // it wins over everything below because it was picked on purpose.
            dev.auden.library.lyrics.LyricsStore.active(getApplication(), videoId)?.let { chosen ->
                selectedLyricsSource = chosen.provider
                showLyricsResult(chosen.result)
                if (retryForFavorite) lyricsFor = null
                return@launch
            }

            // 1. Check for local sidecar lyrics (.lrc / .ttml)
            if (!localLyricsUri.isNullOrBlank() && !localLyricsFormat.isNullOrBlank()) {
                val localSidecar = withContext(Dispatchers.IO) {
                    val content = LyricsSidecarStore.read(
                        getApplication(),
                        Uri.parse(localLyricsUri),
                    )
                    val format = runCatching {
                        LyricsArtifactFormat.valueOf(localLyricsFormat)
                    }.getOrNull()
                    val source = runCatching {
                        localLyricsSource?.let(LyricsSource::valueOf)
                    }.getOrNull()
                    if (content != null && format != null) {
                        LyricsRepository.offline(content, format, source ?: LyricsSource.LRCLIB)
                    } else {
                        null
                    }
                }
                if (localSidecar != null) {
                    _lyrics.value = localSidecar.lines
                    _lyricsSource.value = localSidecar.source
                    _lyricsChecked.value = true
                    if (retryForFavorite) lyricsFor = null
                    return@launch
                }
            }

            // 2. The file first (what lies beside it in its folder, then its own tags),
            // and without the duration gate below: a length is
            // only needed to *match* a track against a stranger's database, and
            // nothing is being matched here — these lyrics were written into
            // this exact file, for this exact recording.
            if (localUri != null) {
                dev.auden.library.folder.LocalLyrics.of(getApplication(), localUri, title, artist)?.let { embedded ->
                    _lyrics.value = embedded
                    // No source to name: what the file records is the lyrics,
                    // not which of the eight services they came from months ago.
                    _lyricsSource.value = null
                    _lyricsChecked.value = true
                    if (retryForFavorite) lyricsFor = null
                    return@launch
                }
            }

            if (durationMs <= 0L) {
                // Duration arrives a beat after the track does; wait for it.
                lyricsFor = null
                return@launch
            }
            if (!dev.auden.profile.Profiles.lyricsAuto) {
                // Only what is on the device (sidecar, embedded, downloaded): offline, or by the profile's choice, no
                // provider is asked by itself. With a connection one can still be asked for from the lyrics page.
                _lyrics.value = null
                _lyricsSource.value = null
                _lyricsChecked.value = true
                lyricsFor = null
                return@launch
            }
            val found = LyricsRepository.lyrics(
                videoId, title, artist, durationMs, album,
                // A favourite that just had nothing is not asked a second time.
                if (favorite != null && askedFavorite) sources - favorite else sources,
                AppSettings.lyricsSourceOrder.value, AppSettings.prioritizeSyllableSync.value,
                onSourceStarted = { source -> providerStarted(generation, source) },
                onSourceResult = { source, result ->
                    providerFinished(generation, source, result)
                },
                onSourceCancelled = { source -> providerCancelled(generation, source) },
            )
            val selected = selectedLyricsSource?.let(lyricsProviderResults::get) ?: found
            _lyrics.value = selected?.lines
            _lyricsSource.value = selected?.source
            _lyricsChecked.value = true
        }
    }

    /**
     * Selects a provider from the player drawer. Completed hits are applied
     * from memory; misses are inert; only an untouched provider goes online.
     *
     * Selecting is looking, not keeping: the lyrics shown are saved only by the provider's own
     * download button. A provider whose lyrics are already downloaded is the exception in the other
     * direction — it needs no network, and choosing it is the song's choice from then on.
     */
    fun selectLyricsProvider(source: LyricsSource) {
        val request = currentLyricsRequest ?: return
        if (source in dev.auden.library.lyrics.CurrentLyrics.stored.value) {
            selectedLyricsSource = source
            // The store announces the change and the collector above puts the downloaded text up.
            rememberChoice(request.videoId, source)
            return
        }
        when (_lyricsProviderStates.value[source]) {
            LyricsProviderState.FOUND -> {
                selectedLyricsSource = source
                lyricsProviderResults[source]?.let { result -> showLyricsResult(result) }
            }
            LyricsProviderState.FETCHING -> {
                // Apply it as soon as the already-running automatic attempt completes.
                selectedLyricsSource = source
            }
            LyricsProviderState.NOT_FETCHED, null -> {
                selectedLyricsSource = source
                fetchLyricsProvider(request, lyricsGeneration, source)
            }
            LyricsProviderState.NOT_FOUND -> Unit
        }
    }

    private fun fetchLyricsProvider(
        request: LyricsRequest,
        generation: Long,
        source: LyricsSource,
    ) {
        if (manualLyricsJobs[source]?.isActive == true || !dev.auden.profile.Profiles.lyricsAllowed) return
        manualLyricsJobs[source] = viewModelScope.launch {
            LyricsRepository.lyrics(
                videoId = request.videoId,
                title = request.title,
                artist = request.artist,
                durationMs = request.durationMs,
                album = request.album,
                sources = setOf(source),
                order = listOf(source),
                prioritizeSyllableSync = false,
                onSourceStarted = { provider -> providerStarted(generation, provider) },
                onSourceResult = { provider, result ->
                    providerFinished(generation, provider, result)
                },
                onSourceCancelled = { provider -> providerCancelled(generation, provider) },
            )
        }
    }

    private fun providerStarted(generation: Long, source: LyricsSource) {
        if (generation != lyricsGeneration) return
        _lyricsProviderStates.update { it + (source to LyricsProviderState.FETCHING) }
    }

    /** Tells the provider sheet which providers have downloaded lyrics for the song on screen. */
    private fun refreshStoredProviders(videoId: String) {
        viewModelScope.launch {
            val stored = dev.auden.library.lyrics.LyricsStore.variants(getApplication(), videoId).map { it.provider }.toSet()
            if (currentLyricsRequest?.videoId == videoId) dev.auden.library.lyrics.CurrentLyrics.setStored(stored)
        }
    }

    /** Downloads [source]'s lyrics for the song on screen, without switching to them. */
    private fun downloadLyricsProvider(source: LyricsSource) {
        val request = currentLyricsRequest ?: return
        val current = dev.auden.library.lyrics.CurrentLyrics
        if (source in current.downloading.value) return
        if (lyricsProviderResults[source]?.artifact == null && !dev.auden.profile.Profiles.lyricsAllowed) return
        current.setDownloading(source, true)
        viewModelScope.launch {
            try {
                // Already fetched while browsing providers: no second request.
                val artifact = lyricsProviderResults[source]?.artifact ?: dev.auden.library.lyrics.LyricsFetcher.fetch(
                    Song(
                        videoId = request.videoId, title = request.title, artist = request.artist, thumbnailUrl = null,
                        durationText = request.durationMs.takeIf { it > 0 }?.let { "%d:%02d".format(it / 60000, it / 1000 % 60) },
                        albumName = request.album,
                    ),
                    source,
                )
                if (artifact != null) {
                    // What is on screen becomes the song's choice when it is downloaded; any
                    // other provider is only kept, and showing it is a separate choice.
                    dev.auden.library.lyrics.LyricsStore.save(
                        getApplication(), request.videoId, artifact,
                        makeActive = selectedLyricsSource == source ||
                            (selectedLyricsSource == null && _lyricsSource.value == source),
                    )
                    if (dev.auden.library.lyrics.LyricsStore.activeProvider(getApplication(), request.videoId) == source) {
                        com.music.bitchord.download.Downloads.applyLyricsToFiles(
                            getApplication(),
                            Song(request.videoId, request.title, request.artist, null),
                            artifact,
                        )
                    }
                }
            } finally {
                current.setDownloading(source, false)
            }
        }
    }

    /**
     * Keeps the lyrics file at [uri] for the song [songKey] and makes it the one shown, from now on and with no connection.
     * A download's own file is left as it is, so taking these away gives back what it had.
     * The song may no longer be the one playing: picking a file takes as long as the listener takes.
     */
    private fun addOwnLyrics(songKey: String, uri: String) {
        viewModelScope.launch {
            val app = getApplication<Application>()
            val artifact = withContext(Dispatchers.IO) {
                dev.auden.library.folder.SongFolder.readBytes(app, Uri.parse(uri))
                    ?.let { com.music.bitchord.data.lyrics.LyricsFile.parse(it) }
            }
            if (artifact == null) {
                android.widget.Toast.makeText(app, R.string.lyrics_own_unreadable, android.widget.Toast.LENGTH_LONG).show()
                return@launch
            }
            // A favourite provider goes before every choice made for the song: this file is the newer one.
            if (AppSettings.lyricsFavorites.value[songKey] != null) AppSettings.setLyricsFavorite(songKey, LyricsSource.OWN_FILE)
            dev.auden.library.lyrics.LyricsStore.save(app, songKey, artifact, makeActive = true)
        }
    }

    /** Throws away the downloaded lyrics of [source] for the song on screen. */
    private fun removeStoredLyrics(source: LyricsSource) {
        val request = currentLyricsRequest ?: return
        val own = source == LyricsSource.OWN_FILE
        if (own && AppSettings.lyricsFavorites.value[request.videoId] == source) AppSettings.setLyricsFavorite(request.videoId, null)
        val shown = selectedLyricsSource == source
        viewModelScope.launch {
            dev.auden.library.lyrics.LyricsStore.delete(getApplication(), request.videoId, source)
            // Nowhere to fetch it from again, so it does not stay up: back to what the song had.
            if (own && shown && currentLyricsRequest?.videoId == request.videoId) {
                lyricsFor = null
                lookUpAgain?.invoke()
            }
        }
    }

    private fun rememberChoice(videoId: String, source: LyricsSource) {
        viewModelScope.launch { dev.auden.library.lyrics.LyricsStore.setActive(getApplication(), videoId, source) }
    }

    private fun providerFinished(
        generation: Long,
        source: LyricsSource,
        result: LyricsRepository.Result?,
    ) {
        if (generation != lyricsGeneration) return
        if (result == null) {
            _lyricsProviderStates.update { it + (source to LyricsProviderState.NOT_FOUND) }
            return
        }
        lyricsProviderResults[source] = result
        _lyricsProviderStates.update { it + (source to LyricsProviderState.FOUND) }
        // Shown, not kept: downloading is the provider's own button.
        if (selectedLyricsSource == source) showLyricsResult(result)
    }

    private fun providerCancelled(generation: Long, source: LyricsSource) {
        if (generation != lyricsGeneration) return
        _lyricsProviderStates.update { states ->
            if (states[source] == LyricsProviderState.FETCHING) {
                states + (source to LyricsProviderState.NOT_FETCHED)
            } else {
                states
            }
        }
        // A tap may have selected a provider while the priority race was still
        // using it. If that race then cancels the loser, honour the tap with a
        // dedicated request instead of leaving the row stuck at "Fetching".
        if (selectedLyricsSource == source) {
            currentLyricsRequest?.let { fetchLyricsProvider(it, generation, source) }
        }
    }

    private fun showLyricsResult(result: LyricsRepository.Result) {
        _lyrics.value = result.lines
        _lyricsSource.value = result.source
        _lyricsChecked.value = true
    }

    private val _account = MutableStateFlow<Account?>(null)
    val account: StateFlow<Account?> = _account.asStateFlow()

    /**
     * The channels this login can act as. Empty until the picker asks for
     * them — it is one more request per sign-in and nothing else on the
     * settings page needs the answer.
     */
    private val _channels = MutableStateFlow<List<AccountChannel>>(emptyList())
    val channels: StateFlow<List<AccountChannel>> = _channels.asStateFlow()

    private val _channelsLoading = MutableStateFlow(false)
    val channelsLoading: StateFlow<Boolean> = _channelsLoading.asStateFlow()

    /**
     * The chosen channel's [AccountChannel.key], or null while the app is
     * acting as whichever channel YouTube Music serves by default.
     */
    private val _selectedChannelKey = MutableStateFlow(
        authStore.activeSession?.activeProfileId ?: authStore.channelPageId ?: authStore.channelDataSyncId,
    )
    val selectedChannelKey: StateFlow<String?> = _selectedChannelKey.asStateFlow()

    private val _selectedChannelName = MutableStateFlow(
        authStore.activeSession?.profiles?.firstOrNull { it.profileId == authStore.activeProfileId }?.name
            ?: authStore.channelName,
    )
    val selectedChannelName: StateFlow<String?> = _selectedChannelName.asStateFlow()

    /** Source of truth for Google sessions and their YouTube identities. */
    private val _googleAccounts = MutableStateFlow(authStore.sessions)
    val googleAccounts: StateFlow<List<GoogleAccountSession>> = _googleAccounts.asStateFlow()
    private val _activeAccountId = MutableStateFlow(authStore.activeSession?.accountId)
    val activeAccountId: StateFlow<String?> = _activeAccountId.asStateFlow()
    private val _activeProfileId = MutableStateFlow(authStore.activeProfileId)
    val activeProfileId: StateFlow<String?> = _activeProfileId.asStateFlow()

    private val _history = MutableStateFlow<UiState<List<Song>>>(UiState.Loading)
    val history: StateFlow<UiState<List<Song>>> = _history.asStateFlow()

    private val _library = MutableStateFlow<UiState<LibraryPage>>(UiState.Loading)
    val library: StateFlow<UiState<LibraryPage>> = _library.asStateFlow()

    /** In-memory cache is partitioned by account and profile; it is never shared. */
    private data class ListenerSnapshot(
        val account: Account?, val library: UiState<LibraryPage>,
        val history: UiState<List<Song>>, val playlists: List<UserPlaylist>,
        val owned: Map<String, Boolean>,
    )
    private val listenerCache = mutableMapOf<String, ListenerSnapshot>()

    /**
     * Album / artist / playlist pages, as a stack — opening an artist from an
     * album page and pressing back returns to the album, not to search.
     */
    private val _detailStack = MutableStateFlow<List<DetailPage>>(emptyList())
    val detailStack: StateFlow<List<DetailPage>> = _detailStack.asStateFlow()

    /**
     * The app's back stack: the routes pushed over the tabs, interleaved with
     * [detailStack]. Held here so it survives a configuration change along
     * with the release pages it is ordered against.
     */
    val navigator = AppNavigator(
        detailDepth = { _detailStack.value.size },
        popDetail = ::closeDetail,
        clearDetails = ::clearDetail,
    )

    /** UI-side continuation fetches that can be handed to the playback service. */
    private val fillInJobs = mutableMapOf<String, Job>()

    private val _releaseLibrary = MutableStateFlow<Map<String, LibraryState>>(emptyMap())

    /**
     * Library state of releases that are only a card on some page — the artist
     * page's top release — keyed by browse id. They have no page of their own on
     * the stack to carry it, so it is read off the release and kept here.
     */
    val releaseLibrary: StateFlow<Map<String, LibraryState>> = _releaseLibrary.asStateFlow()

    /** Reads whether the release [browseId] is saved, once; a no-op if already known. */
    fun loadReleaseLibrary(browseId: String) {
        // A release of the device's own has no account state to read.
        if (browseId in _releaseLibrary.value || browseId.startsWith("local:")) return
        viewModelScope.launch {
            YtMusicRepository.releaseLibraryState(browseId).getOrNull()?.let { state ->
                _releaseLibrary.value += (browseId to state)
            }
        }
    }

    /** Saves the release [browseId] to the library or takes it out, as [toggleLibrary] does for a page. */
    fun toggleReleaseLibrary(browseId: String) {
        if (!requireSignIn()) return
        viewModelScope.launch {
            val current = _releaseLibrary.value[browseId]
                ?: YtMusicRepository.releaseLibraryState(browseId).getOrNull()
                ?: return@launch
            val target = !current.saved
            _releaseLibrary.value += (browseId to current.copy(saved = target))
            if (YtMusicRepository.setSaved(current.playlistId, target).isSuccess) {
                libraryStale = true
            } else {
                _releaseLibrary.value += (browseId to current)
            }
        }
    }


    /** Set once per launch if GitHub has a release newer than this build. */
    val updateAvailable: StateFlow<AppUpdateChecker.UpdateInfo?> = AppUpdateChecker.available

    // ---- Ratings, library and playlists -------------------------------------

    /**
     * Ratings this session has set, which win over whatever the library feed
     * last said.
     *
     * Kept apart from the library rather than folded into it because the two
     * answer different questions: Liked Music is what YouTube knew when the
     * page was fetched, and this is what the user has done since. Layering
     * them ([likeStatuses]) means a tap shows immediately without the library
     * having to be re-fetched, and a later refresh can't undo it.
     */
    /** Every rating known for this account: the library's, then this session's. */
    val likeStatuses: StateFlow<Map<String, LikeStatus>> =
        combine(_library, LikeState.overrides, OfflinePlaylists.liked, OfflinePlaylists.hiddenAccountLikes) { library, overrides, device, hidden ->
            // One heart over two lists: what the account likes (less what was un-liked here while the likes stay on
            // this device), and what is liked on the device. Whatever was done since either was read wins.
            val account = (library as? UiState.Success)?.data?.likedSongs
                ?.filter { it.videoId !in hidden }
                ?.associate { it.videoId to LikeStatus.LIKE }
                .orEmpty()
            val local = device.associateWith { LikeStatus.LIKE }
            account + local + overrides
        }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    /** The ids the account says it likes; null until its library has been read. */
    val accountLikedIds: StateFlow<Set<String>?> =
        _library.map { state -> (state as? UiState.Success)?.data?.likedSongs?.mapTo(HashSet()) { it.videoId } }
            .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    fun likeStatusOf(videoId: String): LikeStatus =
        likeStatuses.value[videoId] ?: LikeStatus.INDIFFERENT

    /**
     * Sets (or clears) the heart on [videoId]. A heart is Auden's own: it is kept on this device and never sent to an
     * account — what is on YouTube Music or Spotify is brought in when the listener transfers it, and not before.
     */
    fun setLike(song: Song, status: LikeStatus) {
        val videoId = song.videoId
        val previous = likeStatusOf(videoId)
        if (previous == status) return
        val onDevice = videoId in OfflinePlaylists.liked.value
        when (status) {
            LikeStatus.LIKE -> {
                if (!onDevice) OfflinePlaylists.toggleLike(song)
                OfflinePlaylists.showAccountLike(videoId)
            }
            LikeStatus.INDIFFERENT -> {
                if (onDevice) OfflinePlaylists.toggleLike(song)
                // An un-like of something an account still likes is a hiding of it here, not a rating.
                if (previous == LikeStatus.LIKE) OfflinePlaylists.hideAccountLike(videoId)
            }
            // A dislike steers an account's recommendations, and Auden keeps none: it only takes the heart off.
            LikeStatus.DISLIKE -> if (onDevice) OfflinePlaylists.toggleLike(song)
        }
        if (status != LikeStatus.DISLIKE) LikeState.set(videoId, status)
    }

    /** The heart: liked becomes neutral, anything else becomes liked. */
    fun toggleLike(song: Song) = setLike(
        song,
        if (likeStatusOf(song.videoId) == LikeStatus.LIKE) LikeStatus.INDIFFERENT else LikeStatus.LIKE,
    )

    /**
     * Saves the album or playlist [browseId] to the library, or takes it out.
     *
     * Written to the screen first and rolled back if YouTube refuses, for the
     * same reason [setLike] is: it is one tap on a page the user is looking at,
     * and a control that waits on a round trip before it changes reads as a tap
     * that missed.
     *
     * A page with no [DetailPage.library] is one YouTube never offered to save
     * — a local page, an auto-playlist, a generated mix — and the UI has no
     * control on it to have been tapped, so this is a no-op rather than a guess.
     */
    fun toggleLibrary(browseId: String) {
        if (!requireSignIn()) return
        val current = _detailStack.value.firstOrNull { it.browseId == browseId }?.library ?: return
        val target = !current.saved
        setSavedOnPage(browseId, target)
        viewModelScope.launch {
            if (YtMusicRepository.setSaved(current.playlistId, target).isSuccess) {
                // The Library tab's Albums/Playlists shelf is now out of date.
                libraryStale = true
            } else {
                setSavedOnPage(browseId, current.saved)
            }
        }
    }

    /**
     * Subscribes to the artist page [browseId]'s channel, or unsubscribes.
     *
     * The release equivalent is [toggleLibrary], and this behaves the same way:
     * optimistic, rolled back on refusal, and a no-op on a page whose header
     * never offered a subscribe button — a signed-out response among them.
     */
    fun toggleSubscription(browseId: String) {
        if (!requireSignIn()) return
        val current = _detailStack.value
            .firstOrNull { it.browseId == browseId }?.subscription ?: return
        val target = !current.subscribed
        setSubscribedOnPage(browseId, target)
        viewModelScope.launch {
            if (YtMusicRepository.setSubscribed(current.channelId, target).isSuccess) {
                // The Library tab's Subscriptions shelf is now out of date.
                libraryStale = true
            } else {
                setSubscribedOnPage(browseId, current.subscribed)
            }
        }
    }

    /** As [setSavedOnPage], for the artist header's subscribe button. */
    private fun setSubscribedOnPage(browseId: String, subscribed: Boolean) {
        _detailStack.value = _detailStack.value.map { page ->
            val subscription = page.subscription
            if (page.browseId != browseId || subscription == null) {
                page
            } else {
                page.copy(subscription = subscription.copy(subscribed = subscribed))
            }
        }
    }

    /**
     * Restates whether a page is saved. By id rather than by index: the user may
     * have pushed or popped pages while the write was in flight.
     */
    private fun setSavedOnPage(browseId: String, saved: Boolean) {
        _detailStack.value = _detailStack.value.map { page ->
            val library = page.library
            if (page.browseId != browseId || library == null) {
                page
            } else {
                page.copy(library = library.copy(saved = saved))
            }
        }
    }

    /**
     * The open track menu's account state, or null while it is still being
     * fetched. Only one menu can be open at a time, so one slot is enough.
     */
    private val _songMenu = MutableStateFlow<SongMenu?>(null)
    val songMenu: StateFlow<SongMenu?> = _songMenu.asStateFlow()

    private var songMenuJob: Job? = null

    /** In-flight liked-library continuation sync — see [syncLikedMusic]. */
    private var likedSyncJob: Job? = null

    /**
     * Loads the account state behind an opening track menu — the library
     * tokens, and any rating the response happens to state.
     *
     * The rating is only ever taken when it *adds* something: a LIKE or a
     * DISLIKE the library couldn't have told us, such as a disliked track or
     * one liked past the tenth page of Liked Music. An INDIFFERENT is
     * discarded.
     *
     * That asymmetry is not fussiness. This lookup reads a watch queue, and a
     * watch queue routinely renders a liked track with no rating on it at all;
     * believing that silence downgraded songs sitting in Liked Music to
     * "not liked" a beat after their menu opened — the label changing under
     * the user, with no request sent and nothing removed.
     */
    fun loadSongMenu(videoId: String?) {
        songMenuJob?.cancel()
        _songMenu.value = null
        if (videoId == null || !_signedIn.value) return
        songMenuJob = viewModelScope.launch {
            val menu = YtMusicRepository.songMenu(videoId).getOrNull() ?: return@launch
            _songMenu.value = menu
            LikeState.rememberStated(videoId, menu.likeStatus)
        }
    }

    /** The account's own playlists, for the picker and the library tab. */
    private val _playlists = MutableStateFlow<List<UserPlaylist>>(emptyList())
    val playlists: StateFlow<List<UserPlaylist>> = _playlists.asStateFlow()

    private val _playlistsLoading = MutableStateFlow(false)
    val playlistsLoading: StateFlow<Boolean> = _playlistsLoading.asStateFlow()

    /** Re-fetched rather than cached for the session: playlists are edited here. */
    fun loadPlaylists() {
        if (!_signedIn.value || _playlistsLoading.value) return
        val identity = listenerKey()
        _playlistsLoading.value = true
        viewModelScope.launch {
            YtMusicRepository.userPlaylists().onSuccess { if (identity == listenerKey()) _playlists.value = it }
            if (identity == listenerKey()) _playlistsLoading.value = false
        }
    }

    /**
     * The library feed's Playlists shelf, rewritten by [edit].
     *
     * Every playlist edit has to do this by hand, because the library tab reads
     * `_library` and nothing else — [playlists] is the picker's list, not the
     * tab's — so a rename that only updated that list left the card on screen
     * still bearing the old name.
     *
     * Re-fetching instead is what this replaces, and it did not work: YouTube's
     * `FEmusic_liked_playlists` is eventually consistent, and a fetch fired the
     * moment an edit returns reliably answers with the state from *before* it.
     * So the edit was applied, the feed denied it, and the denial is what
     * reached the screen — the bug this exists to fix. The re-fetch still
     * happens, via [libraryStale], once the tab is next opened and the feed has
     * caught up.
     *
     * A shelf that isn't there yet is created by [edit] returning rows for it
     * (a first playlist has no shelf to add to), and one left empty is dropped —
     * see [LibraryScreen], which draws the create tile with or without a shelf.
     */
    private fun editPlaylistShelf(edit: (List<ShelfItem>) -> List<ShelfItem>) {
        val page = (_library.value as? UiState.Success)?.data ?: return
        val existing = page.shelves.firstOrNull { it.title == YtMusicRepository.PLAYLISTS_SHELF }
        val items = edit(existing?.items.orEmpty())
        if (items == existing?.items) return
        val shelves = when {
            existing == null && items.isEmpty() -> return
            // No shelf yet: this is the account's first playlist, so the feed
            // has never had one to send. Leads the page, as the feed orders it.
            existing == null ->
                listOf(HomeShelf(YtMusicRepository.PLAYLISTS_SHELF, items)) + page.shelves
            // Emptied by deleting the last playlist. Dropped rather than left as
            // a heading over nothing; the create tile is drawn either way.
            items.isEmpty() -> page.shelves.filterNot { it === existing }
            else -> page.shelves.map { if (it === existing) existing.copy(items = items) else it }
        }
        _library.value = UiState.Success(page.copy(shelves = shelves))
    }

    /**
     * Restates a playlist's name everywhere it is currently drawn: its card in
     * the library, the picker's list, and its own open page — header and top
     * bar both, which read [DetailPage.title].
     */
    /** Puts an open device-playlist page back in step with its stored order. */
    private fun refreshLocalDetail(browseId: String) {
        val songs = dev.auden.library.LocalPlaylists.get(browseId)?.songs ?: return
        _detailStack.value = _detailStack.value.map {
            if (it.browseId == browseId) it.copy(songs = UiState.Success(songs)) else it
        }
    }

    private fun setPlaylistTitle(playlist: UserPlaylist, title: String) {
        _playlists.value = _playlists.value.map {
            if (it.playlistId == playlist.playlistId) it.copy(title = title) else it
        }
        editPlaylistShelf { items ->
            items.map { if (it.browseId == playlist.browseId) it.copy(title = title) else it }
        }
        _detailStack.value = _detailStack.value.map {
            if (it.browseId == playlist.browseId) it.copy(title = title) else it
        }
    }

    /**
     * Adds [song] to every playlist in [playlists] — the picker's ticked rows —
     * and reports how each went, once, when they all have.
     *
     * Not optimistic, unlike a rating: the picker closes on the tap and there is
     * nothing left of it to update, and a playlist that shows a track it turned
     * out not to have taken is worse than one that shows it a moment late. The
     * playlist's own page is the exception — see [addOne].
     *
     * YouTube itself has no objection to a duplicate row, so whether the track
     * is already there is checked here, against the playlist's open page or a
     * fresh fetch of it, and a real duplicate is never sent.
     *
     * One at a time rather than all at once: each check reads the playlist it
     * is about, and a burst of parallel edits is exactly what YouTube answers
     * with a rate limit. The duplicate check is per playlist, so a track
     * already in one of them is skipped there and still added to the rest.
     */
    fun addToPlaylists(
        playlists: List<UserPlaylist>,
        song: Song,
        onResult: (added: Int, alreadyThere: Int, failed: Int) -> Unit = { _, _, _ -> },
    ) {
        if (playlists.isEmpty()) return
        val (device, account) = playlists.partition { it.playlistId.startsWith(DEVICE_PLAYLIST_PREFIX) }
        if (account.isNotEmpty() && !requireSignIn()) return
        viewModelScope.launch {
            val local = device.map {
                val id = it.playlistId.removePrefix(DEVICE_PLAYLIST_PREFIX)
                if (dev.auden.library.LocalPlaylists.add(id, listOf(song)) > 0) {
                    refreshLocalDetail("local:playlist:$id")
                    AddOutcome.ADDED
                } else {
                    AddOutcome.ALREADY_THERE
                }
            }
            val outcomes = local + account.map { addOne(it, song) }
            onResult(
                outcomes.count { it == AddOutcome.ADDED },
                outcomes.count { it == AddOutcome.ALREADY_THERE },
                outcomes.count { it == AddOutcome.FAILED },
            )
        }
    }

    /** Whether one playlist in the picker holds the songs being filed. */
    sealed interface Member {
        /** The playlist's contents are still being read. */
        data object Checking : Member

        /**
         * [entries] are the rows of the playlist that are one of the songs being filed, and [missing]
         * the songs it has no row for. Several songs are filed at once from a selection, and the
         * playlist only counts as holding them when it holds every one.
         */
        data class Has(val entries: List<Song>, val missing: List<Song> = emptyList()) : Member {
            /** Every song being filed is here already: the row starts ticked, and unticking takes them all out. */
            val present: Boolean get() = entries.isNotEmpty() && missing.isEmpty()
        }
    }

    private val _membership = MutableStateFlow<Map<String, Member>>(emptyMap())

    /** By the picker's playlist id: which playlists already hold what the picker is open on. */
    val membership: StateFlow<Map<String, Member>> = _membership.asStateFlow()

    private var membershipJob: Job? = null

    /** Account playlists' contents, kept briefly so reopening the picker does not re-read them all. */
    private val playlistContents = java.util.concurrent.ConcurrentHashMap<String, Pair<Long, List<Song>>>()

    /**
     * Which of [picked] a playlist holding [contents] already has, by id and then by metadata (see
     * [dev.auden.library.SongIdentity]). The titles are normalised once and looked up, rather than
     * every picked song compared with every row: a selection of an album against a long playlist is
     * otherwise hundreds of thousands of comparisons, each normalising both titles again.
     */
    private fun membershipOf(contents: List<Song>, picked: List<Song>): Member.Has {
        if (contents.isEmpty()) return Member.Has(emptyList(), picked)
        val byId = contents.groupBy { it.videoId }
        val byUri = contents.filter { it.localUri != null }.groupBy { it.localUri }
        val byTitle by lazy {
            contents.groupBy { dev.auden.library.SongIdentity.titleKey(it.title) }
        }
        val entries = LinkedHashSet<Song>()
        val missing = ArrayList<Song>()
        for (song in picked) {
            val rows = byId[song.videoId]?.takeIf { song.videoId.isNotBlank() }
                ?: song.localUri?.let { byUri[it] }
                ?: byTitle[dev.auden.library.SongIdentity.titleKey(song.title)]
                    ?.filter { dev.auden.library.SongIdentity.same(it, song) }
                    .orEmpty()
            if (rows.isEmpty()) missing += song else entries += rows
        }
        return Member.Has(entries.toList(), missing)
    }

    /** What the playlist [p] holds as far as this device can say without a request, or null when it has to be read. */
    private fun knownContents(p: UserPlaylist, now: Long): List<Song>? = when {
        p.playlistId.startsWith(DEVICE_PLAYLIST_PREFIX) ->
            dev.auden.library.LocalPlaylists.get(p.playlistId.removePrefix(DEVICE_PLAYLIST_PREFIX))?.songs.orEmpty()
        else -> playlistContents[p.browseId]?.takeIf { now - it.first < PLAYLIST_CONTENTS_TTL_MS }?.second
            ?.let { it + localFilesOf(p) }
    }

    /** Device files the listener attached to the account playlist [p] — see [com.music.bitchord.data.PlaylistLocalFiles]. */
    private fun localFilesOf(p: UserPlaylist): List<Song> =
        com.music.bitchord.data.PlaylistLocalFiles.files.value[p.browseId].orEmpty()

    /**
     * Works out which of [playlists] already contain [songs] — one song from its own menu, or every
     * song of a selection. Playlists on the device answer at once; an account's have to be read from
     * YouTube Music, a few at a time, and show as checking until they have.
     */
    fun loadMembership(songs: List<Song>, playlists: List<UserPlaylist>) {
        membershipJob?.cancel()
        if (songs.isEmpty()) {
            _membership.value = emptyMap()
            return
        }
        val now = System.currentTimeMillis()
        // One song is answered where it stands, so the sheet opens with its ticks in place. A whole
        // selection is compared off the main thread, and its rows spin for the moment that takes.
        val inline = songs.size <= INLINE_MEMBERSHIP_SONGS
        val initial = playlists.associate { p ->
            val known = if (inline) knownContents(p, now) else null
            p.playlistId to (known?.let { membershipOf(it, songs) } ?: Member.Checking)
        }
        _membership.value = initial
        val toRead = playlists.filter { initial[it.playlistId] == Member.Checking }
        if (toRead.isEmpty()) return
        membershipJob = viewModelScope.launch {
            val gate = Semaphore(MEMBERSHIP_PARALLELISM)
            toRead.map { p ->
                async {
                    val contents = knownContents(p, now) ?: gate.withPermit {
                        val read = YtMusicRepository.allSongs(p.browseId).getOrNull()
                        read?.let { playlistContents[p.browseId] = System.currentTimeMillis() to it }
                        // A playlist that could not be read is shown as not containing them: better than a spinner forever.
                        read.orEmpty() + localFilesOf(p)
                    }
                    val member = withContext(Dispatchers.Default) { membershipOf(contents, songs) }
                    _membership.value = _membership.value + (p.playlistId to member)
                }
            }.awaitAll()
        }
    }

    fun loadMembership(song: Song, playlists: List<UserPlaylist>) = loadMembership(listOf(song), playlists)

    fun clearMembership() {
        membershipJob?.cancel()
        _membership.value = emptyMap()
    }

    /**
     * Files [songs] the way the picker was left: into [add], out of [remove].
     * Reports what actually changed — in playlists, not songs — once everything has settled.
     *
     * A playlist in [add] takes only the songs it lacks, and one in [remove] loses every row that is
     * one of them; which those are is [members]' answer, read as the picker was confirmed, since the
     * picker's own copy is cleared as it closes.
     */
    fun applyPlaylistChanges(
        songs: List<Song>,
        add: List<UserPlaylist>,
        remove: List<UserPlaylist>,
        members: Map<String, Member> = _membership.value,
        onResult: (added: Int, removed: Int, failed: Int) -> Unit,
    ) {
        if (songs.isEmpty() || (add.isEmpty() && remove.isEmpty())) return
        // Only the account's own playlists need the account; a file is never sent to it.
        val needsAccount = (add + remove).any { !it.playlistId.startsWith(DEVICE_PLAYLIST_PREFIX) } &&
            songs.any { !it.isDeviceFile }
        if (needsAccount && !requireSignIn()) return
        viewModelScope.launch {
            var failed = 0
            var added = 0
            var removed = 0
            for (p in remove) {
                if (p.playlistId.startsWith(DEVICE_PLAYLIST_PREFIX)) {
                    val id = p.playlistId.removePrefix(DEVICE_PLAYLIST_PREFIX)
                    if (songs.sumOf { dev.auden.library.LocalPlaylists.removeMatching(id, it) } > 0) {
                        refreshLocalDetail("local:playlist:$id")
                        removed++
                    } else {
                        failed++
                    }
                } else {
                    val entries = (members[p.playlistId] as? Member.Has)?.entries.orEmpty()
                    // Files attached to the playlist on this device come out of that record; the
                    // account's own rows are asked of YouTube Music, by entry.
                    val files = entries.filter { it.setVideoId == null && it.localUri != null }
                    files.forEach { com.music.bitchord.data.PlaylistLocalFiles.remove(p.browseId, it) }
                    val rows = entries.mapNotNull { row -> row.setVideoId?.let { it to row.videoId } }
                    val ok = rows.isEmpty() || rows.chunked(PLAYLIST_EDIT_BATCH).all {
                        YtMusicRepository.removeFromPlaylist(p.playlistId, it).isSuccess
                    }
                    if (ok && (rows.isNotEmpty() || files.isNotEmpty())) {
                        removed++
                        if (rows.isNotEmpty()) {
                            libraryStale = true
                            playlistContents.remove(p.browseId)
                            val gone = rows.mapTo(HashSet()) { it.first }
                            _detailStack.value = _detailStack.value.map { page ->
                                val listed = (page.songs as? UiState.Success)?.data
                                if (page.browseId != p.browseId || listed == null) page
                                else page.copy(songs = UiState.Success(listed.filterNot { it.setVideoId in gone }))
                            }
                        }
                    } else {
                        failed++
                    }
                }
            }
            for (p in add) {
                val lacking = (members[p.playlistId] as? Member.Has)?.missing ?: songs
                if (p.playlistId.startsWith(DEVICE_PLAYLIST_PREFIX)) {
                    val id = p.playlistId.removePrefix(DEVICE_PLAYLIST_PREFIX)
                    if (dev.auden.library.LocalPlaylists.add(id, lacking) > 0) {
                        refreshLocalDetail("local:playlist:$id")
                        added++
                    }
                    continue
                }
                val (files, streamed) = lacking.partition { it.isDeviceFile }
                val filed = files.isNotEmpty() &&
                    com.music.bitchord.data.PlaylistLocalFiles.add(p.browseId, files) > 0
                val outcome = when {
                    streamed.isEmpty() -> if (filed) AddOutcome.ADDED else AddOutcome.ALREADY_THERE
                    streamed.size == 1 -> addOne(p, streamed.single())
                    else -> addMany(p, streamed)
                }
                when {
                    outcome == AddOutcome.ADDED || filed -> { added++; playlistContents.remove(p.browseId) }
                    outcome == AddOutcome.FAILED -> failed++
                }
            }
            onResult(added, removed, failed)
        }
    }

    fun applyPlaylistChanges(
        song: Song,
        add: List<UserPlaylist>,
        remove: List<UserPlaylist>,
        onResult: (added: Int, removed: Int, failed: Int) -> Unit,
    ) = applyPlaylistChanges(listOf(song), add, remove, onResult = onResult)

    /**
     * Adds [songs] — already known to be absent from [playlist] — in batches, each one request. A
     * batch that fails leaves the ones before it in: the outcome is "added" as soon as any went in.
     */
    private suspend fun addMany(playlist: UserPlaylist, songs: List<Song>): AddOutcome {
        var any = false
        for (batch in songs.distinctBy { it.videoId }.chunked(PLAYLIST_EDIT_BATCH)) {
            YtMusicRepository.addToPlaylist(playlist.playlistId, batch.map { it.videoId }).onSuccess { added ->
                any = true
                batch.forEach { appendToOpenPlaylist(playlist.browseId, it, added[it.videoId]) }
            }
        }
        if (any) libraryStale = true
        return if (any) AddOutcome.ADDED else AddOutcome.FAILED
    }

    private enum class AddOutcome { ADDED, ALREADY_THERE, FAILED }


    private suspend fun addOne(playlist: UserPlaylist, song: Song): AddOutcome {
        val openSongs = (_detailStack.value.firstOrNull { it.browseId == playlist.browseId }
            ?.songs as? UiState.Success)?.data
        val known = openSongs
            ?: YtMusicRepository.allSongs(playlist.browseId).getOrNull()
        if (known?.any { dev.auden.library.SongIdentity.same(it, song) } == true) return AddOutcome.ALREADY_THERE
        return YtMusicRepository.addToPlaylist(playlist.playlistId, listOf(song.videoId)).fold(
            onSuccess = { added ->
                libraryStale = true
                // The playlist's page may be open behind the picker — it is
                // reachable from a row's own menu on it — so the track goes
                // into it for the same reason [addSuggestedSong] does.
                appendToOpenPlaylist(playlist.browseId, song, added[song.videoId])
                AddOutcome.ADDED
            },
            onFailure = { AddOutcome.FAILED },
        )
    }

    /**
     * Creates a playlist, seeded with [song] when the flow started from a
     * track's menu — one request, so it can't half-succeed into an empty
     * playlist the user has to add to again.
     */
    fun createPlaylist(title: String, privacy: PlaylistPrivacy, song: Song? = null) =
        createPlaylist(title, privacy, listOfNotNull(song))

    /** The same, seeded with every song of a selection. */
    fun createPlaylist(title: String, privacy: PlaylistPrivacy, songs: List<Song>) {
        // A playlist made in Auden is Auden's: it is kept on this device. Putting one on YouTube Music is an
        // export, which the listener asks for from the playlist itself.
        val name = title.trim().ifBlank { text(R.string.new_playlist) }
        dev.auden.library.LocalPlaylists.create(name, songs)
    }

    fun createPlaylistWithVideoIds(
        title: String,
        privacy: PlaylistPrivacy,
        videoIds: List<String>,
        songs: List<Song> = emptyList(),
        /** The remote list these songs were copied from, when they were; a copy kept here records it. */
        sourceId: String? = null,
        /** Called, before [onResult], when batches still failed after a retry: how many songs went in of how many. */
        onIncomplete: ((added: Int, total: Int) -> Unit)? = null,
        /** [savedLocally] is true when the playlist went to this device, not YouTube Music. */
        onResult: ((browseId: String?, title: String, savedLocally: Boolean) -> Unit)? = null,
    ) {
        val name = title.trim().ifBlank { text(R.string.new_playlist) }
        viewModelScope.launch {
            if (authStore.isSignedIn && privacy != PlaylistPrivacy.DEVICE) {
                val batches = playlistImportBatches(videoIds)
                YtMusicRepository.createPlaylist(
                    title = name,
                    privacy = privacy,
                    videoIds = batches.firstOrNull().orEmpty(),
                ).fold(
                    onSuccess = { playlistId ->
                        val outcome = addImportBatches(batches) { chunk ->
                            YtMusicRepository.addToPlaylist(playlistId, chunk)
                        }
                        if (outcome.failed.isNotEmpty()) {
                            Log.w("MainViewModel", "playlist import: ${outcome.failed.size} batch(es) not added")
                            onIncomplete?.invoke(outcome.added, outcome.total)
                        }
                        setPlaylistOwned("VL$playlistId", true)
                        libraryStale = true
                        val created = UserPlaylist(
                            playlistId = playlistId,
                            title = name,
                            subtitle = "${outcome.added} songs",
                            thumbnailUrl = null,
                        )
                        _playlists.value = listOf(created) +
                            _playlists.value.filterNot { it.playlistId == created.playlistId }
                        editPlaylistShelf { items ->
                            listOf(
                                ShelfItem(
                                    title = created.title,
                                    subtitle = created.subtitle,
                                    thumbnailUrl = created.thumbnailUrl,
                                    videoId = null,
                                    browseId = created.browseId,
                                ),
                            ) + items.filterNot { it.browseId == created.browseId }
                        }
                        onResult?.invoke(created.browseId, created.title, false)
                    },
                    onFailure = {
                        val local = dev.auden.transfer.LinkImports.keep(name, songs, sourceId)
                        onResult?.invoke(local.browseId, local.title, true)
                    },
                )
            } else {
                val local = dev.auden.transfer.LinkImports.keep(name, songs, sourceId)
                onResult?.invoke(local.browseId, local.title, true)
            }
        }
    }

    /**
     * Drops [song] from the playlist page it is being read on, and takes the
     * row out from under the reader rather than waiting for a re-fetch.
     */
    /**
     * The same for every song of a selection: one edit per batch rather than one request a song,
     * which is what YouTube answers a burst of with a rate limit.
     */
    fun removeFromPlaylist(browseId: String, songs: List<Song>) {
        if (songs.size == 1) return removeFromPlaylist(browseId, songs.single())
        if (browseId.startsWith("local:playlist:")) {
            val id = browseId.removePrefix("local:playlist:")
            songs.forEach { dev.auden.library.LocalPlaylists.remove(id, it.videoId) }
            refreshLocalDetail(browseId)
            return
        }
        val rows = songs.mapNotNull { song -> song.setVideoId?.let { it to song.videoId } }
        if (rows.isEmpty() || !requireSignIn()) return
        val playlistId = browseId.removePrefix("VL")
        viewModelScope.launch {
            for (batch in rows.chunked(PLAYLIST_EDIT_BATCH)) {
                YtMusicRepository.removeFromPlaylist(playlistId, batch).onSuccess {
                    libraryStale = true
                    playlistContents.remove(browseId)
                    val gone = batch.mapTo(HashSet()) { it.first }
                    _detailStack.value = _detailStack.value.map { page ->
                        val listed = (page.songs as? UiState.Success)?.data
                        if (page.browseId != browseId || listed == null) page
                        else page.copy(songs = UiState.Success(listed.filterNot { it.setVideoId in gone }))
                    }
                }
            }
        }
    }

    fun removeFromPlaylist(browseId: String, song: Song) {
        if (browseId.startsWith("local:playlist:")) {
            dev.auden.library.LocalPlaylists.remove(browseId.removePrefix("local:playlist:"), song.videoId)
            refreshLocalDetail(browseId)
            return
        }
        val setVideoId = song.setVideoId ?: return
        if (!requireSignIn()) return
        val playlistId = browseId.removePrefix("VL")
        viewModelScope.launch {
            YtMusicRepository.removeFromPlaylist(
                playlistId,
                listOf(setVideoId to song.videoId),
            ).fold(
                onSuccess = {
                    libraryStale = true
                    _detailStack.value = _detailStack.value.map { page ->
                        val songs = (page.songs as? UiState.Success)?.data
                        if (page.browseId != browseId || songs == null) {
                            page
                        } else {
                            page.copy(
                                songs = UiState.Success(
                                    songs.filterNot { it.setVideoId == setVideoId },
                                ),
                            )
                        }
                    }
                },
                onFailure = {},
            )
        }
    }

    /**
     * Adds one of [DetailPage.suggestedSongs] to the playlist it was suggested
     * for: out of that section, and into the track list above it.
     *
     * Both halves, because either alone is a worse answer than doing nothing.
     * Only removing it — which is what this used to do — reads as the track
     * having been discarded rather than added: it leaves the Suggested list and
     * turns up nowhere, and the playlist it was added to looks unchanged until
     * the page is closed and reopened. Only adding it would leave YouTube still
     * suggesting a track that is now in the playlist.
     *
     * The row goes in complete, per-entry id included, because
     * [YtMusicRepository.addToPlaylist] reports the one it was just filed
     * under — so "Remove from this playlist" works on it immediately rather
     * than after a re-fetch. A response that named no id still adds the row;
     * it just can't offer to take it back out yet.
     */
    fun addSuggestedSong(browseId: String, song: Song) {
        if (!requireSignIn()) return
        val playlistId = browseId.removePrefix("VL")
        viewModelScope.launch {
            YtMusicRepository.addToPlaylist(playlistId, listOf(song.videoId)).fold(
                onSuccess = { added ->
                    libraryStale = true
                    _detailStack.value = _detailStack.value.map { page ->
                        if (page.browseId != browseId) {
                            page
                        } else {
                            page.copy(
                                suggestedSongs = page.suggestedSongs
                                    .filterNot { it.videoId == song.videoId },
                            )
                        }
                    }
                    appendToOpenPlaylist(browseId, song, added[song.videoId])
                },
                onFailure = {},
            )
        }
    }

    /**
     * Puts [song] at the end of the playlist page at [browseId], if that page
     * is open — where YouTube itself puts it, so the order survives the next
     * fetch.
     *
     * An empty playlist counts as open: it renders as an empty-state message, and the
     * first track added to one has to replace that message rather than be
     * dropped for want of a list to join. Only that message, though — any other
     * error is a page that failed to load, whose real contents are unknown, and
     * answering it with a one-track listing would be a playlist invented out of
     * a network failure. A page still loading is left alone too: the fetch in
     * flight is newer than this and will land with the addition already in it.
     */
    private fun appendToOpenPlaylist(browseId: String, song: Song, setVideoId: String?) {
        val added = song.copy(setVideoId = setVideoId)
        _detailStack.value = _detailStack.value.map { page ->
            if (page.browseId != browseId) return@map page
            val songs = when (val state = page.songs) {
                is UiState.Success -> state.data
                is UiState.Error -> if (state.message == text(R.string.no_tracks_here)) emptyList() else return@map page
                UiState.Loading -> return@map page
            }
            // Already there — a track added twice is two real entries on
            // YouTube's side, but a duplicate row from a double tap is not
            // something the user asked for.
            if (songs.any { it.videoId == song.videoId }) return@map page
            page.copy(
                songs = UiState.Success(
                    songs + added.copy(
                        thumbnailUrl = added.thumbnailUrl ?: page.thumbnailUrl,
                    ),
                ),
            )
        }
    }

    /**
     * Renames a playlist, and says so everywhere it is named — see
     * [setPlaylistTitle]. Renaming is nearly always done from the playlist's
     * own page or its card, so there is always something on screen still
     * showing the old name.
     */
    fun renamePlaylist(playlist: UserPlaylist, title: String) {
        val name = title.trim()
        if (name.isBlank() || name == playlist.title) return
        if (playlist.isOnDevice) {
            dev.auden.library.LocalPlaylists.rename(playlist.playlistId, name)
            setPlaylistTitle(playlist, name)
            return
        }
        if (!requireSignIn()) return
        viewModelScope.launch {
            YtMusicRepository.renamePlaylist(playlist.playlistId, name).fold(
                onSuccess = {
                    setPlaylistTitle(playlist, name)
                    libraryStale = true
                },
                onFailure = {},
            )
        }
    }

    /**
     * The playlist's entries as they stand on YouTube, for the reorder page —
     * see [YtMusicRepository.playlistEntries] for why not the open page's list.
     */
    fun loadPlaylistEntries(playlist: UserPlaylist, onResult: (Result<List<Song>>) -> Unit) {
        if (playlist.isOnDevice) {
            return onResult(Result.success(dev.auden.library.LocalPlaylists.get(playlist.playlistId)?.songs.orEmpty()))
        }
        if (!requireSignIn()) return onResult(Result.failure(IllegalStateException("signed out")))
        viewModelScope.launch {
            onResult(YtMusicRepository.playlistEntries(playlist.browseId))
        }
    }

    /**
     * Saves a new running order for [playlist], sent as the fewest moves that
     * get from [original] to [reordered], and puts the open page — if this
     * playlist's is — into that order straight away rather than after a
     * re-fetch the feed may answer with the old order.
     */
    fun reorderPlaylist(
        playlist: UserPlaylist,
        original: List<Song>,
        reordered: List<Song>,
        onResult: (Boolean) -> Unit = {},
    ) {
        if (playlist.isOnDevice) {
            dev.auden.library.LocalPlaylists.setOrder(playlist.playlistId, reordered)
            refreshLocalDetail(playlist.browseId)
            return onResult(true)
        }
        if (!requireSignIn()) return onResult(false)
        viewModelScope.launch {
            YtMusicRepository.reorderPlaylist(
                playlist.playlistId,
                current = original.mapNotNull { it.setVideoId },
                target = reordered.mapNotNull { it.setVideoId },
            ).fold(
                onSuccess = {
                    libraryStale = true
                    _detailStack.value = _detailStack.value.map { page ->
                        if (page.browseId != playlist.browseId || page.songs !is UiState.Success) {
                            page
                        } else {
                            page.copy(songs = UiState.Success(reordered.withArtwork(page.thumbnailUrl)))
                        }
                    }
                    onResult(true)
                },
                onFailure = { onResult(false) },
            )
        }
    }

    fun deletePlaylist(playlist: UserPlaylist) {
        if (playlist.isOnDevice) {
            dev.auden.library.LocalPlaylists.delete(playlist.playlistId)
            _detailStack.value = _detailStack.value.filterNot { it.browseId == playlist.browseId }
            navigator.onDetailStackShrunk(_detailStack.value.size)
            return
        }
        if (!requireSignIn()) return
        viewModelScope.launch {
            YtMusicRepository.deletePlaylist(playlist.playlistId).fold(
                onSuccess = {
                    _playlists.value = _playlists.value
                        .filterNot { it.playlistId == playlist.playlistId }
                    // The card in the library tab, which is the surface the
                    // deletion was almost certainly ordered from — and which the
                    // re-fetch that used to stand in for this left in place; see
                    // [editPlaylistShelf].
                    editPlaylistShelf { items ->
                        items.filterNot { it.browseId == playlist.browseId }
                    }
                    // Its page may be the one open; a deleted playlist has
                    // nothing left to show.
                    _detailStack.value = _detailStack.value
                        .filterNot { it.browseId == playlist.browseId }
                    navigator.onDetailStackShrunk(_detailStack.value.size)
                    libraryStale = true
                },
                onFailure = {},
            )
        }
    }

    /**
     * Whether [browseId] is a playlist this account can be asked to edit.
     *
     * Only ever yes for a playlist [playlistOwned] has confirmed the account
     * made. "In this account's library" is not the same thing and cannot stand
     * in for it: `FEmusic_liked_playlists` lists a playlist saved from someone
     * else in exactly the shape it lists one this account created, so a lookup
     * in [playlists] alone called a stranger's playlist editable and the menus
     * offered Rename and Delete on it — neither of which YouTube would have
     * honoured.
     *
     * Strict rather than permissive-until-proven, so that every surface gives
     * the same answer for the same playlist. The permissive version was right on
     * a playlist's own page — where the page load supplies the answer — and
     * wrong on a card until that page had been opened once, which is a menu that
     * changes its mind about what a playlist is depending on where it is held.
     */
    fun editablePlaylist(browseId: String?): UserPlaylist? {
        if (browseId != null && browseId.startsWith("local:playlist:")) {
            // An album the library keeps is not a playlist: no rename, reorder, delete or filing into it.
            return dev.auden.library.LocalPlaylists.asUserPlaylist(browseId.removePrefix("local:playlist:"))
                ?.takeIf { dev.auden.library.LocalPlaylists.get(it.playlistId)?.isRealPlaylist != false }
        }
        if (browseId == null || _playlistOwned.value[browseId] != true) return null
        return _playlists.value.firstOrNull { it.browseId == browseId }
    }

    /**
     * Which playlists in this account's library the account actually made, by
     * browse id — see
     * [com.music.bitchord.data.innertube.InnertubeParser.parsePlaylistOwned].
     * An id absent from the map is one nothing has asked about yet, which is not
     * the same as a no.
     *
     * Observable, because the answer routinely arrives after whatever wanted it
     * is already on screen: a card's menu opens with nothing fetched, and the
     * rows that depend on this appear as [resolvePlaylistOwnership] answers.
     */
    private val _playlistOwned = MutableStateFlow<Map<String, Boolean>>(emptyMap())
    val playlistOwned: StateFlow<Map<String, Boolean>> = _playlistOwned.asStateFlow()

    /**
     * Finds out who made the playlist at [browseId], if it isn't already known.
     *
     * Only the playlist's own page states this, so a surface that has no page —
     * a card in the library, a search result — has to ask for one. Which is why
     * this is on demand rather than swept up front: the alternative is a request
     * per playlist every time the library loads, for a question most of them
     * will never be asked.
     *
     * Silent about anything that isn't a playlist in this account's library.
     * Nothing else can be renamed or deleted whatever the answer, so asking
     * would be a request spent to rule out what was never on offer.
     */
    fun resolvePlaylistOwnership(browseId: String?) {
        if (!_signedIn.value || browseId == null) return
        if (browseId in _playlistOwned.value || browseId in ownershipInFlight) return
        if (_playlists.value.none { it.browseId == browseId }) return
        ownershipInFlight += browseId
        viewModelScope.launch {
            YtMusicRepository.playlistOwned(browseId).onSuccess { owned ->
                if (owned != null) setPlaylistOwned(browseId, owned)
            }
            // Released either way. A failed lookup that stayed marked would
            // never be retried, leaving Rename off the user's own playlist for
            // the rest of the session over one dropped request.
            ownershipInFlight -= browseId
        }
    }

    /** Guards against a second lookup while the first is still out. */
    private val ownershipInFlight = mutableSetOf<String>()

    private fun setPlaylistOwned(browseId: String, owned: Boolean) {
        _playlistOwned.value = _playlistOwned.value + (browseId to owned)
    }


    /**
     * Guards every account write. All of them are signed-in-only, and the UI
     * hides them for guests — this is the backstop for a session that expired
     * between the menu opening and the tap.
     */
    private fun requireSignIn(): Boolean = _signedIn.value

    /**
     * Whether the library needs re-fetching. Set by every write above and
     * acted on when the tab is next opened: rearranging a page under whoever is
     * reading it is worse than showing it a moment out of date.
     */
    private var libraryStale = false

    /** Call when the library tab becomes visible. */
    /** A pull on the Library: its playlists read again, and the account's side refreshed where there is one. */
    fun refreshLibraryPage() {
        loadPlaylists()
        refresh(Feed.LIBRARY)
    }

    fun onLibraryShown() {
        loadPlaylists()
        if (!libraryStale) return
        libraryStale = false
        if (_library.value is UiState.Success) refresh(Feed.LIBRARY)
    }

    init {
        backfillAlbumTracklists()
        refreshLocalHome()
        // A playlist made, renamed or emptied changes the playlists shelf.
        viewModelScope.launch {
            dev.auden.library.LocalPlaylists.playlists.drop(1).collect { refreshLocalHome() }
        }
        // A change of profile, of its sources or of the connection that changes what is listed: make it again. What is
        // already queued or playing is left alone.
        viewModelScope.launch {
            dev.auden.profile.Profiles.flowOf { listOf(it.homeUsesSources, it.searchUsesSources, it.libraryUsesSources, it.recommendOnlyHere, it.usesSources) }
                .drop(1)
                .collect {
                    loadHome()
                    loadLibrary()
                    if (searchSubmitted) runSearch()
                }
        }
        // A change of mode changes whether the cache is music: an open page of this device is listed again.
        viewModelScope.launch {
            dev.auden.profile.Profiles.flowOf { it.usesSources }.drop(1).collect {
                _detailStack.value.map { it.browseId }.filter { it.startsWith("local:") }.forEach(::reloadLocalDetail)
            }
        }
        startSearchPipeline()
        startSuggestPipeline()
        startTypeaheadMediaPipeline()
        // Under the first page of the first-run setup its answers would each lay the app out again over the video.
        if (StartCover.isOpening) {
            viewModelScope.launch {
                StartCover.awaitOpening()
                loadHome()
            }
        } else {
            loadHome()
        }
        // Explore waits for its tab (see [onExploreShown]): its category list
        // and the dozen-odd artwork browses after it went out at launch with
        // Home's own requests, to the same host, for a page not yet opened.
        if (_signedIn.value) {
            // The account's library is no longer read at launch: Auden's library is its own, and what a service holds
            // comes in by hand from "Transfer your music". (The TV still opens it, see TvLibraryScreen.)
            loadAccount()
            loadPlaylists()
        }
        viewModelScope.launch {
            BoundedContextRequests.snapshot.collect { snapshot ->
                snapshot?.let(::applyBoundedContextSnapshot)
            }
        }
        viewModelScope.launch {
            com.music.bitchord.data.local.LocalMusicSettings.rules.drop(1).collect {
                if (_detailStack.value.any { page -> page.browseId == "local:all" }) {
                    reloadLocalDetail("local:all")
                }
            }
        }
        viewModelScope.launch {
            // Emptied from Settings while the folder sits open underneath.
            AudioCache.contentsChanged.drop(1).collect {
                if (_detailStack.value.any { page -> page.browseId == CACHE_FOLDER_BROWSE_ID }) {
                    reloadLocalDetail(CACHE_FOLDER_BROWSE_ID)
                }
            }
        }
        viewModelScope.launch {
            AppSettings.webdavUrl.drop(1).collect {
                reloadRemoteDetail(com.music.bitchord.data.webdav.WebDavConfig.BROWSE_ID)
            }
        }
        viewModelScope.launch {
            combine(
                AppSettings.smbHost,
                AppSettings.smbShare,
                AppSettings.smbBasePath,
                AppSettings.smbUsername,
                AppSettings.smbPassword,
            ) { fields -> fields.toList() }
                .drop(1)
                .debounce(300)
                .collect { reloadRemoteDetail(com.music.bitchord.data.smb.SmbConfig.BROWSE_ID) }
        }
        viewModelScope.launch {
            // A leftover APK only means "Install Now" for the session that
            // downloaded it — see AppUpdateChecker.clearCache.
            AppUpdateChecker.clearCache(getApplication())
            AppUpdateChecker.check()
        }
    }

    /** Call when the home tab becomes visible: what has been played since is on the shelves again. */
    fun onHomeShown() {
        refreshLocalHome()
    }

    private fun loadAccount() {
        val identity = listenerKey()
        viewModelScope.launch {
            val account = YtMusicRepository.account().getOrNull()
            if (identity != listenerKey()) return@launch
            _account.value = account
            // A channel picked in the in-app browser arrives as ids and nothing
            // else — the page's `ytcfg` never says what the channel is called.
            // The account menu, asked *as* that channel, answers with its name,
            // which is what the settings row needs to show.
            if (account != null && _selectedChannelKey.value != null) {
                _selectedChannelName.value = account.name
                val accountId = _activeAccountId.value
                val profileId = _activeProfileId.value
                val session = accountId?.let { id -> authStore.sessions.firstOrNull { it.accountId == id } }
                val updated = session?.let { saved -> saved.copy(
                    name = account.name, email = account.email,
                    profiles = saved.profiles.map { profile ->
                        if (profile.profileId == profileId) profile.copy(
                            name = account.name, handle = account.email, avatar = account.thumbnailUrl,
                        ) else profile
                    },
                ) }
                if (updated != null) {
                    authStore.upsertSession(updated, activate = false)
                    _googleAccounts.value = authStore.sessions
                }
            }
        }
    }

    /**
     * A feed that can be pulled down to refresh. Tracked per feed rather than
     * as one flag: a pull on Library while Home is still refreshing in the
     * background shouldn't leave the wrong tab showing a loader.
     */
    enum class Feed { HOME, EXPLORE, LIBRARY }

    private val _refreshing = MutableStateFlow(emptySet<Feed>())
    val refreshing: StateFlow<Set<Feed>> = _refreshing.asStateFlow()

    /**
     * Re-fetches [feed] in place. Unlike the `load*` entry points this leaves
     * the current content on screen rather than dropping back to the loading
     * state — a refresh that swapped the page for a spinner would be a worse
     * experience than the stale content it replaces.
     */
    fun refresh(feed: Feed) {
        if (feed in _refreshing.value) return
        if (feed == Feed.LIBRARY && !_signedIn.value) return
        val identity = listenerKey()
        _refreshing.value = _refreshing.value + feed
        viewModelScope.launch {
            when (feed) {
                Feed.HOME -> refreshHome(identity)
                Feed.EXPLORE -> fetchExplore()
                Feed.LIBRARY -> fetchLibrary(identity)
            }
            _refreshing.value = _refreshing.value - feed
        }
    }

    fun loadExplore() {
        exploreRequested = true
        _explore.value = UiState.Loading
        viewModelScope.launch { fetchExplore() }
    }

    private var exploreRequested = false

    /** Call when the Explore tab becomes visible; loads it the first time. */
    fun onExploreShown() {
        if (!exploreRequested) loadExplore()
    }

    private suspend fun fetchExplore() {
        val state = YtMusicRepository.moodAndGenres().fold(
            onSuccess = { sections ->
                if (sections.isEmpty()) {
                    UiState.Error(text(R.string.nothing_to_explore))
                } else {
                    UiState.Success(sections)
                }
            },
            onFailure = { UiState.Error(it.friendly()) },
        )
        _explore.value = state
        (state as? UiState.Success)?.data?.let(::loadMoodGenreArtwork)
    }

    /**
     * Category buttons do not carry thumbnails themselves. Resolve a small
     * number at a time from the shelves they open, so the grid gains real art
     * without saturating the browse client or delaying the category list.
     */
    private fun loadMoodGenreArtwork(sections: List<MoodGenreSection>) {
        viewModelScope.launch {
            val limiter = Semaphore(4)
            coroutineScope {
                sections.flatMap(MoodGenreSection::items).forEach { item ->
                    launch {
                        val artwork = limiter.withPermit {
                            YtMusicRepository.moodGenreArtwork(item.browseId, item.params).getOrNull()
                        } ?: return@launch
                        val current = (_explore.value as? UiState.Success)?.data ?: return@launch
                        _explore.value = UiState.Success(current.map { section ->
                            section.copy(items = section.items.map { currentItem ->
                                if (currentItem.browseId == item.browseId && currentItem.params == item.params) {
                                    currentItem.copy(thumbnailUrl = artwork)
                                } else {
                                    currentItem
                                }
                            })
                        })
                    }
                }
            }
        }
    }

    fun openMoodGenre(item: MoodGenre) {
        _selectedMoodGenre.value = item
        _moodGenreShelves.value = UiState.Loading
        viewModelScope.launch {
            _moodGenreShelves.value = YtMusicRepository.moodGenreShelves(item.browseId, item.params).fold(
                onSuccess = { shelves ->
                    if (shelves.isEmpty()) UiState.Error(text(R.string.nothing_to_explore))
                    else UiState.Success(shelves)
                },
                onFailure = { UiState.Error(it.friendly()) },
            )
        }
    }

    fun closeMoodGenre(): Boolean {
        if (_selectedMoodGenre.value == null) return false
        _selectedMoodGenre.value = null
        return true
    }

    /** Tapping a tab should leave any pushed page behind. */
    fun clearDetail() {
        if (_detailStack.value.isNotEmpty()) _detailStack.value = emptyList()
        navigator.onDetailStackShrunk(0)
    }

    fun loadHome() {
        if (!remoteFeedEnabled || !dev.auden.profile.Profiles.answers.homeUsesSources) {
            // The phone's Home is the device's own: no feed is read from YouTube Music or any account.
            homeContinuation = null
            _homePendingShelves.value = 0
            if (_home.value !is UiState.Success) _home.value = UiState.Loading
            loadTopPicks(listenerKey(), rebuild = false)
            loadTasteShelves()
            return
        }
        val identity = listenerKey()
        val generation = homeLoadGeneration.incrementAndGet()
        _home.value = UiState.Loading
        homeContinuation = null
        homeSeenTitles.clear()
        _homeLoadingMore.value = false
        _homeRecentlyPlayedLoading.value = false
        // The core feed plus one browse per supplement. Recently played is left
        // out: it has its own skeleton at the head of the page rather than the
        // one at the tail.
        _homePendingShelves.value = 1 + YtMusicRepository.HOME_SUPPLEMENT_BROWSE_IDS.size
        loadTopPicks(identity, rebuild = false)
        loadTasteShelves()
        viewModelScope.launch {
            launch {
                try {
                    YtMusicRepository.home()
                        .onSuccess { feed ->
                            if (!isCurrentHomeLoad(identity, generation)) return@onSuccess
                            homeContinuation = feed.continuation
                            publishHomeShelves(feed.shelves)
                        }
                        .onFailure { failure ->
                            if (isCurrentHomeLoad(identity, generation) && _home.value !is UiState.Success) {
                                _home.value = UiState.Error(failure.friendly())
                            }
                        }
                } finally {
                    homeShelfRequestSettled(identity, generation)
                }
            }
            YtMusicRepository.HOME_SUPPLEMENT_BROWSE_IDS.forEach { browseId ->
                launch {
                    try {
                        YtMusicRepository.homeSupplement(browseId).onSuccess { shelves ->
                            if (isCurrentHomeLoad(identity, generation)) publishHomeShelves(shelves)
                        }
                    } finally {
                        homeShelfRequestSettled(identity, generation)
                    }
                }
            }
        }
    }

    /**
     * Puts the Top Picks row on screen. A row lasts one hour of the clock —
     * 3:00 to 4:00, not sixty minutes from whenever it was first built — and
     * the first open in a new hour builds the next one. Until that's ready the
     * last row stays up, so Home never waits on it; within the hour an open
     * makes no requests for it at all. [rebuild] builds one regardless.
     */
    private fun loadTopPicks(identity: String?, rebuild: Boolean) {
        topPicksJob?.cancel()
        topPicksJob = viewModelScope.launch {
            // The lists Auden makes each day from what is played here: shown the moment they are known (yesterday's
            // while today's are made), made again at most once a day.
            _topPicksLoading.value = _topPicks.value == null && GeneratedMixes.mixes.value.isEmpty()
            GeneratedMixes.reshuffle()
            val kept = GeneratedMixes.picks()
            if (kept.isNotEmpty()) _topPicks.value = kept
            runCatching { GeneratedMixes.ensureToday(getApplication(), forced = rebuild) }
            _topPicks.value = GeneratedMixes.picks()
            _topPicksLoading.value = false
            StartCover.awaitSetup()
            // With Home settled: the next edition of every list, and its covers, made while the app is open.
            viewModelScope.launch {
                delay(20_000)
                runCatching { GeneratedMixes.stageNext(getApplication()) }
            }
        }
    }

    /** The hour the row on screen was built in, e.g. `2026-10-21T15`. */
    private var topPicksSlotShown: String? = null

    /**
     * Called when the app comes back to the foreground: if the clock has
     * crossed into a new hour since the row on screen was built, build the
     * next one. A no-op otherwise, and while one is building.
     */
    fun refreshTopPicksIfStale() {
        if (topPicksJob?.isActive == true) return
        if (topPicksSlotShown == null || topPicksSlotShown == topPicksSlot()) return
        loadTopPicks(listenerKey(), rebuild = false)
    }

    /** Which hour of the clock [now] falls in: the date and the hour, 00 to 23. */
    private fun topPicksSlot(now: LocalDateTime = LocalDateTime.now()): String =
        "${now.toLocalDate()}T%02d".format(now.hour)

    /**
     * One of the parallel first-page requests has finished. Ignored once a newer
     * load has taken over, which has already reset the count for its own fan-out.
     */
    private fun homeShelfRequestSettled(identity: String?, generation: Long) {
        if (!isCurrentHomeLoad(identity, generation)) return
        _homePendingShelves.value = (_homePendingShelves.value - 1).coerceAtLeast(0)
    }

    private fun isCurrentHomeLoad(identity: String?, generation: Long) =
        identity == listenerKey() && generation == homeLoadGeneration.get()

    private fun publishHomeShelves(shelves: List<HomeShelf>, prepend: Boolean = false) {
        val existing = (_home.value as? UiState.Success)?.data.orEmpty()
        if (prepend) {
            // YouTube's core home can also contain a stale "Recently played"
            // shelf. The dedicated history endpoint wins and replaces it.
            val replacing = shelves.map { it.title.lowercase(Locale.ROOT) }.toSet()
            homeSeenTitles.addAll(replacing)
            _home.value = UiState.Success(shelves + existing.filterNot {
                it.title.lowercase(Locale.ROOT) in replacing
            })
            return
        }
        val added = shelves.withoutRepeatsOf(existing)
            .filter { homeSeenTitles.add(it.title.lowercase(Locale.ROOT)) }
        if (added.isNotEmpty()) _home.value = UiState.Success(existing + added)
    }

    /** Refreshes the core feed without blanking the current Play page first. */
    private suspend fun refreshHome(identity: String?) = coroutineScope {
        if (!remoteFeedEnabled || !dev.auden.profile.Profiles.answers.homeUsesSources) {
            refreshLocalHome()
            if (topPicksJob?.isActive != true) loadTopPicks(identity, rebuild = false)
            loadTasteShelves()
            return@coroutineScope
        }
        // Top Picks keeps to its hour; a pull refreshes the feed, not the
        // picks, unless the hour has already turned over.
        if (topPicksJob?.isActive != true) loadTopPicks(identity, rebuild = false)
        loadTasteShelves()
        YtMusicRepository.home().onSuccess { feed ->
            if (identity != listenerKey()) return@onSuccess
            homeContinuation = feed.continuation
            homeSeenTitles.clear()
            val shelves = feed.shelves.withoutRepeatsOf(emptyList())
                .filter { homeSeenTitles.add(it.title.lowercase(Locale.ROOT)) }
            if (shelves.isNotEmpty()) _home.value = UiState.Success(shelves)
        }
    }

    /**
     * Called as the Home list nears its end. A no-op while a page is already
     * in flight, once the feed is exhausted, or before the first page has
     * loaded — [homeContinuation] covers all three by construction.
     */
    fun loadMoreHome() {
        val token = homeContinuation ?: return
        if (_homeLoadingMore.value) return
        val identity = listenerKey()
        _homeLoadingMore.value = true
        viewModelScope.launch {
            YtMusicRepository.moreHome(token).onSuccess { feed ->
                if (identity == listenerKey()) {
                    val existing = (_home.value as? UiState.Success)?.data ?: emptyList()
                    val added = feed.shelves.withoutRepeatsOf(existing)
                        .filter { homeSeenTitles.add(it.title.lowercase(Locale.ROOT)) }
                    // A page with nothing new signals the feed has looped back on
                    // itself rather than run dry with a token still attached —
                    // treat it the same as exhausted so scrolling can't spin here.
                    homeContinuation = feed.continuation.takeIf { added.isNotEmpty() }
                    if (added.isNotEmpty()) _home.value = UiState.Success(existing + added)
                }
            }
            if (identity == listenerKey()) _homeLoadingMore.value = false
        }
    }

    fun loadLibrary() {
        // Offline the Library is what is on the device; the account's own is read again on reconnecting.
        if (!_signedIn.value || !dev.auden.profile.Profiles.answers.libraryUsesSources) return
        val identity = listenerKey()
        _library.value = UiState.Loading
        viewModelScope.launch { fetchLibrary(identity) }
    }

    private suspend fun fetchLibrary(identity: String?) {
        val next = YtMusicRepository.library().fold(
            onSuccess = { page ->
                // Liked Music is published with just its first page on the tab;
                // the rest of the collection is synced into LikeState here, in
                // this ViewModel's scope, so it is cancelled with the screen and
                // a liked track past the first page still reads as liked.
                page.likedContinuation?.let { token -> syncLikedMusic(identity, token) }
                if (page.isEmpty) UiState.Error(text(R.string.library_empty))
                else UiState.Success(page.copy(likedContinuation = null))
            },
            onFailure = { UiState.Error(it.friendly()) },
        )
        if (identity == listenerKey()) _library.value = next
    }

    /**
     * Follows Liked Music's continuation chain to exhaustion, seeding each
     * page's ids into [LikeState] so every liked track reads as liked.
     *
     * Scoped to [viewModelScope] — a re-fetch of the library cancels and
     * replaces it, and it dies with the screen. It only ever seeds ids, never
     * retaining the full songs for pages already behind the tab.
     *
     * [identity] is the listener this token belongs to, checked before every
     * page: [LikeState] is a single shared map, not scoped per account, so a
     * sync still in flight when the listener switches must stop rather than
     * go on seeding the old account's likes into the new one's session.
     */
    private fun syncLikedMusic(identity: String?, token: String) {
        likedSyncJob?.cancel()
        likedSyncJob = viewModelScope.launch {
            YtMusicRepository.syncLikedMusic(token) { next ->
                if (identity != listenerKey()) null else YtMusicRepository.moreSongs(next).getOrNull()
            }
        }
    }

    /**
     * The account's listening history.
     *
     * Loaded on each visit rather than cached: it is a page whose whole subject
     * is what happened most recently, and one that opened showing the state it
     * was in last time would be answering a different question. Guests get the
     * signed-out message straight away, since there is no account to have a
     * history on.
     */
    fun loadHistory() {
        _history.value = UiState.Loading
        viewModelScope.launch {
            // What this device has played, most recent first: the app's own listening record, not an account's. It
            // keeps when each song was last played, not every play, so a song appears once.
            val played = runCatching { ListeningStats.heardTracks() }.getOrNull().orEmpty()
                .filter { it.title.isNotBlank() && it.last > 0L }
                .sortedByDescending { it.last }
                .take(HISTORY_LIMIT)
                .map { entry ->
                    Song(
                        videoId = entry.id, title = entry.title, artist = entry.artist, thumbnailUrl = entry.art,
                        albumName = entry.album, artistId = entry.artistId,
                        localUri = entry.id.takeIf { it.startsWith("content://") || it.startsWith("file://") },
                    )
                }
            _history.value = if (played.isEmpty()) UiState.Error(text(R.string.history_empty)) else UiState.Success(played)
        }
    }

    /** Removes a track from the account's listening history via its feedback token. Optimistically removes it from the in-memory list on success; leaves the list untouched on failure. */
    fun removeFromHistory(token: String, onSuccess: () -> Unit = {}, onFailure: (Throwable) -> Unit = {}) {
        viewModelScope.launch {
            YtMusicRepository.removeFromHistory(token).onSuccess {
                // Optimistically remove only the first entry whose feedbackToken matches, so the list updates immediately without a loading flash
                val current = _history.value
                if (current is UiState.Success) {
                    _history.value = current.copy(data = current.data.filterNot { it.feedbackToken == token })
                }
                // Invalidate the in-memory history cache so the next load fetches fresh data from YouTube
                YtMusicRepository.invalidateHistoryCache()
                onSuccess()
            }.onFailure {
                // Keep the existing history list untouched — do NOT replace it with an error
                Log.w("BitChord", "removeFromHistory failed: ${it.message}")
                onFailure(it)
            }
        }
    }

    /** Recent searches, kept on device as rich entity records. */
    // Where search has no source music and the profile hides what cannot be played, only what can stays in the list.
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val searchHistory: StateFlow<List<SearchHistoryEntity>> =
        // The mode is followed too: what counts as on the phone differs between them.
        combine(SearchHistory.recent, dev.auden.profile.Profiles.flowOf { (!it.searchUsesSources && it.hidesHere) to it.usesSources }) { recent, mode -> recent to mode.first }
            .mapLatest { (recent, offline) ->
                if (offline) {
                    runCatching { dev.auden.offline.OfflineSearch.playable(getApplication(), recent) }.getOrDefault(recent)
                } else {
                    recent
                }
            }
            .stateIn(viewModelScope, SharingStarted.Eagerly, SearchHistory.recent.value)

    /**
     * Records a full entity payload in the history — used when the user taps
     * a suggestion, result row, or typeahead card so the recents list shows
     * real artwork and metadata instead of raw text.
     */
    fun recordEntity(entity: SearchHistoryEntity) = SearchHistory.record(entity)

    /**
     * Records a track entity from a search hit.
     * Checks _typeaheadResults first (live media while typing), then _results
     * (committed search). Falls back to recording the raw query if no song data
     * is available.
     */
    fun recordSearch() {
        val q = _query.value.trim()
        if (q.isEmpty()) return
        // Prefer typeahead results — they are live and always available while typing.
        val fromTypeahead = _typeaheadResults.value.firstOrNull {
            it is SearchResult.TopTrack || it is SearchResult.Track
        }
        if (fromTypeahead is SearchResult.Track) {
            recordEntity(SearchHistoryEntity(
                id = fromTypeahead.song.videoId,
                title = fromTypeahead.song.title,
                subtitle = listOfNotNull(fromTypeahead.song.artist).joinToString(" · "),
                artworkUrl = fromTypeahead.song.thumbnailUrl,
                entityType = EntityType.TRACK,
            ))
            return
        }
        if (fromTypeahead is SearchResult.TopTrack) {
            recordEntity(SearchHistoryEntity(
                id = fromTypeahead.song.videoId,
                title = fromTypeahead.song.title,
                subtitle = listOfNotNull(fromTypeahead.song.artist).joinToString(" · "),
                artworkUrl = fromTypeahead.song.thumbnailUrl,
                entityType = EntityType.TRACK,
            ))
            return
        }
        // Fall back to committed search results.
        val topResult = (_results.value as? UiState.Success)?.data?.firstOrNull {
            it is SearchResult.TopTrack || it is SearchResult.Track
        }
        if (topResult is SearchResult.Track) {
            recordEntity(SearchHistoryEntity(
                id = topResult.song.videoId,
                title = topResult.song.title,
                subtitle = listOfNotNull(topResult.song.artist).joinToString(" · "),
                artworkUrl = topResult.song.thumbnailUrl,
                entityType = EntityType.TRACK,
            ))
        } else if (topResult is SearchResult.TopTrack) {
            recordEntity(SearchHistoryEntity(
                id = topResult.song.videoId,
                title = topResult.song.title,
                subtitle = listOfNotNull(topResult.song.artist).joinToString(" · "),
                artworkUrl = topResult.song.thumbnailUrl,
                entityType = EntityType.TRACK,
            ))
        } else {
            // Fallback: record as a raw-text entity for backwards compatibility
            recordEntity(SearchHistoryEntity(
                id = "q:$q",
                title = q,
                subtitle = "",
                artworkUrl = null,
                entityType = EntityType.TRACK,
            ))
        }
    }

    /**
     * Runs a term the user picked out of a list rather than typed — a recent
     * search, or one of [suggestions] — and floats it to the top of the
     * history. Picking is as deliberate as submitting, so it searches on the
     * spot.
     *
     * Recording happens downstream via [recordSearch] when the user actually
     * interacts with a result (taps a song, album, or artist card), which
     * ensures the saved entity carries real artwork and metadata instead of
     * a blank placeholder.
     */
    fun searchFor(term: String) {
        _query.value = term
        searchSubmitted = true
        _suggestions.value = emptyList()
        _typeaheadResults.value = emptyList()
        // Picking a suggestion or history item is deliberate, but it must NOT
        // pollute the user's YTMusic server-side search history — only an
        // explicit keyboard submission should do that.  Use the anonymous
        // endpoint so YouTube does not log this query against the account.
        runSearch(anonymous = true)
    }

    fun removeSearch(id: String) = SearchHistory.remove(id)

    fun clearSearchHistory() = SearchHistory.clear()

    fun onQueryChange(newValue: String) {
        _query.value = newValue
        if (newValue.isBlank()) {
            searchSubmitted = false
            _suggestions.value = emptyList()
            _typeaheadResults.value = emptyList()
            _results.value = null
            addonSearchJob?.cancel()
            _addonResults.value = null
            // The list is about to switch from search results to recent
            // searches (or the empty state) — without this it can keep
            // whatever scroll offset the results list was left at, landing
            // the new, much shorter list somewhere other than the top.
            _searchScrollReset.value += 1
            return
        }
        // Reset the submission gate so typeahead pipelines fire again.
        searchSubmitted = false
        // The Library source answers from the device on every keystroke (see
        // [libraryResults]); YouTube's completions have nothing to add to it.
        if (_searchSource.value != SearchSource.YOUTUBE) return
        // While typing, surface text completions — the pipeline already feeds
        // them through [suggestRequests] and publishes results via typeahead.
        suggestRequests.tryEmit(newValue)
    }

    /**
     * Commits the current query text: clears suggestions/typeahead, runs the
     * full search, and records the term in history for future recall.
     */
    fun submitSearch() {
        val q = _query.value.trim()
        if (q.isEmpty() || _searchSource.value == SearchSource.LIBRARY) return
        searchSubmitted = true
        _suggestions.value = emptyList()
        _typeaheadResults.value = emptyList()
        if (_searchSource.value == SearchSource.ADDONS && dev.auden.profile.Profiles.answers.searchUsesSources) {
            runAddonSearch(q)
            return
        }
        // Anonymous like every other search: a search is a catalogue read, and
        // the signed call existed only to write the term into the account's
        // YouTube history.
        runSearch(anonymous = true)
    }

    /**
     * Asks every enabled addon for [q] in parallel. A slow or failing addon
     * only costs its own rows; the list is the rest of them, round-robin so
     * no single catalogue buries the others.
     */
    private fun runAddonSearch(q: String) {
        SearchHistory.recordAddonQuery(q)
        addonSearchJob?.cancel()
        _searchScrollReset.value += 1
        // Every enabled addon, including ones the connection's quality setting
        // skips for playback: their rows are still worth seeing, and the
        // search page dims them and says why on a tap — see `isBlocked` there.
        val addons = SourceRegistry.active().filterIsInstance<AddonSource>()
        if (addons.isEmpty()) {
            _addonResults.value = UiState.Error(text(R.string.search_addons_none))
            return
        }
        _addonResults.value = UiState.Loading
        addonSearchJob = viewModelScope.launch {
            val perAddon = coroutineScope {
                addons.map { addon ->
                    async {
                        withTimeoutOrNull(ADDON_SEARCH_TIMEOUT_MS) {
                            runCatching { addon.search(q, limit = ADDON_SEARCH_LIMIT) }.getOrDefault(emptyList())
                        } ?: emptyList()
                    }
                }.map { it.await() }
            }
            val merged = buildList {
                val longest = perAddon.maxOfOrNull { it.size } ?: 0
                for (i in 0 until longest) perAddon.forEach { rows -> rows.getOrNull(i)?.let(::add) }
            }
            _addonResults.value = UiState.Success(merged)
        }
    }

    /**
     * Points the Search tab at YouTube Music or at the Local Music folder.
     *
     * The query carries over: whatever is in the field is answered again by
     * the source just picked, so flipping is a way to compare the two rather
     * than a reset.
     */
    fun setSearchSource(source: SearchSource) {
        if (_searchSource.value == source) return
        _searchSource.value = source
        _suggestions.value = emptyList()
        _typeaheadResults.value = emptyList()
        _searchScrollReset.value += 1
        when (source) {
            SearchSource.LIBRARY -> loadLibrarySongs()
            SearchSource.YOUTUBE -> submitSearch()
            SearchSource.ADDONS -> if (_query.value.isNotBlank()) submitSearch()
        }
    }

    /**
     * Reads the Local Music folder for the Library source. Re-read on every
     * switch to it, so files added since — or a permission granted since —
     * are in the next answer; the last list stays up meanwhile.
     */
    fun loadLibrarySongs() {
        viewModelScope.launch {
            val context = getApplication<Application>()
            _librarySongs.value = if (!LocalMediaRepository.hasStoragePermission(context)) {
                UiState.Error(text(R.string.storage_required_read))
            } else {
                runCatching { LocalMediaRepository.getLocalMusic(context) }.fold(
                    onSuccess = { songs ->
                        if (songs.isEmpty()) UiState.Error(text(R.string.no_local_audio_found))
                        else UiState.Success(songs)
                    },
                    onFailure = { UiState.Error(text(R.string.no_local_audio_found)) },
                )
            }
        }
    }

    fun onFilterChange(value: SearchFilter) {
        if (_filter.value == value) return
        _filter.value = value
        searchSubmitted = true
        runSearch()
    }

    /**
     * A search asked for, as a request the pipeline below decides what to do
     * with.
     *
     * [requestId] is what makes a late answer harmless: a response is only
     * written to the screen if its id is still the newest one asked for.
     */
    private data class SearchRequest(
        val query: String,
        val filter: SearchFilter,
        val requestId: Long,
        val anonymous: Boolean = true,
    )

    private fun cacheKey(query: String, filter: SearchFilter) = "${filter.name}:$query"

    /**
     * The results of the longest earlier query this one starts with — near
     * enough to leave up while the narrower search runs.
     */
    private fun prefixMatch(query: String, filter: SearchFilter): List<SearchResult>? {
        val prefix = "${filter.name}:"
        return searchCache.snapshot()
            .filterKeys { it.startsWith(prefix) && query.startsWith(it.removePrefix(prefix), true) }
            .maxByOrNull { it.key.length }
            ?.value
            ?.rows
    }

    private fun runSearch(anonymous: Boolean = true) {
        val query = _query.value
        if (query.isBlank()) {
            // Nothing in flight can still be waiting to overwrite this: the
            // id it would be checked against has already moved past it.
            newestRequestId.incrementAndGet()
            searchSession = null
            _searchLoadingMore.value = false
            _results.value = null
            return
        }
        val id = newestRequestId.incrementAndGet()
        _searchScrollReset.value += 1
        searchSession = null
        _searchLoadingMore.value = false
        searchRequests.tryEmit(SearchRequest(query, _filter.value, id, anonymous))
    }

    /**
     * The search pipeline, started once and left running for the lifetime of
     * the view model.
     *
     * The point of it being one long-lived collector is that a new search no
     * longer cancels the request before it out of a fresh coroutine.
     * Cancelling a call mid-flight tears down its socket, and on a pooled HTTP
     * client that is felt by whatever picks that connection up next — which is
     * how one search could end in "Software caused connection abort" for a
     * request that was never itself in any trouble.
     *
     * There is no debounce here any more, and nothing to absorb: a search is
     * only ever asked for by a deliberate act — the search button, a
     * suggestion or history row, a filter tab — so the request that arrives is
     * already the one the user meant, and making them wait out a timer for it
     * would be a delay with nothing behind it. Typing asks
     * [startSuggestPipeline] for completions instead and leaves the results
     * alone.
     */
    private fun startSearchPipeline() = viewModelScope.launch {
        searchRequests
            .collectLatest { request ->
                // With no source music (offline, Local, or search set to the device) the same search is answered from what
                // is on the phone: downloads, the device's own music and the songs in the cache. See
                // [dev.auden.offline.OfflineSearch].
                if (!dev.auden.profile.Profiles.answers.searchUsesSources) {
                    searchSession = null
                    _searchLoadingMore.value = false
                    val rows = runCatching {
                        dev.auden.offline.OfflineSearch.search(getApplication(), request.query, request.filter)
                    }.getOrDefault(emptyList())
                    if (request.requestId != newestRequestId.get()) return@collectLatest
                    _results.value = if (rows.isEmpty()) UiState.Error(text(R.string.no_results)) else UiState.Success(rows)
                    return@collectLatest
                }
                val key = cacheKey(request.query, request.filter)
                // Something to look at immediately: the exact answer if this
                // query has been run before, otherwise the closest earlier
                // one. Only fall back to a spinner with neither.
                val exact = searchCache.get(key)
                val cached = exact?.rows ?: prefixMatch(request.query, request.filter)
                _results.value = cached?.let { UiState.Success(it) } ?: UiState.Loading
                // A signed search would still have to reach the server even
                // when an anonymous lookup cached the same query. Every search
                // is anonymous now, so a cached answer is the answer.
                if (exact != null && request.anonymous) {
                    searchSession = SearchSession(key, request.requestId, request.filter, exact.continuation)
                    return@collectLatest
                }

                // Search is YouTube's alone. A module is a *substitution*
                // layer, not a catalogue to browse: it never has cover art,
                // radio, related tracks or an album page, so its rows arrived
                // in the results list looking like YouTube's and then behaved
                // nothing like them. Every track found here takes the ordinary
                // YouTube path and is handed to the module at playback time —
                // see [SourceResolver.substituteForYouTube] — which upgrades
                // the ones it holds without any of them having to be a
                // separate row to pick between.
                val result = YtMusicRepository.searchPage(request.query, request.filter, request.anonymous)
                // A search that has been superseded shouldn't land on screen,
                // whether it succeeded or failed.
                if (request.requestId != newestRequestId.get()) return@collectLatest
                val answer = result.fold(
                    onSuccess = { page -> published(page, key, request.requestId) },
                    onFailure = { failure -> UiState.Error(failure.friendly()) },
                )
                _results.value = answer
                // The device's own music and the addons answer the same search, mixed into the list as they arrive.
                if (request.filter == SearchFilter.ALL && answer is UiState.Success) mixInExtras(request, key)
            }
    }

    private var extrasJob: Job? = null

    /**
     * Adds what the device and the enabled addons have for the query to the answer on screen, among its rows by relevance
     * (see [SearchMix]): the search is one list over everything, not a source to pick. The device answers at once, the
     * addons when they do (a slow one is left out); each lands only if this search is still the one on screen.
     */
    private fun mixInExtras(request: SearchRequest, key: String) {
        extrasJob?.cancel()
        extrasJob = viewModelScope.launch {
            val context = getApplication<Application>()
            val device = runCatching { dev.auden.offline.OfflineSearch.forMixing(context, request.query) }
                .getOrDefault(emptyList())
            addExtras(request, key, device)
            val ceiling = AppSettings.ceilingFor(
                wifi = AppSettings.audioQualityWifi.value,
                cellular = AppSettings.audioQualityCellular.value,
                metered = AppSettings.meteredConnection.value,
                override = AppSettings.streamCeilingOverride.value,
            )
            val addons = SourceRegistry.active().filterIsInstance<AddonSource>()
            if (addons.isEmpty()) return@launch
            val found = coroutineScope {
                addons.map { addon ->
                    async {
                        withTimeoutOrNull(EXTRAS_ADDON_TIMEOUT_MS) {
                            runCatching { addon.search(request.query, limit = EXTRAS_PER_SOURCE) }.getOrDefault(emptyList())
                        } ?: emptyList()
                    }
                }.awaitAll()
            }
            // Round-robin, so no one catalogue buries the others; only what this connection would let play.
            val rows = buildList {
                val longest = found.maxOfOrNull { it.size } ?: 0
                for (i in 0 until longest) found.forEach { songs -> songs.getOrNull(i)?.let(::add) }
            }.filter { SourceRegistry.permitsForPlayback(SourceRegistry.parseTrackKey(it.videoId)?.first, ceiling) }
                .map { SearchResult.Track(it) }
            addExtras(request, key, rows)
        }
    }

    private fun addExtras(request: SearchRequest, key: String, extras: List<SearchResult>) {
        val current = (_results.value as? UiState.Success)?.data ?: return
        if (extras.isEmpty() || request.requestId != newestRequestId.get() || _filter.value != SearchFilter.ALL) return
        fun song(s: Song) = s.title.trim().lowercase() + "|" + s.artist.trim().lowercase()
        val seenSongs = current.mapNotNullTo(HashSet()) {
            when (it) {
                is SearchResult.Track -> song(it.song)
                is SearchResult.TopTrack -> song(it.song)
                is SearchResult.Browse -> null
            }
        }
        val seenBrowse = current.mapNotNullTo(HashSet()) {
            (it as? SearchResult.Browse)?.let { b -> b.item.type to b.item.title.trim().lowercase() }
        }
        val fresh = extras.filter {
            when (it) {
                is SearchResult.Track -> seenSongs.add(song(it.song))
                is SearchResult.TopTrack -> seenSongs.add(song(it.song))
                is SearchResult.Browse -> seenBrowse.add(it.item.type to it.item.title.trim().lowercase())
            }
        }.take(EXTRAS_MAX)
        if (fresh.isEmpty()) return
        val merged = com.music.bitchord.data.search.SearchMix.interleave(
            request.query,
            pinned = current.take(1),
            groups = listOf(current.drop(1), fresh),
        )
        _results.value = UiState.Success(merged)
        searchCache.get(key)?.let { searchCache.put(key, it.copy(rows = merged)) }
    }

    /**
     * Continues the visible search only when the list reaches its end. This is
     * deliberately separate from the first-page request: waiting for every
     * continuation was the reason a search sat on a spinner for seconds.
     */
    fun loadMoreSearchResults() {
        val session = searchSession ?: return
        val token = session.continuation ?: return
        if (_searchLoadingMore.value) return
        _searchLoadingMore.value = true
        viewModelScope.launch {
            val next = YtMusicRepository.searchContinuation(token, session.filter)
            val stillCurrent = searchSession == session && session.requestId == newestRequestId.get()
            if (stillCurrent) {
                next.onSuccess { page ->
                    val current = (_results.value as? UiState.Success)?.data.orEmpty()
                    val merged = (current + page.rows).distinctBy(::searchResultKey)
                    searchCache.put(session.key, SearchCacheEntry(merged, page.continuation))
                    searchSession = session.copy(continuation = page.continuation)
                    _results.value = UiState.Success(merged)
                }
                _searchLoadingMore.value = false
            }
        }
    }

    /**
     * The typeahead pipeline, alongside [startSearchPipeline] and for the same
     * structural reason — one long-lived collector rather than a coroutine per
     * keystroke, so a lookup the user has typed past doesn't take a pooled
     * socket down with it.
     *
     * This one *does* debounce, and that isn't the timer that was taken off the
     * search. It's two orders of magnitude shorter, and it's paid for by the
     * request behind it being a few hundred bytes rather than a full page of
     * results — a burst of keystrokes shouldn't each cost a round trip, but the
     * gap has to be short enough that the list is up before the next letter is
     * typed. Nothing is waiting on it either way: the row the user typed is
     * already on screen from the keystroke itself.
     *
     * A failure is left on the floor. There is no worthwhile way to report
     * "couldn't suggest anything" in a list of suggestions, and the typed text
     * is standing there as a working first row regardless.
     */
    @OptIn(FlowPreview::class)
    private fun startSuggestPipeline() = viewModelScope.launch {
        // Whether a list for [input] is still wanted. False once the field has
        // moved on: typed further, or searched — which empties [_suggestions],
        // and a late answer writing to it would reopen the suggestions over
        // the results the user is by then reading.
        fun stillWanted(input: String) = _query.value == input && !searchSubmitted

        suggestRequests
            .debounce { if (!dev.auden.profile.Profiles.answers.searchUsesSources) OFFLINE_PREVIEW_DEBOUNCE_MS else SUGGEST_DEBOUNCE_MS }
            .collectLatest { input ->
                if (!stillWanted(input)) return@collectLatest
                // Completions come from YouTube Music: without it the typed text stands alone, as the one row
                // the live results of the phone's own music (see the pipeline below) hang under.
                if (!dev.auden.profile.Profiles.answers.searchUsesSources) {
                    _suggestions.value = listOf(input)
                    return@collectLatest
                }
                val fetched = YtMusicRepository.searchSuggestions(input).getOrNull()
                    ?: return@collectLatest
                // Asked again on the way back; the field is live throughout.
                if (!stillWanted(input)) return@collectLatest
                _suggestions.value = listOf(input) +
                    fetched.filterNot { it.equals(input, ignoreCase = true) }
            }
    }

    /**
     * Parallel pipeline that fetches live media results (tracks, artists,
     * albums) for the current query text. Runs alongside [startSuggestPipeline]
     * with its own debounce so a fast typist doesn't saturate the network.
     */
    @OptIn(FlowPreview::class)
    private fun startTypeaheadMediaPipeline() = viewModelScope.launch {
        suggestRequests
            .debounce { if (!dev.auden.profile.Profiles.answers.searchUsesSources) OFFLINE_PREVIEW_DEBOUNCE_MS else TYPEAHEAD_MEDIA_DEBOUNCE_MS }
            .collectLatest { input ->
                if (input.isBlank()) {
                    _typeaheadResults.value = emptyList()
                    return@collectLatest
                }
                // Only show media results while the user is still typing — not
                // reading committed search results. The query-text check on its
                // own isn't enough: a late suggestion callback can repopulate
                // _suggestions after submission, and we must not re-open the
                // typeahead dropdown under an already-committed search.
                if (searchSubmitted) {
                    _typeaheadResults.value = emptyList()
                    return@collectLatest
                }
                if (!dev.auden.profile.Profiles.answers.searchUsesSources) {
                    // What is on the phone, live as it is typed.
                    val local = runCatching {
                        dev.auden.offline.OfflineSearch.search(getApplication(), input, SearchFilter.ALL)
                    }.getOrDefault(emptyList())
                    _typeaheadResults.value = if (_query.value == input) local.take(TYPEAHEAD_MAX_RESULTS) else emptyList()
                    return@collectLatest
                }
                val result = YtMusicRepository.searchTypeahead(input).getOrNull()
                // If the field moved on, drop the result silently.
                if (_query.value != input) {
                    _typeaheadResults.value = emptyList()
                    return@collectLatest
                }
                // Cap results so the dropdown doesn't grow unbounded.
                _typeaheadResults.value = result?.rows.orEmpty().take(TYPEAHEAD_MAX_RESULTS)
            }
    }

    /** Caches and publishes the initial result page without waiting for later pages. */
    private fun published(
        page: YtMusicRepository.SearchPage,
        key: String,
        requestId: Long,
    ): UiState<List<SearchResult>> {
        val rows = page.rows
        if (rows.isEmpty()) return UiState.Error(text(R.string.no_results))
        searchCache.put(key, SearchCacheEntry(rows, page.continuation))
        searchSession = SearchSession(key, requestId, _filter.value, page.continuation)
        prefetchTopResult(rows)
        return UiState.Success(rows)
    }

    private fun searchResultKey(row: SearchResult): String = when (row) {
        is SearchResult.TopTrack -> "v:${row.song.videoId}"
        is SearchResult.Track -> "v:${row.song.videoId}"
        is SearchResult.Browse -> "b:${row.item.browseId}"
    }

    /**
     * The enabled non-YouTube sources, asked at the same time and returned
     * split at YouTube's own place in the order.
     *
     * The split is what makes the Sources screen's ordering visible where it
     * matters most. A library server ranked above YouTube puts its own copies
     * at the top of the results — which is the whole point of ranking it there —
     * and one ranked below appears under them instead.
     *
     * Only the Songs filter fans out: albums, artists and playlists are
     * browse-shaped, and [MusicSource] deliberately answers for tracks only.
     *
     * Asked of the playback list rather than every enabled source, so a result
     * offered here is one this connection's ceiling would actually let play —
     * a row that can only be tapped into a YouTube stream is a lie about where
     * the track is coming from.
     */
    private suspend fun sourceResults(
        query: String,
        filter: SearchFilter,
    ): Pair<List<SearchResult>, List<SearchResult>> = coroutineScope {
        if (filter != SearchFilter.SONGS) return@coroutineScope emptyList<SearchResult>() to emptyList()
        val active = SourceRegistry.activeForPlayback()
        val youtubeRank = active.indexOfFirst { it.kind == SourceKind.YOUTUBE }
            .let { if (it < 0) active.size else it }

        val answers = active
            .filter { it.kind != SourceKind.YOUTUBE }
            .map { source ->
                source to async {
                    // Per-source, so one slow or unreachable server delays the
                    // results by at most this much rather than for as long as
                    // its socket takes to give up.
                    runCatching {
                        withTimeout(SOURCE_SEARCH_TIMEOUT_MS) { source.search(query, SOURCE_SEARCH_LIMIT) }
                    }.getOrDefault(emptyList())
                }
            }

        val above = mutableListOf<SearchResult>()
        val below = mutableListOf<SearchResult>()
        answers.forEach { (source, job) ->
            val rows = job.await().map { SearchResult.Track(it) }
            val rank = active.indexOfFirst { it.configId == source.configId }
            if (rank in 0 until youtubeRank) above += rows else below += rows
        }
        above to below
    }

    /**
     * Warms the stream URL for the top song result the instant results land,
     * not when it's tapped. [AudioCache] gives a head start to whatever's
     * already queued; a fresh search has nothing queued yet, and the top
     * result is overwhelmingly what gets tapped — see [play][MainActivity.play].
     * The exact search result is warmed because video tracks now play their
     * own audio by default; catalogue matching is only requested manually.
     */
    private fun prefetchTopResult(rows: List<SearchResult>) {
        val song = rows.firstNotNullOfOrNull {
            when (it) {
                is SearchResult.TopTrack -> it.song
                is SearchResult.Track -> it.song
                is SearchResult.Browse -> null
            }
        } ?: return
        // Direct Source Stream fetches nothing before it is played. Warming
        // here would also pin JioSaavn's quick answer ahead of the addon.
        if (DirectSourceGate.isActive()) return
        viewModelScope.launch {
            runCatching {
                val audio = song
                // A source-backed row resolves through its own source already
                // and never takes the YouTube path — warming either half of
                // this for one would be work nothing asks for.
                if (SourceRegistry.parseTrackKey(audio.videoId) != null) return@runCatching
                // JioSaavn first, on the same reasoning as the queue's
                // read-ahead: it is the copy that will actually be played if it
                // has the track, so warming YouTube's URL instead warms the one
                // that loses. Pinned through [StreamChoice] so playback opens
                // this very stream rather than racing for it again — see
                // [SourceResolver.prefetchSubstitute], which requires it.
                val warmed = SourceResolver.prefetchSubstitute(
                    TrackMatcher.Target(
                        title = audio.title,
                        artist = audio.artist,
                        durationSec = TrackMatcher.secondsOf(audio.durationText),
                        album = audio.albumName,
                        isExplicit = audio.isExplicit,
                        isVideo = audio.isVideo,
                    ),
                )
                if (warmed != null) {
                    StreamChoice.remember(audio.videoId, warmed, substituted = true)
                    return@runCatching
                }
                // Disabled, or hasn't got it: the tap path falls back to
                // YouTube, so that is what is worth having ready.
                StreamResolver.resolve(audio.videoId)
            }
        }
    }

    companion object {
        /** How many songs Home's Recently played shelf holds. */
        private const val RECENTS_LIMIT = 24

        /** How many songs the History page lists: the most recently played of everything heard on this device. */
        private const val HISTORY_LIMIT = 300

        /** Marks a picker row as a playlist kept on this device rather than on the account. */
        const val DEVICE_PLAYLIST_PREFIX = "device:"
        private const val PLAYLIST_CONTENTS_TTL_MS = 2 * 60_000L
        private const val MEMBERSHIP_PARALLELISM = 3
        /** Up to this many songs, the picker's ticks are worked out before it opens rather than behind a spinner. */
        private const val INLINE_MEMBERSHIP_SONGS = 3
        /** How many rows one playlist edit carries; a selection larger than this goes as several. */
        private const val PLAYLIST_EDIT_BATCH = 50
        /** Today's Top Picks row, kept so the next launch paints it before any request. */
        private const val TOP_PICKS_FILE = "top_picks_v4.json"

        /** Per-addon budget for the Addons search tab; a slow addon is left out, not waited on. */
        private const val ADDON_SEARCH_TIMEOUT_MS = 12_000L
        private const val ADDON_SEARCH_LIMIT = 20

        /** What the device and the addons add to the one search: how long an addon is waited for, and how much each gives. */
        private const val EXTRAS_ADDON_TIMEOUT_MS = 6_000L
        private const val EXTRAS_PER_SOURCE = 6
        private const val EXTRAS_MAX = 4

        /** How many Spotify tracks are looked up on YouTube Music at once. */
        private const val SPOTIFY_MATCH_PARALLELISM = 6

        /**
         * How long a keystroke waits before the typeahead is asked about it.
         *
         * Not the search's timer — searches aren't on a timer any more. This
         * one only stops a fast typist spending a round trip per letter, so it
         * wants to be as short as it can be while still collapsing a burst:
         * long enough that "cold" isn't four lookups, short enough that the
         * list is up by the time the thumb has left the key.
         */
        const val SUGGEST_DEBOUNCE_MS = 180L

        /**
         * Debounce for the parallel media-search pipeline. Slightly longer than
         * text suggestions so it doesn't fire on every single keystroke — a
         * full search is heavier than a suggestion request, and the UI only
         * needs a few results to fill the dropdown.
         */
        const val TYPEAHEAD_MEDIA_DEBOUNCE_MS = 350L

        /** The phone answers in a few milliseconds and the network is not spent, so the offline preview follows the keys closely. */
        const val OFFLINE_PREVIEW_DEBOUNCE_MS = 60L

        /**
         * Maximum number of live media results shown in the typeahead dropdown.
         * Enough to give variety without making the list unscrollable.
         */
        const val TYPEAHEAD_MAX_RESULTS = 15

        const val SEARCH_CACHE_ENTRIES = 100

        /**
         * How long any one source gets to answer a search.
         *
         * Short on purpose: these run alongside the YouTube search, and their
         * only job is to be *there* when it lands. A home server reached over
         * a VPN that takes eight seconds has effectively not answered, and
         * holding the whole result list for it would make search feel worse
         * for the sake of results the user can still get by searching again.
         */
        const val SOURCE_SEARCH_TIMEOUT_MS = 4000L

        /** Enough to be worth scrolling, short enough not to bury YouTube's own rows. */
        const val SOURCE_SEARCH_LIMIT = 12

        /**
         * What a page with an empty listing says.
         *
         * Named because it is a state one can be got *out* of, not just a
         * message: an own playlist with nothing in it lands here, and adding the
         * first track to it has to be able to tell "this page is empty" apart
         * from "this page failed to load" — see [appendToOpenPlaylist].
         */

        /**
         * What a downloaded playlist's page says once the files under it are
         * gone.
         *
         * A record here outlives the folder it names — the user is expected to
         * manage Downloads with a file manager — so this is a state its page has
         * to be able to reach, not an error. Named because three places say it:
         * the page, its refresh, and the long-press menu that queues it without
         * opening it.
         */

        fun browseTypeOf(browseId: String, fallback: BrowseType = BrowseType.OTHER): BrowseType = when {
            // Built for playlists, but an album downloaded whole opens through
            // the same prefix, and its page should read as the album it is.
            // A copy of an album in the library is the album it is: the page reads as the one outside the library does.
            browseId.startsWith(Downloads.PLAYLIST_PREFIX) &&
                dev.auden.library.LocalPlaylists.get(browseId)?.let { dev.auden.library.LibraryKind.isAlbum(it.kind) } == true ->
                BrowseType.ALBUM
            browseId.startsWith(Downloads.PLAYLIST_PREFIX) ->
                Downloads.recordIdOf(browseId)
                    ?.let { Downloads.collections.value[it] }
                    ?.takeIf { !it.playlist }
                    ?.let { BrowseType.ALBUM }
                    ?: BrowseType.PLAYLIST
            browseId.startsWith(LocalGroups.PREFIX) -> LocalGroups.typeOf(browseId) ?: fallback
            browseId.startsWith(OfflinePlaylists.PREFIX) -> BrowseType.PLAYLIST
            browseId.startsWith("UC") -> BrowseType.ARTIST
            browseId.startsWith("MPREb") || browseId.startsWith("VLOLAK") || browseId.startsWith("OLAK") -> BrowseType.ALBUM
            browseId.startsWith("VL") || browseId.startsWith("PL") -> BrowseType.PLAYLIST
            else -> fallback
        }
    }

    /**
     * A remote file library behind a `local:` page: how to list it and what
     * an empty listing says. One entry per library keeps the detail loader,
     * the refresher and the queue collector from each repeating the switch —
     * a third library adds one line here and nothing anywhere else.
     */
    private data class RemoteLibrary(
        val emptyRes: Int,
        val songs: suspend () -> List<Song>,
    )

    private fun remoteLibrary(browseId: String): RemoteLibrary? = when (browseId) {
        com.music.bitchord.data.webdav.WebDavConfig.BROWSE_ID ->
            RemoteLibrary(
                R.string.webdav_empty,
                com.music.bitchord.data.webdav.WebDavRepository::getSongs,
            )
        com.music.bitchord.data.smb.SmbConfig.BROWSE_ID ->
            RemoteLibrary(
                R.string.smb_empty,
                com.music.bitchord.data.smb.SmbRepository::getSongs,
            )
        else -> null
    }

    private suspend fun remoteSongsState(remote: RemoteLibrary): UiState<List<Song>> =
        com.music.bitchord.data.remote.RemoteListing.state(runCatching { remote.songs() }, text(remote.emptyRes))

    /**
     * Re-reads an open remote-library page after its server settings change.
     * A no-op when the page isn't open — the next visit lists fresh anyway.
     */
    private fun reloadRemoteDetail(browseId: String) {
        if (_detailStack.value.any { page -> page.browseId == browseId }) {
            reloadLocalDetail(browseId)
        }
    }

    fun openDetail(
        browseId: String,
        title: String,
        subtitle: String = "",
        thumbnailUrl: String? = null,
        type: BrowseType = BrowseType.OTHER,
        /** False once an offline lookup of the saved page has been made, so it is not made twice. */
        resolveOffline: Boolean = true,
    ) {
        // A fast double tap used to push two identical loading pages and launch
        // two identical browse requests. Besides wasting the connection, both
        // completions then raced to update every matching browse id in the
        // stack. The page is pushed synchronously, so this closes that window
        // without suppressing a deliberate revisit after the first page loads.
        if (_detailStack.value.lastOrNull()?.let {
                it.browseId == browseId && it.songs is UiState.Loading
            } == true
        ) return
        if (browseId.startsWith(SPOTIFY_PAGE_PREFIX)) {
            openSpotifyPage(browseId, title, subtitle, thumbnailUrl)
            return
        }
        val resolved = browseTypeOf(browseId, type)
        // With no source music an artist or an album of YouTube Music cannot be read: the page that stands for it on this
        // device (the album saved or downloaded, the artist or album the music here groups) opens in its place, and only
        // when there is none does the real one open, with its error.
        if (resolveOffline && dev.auden.profile.Profiles.sourcesBlocked && !browseId.startsWith("local:") &&
            (resolved == BrowseType.ARTIST || resolved == BrowseType.ALBUM)
        ) {
            viewModelScope.launch {
                val saved = runCatching {
                    dev.auden.offline.OfflineSearch.savedPageFor(getApplication(), browseId, resolved, title, subtitle.ifBlank { title })
                }.getOrNull()
                if (saved != null) openDetail(saved, title, subtitle, thumbnailUrl, resolved, resolveOffline = false)
                else openDetail(browseId, title, subtitle, thumbnailUrl, type, resolveOffline = false)
            }
            return
        }
        _detailStack.value += DetailPage(
            browseId = browseId,
            title = title,
            subtitle = subtitle,
            // A device folder is a special playlist with a cover of its own (FolderCover), whichever way it was opened:
            // never the cover of a song that happened to be playing out of it, as a Recents card carries.
            thumbnailUrl = thumbnailUrl.takeUnless { com.music.bitchord.ui.components.folderCoverStyle(browseId) != null },
            songs = UiState.Loading,
            type = resolved,
        )
        viewModelScope.launch {
            var sections = emptyList<HomeShelf>()
            // Callers that open an artist from a track — the player, the
            // long-press menu — only have that track's cover art and its full
            // credit ("A, B & C") to hand, so the page swaps in the artist's
            // own picture and name once they arrive.
            var artwork: String? = null
            var name: String? = null
            /**
             * The credit line, when the page had to supply its own.
             *
             * Only a link tapped outside the app arrives with neither — see
             * [com.music.bitchord.playback.MusicLink]. Every other caller was
             * looking at a card that already said this.
             */
            var credit: String? = null
            /** Set when the track list carries on past its first response. */
            var more: String? = null
            /** Tracks YouTube offers to round the playlist out — see [DetailPage.suggestedSongs]. */
            var suggested: List<Song> = emptyList()
            /** Whether this release is already saved — see [DetailPage.library]. */
            var library: LibraryState? = null
            /** YouTube's own "About" blurb — see [DetailPage.description]. */
            var description: String? = null
            /** Artist header stats — see [DetailPage.subscriberCountText]. */
            var subscriberCountText: String? = null
            var monthlyListenerCount: String? = null
            /** Whether this artist is subscribed to — see [DetailPage.subscription]. */
            var subscription: SubscriptionState? = null
            val localPlaylist = com.music.bitchord.data.spotify.LocalPlaylistStore.getPlaylist(browseId)
            val remote = remoteLibrary(browseId)
            // A release downloaded whole and opened by its YouTube id — the
            // Playlists shelf, a search hit — used to wait on the network for
            // tracks already on the device, and showed an error with no
            // connection at all. Its downloaded copy goes up first; the
            // online listing replaces it if and when that arrives.
            // Asked for beside the network listing, not before it: the disk checks of a long album are seconds of work
            // the listing has no reason to wait on. It publishes itself the moment it is ready.
            val onDeviceJob = if (localPlaylist == null && remote == null && !browseId.startsWith("local:")) {
                async {
                    downloadedCopyOf(browseId).also { copy ->
                        if (copy.isNotEmpty()) {
                            _detailStack.value = _detailStack.value.map {
                                if (it.browseId == browseId && it.songs is UiState.Loading) it.copy(songs = UiState.Success(copy)) else it
                            }
                        }
                    }
                }
            } else {
                null
            }
            if (localPlaylist != null) {
                name = localPlaylist.title
                val source = localPlaylist.sourceId
                credit = if (dev.auden.library.LibraryKind.isAlbum(localPlaylist.kind)) {
                    // An album says who made it, as the album's own page does (with its year when a download kept
                    // the page's line) — never where a copy of it came from.
                    source?.let { Downloads.collectionIdFor(it) }?.let { Downloads.collections.value[it]?.subtitle }
                        ?.takeIf { it.isNotBlank() }
                        ?: localPlaylist.songs.firstOrNull()?.artist
                } else if (source == null) {
                    getApplication<Application>().getString(R.string.local_playlist_subtitle, localPlaylist.songs.size)
                } else {
                    // A copy of a Spotify or YouTube Music playlist says so under its title; the
                    // header draws the service's logo at the mark.
                    "\uFFFC " + getApplication<Application>().getString(
                        R.string.synced_with,
                        if (source.startsWith(SPOTIFY_PAGE_PREFIX)) "Spotify" else "YT Music",
                    )
                }
                artwork = dev.auden.library.PlaylistCovers.coverFor(getApplication(), localPlaylist)
                    ?: localPlaylist.songs.firstOrNull { !it.thumbnailUrl.isNullOrBlank() }?.thumbnailUrl
            }
            // Named by the store rather than by whatever opened it, which
            // may be a "Playing from" label from before a rename.
            OfflinePlaylists.get(browseId)?.let { name = it.title }
            val local = localPageState(browseId)
            // Reopened by id alone — the player's "Playing from" — a page off
            // the device arrives with only its title, and offline nothing from
            // YouTube or Apple ever lends it a cover. It takes the cover and
            // credit its own card had instead.
            if (local is UiState.Success) {
                val record = Downloads.recordIdOf(browseId)?.let { Downloads.collections.value[it] }
                val group = LocalGroups.groupOf(browseId, local.data)
                if (thumbnailUrl == null) artwork = record?.thumbnailUrl ?: group?.thumbnailUrl
                if (subtitle.isBlank()) credit = (record?.subtitle ?: group?.subtitle)?.ifBlank { null }
                // An artist the music here groups, read with no connection: laid out as the artist's page from YouTube Music
                // is, with its albums, singles and EPs from what is here and the About text kept from when it was read.
                if (LocalGroups.isArtist(browseId) && resolved == BrowseType.ARTIST) {
                    val artist = group?.title ?: title
                    val app = getApplication<Application>()
                    sections = LocalArtistShelves.of(
                        LocalGroups.folderOf(browseId) ?: "local:all",
                        artist,
                        local.data,
                        app.getString(R.string.albums),
                        app.getString(R.string.singles_eps),
                    )
                    description = dev.auden.offline.ArtistInfoStore.description(artist)
                    dev.auden.offline.ArtistPhotoStore.uriFor(artist)?.let { artwork = it }
                }
            }
            val state = when {
                local != null -> local
                resolved == BrowseType.ARTIST -> {
                    YtMusicRepository.artistPage(browseId).fold(
                        onSuccess = { page ->
                            sections = page.sections
                            artwork = page.thumbnailUrl
                            com.music.bitchord.data.ArtistPhotos.put(browseId, page.thumbnailUrl)
                            name = page.name
                            description = page.description
                            (page.name ?: title).takeIf { it.isNotBlank() }?.let { dev.auden.offline.ArtistInfoStore.saveDescription(it, page.description) }
                            subscriberCountText = page.subscriberCountText
                            monthlyListenerCount = page.monthlyListenerCount
                            subscription = page.subscription
                            if (page.songs.isEmpty()) {
                                UiState.Error(text(R.string.no_tracks_here))
                            } else {
                                UiState.Success(page.songs.withArtwork(thumbnailUrl ?: artwork))
                            }
                        },
                        onFailure = { UiState.Error(it.friendly()) },
                    )
                }
                else -> {
                    // The shared module cannot trace; this spans the album fetch and its backing-playlist fetch.
                    androidx.core.os.TraceCompat.beginAsyncSection("YtMusicRepository.browseSongs(albumPageOf)", browseId.hashCode())
                    val listing = try {
                        YtMusicRepository.browseSongs(browseId)
                    } finally {
                        androidx.core.os.TraceCompat.endAsyncSection("YtMusicRepository.browseSongs(albumPageOf)", browseId.hashCode())
                    }
                    listing.fold(
                        onSuccess = { page ->
                            // Free here — the page that returned these rows is
                            // the one thing that states who made the playlist,
                            // so its own menu never has to go and ask. Recorded
                            // even when the listing came back empty.
                            page.owned?.let { setPlaylistOwned(browseId, it) }
                            // Only for the caller that had nothing: a card's own
                            // title is what the user just tapped, and must not
                            // be swapped for the header's wording underneath them.
                            page.header?.let { header ->
                                if (title.isBlank()) name = header.title
                                // Album cards often only carry the artist, while
                                // the page header also carries the release year.
                                // Prefer that richer line so the year appears
                                // directly below the artist on the album page.
                                if (resolved == BrowseType.ALBUM && header.subtitle.isNotBlank()) {
                                    credit = header.subtitle
                                } else if (subtitle.isBlank()) {
                                    credit = header.subtitle
                                }
                                if (thumbnailUrl == null) artwork = header.thumbnailUrl
                            }
                            description = page.description
                            // A downloaded album opened with a connection learns its whole track list, for the times it
                            // is opened without one.
                            if (resolved == BrowseType.ALBUM) {
                                Downloads.collectionIdFor(browseId)?.let { id ->
                                    // Re-encodes every collection record: not for the main thread.
                                    withContext(Dispatchers.Default) { Downloads.rememberTracklist(id, page.songs) }
                                }
                            }
                            if (page.songs.isEmpty()) {
                                UiState.Error(text(R.string.no_tracks_here))
                            } else {
                                more = page.continuation
                                suggested = page.suggested.withArtwork(thumbnailUrl ?: artwork)
                                library = page.library
                                UiState.Success(page.songs.withArtwork(thumbnailUrl ?: artwork))
                            }
                        },
                        onFailure = { UiState.Error(it.friendly()) },
                    )
                }
            }
            val onDevice = onDeviceJob?.await().orEmpty()
            // Update by id — the user may have pushed another page meanwhile.
            // A page showing its downloaded copy takes only a real listing: a
            // failed or empty fetch leaves the downloaded tracks up.
            _detailStack.value = _detailStack.value.map {
                if (it.browseId == browseId &&
                    (it.songs is UiState.Loading || (onDevice.isNotEmpty() && state is UiState.Success))
                ) {
                    it.copy(
                        songs = state,
                        sections = sections,
                        thumbnailUrl = artwork ?: it.thumbnailUrl,
                        title = name ?: it.title,
                        subtitle = credit ?: it.subtitle,
                        suggestedSongs = suggested,
                        continuation = more,
                        library = library,
                        description = description,
                        subscriberCountText = subscriberCountText,
                        monthlyListenerCount = monthlyListenerCount,
                        subscription = subscription,
                    )
                } else {
                    it
                }
            }
            // Only once the first page is on screen: [fillIn] appends to it,
            // and has nothing to append to before this.
            more?.let { fillIn(browseId, it, thumbnailUrl ?: artwork) }
        }
    }

    /**
     * A Spotify playlist opened as an ordinary playlist page.
     *
     * Spotify's rows go up as soon as they are read, each marked as still
     * waiting on its YouTube Music version (see [isMatchPending]); the matches
     * then arrive in order and swap the rows in place, so the page is usable
     * before the last song has been found.
     */
    private fun openSpotifyPage(browseId: String, title: String, subtitle: String, thumbnailUrl: String?) {
        _detailStack.value += DetailPage(
            browseId = browseId,
            title = title,
            subtitle = subtitle,
            thumbnailUrl = thumbnailUrl,
            songs = UiState.Loading,
            type = BrowseType.PLAYLIST,
        )
        viewModelScope.launch {
            val playlistId = browseId.removePrefix(SPOTIFY_PAGE_PREFIX)
            fun open() = _detailStack.value.any { it.browseId == browseId }
            fun setSongs(songs: UiState<List<Song>>) {
                _detailStack.value = _detailStack.value.map {
                    if (it.browseId == browseId) it.copy(songs = songs) else it
                }
            }
            // The list only had a thumbnail; the full-size cover replaces it
            // once this page has asked for it.
            launch {
                val cover = runCatching { SpotifyLibrary.cover(playlistId) }.getOrNull() ?: return@launch
                _detailStack.value = _detailStack.value.map {
                    if (it.browseId == browseId) it.copy(thumbnailUrl = cover) else it
                }
            }
            val tracks = runCatching {
                SpotifyLibrary.tracks(playlistId) { soFar ->
                    setSongs(UiState.Success(soFar.map { it.asPendingSong() }))
                }
            }.getOrElse {
                setSongs(
                    UiState.Error(
                        when ((it as? com.music.bitchord.data.spotify.SpotifyException)?.kind) {
                            com.music.bitchord.data.spotify.SpotifyException.Kind.SIGNED_OUT -> text(R.string.spotify_err_signed_out)
                            com.music.bitchord.data.spotify.SpotifyException.Kind.EXPIRED -> text(R.string.spotify_err_expired)
                            com.music.bitchord.data.spotify.SpotifyException.Kind.RATE_LIMITED -> text(R.string.spotify_err_rate_limited)
                            com.music.bitchord.data.spotify.SpotifyException.Kind.NETWORK -> text(R.string.spotify_err_network)
                            else -> it.message ?: text(R.string.failed)
                        },
                    ),
                )
                return@launch
            }
            if (tracks.isEmpty()) {
                setSongs(UiState.Error(text(R.string.spotify_empty_tracks)))
                return@launch
            }
            val gate = Semaphore(SPOTIFY_MATCH_PARALLELISM)
            coroutineScope {
                tracks.forEachIndexed { index, track ->
                    launch {
                        gate.withPermit {
                            if (!open()) return@withPermit
                            // Remembered across opens, saves and syncs; see SpotifyMatches.
                            val match = runCatching { dev.auden.library.spotify.SpotifyMatches.resolve(getApplication(), track) }.getOrNull()
                            val found = match
                                ?: track.asPendingSong().let {
                                    it.copy(videoId = SPOTIFY_MISSING_PREFIX + track.id)
                                }
                            _detailStack.value = _detailStack.value.map { page ->
                                val list = (page.songs as? UiState.Success<List<Song>>)?.data
                                if (page.browseId == browseId && list != null && index < list.size) {
                                    page.copy(songs = UiState.Success(list.toMutableList().also { it[index] = found }))
                                } else page
                            }
                        }
                    }
                }
            }
        }
    }

    /**
     * The listener picked [chosen] as the right song for the Spotify track [row] stands for. Remembered for
     * good, and applied to every open page and library playlist that showed the old match.
     */
    fun applySpotifyCorrection(row: Song, chosen: Song) {
        val spotifyId = row.spotifyId ?: return
        val fixed = chosen.copy(spotifyId = spotifyId, thumbnailUrl = chosen.thumbnailUrl ?: row.thumbnailUrl)
        viewModelScope.launch {
            dev.auden.library.spotify.SpotifyMatches.setManual(getApplication(), spotifyId, fixed)
            _detailStack.value = _detailStack.value.map { page ->
                val songs = (page.songs as? UiState.Success)?.data ?: return@map page
                if (songs.none { it.spotifyId == spotifyId }) page
                else page.copy(songs = UiState.Success(songs.map { if (it.spotifyId == spotifyId) fixed else it }))
            }
            dev.auden.library.LocalPlaylists.replaceSpotifyMatch(spotifyId, fixed)
        }
    }

    /** The search hit whose name is [title] (and whose credit names [credit], for an album), best first. */
    private suspend fun bestBrowseMatch(
        query: String, filter: SearchFilter, title: String, credit: String?, type: BrowseType,
    ): com.music.bitchord.data.model.BrowseItem? {
        val hits = YtMusicRepository.search(query, filter).getOrNull()
            ?.filterIsInstance<SearchResult.Browse>()?.map { it.item }?.filter { it.type == type }.orEmpty()
        val wanted = dev.auden.library.io.PlaylistMatcher.normalize(title)
        val sameName = hits.filter { dev.auden.library.io.PlaylistMatcher.normalize(it.title) == wanted }
        if (credit.isNullOrBlank()) return sameName.firstOrNull()
        val artist = dev.auden.library.io.PlaylistMatcher.normalize(credit.substringBefore(','))
        return sameName.firstOrNull { dev.auden.library.io.PlaylistMatcher.normalize(it.subtitle).contains(artist) }
            ?: sameName.firstOrNull()
    }

    private fun SpotifyTrack.asPendingSong() = Song(
        videoId = SPOTIFY_PENDING_PREFIX + id,
        spotifyId = id,
        title = title,
        artist = artist,
        thumbnailUrl = imageUrl,
        durationText = durationMs.takeIf { it > 0 }?.let { ms ->
            "%d:%02d".format(ms / 60000, ms / 1000 % 60)
        },
        albumName = album,
    )

    /**
     * The albums downloaded before their track list was kept learn it in the background, a little after start-up and
     * a page at a time, so every downloaded album shows its whole list offline and not only those opened since.
     */
    fun backfillAlbumTracklists() {
        viewModelScope.launch(Dispatchers.IO) {
            kotlinx.coroutines.delay(30_000)
            val missing = Downloads.collections.value.values.filter {
                !it.playlist && it.tracks.isEmpty() && !it.id.startsWith("local:") && !it.id.startsWith(SPOTIFY_PAGE_PREFIX)
            }
            for (record in missing) {
                // Downloaded albums are the device's music: not looked up offline, or with lookups off.
                if (!dev.auden.profile.Profiles.artworkOnline) return@launch
                YtMusicRepository.browseSongs(record.id).onSuccess { Downloads.rememberTracklist(record.id, it.songs) }
                kotlinx.coroutines.delay(1_500)
            }
        }
    }

    /** Source ids being copied into the device library right now. */
    val savingToDevice: StateFlow<Set<String>> = dev.auden.library.CloudSaver.saving

    /** Whether the cloud page [browseId] already has a copy in the device library. */
    fun deviceCopyOf(browseId: String) = dev.auden.library.LocalPlaylists.bySource(dev.auden.library.CloudSaver.sourceId(browseId))

    /**
     * Copies a YouTube Music or Spotify playlist or album into the device
     * library: from then on it is an ordinary local playlist that can be played,
     * edited, downloaded and deleted without an account. Saving a page that was
     * already saved brings its copy up to date instead of making another.
     * Progress is on a notification; see [dev.auden.library.CloudSaver].
     */
    fun saveToDevice(browseId: String, title: String, thumbnailUrl: String?) {
        dev.auden.library.CloudSaver.save(getApplication(), browseId, title, thumbnailUrl)
    }

    /** Drops the device copy of [browseId]; the cloud page itself is untouched. */
    fun removeFromDevice(browseId: String) {
        val copy = deviceCopyOf(browseId) ?: return
        dev.auden.library.LocalPlaylists.delete(copy.id)
        _detailStack.value = _detailStack.value.filterNot { it.browseId == copy.browseId }
        navigator.onDetailStackShrunk(_detailStack.value.size)
    }

    /**
     * Pushes one album, playlist or artist out of a device folder as a page of
     * its own, with the rows the folder already had in hand — so it opens on
     * its tracks rather than on a skeleton while the folder is read again.
     * [reloadLocalDetail] keeps it current from there, like any `local:` page.
     */
    fun openLocalGroup(group: LocalGroup) {
        if (_detailStack.value.lastOrNull()?.browseId == group.browseId) return
        _detailStack.value += DetailPage(
            browseId = group.browseId,
            title = group.title,
            subtitle = group.subtitle,
            thumbnailUrl = group.thumbnailUrl,
            songs = if (group.songs.isEmpty()) UiState.Error(text(R.string.no_tracks_here)) else UiState.Success(group.songs),
            type = group.type,
        )
    }

    /** Renames an open page in place — a device playlist, whose title is the store's. */
    fun retitleDetail(browseId: String, title: String) {
        if (title.isBlank()) return
        _detailStack.value = _detailStack.value.map { if (it.browseId == browseId) it.copy(title = title) else it }
    }

    /**
     * Gives a playlist kept on this device the cover at [coverUrl], or its automatic one back with
     * null, and redraws its page's header if that is open: the page took its cover when it was opened.
     */
    fun setLocalPlaylistCover(browseId: String, coverUrl: String?) {
        val id = browseId.removePrefix("local:playlist:")
        dev.auden.library.LocalPlaylists.setCover(id, coverUrl)
        val playlist = dev.auden.library.LocalPlaylists.get(id) ?: return
        val artwork = dev.auden.library.PlaylistCovers.coverFor(getApplication(), playlist)
            ?: playlist.songs.firstOrNull { !it.thumbnailUrl.isNullOrBlank() }?.thumbnailUrl
        _detailStack.value = _detailStack.value.map {
            if (it.browseId == playlist.browseId) it.copy(thumbnailUrl = artwork) else it
        }
    }

    fun reloadLocalDetail(browseId: String) {
        viewModelScope.launch {
            val state = localPageState(browseId) ?: return@launch
            _detailStack.value = _detailStack.value.map {
                if (it.browseId == browseId) {
                    it.copy(songs = state)
                } else it
            }
        }
    }

    /**
     * The listing behind a page whose tracks come from this device or a file
     * server rather than YouTube — a device folder, a release downloaded whole,
     * a playlist in the app's own store, a remote library, or one album or
     * artist grouped out of a folder — or null for every other page.
     *
     * The one place each of those is read, so opening a page, refreshing it
     * and queueing it from a menu can't disagree about what is on it.
     */
    private suspend fun localPageState(browseId: String, filtered: Boolean = true): UiState<List<Song>>? {
        val context = getApplication<Application>()
        fun nonEmpty(songs: List<Song>, empty: () -> String): UiState<List<Song>> =
            if (songs.isEmpty()) UiState.Error(empty()) else UiState.Success(songs)

        // One of the lists made each day from what is played here (see GeneratedMixes): its songs are kept with it.
        if (browseId.startsWith(GeneratedMixes.PAGE_PREFIX)) {
            val mix = GeneratedMixes.get(browseId) ?: return UiState.Error(text(R.string.no_tracks_here))
            return nonEmpty(mix.songs) { text(R.string.no_tracks_here) }
        }
        if (OfflinePlaylists.isOfflinePlaylist(browseId)) {
            // A playlist deleted while its page was still reachable — from
            // "Playing from", say — is an empty page, not a YouTube lookup.
            val playlist = OfflinePlaylists.get(browseId) ?: return UiState.Error(text(R.string.no_tracks_here))
            // Files are checked for being still there; the streams liked on the device have no file to check.
            val files = LocalMediaRepository.present(context, playlist.songs.filter { it.localUri != null }).toSet()
            val kept = playlist.songs.filter { it.localUri == null || it in files }
            return nonEmpty(kept) {
                text(if (playlist.isLiked) R.string.offline_liked_empty else R.string.offline_playlist_empty)
            }
        }
        com.music.bitchord.data.spotify.LocalPlaylistStore.getPlaylist(browseId)?.let { playlist ->
            return nonEmpty(playlist.songs) { text(R.string.spotify_import_empty_playlist) }
        }
        remoteLibrary(browseId)?.let { return remoteSongsState(it) }
        LocalGroups.folderOf(browseId)?.let { folderId ->
            // Read off a fresh listing of the folder it came from: a grouping
            // has nothing of its own to read, and whatever the folder says
            // when it can't be listed is what this page says too.
            // A grouping reads the whole folder, not what the Downloads filter happens to be showing.
            return when (val folder = localPageState(folderId, filtered = false)) {
                is UiState.Success -> nonEmpty(withContext(Dispatchers.Default) { LocalGroups.songsOf(browseId, folder.data) }) { text(R.string.no_tracks_here) }
                null -> UiState.Error(text(R.string.no_tracks_here))
                else -> folder
            }
        }
        return when {
            Downloads.recordIdOf(browseId) != null ->
                nonEmpty(downloadedPlaylist(browseId)) { text(R.string.downloaded_playlist_empty) }
            browseId == "local:downloads" ->
                nonEmpty(unifiedDownloads(context, when {
                    // Local music and Cached songs are folders of their own: Downloads is what was downloaded.
                    AppSettings.separateLocalFolders.value -> setOf(DownloadsSource.DOWNLOADED)
                    filtered -> AppSettings.downloadsSources.value
                    else -> DownloadsSource.entries.toSet()
                })) {
                    text(R.string.downloads_empty)
                }
            browseId == CACHE_FOLDER_BROWSE_ID -> cachedSongsState()
            browseId == "local:all" -> if (!LocalMediaRepository.hasStoragePermission(context)) {
                UiState.Error(text(R.string.storage_required_read))
            } else {
                nonEmpty(LocalMediaRepository.getLocalMusic(context)) { text(R.string.no_local_audio_found) }
            }
            else -> null
        }
    }

    /**
     * Everything the Downloads list holds, as one list: the songs downloaded, the music in the device's own folders and the
     * songs the player has cached, those of the kinds [sources] names. A song that is two of them is one row.
     */
    private suspend fun unifiedDownloads(context: Application, sources: Set<DownloadsSource>): List<Song> {
        val downloaded = if (DownloadsSource.DOWNLOADED in sources) {
            runCatching { Downloads.getDownloadedSongs(context) }.getOrDefault(emptyList())
        } else emptyList()
        val local = if (DownloadsSource.LOCAL in sources && LocalMediaRepository.hasStoragePermission(context)) {
            // Downloads kept out of Local music are still part of Downloads.
            runCatching { LocalMediaRepository.getDeviceMusic(context) }.getOrDefault(emptyList())
        } else emptyList()
        val cached = if (DownloadsSource.CACHED in sources) {
            runCatching { cachedAsMusic() }.getOrDefault(emptyList())
        } else emptyList()
        val seen = HashSet<String>()
        fun key(song: Song) = song.title.trim().lowercase(Locale.ROOT) + "|" + song.artist.trim().lowercase(Locale.ROOT)
        return (downloaded + local + cached).filter { song ->
            // The first of its kinds to name a song keeps it, by its id and by its title and credit.
            val byId = "id:" + song.videoId
            val byName = "n:" + key(song)
            if (byId in seen || byName in seen) false else { seen += byId; seen += byName; true }
        }
    }

    /**
     * The tracks of the downloaded playlist [browseId] names that are still on
     * disk, in the order the playlist had.
     *
     * The download record already names those files, so opening this page must
     * not scan every unrelated download first. [Downloads.getCollectionSongs]
     * verifies only this collection and still collapses aliases that point to
     * the same saved file.
     *
     * Empty is the honest answer for a record whose files have all been deleted
     * from under it, and callers turn that into an empty-state message rather than
     * into a blank page.
     */
    private suspend fun downloadedPlaylist(browseId: String): List<Song> {
        val id = Downloads.recordIdOf(browseId) ?: return emptyList()
        return Downloads.collectionPage(getApplication(), id)
    }

    /**
     * The downloaded copy of the release YouTube calls [browseId], if there
     * is one. A playlist is filed under whichever id it was downloaded from,
     * which may or may not carry the `VL` its page id does.
     */
    private suspend fun downloadedCopyOf(browseId: String): List<Song> {
        val bare = browseId.removePrefix("VL")
        val id = Downloads.collections.value.keys.firstOrNull { it.removePrefix("VL") == bare } ?: return emptyList()
        // An async section: it spans suspension points, which hop threads.
        val cookie = browseId.hashCode()
        androidx.core.os.TraceCompat.beginAsyncSection("MainViewModel.downloadedCopyOf", cookie)
        try {
            return Downloads.collectionPage(getApplication(), id)
        } finally {
            androidx.core.os.TraceCompat.endAsyncSection("MainViewModel.downloadedCopyOf", cookie)
        }
    }

    /** The cached songs as music to list: none in Local mode, which is the downloads and the device's own. */
    private suspend fun cachedAsMusic(): List<Song> =
        if (dev.auden.profile.Profiles.usesSources) AudioCache.cachedSongs().map { it.song } else emptyList()

    /**
     * The Cached songs folder: the YouTube and JioSaavn tracks the song cache
     * is holding, most recently played first. See [AudioCache.cachedSongs].
     */
    private suspend fun cachedSongsState(): UiState<List<Song>> {
        val songs = cachedAsMusic()
        return if (songs.isEmpty()) UiState.Error(text(R.string.cached_songs_empty)) else UiState.Success(songs)
    }

    /**
     * Follows a detail page's continuations in the background, appending each
     * page to what is already being read.
     *
     * A playlist of a few hundred tracks is several round trips, and taking
     * them before showing anything meant a spinner for all of them. Growing
     * the list underneath the reader is also what makes it safe to keep
     * following continuations however deep the playlist runs — nobody is
     * waiting on the last one — so a playlist past YouTube's ~1000-track,
     * ten-page shelf still loads to the end instead of stopping there.
     *
     * Stops the moment the page leaves the stack: there is no one to append
     * for. A page that adds nothing new (below) is the other exit, for a feed
     * that loops back on itself instead of running dry.
     */
    private fun fillIn(browseId: String, token: String, artworkFallback: String?) {
        fillInJobs[browseId]?.cancel()
        fillInJobs[browseId] = viewModelScope.launch {
            // Publish and draw the first response before spending the shared
            // connection on page two. On a long playlist the continuation can
            // otherwise start in the same main-loop turn as the state update,
            // making a ready first screen feel as if it were still loading.
            delay(150)
            var next: String? = token
            while (next != null) {
                val fetched = YtMusicRepository.moreSongs(next).getOrNull() ?: return@launch
                // Repository calls may finish after cancellation. Do not let
                // an in-flight UI page append after the playback service has
                // taken the continuation over.
                currentCoroutineContext().ensureActive()
                // The same page can be on the stack twice (opened again from
                // inside itself). One walk per browseId grows every copy; a
                // second walk replaces the first, so each copy merges by key
                // and only takes a token from a page that taught it something.
                val stack = _detailStack.value
                if (stack.none { it.browseId == browseId }) return@launch
                var progressed = false
                val updated = stack.map { current ->
                    if (current.browseId != browseId) return@map current
                    val existing = (current.songs as? UiState.Success)?.data ?: return@map current
                    val known = existing.mapTo(HashSet()) { it.contextEntryKey() }
                    val added = fetched.songs
                        .filter { known.add(it.contextEntryKey()) }
                        .withArtwork(artworkFallback)
                    val knownVideoIds = (existing + added).mapTo(HashSet()) { it.videoId }
                    // Suggestions can arrive on a later page than the real
                    // tracks, once the playlist's own continuation runs dry —
                    // see parsePlaylistShelf — so they're tracked separately
                    // rather than folded into [known].
                    val knownSuggested = current.suggestedSongs.mapTo(HashSet()) { it.videoId }
                    val addedSuggested = fetched.suggested
                        .filter { it.videoId !in knownVideoIds && knownSuggested.add(it.videoId) }
                        .withArtwork(artworkFallback)
                    if (added.isEmpty() && addedSuggested.isEmpty()) return@map current
                    progressed = true
                    current.copy(
                        songs = UiState.Success(existing + added),
                        suggestedSongs = current.suggestedSongs + addedSuggested,
                        continuation = fetched.continuation,
                    )
                }
                // A page with nothing new for any copy means the feed has looped
                // back rather than run dry with a token still attached.
                if (!progressed) return@launch
                _detailStack.value = updated
                next = fetched.continuation
            }
        }.also { job ->
            job.invokeOnCompletion {
                if (fillInJobs[browseId] === job) fillInJobs.remove(browseId)
            }
        }
    }

    /**
     * Applies the service-owned canonical context to its matching open page.
     *
     * The service only materialises a small queue window, while its registry
     * keeps the complete canonical list. Mirroring that registry here avoids a
     * page that appears to stop growing as soon as playback starts.
     */
    private fun applyBoundedContextSnapshot(snapshot: BoundedContextRequests.Snapshot) {
        val browseId = snapshot.request.source.id ?: return
        val stack = _detailStack.value
        val index = stack.indexOfLast { it.browseId == browseId }
        if (index < 0) return
        val page = stack[index]
        if (page.type != BrowseType.ALBUM && page.type != BrowseType.PLAYLIST) return
        // Exactly one loader walks the continuation. While the service owns
        // it the page's own fill-in stops; when the service gives up (or never
        // took it — a party, a Cast race) the page resumes from the newest token.
        if (snapshot.serviceOwned) {
            if (snapshot.continuationToken != null) fillInJobs.remove(browseId)?.cancel()
        } else if (snapshot.released && snapshot.continuationToken != null &&
            fillInJobs[browseId]?.isActive != true
        ) {
            fillIn(browseId, snapshot.continuationToken, page.thumbnailUrl)
        }
        val existing = (page.songs as? UiState.Success)?.data ?: return
        val known = existing.mapTo(HashSet()) { it.contextEntryKey() }
        val added = snapshot.songs
            .filter { known.add(it.contextEntryKey()) }
            .withArtwork(page.thumbnailUrl)
        // Never move the page's token backwards: a page whose own fill-in is
        // ahead of the service would otherwise hand a later tap a token for
        // songs it already has, which the registry rejects as a duplicate page.
        val continuation = if (snapshot.songs.size >= existing.size) snapshot.continuationToken else page.continuation
        if (added.isEmpty() && page.continuation == continuation) return
        _detailStack.value = stack.toMutableList().also {
            it[index] = page.copy(
                songs = UiState.Success(existing + added),
                continuation = continuation,
            )
        }
    }

    /**
     * Returns the newest page snapshot for a bounded playback handoff. The
     * page's own fill-in keeps running until the service reports that it has
     * taken the continuation over (see [applyBoundedContextSnapshot]); the
     * tap may yet go down another path, and cancelling here left the page
     * permanently cut short whenever it did.
     */
    fun takePlaybackContext(browseId: String): DetailPage? {
        val stack = _detailStack.value
        val index = stack.indexOfLast { it.browseId == browseId }
        if (index < 0) return null
        val mirrored = BoundedContextRequests.snapshot.value
            ?.takeIf { it.request.source.id == browseId }
        if (mirrored != null) {
            applyBoundedContextSnapshot(mirrored)
            return _detailStack.value.getOrNull(index)
        }
        return stack[index]
    }

    /**
     * An album's track listing doesn't repeat the cover on every row — the
     * page carries it once — so rows arrive with no artwork and stay blank
     * through to the queue and the notification. Fall back to the page's.
     */
    private fun List<Song>.withArtwork(fallback: String?): List<Song> {
        if (fallback == null) return this
        return map { if (it.thumbnailUrl == null) it.copy(thumbnailUrl = fallback) else it }
    }

    /**
     * Home and Explore cards don't say what they point at, and an artist
     * fetched as an album only yields the five songs on its landing page.
     * YouTube's browse ids are prefixed by kind, so use that.
     *
     * Public because the long-press menus ask the same question of a card
     * before offering to queue what is behind it — an artist is not a running
     * order, so it gets no queue actions.
     */
    fun browseTypeOf(browseId: String, fallback: BrowseType = BrowseType.OTHER): BrowseType =
        Companion.browseTypeOf(browseId, fallback)

    /**
     * Every track behind an album or playlist, handed to [onResult] once it is
     * all in.
     *
     * What a long-press on a card is acting on. A card has nothing but a browse
     * id — its page was never opened, so there is no track list anywhere to
     * read — and "add this album to the queue" means the whole album, so this
     * follows continuations to the end rather than taking the first page.
     *
     * Runs in [viewModelScope], not the caller's: the sheet the tap came from
     * closes immediately, and a three-hundred-track playlist must not be
     * abandoned halfway because of it.
     */
    fun collectSongs(
        browseId: String,
        artworkFallback: String? = null,
        onResult: (Result<List<Song>>) -> Unit,
    ) {
        viewModelScope.launch {
            val result = when (val local = localPageState(browseId)) {
                is UiState.Success -> Result.success(local.data)
                is UiState.Error -> Result.failure(IllegalStateException(local.message))
                UiState.Loading -> Result.failure(IllegalStateException(text(R.string.no_tracks_here)))
                null -> YtMusicRepository.allSongs(browseId)
            }
            onResult(result.map { it.withArtwork(artworkFallback) })
        }
    }

    /** Pops one page; returns false when there was nothing to pop. */
    fun closeDetail(): Boolean {
        val stack = _detailStack.value
        if (stack.isEmpty()) return false
        _detailStack.value = stack.dropLast(1)
        navigator.onDetailStackShrunk(_detailStack.value.size)
        return true
    }

    /**
     * Loads the channel list, unless it is already in hand.
     *
     * @param force refetch even if it is — after a switch, since the list
     *   itself reports which channel is active.
     */
    fun loadChannels(force: Boolean = false) {
        if (!_signedIn.value) return
        if (_channelsLoading.value) return
        if (!force && _channels.value.isNotEmpty()) return
        viewModelScope.launch {
            _channelsLoading.value = true
            YtMusicRepository.accountChannels()
                .onSuccess {
                    _channels.value = it
                    persistDetectedProfiles(it)
                }
            _channelsLoading.value = false
        }
    }

    /**
     * Acts as [channel] from here on.
     *
     * Everything already on screen belongs to the channel being left — its
     * library, its hearts, its playlists — so the switch clears them and
     * refetches rather than letting the new identity's pages arrive one at a
     * time on top of the old one's.
     */
    fun selectChannel(channel: AccountChannel) {
        val accountId = _activeAccountId.value ?: return
        val profile = YouTubeProfile(
            profileId = profileId(channel.pageId, channel.dataSyncId, channel.name),
            name = channel.name, handle = channel.subtitle, avatar = channel.thumbnailUrl,
            pageId = channel.pageId, dataSyncId = channel.dataSyncId,
            isBrandAccount = channel.pageId != null,
        )
        selectProfile(accountId, profile.profileId, profile)
    }

    /**
     * A session lifted out of the in-app browser — a fresh sign-in, or the same
     * login now pointed at a different channel.
     *
     * One path for both because they differ in exactly one thing: whether the
     * cookie is new. What follows — adopt the identity the captured page
     * reported, remember it, and refetch everything that belongs to a listener
     * — is the same work either way.
     */
    fun onWebSession(
        session: CapturedSession,
        mode: WebSessionMode,
        onComplete: (Boolean) -> Unit = {},
    ) {
        if (!session.loggedIn) {
            onComplete(false)
            return
        }
        val oldAccountId = _activeAccountId.value
        val oldProfileId = _activeProfileId.value
        viewModelScope.launch {
            // Validate the exact cookie/profile pair before writing any of it.
            // The old implementation persisted first and unconditionally set
            // signedIn=true; a half-finished channel chooser therefore became
            // a durable broken "Personal" account.
            Innertube.cookie = session.cookie
            Innertube.adoptSessionScope(
                pageId = session.pageId,
                dataSyncId = session.dataSyncId,
                authUser = session.authUser,
                visitorData = session.visitorData,
                clientVersion = session.clientVersion,
                loggedIn = true,
            )
            Innertube.selectChannel(session.pageId, session.dataSyncId, session.authUser)

            val account = withTimeoutOrNull(20_000L) {
                var result = YtMusicRepository.account()
                if (result.isFailure) {
                    delay(750L)
                    result = YtMusicRepository.account()
                }
                result.getOrNull()
            }
            if (account == null) {
                restoreActiveSession(oldAccountId, oldProfileId)
                onComplete(false)
                return@launch
            }

            // A channel switch is another identity under the same Google
            // login, never a new Google account. For a fresh sign-in, matching
            // a non-empty email upgrades the existing entry instead of adding
            // a duplicate after cookies rotate.
            val accountId = when (mode) {
                WebSessionMode.SWITCH_CHANNEL -> oldAccountId
                WebSessionMode.SIGN_IN -> authStore.sessions.firstOrNull {
                    account.email.isNotBlank() && it.email.equals(account.email, ignoreCase = true)
                }?.accountId ?: sessionId(session.cookie, null)
            }
            if (accountId == null) {
                restoreActiveSession(oldAccountId, oldProfileId)
                onComplete(false)
                return@launch
            }
            val previous = authStore.sessions.firstOrNull { it.accountId == accountId }
            val selectedProfileId = profileId(session.pageId, session.dataSyncId, account.name)
            val profile = YouTubeProfile(
                profileId = selectedProfileId,
                name = account.name,
                handle = account.email,
                avatar = account.thumbnailUrl,
                pageId = session.pageId,
                dataSyncId = session.dataSyncId,
                authUser = session.authUser,
                isBrandAccount = session.pageId != null,
            )
            val hasRealIdentity = profile.pageId != null || profile.dataSyncId != null
            val profiles = previous?.profiles.orEmpty().filterNot { known ->
                known.profileId == profile.profileId ||
                    (hasRealIdentity && known.profileId.startsWith("profile:"))
            } + profile
            val stored = GoogleAccountSession(
                accountId = accountId,
                cookie = session.cookie,
                name = account.name,
                email = account.email,
                profiles = profiles,
                activeProfileId = profile.profileId,
            )

            val wasSignedIn = _signedIn.value
            if (wasSignedIn) cacheCurrentListener()
            authStore.upsertSession(stored)
            authStore.cookie = session.cookie // legacy compatibility only
            _googleAccounts.value = authStore.sessions
            _activeAccountId.value = accountId
            _activeProfileId.value = profile.profileId
            _selectedChannelKey.value = profile.profileId
            _selectedChannelName.value = account.name
            _account.value = account
            _channels.value = emptyList()
            _signedIn.value = true

            // Every resolver verdict and personalised page belongs to the
            // identity that was active before validation succeeded.
            StreamResolver.onSessionChanged()
            if (wasSignedIn) clearListenerState()
            reloadForAccount()
            loadChannels(force = true)
            onComplete(true)
        }
    }

    /** Put request signing back exactly as it was after a rejected candidate. */
    private fun restoreActiveSession(accountId: String?, selectedProfileId: String?) {
        val account = authStore.sessions.firstOrNull { it.accountId == accountId }
        val profile = account?.profiles?.firstOrNull { it.profileId == selectedProfileId }
        Innertube.cookie = account?.cookie
        Innertube.selectChannel(profile?.pageId, profile?.dataSyncId, profile?.authUser)
    }

    /** Selects an identity without ever allowing a response to replace it. */
    fun selectProfile(accountId: String, selectedProfileId: String, supplied: YouTubeProfile? = null) {
        val source = _googleAccounts.value.firstOrNull { it.accountId == accountId } ?: return
        val profile = supplied ?: source.profiles.firstOrNull { it.profileId == selectedProfileId } ?: return
        if (accountId == _activeAccountId.value && profile.profileId == _activeProfileId.value) return
        cacheCurrentListener()
        val index = source.profiles.indexOfFirst { it.profileId == profile.profileId }
        val updatedProfiles = if (index >= 0) {
            source.profiles.toMutableList().apply { set(index, profile) }
        } else {
            source.profiles + profile
        }
        val updated = source.copy(
            profiles = updatedProfiles,
            activeProfileId = profile.profileId,
        )
        authStore.upsertSession(updated)
        authStore.select(accountId, profile.profileId)
        _googleAccounts.value = authStore.sessions
        _activeAccountId.value = accountId
        _activeProfileId.value = profile.profileId
        authStore.cookie = updated.cookie
        Innertube.cookie = updated.cookie
        Innertube.selectChannel(profile.pageId, profile.dataSyncId, profile.authUser)
        dev.auden.ytmusic.YtMusicSync.reload()
        _selectedChannelKey.value = profile.profileId
        _selectedChannelName.value = profile.name
        StreamResolver.onSessionChanged()
        clearListenerState(restoreCached = true)
        reloadForAccount()
    }

    /** Returns false at an edge, allowing the avatar to play its elastic cue. */
    fun stepProfile(forward: Boolean): Boolean {
        val target = adjacentProfile(_googleAccounts.value, _activeAccountId.value, _activeProfileId.value, forward)
            ?: return false
        selectProfile(target.first, target.second)
        return true
    }

    fun removeAccount(accountId: String) {
        val fallback = authStore.removeAccount(accountId)
        _googleAccounts.value = authStore.sessions
        if (fallback == null) { signOut(); return }
        selectProfile(fallback.accountId, fallback.activeProfileId ?: fallback.profiles.firstOrNull()?.profileId ?: return)
    }

    private fun persistDetectedProfiles(channels: List<AccountChannel>) {
        val accountId = _activeAccountId.value ?: return
        val current = authStore.sessions.firstOrNull { it.accountId == accountId } ?: return
        val detected = channels.map { channel -> YouTubeProfile(
            profileId(channel.pageId, channel.dataSyncId, channel.name), channel.name, channel.subtitle,
            channel.thumbnailUrl, channel.pageId, channel.dataSyncId,
            isBrandAccount = channel.pageId != null,
        ) }
        // A profile captured before its channel existed carries a provisional,
        // name-hash id (see profileId()) rather than the pageId/dataSyncId Google
        // reports here once the channel is live. Once Google actually reports a
        // channel, that placeholder is stale — it would have been listed here
        // too if it still lacked real ids — and it's dropped rather than kept
        // alongside the identity it was standing in for. An empty response
        // (channel not created yet, or a transient miss) must never drop it.
        val stalePlaceholder = if (detected.isEmpty()) emptySet() else current.profiles
            .filter { it.profileId.startsWith("profile:") }
            .map { it.profileId }
            .toSet()
        // Keep the captured active identity if Google's endpoint temporarily
        // omits it; an empty/partial response must never erase a selection.
        val profiles = (current.profiles.filter { known ->
            known.profileId !in stalePlaceholder && detected.none { it.profileId == known.profileId }
        } + detected)
        val selected = when {
            current.activeProfileId != null && current.activeProfileId !in stalePlaceholder -> current.activeProfileId
            current.activeProfileId in stalePlaceholder -> detected.singleOrNull()?.profileId
            else -> null
        } ?: profiles.firstOrNull()?.profileId
        authStore.upsertSession(current.copy(profiles = profiles, activeProfileId = selected), activate = false)
        _googleAccounts.value = authStore.sessions
    }

    /**
     * Drops everything on screen that belongs to the identity being left.
     *
     * The hearts, the playlists and the library are all answers to "who is
     * asking", so keeping them across a switch shows the new channel the old
     * one's music until each page happens to be refetched.
     */
    private fun cacheCurrentListener() {
        val key = listenerKey() ?: return
        listenerCache[key] = ListenerSnapshot(
            _account.value, _library.value, _history.value, _playlists.value, _playlistOwned.value,
        )
    }

    private fun listenerKey(): String? = _activeAccountId.value?.let { accountId ->
        _activeProfileId.value?.let { profileId -> "$accountId:$profileId" }
    }

    private fun clearListenerState(restoreCached: Boolean = false) {
        _account.value = null
        likedSyncJob?.cancel()
        LikeState.clear()
        _playlistsLoading.value = false
        _playlists.value = emptyList()
        _playlistOwned.value = emptyMap()
        ownershipInFlight.clear()
        _songMenu.value = null
        _library.value = UiState.Loading
        _history.value = UiState.Loading
        if (restoreCached) listenerCache[listenerKey()]?.let { cached ->
            _account.value = cached.account
            _library.value = cached.library
            _history.value = cached.history
            _playlists.value = cached.playlists
            _playlistOwned.value = cached.owned
        }
    }

    /**
     * Everything that is "the signed-in listener's", refetched.
     *
     * The scope comes first, and inside one coroutine rather than beside them:
     * which channel the session acts as decides what "the library" and "the
     * history" even refer to, so loading them first and scoping second shows
     * the listener the wrong account's music and then silently disagrees with
     * itself.
     */
    private fun reloadForAccount() {
        viewModelScope.launch {
            Innertube.ensureSessionScope()
            loadHome()
            loadLibrary()
            loadAccount()
            loadPlaylists()
        }
    }

    fun signOut() {
        // In a multi-account install, sign out removes only the current Google
        // session and restores another one. A legacy single-account install
        // retains the familiar full sign-out behaviour.
        val current = _activeAccountId.value
        if (current != null && authStore.sessions.size > 1) {
            removeAccount(current)
            return
        }
        authStore.signOut()
        Innertube.cookie = null
        dev.auden.ytmusic.YtMusicListens.forgetKept()
        dev.auden.ytmusic.YtMusicSync.forget()
        // The mirror image: verdicts reached with a session in hand say nothing
        // about what an anonymous walk will be told, and the clients stood down
        // for refusing the session deserve a fresh hearing without it.
        StreamResolver.onSessionChanged()
        _signedIn.value = false
        _account.value = null
        Innertube.selectChannel(null, null)
        _channels.value = emptyList()
        _selectedChannelKey.value = null
        _selectedChannelName.value = null
        _googleAccounts.value = emptyList()
        _activeAccountId.value = null
        _activeProfileId.value = null
        _library.value = UiState.Loading
        // Ratings and playlists belong to the account that just left; keeping
        // them would show the next signed-in user someone else's hearts.
        likedSyncJob?.cancel()
        LikeState.clear()
        _playlists.value = emptyList()
        _playlistOwned.value = emptyMap()
        ownershipInFlight.clear()
        _songMenu.value = null
        loadHome()
    }

    private fun Throwable.friendly(): String = when {
        message?.contains("resolve host", true) == true ||
            message?.contains("Unable to resolve", true) == true -> text(R.string.no_internet_connection)
        message?.contains("401") == true || message?.contains("403") == true ->
            text(R.string.youtube_request_rejected)
        else -> message ?: text(R.string.something_went_wrong)
    }

    private fun text(id: Int): String = getApplication<Application>().getString(id)
}

/**
 * What one lyrics lookup for the playing track was made under. The order and
 * the syllable preference pick a different answer from the same providers, so
 * a change in either is a new lookup, as switching a source on or off is.
 */
internal fun lyricsLookupKey(
    videoId: String,
    sources: Set<LyricsSource>,
    order: List<LyricsSource>,
    prioritizeSyllableSync: Boolean,
): List<Any> = listOf(videoId, sources, order, prioritizeSyllableSync)

/** A file on this device with no identity anywhere else: its id is its own uri. */
internal val Song.isDeviceFile: Boolean
    get() = localUri != null && (videoId.startsWith("content://") || videoId.startsWith("file://"))

/** Under this many songs heard, Home is YouTube Music's generic feed entire. */
private const val FEED_BARE = 5

/** From this many on, Home holds none of it: the listening is the listener's own. */
private const val FEED_OWN = 60

/**
 * How much of YouTube Music's generic feed Home shows after [depth] songs heard: all of it for a new listener, none of it
 * once there is enough listening to build Home from, and in between a share that shrinks with each song, so the first
 * plays already start to change what is recommended.
 */
internal fun genericFeedShare(depth: Int): Double = when {
    depth < FEED_BARE -> 1.0
    depth >= FEED_OWN -> 0.0
    else -> 1.0 - (depth - FEED_BARE).toDouble() / (FEED_OWN - FEED_BARE)
}

/**
 * The requests a playlist import is sent in: the first seeds the new playlist,
 * the rest are added to it.
 *
 * Each video once. YouTube refuses an add that holds a video already in the
 * playlist — the whole request, not the one row — and an import matches two
 * Spotify tracks to the same video often enough. Sent as they came, every
 * batch of 50 holding such a pair was dropped without a word, which is how a
 * 270-track import came out at 100 (#1117).
 */
internal fun playlistImportBatches(videoIds: List<String>): List<List<String>> =
    videoIds.distinct().chunked(50)

/** What a playlist import came to: [added] songs really in the playlist, [failed] the batches that never went in. */
internal data class ImportOutcome(val added: Int, val failed: List<List<String>>, val total: Int)

/**
 * Seeds are already in; adds the rest of [batches] with [add], each one tried twice. A batch that still fails is
 * reported in [ImportOutcome.failed] and its songs are not counted — the first batch (the seed) is counted as added.
 */
internal suspend fun addImportBatches(
    batches: List<List<String>>,
    add: suspend (List<String>) -> Result<*>,
): ImportOutcome {
    var added = batches.firstOrNull()?.size ?: 0
    val failed = mutableListOf<List<String>>()
    for (chunk in batches.drop(1)) {
        val ok = add(chunk).isSuccess || add(chunk).isSuccess
        if (ok) added += chunk.size else failed += chunk
    }
    return ImportOutcome(added, failed, batches.sumOf { it.size })
}
