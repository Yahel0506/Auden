package com.music.bitchord.data

import com.music.bitchord.data.local.LocalMusicSettings
import com.music.bitchord.data.local.LocalSortNames
import com.music.bitchord.data.model.BrowseType
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.settings.LocalMusicSort
import com.music.bitchord.download.DownloadedCollection
import com.music.bitchord.download.Downloads
import java.util.Locale
import dev.auden.metadata.SongEdits
import dev.auden.metadata.edited

/**
 * One album, playlist or artist inside a device folder, opened from the
 * folder's Albums or Artists tab as a page of its own — the same release page
 * an album off YouTube gets, not a list drawn inline in the folder.
 *
 * [browseId] is what makes it a page. A release downloaded whole is its own
 * download record's page ([Downloads.pageIdFor]); anything grouped off tags is
 * a [LocalGroups] id naming the folder and the name, so the page can be read
 * again after a delete or a rescan, or reopened from the player's "Playing
 * from", without anything having to hold on to the rows.
 */
data class LocalGroup(
    val browseId: String,
    val title: String,
    /** The credit under the title: an album's artist, or blank. */
    val subtitle: String,
    val thumbnailUrl: String?,
    /** [BrowseType.ALBUM], [BrowseType.PLAYLIST] for a playlist downloaded whole, [BrowseType.OTHER] for an artist. */
    val type: BrowseType,
    /** In the release's own order — see [sortedForAlbum]. */
    val songs: List<Song>,
    /** The record this was downloaded whole under; null for a tag grouping. */
    val downloadId: String? = null,
)

/**
 * The albums and artists a device folder's tracks group into, and the page ids
 * those groupings are addressed by.
 *
 * Kept out of the UI because both sides need it: the folder draws the
 * groupings, and the view model has to rebuild one from a fresh listing when
 * its page is reloaded or reopened by id.
 */
object LocalGroups {
    /**
     * Under `local:` like every other page whose tracks are already on the
     * device — which is what keeps the download button off it — but in a
     * segment of its own, so it is never mistaken for one of the folders.
     */
    const val PREFIX = "local:group:"
    private const val ALBUM = "album"
    private const val ALBUM_ARTIST_MARK = '\u001F'
    private const val ARTIST = "artist"
    private const val GENRE = "genre"
    private const val FOLDER = "folder"

    /**
     * What makes two tags one album: the artist's shelf and the Albums tab group by it, so the page they open must
     * read its tracks the same way, or "Mosca" and "mosca " open an album with half its songs.
     */
    fun albumKey(name: String?): String = name.orEmpty().trim().lowercase(Locale.ROOT)

    /** [albumArtist] is given only while the listener groups by it, to tell two releases of one name apart. */
    fun albumPageId(folderId: String, name: String, albumArtist: String? = null): String =
        pageId(ALBUM, folderId, if (albumArtist == null) name else "$name$ALBUM_ARTIST_MARK$albumArtist")

    fun artistPageId(folderId: String, name: String): String = pageId(ARTIST, folderId, name)

    fun genrePageId(folderId: String, name: String): String = pageId(GENRE, folderId, name)

    /** [path] is the directory's full path, which is what tells two folders of one name apart. */
    fun directoryPageId(folderId: String, path: String): String = pageId(FOLDER, folderId, path)

    // `local:group:album:downloads:Some: Name` — the folder id is always
    // `local:<word>`, so only its word is stored and the name, which may hold
    // colons of its own, is everything after it.
    private fun pageId(kind: String, folderId: String, name: String) =
        "$PREFIX$kind:${folderId.removePrefix("local:")}:$name"

    private val KINDS = setOf(ALBUM, ARTIST, GENRE, FOLDER)

    private class Parsed(val kind: String, val folderId: String, val name: String)

    private fun parse(browseId: String?): Parsed? {
        if (browseId == null || !browseId.startsWith(PREFIX)) return null
        val parts = browseId.removePrefix(PREFIX).split(':', limit = 3)
        if (parts.size != 3 || (parts[0] !in KINDS) || parts[1].isEmpty()) return null
        return Parsed(parts[0], "local:" + parts[1], parts[2])
    }

    /** The device folder [browseId] groups part of, or null if it isn't a grouping. */
    fun folderOf(browseId: String?): String? = parse(browseId)?.folderId

    /** What kind of page [browseId] is, or null if it isn't a grouping. */
    fun typeOf(browseId: String): BrowseType? =
        parse(browseId)?.let {
            when (it.kind) {
                ALBUM -> BrowseType.ALBUM
                // The page of an artist read with no connection is laid out as the artist's page from YouTube Music is.
                ARTIST -> if (dev.auden.offline.OfflineMode.offline.value) BrowseType.ARTIST else BrowseType.OTHER
                // A directory is a list somebody put together by hand, which is
                // what a playlist is too — and it plays like one.
                FOLDER -> BrowseType.PLAYLIST
                else -> BrowseType.OTHER
            }
        }

    fun isArtist(browseId: String?): Boolean = parse(browseId)?.kind == ARTIST

    fun isGenre(browseId: String?): Boolean = parse(browseId)?.kind == GENRE

    fun isDirectory(browseId: String?): Boolean = parse(browseId)?.kind == FOLDER

    /** The name a directory page is addressed by: its last path segment. */
    fun directoryName(path: String): String = path.trimEnd('/').substringAfterLast('/').ifEmpty { path }

    /** The rows of [folderSongs] the grouping [browseId] names, in the order its page lists them. */
    fun songsOf(browseId: String, folderSongs: List<Song>): List<Song> {
        val group = parse(browseId) ?: return emptyList()
        return when (group.kind) {
            ALBUM -> albumSongs(group.name, folderSongs).sortedForAlbum()
            GENRE -> folderSongs.filter { it.edited().localGenre == group.name }.sortedByTitle()
            FOLDER -> folderSongs.filter { it.directory() == group.name }.sortedByTitle()
            else -> folderSongs.filter { group.name in ArtistSplitter.split(it.groupingArtist()) }.sortedByTitle()
        }
    }

    /**
     * The Albums tab: the releases downloaded whole, then whatever else the
     * files' own album tags group up.
     *
     * The two are merged rather than shown as separate sections because they are
     * the same kind of thing to whoever is looking for one — a folder of songs
     * with a name they remember. What matters is only that the *named* ones win
     * a collision: an album downloaded whole also stamps its name onto each of
     * its tracks (see `withAlbum` in MainActivity), so without this every one of
     * them would appear twice, once with its cover and once without.
     *
     * A playlist cannot be derived from tags at all — its tracks are off forty
     * different releases and none of them says which playlist it was pulled
     * from — so [collections] is the only way one appears here. Empty for
     * Local Music, where nothing was asked for through this app.
     *
     * Releases lead within their own alphabetical run rather than being sorted
     * together, because a tag grouping is a guess and a recorded release is not.
     */
    fun albumsOf(
        folderId: String,
        songs: List<Song>,
        collections: List<DownloadedCollection>,
    ): List<LocalGroup> {
        val asked = collections.map { collection ->
            LocalGroup(
                browseId = Downloads.pageIdFor(collection.id),
                title = collection.title,
                // A playlist's tracks are off forty releases, so the first
                // one's artist is no credit for it.
                subtitle = collection.subtitle.ifBlank {
                    if (collection.playlist) "" else collection.songs.firstOrNull()?.edited()?.artist.orEmpty()
                },
                thumbnailUrl = collection.thumbnailUrl,
                type = if (collection.playlist) BrowseType.PLAYLIST else BrowseType.ALBUM,
                songs = collection.songs,
                downloadId = collection.id,
            )
        }
        val claimed = asked.mapTo(HashSet()) { it.title.lowercase(Locale.ROOT) }
        val derived = songs
            .groupBy { it.edited().albumName to it.groupingAlbumArtist() }
            .mapNotNull { (key, group) ->
                val name = key.first
                // Null is every track that never said what release it was off,
                // and there is no row to draw for "no album" — those are the
                // Songs tab's and nothing else's.
                if (name == null || name.lowercase(Locale.ROOT) in claimed) return@mapNotNull null
                album(folderId, name, group, key.second)
            }
        return (asked + derived).sortedWith(
            compareByDescending<LocalGroup> { it.downloadId != null }
                .thenBy { LocalSortNames.of(it.title).lowercase(Locale.ROOT) },
        )
    }

    /**
     * The Artists tab, by name. No cover of their own: a track's sleeve is not
     * a picture of whoever made it, so the page opens on a placeholder.
     */
    fun artistsOf(folderId: String, songs: List<Song>): List<LocalGroup> =
        // A collaboration is listed under every artist on it, not as an artist of its own.
        songs.flatMap { song ->
            val credit = song.groupingArtist()
            ArtistSplitter.split(credit).ifEmpty { listOf(credit) }.map { it to song }
        }
            .groupBy({ it.first }, { it.second })
            .map { (name, group) ->
                LocalGroup(
                    browseId = artistPageId(folderId, name),
                    title = name,
                    subtitle = "",
                    // Their own photo where one was kept (see [dev.auden.offline.ArtistPhotoStore]); a track's sleeve is
                    // not a picture of whoever made it, so with none the page opens on a placeholder.
                    thumbnailUrl = dev.auden.offline.ArtistPhotoStore.uriFor(name),
                    type = BrowseType.OTHER,
                    songs = group.sortedByTitle(),
                )
            }
            .sortedBy { LocalSortNames.of(it.title).lowercase(Locale.ROOT) }

    /** The Genres tab: tracks grouped by their genre tag; untagged tracks stay out. */
    fun genresOf(folderId: String, songs: List<Song>): List<LocalGroup> =
        songs.filter { !it.edited().localGenre.isNullOrBlank() }
            .groupBy { it.edited().localGenre!! }
            .map { (name, group) ->
                LocalGroup(
                    browseId = genrePageId(folderId, name),
                    title = name,
                    subtitle = "",
                    thumbnailUrl = group.firstNotNullOfOrNull { it.edited().thumbnailUrl },
                    type = BrowseType.OTHER,
                    songs = group.sortedByTitle(),
                )
            }
            .sortedBy { it.title.lowercase(Locale.ROOT) }

    /**
     * The Folders tab: every directory on the device holding any of [songs],
     * the way a file manager would name it, with where it sits under it.
     *
     * A track with no path has no directory to be in, and is the Songs tab's
     * alone. Two directories of the same name in different places stay two
     * rows; the subtitle is what tells them apart.
     */
    fun foldersOf(folderId: String, songs: List<Song>): List<LocalGroup> =
        songs.groupBy { it.directory() }
            .mapNotNull { (path, group) ->
                if (path == null) return@mapNotNull null
                folder(folderId, path, group)
            }
            .sortedWith(compareBy<LocalGroup> { it.title.lowercase(Locale.ROOT) }.thenBy { it.subtitle })

    /** Kept for existing callers; the Folders tab is [foldersOf]. */
    fun directoriesOf(folderId: String, songs: List<Song>): List<LocalGroup> = foldersOf(folderId, songs)

    /**
     * The grouping [browseId] names, rebuilt from [songs] — or null if it isn't
     * a grouping. For a page opened by its id alone, such as from the player's
     * "Playing from", so it gets the same cover and credit as from its tab row.
     */
    fun groupOf(browseId: String, songs: List<Song>): LocalGroup? {
        val group = parse(browseId) ?: return null
        return when (group.kind) {
            ALBUM -> album(
                group.folderId,
                group.name.substringBefore(ALBUM_ARTIST_MARK),
                songs,
                group.name.substringAfter(ALBUM_ARTIST_MARK, "").ifEmpty { null },
            )
            FOLDER -> folder(group.folderId, group.name, songs)
            GENRE -> LocalGroup(
                browseId = genrePageId(group.folderId, group.name),
                title = group.name,
                subtitle = "",
                thumbnailUrl = songs.firstNotNullOfOrNull { it.edited().thumbnailUrl },
                type = BrowseType.OTHER,
                songs = songs.sortedByTitle(),
            )
            else -> artist(group.folderId, group.name, songs)
        }
    }

    /** The songs of the album a page id names, by its name and, where it carries one, its album artist. */
    private fun albumSongs(named: String, songs: List<Song>): List<Song> {
        val name = albumKey(named.substringBefore(ALBUM_ARTIST_MARK))
        val artist = named.substringAfter(ALBUM_ARTIST_MARK, "")
        return songs.filter {
            albumKey(it.edited().albumName) == name && (artist.isEmpty() || it.groupingAlbumArtist() == artist)
        }
    }

    private fun album(folderId: String, name: String, songs: List<Song>, albumArtist: String? = null) = LocalGroup(
        browseId = albumPageId(folderId, name, albumArtist),
        title = name,
        subtitle = albumArtist ?: songs.firstOrNull()?.edited()?.artist.orEmpty(),
        thumbnailUrl = songs.firstNotNullOfOrNull { it.edited().thumbnailUrl },
        type = BrowseType.ALBUM,
        songs = songs.sortedForAlbum(),
    )

    private fun artist(folderId: String, name: String, songs: List<Song>) = LocalGroup(
        browseId = artistPageId(folderId, name),
        title = name,
        subtitle = "",
        thumbnailUrl = dev.auden.offline.ArtistPhotoStore.uriFor(name),
        type = BrowseType.OTHER,
        songs = songs.sortedByTitle(),
    )

    private fun folder(folderId: String, path: String, songs: List<Song>) = LocalGroup(
        browseId = directoryPageId(folderId, path),
        title = directoryName(path),
        subtitle = path.substringBeforeLast('/', "").readablePath(),
        thumbnailUrl = songs.firstNotNullOfOrNull { it.edited().thumbnailUrl },
        type = BrowseType.PLAYLIST,
        songs = songs.sortedByTitle(),
    )

    /**
     * `/storage/emulated/0/Music/Rock` as `Music/Rock`: the volume is the same
     * for nearly everything on a phone and reads as noise. A memory card keeps
     * its name, since that is exactly what tells its folders apart.
     */
    private fun String.readablePath(): String = when {
        startsWith("/storage/emulated/0") -> removePrefix("/storage/emulated/0").trimStart('/')
        startsWith("/storage/") -> removePrefix("/storage/")
        else -> trimStart('/')
    }
}

/** Who a device file is grouped under: its album artist while the listener asks for that, else its credit. */
private fun Song.groupingArtist(): String = groupingAlbumArtist() ?: edited().artist

/**
 * The album artist the grouping goes by, or null while the listener doesn't group by it. One they typed in Edit info
 * stands for the file's own, which the listing only carries while the rule is on.
 */
private fun Song.groupingAlbumArtist(): String? {
    val typed = SongEdits.of(videoId, localUri)?.albumArtist ?: return localAlbumArtist
    val groups = localAlbumArtist != null || LocalMusicSettings.rules.value.reading.albumArtist
    return typed.takeIf { groups && it.isNotBlank() }
}

/** The directory this device file sits in, or null when its path is unknown. */
fun Song.directory(): String? = localPath?.replace('\\', '/')?.substringBeforeLast('/', "")?.takeIf { it.isNotEmpty() }

/**
 * Whether this track is a hit for a query typed into a page's filter box — or
 * into the Search tab with its Library source picked, which has to find the
 * same tracks a folder would.
 */
fun Song.matchesSearch(query: String): Boolean = with(edited()) {
    title.contains(query, ignoreCase = true) ||
        artist.contains(query, ignoreCase = true) ||
        albumName?.contains(query, ignoreCase = true) == true
}

/** A device folder's running order, per the sort its top bar menu picked. */
fun List<Song>.sortedForLibrary(order: LocalMusicSort): List<Song> = when (order) {
    LocalMusicSort.TITLE_ASC -> sortedByTitle()
    LocalMusicSort.TITLE_DESC -> sortedWith(compareByDescending<Song> { LocalSortNames.of(it.edited().title).lowercase(Locale.ROOT) })
    LocalMusicSort.DATE_ADDED -> sortedWith(
        compareByDescending<Song> { it.localDateAddedSeconds ?: Long.MIN_VALUE }
            .thenBy(String.CASE_INSENSITIVE_ORDER) { it.edited().title },
    )
    LocalMusicSort.DATE_MODIFIED -> sortedWith(
        compareByDescending<Song> { it.localDateModifiedSeconds ?: Long.MIN_VALUE }
            .thenBy(String.CASE_INSENSITIVE_ORDER) { it.edited().title },
    )
    // Oldest first: a song with no date goes last, as it does in the newest-first order.
    LocalMusicSort.DATE_ADDED_OLDEST -> sortedWith(
        compareBy<Song> { it.localDateAddedSeconds ?: Long.MAX_VALUE }
            .thenBy(String.CASE_INSENSITIVE_ORDER) { it.edited().title },
    )
    LocalMusicSort.DATE_MODIFIED_OLDEST -> sortedWith(
        compareBy<Song> { it.localDateModifiedSeconds ?: Long.MAX_VALUE }
            .thenBy(String.CASE_INSENSITIVE_ORDER) { it.edited().title },
    )
}

private fun List<Song>.sortedByTitle(): List<Song> =
    sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { LocalSortNames.of(it.edited().title) })

/**
 * Release order for one tag-derived album: by the file's own track number,
 * falling back to title only for rows whose tags say nothing. Untagged rows
 * sort after tagged ones rather than interleaving at the head.
 */
fun List<Song>.sortedForAlbum(): List<Song> {
    if (none { it.edited().trackNumber != null || it.edited().discNumber != null || it.fileTrackNumber() != null }) return this
    return sortedWith(
        compareBy<Song> { it.edited().discNumber ?: 1 }
            .thenBy { it.edited().trackNumber ?: it.fileTrackNumber() ?: Int.MAX_VALUE }
            .thenBy(String.CASE_INSENSITIVE_ORDER) { it.edited().title },
    )
}

/** The leading number of a file named like `03 - Title.flac` or `2-04 Title.mp3` (the track, not the disc), for rows whose tags say nothing. */
internal fun Song.fileTrackNumber(): Int? {
    val name = localPath?.replace('\\', '/')?.substringAfterLast('/') ?: return null
    return Regex("""^(?:\d{1,2}\s*[-.]\s*)?(\d{1,3})(?=\s*[-._ ]|$)""").find(name)?.groupValues?.get(1)?.toIntOrNull()?.takeIf { it in 1..999 }
}

/**
 * Whether a track list is one album's own tracks rather than an artist's mixed
 * rows: every song names the same album and at least one carries a tag number.
 * Only then does a numbered row show the tag's number rather than its place.
 */
fun List<Song>.useTrackTags(): Boolean {
    if (isEmpty() || none { it.edited().trackNumber != null }) return false
    val album = first().edited().albumName ?: return false
    return all { it.edited().albumName == album }
}
