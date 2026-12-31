package dev.auden.autoplay

import com.music.bitchord.data.model.Song
import com.music.bitchord.playback.QueueBuilder
import dev.auden.dj.DjTrack
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ln
import kotlin.random.Random

/*
 * What AutoPlay plays with no source music: songs of the device near the one playing. Pure, so that it can be tested;
 * [DeviceAutoplay] reads what it chooses from.
 */

/** A song of the device with what choosing needs, worked out once for the whole library. */
class DeviceTrack(
    val song: Song,
    /** The families the genre chips are made of, the main one first. */
    val families: List<String> = emptyList(),
    val year: Int? = null,
    albumArtist: String? = null,
    val plays: Int = 0,
    val plays30: Int = 0,
) {
    /** Empty for a file that names nobody: two unknown artists are not the same artist. */
    val artists: Set<String> = if (isUnknown(song.artist)) emptySet() else QueueBuilder.artistSet(song.artist)
    val lead: String? = if (artists.isEmpty()) null else DjTrack.leadOf(song.artist).lowercase(Locale.ROOT)
    val albumArtist: String? = (albumArtist ?: song.localAlbumArtist)
        ?.takeUnless(::isUnknown)?.trim()?.lowercase(Locale.ROOT)
    val album: String? = song.albumName?.trim()?.lowercase(Locale.ROOT)?.takeIf { it.isNotEmpty() }
    val decade: Int? = year?.takeIf { it in 1900..2099 }?.let { it / 10 * 10 }
    val titleKey: String = QueueBuilder.normalisedTitle(song.title)

    private fun isUnknown(name: String): Boolean = name.trim().lowercase(Locale.ROOT).let {
        it.isEmpty() || it == "unknown artist" || it == "<unknown>"
    }
}

/**
 * The recordings already in [songs] and how late in them each was: by id, by file, or by title and artist, so that a
 * download and the file it is a copy of count as one. [QueueBuilder.isSameRecording]'s rule, indexed, because it is
 * asked of every song of the device. Files naming no artist are only the same if they also run as long.
 */
internal class HeardRecordings(songs: List<Song> = emptyList()) {
    private val ids = HashMap<String, Int>()
    private val titles = HashMap<String, MutableList<Pair<DeviceTrack, Int>>>()
    private var size = 0

    init {
        songs.forEach { add(DeviceTrack(it)) }
    }

    fun add(track: DeviceTrack) {
        val at = size++
        ids[track.song.videoId] = at
        track.song.localUri?.let { ids[it] = at }
        if (track.titleKey.isNotEmpty()) titles.getOrPut(track.titleKey) { ArrayList(1) } += track to at
    }

    /** Marks files known to be copies of something heard, whatever they are called. */
    fun addUris(uris: Collection<String>) {
        uris.forEach { ids.putIfAbsent(it, size++) }
    }

    /** Where [track] was last heard, or -1 for one never heard. */
    fun lastAt(track: DeviceTrack): Int {
        var found = ids[track.song.videoId] ?: -1
        track.song.localUri?.let { found = maxOf(found, ids[it] ?: -1) }
        titles[track.titleKey]?.forEach { (other, at) ->
            if (at <= found) return@forEach
            val same = if (track.artists.isEmpty() || other.artists.isEmpty()) {
                track.song.durationText == other.song.durationText
            } else {
                track.artists.any { it in other.artists }
            }
            if (same) found = at
        }
        return found
    }

    operator fun contains(track: DeviceTrack): Boolean = lastAt(track) >= 0
}

/** No more than this many songs of one artist in a batch, while there are others to take. */
private const val ARTIST_CAP = 2
private const val SEED_ARTIST_CAP = 3
private const val JITTER = 2.0

/** How near [track] is to [seed], with what the listener plays counting for it. */
internal fun nearness(track: DeviceTrack, seed: DeviceTrack): Double {
    var score = 0.0
    if (track.artists.any { it in seed.artists }) score += 4.0
    if (track.albumArtist != null && (track.albumArtist == seed.albumArtist || track.albumArtist in seed.artists)) score += 2.0
    if (track.families.any { it in seed.families }) score += 3.0
    if (track.decade != null && seed.decade != null) {
        val apart = abs(track.decade - seed.decade)
        score += if (apart == 0) 1.5 else if (apart == 10) 0.5 else 0.0
    }
    score += ln(1.0 + track.plays) * 0.6 + ln(1.0 + track.plays30) * 0.4
    return score
}

/**
 * Up to [limit] songs of [library] to play after [upcoming] (the playing song and what follows it), around [seed].
 *
 * [existing] is everything queued or suggested this session, the oldest first. None of it comes back while the device
 * has other music; when that runs out, what was heard longest ago does, but never what is still to be played. A
 * [genre] keeps to its songs, however few, unless it has nothing left and the queue is about to end.
 */
fun chooseDeviceSongs(
    library: List<DeviceTrack>,
    seed: Song,
    genre: String?,
    existing: List<Song>,
    upcoming: List<Song>,
    limit: Int,
    random: Random = Random.Default,
    /** Files that are copies of songs in [existing] under another name. */
    heardUris: Collection<String> = emptyList(),
): List<Song> {
    if (limit <= 0 || library.isEmpty()) return emptyList()
    val from = if (genre == null) library else library.filter { genre in it.families }
    val seedTrack = library.firstOrNull { it.song.videoId == seed.videoId }
        ?: library.firstOrNull { seed.localUri != null && it.song.localUri == seed.localUri }
        ?: DeviceTrack(seed)

    val heard = HeardRecordings(existing).apply { addUris(heardUris) }
    val ahead = HeardRecordings(upcoming + seed)
    val batch = Batch(seedTrack, upcoming.lastOrNull()?.let(::DeviceTrack) ?: seedTrack, limit)

    batch.take(
        from.filterNot { it in heard || it in ahead }
            .map { it to nearness(it, seedTrack) + random.nextDouble() * JITTER }
            .sortedByDescending { it.second }
            .map { it.first },
    )
    if (batch.size < limit) {
        batch.take(
            from.filterNot { it in ahead }
                .map { it to heard.lastAt(it) }
                .sortedBy { it.second }
                .map { it.first },
        )
    }
    if (batch.size == 0 && genre != null && upcoming.size <= 1) {
        return chooseDeviceSongs(library, seed, null, existing, upcoming, limit, random, heardUris)
    }
    return batch.songs
}

/** The batch being put together: varied, and each recording once. */
private class Batch(private val seed: DeviceTrack, private var last: DeviceTrack, private val limit: Int) {
    val songs = ArrayList<Song>()
    val size get() = songs.size
    private val taken = HeardRecordings()
    private val perArtist = HashMap<String, Int>()

    /** Takes from [ranked], the best first, giving up one demand for variety at a time only when nothing meets them. */
    fun take(ranked: List<DeviceTrack>) {
        val left = ArrayList(ranked)
        while (size < limit) {
            var index = -1
            var demands = 3
            while (index < 0 && demands >= 0) {
                index = left.indexOfFirst { it !in taken && meets(it, demands) }
                demands--
            }
            if (index < 0) return
            val track = left.removeAt(index)
            songs += track.song
            taken.add(track)
            track.lead?.let { perArtist.merge(it, 1, Int::plus) }
            last = track
        }
    }

    private fun meets(track: DeviceTrack, demands: Int): Boolean {
        if (demands >= 1 && track.album != null && track.album == last.album) return false
        if (demands >= 2 && track.lead != null) {
            val cap = if (track.lead == seed.lead) SEED_ARTIST_CAP else ARTIST_CAP
            if ((perArtist[track.lead] ?: 0) >= cap) return false
        }
        return demands < 3 || track.artists.none { it in last.artists }
    }
}

/** The genre chips the device's own music makes, the most listened first. */
fun deviceGenres(library: List<DeviceTrack>, max: Int): List<String> {
    val weight = HashMap<String, Double>()
    library.forEach { track ->
        val w = 1.0 + track.plays + track.plays30
        track.families.forEachIndexed { i, family -> weight.merge(family, w / (i + 1), Double::plus) }
    }
    val total = weight.values.sum()
    return weight.entries.sortedWith(compareByDescending<Map.Entry<String, Double>> { it.value }.thenBy { it.key })
        .filter { it.value / total >= 0.02 }
        .map { it.key }.take(max)
}
