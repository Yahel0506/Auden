package dev.auden.offline

import android.content.Context
import com.music.bitchord.data.ArtistSplitter
import com.music.bitchord.data.LocalGroups
import com.music.bitchord.data.LocalMediaRepository
import com.music.bitchord.data.OfflinePlaylists
import com.music.bitchord.data.model.BrowseItem
import com.music.bitchord.data.model.BrowseType
import com.music.bitchord.data.model.EntityType
import com.music.bitchord.data.model.SearchFilter
import com.music.bitchord.data.model.SearchHistoryEntity
import com.music.bitchord.data.model.SearchResult
import com.music.bitchord.data.model.ShelfItem
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.download.Downloads
import com.music.bitchord.playback.AudioCache
import dev.auden.library.LocalPlaylists
import dev.auden.profile.Profiles
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.Normalizer
import java.util.Locale
import dev.auden.metadata.edited

/**
 * Search with no connection: the same Search tab, answered from everything the phone can play without one — the songs
 * downloaded, the music in the device's own folders and, in Streaming mode, the songs in the player's cache that are on
 * disk from first byte to last (see [gatherHere]). Songs, albums, artists and playlists, by the same filters YouTube
 * Music's search has.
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
    internal enum class Where(val ownFolder: String) {
        DOWNLOADS("local:downloads"),
        DEVICE("local:all"),
        CACHE("local:cache"),
        ;

        // One list holds all three (see the Downloads folder), so a grouping of any of them opens from it, unless the
        // folders were asked back apart in the Library settings.
        val folder: String get() = if (AppSettings.separateLocalFolders.value) ownFolder else "local:downloads"
    }

    private class Entry(val song: Song, val where: Where) {
        val title = fold(song.edited().title)
        val artist = fold(song.edited().artist)
        val album = fold(song.edited().albumName.orEmpty())
    }

    private class Pool(val at: Long, val usesSources: Boolean, val entries: List<Entry>, val ids: Set<String>)

    internal class Gathered(val songs: List<Pair<Song, Where>>, val ids: Set<String>)

    /**
     * What counts as on this phone. The player's cache is what was streamed, so it is part of it only in Streaming mode
     * ([usesSources]), with a connection or without; in Local mode there are only the downloads and the device's music.
     * The same song in two places is one, from the place that has the most of it; every copy's id is in [Gathered.ids].
     */
    internal fun gatherHere(usesSources: Boolean, downloads: List<Song>, device: List<Song>, cached: List<Song>): Gathered {
        val ids = HashSet<String>()
        val seen = HashSet<String>()
        val places = listOf(
            downloads to Where.DOWNLOADS,
            device to Where.DEVICE,
            (if (usesSources) cached else emptyList()) to Where.CACHE,
        )
        val songs = buildList {
            for ((found, where) in places) {
                for (song in found) {
                    ids += song.videoId
                    if (seen.add(fold(song.title) + "|" + fold(song.artist))) add(song to where)
                }
            }
        }
        return Gathered(songs, ids)
    }

    @Volatile private var pool: Pool? = null

    /** What is on the device to be found, kept for a few seconds so typing does not read it all again on each letter. */
    private suspend fun entries(context: Context): List<Entry> = pool(context).entries

    @Volatile private var refreshing = false
    private val refresher = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + Dispatchers.IO)

    private suspend fun pool(context: Context): Pool {
        // One read for the other mode is never an answer, stale or not.
        val held = pool?.takeIf { it.usesSources == Profiles.usesSources }
        if (held != null) {
            if (System.currentTimeMillis() - held.at < POOL_TTL_MS) return held
            // Stale: answer from it now and read the device again behind it, so a letter typed is never the one that waits
            // for every folder to be read.
            if (!refreshing) {
                refreshing = true
                val app = context.applicationContext
                refresher.launch { try { read(app) } finally { refreshing = false } }
            }
            return held
        }
        return read(context)
    }

    private suspend fun read(context: Context): Pool {
        val usesSources = Profiles.usesSources
        val here = withContext(Dispatchers.IO) {
            val downloads = runCatching { Downloads.getDownloadedSongs(context) }.getOrDefault(emptyList())
            val device = runCatching {
                if (LocalMediaRepository.hasStoragePermission(context)) LocalMediaRepository.getDeviceMusic(context) else emptyList()
            }.getOrDefault(emptyList())
            // Only a song whose whole file is in the cache: one cut short would stop partway with no connection.
            val cached = if (!usesSources) emptyList() else {
                runCatching { AudioCache.cachedSongs().filter { it.complete }.map { it.song } }.getOrDefault(emptyList())
            }
            gatherHere(usesSources, downloads, device, cached)
        }
        // The mode changed while the phone was being read: this is the other one's.
        if (usesSources != Profiles.usesSources) return read(context)
        val entries = withContext(Dispatchers.Default) { here.songs.map { (song, where) -> Entry(song, where) } }
        return Pool(System.currentTimeMillis(), usesSources, entries, here.ids).also { pool = it }
    }

    /** The ids of every song that can be played with no connection. */
    suspend fun availableIds(context: Context): Set<String> = pool(context).ids

    /** Every song that can be played with no connection, one of each. */
    suspend fun songs(context: Context): List<Song> = entries(context).map { it.song }

    /**
     * The artists of everything that can be played with no connection, as the Library's cards: with the photo kept for
     * them (see [ArtistPhotoStore]) where there is one. Each opens its page from the folder it was found in.
     */
    suspend fun artistCards(context: Context): List<ShelfItem> {
        val all = entries(context)
        // Off the main thread, which is where the Library asks from: splitting and sorting every song is real work.
        return withContext(Dispatchers.Default) { artistCardsOf(all) }
    }

    private fun artistCardsOf(all: List<Entry>): List<ShelfItem> {
        val found = LinkedHashMap<String, Pair<String, Entry>>()
        for (entry in all) {
            for (name in ArtistSplitter.split(entry.song.artist).ifEmpty { listOf(entry.song.artist) }) {
                val key = fold(name)
                if (key.isBlank() || key.startsWith("<unknown") || key == "unknown artist") continue
                found.putIfAbsent(key, name.trim() to entry)
            }
        }
        return found.values.map { (name, entry) ->
            ShelfItem(
                title = name,
                subtitle = "",
                thumbnailUrl = ArtistPhotoStore.uriFor(name),
                videoId = null,
                browseId = LocalGroups.artistPageId(entry.where.folder, name),
                isArtist = true,
            )
        }.sortedByFolded()
    }

    /** The albums of everything that can be played with no connection, as the Library's cards. */
    suspend fun albumCards(context: Context): List<ShelfItem> {
        val all = entries(context)
        return withContext(Dispatchers.Default) { albumCardsOf(all) }
    }

    private fun albumCardsOf(all: List<Entry>): List<ShelfItem> {
        val found = LinkedHashMap<String, Triple<String, Entry, List<Entry>>>()
        val byAlbum = all.filter { it.album.isNotBlank() }.groupBy { fold(it.song.albumName.orEmpty()) }
        for ((key, group) in byAlbum) {
            val lead = group.first()
            found[key] = Triple(lead.song.albumName.orEmpty().trim(), lead, group)
        }
        return found.values.map { (name, lead, group) ->
            ShelfItem(
                title = name,
                subtitle = ArtistSplitter.split(lead.song.artist).firstOrNull() ?: lead.song.artist,
                thumbnailUrl = group.firstNotNullOfOrNull { it.song.thumbnailUrl },
                videoId = null,
                browseId = LocalGroups.albumPageId(lead.where.folder, name),
            )
        }.sortedByFolded()
    }

    /**
     * The page on this device that stands for the artist or album [browseId] of YouTube Music, for opening it with no
     * connection: an album that was downloaded whole or saved into the library, else the album or the artist as the music
     * on the phone groups them, found by name. Null when nothing here is it, and for anything but an album or an artist.
     */
    suspend fun savedPageFor(context: Context, browseId: String, type: BrowseType, title: String, artist: String): String? {
        if (browseId.startsWith("local:")) return browseId
        return when (type) {
            BrowseType.ALBUM -> {
                val bare = browseId.removePrefix("VL")
                Downloads.collectionIdFor(browseId)?.let { Downloads.pageIdFor(it) }
                    ?: LocalPlaylists.bySource(bare)?.browseId
                    ?: pickAlbum(albumCards(context), title, artist)
            }
            BrowseType.ARTIST -> pickArtist(artistCards(context), title)
            else -> null
        }
    }

    /** The page of the artist named [credit] as the music on this device groups them, for a credit that has no page of its own. */
    suspend fun savedArtistByName(context: Context, credit: String): String? = pickArtist(artistCards(context), credit)

    /** The card among [cards] that is the album called [title], by [artist] when several share the name. */
    internal fun pickAlbum(cards: List<ShelfItem>, title: String, artist: String): String? {
        val named = cards.filter { fold(it.title) == fold(title) && it.browseId != null }
        if (named.size <= 1) return named.firstOrNull()?.browseId
        val credits = ArtistSplitter.split(artist).ifEmpty { listOf(artist) }.map(::fold)
        return (named.firstOrNull { fold(it.subtitle) in credits } ?: named.first()).browseId
    }

    /** The card among [cards] for the artist named in [credit] — the first of them that has one. */
    internal fun pickArtist(cards: List<ShelfItem>, credit: String): String? {
        for (name in ArtistSplitter.split(credit).ifEmpty { listOf(credit) }.map(::fold)) {
            cards.firstOrNull { fold(it.title) == name && it.browseId != null }?.let { return it.browseId }
        }
        return null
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
                SearchFilter.ALBUMS -> albumsFound(all, tokens).first.map { SearchResult.Browse(it) }
                SearchFilter.ARTISTS -> artists(all, tokens).map { SearchResult.Browse(it) }
                SearchFilter.PLAYLISTS -> playlists(tokens).map { SearchResult.Browse(it) }
            }
        }
    }

    /**
     * The searches kept in the history that can be played with no connection, the rest left out: a song that is on the
     * phone (downloaded, in a device folder, or whole in the cache), a list or an album that is here (the library's, the
     * player's own, a downloaded release, a grouping of the phone's folders), and a typed search that finds something here.
     * An artist's or an album's page on YouTube Music, or a song that is not on the phone, needs the connection.
     */
    suspend fun playable(context: Context, history: List<SearchHistoryEntity>): List<SearchHistoryEntity> {
        val ids = pool(context).ids
        return history.filter { entity ->
            when {
                entity.entityType == EntityType.TRACK && entity.id.startsWith("q:") ->
                    runCatching { search(context, entity.title, SearchFilter.ALL).isNotEmpty() }.getOrDefault(false)
                entity.entityType == EntityType.TRACK -> entity.id in ids
                else -> browseIsHere(entity.id)
            }
        }
    }

    /** Whether [song] can be played with no connection, given the ids [availableIds] returned. */
    fun isHere(song: Song, ids: Set<String>): Boolean = isHere(song, ids, dev.auden.library.links.LocalLinks::has)

    /**
     * [linked] answers whether a file on the device is [song] by what it is (its title and credit), which is how a streamed
     * song in a list is tied to the copy already in Local music or Downloads. The same answer marks the row as downloaded
     * and plays that file, so the row cannot be marked downloaded and be blocked at once.
     */
    internal fun isHere(song: Song, ids: Set<String>, linked: (Song) -> Boolean): Boolean =
        song.localUri != null || song.videoId in ids || linked(song)

    /** A list with something to play here, or with nothing in it yet: an empty one is not hidden as unavailable. */
    internal fun offersHere(songs: List<Song>, ids: Set<String>, linked: (Song) -> Boolean = { isHere(it, ids) }): Boolean =
        songs.isEmpty() || songs.any(linked)

    /**
     * Whether a list, an album or an artist has something to play here, for the screens that show only that while
     * offline: a list of the library or of the player's own, a list made for the listener, a downloaded release or a
     * grouping of the device's folders. What lives only on YouTube Music is not.
     */
    fun hasContentHere(browseId: String?, ids: Set<String>): Boolean {
        if (browseId.isNullOrBlank()) return false
        val bare = browseId.removePrefix("VL")
        return when {
            browseId.startsWith("local:playlist:") ->
                LocalPlaylists.get(browseId.removePrefix("local:playlist:"))?.songs?.let { offersHere(it, ids) } == true
            OfflinePlaylists.isOfflinePlaylist(browseId) -> OfflinePlaylists.get(browseId)?.songs?.let { offersHere(it, ids) } == true
            browseId.startsWith(dev.auden.home.GeneratedMixes.PAGE_PREFIX) ->
                dev.auden.home.GeneratedMixes.get(browseId)?.songs?.any { isHere(it, ids) } == true
            else -> browseIsHere(browseId)
        }
    }

    private fun browseIsHere(browseId: String): Boolean {
        if (browseId.isBlank()) return false
        // The cached songs folder, and an album or artist opened out of it, are not in Local mode.
        if (!Profiles.usesSources && (LocalGroups.folderOf(browseId) ?: browseId) == Where.CACHE.ownFolder) return false
        val bare = browseId.removePrefix("VL")
        return when {
            browseId.startsWith(LocalGroups.PREFIX) -> true
            browseId.startsWith("local:playlist:") ->
                LocalPlaylists.get(browseId.removePrefix("local:playlist:")) != null
            OfflinePlaylists.isOfflinePlaylist(browseId) -> OfflinePlaylists.get(browseId) != null
            browseId.startsWith("local:") -> true
            Downloads.recordIdOf(browseId) != null -> true
            // A release of YouTube Music that was downloaded whole, or saved into the library, opens from there.
            Downloads.collections.value.keys.any { it.removePrefix("VL") == bare } -> true
            else -> LocalPlaylists.bySource(bare) != null
        }
    }

    // ---- The filters ------------------------------------------------------------------------------------------------

    private fun everything(all: List<Entry>, tokens: List<String>, context: Context): List<SearchResult> {
        val songs = songs(all, tokens)
        val phrase = tokens.joinToString(" ")
        val artists = artists(all, tokens).take(ALL_BROWSE)
        val (albumsFull, listsOnly) = albumsFound(all, tokens)
        val albums = albumsFull.take(ALL_BROWSE)
        val playlists = listsOnly.take(ALL_BROWSE)
        // What is called what was typed is the top result, before any song: the artist "nsqk" for "nsqk", not one of his
        // songs. Only with nothing of the kind is the best song the card on top.
        val named = (artists + albums + playlists).firstOrNull { fold(it.title) == phrase }
        if (named != null) {
            return com.music.bitchord.data.search.SearchMix.interleave(
                phrase,
                pinned = listOf(SearchResult.Browse(named)),
                groups = listOf(
                    songs.take(ALL_SONGS).map { SearchResult.Track(it.song) },
                    artists.filter { it !== named }.map { SearchResult.Browse(it) },
                    albums.filter { it !== named }.map { SearchResult.Browse(it) },
                    playlists.filter { it !== named }.map { SearchResult.Browse(it) },
                ),
            )
        }
        val top = songs.firstOrNull()?.let { SearchResult.TopTrack(it.song) }
        // One list by relevance, the kinds spread through it rather than a block of each (see [SearchMix]).
        return com.music.bitchord.data.search.SearchMix.interleave(
            phrase,
            pinned = listOfNotNull(top),
            groups = listOf(
                songs.drop(1).take(ALL_SONGS).map { SearchResult.Track(it.song) },
                artists.map { SearchResult.Browse(it) },
                albums.map { SearchResult.Browse(it) },
                playlists.map { SearchResult.Browse(it) },
            ),
        )
    }

    /**
     * What on the device answers [query], for mixing into an online search: a few songs and cards, by the same words as the
     * offline search. Empty when nothing matches.
     */
    suspend fun forMixing(context: Context, query: String): List<SearchResult> =
        search(context, query, SearchFilter.ALL).map { if (it is SearchResult.TopTrack) SearchResult.Track(it.song) else it }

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

    /**
     * The albums that answer, and the lists that do. An album held whole (saved to the library, or downloaded as a release)
     * and the same album grouped from the songs of it that are on the phone are one result, the whole one: the grouping
     * would list only the tracks that happen to be here beside it.
     */
    private fun albumsFound(all: List<Entry>, tokens: List<String>): Pair<List<BrowseItem>, List<BrowseItem>> {
        val lists = playlists(tokens)
        val whole = lists.filter { it.type == BrowseType.ALBUM }
        val grouped = albums(all, tokens).filter { g ->
            whole.none { w ->
                fold(w.title) == fold(g.title) &&
                    (w.subtitle.isBlank() || g.subtitle.isBlank() || fold(w.subtitle).let { ws -> fold(g.subtitle).let { gs -> ws in gs || gs in ws } })
            }
        }
        return (whole + grouped) to lists.filter { it.type != BrowseType.ALBUM }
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
                    thumbnailUrl = ArtistPhotoStore.uriFor(name) ?: lead.song.thumbnailUrl,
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
    /** Sorted by title with each title folded once, not at every comparison. */
    private fun List<ShelfItem>.sortedByFolded(): List<ShelfItem> =
        map { fold(it.title) to it }.sortedBy { it.first }.map { it.second }

    // Built once: fold runs for every song of the device, and compiling these on each call made a Library of a few
    // thousand songs a stall of its own, offline, where the artists and albums are read from the device's music.
    private val MARKS = Regex("\\p{Mn}+")
    private val SPACES = Regex("\\s+")

    private fun fold(text: String): String =
        Normalizer.normalize(text.lowercase(Locale.ROOT), Normalizer.Form.NFD)
            .replace(MARKS, "")
            .replace(SPACES, " ")
            .trim()
}
