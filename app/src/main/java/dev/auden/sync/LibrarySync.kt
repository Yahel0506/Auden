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
    /**
     * Was here when a computer was linked: a removal that computer made before is not of this. It protects only from
     * one that has not [confirmed] it.
     */
    val fresh: Boolean = false,
    /**
     * The linked computers that have this exact version. Kept rather than those still to confirm, so that a computer
     * nothing is known of counts as not having it: the safe side.
     */
    val confirmed: Set<String> = emptySet(),
    /**
     * What the library itself cannot answer. For a list, `{maker}`, the device that first had it; for the `order`
     * detail, the order as last agreed; for a pin there was no place for, `{refused}`; for a song or a detail of a
     * list that is not here and for another device's listening, the record's value as received.
     */
    val v: JsonElement? = null,
)

/**
 * What of a shadow outlives being forgotten, or a change of how the library is told: what other devices said they
 * heard, with its versions. Losing it would count their listening twice.
 */
internal fun keptListening(rows: Collection<Shadow>): List<Shadow> = rows.filter { it.k.startsWith("play\n") && it.v != null }

/** Where the shadow is kept. */
internal interface ShadowStore {
    fun load(): List<Shadow>
    /** [rows] are written and the rows under the keys [removed] deleted, at once. */
    fun save(rows: Collection<Shadow>, removed: Collection<String> = emptyList())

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
     * look, and what was taken. [from] is the computer [incoming] came from, null for a look of this phone alone.
     * [plays] looks at the listening too, which changes with every song.
     */
    suspend fun exchange(
        incoming: SyncRecords = emptyMap(),
        plays: Boolean = incoming.containsKey(SyncCollection.PLAY),
        from: String? = null,
    ): SyncExchange = alone { look(incoming, plays, firstAt, from) }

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
        mine.mapNotNull { record(keyOf(c, it.id)) }
    }

    /**
     * The computer [peer] has these versions of [c], or with no [versions] every one there is here. Only an exact
     * version counts: having been sent is not enough, a record is confirmed when the other says it has it.
     */
    suspend fun told(c: SyncCollection, peer: String, versions: List<SyncVersion>? = null) = alone {
        if (c == SyncCollection.PLAY) return@alone
        val rows = if (versions == null) {
            val prefix = keyOf(c, "")
            shadow!!.values.filter { it.k.startsWith(prefix) }
        } else {
            versions.mapNotNull { v -> shadow!![keyOf(c, v.id)]?.takeIf { it.t == v.t && it.d == v.d } }
        }
        put(rows.filter { !it.gone && peer !in it.confirmed }.map { it.copy(confirmed = it.confirmed + peer) })
    }

    /**
     * Of the records of [c] that came, those to say this phone has: not what is of a list removed here, which was not
     * taken, nor anything it could not read.
     */
    suspend fun has(c: SyncCollection, records: List<SyncRecord>): List<SyncVersion> = alone {
        records.mapNotNull { r ->
            val s = shadow!![keyOf(c, r.id)] ?: return@mapNotNull null
            SyncVersion(r.id, r.t, r.d).takeIf { !newer(r.t, r.d, s.t, s.d) }
        }
    }

    /** The computers linked now: what one that left had confirmed is forgotten. */
    suspend fun setPeers(ids: Set<String>) = alone {
        put(shadow!!.values.filter { row -> row.confirmed.any { it !in ids } }.map { it.copy(confirmed = it.confirmed intersect ids) })
    }

    /** The computer [id] was just linked: it has nothing of what is here, and its earlier removals are not of it. */
    suspend fun joined(id: String) = alone {
        put(
            shadow!!.values
                .filter { !it.gone && !it.k.startsWith(PLAY_PREFIX) && !provisional(it) }
                .map { it.copy(confirmed = it.confirmed - id, fresh = true) },
        )
    }

    /**
     * The same album or playlist saved on two devices becomes one list. The one that stays is the
     * oldest; it takes the other's songs it lacks, and its note, web cover and pin where it has none; then the other
     * is removed as a removal made here. The songs are on disk in the one that stays before the other goes, so being
     * stopped half way leaves both and never neither. Returns what is to be told.
     */
    suspend fun mergeTwins(): SyncExchange = alone {
        val first = look(emptyMap(), plays = false, firstAt = firstAt, from = null)
        val pairs = twins(library.read(plays = false))
        if (pairs.isEmpty()) return@alone first
        val moved = LinkedHashSet<String>()
        for ((stays, loser) in pairs) merge(stays, loser, moved)
        val second = look(emptyMap(), plays = false, firstAt = firstAt, from = null)

        val out = LinkedHashMap<Pair<SyncCollection, String>, SyncRecord>()
        fun add(records: SyncRecords) = records.forEach { (c, of) -> of.forEach { out[c to it.id] = it } }
        add(first.changed)
        add(second.changed)
        // A list that went takes back what the first look had to say of it.
        val gone = out.entries.filter { it.key.first == SyncCollection.LIST && it.value.value == null }.map { it.key.second }.toSet()
        out.keys.removeAll { (c, id) -> (c == SyncCollection.ITEM || c == SyncCollection.DETAIL) && id.substringBefore('\n') in gone }
        moved.forEach { k -> record(k)?.let { out[collectionOf(k) to it.id] = it } }
        SyncExchange(grouped(out.entries.map { it.key.first to it.value }), emptyMap())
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
        if (asOfNow) look(emptyMap(), plays = true, firstAt = now(), from = null)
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
                    runCatching { look(emptyMap(), plays = true, firstAt = now(), from = null) }.onFailure { drop() }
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
        val kept = keptListening(load().values)
        store.replaceAll(kept)
        shadow = kept.associateByTo(LinkedHashMap()) { it.k }
        values = null
        playsRead = false
    }

    private fun put(rows: List<Shadow>) {
        if (rows.isEmpty()) return
        rows.forEach { shadow!![it.k] = it }
        store.save(rows)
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
            // What a list, an order or a pin keep in `v` is this engine's own note, never their value.
            ?: s.v?.takeIf {
                c == SyncCollection.ITEM || c == SyncCollection.PLAY || (c == SyncCollection.DETAIL && it !is JsonObject)
            }
            ?: return null
        return SyncRecord(id, s.t, s.d, value)
    }

    private class Taken(val c: SyncCollection, val record: SyncRecord, val parsed: Any?)

    private suspend fun look(incoming: SyncRecords, plays: Boolean, firstAt: Long, from: String?): SyncExchange {
        val shadow = shadow!!
        val snapshot = library.read(plays)
        val dirty = LinkedHashSet<String>()
        val removed = LinkedHashSet<String>()

        // A pin that was refused and has since been made by hand is an ordinary pin again.
        val pages = snapshot.pins.toHashSet()
        for (list in snapshot.lists) {
            val k = detailKey(list.id, ListField.PINNED)
            val s = shadow[k] ?: continue
            if (refused(s) && pageOf(list.id) in pages) {
                shadow[k] = s.copy(v = null)
                dirty.add(k)
            }
        }

        val before = project(snapshot)
        val changed = compare(before, firstAt, dirty, removed)
        // Removing a list unpins it: a pin left behind would take one of the few places.
        val stale = snapshot.pins.filterTo(LinkedHashSet()) {
            it.startsWith(pageOf("")) && shadow[keyOf(SyncCollection.LIST, listOfPage(it))]?.gone == true
        }
        if (stale.isNotEmpty()) library.apply(LibraryChanges(unpin = stale))

        val taken = LinkedHashMap<String, Taken>()
        val listThere = HashMap<String, Boolean>()
        for (c in SyncCollection.entries) {
            for (record in incoming[c].orEmpty()) {
                if (!wellFormed(c, record)) continue
                if (c == SyncCollection.PLAY && record.id.startsWith("$me|")) continue
                // Of a list removed here: whoever sent it keeps the list, whole, when it had something this did not.
                if (isPart(c)) {
                    val list = record.id.substringBefore('\n')
                    if (!(listThere[list] ?: (shadow[keyOf(SyncCollection.LIST, list)]?.gone != true))) continue
                }
                val k = keyOf(c, record.id)
                val other = taken[k]?.record
                if (other != null && !newer(record.t, record.d, other.t, other.d)) continue
                val here = shadow[k]
                if (!newer(record.t, record.d, here?.t, here?.d)) continue
                val value = record.value?.takeUnless { it is JsonNull }
                if (value == null && c == SyncCollection.LIST && record.id == LIKED && here == null) continue
                if (value == null && here != null && !here.gone) {
                    val list = c == SyncCollection.LIST
                    val parts = if (list) partsOf(record.id) else emptyList()
                    // Removed elsewhere before it knew of something here (or Liked, which cannot be): kept, and told.
                    val keep = (here.fresh && unconfirmed(here, from, record.d)) ||
                        (list && (record.id == LIKED || unconfirmed(here, from, record.d) || parts.any { wouldBeLost(it, from, record.d) }))
                    if (keep) {
                        shadow[k] = here.copy(t = record.t + 1, d = me, fresh = false, confirmed = emptySet())
                        dirty.add(k)
                        changed.add(k)
                        parts.forEach { changed.add(it.k) }
                        continue
                    }
                }
                val parsed = if (value == null) null else parse(c, record.id, value) ?: continue
                if (c == SyncCollection.LIST) listThere[record.id] = value != null
                taken[k] = Taken(c, record.copy(value = value), parsed)
            }
        }

        var after = before
        if (taken.isNotEmpty()) {
            val changes = take(taken, snapshot, from, dirty, removed)
            after = project(applyChanges(snapshot.copy(pins = snapshot.pins - stale), changes, PIN_LIMIT))
            if (!changes.isEmpty) library.apply(changes)

            // A list just made has a name and an order until its own come: they are older than any, or they would
            // pass for a change made here.
            for ((k, value) in after) {
                if (collectionOf(k) != SyncCollection.DETAIL || k in shadow) continue
                shadow[k] = Shadow(k, 0L, "", l = print(SyncCollection.DETAIL, value))
                dirty.add(k)
            }
            // What the library shows now is what was agreed on, not a change to tell: also where taking it in moved
            // something else.
            for ((k, s) in shadow.entries.toList()) {
                val c = collectionOf(k)
                if (c == SyncCollection.PLAY && (!plays || !idOf(k).startsWith("$me|"))) continue
                val value = after[k]
                val l = value?.let { print(c, it) }
                var next = s
                if (l != s.l && !(s.gone && l == null)) next = next.copy(l = l)
                // It is held now: the library answers for it, except for the order, which outlives it here.
                val held = c == SyncCollection.ITEM ||
                    (c == SyncCollection.DETAIL && !refused(s) && idOf(k).substringAfter('\n') != ListField.ORDER)
                if (l != null && held && next.v != null) next = next.copy(v = null)
                if (next !== s) {
                    shadow[k] = next
                    dirty.add(k)
                }
            }
        }
        values = after
        if (plays) playsRead = true
        removed.removeAll(shadow.keys)
        dirty.retainAll(shadow.keys)
        if (dirty.isNotEmpty() || removed.isNotEmpty()) store.save(dirty.map { shadow.getValue(it) }, removed)

        // What the other device changed later than this one is settled already.
        val tell = changed.filter { it !in taken }.mapNotNull { k -> record(k)?.let { collectionOf(k) to it } }
        return SyncExchange(
            changed = grouped(tell),
            accepted = grouped(taken.values.map { it.c to it.record }),
        )
    }

    private fun partsOf(list: String): List<Shadow> {
        val items = "$ITEM_PREFIX$list\n"
        val details = "$DETAIL_PREFIX$list\n"
        return shadow!!.values.filter { it.k.startsWith(items) || it.k.startsWith(details) }
    }

    /** Something of a list that would go with it unseen; the order alone is not worth a list that was removed. */
    private fun wouldBeLost(s: Shadow, from: String?, by: String): Boolean =
        !s.gone && !provisional(s) && unconfirmed(s, from, by) &&
            !(s.k.startsWith(DETAIL_PREFIX) && s.k.substringAfterLast('\n') == ListField.ORDER)

    /** A removed list is one record: what was of it is forgotten, not marked removed. */
    private fun forgetParts(list: String, dirty: MutableSet<String>, removed: MutableSet<String>) {
        for (part in partsOf(list)) {
            shadow!!.remove(part.k)
            dirty.remove(part.k)
            removed.add(part.k)
        }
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
    private fun compare(
        view: Map<String, JsonElement>,
        firstAt: Long,
        dirty: MutableSet<String>,
        removed: MutableSet<String>,
    ): LinkedHashSet<String> {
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
                v = when {
                    c == SyncCollection.LIST -> listMeta(old?.let(::maker) ?: me)
                    value == null || c != SyncCollection.DETAIL -> null
                    idOf(k).substringAfter('\n') == ListField.ORDER -> value
                    else -> old?.v?.takeIf { old != null && refused(old) }
                },
            )
            dirty.add(k)
            changed.add(k)
        }

        for ((k, value) in view) {
            if (shadow[k]?.l != print(collectionOf(k), value)) mark(k, value)
        }
        // A list goes with all that was in it: one record says it.
        val gone = shadow.values.filter { it.k.startsWith(LIST_PREFIX) && it.l != null && it.k !in view }.map { it.k }
        for (k in gone) {
            mark(k, null)
            forgetParts(idOf(k), dirty, removed)
            changed.removeAll(removed)
        }
        val rest = shadow.values.filter { it.l != null && it.k !in view && !it.k.startsWith(PLAY_PREFIX) }.map { it.k }
        for (k in rest) mark(k, null)
        return changed
    }

    /** What the taken records ask of one list. */
    private class Edit {
        var made: ListValue? = null
        var title: String? = null
        var setCover = false
        var cover: String? = null
        var setNote = false
        var note: String? = null
        val remove = HashSet<String>()
        val add = ArrayList<LibrarySong>()
        var reorder = false
        var t = 0L
    }

    /** Puts the [taken] records in the shadow and works out what they ask of the library. */
    private fun take(
        taken: Map<String, Taken>,
        snapshot: LibrarySnapshot,
        from: String?,
        dirty: MutableSet<String>,
        removed: MutableSet<String>,
    ): LibraryChanges {
        val shadow = shadow!!
        val here = snapshot.lists.associateByTo(HashMap()) { it.id }

        val removedLists = LinkedHashSet<String>()
        val edits = LinkedHashMap<String, Edit>()
        val unpin = LinkedHashSet<String>()
        val pin = ArrayList<String>()
        val artists = LinkedHashMap<String, LibraryArtist?>()
        val linked = ArrayList<LinkedMonth>()

        /** A record taken as it came: the device it came from has it, and the one that made it; the others do not yet. */
        fun entry(k: String, record: SyncRecord, v: JsonElement? = null) {
            shadow[k] = Shadow(k, record.t, record.d, gone = record.value == null, confirmed = setOfNotNull(from, record.d.takeIf { from != null }), v = v)
            dirty.add(k)
        }

        fun edit(list: String, t: Long) = edits.getOrPut(list) { Edit() }.also { it.t = maxOf(it.t, t) }

        fun detail(list: String, field: String, parsed: Any?, t: Long) {
            when (field) {
                ListField.TITLE -> edit(list, t).title = parsed as String?
                ListField.PINNED -> if (parsed == null) unpin.add(pageOf(list)) else pin.add(pageOf(list))
                ListField.COVER -> edit(list, t).let {
                    it.setCover = true
                    it.cover = parsed as String?
                }
                ListField.NOTE -> edit(list, t).let {
                    it.setNote = true
                    it.note = parsed as String?
                }
                ListField.ORDER -> edit(list, t).reorder = true
            }
        }

        // Lists first: whether a song or a detail has a list here depends on them.
        for ((k, t) in taken) {
            if (t.c != SyncCollection.LIST) continue
            val id = t.record.id
            val value = t.parsed as ListValue?
            val maker = shadow[k]?.let(::maker) ?: t.record.d
            entry(k, t.record, listMeta(maker))
            if (value == null) {
                if (id != LIKED) {
                    removedLists.add(id)
                    unpin.add(pageOf(id))
                    forgetParts(id, dirty, removed)
                }
                continue
            }
            edit(id, t.record.t).made = value
        }
        fun listHere(id: String) = id !in removedLists && (id == LIKED || id in here || edits[id]?.made != null)

        // Songs and details that came before their list did, for the lists that are being made now.
        val made = edits.entries.filter { it.key != LIKED && it.key !in here && it.value.made != null }.map { it.key }
        for (list in made) {
            for (s in partsOf(list)) {
                if (s.gone || s.v == null || s.k in taken || refused(s)) continue
                val id = idOf(s.k).substringAfter('\n')
                if (s.k.startsWith(ITEM_PREFIX)) {
                    val song = holdable(id, readItem(s.v)) ?: continue
                    edit(list, s.t).add.add(song)
                } else {
                    val parsed = readDetail(id, s.v) ?: continue
                    detail(list, id, parsed, s.t)
                    if (id == ListField.ORDER) continue
                }
                shadow[s.k] = s.copy(v = null)
                dirty.add(s.k)
            }
        }

        val keysHere = HashMap<String, Set<String>>()
        for ((k, t) in taken) {
            val record = t.record
            when (t.c) {
                SyncCollection.LIST -> Unit
                SyncCollection.DETAIL -> {
                    val list = record.id.substringBefore('\n')
                    val field = record.id.substringAfter('\n')
                    if (list in removedLists) continue
                    // Not here yet: remembered whole, to be handed on and put in when the list comes.
                    val there = listHere(list)
                    entry(k, record, record.value?.takeIf { !there || field == ListField.ORDER || field !in FIELDS })
                    if (there) detail(list, field, t.parsed, record.t)
                }
                SyncCollection.ITEM -> {
                    val list = record.id.substringBefore('\n')
                    val key = record.id.substringAfter('\n')
                    if (list in removedLists) continue
                    if (record.value == null) {
                        entry(k, record)
                        if (listHere(list)) edit(list, record.t).remove.add(key)
                        continue
                    }
                    @Suppress("UNCHECKED_CAST")
                    val item = t.parsed as Pair<SongData, Long>
                    val present = key in keysHere.getOrPut(list) { here[list]?.songs.orEmpty().mapNotNullTo(HashSet()) { it.key } }
                    val song = holdable(key, item)
                    if (present && listHere(list)) {
                        entry(k, record)
                    } else if (song != null && listHere(list)) {
                        entry(k, record)
                        edit(list, record.t).add.add(song)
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

        // No pin is pushed out to make room: one that does not fit is remembered, and still told as pinned.
        val pinned = changePins(snapshot.pins, unpin, pin, PIN_LIMIT).toHashSet()
        for (page in pin) {
            if (page in pinned) continue
            val k = detailKey(listOfPage(page), ListField.PINNED)
            val s = shadow[k] ?: continue
            shadow[k] = s.copy(v = REFUSED)
            dirty.add(k)
        }

        val lists = edits.entries.filter { listHere(it.key) }.map { (id, edit) ->
            val row = shadow[detailKey(id, ListField.ORDER)]
            val order = row?.takeIf { !it.gone }?.v?.let { it.strings() }
            ListChange(
                id = id,
                t = edit.t,
                create = id == LIKED || id !in here,
                made = edit.made,
                title = edit.title,
                setCover = edit.setCover,
                cover = edit.cover,
                setNote = edit.setNote,
                note = edit.note,
                removeKeys = edit.remove,
                add = edit.add,
                order = order ?: here[id]?.songs?.mapNotNull { it.key }.orEmpty(),
                reorder = edit.reorder || (id !in here && edit.made != null && order != null),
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

    /** Lists here that are one album or playlist saved on two devices, as the one that stays and the one that goes. */
    private fun twins(snapshot: LibrarySnapshot): List<Pair<String, String>> {
        val shadow = shadow!!
        fun madeBy(list: LibraryList) = shadow[keyOf(SyncCollection.LIST, list.id)]?.let { maker(it) ?: it.d }
        val groups = snapshot.lists
            .filter { it.id != LIKED && sourceOf(it) != null && shadow[keyOf(SyncCollection.LIST, it.id)]?.gone == false }
            .groupBy { it.kind to sourceOf(it) }
        return groups.values.filter { it.size > 1 }.flatMap { group ->
            // The same on every device: were two to do it at once, they would not remove one each.
            val ranked = group.sortedWith(compareBy<LibraryList> { it.createdAt }.thenBy { it.id })
            val stays = ranked.first()
            ranked.drop(1)
                // Two copies made on one device are what its listener wanted.
                .filter { madeBy(it) != madeBy(stays) }
                // A picture made on this phone would be deleted with its list and the other cannot take it.
                .filterNot { stays.coverUrl == null && it.coverUrl != null && webArt(it.coverUrl) == null }
                .map { stays.id to it.id }
        }
    }

    private suspend fun merge(staysId: String, loserId: String, moved: MutableSet<String>) {
        val shadow = shadow!!
        var snapshot = library.read(plays = false)
        val stays = snapshot.lists.firstOrNull { it.id == staysId } ?: return
        val loser = snapshot.lists.firstOrNull { it.id == loserId } ?: return
        val have = stays.songs.mapNotNullTo(HashSet()) { it.key }
        val add = loser.songs.filter { song -> if (song.key != null) song.key !in have else stays.songs.none { it.ref == song.ref } }
        val note = loser.note?.takeIf { stays.note == null }
        val cover = webArt(loser.coverUrl)?.takeIf { stays.coverUrl == null }
        if (add.isNotEmpty() || note != null || cover != null) {
            val change = ListChange(
                id = staysId,
                t = now(),
                create = false,
                setCover = cover != null,
                cover = cover,
                setNote = note != null,
                note = note,
                add = add,
                order = stays.songs.mapNotNull { it.key } + add.mapNotNull { it.key },
            )
            library.apply(LibraryChanges(lists = listOf(change)))
        }

        // Songs this phone cannot hold are only records: they move as records, on disk before the other list goes.
        val theirs = "$ITEM_PREFIX$loserId\n"
        val rows = ArrayList<Shadow>()
        for (s in shadow.values.filter { it.k.startsWith(theirs) && !it.gone && it.v != null }) {
            val key = s.k.substring(theirs.length)
            val k = "$ITEM_PREFIX$staysId\n$key"
            val own = shadow[k]
            if (key in have || loser.songs.any { it.key == key } || (own != null && !own.gone)) continue
            rows.add(Shadow(k, maxOf(now(), (own?.t ?: 0L) + 1), me, v = s.v))
            moved.add(k)
        }
        if (rows.isNotEmpty()) {
            val k = detailKey(staysId, ListField.ORDER)
            val order = shadow[k]
            val keys = order?.v?.strings().orEmpty()
            // In the other list's order, the songs held among them too: one that cannot be held keeps its place after
            // the song it followed there.
            val records = rows.map { idOf(it.k).substringAfter('\n') }
            val moving = records.toHashSet().apply { addAll(add.mapNotNull { it.key }) }
            val theirOrder = shadow[detailKey(loserId, ListField.ORDER)]?.v?.strings().orEmpty()
            val added = (theirOrder + records).distinct().filter { it in moving && it !in keys }
            val next = JsonArray((keys + added).map(::JsonPrimitive))
            put(rows + (order?.copy(v = next) ?: Shadow(k, 0L, "", v = next)))
        }

        // Read again: the other only goes once everything of it is in the one that stays.
        snapshot = library.read(plays = false)
        val kept = snapshot.lists.firstOrNull { it.id == staysId } ?: return
        val going = snapshot.lists.firstOrNull { it.id == loserId } ?: return
        val keys = kept.songs.mapNotNullTo(HashSet()) { it.key }
        if (going.songs.any { song -> if (song.key != null) song.key !in keys else kept.songs.none { it.ref == song.ref } }) return

        val pinned = pageOf(loserId) in snapshot.pins
        val refusedPin = !pinned && shadow[detailKey(loserId, ListField.PINNED)]?.let(::refused) == true
        val page = pageOf(staysId)
        // The place the other had goes to the one that stays, in the same write, so it always fits.
        library.apply(
            LibraryChanges(
                removedLists = setOf(loserId),
                unpin = setOfNotNull(pageOf(loserId).takeIf { pinned }),
                pin = if (pinned && page !in snapshot.pins) listOf(page) else emptyList(),
            ),
        )
        // A pin that never fitted stays one that does not fit: it is not made by itself.
        if ((pinned || refusedPin) && page !in library.read(plays = false).pins) {
            val k = detailKey(staysId, ListField.PINNED)
            put(listOf(shadow[k]?.copy(v = REFUSED) ?: Shadow(k, 0L, "", v = REFUSED)))
        }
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
            val pinned = pageOf(list.id) in pins || shadow[detailKey(list.id, ListField.PINNED)]?.let(::refused) == true
            // An untouched, empty Liked is not told: it would win over the one a computer has.
            if (liked && keys.isEmpty() && !pinned && list.note == null && (s == null || s.gone)) continue
            out[k] = listValue(
                if (liked) ListValue(LIKED_TITLE, 0L, null, "PLAYLIST")
                else ListValue(list.title, list.createdAt, list.sourceId, list.kind),
            )
            fun detail(field: String, value: JsonElement) {
                out[detailKey(list.id, field)] = value
            }
            if (!liked) detail(ListField.TITLE, JsonPrimitive(list.title))
            if (pinned) detail(ListField.PINNED, JsonPrimitive(true))
            if (!liked) webArt(list.coverUrl)?.let { detail(ListField.COVER, JsonPrimitive(it)) }
            list.note?.let { detail(ListField.NOTE, JsonPrimitive(it)) }
            val remembered = shadow[detailKey(list.id, ListField.ORDER)]?.v?.strings().orEmpty()
            detail(ListField.ORDER, JsonArray(overlay(keys, remembered, unheld[list.id]).map(::JsonPrimitive)))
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
        // Zero and no device: the name and order a list has until its own come.
        if (record.t < 0L || record.t >= MAX_TIME) return false
        if (record.d.length > MAX_DEVICE) return false
        if (record.id.isEmpty() || record.id.length > MAX_ID) return false
        return when (c) {
            SyncCollection.LIST -> '\n' !in record.id
            SyncCollection.ITEM -> record.id.indexOf('\n').let { it > 0 && it < record.id.length - 1 }
            SyncCollection.DETAIL -> {
                val list = record.id.substringBefore('\n')
                val field = record.id.substringAfter('\n', "")
                val removal = record.value == null || record.value is JsonNull
                // A list always has a name and an order; Liked's name is each app's own.
                list.isNotEmpty() && field.isNotEmpty() && '\n' !in field &&
                    !(removal && (field == ListField.TITLE || field == ListField.ORDER)) &&
                    !(list == LIKED && field == ListField.TITLE)
            }
            SyncCollection.ARTIST -> true
            SyncCollection.PLAY -> record.id.lastIndexOf('|').let { it > 0 && isMonth(record.id.substring(it + 1)) }
        }
    }

    private fun parse(c: SyncCollection, id: String, value: JsonElement): Any? = when (c) {
        SyncCollection.LIST -> readList(value)
        SyncCollection.DETAIL -> readDetail(id.substringAfter('\n'), value)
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
        const val LIST_PREFIX = "list\n"
        const val DETAIL_PREFIX = "detail\n"
        const val ITEM_PREFIX = "item\n"
        const val PLAY_PREFIX = "play\n"
        val FIELDS = setOf(ListField.TITLE, ListField.PINNED, ListField.COVER, ListField.NOTE, ListField.ORDER)
        val REFUSED = buildJsonObject { put("refused", true) }

        fun keyOf(c: SyncCollection, id: String) = "${c.wire}\n$id"
        fun detailKey(list: String, field: String) = "$DETAIL_PREFIX$list\n$field"
        fun idOf(k: String) = k.substring(k.indexOf('\n') + 1)
        fun collectionOf(k: String): SyncCollection {
            val wire = k.substring(0, k.indexOf('\n'))
            return SyncCollection.entries.first { it.wire == wire }
        }

        /** A song or a detail is of a list. */
        fun isPart(c: SyncCollection) = c == SyncCollection.ITEM || c == SyncCollection.DETAIL

        /** [pageOf] the other way round. */
        fun listOfPage(page: String) = if (page == pageOf(LIKED)) LIKED else page.removePrefix(pageOf(""))

        fun newer(t: Long, d: String, otherT: Long?, otherD: String?): Boolean =
            otherT == null || otherD == null || t > otherT || (t == otherT && d > otherD)

        /** A name or an order given to a list just made: nobody's change. */
        fun provisional(s: Shadow) = s.t == 0L && s.d.isEmpty()

        /**
         * Whether a removal of [s] was made without knowing of it. In a network it may come [from] another device than the
         * one it was made [by], which only takes and passes on what it was right to remove: that either has it will do.
         */
        fun unconfirmed(s: Shadow, from: String?, by: String) = (from == null || from !in s.confirmed) && by !in s.confirmed

        /** What tells that a record changed. A song in a list is there or not: its details fill in by themselves. */
        fun print(c: SyncCollection, value: JsonElement): String {
            if (c == SyncCollection.ITEM) return "1"
            val text = if (c == SyncCollection.LIST) JsonObject((value as JsonObject) - "title").toString() else value.toString()
            // FNV-1a, for this phone only.
            var hash = -0x340d631b7bdddcdbL
            for (i in text.indices) hash = (hash xor text[i].code.toLong()) * 0x100000001b3L
            return java.lang.Long.toHexString(hash) + ":" + text.length
        }

        fun listMeta(maker: String): JsonObject = buildJsonObject { put("maker", maker) }

        fun maker(s: Shadow): String? = ((s.v as? JsonObject)?.get("maker") as? JsonPrimitive)?.content

        fun refused(s: Shadow): Boolean = ((s.v as? JsonObject)?.get("refused") as? JsonPrimitive)?.booleanOrNull == true

        /** What two devices save one album or playlist under; null for a list that is nobody else's. */
        fun sourceOf(list: LibraryList): String? {
            val source = list.sourceId?.trim().orEmpty()
            // A daily mix is made on each device: two kept under one name are not one list.
            if (source.isEmpty() || source.startsWith("local:")) return null
            return source.removePrefix("VL")
        }
    }
}
