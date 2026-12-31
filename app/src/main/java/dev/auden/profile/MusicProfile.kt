package dev.auden.profile

/**
 * Which music the app uses. Streaming: the sources' as well as the device's. Local: the device's alone. It says nothing
 * about the internet, which is offline mode's question: artwork and lyrics may still be looked up in Local.
 */
enum class MusicProfile { STREAMING, LOCAL }

/** What is done with a song that cannot be played here: a streamed one, in Local or with no connection. */
enum class Unavailable { HIDE, DIM }

/** Whether lyrics are looked up online by themselves, only when asked from the lyrics page, or not at all. */
enum class LyricsLookup { AUTO, ON_REQUEST, NEVER }

/** The DJ's lines: written and voiced by AI, or the ones downloaded to the device, which ask the internet nothing. */
enum class DjPhrases { AI, DOWNLOADED }

/**
 * The choices one profile keeps. The defaults here are Streaming's; see [defaults]. Local shows neither
 * the three source switches nor [homeLocalWeight] or [recommendAvailableOnly]: [profileAnswers] answers those for it.
 */
data class ProfileSettings(
    val sourcesInHome: Boolean = true,
    val sourcesInSearch: Boolean = true,
    val sourcesInLibrary: Boolean = true,
    /** How much of Home is the device's own shelves, 0 to 100 (see [dev.auden.home.HomeSettings.localWeight]). */
    val homeLocalWeight: Int = dev.auden.home.HomeSettings.DEFAULT_WEIGHT,
    val unavailable: Unavailable = Unavailable.DIM,
    /** With no connection, Top Picks are made only of songs that can be played without one. */
    val recommendAvailableOnly: Boolean = false,
    /** Covers and metadata of the device's music are looked up online. */
    val onlineArtwork: Boolean = true,
    val lyrics: LyricsLookup = LyricsLookup.AUTO,
    val djPhrases: DjPhrases = DjPhrases.AI,
    /** Listens are scrobbled and told to online statistics. */
    val statsOnline: Boolean = true,
) {
    companion object {
        fun defaults(profile: MusicProfile): ProfileSettings = when (profile) {
            // Dimmed, as offline mode has always shown them.
            MusicProfile.STREAMING -> ProfileSettings()
            // Local is the device's music: what is streamed is not there at all.
            MusicProfile.LOCAL -> ProfileSettings(unavailable = Unavailable.HIDE)
        }
    }
}

/** What the rest of the app reads: the profile, its choices and the connection, already put together. */
data class ProfileAnswers(
    /** The active profile is Streaming, whether or not there is a connection. */
    val usesSources: Boolean,
    /** Local, or offline: nothing that is not on the device may be listed or played. */
    val sourcesBlocked: Boolean,
    /** Not offline. Local may use the internet too. */
    val mayUseInternet: Boolean,
    val homeUsesSources: Boolean,
    val searchUsesSources: Boolean,
    val libraryUsesSources: Boolean,
    /** 100 in Local: Home is the device's own. */
    val homeLocalWeight: Int,
    val hideUnavailable: Boolean,
    /** Top Picks are made of what can be played here and of nothing else. */
    val recommendOnlyHere: Boolean,
    /** Covers and metadata may be looked up now. */
    val artworkOnline: Boolean,
    /** Lyrics may be looked up by themselves now. */
    val lyricsAuto: Boolean,
    /** Lyrics may be looked up now if the listener asks. */
    val lyricsAllowed: Boolean,
    /** The DJ is the downloaded one: no AI, no voice made online, no typed asks. */
    val djDownloaded: Boolean,
    /** Listens are scrobbled. Offline ones are still queued, and sent when there is a connection. */
    val reportsListens: Boolean,
) {
    /**
     * Whether covers, clips and details may be looked up for something shown. With the choice off, the device's music is
     * left as it is; in Streaming, what comes from the sources ([deviceMusic] false) still gets its own.
     */
    fun allowsDetails(deviceMusic: Boolean): Boolean = artworkOnline || (!deviceMusic && usesSources && mayUseInternet)

    /**
     * Whether a place with no source music leaves out what cannot be played there instead of dimming it. Where the
     * listener turned the sources off themselves, with nothing else blocking them, they are not there at all.
     */
    val hidesHere: Boolean get() = hideUnavailable || !sourcesBlocked
}

/** The decision table of profile, choices and connection. */
fun profileAnswers(profile: MusicProfile, settings: ProfileSettings, offline: Boolean): ProfileAnswers {
    val usesSources = profile == MusicProfile.STREAMING
    val blocked = !usesSources || offline
    val internet = !offline
    return ProfileAnswers(
        usesSources = usesSources,
        sourcesBlocked = blocked,
        mayUseInternet = internet,
        homeUsesSources = !blocked && settings.sourcesInHome,
        searchUsesSources = !blocked && settings.sourcesInSearch,
        libraryUsesSources = !blocked && settings.sourcesInLibrary,
        homeLocalWeight = if (usesSources) settings.homeLocalWeight.coerceIn(0, 100) else 100,
        hideUnavailable = settings.unavailable == Unavailable.HIDE,
        recommendOnlyHere = !usesSources || (offline && settings.recommendAvailableOnly),
        artworkOnline = internet && settings.onlineArtwork,
        lyricsAuto = internet && settings.lyrics == LyricsLookup.AUTO,
        lyricsAllowed = internet && settings.lyrics != LyricsLookup.NEVER,
        djDownloaded = offline || settings.djPhrases == DjPhrases.DOWNLOADED,
        reportsListens = settings.statsOnline,
    )
}
