package dev.auden.profile

/**
 * How the profiles are kept in the app's settings file, so that backups carry them like every other setting: each
 * profile's choices under keys of its own. Pure, on the file read as a map, so it can be tested.
 */
object ProfilePrefs {
    const val ACTIVE = "music_profile"
    const val MIGRATED = "profiles_migrated"

    /** Local was chosen because there was no music source; the listener has not been asked about Streaming since. */
    const val WAITING_FOR_SOURCE = "profile_waiting_for_source"

    private const val SOURCES_IN_HOME = "sources_in_home"
    private const val SOURCES_IN_SEARCH = "sources_in_search"
    private const val SOURCES_IN_LIBRARY = "sources_in_library"
    private const val HOME_WEIGHT = "home_local_weight"
    private const val UNAVAILABLE = "unavailable"
    private const val RECOMMEND_HERE = "recommend_available_only"
    private const val ARTWORK = "online_artwork"
    private const val LYRICS = "lyrics"
    private const val DJ = "dj_phrases"
    private const val STATS = "stats_online"

    // What the offline mode page and the Home page used to keep.
    private const val OLD_DEFAULTS_SET = "offline_defaults_set"
    private const val OLD_STREAMING = "offline_streaming"
    private const val OLD_LYRICS = "offline_lyrics"
    private const val OLD_TOP_PICKS = "offline_top_picks"
    private const val OLD_DJ = "offline_dj"
    private const val OLD_HOME_WEIGHT = "home_local_weight"

    /** The keys [migrate] leaves nothing to read in. */
    val OBSOLETE = listOf(OLD_DEFAULTS_SET, OLD_STREAMING, OLD_LYRICS, OLD_TOP_PICKS, OLD_DJ, OLD_HOME_WEIGHT)

    private fun key(profile: MusicProfile, field: String) = "profile_${profile.name.lowercase()}_$field"

    fun keys(profile: MusicProfile): List<String> =
        encode(profile, ProfileSettings.defaults(profile)).keys.toList()

    fun active(values: Map<String, *>): MusicProfile =
        MusicProfile.entries.firstOrNull { it.name == values[ACTIVE] } ?: MusicProfile.STREAMING

    /** What [profile] has stored; anything missing or unreadable is its default. */
    fun decode(profile: MusicProfile, values: Map<String, *>): ProfileSettings {
        val d = ProfileSettings.defaults(profile)
        fun flag(field: String, default: Boolean) = values[key(profile, field)] as? Boolean ?: default
        fun <T : Enum<T>> choice(field: String, default: T): T =
            default.declaringJavaClass.enumConstants?.firstOrNull { it.name == values[key(profile, field)] } ?: default
        return ProfileSettings(
            sourcesInHome = flag(SOURCES_IN_HOME, d.sourcesInHome),
            sourcesInSearch = flag(SOURCES_IN_SEARCH, d.sourcesInSearch),
            sourcesInLibrary = flag(SOURCES_IN_LIBRARY, d.sourcesInLibrary),
            homeLocalWeight = (values[key(profile, HOME_WEIGHT)] as? Int ?: d.homeLocalWeight).coerceIn(0, 100),
            unavailable = choice(UNAVAILABLE, d.unavailable),
            recommendAvailableOnly = flag(RECOMMEND_HERE, d.recommendAvailableOnly),
            onlineArtwork = flag(ARTWORK, d.onlineArtwork),
            lyrics = choice(LYRICS, d.lyrics),
            djPhrases = choice(DJ, d.djPhrases),
            statsOnline = flag(STATS, d.statsOnline),
        )
    }

    /** [settings] as entries of the settings file: Booleans, Ints and Strings. */
    fun encode(profile: MusicProfile, settings: ProfileSettings): Map<String, Any> = mapOf(
        key(profile, SOURCES_IN_HOME) to settings.sourcesInHome,
        key(profile, SOURCES_IN_SEARCH) to settings.sourcesInSearch,
        key(profile, SOURCES_IN_LIBRARY) to settings.sourcesInLibrary,
        key(profile, HOME_WEIGHT) to settings.homeLocalWeight.coerceIn(0, 100),
        key(profile, UNAVAILABLE) to settings.unavailable.name,
        key(profile, RECOMMEND_HERE) to settings.recommendAvailableOnly,
        key(profile, ARTWORK) to settings.onlineArtwork,
        key(profile, LYRICS) to settings.lyrics.name,
        key(profile, DJ) to settings.djPhrases.name,
        key(profile, STATS) to settings.statsOnline,
    )

    /**
     * What to write, once, for a file kept by an earlier version (or restored from its backup): everyone is in Streaming,
     * with the choices they had made carried over. Null when it has been done. Offline mode's switch stays where it is.
     */
    fun migrate(values: Map<String, *>): Map<String, Any>? {
        if (values[MIGRATED] == true) return null
        // Offline options chosen while they were being tried out were never meant to last: see the old defaults marker.
        val kept = values[OLD_DEFAULTS_SET] == true
        fun old(key: String) = if (kept) values[key] as? Boolean else null
        val defaults = ProfileSettings.defaults(MusicProfile.STREAMING)
        val streaming = defaults.copy(
            homeLocalWeight = values[OLD_HOME_WEIGHT] as? Int ?: defaults.homeLocalWeight,
            recommendAvailableOnly = old(OLD_TOP_PICKS) ?: false,
            djPhrases = if (old(OLD_DJ) == true) DjPhrases.DOWNLOADED else defaults.djPhrases,
            lyrics = if (old(OLD_LYRICS) == false) LyricsLookup.ON_REQUEST else defaults.lyrics,
        )
        return encode(MusicProfile.STREAMING, streaming) +
            mapOf(ACTIVE to MusicProfile.STREAMING.name, MIGRATED to true)
    }
}
