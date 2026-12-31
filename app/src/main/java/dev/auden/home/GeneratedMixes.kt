package dev.auden.home

import com.music.bitchord.data.local.withoutLeftOut
import android.content.Context
import android.util.Log
import com.music.bitchord.data.AppleArtistGenres
import com.music.bitchord.data.OfflinePlaylists
import com.music.bitchord.data.YtMusicRepository
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.artworkAt
import com.music.bitchord.data.model.TopPick
import com.music.bitchord.data.model.TopPickKind
import com.music.bitchord.data.stats.ArtistFacts
import com.music.bitchord.data.stats.ListeningStats
import com.music.bitchord.data.stats.TrackEntry
import com.music.bitchord.ui.components.AppMixCoverVideos
import dev.auden.library.db.AudenDb
import dev.auden.toppicks.TopPickStore
import dev.auden.toppicks.toSong
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.Locale
import kotlin.random.Random

/**
 * The lists Auden makes for the listener each day, from what they play: **In loop** (the thirty songs they repeat
 * most), a **genre mix** of only artists they already play, **new music** along their lines, and **because you like**
 * a song they play over and over. 
 * and each is made again once a day, or the first time it can be (offline, a list that needs YouTube Music waits).
 *
 * What is played is the device's own record ([ListeningStats]); YouTube Music's radio is only asked, as nobody, for
 * songs like one the listener chose. Nothing here touches an account.
 */
object GeneratedMixes {
    /** A list's page id: a local page, so it opens on the device's own page machinery. */
    const val PAGE_PREFIX = "local:mix:"

    private const val FILE = "generated_mixes.json"
    private const val NEXT_FILE = "generated_mixes_next.json"
    private const val SIZE = 30

    /** Fewer songs than this and the list is not worth showing. */
    private const val MIN_SONGS = 6
    private const val TOP_ARTISTS = 40
    private const val SAME_GENRE_OVERLAP = 0.7
    private const val ARTISTS_POOL = 14
    private const val ARTISTS_IN_MIX = 6
    private const val LIKES_SIZE = 50
    private const val REDISCOVER_AFTER_DAYS = 45L
    private const val DAY_MS = 86_400_000L

    data class Mix(
        val id: String,
        val kind: TopPickKind,
        /** The genre, or the song a "because" list is about; empty for the others. */
        val title: String,
        /** The artists in a genre mix, or the artist of the song a "because" list is about. */
        val subtitle: String,
        val images: List<String>,
        val songs: List<Song>,
        /** The day it was made, `2026-11-20`. */
        val day: String,
        /** Made only of what played with no connection: not the day's list once there is one. */
        val onlyHere: Boolean = false,
    ) {
        val pageId: String get() = PAGE_PREFIX + id
    }

    /** Pixels a cover's picture is asked for at: the cover is drawn at most ~576 px across on a phone. */
    private const val COVER_PX = 544

    private val _mixes = MutableStateFlow<List<Mix>>(emptyList())
    val mixes: StateFlow<List<Mix>> = _mixes.asStateFlow()

    private val order = listOf(
        TopPickKind.IN_LOOP, TopPickKind.NEW_FOR_YOU, TopPickKind.LIKES_MIX, TopPickKind.BECAUSE_YOU_LIKE,
        TopPickKind.GENRE_MIX, TopPickKind.DEEP_CUTS, TopPickKind.REDISCOVER, TopPickKind.ONE_YEAR_AGO,
    )

    /** Each list's place, by the id of the list in it. */
    private val GENRE_SLOTS = listOf("genre")
    private val slots = listOf("loop", "new", "likes", "because") + GENRE_SLOTS + listOf("deep", "rediscover", "year")

    private fun kindOf(slot: String): TopPickKind = when {
        slot.startsWith("genre") -> TopPickKind.GENRE_MIX
        else -> when (slot) {
            "loop" -> TopPickKind.IN_LOOP
            "new" -> TopPickKind.NEW_FOR_YOU
            "likes" -> TopPickKind.LIKES_MIX
            "because" -> TopPickKind.BECAUSE_YOU_LIKE
            "deep" -> TopPickKind.DEEP_CUTS
            "rediscover" -> TopPickKind.REDISCOVER
            else -> TopPickKind.ONE_YEAR_AGO
        }
    }
    private val mutex = Mutex()
    private val json = Json { ignoreUnknownKeys = true }

    fun get(pageId: String): Mix? = downloaded(pageId) ?: _mixes.value.firstOrNull { it.pageId == pageId }

    /**
     * The downloaded edition of a list, shown in its place: today's, and with no source music whichever was last
     * downloaded, since that is the one that plays.
     */
    private fun downloaded(pageId: String): Mix? {
        val pick = TopPickStore.state.picks[pageId] ?: return null
        if (pick.day != LocalDate.now().toString() && !dev.auden.profile.Profiles.sourcesBlocked) return null
        val record = com.music.bitchord.download.Downloads.collections.value[pageId] ?: return null
        val songs = record.tracks.map { it.toSong() }
        if (songs.isEmpty()) return null
        return Mix(pageId.removePrefix(PAGE_PREFIX), pick.kind, pick.title, pick.subtitle, pick.images, songs, pick.day)
    }

    /** The cards for Home's Top Picks row. */
    // Drawn anew each time Home is loaded, so its row comes up in another order each time.
    @Volatile private var launchOrder = order.shuffled()

    /** Puts the row in another order; asked each time Home is loaded or refreshed. */
    fun reshuffle() {
        launchOrder = order.shuffled()
    }

    fun picks(mixes: List<Mix> = _mixes.value): List<TopPick> = withDownloaded(mixes).sortedBy { launchOrder.indexOf(it.kind) }.map {
        TopPick(kind = it.kind, title = it.title, subtitle = it.subtitle, images = it.images, browseId = it.pageId)
    }

    /** [mixes] with the downloaded editions in their places, and those of lists that could not be made today. */
    private fun withDownloaded(mixes: List<Mix>): List<Mix> {
        val ids = mixes.mapTo(HashSet()) { it.pageId }
        return mixes.map { downloaded(it.pageId) ?: it } +
            TopPickStore.state.picks.keys.filter { it !in ids }.mapNotNull(::downloaded)
    }

    /**
     * Today's list [pageId], for its download to follow: the one on screen if it is today's, else the one made ahead
     * for today, else one made now and staged, so the app later shows that same one. Null when there is none today.
     */
    suspend fun todays(context: Context, pageId: String): Mix? = mutex.withLock {
        val app = context.applicationContext
        val id = pageId.removePrefix(PAGE_PREFIX)
        val now = LocalDateTime.now()
        val today = now.toLocalDate().toString()
        fun usable(mix: Mix?) = mix?.takeIf { it.day.startsWith(today) && !it.onlyHere }
        val stored = withContext(Dispatchers.IO) { loadStaged(app); read(File(app.filesDir, FILE)) }
        usable((_mixes.value.ifEmpty { stored }).firstOrNull { it.id == id })?.let { return@withLock it }
        usable(synchronized(stagedLock) { staged[id]?.mix })?.let { return@withLock it }
        val made = runCatching { build(app, today, slotOf(now), listOf(id)) }
            .onFailure { Log.w("GeneratedMixes", "could not build: ${it.message}") }
            .getOrDefault(emptyList())
        val mix = usable(made.firstOrNull { it.id == id }) ?: return@withLock null
        val plays = withContext(Dispatchers.IO) { ListeningStats.heardTracks().sumOf { it.plays } }
        synchronized(stagedLock) { staged[id] = Staged(mix, System.currentTimeMillis(), plays) }
        withContext(Dispatchers.IO) { saveStaged(app) }
        mix
    }

    /**
     * Puts the lists that are due on screen. A list is due when its day has changed (**In loop**: when its hour has),
     * and what takes its place is the one made ahead of time by [stageNext] — its cover already filmed — so opening
     * the app never waits on a list or on a cover. Only a list with nothing staged, and so old that keeping it would
     * show the listener something stale, is made on the spot. What was made earlier stays until it can be replaced, so
     * a morning without a connection does not empty the row. [force] makes every list now.
     */
    suspend fun ensureToday(context: Context, forced: Boolean = false) = mutex.withLock {
        val app = context.applicationContext
        // The setting for what the lists are made of changed since they were: they are made again.
        val madeOf = offlineOnly() to dev.auden.profile.Profiles.usesSources
        val changed = madeFor != null && madeFor != madeOf
        val force = forced || changed
        madeFor = madeOf
        if (changed) synchronized(stagedLock) { staged.clear() }
        val file = File(app.filesDir, FILE)
        val now = LocalDateTime.now()
        val today = now.toLocalDate().toString()
        val slot = slotOf(now)
        val stored = withContext(Dispatchers.IO) { read(file) }
        if (_mixes.value.isEmpty() && stored.isNotEmpty()) _mixes.value = stored
        withContext(Dispatchers.IO) { loadStaged(app) }
        val current = _mixes.value.associateBy { it.id }
        val promoted = HashMap<String, Mix>()
        val wanted = mutableListOf<String>()
        for (slot in slots) {
            val kind = kindOf(slot)
            val cur = current[slot]
            val stamp = if (kind == TopPickKind.IN_LOOP) slot else today
            if (!force && cur?.day == stamp && !(cur.onlyHere && !offlineOnly())) continue
            val next = if (force) null else synchronized(stagedLock) { staged[slot] }
            when {
                // A year-ago list is about its own date: one staged for another day is not used.
                next != null && !(kind == TopPickKind.ONE_YEAR_AGO && next.mix.day != today) &&
                    (cur == null || AppMixCoverVideos.isReady(kind, next.mix.images, next.mix.title) || tooOld(cur, now)) -> {
                    promoted[slot] = next.mix.copy(day = stamp)
                    synchronized(stagedLock) { staged.remove(slot) }
                }
                // Not ready yet, and what is on screen is recent enough: it stays until the next one is.
                cur != null && !force && !tooOld(cur, now) -> Unit
                else -> wanted += slot
            }
        }
        val built = if (wanted.isEmpty()) emptyMap() else runCatching { build(app, today, slot, wanted) }
            .onFailure { Log.w("GeneratedMixes", "could not build: ${it.message}") }
            .getOrDefault(emptyList())
            .associateBy { it.id }
        // A list that could not be made again of what is here does not stay as it was, with songs that are not.
        val merged = slots.mapNotNull { promoted[it] ?: built[it] ?: current[it].takeUnless { changed && offlineOnly() } }
        if (promoted.isNotEmpty()) withContext(Dispatchers.IO) { saveStaged(app) }
        if (merged != _mixes.value) {
            _mixes.value = merged
            withContext(Dispatchers.IO) { write(file, merged) }
        }
        withContext(Dispatchers.IO) { keepCovers() }
    }

    /** Whether a list on screen is too old to keep showing while the next one is made: a few hours for **In loop**, two days for the rest. */
    private fun tooOld(mix: Mix, now: LocalDateTime): Boolean = runCatching {
        if (mix.kind == TopPickKind.IN_LOOP) Duration.between(LocalDateTime.parse(mix.day + ":00"), now).toHours() >= 3
        else !LocalDate.parse(mix.day).isAfter(now.toLocalDate().minusDays(2))
    }.getOrDefault(true)

    /** Which hour of the clock [t] falls in, e.g. `2026-12-06T10`: what **In loop** is stamped with. */
    private fun slotOf(t: LocalDateTime): String = "${t.toLocalDate()}T%02d".format(t.hour)

    // ---- Making them ahead ---------------------------------------------------------------------------------------

    private class Staged(val mix: Mix, val builtAt: Long, val plays: Int)

    private val stagedLock = Any()
    private val staged = HashMap<String, Staged>()
    private var stagedLoaded = false
    private val stageMutex = Mutex()
    private const val STAGE_REFRESH_MS = 3L * 3_600_000L

    /**
     * Makes the next edition of every list while the app is open and the listener is not waiting on anything: the next
     * hour's **In loop**, tomorrow's of the others. Each is kept, and its cover is filmed right away, so that when its
     * time comes — whenever the app is next opened — [ensureToday] only has to put it on screen. A list already staged
     * is made again, from what has been played since, when it is a few hours old.
     */
    suspend fun stageNext(context: Context) {
        if (!stageMutex.tryLock()) return
        try {
            val app = context.applicationContext
            withContext(Dispatchers.IO) { loadStaged(app) }
            val now = LocalDateTime.now()
            val plays = withContext(Dispatchers.IO) { ListeningStats.heardTracks().sumOf { it.plays } }
            val wanted = slots.filter { slot ->
                val s = synchronized(stagedLock) { staged[slot] }
                s == null || (kindOf(slot) != TopPickKind.IN_LOOP && System.currentTimeMillis() - s.builtAt > STAGE_REFRESH_MS && plays > s.plays)
            }
            if (wanted.isNotEmpty()) {
                val built = runCatching { build(app, now.toLocalDate().plusDays(1).toString(), slotOf(now.plusHours(1)), wanted) }
                    .onFailure { Log.w("GeneratedMixes", "could not stage: ${it.message}") }
                    .getOrDefault(emptyList())
                val at = System.currentTimeMillis()
                synchronized(stagedLock) { built.forEach { staged[it.id] = Staged(it, at, plays) } }
                withContext(Dispatchers.IO) { saveStaged(app) }
            }
            synchronized(stagedLock) { staged.values.map { it.mix } }.forEach { AppMixCoverVideos.prefilm(it.kind, it.images, it.title) }
            withContext(Dispatchers.IO) { keepCovers() }
        } finally {
            stageMutex.unlock()
        }
    }

    /** The covers of the lists on screen and of those staged are the only videos worth keeping. */
    private fun keepCovers() {
        val all = withDownloaded(_mixes.value) + _mixes.value + synchronized(stagedLock) { staged.values.map { it.mix } }
        AppMixCoverVideos.keepOnly(all.map { Triple(it.kind, it.images, it.title) })
    }

    @Serializable
    private data class StoredStaged(val mix: StoredMix, val builtAt: Long, val plays: Int)

    private fun loadStaged(app: Context) {
        if (stagedLoaded) return
        stagedLoaded = true
        runCatching {
            val file = File(app.filesDir, NEXT_FILE)
            if (!file.exists()) return
            val list = json.decodeFromString<List<StoredStaged>>(file.readText())
            synchronized(stagedLock) { list.forEach { staged[it.mix.id] = Staged(fromStored(it.mix), it.builtAt, it.plays) } }
        }
    }

    private fun saveStaged(app: Context) {
        val list = synchronized(stagedLock) { staged.values.map { StoredStaged(toStored(it.mix), it.builtAt, it.plays) } }
        runCatching { File(app.filesDir, NEXT_FILE).writeText(json.encodeToString(list)) }
    }

    // ---- Making them -------------------------------------------------------------------------------------------

    /**
     * What the lists on screen were made of, so a change makes them again: whether of the device alone, and in which mode,
     * since the cache is part of the device only in Streaming.
     */
    @Volatile private var madeFor: Pair<Boolean, Boolean>? = null

    /** In Local, or offline by the profile's choice: the lists are made of songs that play from the device and of nothing else. */
    private fun offlineOnly(): Boolean = dev.auden.profile.Profiles.answers.recommendOnlyHere

    private suspend fun build(app: Context, today: String, slot: String, wantedSlots: List<String>): List<Mix> = withContext(Dispatchers.IO) {
        val wanted = wantedSlots.map(::kindOf).toSet()
        val onlyHere = offlineOnly()
        val here = if (onlyHere) runCatching { dev.auden.offline.OfflineSearch.availableIds(app) }.getOrDefault(emptySet()) else emptySet()
        val leftOut = com.music.bitchord.data.local.LocalLeftOut.uris(app)
        val heard = ListeningStats.heardTracks()
            .filter { it.title.isNotBlank() && it.plays > 0 && it.id !in leftOut && (!onlyHere || it.id in here) }
        if (heard.isEmpty()) return@withContext emptyList()
        val cutoff = LocalDate.parse(today).minusDays(30).toString()
        fun recent(e: TrackEntry) = e.days.filterKeys { it >= cutoff }.values.sumOf { it.plays }
        val ranked = heard.sortedWith(compareByDescending<TrackEntry> { recent(it) }.thenByDescending { it.plays })
        // Changes with the day, so a list picked among a few candidates is another one tomorrow.
        val daySeed = today.hashCode().toLong().let { if (it < 0) -it else it }
        val out = mutableListOf<Mix>()
        val heardIds = heard.mapTo(HashSet()) { it.id }
        if (TopPickKind.IN_LOOP in wanted) inLoop(ranked, ::recent, slot)?.let(out::add)
        if (TopPickKind.LIKES_MIX in wanted) likesMix(daySeed, today)?.let(out::add)
        if (TopPickKind.REDISCOVER in wanted) rediscover(heard, daySeed, today)?.let(out::add)
        if (TopPickKind.ONE_YEAR_AGO in wanted) oneYearAgo(heard, today)?.let(out::add)
        if (TopPickKind.GENRE_MIX in wanted) {
            val tagged = runCatching { AudenDb.get(app).tracks().all().withoutLeftOut(com.music.bitchord.data.local.LocalLeftOut.uris(app)) }
                .getOrDefault(emptyList())
            val made = genreMixes(app, tagged, heard, here.takeIf { onlyHere }, daySeed, today)
            // The ids the mixes go under are the genre slots that are due, in order.
            wantedSlots.filter { kindOf(it) == TopPickKind.GENRE_MIX }.forEachIndexed { i, id -> made.getOrNull(i)?.let { out += it.copy(id = id) } }
        }
        // These ask YouTube Music, as nobody, for songs like the ones the listener plays; the seeds are streamed songs.
        val seeds = ranked.filter { isStream(it.id) && it.plays >= 2 }.take(8)
        val becauseSeed = seeds.getOrNull((daySeed % minOf(3, seeds.size).coerceAtLeast(1)).toInt())
        if (onlyHere) {
            // Only what plays with no connection: the lists that ask YouTube Music are not made, and the others keep the songs that are here.
            return@withContext out.mapNotNull { mix ->
                val kept = mix.songs.filter { it.videoId in here || it.localUri != null }
                if (kept.size < MIN_SONGS) null else mix.copy(songs = kept, onlyHere = true)
            }
        }
        if (TopPickKind.BECAUSE_YOU_LIKE in wanted && becauseSeed != null) because(becauseSeed, today)?.let(out::add)
        if (TopPickKind.NEW_FOR_YOU in wanted) {
            newForYou(seeds.filter { it.id != becauseSeed?.id }, heardIds, daySeed, today)?.let(out::add)
        }
        if (TopPickKind.DEEP_CUTS in wanted) deepCuts(ranked, heardIds, daySeed, today)?.let(out::add)
        out
    }

    private fun inLoop(ranked: List<TrackEntry>, recent: (TrackEntry) -> Int, slot: String): Mix? {
        val thirtyDays = ranked.filter { recent(it) >= 2 }.take(SIZE)
        // Not enough in the last thirty days: the most repeated of all time stands in.
        val list = if (thirtyDays.size >= MIN_SONGS) thirtyDays else ranked.filter { it.plays >= 2 }.sortedByDescending { it.plays }.take(SIZE)
        if (list.size < MIN_SONGS) return null
        val songs = list.shuffled().map(::toSong)
        return Mix("loop", TopPickKind.IN_LOOP, "", "", covers(songs), songs, slot)
    }

    /** One song of a library, and how often it has been played. */
    private class Cand(val song: Song, var plays: Int)

    private fun primaryArtist(credit: String): String =
        com.music.bitchord.data.ArtistSplitter.split(credit).firstOrNull() ?: credit.trim()

    /**
     * Every song the listener has with an artist, by artist: what they have played, and also what they have only kept —
     * the likes, the playlists, the downloads — since a genre the listener has a lot of music in is theirs whether or not
     * it is what they put on lately. [here] limits it to what plays with no connection.
     */
    private suspend fun libraryByArtist(app: Context, heard: List<TrackEntry>, here: Set<String>?): Map<String, Map<String, Cand>> {
        val byArtist = HashMap<String, LinkedHashMap<String, Cand>>()
        fun add(song: Song, plays: Int) {
            if (song.title.isBlank() || song.videoId.isBlank()) return
            if (here != null && song.videoId !in here && song.localUri == null) return
            val artist = primaryArtist(song.artist)
            if (artist.isBlank() || artist.startsWith("<unknown", ignoreCase = true)) return
            val bucket = byArtist.getOrPut(artist) { LinkedHashMap() }
            val own = bucket[song.videoId]
            if (own == null) bucket[song.videoId] = Cand(song, plays) else own.plays = maxOf(own.plays, plays)
        }
        heard.forEach { add(toSong(it), it.plays) }
        OfflinePlaylists.playlists.value.firstOrNull { it.isLiked }?.songs.orEmpty().forEach { add(it, 0) }
        dev.auden.library.LocalPlaylists.playlists.value.forEach { list -> list.songs.forEach { add(it, 0) } }
        runCatching { com.music.bitchord.download.Downloads.getDownloadedSongs(app) }.getOrDefault(emptyList()).forEach { add(it, 0) }
        return byArtist
    }

    /** How much of the listener's library an artist is: the songs kept, and what was played of them counted for a part. */
    private fun presence(songs: Map<String, Cand>): Double = songs.size + 0.25 * songs.values.sumOf { it.plays }

    /**
     * The day's genre mix (one per [GENRE_SLOTS] slot, each of another genre), from the artists the listener has the most of — whether they play
     * them most or only keep them. The genres come from the whole library, not from the few most played.
     */
    private suspend fun genreMixes(app: Context, tagged: List<dev.auden.library.db.TrackEntity>, heard: List<TrackEntry>, here: Set<String>?, daySeed: Long, today: String): List<Mix> {
        val library = libraryByArtist(app, heard, here)
        val top = library.entries.sortedByDescending { presence(it.value) }.take(TOP_ARTISTS)
        // Genres from Last.fm when this build has its key, and from the tags of files in the library besides.
        val tags = tagged.filter { !it.genre.isNullOrBlank() }.groupBy({ primaryArtist(it.artist).lowercase(Locale.ROOT) }, { it.genre!!.lowercase(Locale.ROOT) })
        seedAppleGenres(app)
        val genresOf = top.associate { (artist, _) ->
            ArtistFacts.fetchForDj(artist)
            val lastFm = ArtistFacts.genresForDj(artist)
            val files = tags[artist.lowercase(Locale.ROOT)].orEmpty()
            // Apple's catalogue files every artist under one main genre, with no key: what groups them when neither
            // Last.fm (a key this build may not have) nor the files' own tags say anything.
            val apple = if (lastFm.isEmpty() && files.isEmpty()) listOfNotNull(
                if (dev.auden.profile.Profiles.artworkOnline) AppleArtistGenres.genreOf(artist)
                else AppleArtistGenres.snapshot()[com.music.bitchord.data.AppleCatalogue.matchKey(artist)]?.takeIf { it.isNotEmpty() },
            ) else emptyList()
            artist to (lastFm + files + apple)
                .map { it.trim().lowercase(Locale.ROOT) }.filter { it.isNotBlank() && it !in IGNORED_TAGS }.distinct().take(3)
        }
        saveAppleGenres(app)
        val weight = HashMap<String, Int>()
        val members = LinkedHashMap<String, MutableList<String>>()
        top.forEach { (artist, songs) ->
            val share = presence(songs).toInt().coerceAtLeast(1)
            genresOf[artist].orEmpty().forEach { genre ->
                weight[genre] = (weight[genre] ?: 0) + share
                members.getOrPut(genre) { mutableListOf() } += artist
            }
        }
        val rng = rngFor(daySeed)
        val out = mutableListOf<Mix>()
        for (genre in chooseGenres(weight, members, rng)) {
            if (out.size >= GENRE_SLOTS.size) break
            val artists = chooseArtists(members.getValue(genre), rng)
            // Only these artists, one song from each in turn: a few of an artist's best, in a different order each day.
            val queues = artists.map { artist ->
                val own = library.getValue(artist).values.sortedByDescending { it.plays }
                (own.take(6).shuffled(Random(rng.nextLong())) + own.drop(6)).toMutableList()
            }
            val picked = mutableListOf<Song>()
            while (picked.size < SIZE && queues.any { it.isNotEmpty() }) queues.forEach { q -> if (q.isNotEmpty() && picked.size < SIZE) picked += q.removeAt(0).song }
            if (picked.size < MIN_SONGS) continue
            // Three portraits first — the cover's strips — then sleeves for when an artist has no photograph.
            val faces = artists.mapNotNull { ArtistFacts.imageFor(it).artworkAt(COVER_PX) }.distinct().take(3).let { it + covers(picked, 3 - it.size + 1) }
            val title = genre.split(' ', '-').joinToString(" ") { w -> w.replaceFirstChar { it.titlecase(Locale.getDefault()) } }
            out += Mix("genre", TopPickKind.GENRE_MIX, title, artists.take(3).joinToString(", "), faces.distinct().take(4), picked, today)
        }
        return out
    }

    /**
     * A generator for the day's choices. A day's seed is the hash of its date, one more than yesterday's, and
     * [java.util.Random] seeded with neighbouring numbers answers its first draws nearly the same: the seed is scrambled first.
     */
    internal fun rngFor(seed: Long): java.util.Random {
        var z = seed + -0x61c8864680b583ebL
        z = (z xor (z ushr 30)) * -0x40a7b892e31b1a47L
        z = (z xor (z ushr 27)) * -0x6b2fb644ecceee15L
        return java.util.Random(z xor (z ushr 31))
    }

    /**
     * The genres of the library in the order today's mixes are made of them: every genre with at least two artists, each
     * sound once (genres that are the same listening under another name — "rock", "alternative", "alternative rock" over the
     * same artists — count as one), drawn at random with a weight that grows with how much music the listener has in
     * it, but only as its square root: a genre of a few artists comes up on its own days and is not shut out by the one
     * the listener plays most.
     */
    internal fun chooseGenres(weight: Map<String, Int>, members: Map<String, List<String>>, rng: java.util.Random): List<String> {
        val ranked = weight.entries.filter { (genre, _) -> members[genre].orEmpty().size >= 2 }.sortedByDescending { it.value }
        val distinct = mutableListOf<String>()
        for ((genre, _) in ranked) {
            val mine = members.getValue(genre).toSet()
            val same = distinct.any { other ->
                val theirs = members.getValue(other).toSet()
                (mine intersect theirs).size.toDouble() / minOf(mine.size, theirs.size) >= SAME_GENRE_OVERLAP
            }
            if (!same) distinct += genre
        }
        // Few separate genres: whatever the listener has, in its own variants, rather than one forever.
        val pool = if (distinct.size >= 3) distinct else ranked.map { it.key }
        // Weighted draw without replacement: the smallest of -ln(u)/w comes first.
        return pool.sortedBy { genre -> -Math.log(1.0 - rng.nextDouble()) / Math.sqrt(weight.getValue(genre).toDouble().coerceAtLeast(1.0)) }
    }

    /** Up to six of a genre's artists: the one played most always, the rest drawn from the others so the faces change from day to day. */
    internal fun chooseArtists(inGenre: List<String>, rng: java.util.Random): List<String> {
        val pool = inGenre.distinct().take(ARTISTS_POOL)
        if (pool.size <= ARTISTS_IN_MIX) return pool
        val rest = pool.drop(1).toMutableList().also { java.util.Collections.shuffle(it, rng) }
        return listOf(pool.first()) + rest.take(ARTISTS_IN_MIX - 1)
    }

    private suspend fun because(seed: TrackEntry, today: String): Mix? {
        val similar = YtMusicRepository.radio(seed.id).getOrNull().orEmpty()
            .filter { it.videoId != seed.id && it.videoId.isNotBlank() }.distinctBy { it.videoId }.take(SIZE)
        if (similar.size < MIN_SONGS) return null
        // The song itself first: its cover is the one the echoes widen out of; the songs like it circle round it.
        val images = (listOfNotNull(seed.art?.takeIf { it.isNotBlank() }) + covers(similar, 6)).distinct().take(7)
        return Mix("because", TopPickKind.BECAUSE_YOU_LIKE, seed.title, seed.artist, images, similar, today)
    }

    private suspend fun newForYou(seeds: List<TrackEntry>, heardIds: Set<String>, daySeed: Long, today: String): Mix? {
        if (seeds.isEmpty()) return null
        val start = (daySeed % seeds.size).toInt()
        val chosen = (0 until minOf(3, seeds.size)).map { seeds[(start + it) % seeds.size] }
        val lists = chosen.map { seed -> YtMusicRepository.radio(seed.id).getOrNull().orEmpty() }
        // One from each radio in turn, nothing already played, nothing twice.
        val seen = HashSet<String>()
        val songs = mutableListOf<Song>()
        var index = 0
        while (songs.size < SIZE && lists.any { index < it.size }) {
            lists.forEach { list ->
                val song = list.getOrNull(index)
                if (song != null && songs.size < SIZE && song.videoId !in heardIds && seen.add(song.videoId)) songs += song
            }
            index++
        }
        if (songs.size < MIN_SONGS) return null
        return Mix("new", TopPickKind.NEW_FOR_YOU, "", "", covers(songs, 12), songs, today)
    }

    private fun likesMix(daySeed: Long, today: String): Mix? {
        val liked = OfflinePlaylists.playlists.value.firstOrNull { it.isLiked }?.songs.orEmpty().filter { it.title.isNotBlank() }
        if (liked.size < MIN_SONGS) return null
        // Every like, in another order each day: the list people put on when they just want what they like.
        val songs = liked.shuffled(Random(daySeed)).take(LIKES_SIZE)
        return Mix("likes", TopPickKind.LIKES_MIX, "", "", covers(songs, 12), songs, today)
    }

    private fun rediscover(heard: List<TrackEntry>, daySeed: Long, today: String): Mix? {
        val since = System.currentTimeMillis() - REDISCOVER_AFTER_DAYS * DAY_MS
        // Played a lot once, and not for a while; a different handful of them each day.
        val pool = heard.filter { it.plays >= 4 && it.last in 1 until since }.sortedByDescending { it.plays }.take(SIZE * 2)
        if (pool.size < MIN_SONGS) return null
        val songs = pool.shuffled(Random(daySeed)).take(SIZE).map(::toSong)
        return Mix("rediscover", TopPickKind.REDISCOVER, "", "", covers(songs), songs, today)
    }

    private fun oneYearAgo(heard: List<TrackEntry>, today: String): Mix? {
        val then = LocalDate.parse(today).minusYears(1)
        val from = then.minusDays(7).toString()
        val to = then.plusDays(7).toString()
        // What was played the fortnight around this day a year ago, the most played first.
        val played = heard.map { e -> e to e.days.filterKeys { it in from..to }.values.sumOf { it.plays } }
            .filter { (_, plays) -> plays > 0 }
            .sortedByDescending { (_, plays) -> plays }
            .take(SIZE)
            .map { (e, _) -> toSong(e) }
        if (played.size < MIN_SONGS) return null
        return Mix("year", TopPickKind.ONE_YEAR_AGO, then.year.toString(), "", covers(played), played, today)
    }

    private suspend fun deepCuts(ranked: List<TrackEntry>, heardIds: Set<String>, daySeed: Long, today: String): Mix? {
        // The artists played most lately with a page on YouTube Music; one of the first three, a different one daily.
        val artists = ranked.mapNotNull { e -> e.artistId?.takeIf { it.startsWith("UC") }?.let { it to e.artist } }
            .distinctBy { it.first }.take(3)
        if (artists.isEmpty()) return null
        val (artistId, name) = artists[(daySeed % artists.size).toInt()]
        val page = YtMusicRepository.artistLanding(artistId).getOrNull() ?: return null
        val more = page.moreSongsBrowseId?.removePrefix("VL")?.let { YtMusicRepository.playlistAsAudio(it).getOrNull() }.orEmpty()
        // Their songs the listener has not played yet.
        val songs = (page.songs + more).filter { it.videoId.isNotBlank() && it.videoId !in heardIds }
            .distinctBy { it.videoId }.take(SIZE)
        if (songs.size < MIN_SONGS) return null
        val artist = page.name?.takeIf { it.isNotBlank() } ?: name
        val images = (listOfNotNull(page.thumbnailUrl?.takeIf { it.isNotBlank() }) + covers(songs)).distinct().take(4)
        return Mix("deep", TopPickKind.DEEP_CUTS, artist, "", images, songs, today)
    }

    // ---- Apple's genres, kept between launches --------------------------------------------------------------------

    private const val GENRES_FILE = "artist_genres.json"
    @Volatile private var genresSeeded = false

    private fun seedAppleGenres(app: Context) {
        if (genresSeeded) return
        genresSeeded = true
        runCatching {
            val file = File(app.filesDir, GENRES_FILE)
            if (file.exists()) AppleArtistGenres.seed(json.decodeFromString<Map<String, String>>(file.readText()))
        }
    }

    private fun saveAppleGenres(app: Context) {
        runCatching { File(app.filesDir, GENRES_FILE).writeText(json.encodeToString(AppleArtistGenres.snapshot())) }
    }

    // ---- Helpers -----------------------------------------------------------------------------------------------

    private val IGNORED_TAGS = setOf("seen live", "favorites", "favourites", "albums i own", "all", "under 2000 listeners", "spotify")

    private fun isStream(id: String) = id.length == 11 && id.all { it.isLetterOrDigit() || it == '_' || it == '-' }

    /** The songs' pictures a cover can really show: a file that is gone, or that is another install's, stays out. */
    private fun covers(songs: List<Song>, count: Int = 4): List<String> =
        songs.mapNotNull { it.thumbnailUrl?.takeIf(String::isNotBlank) }.distinct().filter(::readable)
            // A song's thumbnail arrives at the size of a list row; the cover is shown large, so ask for its size.
            .map { it.artworkAt(COVER_PX) ?: it }.distinct().take(count)

    private fun readable(url: String): Boolean =
        !url.startsWith("file:") || runCatching { File(java.net.URI(url)).canRead() }.getOrDefault(false)

    private fun toSong(e: TrackEntry) = Song(
        videoId = e.id, title = e.title, artist = e.artist, thumbnailUrl = e.art,
        albumName = e.album, artistId = e.artistId, albumId = e.albumId,
        localUri = e.id.takeIf { it.startsWith("content://") || it.startsWith("file://") },
    )

    // ---- Keeping them ------------------------------------------------------------------------------------------

    @Serializable
    private data class StoredSong(
        val id: String, val title: String, val artist: String, val art: String? = null,
        val album: String? = null, val artistId: String? = null, val albumId: String? = null, val uri: String? = null,
    )

    @Serializable
    private data class StoredMix(
        val id: String, val kind: TopPickKind, val title: String, val subtitle: String,
        val images: List<String>, val songs: List<StoredSong>, val day: String, val onlyHere: Boolean = false,
    )

    private fun toStored(m: Mix) = StoredMix(
        m.id, m.kind, m.title, m.subtitle, m.images,
        m.songs.map { StoredSong(it.videoId, it.title, it.artist, it.thumbnailUrl, it.albumName, it.artistId, it.albumId, it.localUri) },
        m.day, m.onlyHere,
    )

    private fun write(file: File, mixes: List<Mix>) {
        runCatching { file.writeText(json.encodeToString(mixes.map(::toStored))) }
    }

    private fun fromStored(m: StoredMix): Mix {
        val songs = m.songs.map { Song(videoId = it.id, title = it.title, artist = it.artist, thumbnailUrl = it.art, albumName = it.album, artistId = it.artistId, albumId = it.albumId, localUri = it.uri) }
        // A wall of sleeves is made from the list's own songs, so one kept from before still gets all it can show.
        val images = when (m.kind) {
            TopPickKind.LIKES_MIX, TopPickKind.NEW_FOR_YOU -> covers(songs, 12).ifEmpty { m.images }
            // Stored from when the pictures came in at their smallest size; asked again at the cover's size.
            else -> m.images.map { it.artworkAt(COVER_PX) ?: it }
        }
        return Mix(m.id, m.kind, m.title, m.subtitle, images, songs, m.day, m.onlyHere)
    }

    private fun read(file: File): List<Mix> = runCatching {
        if (!file.exists()) return emptyList()
        json.decodeFromString<List<StoredMix>>(file.readText()).map(::fromStored)
    }.getOrDefault(emptyList())
}
