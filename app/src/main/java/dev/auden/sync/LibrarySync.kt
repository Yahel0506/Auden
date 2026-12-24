package dev.auden.sync

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.security.MessageDigest

/** What the engine remembers of one record; see [ShadowStore]. */
internal data class Shadow(
    /** `<collection>\n<id>` */
    val k: String,
    val t: Long,
    val d: String,
    /** The record as this library shows it, hashed; null when it does not (removed, or not something it can hold). */
    val l: String? = null,
    val gone: Boolean = false,
    /** Was here when the devices were linked and the other has not been told: a removal it made before is not of this. */
    val fresh: Boolean = false,
    /**
     * What the library itself cannot answer. For a list, `{order, pinRefused}`; for a song it cannot hold and for
     * another device's listening, the record's value as received.
     */
    val v: JsonElement? = null,
)

/** Where the shadow is kept. */
internal interface ShadowStore {
    fun load(): List<Shadow>
    fun save(rows: Collection<Shadow>)

    /** Everything goes and [rows] take its place, at once. */
    fun replaceAll(rows: Collection<Shadow>)
}

/**
 * The library as records. Nothing in the app has to say what it changed: a look at the library against what it was at
 * the last one (the shadow) does. Every operation runs alone; one that fails leaves what is known as it was saved.
 */
class LibrarySync internal constructor(
    private val library: SyncLibrary,
    private val store: ShadowStore,
    private val me: String,
    private val now: () -> Long,
    /** How old the records of a first look are: a computer's say 1, so what the phone has already wins. */
    private val firstAt: Long = 2L,
) {
    private val mutex = Mutex()
    private var shadow: MutableMap<String, Shadow>? = null

    /** The records as they were at the last look. */
    private var values: Map<String, JsonElement>? = null
    private var playsRead = false

    /**
     * Looks at the library, takes in what is newer in [incoming] and returns what had changed here since the last
     * look, and what was taken. [plays] looks at the listening too, which changes with every song.
     */
    suspend fun exchange(
        incoming: SyncRecords = emptyMap(),
        plays: Boolean = incoming.containsKey(SyncCollection.PLAY),
    ): SyncExchange = alone { look(incoming, plays, firstAt) }

    /** A sum of each collection: two devices with the same ones have nothing to tell each other. */
    suspend fun digest(): Map<SyncCollection, String> = alone {
        SyncCollection.entries.associateWith { c ->
            val lines = index(c).map { "${it.id}|${it.t}|${it.d}" }.sorted()
            MessageDigest.getInstance("SHA-256").digest(lines.joinToString("\u0000").toByteArray())
                .joinToString("") { byte -> (byte.toInt() and 0xff).toString(16).padStart(2, '0') }
        }
    }

    suspend fun indexOf(c: SyncCollection): List<SyncVersion> = alone { index(c) }

    /** What is newer here than in the other device's index [theirs], or not in it. */
    suspend fun newerThan(c: SyncCollection, theirs: List<SyncVersion>): List<SyncRecord> = alone {
        val known = theirs.associateBy { it.id }
        val mine = index(c).filter { newer(it.t, it.d, known[it.id]?.t, known[it.id]?.d) }
        if (mine.isNotEmpty() && (values == null || (c == SyncCollection.PLAY && !playsRead))) {
            val snapshot = library.read(plays = true)
            values = project(snapshot)
            playsRead = true
        }
        val told = ArrayList<Shadow>()
        val out = mine.mapNotNull { version ->
            val k = keyOf(c, version.id)
            val s = shadow!!.getValue(k)
            val record = record(k) ?: return@mapNotNull null
            if (s.fresh) told.add(s.copy(fresh = false).also { shadow!![k] = it })
            record
        }
        if (told.isNotEmpty()) store.save(told)
        out
    }

    /** Whether the other device's index [theirs] has something newer than here, or not here. */
    suspend fun lacks(c: SyncCollection, theirs: List<SyncVersion>): Boolean = alone {
        theirs.any {
            val s = shadow!![keyOf(c, it.id)]
            !(c == SyncCollection.PLAY && it.id.startsWith("$me|")) && newer(it.t, it.d, s?.t, s?.d)
        }
    }

    /**
     * Forgets what is known of the other devices, so nothing that is missing here is taken for removed; their
     * listening stays known, to be handed on. With [asOfNow], the library is this device's word on everything.
     */
    suspend fun forget(asOfNow: Boolean = false) = alone {
        wipe()
        if (asOfNow) look(emptyMap(), plays = true, firstAt = now())
        Unit
    }

    /**
     * Runs [block], which puts another library in this one's place (a restored backup), with no sync looking at it
     * half done. What is known is forgotten before it starts, so that a process killed in the middle cannot later take
     * what is missing for removed; afterwards the library counts as changed now. Nothing to do when nothing is known.
     */
    internal suspend fun <T> replacing(block: suspend () -> T): T = mutex.withLock {
        withContext(Dispatchers.IO) {
            val had = load().isNotEmpty()
            if (had) wipe()
            try {
                block()
            } finally {
                if (had) {
                    // A look that fails leaves an empty shadow, which the next one reads as a first: still no removals.
                    runCatching { look(emptyMap(), plays = true, firstAt = now()) }.onFailure { drop() }
                }
            }
        }
    }

    private suspend fun <T> alone(job: suspend () -> T): T = mutex.withLock {
        withContext(Dispatchers.IO) {
            try {
                load()
                job()
            } catch (e: Throwable) {
                // Nothing was saved: what is known goes back to what is on disk.
                drop()
                throw e
            }
        }
    }

    private fun drop() {
        shadow = null
        values = null
        playsRead = false
    }

    private fun load(): MutableMap<String, Shadow> =
        shadow ?: LinkedHashMap<String, Shadow>().also { map ->
            store.load().forEach { map[it.k] = it }
            shadow = map
        }

    private fun wipe() {
        val kept = load().values.filter { it.k.startsWith(PLAY_PREFIX) && it.v != null }
        store.replaceAll(kept)
        shadow = kept.associateByTo(LinkedHashMap()) { it.k }
        values = null
        playsRead = false
    }

    private fun index(c: SyncCollection): List<SyncVersion> {
        val prefix = keyOf(c, "")
        return shadow!!.values.mapNotNull { if (it.k.startsWith(prefix)) SyncVersion(it.k.substring(prefix.length), it.t, it.d) else null }
    }

    /** The record under [k] as it can be handed on; null when there is nothing to say of it. */
    private fun record(k: String): SyncRecord? {
        val s = shadow!![k] ?: return null
        val id = idOf(k)
        if (s.gone) return SyncRecord(id, s.t, s.d, null)
        val c = collectionOf(k)
        val value = values?.get(k)
            // A list's `v` is this engine's own note about it, never its value.
            ?: s.v?.takeIf { c == SyncCollection.ITEM || c == SyncCollection.PLAY }
            ?: return null
        return SyncRecord(id, s.t, s.d, value)
    }

    private class Taken(val c: SyncCollection, val record: SyncRecord, val parsed: Any?)

    private suspend fun look(incoming: SyncRecords, plays: Boolean, firstAt: Long): SyncExchange {
        val shadow = shadow!!
        val snapshot = library.read(plays)
        val dirty = LinkedHashSet<String>()

        // A pin that was refused and has since been made by hand is an ordinary pin again.
        val pages = snapshot.pins.toHashSet()
        for (list in snapshot.lists) {
            val k = keyOf(SyncCollection.LIST, list.id)
            val s = shadow[k] ?: continue
            if (refused(s) && pageOf(list.id) in pages) {
                shadow[k] = s.copy(v = listMeta(orderOf(s), false))
                dirty.add(k)
            }
        }

        val before = project(snapshot)
        val changed = compare(before, firstAt, dirty)

        val taken = LinkedHashMap<String, Taken>()
        for (c in SyncCollection.entries) {
            for (record in incoming[c].orEmpty()) {
                if (!wellFormed(c, record)) continue
                if (c == SyncCollection.PLAY && record.id.startsWith("$me|")) continue
                val k = keyOf(c, record.id)
                val other = taken[k]?.record
                if (other != null && !newer(record.t, record.d, other.t, other.d)) continue
                val here = shadow[k]
                if (!newer(record.t, record.d, here?.t, here?.d)) continue
                val value = record.value?.takeUnless { it is JsonNull }
                val liked = c == SyncCollection.LIST && record.id == LIKED
                if (value == null && here != null && (here.fresh || (liked && here.l != null))) {
                    // Removed elsewhere before it knew of this one (or Liked, which cannot be): kept, and told.
                    shadow[k] = here.copy(t = record.t + 1, d = me, fresh = false, gone = false)
                    dirty.add(k)
                    changed.add(k)
                    continue
                }
                val parsed = if (value == null) null else parse(c, record.id, value) ?: continue
                taken[k] = Taken(c, record.copy(value = value), parsed)
            }
        }

        var after = before
        if (taken.isNotEmpty()) {
            val changes = take(taken, snapshot, dirty)
            after = project(applyChanges(snapshot, changes, PIN_LIMIT))
            if (!changes.isEmpty) library.apply(changes)

            // What the library shows now is what was agreed on, not a change to tell: also where taking it in moved
            // something else.
            for ((k, s) in shadow.entries.toList()) {
                val c = collectionOf(k)
                if (c == SyncCollection.PLAY && (!plays || !idOf(k).startsWith("$me|"))) continue
                val value = after[k]
                val l = value?.let { print(c, it) }
                var next = s
                if (l != s.l && !(s.gone && l == null)) next = next.copy(l = l)
                if (l != null && c == SyncCollection.ITEM && next.v != null) next = next.copy(v = null)
                if (next !== s) {
                    shadow[k] = next
                    dirty.add(k)
                }
            }
        }
        values = after
        if (plays) playsRead = true
        if (dirty.isNotEmpty()) store.save(dirty.map { shadow.getValue(it) })

        // What the other device changed later than this one is settled already.
        val tell = changed.filter { it !in taken }.mapNotNull { k -> record(k)?.let { collectionOf(k) to it } }
        return SyncExchange(
            changed = grouped(tell),
            accepted = grouped(taken.values.map { it.c to it.record }),
        )
    }

    private fun grouped(records: List<Pair<SyncCollection, SyncRecord>>): SyncRecords {
        val out = LinkedHashMap<SyncCollection, List<SyncRecord>>()
        for (c in SyncCollection.entries) {
            val of = records.mapNotNull { if (it.first == c) it.second else null }
            if (of.isNotEmpty()) out[c] = of
        }
        return out
    }

    /** Marks in the shadow what is not as it was, as of now; returns the keys. */
    private fun compare(view: Map<String, JsonElement>, firstAt: Long, dirty: MutableSet<String>): LinkedHashSet<String> {
        val shadow = shadow!!
        val first = shadow.keys.all { it.startsWith(PLAY_PREFIX) }
        val time = now()
        val changed = LinkedHashSet<String>()

        fun mark(k: String, value: JsonElement?) {
            val old = shadow[k]
            val c = collectionOf(k)
            shadow[k] = Shadow(
                k = k,
                // A month has one writer, so it is always dated now: born old, one that changed while the devices
                // were apart would lose to the copy the other still holds.
                t = if (old != null) maxOf(time, old.t + 1) else if (first && c != SyncCollection.PLAY) firstAt else time,
                d = me,
                l = value?.let { print(c, it) },
                gone = value == null,
                fresh = old == null && first && firstAt < time,
                v = if (c == SyncCollection.LIST && value != null) {
                    listMeta((value as JsonObject)["order"].strings(), old != null && refused(old))
                } else {
                    null
                },
            )
            dirty.add(k)
            changed.add(k)
        }

        for ((k, value) in view) {
            if (shadow[k]?.l != print(collectionOf(k), value)) mark(k, value)
        }
        val gone = shadow.values.filter { it.l != null && it.k !in view && !it.k.startsWith(PLAY_PREFIX) }.map { it.k }
        for (k in gone) mark(k, null)
        return changed
    }

    /** Puts the [taken] records in the shadow and works out what they ask of the library. */
    private fun take(taken: Map<String, Taken>, snapshot: LibrarySnapshot, dirty: MutableSet<String>): LibraryChanges {
        val shadow = shadow!!
        val here = snapshot.lists.associateByTo(HashMap()) { it.id }

        val removedLists = LinkedHashSet<String>()
        val details = LinkedHashMap<String, Pair<Long, ListValue>>()
        val add = HashMap<String, MutableList<LibrarySong>>()
        val remove = HashMap<String, MutableSet<String>>()
        val touched = LinkedHashMap<String, Long>()
        val unpin = LinkedHashSet<String>()
        val pin = ArrayList<String>()
        val artists = LinkedHashMap<String, LibraryArtist?>()
        val linked = ArrayList<LinkedMonth>()

        fun entry(k: String, record: SyncRecord, v: JsonElement? = null) {
            shadow[k] = Shadow(k, record.t, record.d, gone = record.value == null, v = v)
            dirty.add(k)
        }

        // Lists first: whether a song's list is here depends on them.
        for ((k, t) in taken) {
            if (t.c != SyncCollection.LIST) continue
            val id = t.record.id
            val value = t.parsed as ListValue?
            if (value == null) {
                entry(k, t.record)
                if (id != LIKED) {
                    removedLists.add(id)
                    unpin.add(pageOf(id))
                }
                continue
            }
            details[id] = t.record.t to value
            if (value.pinned) pin.add(pageOf(id)) else unpin.add(pageOf(id))
            entry(k, t.record, listMeta(value.order, false))
        }
        val pinned = changePins(snapshot.pins, unpin, pin, PIN_LIMIT).toHashSet()
        for ((id, pair) in details) {
            if (pair.second.pinned && pageOf(id) !in pinned) {
                val k = keyOf(SyncCollection.LIST, id)
                shadow[k] = shadow.getValue(k).copy(v = listMeta(pair.second.order, true))
            }
        }
        fun listHere(id: String) = id !in removedLists && (id == LIKED || id in here || id in details)

        // Songs that came before their list did, for the lists that are being made now.
        val made = details.keys.filterTo(HashSet()) { it != LIKED && it !in here }
        if (made.isNotEmpty()) {
            for ((k, s) in shadow.entries.toList()) {
                if (s.gone || s.v == null || k in taken || !k.startsWith(ITEM_PREFIX)) continue
                val id = idOf(k)
                val list = id.substringBefore('\n')
                if (list !in made) continue
                val song = holdable(id.substringAfter('\n'), readItem(s.v)) ?: continue
                add.getOrPut(list) { ArrayList() }.add(song)
                shadow[k] = s.copy(v = null)
                dirty.add(k)
            }
        }

        val keysHere = HashMap<String, Set<String>>()
        for ((k, t) in taken) {
            val record = t.record
            when (t.c) {
                SyncCollection.LIST -> Unit
                SyncCollection.ITEM -> {
                    val list = record.id.substringBefore('\n')
                    val key = record.id.substringAfter('\n')
                    if (record.value == null) {
                        entry(k, record)
                        remove.getOrPut(list) { HashSet() }.add(key)
                        touched[list] = maxOf(record.t, touched[list] ?: 0L)
                        continue
                    }
                    @Suppress("UNCHECKED_CAST")
                    val item = t.parsed as Pair<SongData, Long>
                    val present = key in keysHere.getOrPut(list) { here[list]?.songs.orEmpty().mapNotNullTo(HashSet()) { it.key } }
                    val song = holdable(key, item)
                    if (list in removedLists || (present && listHere(list))) {
                        entry(k, record)
                    } else if (song != null && listHere(list)) {
                        entry(k, record)
                        add.getOrPut(list) { ArrayList() }.add(song)
                        touched[list] = maxOf(record.t, touched[list] ?: 0L)
                    } else {
                        // Not something this phone can hold: remembered whole, to be handed on, never removed.
                        entry(k, record, record.value)
                    }
                }
                SyncCollection.ARTIST -> {
                    entry(k, record)
                    artists[record.id] = t.parsed as LibraryArtist?
                }
                SyncCollection.PLAY -> {
                    // Removed: nothing of what was heard is taken away, a month pruned there is not one forgotten here.
                    entry(k, record, record.value)
                    (t.parsed as LinkedMonth?)?.let(linked::add)
                }
            }
        }

        val lists = LinkedHashSet<String>().apply {
            addAll(details.keys)
            addAll(touched.keys)
            addAll(add.keys)
        }.filter { it !in removedLists && (it == LIKED || it in here || it in details) }.map { id ->
            val incoming = details[id]
            val k = keyOf(SyncCollection.LIST, id)
            val order = incoming?.second?.order
                ?: shadow[k]?.let(::orderOf)?.takeIf { it.isNotEmpty() }
                ?: here[id]?.songs?.mapNotNull { it.key }.orEmpty()
            ListChange(
                id = id,
                t = maxOf(incoming?.first ?: 0L, touched[id] ?: 0L),
                create = id == LIKED || id !in here,
                details = incoming?.second?.details,
                removeKeys = remove[id].orEmpty(),
                add = add[id].orEmpty(),
                order = order,
            )
        }
        return LibraryChanges(
            removedLists = removedLists.filterTo(LinkedHashSet()) { it in here },
            lists = lists,
            unpin = unpin.filterTo(LinkedHashSet()) { it in snapshot.pins },
            pin = pin.filter { it !in snapshot.pins },
            artists = artists,
            linked = linked,
        )
    }

    /** The library as records. */
    private fun project(snapshot: LibrarySnapshot): Map<String, JsonElement> {
        val shadow = shadow!!
        // Songs of a list this phone cannot hold keep their places in the order it tells.
        val unheld = HashMap<String, MutableSet<String>>()
        for ((k, s) in shadow) {
            if (s.gone || s.v == null || !k.startsWith(ITEM_PREFIX)) continue
            val id = idOf(k)
            unheld.getOrPut(id.substringBefore('\n')) { HashSet() }.add(id.substringAfter('\n'))
        }
        val pins = snapshot.pins.toHashSet()
        val out = LinkedHashMap<String, JsonElement>()
        for (list in snapshot.lists) {
            val liked = list.id == LIKED
            val k = keyOf(SyncCollection.LIST, list.id)
            val s = shadow[k]
            val keys = LinkedHashSet<String>()
            for (song in list.songs) {
                val key = song.key ?: continue
                val data = song.data ?: continue
                if (keys.add(key)) out[keyOf(SyncCollection.ITEM, "${list.id}\n$key")] = itemValue(data, song.addedAt)
            }
            val pinned = pageOf(list.id) in pins || (s != null && refused(s))
            // An untouched, empty Liked is not told: it would win over the one a computer has.
            if (liked && keys.isEmpty() && !pinned && list.note == null && (s == null || s.gone)) continue
            val details = if (liked) {
                ListDetails(LIKED_TITLE, 0L, null, "PLAYLIST", null, list.note)
            } else {
                ListDetails(list.title, list.createdAt, list.sourceId, list.kind, webArt(list.coverUrl), list.note)
            }
            out[k] = listValue(details, pinned, overlay(keys, s?.let(::orderOf).orEmpty(), unheld[list.id]))
        }
        for (artist in snapshot.artists) out[keyOf(SyncCollection.ARTIST, artist.id)] = artistValue(artist)
        val plays = snapshot.plays
        if (plays != null) {
            for ((month, share) in plays) out[keyOf(SyncCollection.PLAY, "$me|$month")] = share
        } else {
            // Not looked at now: as they were.
            values?.forEach { (k, v) -> if (k.startsWith(PLAY_PREFIX)) out[k] = v }
        }
        return out
    }

    /** [keys] with those of [unheld] that are not among them, each after the song it followed in [remembered]. */
    private fun overlay(keys: Set<String>, remembered: List<String>, unheld: Set<String>?): List<String> {
        if (unheld == null) return keys.toList()
        val missing = unheld.filterTo(HashSet()) { it !in keys }
        if (missing.isEmpty()) return keys.toList()
        val leading = ArrayList<String>()
        val followers = HashMap<String, MutableList<String>>()
        var last: String? = null
        for (key in remembered) {
            if (key in keys) {
                last = key
            } else if (missing.remove(key)) {
                val previous = last
                if (previous == null) leading.add(key) else followers.getOrPut(previous) { ArrayList() }.add(key)
            }
        }
        val out = ArrayList<String>(keys.size + unheld.size)
        out.addAll(leading)
        for (key in keys) {
            out.add(key)
            followers[key]?.let(out::addAll)
        }
        out.addAll(missing.sorted())
        return out
    }

    /** The song as the library would keep it; null when it cannot. */
    private fun holdable(key: String, item: Pair<SongData, Long>?): LibrarySong? {
        val (song, addedAt) = item ?: return null
        val videoId = song.videoId ?: return null
        if (!isYouTubeId(videoId) || key != "v:$videoId") return null
        return LibrarySong(key, song, addedAt)
    }

    private fun wellFormed(c: SyncCollection, record: SyncRecord): Boolean {
        if (record.t <= 0L || record.t >= MAX_TIME) return false
        if (record.d.isEmpty() || record.d.length > MAX_DEVICE) return false
        if (record.id.isEmpty() || record.id.length > MAX_ID) return false
        return when (c) {
            SyncCollection.LIST -> '\n' !in record.id
            SyncCollection.ITEM -> record.id.indexOf('\n').let { it > 0 && it < record.id.length - 1 }
            SyncCollection.ARTIST -> true
            SyncCollection.PLAY -> record.id.lastIndexOf('|').let { it > 0 && isMonth(record.id.substring(it + 1)) }
        }
    }

    private fun parse(c: SyncCollection, id: String, value: JsonElement): Any? = when (c) {
        SyncCollection.LIST -> readList(value)
        SyncCollection.ITEM -> readItem(value)
        SyncCollection.ARTIST -> readArtist(id, value)
        SyncCollection.PLAY -> {
            val month = id.substringAfterLast('|')
            readBucket(month, value)?.let { LinkedMonth(id.substringBeforeLast('|'), month, it) }
        }
    }

    private companion object {
        /** `AppSettings.MAX_PINNED_PLAYLISTS`. */
        const val PIN_LIMIT = 6
        const val LIKED_TITLE = "Liked songs"
        const val MAX_TIME = 1L shl 53
        const val MAX_DEVICE = 128
        const val MAX_ID = 1024
        const val ITEM_PREFIX = "item\n"
        const val PLAY_PREFIX = "play\n"

        fun keyOf(c: SyncCollection, id: String) = "${c.wire}\n$id"
        fun idOf(k: String) = k.substring(k.indexOf('\n') + 1)
        fun collectionOf(k: String): SyncCollection = when (k.substring(0, k.indexOf('\n'))) {
            "list" -> SyncCollection.LIST
            "item" -> SyncCollection.ITEM
            "artist" -> SyncCollection.ARTIST
            else -> SyncCollection.PLAY
        }

        fun newer(t: Long, d: String, otherT: Long?, otherD: String?): Boolean =
            otherT == null || otherD == null || t > otherT || (t == otherT && d > otherD)

        /** What tells that a record changed. A song in a list is there or not: its details fill in by themselves. */
        fun print(c: SyncCollection, value: JsonElement): String {
            if (c == SyncCollection.ITEM) return "1"
            // FNV-1a, for this phone only.
            var hash = -0x340d631b7bdddcdbL
            val text = value.toString()
            for (i in text.indices) hash = (hash xor text[i].code.toLong()) * 0x100000001b3L
            return java.lang.Long.toHexString(hash) + ":" + text.length
        }

        fun listMeta(order: List<String>, pinRefused: Boolean): JsonObject = buildJsonObject {
            put("order", JsonArray(order.map(::JsonPrimitive)))
            if (pinRefused) put("pinRefused", true)
        }

        fun orderOf(s: Shadow): List<String> = (s.v as? JsonObject)?.get("order").strings()

        fun refused(s: Shadow): Boolean = ((s.v as? JsonObject)?.get("pinRefused") as? JsonPrimitive)?.booleanOrNull == true
    }
}
