package dev.auden.sync

import com.music.bitchord.data.stats.StoredBucket
import kotlinx.serialization.json.JsonObject

/**
 * What the engine needs of the phone's library, free of Android so it can be tested: [SyncLibrary] reads it whole and
 * applies [LibraryChanges]. The changes are operations on whatever is there when they are applied, never a snapshot
 * written back, so an edit the listener makes while a sync runs is not overwritten. The same operations are what the
 * engine works out the expected result with ([applyChanges]), so what it did not expect is taken for the listener's.
 */
internal interface SyncLibrary {
    /** Throws when any store is not ready: a library not yet read must never look like an empty one. */
    suspend fun read(plays: Boolean): LibrarySnapshot

    /** Returns once everything is on disk; throws when it could not be written. */
    suspend fun apply(changes: LibraryChanges)
}

/** The one list every phone has, under the id it goes by between devices. */
internal const val LIKED = "liked"

/** A song of a list. [key] null: only a file here, which is not sent and keeps its place. */
internal data class LibrarySong(
    val key: String?,
    val data: SongData?,
    val addedAt: Long,
    /** The library's own object for this song, so that applying a change keeps it as it was. */
    val ref: Any? = null,
)

internal data class SongData(
    val videoId: String?,
    val spotifyId: String?,
    val isrc: String?,
    val title: String,
    val artist: String,
    val artistId: String?,
    val album: String?,
    val albumId: String?,
    val thumbnailUrl: String?,
    val durationMs: Long?,
    val isVideo: Boolean,
)

internal data class LibraryList(
    val id: String,
    val title: String,
    val createdAt: Long,
    val sourceId: String?,
    val kind: String,
    /** As kept: a picture made on this phone is a file address, which does not travel. */
    val coverUrl: String?,
    val note: String?,
    val songs: List<LibrarySong>,
)

internal data class LibraryArtist(
    val id: String,
    val name: String,
    val thumb: String?,
    val originService: String?,
    val originId: String?,
    val addedAt: Long,
)

internal data class LibrarySnapshot(
    /** Liked included, under [LIKED]. */
    val lists: List<LibraryList>,
    val artists: List<LibraryArtist>,
    /** The pinned pages, in order (lists of this phone and whatever else is pinned). */
    val pins: List<String>,
    /** This phone's own months, as they are sent, by month; null when they were not read. */
    val plays: Map<String, JsonObject>?,
)

/** That a list is there. The title is only for one that has to be made: its name is a detail of its own. */
internal data class ListValue(
    val title: String,
    val createdAt: Long,
    val sourceId: String?,
    val kind: String,
)

/** What is asked of one list. Each thing is changed on its own, so a received name never undoes a cover made here. */
internal data class ListChange(
    val id: String,
    /** When the change was made elsewhere. */
    val t: Long,
    /** The list did not exist when it was read; false means a list removed since is left removed. */
    val create: Boolean,
    val made: ListValue? = null,
    val title: String? = null,
    val setCover: Boolean = false,
    /** Only a picture both devices can show; null keeps one made here. */
    val cover: String? = null,
    val setNote: Boolean = false,
    val note: String? = null,
    val removeKeys: Set<String> = emptySet(),
    val add: List<LibrarySong> = emptyList(),
    val order: List<String> = emptyList(),
    /** Put in [order] even when no song came or went. */
    val reorder: Boolean = false,
)

/** Another device's month, replacing what was held of it. */
internal data class LinkedMonth(val device: String, val month: String, val bucket: StoredBucket)

internal data class LibraryChanges(
    val removedLists: Set<String> = emptySet(),
    val lists: List<ListChange> = emptyList(),
    val unpin: Set<String> = emptySet(),
    val pin: List<String> = emptyList(),
    /** Null: no longer followed. */
    val artists: Map<String, LibraryArtist?> = emptyMap(),
    val linked: List<LinkedMonth> = emptyList(),
) {
    val isEmpty: Boolean
        get() = removedLists.isEmpty() && lists.isEmpty() && unpin.isEmpty() && pin.isEmpty() && artists.isEmpty() && linked.isEmpty()
}

/** The page the phone opens for the list [id]: what its pins name. */
internal fun pageOf(id: String): String = if (id == LIKED) "local:offline:liked" else "local:playlist:$id"

/** As many pins as `AppSettings.MAX_PINNED_PLAYLISTS`; one past it is not made, and no pin is ever pushed out. */
internal fun changePins(pins: List<String>, unpin: Set<String>, pin: List<String>, limit: Int): List<String> {
    val out = pins.filterNotTo(ArrayList()) { it in unpin }
    for (page in pin) if (out.size < limit && page !in out) out.add(page)
    return out
}

/** [current] with [change] in it; null when there is no such list and none is to be made. */
internal fun changeList(change: ListChange, current: LibraryList?): LibraryList? {
    if (current == null && !change.create) return null
    val liked = change.id == LIKED
    val made = change.made
    var list = current
        ?: LibraryList(change.id, made?.title.orEmpty(), made?.createdAt ?: 0L, made?.sourceId, made?.kind ?: "PLAYLIST", null, null, emptyList())
    // Each app keeps Liked its own way: only its songs, their order and its note travel.
    if (!liked) {
        // The title of the record is not the list's name: a list already here keeps its own.
        made?.let { list = list.copy(createdAt = it.createdAt, sourceId = it.sourceId, kind = it.kind) }
        change.title?.let { list = list.copy(title = it) }
        if (change.setCover) list = list.copy(coverUrl = change.cover ?: list.coverUrl?.takeIf { webArt(it) == null })
    }
    if (change.setNote) list = list.copy(note = change.note)
    var songs = list.songs
    var moved = false
    if (change.removeKeys.isNotEmpty()) {
        val kept = songs.filterNot { it.key != null && it.key in change.removeKeys }
        moved = kept.size != songs.size
        if (moved) songs = kept
    }
    if (change.add.isNotEmpty()) {
        val have = songs.mapNotNullTo(HashSet()) { it.key }
        // A file (no key) only comes this way when two copies of one list become one.
        val fresh = change.add.filter { song ->
            if (song.key != null) have.add(song.key) else songs.none { it.ref == song.ref }
        }
        if (fresh.isNotEmpty()) {
            // Liked is newest first, so among songs added at an unknown time the new ones lead.
            songs = if (liked) fresh + songs else songs + fresh
            moved = true
        }
    }
    if (change.reorder || moved) songs = arrange(songs, change.order, newestFirst = liked)
    return list.copy(songs = songs)
}

/**
 * [list] in [order]. Songs the order does not name (added on the other side at the same time) go by when they were
 * added, at the end, or first in Liked, which is newest first; when that is not known they stay as they were here. A
 * song with no key stays after the one it was after.
 */
internal fun arrange(list: List<LibrarySong>, order: List<String>, newestFirst: Boolean): List<LibrarySong> {
    val named = LinkedHashMap<String, LibrarySong>()
    val leading = ArrayList<LibrarySong>()
    val followers = HashMap<String, MutableList<LibrarySong>>()
    var last: String? = null
    for (song in list) {
        val key = song.key
        if (key != null && key !in named) {
            named[key] = song
            last = key
        } else {
            val previous = last
            if (previous == null) leading.add(song) else followers.getOrPut(previous) { ArrayList() }.add(song)
        }
    }
    val inOrder = LinkedHashSet(order)
    val placed = inOrder.filter { it in named }
    val rest = named.keys.filter { it !in inOrder }
    val loose = if (newestFirst) {
        rest.sortedByDescending { named.getValue(it).addedAt }
    } else {
        rest.sortedWith(compareBy<String> { named.getValue(it).addedAt }.thenBy { it })
    }
    val out = ArrayList<LibrarySong>(list.size)
    out.addAll(leading)
    for (key in if (newestFirst) loose + placed else placed + loose) {
        out.add(named.getValue(key))
        followers[key]?.let(out::addAll)
    }
    return out
}

/** What [snapshot] is after [changes], as far as records show it. */
internal fun applyChanges(snapshot: LibrarySnapshot, changes: LibraryChanges, pinLimit: Int): LibrarySnapshot {
    val lists = LinkedHashMap<String, LibraryList>()
    snapshot.lists.forEach { lists[it.id] = it }
    changes.removedLists.forEach { lists.remove(it) }
    for (change in changes.lists) changeList(change, lists[change.id])?.let { lists[change.id] = it }
    val artists = LinkedHashMap<String, LibraryArtist>()
    snapshot.artists.forEach { artists[it.id] = it }
    for ((id, artist) in changes.artists) if (artist == null) artists.remove(id) else artists[id] = artist
    return snapshot.copy(
        lists = lists.values.toList(),
        artists = artists.values.toList(),
        pins = changePins(snapshot.pins, changes.unpin, changes.pin, pinLimit),
    )
}
