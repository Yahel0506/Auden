package dev.auden.metadata.tags

/**
 * Edits the Matroska tags and cover of a WebM. No cluster moves: an old `Tags` or `Attachments` element gives
 * up its room, and the edited copy, with what the change does not touch, goes into the free room ahead of the
 * audio where it fits and at the end of the file where it does not. A player only looks past the audio for
 * what the `SeekHead` lists, so the list is rewritten to say where each one is.
 */
internal object WebmEditor {

    private const val EBML = 0x1A45DFA3L
    private const val SEGMENT = 0x18538067L
    private const val SEEK_HEAD = 0x114D9B74L
    private const val SEEK = 0x4DBBL
    private const val SEEK_ID = 0x53ABL
    private const val INFO = 0x1549A966L
    private const val SEGMENT_TITLE = 0x7BA9L
    private const val SEEK_POSITION = 0x53ACL
    private const val CLUSTER = 0x1F43B675L
    private const val TAGS = 0x1254C367L
    private const val TAG = 0x7373L
    private const val TARGETS = 0x63C0L
    private const val TARGET_TYPE = 0x68CAL
    private const val SIMPLE_TAG = 0x67C8L
    private const val TAG_NAME = 0x45A3L
    private const val TAG_STRING = 0x4487L
    private const val ATTACHMENTS = 0x1941A469L
    private const val ATTACHED_FILE = 0x61A7L
    private const val FILE_NAME = 0x466EL
    private const val FILE_MIME = 0x4660L
    private const val FILE_DATA = 0x465CL
    private const val FILE_UID = 0x46AEL
    private const val VOID = 0xECL
    private const val CRC = 0xBFL

    /** The level a tag marked as being about the whole album is at; its title and artist are the album's. */
    private const val ALBUM_LEVEL = 50L

    private const val MAX_ELEMENT = 64L * 1024 * 1024

    private class Element(val id: Long, val start: Long, val content: Long, val size: Long, val sizeWidth: Int, val unknown: Boolean) {
        val end get() = content + size
    }

    private fun vintWidth(first: Int): Int {
        if (first == 0) throw UnsupportedFile("not a variable-length integer")
        return Integer.numberOfLeadingZeros(first) - 23
    }

    private fun element(bytes: Bytes, at: Long, limit: Long): Element {
        val idWidth = vintWidth(bytes.read(at, 1).u(0))
        if (idWidth > 4) throw UnsupportedFile("bad element id")
        val id = bytes.read(at, idWidth).beLong(0, idWidth)
        val sizeWidth = vintWidth(bytes.read(at + idWidth, 1).u(0))
        val raw = bytes.read(at + idWidth, sizeWidth).beLong(0, sizeWidth)
        val mask = (1L shl (7 * sizeWidth)) - 1
        val size = raw and mask
        val content = at + idWidth + sizeWidth
        val unknown = size == mask
        if (!unknown && size > limit - content) throw UnsupportedFile("element past its parent")
        return Element(id, at, content, if (unknown) limit - content else size, sizeWidth, unknown)
    }

    private fun elements(bytes: Bytes, from: Long, to: Long): List<Element> {
        val out = ArrayList<Element>()
        var at = from
        while (at < to) {
            val next = element(bytes, at, to)
            // An unsized cluster hides where the next element starts, and with it any tags after it.
            if (next.unknown) throw UnsupportedFile("an element of unknown size")
            out += next
            at = next.end
        }
        return out
    }

    private class Node(val id: Long, val payload: ByteArray) {
        fun children(): List<Node> {
            val source = ArrayBytes(payload)
            return elements(source, 0, source.length).map { Node(it.id, payload.copyOfRange(it.content.toInt(), it.end.toInt())) }
        }

        fun encoded(): ByteArray = encode(id, payload)

        fun number(): Long = payload.beLong(0, payload.size.coerceAtMost(8))

        fun text(): String = String(payload, Charsets.UTF_8).trimEnd('\u0000')
    }

    private fun idBytes(id: Long): ByteArray {
        var width = 1
        while (width < 4 && id ushr (8 * width) != 0L) width++
        return ByteArray(width) { (id ushr (8 * (width - 1 - it))).toByte() }
    }

    private fun vint(value: Long, width: Int): ByteArray {
        val out = ByteArray(width) { (value ushr (8 * (width - 1 - it))).toByte() }
        out[0] = (out[0].toInt() or (0x80 ushr (width - 1))).toByte()
        return out
    }

    private fun encode(id: Long, payload: ByteArray): ByteArray {
        var width = 1
        while (width < 8 && payload.size > (1L shl (7 * width)) - 2) width++
        return concat(listOf(idBytes(id), vint(payload.size.toLong(), width), payload))
    }

    /** A `Void` element exactly [length] bytes long, to stand where something was. */
    private fun void(length: Long): ByteArray {
        if (length < 2 || length > MAX_ELEMENT) throw UnsupportedFile("cannot blank $length bytes")
        val width = if (length - 2 <= 126) 1 else 8
        return concat(listOf(idBytes(VOID), vint(length - 1 - width, width), ByteArray((length - 1 - width).toInt())))
    }

    private class Segment(val element: Element, val children: List<Element>)

    private fun parse(bytes: Bytes): Segment {
        val header = element(bytes, 0, bytes.length)
        if (header.id != EBML) throw UnsupportedFile("not a WebM")
        val segment = element(bytes, header.end, bytes.length)
        if (segment.id != SEGMENT) throw UnsupportedFile("no segment")
        if (segment.end != bytes.length) throw UnsupportedFile("data after the segment")
        return Segment(segment, elements(bytes, segment.content, segment.end))
    }

    private fun node(bytes: Bytes, element: Element): Node {
        if (element.size > MAX_ELEMENT) throw UnsupportedFile("element too large")
        return Node(element.id, bytes.read(element.content, element.size.toInt()))
    }

    private fun simpleTag(name: String, value: String): ByteArray = encode(
        SIMPLE_TAG,
        concat(listOf(encode(TAG_NAME, name.toByteArray(Charsets.US_ASCII)), encode(TAG_STRING, value.toByteArray(Charsets.UTF_8)))),
    )

    private val NAMES = mapOf(
        "title" to listOf("TITLE"),
        "artist" to listOf("ARTIST"),
        "album" to listOf("ALBUM"),
        "albumArtist" to listOf("ALBUMARTIST", "ALBUM_ARTIST"),
        "genre" to listOf("GENRE"),
        "year" to listOf("DATE_RELEASED", "DATE", "YEAR"),
        "track" to listOf("TRACKNUMBER", "PART_NUMBER"),
        "disc" to listOf("DISCNUMBER", "DISC"),
    )

    /** The changed fields, and the new value of each; empty means take it out. */
    private fun fields(changes: TagChanges): Map<String, String> = buildMap {
        fun number(value: Int) = if (value > 0) value.toString() else ""
        changes.title?.let { put("title", it) }
        changes.artist?.let { put("artist", it) }
        changes.album?.let { put("album", it) }
        changes.albumArtist?.let { put("albumArtist", it) }
        changes.genre?.let { put("genre", it) }
        changes.year?.let { put("year", number(it)) }
        changes.track?.let { put("track", number(it)) }
        changes.disc?.let { put("disc", number(it)) }
    }

    private fun tagName(simple: Node): String = simple.children().firstOrNull { it.id == TAG_NAME }?.text()?.uppercase().orEmpty()

    private fun level(tag: Node): Long? =
        tag.children().firstOrNull { it.id == TARGETS }?.children()?.firstOrNull { it.id == TARGET_TYPE }?.number()

    /** [tag] without the changed values, or null when nothing but its target is left. */
    private fun cleaned(tag: Node, changed: Set<String>): ByteArray? {
        val replaced = if (level(tag) == ALBUM_LEVEL) {
            buildSet {
                if ("album" in changed) add("TITLE")
                if ("albumArtist" in changed) add("ARTIST")
                changed.filter { it !in setOf("title", "artist") }.forEach { addAll(NAMES.getValue(it)) }
            }
        } else {
            changed.flatMapTo(HashSet()) { NAMES.getValue(it) }
        }
        val kept = tag.children().filter { it.id != CRC && !(it.id == SIMPLE_TAG && tagName(it) in replaced) }
        if (kept.none { it.id == SIMPLE_TAG }) return null
        return encode(TAG, concat(kept.map { it.encoded() }))
    }

    private fun newTags(old: List<Node>, changes: TagChanges): ByteArray? {
        val fields = fields(changes)
        val tags = old.flatMap { it.children() }.filter { it.id == TAG }.mapNotNull { cleaned(it, fields.keys) }.toMutableList()
        val added = fields.filterValues { it.isNotEmpty() }.map { (field, value) -> simpleTag(NAMES.getValue(field).first(), value) }
        if (added.isNotEmpty()) tags += encode(TAG, concat(listOf(encode(TARGETS, ByteArray(0))) + added))
        return if (tags.isEmpty()) null else encode(TAGS, concat(tags))
    }

    private fun isPicture(file: Node) = file.children().firstOrNull { it.id == FILE_MIME }?.text()?.startsWith("image/") == true

    private fun fileName(file: Node) = file.children().firstOrNull { it.id == FILE_NAME }?.text().orEmpty()

    private fun newAttachments(old: List<Node>, cover: TagChanges.Cover): ByteArray {
        val files = old.flatMap { it.children() }.filter { it.id == ATTACHED_FILE }
        val covers = files.filter { isPicture(it) && fileName(it).startsWith("cover", ignoreCase = true) }
            .ifEmpty { files.filter(::isPicture) }
        val name = if (cover.mime == "image/png") "cover.png" else "cover.jpg"
        val added = encode(
            ATTACHED_FILE,
            concat(
                listOf(
                    encode(FILE_NAME, name.toByteArray()),
                    encode(FILE_MIME, cover.mime.toByteArray()),
                    encode(FILE_UID, be64(1L + (System.nanoTime() and 0x7FFFFFFFFFFFL))),
                    encode(FILE_DATA, cover.bytes),
                ),
            ),
        )
        return encode(ATTACHMENTS, concat(files.filter { it !in covers }.map { it.encoded() } + added))
    }

    /** The splices that blank what would contradict the change inside an element that stays where it is. */
    private fun blankInside(bytes: Bytes, parent: Element, unwanted: (Element) -> Boolean): List<Splice> {
        val children = elements(bytes, parent.content, parent.end)
        val gone = children.filter(unwanted)
        if (gone.isEmpty()) return emptyList()
        // A checksum over the old contents would no longer match them.
        return (gone + children.filter { it.id == CRC }).map { Splice(it.start, it.end, void(it.end - it.start)) }
    }

    /** Free bytes ahead of the audio, and what is to be written into them from their start. */
    private class Room(var at: Long, val start: Long, val end: Long) {
        val written = ArrayList<ByteArray>()

        /** What is left over has to be nothing or enough for a `Void`. */
        fun take(element: ByteArray): Boolean {
            val left = end - at - element.size
            if (left != 0L && left < 2) return false
            written += element
            at += element.size
            return true
        }

        fun splice(): Splice = Splice(start, end, concat(if (at == end) written else written + void(end - at)))
    }

    private fun seekEntry(id: ByteArray, position: Long): ByteArray =
        encode(SEEK, concat(listOf(encode(SEEK_ID, id), encode(SEEK_POSITION, be64(position)))))

    private fun elementId(element: ByteArray): ByteArray = element.copyOf(vintWidth(element.u(0)))

    fun plan(bytes: Bytes, changes: TagChanges): EditPlan {
        val segment = parse(bytes)
        if (changes.isEmpty) return EditPlan(emptyList(), audioInPlace = true)
        val editsTags = fields(changes).isNotEmpty()
        val gone = buildSet {
            if (editsTags) add(TAGS)
            if (changes.cover != null) add(ATTACHMENTS)
        }
        val removed = segment.children.filter { it.id in gone }
        val added = ArrayList<ByteArray>()
        if (editsTags) newTags(removed.filter { it.id == TAGS }.map { node(bytes, it) }, changes)?.let { added += it }
        changes.cover?.let { cover -> added += newAttachments(removed.filter { it.id == ATTACHMENTS }.map { node(bytes, it) }, cover) }

        fun isFree(element: Element) = element.id in gone || element.id == VOID || element.id == CRC

        // What is being replaced at the very end of the file is cut off rather than blanked.
        var cut = segment.element.end
        for (child in segment.children.asReversed()) {
            if (child.id in gone || child.id == VOID) cut = child.start else break
        }
        val children = segment.children.filter { it.start < cut }
        val firstCluster = children.indexOfFirst { it.id == CLUSTER }.coerceAtLeast(0)
        val splices = ArrayList<Splice>()
        val used = HashSet<Long>()

        // The list of where things are takes the free room right behind it, so that it can grow.
        val seekHead = children.firstOrNull { it.id == SEEK_HEAD }
        var seekRoom: Room? = null
        var keptEntries = emptyList<ByteArray>()
        if (seekHead != null) {
            val behind = children.drop(children.indexOf(seekHead) + 1).takeWhile(::isFree)
            val end = behind.lastOrNull()?.end ?: seekHead.end
            keptEntries = node(bytes, seekHead).children()
                .filter { entry -> entry.id == SEEK && entry.children().none { it.id == SEEK_ID && it.number() in gone } }
                .map { it.encoded() }
            val wanted = encode(SEEK_HEAD, concat(keptEntries + added.map { seekEntry(elementId(it), 0) }))
            val left = end - seekHead.start - wanted.size
            if (left == 0L || left >= 2) {
                seekRoom = Room(seekHead.start + wanted.size, seekHead.start, end)
                used += seekHead.start
                behind.forEach { used += it.start }
            }
        }

        val rooms = ArrayList<Room>()
        var run = ArrayList<Element>()
        fun closeRun() {
            if (run.isNotEmpty()) rooms += Room(run.first().start, run.first().start, run.last().end)
            run = ArrayList()
        }
        for (child in children.take(firstCluster)) {
            if (child.start !in used && isFree(child)) run += child else closeRun()
        }
        closeRun()

        val tail = ArrayList<ByteArray>()
        var tailAt = cut
        val entries = ArrayList<ByteArray>()
        for (element in added) {
            val inside = listOfNotNull(seekRoom).plus(rooms).firstNotNullOfOrNull { room ->
                val at = room.at
                at.takeIf { room.take(element) }
            }
            val at = inside ?: tailAt.also {
                tail += element
                tailAt += element.size
            }
            entries += seekEntry(elementId(element), at - segment.element.content)
        }

        for (child in children) {
            when {
                child.start in used || rooms.any { child.start >= it.start && child.start < it.end } -> Unit
                child.id in gone || child.id == CRC -> splices += Splice(child.start, child.end, void(child.end - child.start))
                child.id == INFO && changes.title != null -> splices += blankInside(bytes, child) { it.id == SEGMENT_TITLE }
                child.id == SEEK_HEAD -> splices += blankInside(bytes, child) { seek ->
                    seek.id == SEEK && node(bytes, seek).children().any { it.id == SEEK_ID && it.number() in gone }
                }
            }
        }
        seekRoom?.let { room ->
            val head = encode(SEEK_HEAD, concat(keptEntries + entries))
            val rest = concat(room.written)
            val left = room.end - room.at
            splices += Splice(room.start, room.end, concat(listOf(head, rest) + if (left == 0L) emptyList() else listOf(void(left))))
        }
        rooms.forEach { splices += it.splice() }
        val appended = concat(tail)
        splices += Splice(cut, segment.element.end, appended)

        if (!segment.element.unknown) {
            val size = cut - segment.element.content + appended.size
            val width = segment.element.sizeWidth
            if (size > (1L shl (7 * width)) - 2) throw UnsupportedFile("the segment size no longer fits")
            splices += Splice(segment.element.content - width, segment.element.content, vint(size, width))
        }
        return EditPlan(splices, audioInPlace = true)
    }

    fun read(bytes: Bytes): ReadTags {
        val segment = parse(bytes)
        val tags = segment.children.filter { it.id == TAGS }.flatMap { node(bytes, it).children() }.filter { it.id == TAG }
        fun find(field: String, albumTitle: String? = null): String? {
            for (tag in tags) {
                val wanted = if (level(tag) == ALBUM_LEVEL) listOfNotNull(albumTitle) else NAMES.getValue(field)
                val simple = tag.children().firstOrNull { it.id == SIMPLE_TAG && tagName(it) in wanted } ?: continue
                return simple.children().firstOrNull { it.id == TAG_STRING }?.text()
            }
            return null
        }
        val pictures = segment.children.filter { it.id == ATTACHMENTS }.flatMap { node(bytes, it).children() }
            .filter { it.id == ATTACHED_FILE && isPicture(it) }
        val front = pictures.firstOrNull { fileName(it).startsWith("cover", ignoreCase = true) } ?: pictures.firstOrNull()
        return ReadTags(
            title = find("title"),
            artist = find("artist"),
            album = find("album", "TITLE"),
            albumArtist = find("albumArtist", "ARTIST"),
            genre = find("genre"),
            year = leadingNumber(find("year")),
            track = leadingNumber(find("track")),
            disc = leadingNumber(find("disc")),
            cover = front?.children()?.firstOrNull { it.id == FILE_DATA }?.payload,
        )
    }
}
