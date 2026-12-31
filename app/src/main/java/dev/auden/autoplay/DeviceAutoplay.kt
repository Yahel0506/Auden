package dev.auden.autoplay

import android.content.Context
import com.music.bitchord.data.local.LocalLeftOut
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.stats.ArtistFacts
import com.music.bitchord.data.stats.ListeningStats
import dev.auden.dj.DjTrack
import dev.auden.library.db.AudenDb
import dev.auden.library.links.LocalLinks
import dev.auden.offline.OfflineSearch
import dev.auden.profile.Profiles
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.LocalDate

/**
 * The device's music as AutoPlay chooses from it: everything that can play here (see [OfflineSearch]), with what the
 * files, the library and the caches already say about it. Nothing here asks the network.
 */
object DeviceAutoplay {
    private const val TTL_MS = 60_000L

    private class Held(val at: Long, val usesSources: Boolean, val leftOut: Set<String>, val tracks: List<DeviceTrack>)

    private var held: Held? = null
    private val lock = Mutex()

    suspend fun library(context: Context): List<DeviceTrack> = lock.withLock {
        val app = context.applicationContext
        val leftOut = LocalLeftOut.uris(app)
        // Read again on a change of mode: the cache is music in one and not in the other.
        val usesSources = Profiles.usesSources
        held?.takeIf { it.usesSources == usesSources && it.leftOut == leftOut && System.currentTimeMillis() - it.at < TTL_MS && it.tracks.isNotEmpty() }
            ?.let { return it.tracks }
        val tracks = read(app, leftOut)
        held = Held(System.currentTimeMillis(), usesSources, leftOut, tracks)
        tracks
    }

    private suspend fun read(app: Context, leftOut: Set<String>): List<DeviceTrack> = withContext(Dispatchers.IO) {
        val songs = OfflineSearch.songs(app).filter { it.localUri == null || it.localUri !in leftOut }
        val rows = runCatching { AudenDb.get(app).tracks().all() }.getOrDefault(emptyList())
        val byUri = rows.filter { it.localUri != null }.associateBy { it.localUri }
        val byId = rows.filter { it.videoId != null }.associateBy { it.videoId }
        val heard = runCatching { ListeningStats.heardTracks().associateBy { it.id } }.getOrDefault(emptyMap())
        val cutoff = LocalDate.now().minusDays(30).toString()
        val familyOf = HashMap<String, String?>()
        fun family(raw: String) = familyOf.getOrPut(raw) { MoodEngine.family(raw) }
        songs.map { song ->
            val row = song.localUri?.let(byUri::get) ?: byId[song.videoId]
            val entry = heard[song.videoId] ?: song.localUri?.let(heard::get)
            val genres = listOfNotNull(song.localGenre, row?.genre) + ArtistFacts.genresForDj(DjTrack.leadOf(song.artist))
            DeviceTrack(
                song = song,
                families = genres.mapNotNull(::family).distinct(),
                year = row?.year,
                albumArtist = row?.albumArtist,
                plays = entry?.plays ?: 0,
                plays30 = entry?.days?.filterKeys { it >= cutoff }?.values?.sumOf { it.plays } ?: 0,
            )
        }
    }

    /** [chooseDeviceSongs] over this device's music, off the main thread. */
    suspend fun songs(
        context: Context,
        seed: Song,
        genre: String?,
        existing: List<Song>,
        upcoming: List<Song>,
        limit: Int,
    ): List<Song> {
        val library = library(context)
        return withContext(Dispatchers.Default) {
            // A streamed song in the queue and the file that is its copy are one recording, whatever each is called.
            val copies = existing.distinctBy { it.videoId }.flatMap { song -> LocalLinks.copiesOf(song).map { it.uri } }
            chooseDeviceSongs(library, seed, genre, existing, upcoming, limit, heardUris = copies)
        }
    }
}
