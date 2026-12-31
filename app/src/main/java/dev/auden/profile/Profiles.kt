package dev.auden.profile

import android.content.SharedPreferences
import dev.auden.offline.OfflineMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * The one place the app asks which music it may use and what of the internet: the active [MusicProfile], its
 * [ProfileSettings], and the answers they give together with [OfflineMode] (see [profileAnswers]).
 *
 * "Is there internet" is [mayUseInternet]; "may source music be shown or played" is [sourcesBlocked]. A source song
 * already in the queue is not cut off when the profile changes.
 *
 * The values are read live; the flows are for screens and for what has to be made again when an answer changes.
 */
object Profiles {
    private var prefs: SharedPreferences? = null

    private val _active = MutableStateFlow(MusicProfile.STREAMING)
    val active: StateFlow<MusicProfile> = _active.asStateFlow()

    private val _settings = MutableStateFlow(ProfileSettings())

    /** The active profile's choices. */
    val settings: StateFlow<ProfileSettings> = _settings.asStateFlow()

    private val _askStreaming = MutableStateFlow(false)

    /** A first music source has appeared while in Local: ask whether to switch to Streaming. */
    val askStreaming: StateFlow<Boolean> = _askStreaming.asStateFlow()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /** Reads the settings file, moving an earlier version's choices over first. Called again after an import. */
    @Synchronized
    fun load(file: SharedPreferences) {
        prefs = file
        ProfilePrefs.migrate(file.all)?.let { write(it, remove = ProfilePrefs.OBSOLETE) }
        val values = file.all
        val profile = ProfilePrefs.active(values)
        _settings.value = ProfilePrefs.decode(profile, values)
        _active.value = profile
    }

    /** What [profile] has chosen, active or not. */
    fun of(profile: MusicProfile): ProfileSettings =
        if (profile == _active.value) _settings.value
        else prefs?.let { ProfilePrefs.decode(profile, it.all) } ?: ProfileSettings.defaults(profile)

    @Synchronized
    fun select(profile: MusicProfile) {
        _settings.value = of(profile)
        _active.value = profile
        write(mapOf(ProfilePrefs.ACTIVE to profile.name))
    }

    /** Changes the active profile's choices. */
    @Synchronized
    fun update(change: (ProfileSettings) -> ProfileSettings) {
        val next = change(_settings.value)
        _settings.value = next
        write(ProfilePrefs.encode(_active.value, next))
    }

    /** Puts [profile] back as a new install has it. */
    @Synchronized
    fun reset(profile: MusicProfile) {
        if (profile == _active.value) _settings.value = ProfileSettings.defaults(profile)
        write(emptyMap(), remove = ProfilePrefs.keys(profile))
    }

    private fun write(values: Map<String, Any>, remove: List<String> = emptyList()) {
        val editor = prefs?.edit() ?: return
        remove.forEach { editor.remove(it) }
        values.forEach { (key, value) ->
            when (value) {
                is Boolean -> editor.putBoolean(key, value)
                is Int -> editor.putInt(key, value)
                is String -> editor.putString(key, value)
            }
        }
        editor.apply()
    }

    // ---- Answers ----------------------------------------------------------------------------------------------------

    /** The answers as they stand now. */
    val answers: ProfileAnswers get() = profileAnswers(_active.value, _settings.value, OfflineMode.isOffline)

    val usesSources: Boolean get() = answers.usesSources
    val sourcesBlocked: Boolean get() = answers.sourcesBlocked
    val mayUseInternet: Boolean get() = !OfflineMode.isOffline
    val artworkOnline: Boolean get() = answers.artworkOnline

    /** [ProfileAnswers.allowsDetails] as things stand. */
    fun detailsOnline(deviceMusic: Boolean): Boolean = answers.allowsDetails(deviceMusic)
    val lyricsAuto: Boolean get() = answers.lyricsAuto
    val lyricsAllowed: Boolean get() = answers.lyricsAllowed
    val reportsListens: Boolean get() = _settings.value.statsOnline

    val answersFlow: StateFlow<ProfileAnswers> by lazy {
        combine(_active, _settings, OfflineMode.changes, ::profileAnswers)
            .stateIn(scope, SharingStarted.Eagerly, answers)
    }

    /** One answer as a flow. Make it once and keep it: a new one on each draw never gets past its first value. */
    fun <T> flowOf(answer: (ProfileAnswers) -> T): Flow<T> = answersFlow.map(answer).distinctUntilChanged()

    private fun held(answer: (ProfileAnswers) -> Boolean): StateFlow<Boolean> =
        flowOf(answer).stateIn(scope, SharingStarted.Eagerly, answer(answers))

    val usesSourcesFlow: StateFlow<Boolean> by lazy { held { it.usesSources } }
    val sourcesBlockedFlow: StateFlow<Boolean> by lazy { held { it.sourcesBlocked } }
    val libraryUsesSourcesFlow: StateFlow<Boolean> by lazy { held { it.libraryUsesSources } }
    val djDownloadedFlow: StateFlow<Boolean> by lazy { held { it.djDownloaded } }

    // ---- Sources ----------------------------------------------------------------------------------------------------

    @Volatile private var hasSource = true

    private val _needsSource = MutableStateFlow(false)

    /** Streaming was chosen with no music source to stream from. */
    val needsSource: StateFlow<Boolean> = _needsSource.asStateFlow()

    /** Whether the listener may go to [profile]: Streaming with no source says so instead (see [needsSource]). */
    fun mayChoose(profile: MusicProfile): Boolean {
        if (profile != MusicProfile.STREAMING || hasSource) return true
        _needsSource.value = true
        return false
    }

    fun dismissNeedsSource() {
        _needsSource.value = false
    }

    /** Follows whether there is a music source at all: with none the app is in Local. See [onMusicSource]. */
    fun watchSources(hasSource: Flow<Boolean>) {
        scope.launch {
            hasSource.distinctUntilChanged().collect(::onSources)
        }
    }

    @Synchronized
    private fun onSources(hasSource: Boolean) {
        this.hasSource = hasSource
        val waiting = prefs?.getBoolean(ProfilePrefs.WAITING_FOR_SOURCE, false) ?: false
        val step = onMusicSource(hasSource, _active.value, waiting)
        if (step.active != _active.value) select(step.active)
        if (step.waiting != waiting) write(mapOf(ProfilePrefs.WAITING_FOR_SOURCE to step.waiting))
        _askStreaming.value = step.ask
    }

    /** [askStreaming] has been answered, either way; it is not asked again. Switching is the caller's. */
    fun dismissAskStreaming() {
        _askStreaming.value = false
        write(mapOf(ProfilePrefs.WAITING_FOR_SOURCE to false))
    }
}
