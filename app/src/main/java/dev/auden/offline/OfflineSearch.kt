package dev.auden.offline

import android.content.Context
import com.music.bitchord.data.ArtistSplitter
import com.music.bitchord.data.LocalGroups
import com.music.bitchord.data.LocalMediaRepository
import com.music.bitchord.data.OfflinePlaylists
import com.music.bitchord.data.model.BrowseItem
import com.music.bitchord.data.model.BrowseType
import com.music.bitchord.data.model.SearchFilter
import com.music.bitchord.data.model.SearchResult
import com.music.bitchord.data.model.Song
import com.music.bitchord.download.Downloads
import com.music.bitchord.playback.AudioCache
import dev.auden.library.LocalPlaylists
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.Normalizer
import java.util.Locale

/**
 * Search with no connection: the same Search tab, answered from everything the phone can play without one — the songs
 * downloaded, the music in the device's own folders, and the songs in the player's cache that are on disk from first byte
 * to last. Songs, albums, artists and playlists, by the same filters YouTube Music's search has.
 *
 * What is on a card opens with no connection too: an album or an artist is a grouping of one of those three folders (see
 * [LocalGroups]), a playlist is one of the library's own.
 */
object OfflineSearch {
    private const val POOL_TTL_MS = 20_000L
    private const val MAX_SONGS = 100
    private const val ALL_SONGS = 30
    private const val ALL_BROWSE = 4

    /** Where a song was found: which folder page its album and artist groupings are opened from. */
    private enum class Where(val folder: String) {
        DOWNLOADS("local:downloads"),
        DEVICE("local:all"),
        CACHE("local:cache"),
    }

    private class Entry(val song: Song, val where: Where) {
        val title = fold(song.title)
        val artist = fold(song.artist)
        val album = fold(song.albumName.orEmpty())
    }

    private class Pool(val at: Long, val entries: List<Entry>)

    @Volatile private var pool: Pool? = null

    /** What is on the device to be found, kept for a few seconds so typing does not read it all again on each letter. */
    private suspend fun entries(context: Context): List<Entry> {
        pool?.takeIf { System.currentTimeMillis() - it.at < POOL_TTL_MS }?.let { return it.entries }
        val read = withContext(Dispatchers.IO) {
            val downloads = runCatching { Downloads.getDownloadedSongs(context) }.getOrDefault(emptyList())
            val device = runCatching {
                if (LocalMediaRepository.hasStoragePermission(context)) LocalMediaRepository.getLocalMusic(context) else emptyList()
            }.getOrDefault(emptyList())
            // Only a song whose whole file is in the cache: one cut short would stop partway with no connection.
            val cached = runCatching { AudioCache.cachedSongs().filter { it.complete }.map { it.song } }.getOrDefault(emptyList())
            val seen = HashSet<String>()
            buildList {
                // The same song in two places is one result, from the place that has the most of it.
                for ((songs, where) in listOf(downloads to Where.DOWNLOADS, device to Where.DEVICE, cached to Where.CACHE)) {
                    for (song in songs) {
                        if (seen.add(fold(song.title) + "|" + fold(song.artist))) add(Entry(song, where))
                    }
                }
            }
        }
        pool = Pool(System.currentTimeMillis(), read)
        return read
    }

    /** Forgets what was read, for the next search to read the device again. */
    fun forget() {
        pool = null
    }

    suspend fun search(context: Context, query: String, filter: SearchFilter): List<SearchResult> {
        val tokens = fold(query).split(' ').filter { it.isNotBlank() }
        if (tokens.isEmpty()) return emptyList()
        val all = entries(context)
        return withContext(Dispatchers.Default) {
            when (filter) {
                SearchFilter.ALL -> everything(all, tokens, context)
                SearchFilter.SONGS, SearchFilter.LIBRARY -> songs(all, tokens).map { SearchResult.Track(it.song) }
                SearchFilter.VIDEOS -> songs(all, tokens).filter { it.song.isVideo }.map { SearchResult.Track(it.song) }
                SearchFilter.ALBUMS -> albums(all, tokens).map { SearchResult.Browse(it) }
                SearchFilter.ARTISTS -> artists(all, tokens).map { SearchResult.Browse(it) }
                SearchFilter.PLAYLISTS -> playlists(tokens).map { SearchResult.Browse(it) }
            }
        }
    }

    // ---- The filters ------------------------------------------------------------------------------------------------

    private fun everything(all: List<Entry>, tokens: List<String>, context: Context): List<SearchResult> {
        val songs = songs(all, tokens)
        return buildList {
            songs.firstOrNull()?.let { add(SearchResult.TopTrack(it.song)) }
            songs.drop(1).take(ALL_SONGS).forEach { add(SearchResult.Track(it.song)) }
            artists(all, tokens).take(ALL_BROWSE).forEach { add(SearchResult.Browse(it)) }
            albums(all, tokens).take(ALL_BROWSE).forEach { add(SearchResult.Browse(it)) }
            playlists(tokens).take(ALL_BROWSE).forEach { add(SearchResult.Browse(it)) }
        }
    }

    /** Songs whose title, artist or album holds every word, best match first. */
    private fun songs(all: List<Entry>, tokens: List<String>): List<Entry> =
        all.mapNotNull { entry ->
            val rank = rank(entry, tokens) ?: return@mapNotNull null
            rank to entry
        }
            .sortedWith(compareBy({ it.first }, { it.second.title }))
            .map { it.second }
            .take(MAX_SONGS)

    /** Lower is better: the title starts with the words, then holds them, then the artist or the album does. */
    private fun rank(entry: Entry, tokens: List<String>): Int? {
        val text = entry.title + " " + entry.artist + " " + entry.album
        if (!tokens.all { it in text }) return null
        val phrase = tokens.joinToString(" ")
        return when {
            entry.title == phrase -> 0
            entry.title.startsWith(phrase) -> 1
            tokens.all { it in entry.title } -> 2
            entry.artist.startsWith(phrase) -> 3
            tokens.all { it in entry.artist } -> 4
            else -> 5
        }
    }

    private fun albums(all: List<Entry>, tokens: List<String>): List<BrowseItem> =
        all.filter { it.album.isNotBlank() && tokens.all { token -> token in it.album || token in it.artist } }
            .groupBy { it.song.albumName }
            .mapNotNull { (name, entries) ->
                name?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val lead = entries.first()
                BrowseItem(
                    browseId = LocalGroups.albumPageId(lead.where.folder, name),
                    title = name,
                    subtitle = ArtistSplitter.split(lead.song.artist).firstOrNull() ?: lead.song.artist,
                    thumbnailUrl = entries.firstNotNullOfOrNull { it.song.thumbnailUrl },
                    type = BrowseType.ALBUM,
                )
            }
            .sortedBy { fold(it.title) }

    private fun artists(all: List<Entry>, tokens: List<String>): List<BrowseItem> {
        val found = LinkedHashMap<String, Pair<Entry, Int>>()
        for (entry in all) {
            for (name in ArtistSplitter.split(entry.song.artist)) {
                val key = fold(name)
                if (key.isBlank() || !tokens.all { it in key }) continue
                val before = found[key]
                found[key] = (before?.first ?: entry) to ((before?.second ?: 0) + 1)
            }
        }
        return found.entries
            .sortedWith(compareByDescending<Map.Entry<String, Pair<Entry, Int>>> { it.value.second }.thenBy { it.key })
            .mapNotNull { (key, value) ->
                val lead = value.first
                val name = ArtistSplitter.split(lead.song.artist).firstOrNull { fold(it) == key } ?: return@mapNotNull null
                BrowseItem(
                    browseId = LocalGroups.artistPageId(lead.where.folder, name),
                    title = name,
                    subtitle = "",
                    thumbnailUrl = lead.song.thumbnailUrl,
                    type = BrowseType.ARTIST,
                )
            }
    }

    private fun playlists(tokens: List<String>): List<BrowseItem> {
        fun matches(title: String) = fold(title).let { folded -> tokens.all { it in folded } }
        val library = LocalPlaylists.playlists.value.filter { matches(it.title) }.map { playlist ->
            BrowseItem(
                browseId = "local:playlist:" + playlist.id,
                title = playlist.title,
                subtitle = "",
                thumbnailUrl = playlist.coverUrl ?: playlist.songs.firstNotNullOfOrNull { it.thumbnailUrl },
                type = if (playlist.kind == "ALBUM") BrowseType.ALBUM else BrowseType.PLAYLIST,
            )
        }
        val own = OfflinePlaylists.playlists.value.filter { it.songs.isNotEmpty() && matches(it.title) }.map { playlist ->
            BrowseItem(
                browseId = playlist.browseId,
                title = playlist.title,
                subtitle = "",
                thumbnailUrl = playlist.songs.firstNotNullOfOrNull { it.thumbnailUrl },
                type = BrowseType.PLAYLIST,
            )
        }
        val downloaded = Downloads.collections.value.values.filter { matches(it.title) }.map { collection ->
            BrowseItem(
                browseId = Downloads.pageIdFor(collection.id),
                title = collection.title,
                subtitle = collection.subtitle,
                thumbnailUrl = collection.thumbnailUrl,
                type = if (collection.playlist) BrowseType.PLAYLIST else BrowseType.ALBUM,
            )
        }
        return (library + own + downloaded).distinctBy { it.browseId }.sortedBy { fold(it.title) }
    }

    // ---- Words ------------------------------------------------------------------------------------------------------

    /** Lower case and without accents, so "Cafe" finds "Café". */
    private fun fold(text: String): String =
        Normalizer.normalize(text.lowercase(Locale.ROOT), Normalizer.Form.NFD)
            .replace(Regex("\\p{Mn}+"), "")
            .replace(Regex("\\s+"), " ")
            .trim()
}
