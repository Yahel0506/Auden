package dev.auden.autoplay

import android.content.Context
import com.music.bitchord.R
import com.music.bitchord.data.YtMusicRepository
import com.music.bitchord.data.model.SearchFilter
import com.music.bitchord.data.model.SearchResult
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.stats.ArtistFacts
import com.music.bitchord.playback.AutoplayMood
import com.music.bitchord.playback.MoodChip
import dev.auden.dj.DjPool
import dev.auden.dj.DjTaste
import dev.auden.dj.DjTrack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext

/**
 * Auden's own choice of what AutoPlay brings, out of what the listener has played on this device.
 *
 * The chips — known songs, popular, to discover, little known, and one for each of the listener's own genres —
 * are drawn from their listening record; YouTube Music is only the catalogue asked for songs (radios and searches
 * seeded by their taste), never what decides the kind.
 */
object MoodEngine {
    private const val KNOWN = "known"
    private const val POPULAR = "popular"
    private const val DISCOVER = "discover"
    private const val OBSCURE = "obscure"
    private const val GENRE = "genre:"
    private const val MAX_GENRE_CHIPS = 7
    private const val REFRESH_MS = 10 * 60_000L

    private var builtAt = 0L
    private var loaded: DjPool.Loaded? = null
    private var profile: DjTaste.Profile? = null

    /** Registers the engine as the one AutoPlay asks, and fills the chips (at most every ten minutes). */
    suspend fun refreshChips(context: Context, force: Boolean = false) {
        AutoplayMood.provider = ::songsFor
        val now = System.currentTimeMillis()
        val interval = if (AutoplayMood.chips.value.any { it.id.startsWith(GENRE) }) REFRESH_MS else 60_000L
        if (!force && now - builtAt < interval && AutoplayMood.chips.value.isNotEmpty()) return
        val pool = withContext(Dispatchers.IO) { DjPool.load(context) }
        loaded = pool
        val taste = DjTaste.profile(pool.tracks, ArtistFacts::genresForDj, maxGenres = MAX_GENRE_CHIPS)
        profile = taste
        builtAt = now
        val chips = ArrayList<MoodChip>()
        if (pool.tracks.any { it.plays > 0 }) {
            chips += MoodChip(KNOWN, context.getString(R.string.autoplay_mood_known))
            chips += MoodChip(POPULAR, context.getString(R.string.autoplay_mood_popular))
            chips += MoodChip(DISCOVER, context.getString(R.string.autoplay_mood_discover))
            chips += MoodChip(OBSCURE, context.getString(R.string.autoplay_mood_obscure))
        }
        taste.genres.forEach { genre ->
            chips += MoodChip(GENRE + genre, genreLabel(context, genre))
        }
        AutoplayMood.setChips(chips)
        learnGenres(context, pool)
    }

    private var learning = false

    /** Asks (slowly, one artist at a time) for the genres of the artists played most, then draws the chips again. */
    private suspend fun learnGenres(context: Context, pool: DjPool.Loaded) {
        if (learning) return
        learning = true
        try {
            val artists = pool.tracks.filter { it.plays > 0 && it.localUri == null }
                .groupBy { it.leadArtist }.entries.sortedByDescending { e -> e.value.sumOf { it.plays } }
                .take(15).map { it.key }
            var asked = false
            withContext(Dispatchers.IO) {
                for (artist in artists) {
                    if (ArtistFacts.genresForDj(artist).isNotEmpty()) continue
                    ArtistFacts.fetchForDj(artist)
                    asked = true
                    kotlinx.coroutines.delay(1_100)
                }
            }
            if (asked) {
                builtAt = 0L
                learning = false
                refreshChips(context, force = true)
            }
        } finally {
            learning = false
        }
    }

    private fun genreLabel(context: Context, genre: String): String {
        val es = context.resources.configuration.locales[0].language == "es"
        val named = if (es) mapOf(
            "reggaeton" to "Reguetón", "latin" to "Música latina", "hip hop" to "Hip hop", "alternative" to "Alternativa",
            "dance" to "Dance", "electro" to "Electrónica", "classical" to "Clásica", "jazz" to "Jazz", "pop" to "Pop",
            "rock" to "Rock", "r&b" to "R&B", "metal" to "Metal", "country" to "Country", "folk" to "Folk",
            "soul & funk" to "Soul y funk", "blues" to "Blues", "reggae" to "Reggae", "african music" to "Música africana",
            "asian music" to "Música asiática", "brazilian music" to "Música brasileña", "indian music" to "Música india",
        ) else emptyMap()
        return named[genre] ?: genre.replaceFirstChar { it.uppercase() }
    }

    private suspend fun songsFor(chipId: String, seed: Song, exclude: List<Song>, limit: Int): List<Song> {
        val pool = loaded ?: return emptyList()
        val taste = profile ?: return emptyList()
        val queued = exclude.mapTo(HashSet()) { it.videoId }
        val heard = pool.tracks.filter { it.plays > 0 }
        val seedLead = DjTrack.leadOf(seed.artist).lowercase()
        val found = when {
            chipId == KNOWN -> known(pool, heard, seedLead)
            chipId == POPULAR -> popular(taste)
            chipId == DISCOVER -> discover(heard, seed, queued, obscure = false)
            chipId == OBSCURE -> discover(heard, seed, queued, obscure = true)
            chipId.startsWith(GENRE) -> genre(pool, heard, taste, chipId.removePrefix(GENRE))
            else -> emptyList()
        }
        return found.filter { it.videoId.isNotBlank() && it.videoId !in queued && it.videoId != seed.videoId }
            .distinctBy { it.videoId }
            .take(limit * 3)
    }

    /** Songs already played, the ones closest to the song playing and to the listener's habits first. */
    private fun known(pool: DjPool.Loaded, heard: List<DjTrack>, seedLead: String): List<Song> {
        val now = System.currentTimeMillis()
        return heard.asSequence().filter { it.localUri == null }
            .map { t ->
                val days = ((now - t.lastPlayedAt) / 86_400_000.0).coerceAtLeast(0.0)
                val score = t.plays + t.plays30 * 2 + (if (t.leadArtist.lowercase() == seedLead) 6 else 0) +
                    kotlin.random.Random.nextDouble() * 8 - days.coerceAtMost(60.0) / 30.0
                t to score
            }
            .sortedByDescending { it.second }
            .take(60).shuffled().mapNotNull { pool.songs[it.first.id] }
            .toList()
    }

    /** Whatever is popular in the listener's own world: what the catalogue ranks first for their top artists and genres. */
    private suspend fun popular(taste: DjTaste.Profile): List<Song> {
        val queries = taste.artists.take(6) + taste.genres.take(3)
        return interleave(queries.map { searchSongs(it) }, perArtist = 2)
    }

    /**
     * Songs the listener has not played, from the radios of songs they play most (and of the one playing), the
     * ones several radios agree on first. [obscure]: only the ones a single radio offered, from deep in it, and
     * not by an artist they already play.
     */
    private suspend fun discover(heard: List<DjTrack>, seed: Song, queued: Set<String>, obscure: Boolean): List<Song> {
        val heardIds = heard.mapTo(HashSet()) { it.id }
        val known = heard.mapTo(HashSet()) { it.leadArtist.lowercase() }
        val seeds = (listOf(seed.videoId) +
            heard.filter { it.localUri == null }.sortedByDescending { it.plays + it.plays30 * 2 }.take(12).shuffled().take(4).map { it.id })
            .distinct()
        val radios = withContext(Dispatchers.IO) {
            coroutineScope { seeds.map { id -> async { YtMusicRepository.radio(id).getOrNull().orEmpty() } }.awaitAll() }
        }
        val seen = HashMap<String, Int>()
        val depth = HashMap<String, Double>()
        val bySong = LinkedHashMap<String, Song>()
        radios.forEach { radio ->
            radio.forEachIndexed { index, song ->
                if (song.videoId in heardIds || song.videoId in queued || song.videoId.isBlank()) return@forEachIndexed
                seen.merge(song.videoId, 1, Int::plus)
                depth[song.videoId] = maxOf(depth[song.videoId] ?: 0.0, index / radio.size.coerceAtLeast(1).toDouble())
                bySong.putIfAbsent(song.videoId, song)
            }
        }
        val ranked = bySong.values.filter { song ->
            !obscure || (seen[song.videoId] == 1 && DjTrack.leadOf(song.artist).lowercase() !in known)
        }.sortedByDescending { song ->
            val agree = seen[song.videoId] ?: 0
            if (obscure) (depth[song.videoId] ?: 0.0) + kotlin.random.Random.nextDouble() * 0.3 else agree + kotlin.random.Random.nextDouble() * 0.5
        }
        return ranked.take(60)
    }

    private fun inGenre(artist: String, genre: String): Boolean =
        ArtistFacts.genresForDj(artist).any { DjTrack.normalizeGenre(it) == genre }

    /**
     * Only [genre]: the listener's own songs of it, then songs from the radios of those that are by an artist
     * known to be in it (each candidate's artist is looked up, and one that is not is left out), then, to fill,
     * what the chart of the genre says is played in it.
     */
    private suspend fun genre(pool: DjPool.Loaded, heard: List<DjTrack>, taste: DjTaste.Profile, genre: String): List<Song> {
        val mine = heard.filter { it.localUri == null && inGenre(it.leadArtist, genre) }.sortedByDescending { it.plays }
        val own = mine.take(12).shuffled().take(4).mapNotNull { pool.songs[it.id] }
        val seeds = mine.take(8).shuffled().take(3).map { it.id }
        val radios = withContext(Dispatchers.IO) {
            coroutineScope { seeds.map { id -> async { YtMusicRepository.radio(id).getOrNull().orEmpty() } }.awaitAll() }
        }
        val candidates = radios.flatMap { it }.distinctBy { it.videoId }
        // The artists not known yet are looked up, a few at a time, so the genre of each can be told.
        val unknown = candidates.map { DjTrack.leadOf(it.artist) }.distinct().filter { ArtistFacts.genresForDj(it).isEmpty() }.take(24)
        withContext(Dispatchers.IO) {
            val gate = kotlinx.coroutines.sync.Semaphore(4)
            coroutineScope { unknown.map { a -> async { gate.acquire(); try { ArtistFacts.fetchForDj(a) } finally { gate.release() } } }.awaitAll() }
        }
        val related = candidates.filter { inGenre(DjTrack.leadOf(it.artist), genre) }
        val charted = withContext(Dispatchers.IO) { ArtistFacts.chartArtistsIn(genre) }
        val fill = interleave(charted.take(8).map { artist ->
            searchSongs(artist).filter { DjTrack.leadOf(it.artist).equals(artist, ignoreCase = true) }
        }, perArtist = 2)
        return own + interleave(listOf(related, fill), perArtist = 2)
    }

    private suspend fun searchSongs(query: String): List<Song> = withContext(Dispatchers.IO) {
        YtMusicRepository.search(query, SearchFilter.SONGS).getOrNull().orEmpty().mapNotNull {
            (it as? SearchResult.Track)?.song ?: (it as? SearchResult.TopTrack)?.song
        }.filter { !it.isVideo }
    }

    /** One from each list in turn, no artist more than [perArtist] times, so no genre or artist takes the whole batch. */
    private fun interleave(lists: List<List<Song>>, perArtist: Int): List<Song> {
        val out = ArrayList<Song>()
        val count = HashMap<String, Int>()
        for (round in 0 until (lists.maxOfOrNull { it.size } ?: 0)) {
            for (list in lists) {
                val song = list.getOrNull(round) ?: continue
                val lead = DjTrack.leadOf(song.artist).lowercase()
                if ((count[lead] ?: 0) >= perArtist) continue
                count.merge(lead, 1, Int::plus)
                out += song
            }
        }
        return out
    }
}
