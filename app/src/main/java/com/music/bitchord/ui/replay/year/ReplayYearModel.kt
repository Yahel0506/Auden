package com.music.bitchord.ui.replay.year

import dev.auden.metadata.SongEdits
import com.music.bitchord.data.stats.underEditedNames
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.stats.ArtistFacts
import com.music.bitchord.data.stats.ListeningStats
import com.music.bitchord.data.stats.RankedSong
import com.music.bitchord.data.stats.ReplayYearData
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.Month
import java.util.Locale
import dev.auden.metadata.edited

/**
 * The cards of the Replay year story, in the order they are told.
 *
 * One thing to a card, as a reveal rather than a report: a line that sets a number up comes on its own card before
 * the number; the artist and the song are counted down from third, and only then the first; the year laid out month
 * by month; and the summary last because it is the one people send.
 */
enum class YearSlide {
    OPENER, MINUTES_TEASE, MINUTES, BUSIEST_DAY, BUSIEST_SONG, CLOCK, PERSONALITY, GENRES,
    ARTIST_TEASE, ARTIST_THIRD, ARTIST_SECOND, ARTIST_REVEAL, TOP_ARTISTS,
    ALBUM_TEASE, ALBUM_THIRD, ALBUM_SECOND, ALBUM_REVEAL, ALBUMS,
    SONG_TEASE, SONG_THIRD, SONG_SECOND, SONG_REVEAL, TOP_SONGS,
    MONTHS, DISCOVERY, SUMMARY;

    /**
     * How far into the card its big moment lands, in ms.
     *
     * The clip is started early by this much less the moment the chorus's first word is sung, so the reveal and the
     * hook arrive together.
     */
    val revealAtMs: Long
        get() = when (this) {
            // The question first, then the wall and the year: see the opener's timings.
            OPENER -> OPENER_QUESTION_MS + 1_200L
            MINUTES_TEASE, ARTIST_TEASE, ALBUM_TEASE, SONG_TEASE -> 700L
            // The songs' search runs before their reveal, the first place's longest; the artists' light before theirs.
            SONG_THIRD, SONG_SECOND -> SONG_INTRO_MS + SONG_SEARCH_MS + 1_250L
            SONG_REVEAL -> SONG_INTRO_MS + SONG_TOP_SEARCH_MS + 1_100L
            ARTIST_THIRD, ARTIST_SECOND -> 2_400L
            ARTIST_REVEAL -> 3_200L
            ALBUM_REVEAL -> 1_600L
            ALBUM_THIRD, ALBUM_SECOND -> 1_100L
            else -> 1_000L
        }

    /**
     * Whether this card's song waits for its reveal: a song's place, where the song playing during the search would
     * give away which one it is. Until then the song before it carries on.
     */
    val revealsSong: Boolean
        get() = this == SONG_THIRD || this == SONG_SECOND || this == SONG_REVEAL

    /** Where the card's palette is turned on the colour wheel, as the Replay story does. */
    val hue: Float
        get() = HUES[ordinal % HUES.size]

    private companion object {
        // Irregular steps for the reason in storyHue: an even walk looks like a demo.
        val HUES = floatArrayOf(0f, 40f, 75f, 120f, 160f, 205f, 235f, 270f, 300f, 330f, 20f, 100f, 180f)
    }
}

/** What the clock dial says about when someone listens. */
enum class ListeningPersonality { NIGHT_OWL, EARLY_BIRD, GOLDEN_HOUR, DAYTIME, ALL_DAY }

/**
 * Everything the year story draws, worked out once when it opens.
 *
 * Each card's song is chosen here rather than by the card so the whole run can
 * be planned together: the number-one song is kept back for its own reveal,
 * and the cards on either side of each other aren't scored by the same track.
 */
class ReplayYear(val data: ReplayYearData) {
    val year: Int get() = data.year
    private val summary get() = data.summary

    // Before [slides]: whether the clock card is told depends on it.
    val personality: ListeningPersonality? = personalityOf(summary.hourOfDay)

    val slides: List<YearSlide> = YearSlide.entries.filter(::eligible)

    /** Each card's song, or null for one with nothing fitting to play. */
    val clips: Map<YearSlide, Song?> = planClips()

    private fun eligible(slide: YearSlide): Boolean = when (slide) {
        YearSlide.BUSIEST_DAY -> summary.busiestDay != null && summary.busiestDayMs > 0
        YearSlide.BUSIEST_SONG -> summary.busiestDay != null && summary.busiestDayMs > 0 && data.busiestDaySong != null
        YearSlide.CLOCK -> personality != null && summary.peakHour != null
        YearSlide.PERSONALITY -> personality != null
        YearSlide.GENRES -> summary.genres.isNotEmpty()
        YearSlide.ARTIST_TEASE -> summary.artists.size >= 2
        YearSlide.ARTIST_THIRD -> summary.artists.size >= 3
        YearSlide.ARTIST_SECOND -> summary.artists.size >= 2
        YearSlide.ARTIST_REVEAL -> summary.artists.isNotEmpty()
        YearSlide.TOP_ARTISTS -> summary.artists.size >= 3
        YearSlide.SONG_TEASE -> summary.songs.size >= 2
        YearSlide.SONG_THIRD -> summary.songs.size >= 3
        YearSlide.SONG_SECOND -> summary.songs.size >= 2
        YearSlide.SONG_REVEAL -> summary.songs.isNotEmpty()
        YearSlide.TOP_SONGS -> summary.songs.size >= 3
        YearSlide.ALBUM_TEASE -> summary.albums.size >= 2
        YearSlide.ALBUM_THIRD -> summary.albums.size >= 3
        YearSlide.ALBUM_SECOND -> summary.albums.size >= 2
        YearSlide.ALBUM_REVEAL -> summary.albums.isNotEmpty()
        YearSlide.ALBUMS -> summary.albums.size >= 3
        YearSlide.MONTHS -> data.monthTops.size >= 2
        else -> true
    }

    /**
     * One song to a stretch of cards about the same thing, not one a card: the opening, the busiest day (that day's
     * song), the listener's hours and genres (a song from the top genre), and each countdown in two halves — the way
     * in and the third and second places on one song, then the first place and the list on the first place's own, so
     * the reveal is heard as well as seen and the song does not give it away early. The month-by-month stretch plays
     * the last month's song, and the summary the song of the year. Songs from further down the year fill a stretch
     * with nothing of its own, a different one each.
     */
    private fun planClips(): Map<YearSlide, Song?> {
        val songs = summary.songs
        fun song(i: Int): Song? = songs.getOrNull(i)?.song
        fun byArtist(i: Int): Song? = summary.artists.getOrNull(i)?.title?.let { topSongBy(songs, it, emptySet()) }
        fun byAlbum(i: Int): Song? = summary.albums.getOrNull(i)?.title?.let { album ->
            songs.firstOrNull { it.song.albumName?.trim().equals(album.trim(), ignoreCase = true) }?.song
        }
        val genreArtist = summary.genres.firstOrNull()?.title?.let { genre ->
            summary.artists.firstOrNull { genre in ArtistFacts.genresFor(it.title) }?.title
        }
        val stretches: List<Pair<List<YearSlide>, Song?>> = listOf(
            listOf(YearSlide.OPENER, YearSlide.MINUTES_TEASE, YearSlide.MINUTES) to null,
            listOf(YearSlide.BUSIEST_DAY, YearSlide.BUSIEST_SONG) to data.busiestDaySong,
            listOf(YearSlide.CLOCK, YearSlide.PERSONALITY, YearSlide.GENRES) to genreArtist?.let { topSongBy(songs, it, emptySet()) },
            // Each place in a countdown is heard as it is shown: its own song from the moment it is up. The way into a
            // countdown has a song of its own, none of the places'; the list after the first keeps the first's.
            listOf(YearSlide.ARTIST_TEASE) to null,
            listOf(YearSlide.ARTIST_THIRD) to byArtist(2),
            listOf(YearSlide.ARTIST_SECOND) to byArtist(1),
            listOf(YearSlide.ARTIST_REVEAL, YearSlide.TOP_ARTISTS) to byArtist(0),
            listOf(YearSlide.ALBUM_TEASE) to null,
            listOf(YearSlide.ALBUM_THIRD) to byAlbum(2),
            listOf(YearSlide.ALBUM_SECOND) to byAlbum(1),
            listOf(YearSlide.ALBUM_REVEAL, YearSlide.ALBUMS) to byAlbum(0),
            // The songs' places come in on cue instead (see [revealsSong]): their song only starts once it is shown.
            listOf(YearSlide.SONG_TEASE) to null,
            listOf(YearSlide.SONG_THIRD) to song(2),
            listOf(YearSlide.SONG_SECOND) to song(1),
            listOf(YearSlide.SONG_REVEAL, YearSlide.TOP_SONGS) to song(0),
            listOf(YearSlide.MONTHS, YearSlide.DISCOVERY) to data.monthTops.lastOrNull()?.song?.song,
            listOf(YearSlide.SUMMARY) to song(0),
        )
        val used = stretches.mapNotNull { it.second?.videoId }.toMutableSet()
        val rest = songs.drop(TOP_RESERVED).map { it.song } + songs.take(TOP_RESERVED).map { it.song }.reversed()
        fun next(): Song? = rest.firstOrNull { it.videoId !in used }?.also { used += it.videoId } ?: rest.firstOrNull()

        val planned = HashMap<YearSlide, Song?>()
        for ((cards, own) in stretches) {
            val told = cards.filter { it in slides }
            if (told.isEmpty()) continue
            val song = own ?: next()
            told.forEach { planned[it] = song }
        }
        return LinkedHashMap<YearSlide, Song?>().apply { slides.forEach { put(it, planned[it] ?: next()) } }
    }

    /**
     * The picture [slide] shows — the artist's photograph on an artist's card, the sleeve on a song's or an album's —
     * or its song's, or the year's top song's: what the card's colours, the backdrop's and its accents', are taken from.
     */
    fun pictureOf(slide: YearSlide): String? {
        val shown = when (slide) {
            YearSlide.ARTIST_REVEAL, YearSlide.TOP_ARTISTS -> summary.artists.firstOrNull()?.artworkUrl
            YearSlide.ARTIST_SECOND -> summary.artists.getOrNull(1)?.artworkUrl
            YearSlide.ARTIST_THIRD -> summary.artists.getOrNull(2)?.artworkUrl
            YearSlide.SONG_REVEAL, YearSlide.SUMMARY -> summary.songs.firstOrNull()?.song?.edited()?.thumbnailUrl
            YearSlide.SONG_SECOND -> summary.songs.getOrNull(1)?.song?.edited()?.thumbnailUrl
            YearSlide.SONG_THIRD -> summary.songs.getOrNull(2)?.song?.edited()?.thumbnailUrl
            YearSlide.BUSIEST_SONG -> data.busiestDaySong?.thumbnailUrl
            YearSlide.ALBUMS, YearSlide.ALBUM_REVEAL -> summary.albums.firstOrNull()?.artworkUrl
            YearSlide.ALBUM_SECOND -> summary.albums.getOrNull(1)?.artworkUrl
            YearSlide.ALBUM_THIRD -> summary.albums.getOrNull(2)?.artworkUrl
            else -> null
        }
        return shown ?: clips[slide]?.thumbnailUrl ?: summary.songs.firstOrNull()?.song?.edited()?.thumbnailUrl
    }

    companion object {
        /**
         * Which year's story the button opens on [today], or null when it isn't
         * up: only December, 1st to 31st, for the year that is ending.
         */
        fun yearShown(today: LocalDate): Int? =
            if (today.month == Month.DECEMBER) today.year else null

        /**
         * The song most played by [artist], other than any in [avoid].
         *
         * Matched on the lead name of each song's credit, the same way the
         * artist chart counts, so a feature counts for the lead and not for
         * the guest.
         */
        fun topSongBy(songs: List<RankedSong>, artist: String, avoid: Set<String>): Song? {
            val want = artist.trim().lowercase(Locale.ROOT)
            return songs.firstOrNull { ranked ->
                ranked.song.videoId !in avoid &&
                    // Under the edited name, as the artist chart this is asked from counts them.
                    ranked.song.edited().artist.let { ListeningStats.primaryArtist(it) ?: it }
                        .trim().lowercase(Locale.ROOT) == want
            }?.song
        }

        /**
         * What a day's listening says about someone, from milliseconds per hour.
         *
         * A label only when a stretch of the day clearly leads: a third of the
         * listening after ten at night, or before ten in the morning, and so
         * on. Anything more even than that is all day. Null with nothing heard.
         */
        fun personalityOf(hours: List<Long>): ListeningPersonality? {
            val total = hours.sum().toDouble()
            if (total <= 0) return null
            fun share(range: IntRange) = range.sumOf { hours.getOrElse(it) { 0L } } / total
            val night = share(22..23) + share(0..3)
            val morning = share(5..9)
            val evening = share(17..21)
            val daytime = share(10..16)
            return when {
                night >= 0.30 -> ListeningPersonality.NIGHT_OWL
                morning >= 0.30 -> ListeningPersonality.EARLY_BIRD
                evening >= 0.40 -> ListeningPersonality.GOLDEN_HOUR
                daytime >= 0.50 -> ListeningPersonality.DAYTIME
                else -> ListeningPersonality.ALL_DAY
            }
        }
    }
}

/**
 * The year the button on Home offers, or null while there is none.
 *
 * Read a moment after Home appears rather than with it: Home's first frame is
 * the app opening, and a dozen month files are not worth a dropped frame of it.
 * Re-read whenever [active] comes back, so a year that grew while the app was
 * in the background is the year that opens.
 */
@Composable
fun rememberReplayYear(active: Boolean): ReplayYear? {
    var year by remember { mutableStateOf<ReplayYear?>(null) }
    val edits by SongEdits.all.collectAsState()
    LaunchedEffect(active, edits) {
        if (!active) return@LaunchedEffect
        val shown = ReplayYear.yearShown(LocalDate.now()) ?: run { year = null; return@LaunchedEffect }
        delay(HOME_SETTLE_MS)
        val data = ListeningStats.year(shown)
        year = if (data.summary.isEmpty) null else ReplayYear(data.copy(summary = data.summary.underEditedNames()))
    }
    return year
}

private const val HOME_SETTLE_MS = 900L

/** How far down the chart counts as a top song, kept for the cards about them. */
private const val TOP_RESERVED = 5

/** How long the opener asks if you are ready before the wall and the year come in. */
const val OPENER_QUESTION_MS = 2_600L

/** How long a song's place takes to pull back from the place before it into the field, before the hunt. */
const val SONG_INTRO_MS = 900L

/** How long the lens hunts across the songs before it settles on the third or second place. */
const val SONG_SEARCH_MS = 3_200L

/** And before it settles on the first: longer, for the suspense. */
const val SONG_TOP_SEARCH_MS = 4_800L
