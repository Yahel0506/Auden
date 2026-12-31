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
import dev.auden.dj.DjTrack
import dev.auden.profile.Profiles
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
    private const val LEARNED_ARTISTS = 40

    private var builtAt = 0L
    private var builtBlocked = false
    private var loaded: DjPool.Loaded? = null
    private var profile: Taste? = null

    /** Registers the engine as the one AutoPlay asks, and fills the chips (at most every ten minutes). */
    suspend fun refreshChips(context: Context, force: Boolean = false, learn: Boolean = true) {
        AutoplayMood.provider = ::songsFor
        val now = System.currentTimeMillis()
        val interval = if (AutoplayMood.chips.value.any { it.id.startsWith(GENRE) }) REFRESH_MS else 60_000L
        val blocked = Profiles.sourcesBlocked
        if (!force && blocked == builtBlocked && now - builtAt < interval && AutoplayMood.chips.value.isNotEmpty()) return
        // With no source music the four kinds that need streaming are not offered, and the genres are the ones the
        // device's own music has, from what is already known of it.
        if (blocked) {
            val library = DeviceAutoplay.library(context)
            val genres = withContext(Dispatchers.Default) { deviceGenres(library, MAX_GENRE_CHIPS) }
            if (!Profiles.sourcesBlocked) return
            builtAt = now
            builtBlocked = true
            AutoplayMood.setChips(genres.map { MoodChip(GENRE + it, genreLabel(context, it)) })
            return
        }
        val pool = withContext(Dispatchers.IO) { DjPool.load(context) }
        loaded = pool
        // Off the main thread: it reads the whole listening record and files every artist's genres, and the
        // learning below asks for it again after each batch.
        val taste = withContext(Dispatchers.Default) { profileOf(pool) }
        profile = taste
        // Sources went away while this was being read: these chips are no longer the ones to show.
        if (Profiles.sourcesBlocked) return
        builtAt = now
        builtBlocked = false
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
        android.util.Log.i("AutoplayMood", "chips: ${chips.map { it.label }}")
        AutoplayMood.setChips(chips)
        if (learn) learnGenres(context, pool)
    }

    fun isGenreChip(id: String): Boolean = id.startsWith(GENRE)

    /** The genre a genre chip is for. */
    fun genreOf(id: String): String = id.removePrefix(GENRE)

    /** The chip [id] in this phone's words, whichever device offered it; null for one this version does not know. */
    fun chipOf(context: Context, id: String): MoodChip? = when {
        id == KNOWN -> MoodChip(id, context.getString(R.string.autoplay_mood_known))
        id == POPULAR -> MoodChip(id, context.getString(R.string.autoplay_mood_popular))
        id == DISCOVER -> MoodChip(id, context.getString(R.string.autoplay_mood_discover))
        id == OBSCURE -> MoodChip(id, context.getString(R.string.autoplay_mood_obscure))
        id.startsWith(GENRE) && id.length > GENRE.length -> MoodChip(id, genreLabel(context, id.removePrefix(GENRE)))
        else -> null
    }

    private var learning = false

    /**
     * Learns the genres of the artists played most (Deezer, no key), a few seconds for each batch, and draws the
     * chips again as they come in, so the listener's genres show up without waiting for all of them.
     */
    private suspend fun learnGenres(context: Context, pool: DjPool.Loaded) {
        if (learning) return
        learning = true
        try {
            val artists = pool.tracks.filter { it.plays > 0 }
                .groupBy { it.leadArtist }.entries.sortedByDescending { e -> e.value.sumOf { it.plays } }
                .take(LEARNED_ARTISTS).map { it.key }
                .filter { ArtistFacts.genresForDj(it).isEmpty() }
            if (artists.isEmpty()) return
            withContext(Dispatchers.IO) {
                artists.chunked(8).forEach { batch ->
                    batch.forEach { artist ->
                        ArtistFacts.fetchForDj(artist)
                        kotlinx.coroutines.delay(250)
                    }
                    withContext(Dispatchers.Main) { refreshChips(context, force = true, learn = false) }
                }
            }
        } finally {
            learning = false
        }
    }

    /**
     * A genre as one of the broad families the chips are made of. Every source names genres its own way
     * ("Latin Music", "latin pop", "Indie Rock", "Rap/Hip Hop", "Traditional Mexicano"…): they are all read
     * into these, the most particular family first, so one listener's genres are counted together.
     */
    internal fun family(raw: String): String? {
        val g = raw.lowercase(java.util.Locale.ROOT).replace('-', ' ').trim()
        fun has(vararg words: String) = words.any { g.contains(it) }
        return when {
            g.isEmpty() -> null
            has("film", "game", "soundtrack", "score", "kids", "children", "comedy", "spoken", "podcast", "audiobook", "singer & songwriter", "singer songwriter") && !has("folk") -> null
            has("reggaeton", "reggaetón", "urbano", "dembow", "perreo", "latin trap", "trap latino") -> "reggaeton"
            has("mexican", "mexicano", "corrido", "banda", "norteñ", "norten", "mariachi", "ranchera", "sierreño", "sierreno", "grupero") -> "regional mexicano"
            has("cumbia", "salsa", "bachata", "merengue", "tropical", "vallenato") -> "tropical"
            has("hip hop", "hiphop", "rap", "trap", "drill", "grime") -> "hip hop"
            has("metal", "hardcore", "metalcore") -> "metal"
            has("indie", "alternative", "alternativ", "shoegaze", "dream pop", "bedroom", "emo", "grunge", "post punk", "lo fi", "lofi", "garage") -> "alternative"
            has("punk") -> "rock"
            has("rock") -> "rock"
            has("r&b", "rnb", "soul", "funk", "neo soul") -> "r&b"
            has("electro", "edm", "house", "techno", "dance", "trance", "dubstep", "drum and bass", "synthwave", "disco") -> "electronic"
            has("reggae", "ska", "dancehall") -> "reggae"
            has("jazz", "bossa", "swing") -> "jazz"
            has("classical", "clásica", "clasica", "orchestra", "opera", "piano") -> "classical"
            has("country", "bluegrass", "americana") -> "country"
            has("folk", "acoustic", "acústic", "cantautor") -> "folk"
            has("blues") -> "blues"
            has("bolero", "balada", "ballad", "romantic", "romántic") -> "romantic"
            has("latin", "latino", "latina", "español", "espanol", "spanish") -> "latin"
            has("k pop", "kpop", "j pop", "jpop", "pop") -> "pop"
            else -> null
        }
    }

    /** The families an artist is filed under, the main one first. */
    private fun familiesOf(artist: String): List<String> =
        ArtistFacts.genresForDj(artist).mapNotNull(::family).distinct()

    class Taste(val artists: List<String>, val genres: List<String>)

    /**
     * The listener's artists (by plays, this month counting double) and genres: every played song gives its plays
     * to its artist's families (the main one most) and to its own tag's. The families with a real share of the
     * listening, at most seven.
     */
    private fun profileOf(pool: DjPool.Loaded): Taste {
        val played = pool.tracks.filter { it.plays > 0 }
        val artists = played.groupBy { it.leadArtist }.entries
            .sortedByDescending { (_, songs) -> songs.sumOf { it.plays30 * 2 + it.plays } }
            .map { it.key }
        val weight = HashMap<String, Double>()
        played.forEach { t ->
            val w = (t.plays + t.plays30).toDouble()
            val fams = (listOfNotNull(t.genre?.let(::family)) + familiesOf(t.leadArtist)).distinct()
            fams.forEachIndexed { i, f -> weight.merge(f, w / (i + 1), Double::plus) }
        }
        val total = weight.values.sum().coerceAtLeast(1.0)
        val genres = weight.entries.sortedByDescending { it.value }
            .filter { it.value / total >= 0.02 }
            .map { it.key }.take(MAX_GENRE_CHIPS)
        android.util.Log.i("AutoplayMood", "genres: ${weight.entries.sortedByDescending { it.value }.take(12).map { "${it.key}=${"%.0f".format(it.value)}" }}")
        return Taste(artists, genres)
    }

    private fun genreLabel(context: Context, genre: String): String {
        val es = context.resources.configuration.locales[0].language == "es"
        val named = if (es) mapOf(
            "reggaeton" to "Reguetón", "regional mexicano" to "Regional mexicano", "tropical" to "Tropical",
            "hip hop" to "Hip hop", "metal" to "Metal", "alternative" to "Alternativa", "rock" to "Rock", "r&b" to "R&B",
            "electronic" to "Electrónica", "reggae" to "Reggae", "jazz" to "Jazz", "classical" to "Clásica",
            "country" to "Country", "folk" to "Folk", "blues" to "Blues", "romantic" to "Romántica", "latin" to "Pop latino",
            "pop" to "Pop",
        ) else mapOf(
            "alternative" to "Alternative", "electronic" to "Electronic", "romantic" to "Romantic", "latin" to "Latin pop",
            "regional mexicano" to "Regional Mexican", "r&b" to "R&B", "hip hop" to "Hip hop",
        )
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
            chipId.startsWith(GENRE) -> genre(pool, heard, chipId.removePrefix(GENRE), limit)
            else -> emptyList()
        }
        return found.filter { it.videoId.isNotBlank() && it.videoId !in queued && it.videoId != seed.videoId }
            .distinctBy { it.videoId }
            .take(limit * 3)
    }

    /** Songs already played, the ones closest to the song playing and to the listener's habits first. */
    private fun known(pool: DjPool.Loaded, heard: List<DjTrack>, seedLead: String): List<Song> {
        val now = System.currentTimeMillis()
        val scored = heard.filter { it.localUri == null }.map { t ->
            val days = ((now - t.lastPlayedAt) / 86_400_000.0).coerceAtLeast(0.0)
            t to (t.plays + t.plays30 * 2 + (if (t.leadArtist.lowercase() == seedLead) 6 else 0) +
                kotlin.random.Random.nextDouble() * 8 - days.coerceAtMost(60.0) / 30.0)
        }
        // One song from each artist in turn, so the batch is spread over the listener's artists and not the few
        // they play most: the queue keeps no more than two of one.
        val byArtist = scored.groupBy { it.first.leadArtist }.values
            .map { it.sortedByDescending { p -> p.second } }
            .sortedByDescending { it.first().second }
        val out = ArrayList<Song>()
        for (round in 0 until 3) {
            byArtist.forEach { list -> list.getOrNull(round)?.let { pool.songs[it.first.id] }?.let { out += it } }
        }
        return out.take(80)
    }

    /** Whatever is popular in the listener's own world: what the catalogue ranks first for their top artists and genres. */
    private suspend fun popular(taste: Taste): List<Song> {
        val queries = taste.artists.take(10)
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

    private fun inGenre(artist: String, genre: String): Boolean = genre in familiesOf(artist)

    /**
     * Only [genre]. Every song here is by an artist whose genres were looked up and are in it — an artist not yet
     * known is looked up first, and one that cannot be told is left out, never guessed in. In order: the
     * listener's own songs of it; songs from the radios of those; the songs of the artists the genre's chart
     * puts first.
     */
    private suspend fun genre(pool: DjPool.Loaded, heard: List<DjTrack>, genre: String, limit: Int): List<Song> {
        val mine = heard.filter { it.localUri == null && (inGenre(it.leadArtist, genre) || it.genre?.let(::family) == genre) }
            .sortedByDescending { it.plays + it.plays30 * 2 }
        val own = mine.take(30).shuffled().take(limit).mapNotNull { pool.songs[it.id] }
        val seeds = mine.take(10).shuffled().take(4).map { it.id }
        val radios = withContext(Dispatchers.IO) {
            coroutineScope { seeds.map { id -> async { YtMusicRepository.radio(id).getOrNull().orEmpty() } }.awaitAll() }
        }
        val charted = withContext(Dispatchers.IO) { ArtistFacts.chartArtistsIn { family(it) == genre } }
        val charts = coroutineScope {
            charted.take(10).map { artist ->
                async { searchSongs(artist).filter { DjTrack.leadOf(it.artist).equals(artist, ignoreCase = true) }.take(3) }
            }.awaitAll()
        }
        val candidates = (radios.flatten() + charts.flatten()).distinctBy { it.videoId }
        // Each candidate's artist is looked up (a few at a time) before it can count as the genre.
        val unknown = candidates.map { DjTrack.leadOf(it.artist) }.distinct()
            .filter { ArtistFacts.genresForDj(it).isEmpty() }.take(40)
        withContext(Dispatchers.IO) {
            val gate = kotlinx.coroutines.sync.Semaphore(4)
            coroutineScope {
                unknown.map { a -> async { gate.acquire(); try { ArtistFacts.fetchForDj(a) } finally { gate.release() } } }.awaitAll()
            }
        }
        val related = radios.flatten().filter { inGenre(DjTrack.leadOf(it.artist), genre) }
        val fromCharts = charts.flatten().filter { inGenre(DjTrack.leadOf(it.artist), genre) }
        android.util.Log.i("AutoplayMood", "genre $genre: own=${own.size} radio=${radios.sumOf { it.size }}→${related.size} chart=${charted.size}→${fromCharts.size}")
        return interleave(listOf(own, related.shuffled(), fromCharts), perArtist = 3)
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
