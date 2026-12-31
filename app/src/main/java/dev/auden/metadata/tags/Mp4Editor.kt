package dev.auden.metadata.tags

/**
 * Edits the iTunes items of an M4A: the download tagger appends a new metadata box, which a player would ignore
 * in favour of one already there, so this rewrites the items in the box the file has and keeps the others.
 *
 * Growing `moov` moves whatever follows it. That is absorbed by a `free` box where there is one, and otherwise
 * every table that records a position in the file is moved with it: chunk offsets, fragment base offsets and the
 * random-access index. A file with a table this does not know how to move is refused.
 */
internal object Mp4Editor {

    private const val MAX_MOOV = 64L * 1024 * 1024

    private class Box(val start: Long, val header: Int, val size: Long, val type: String) {
        val content get() = start + header
        val end get() = start + size
    }

    /** The boxes in `[from, to)`. Fewer than eight spare bytes at the end are allowed only if they are zero. */
    private fun boxes(bytes: Bytes, from: Long, to: Long): List<Box> {
        val out = ArrayList<Box>()
        var at = from
        while (at + 8 <= to) {
            val head = bytes.read(at, 8)
            var size = head.beLong(0, 4)
            val type = String(head, 4, 4, Charsets.ISO_8859_1)
            var header = 8
            if (size == 1L) {
                size = bytes.read(at + 8, 8).beLong(0, 8)
                header = 16
            } else if (size == 0L) {
                size = to - at
            }
            if (size < header || size > to - at) throw UnsupportedFile("box $type does not fit")
            out += Box(at, header, size, type)
            at += size
        }
        if (at < to && bytes.read(at, (to - at).toInt()).any { it != 0.toByte() }) throw UnsupportedFile("stray bytes")
        return out
    }

    private fun box(type: String, payload: ByteArray): ByteArray =
        concat(listOf(be32(8L + payload.size), type.toByteArray(Charsets.ISO_8859_1), payload))

    private fun free(size: Long): ByteArray = box("free", ByteArray((size - 8).toInt()))

    private fun ByteArray.children(): List<Box> = boxes(ArrayBytes(this), 0, size.toLong())

    private fun ByteArray.slice(box: Box): ByteArray = copyOfRange(box.start.toInt(), box.end.toInt())

    private fun ByteArray.payload(box: Box): ByteArray = copyOfRange(box.content.toInt(), box.end.toInt())

    // ── The metadata items ──────────────────────────────────────────────────

    private const val NAM = "\u00a9nam"
    private const val ART = "\u00a9ART"
    private const val ALB = "\u00a9alb"
    private const val GEN = "\u00a9gen"
    private const val DAY = "\u00a9day"

    private class Meta(val prefix: ByteArray, val children: ByteArray)

    /** `meta` is a full box in MP4 and a plain one in QuickTime; the handler box right inside tells which. */
    private fun meta(payload: ByteArray): Meta {
        val bare = payload.size >= 8 && String(payload, 4, 4, Charsets.ISO_8859_1) == "hdlr"
        val at = if (bare) 0 else 4
        if (payload.size < at) throw UnsupportedFile("short meta box")
        return Meta(payload.copyOfRange(0, at), payload.copyOfRange(at, payload.size))
    }

    private fun handler(meta: Meta): String? {
        val hdlr = meta.children.children().firstOrNull { it.type == "hdlr" } ?: return null
        val payload = meta.children.payload(hdlr)
        return if (payload.size >= 12) String(payload, 8, 4, Charsets.ISO_8859_1) else null
    }

    private fun data(type: Int, value: ByteArray): ByteArray = box("data", concat(listOf(be32(type.toLong()), ByteArray(4), value)))

    private fun textItem(type: String, value: String) = box(type, data(1, value.toByteArray(Charsets.UTF_8)))

    private fun positionItem(type: String, number: Int, total: Int, length: Int): ByteArray {
        val value = ByteArray(length)
        value[2] = (number shr 8).toByte()
        value[3] = number.toByte()
        value[4] = (total shr 8).toByte()
        value[5] = total.toByte()
        return box(type, data(0, value))
    }

    private fun replacedTypes(changes: TagChanges): Set<String> = buildSet {
        if (changes.title != null) add(NAM)
        if (changes.artist != null) add(ART)
        if (changes.album != null) add(ALB)
        if (changes.albumArtist != null) add("aART")
        if (changes.genre != null) addAll(listOf(GEN, "gnre"))
        if (changes.year != null) add(DAY)
        if (changes.track != null) add("trkn")
        if (changes.disc != null) add("disk")
        if (changes.cover != null) add("covr")
    }

    /** The value of an item's first `data` box, without its type and locale. */
    private fun itemValue(ilst: ByteArray, item: Box): ByteArray? {
        val payload = ilst.payload(item)
        val data = runCatching { payload.children() }.getOrNull()?.firstOrNull { it.type == "data" } ?: return null
        val value = payload.payload(data)
        return if (value.size >= 8) value.copyOfRange(8, value.size) else null
    }

    private fun newItems(changes: TagChanges, oldIlst: ByteArray?): List<ByteArray> {
        fun total(type: String): Int {
            val ilst = oldIlst ?: return 0
            val item = ilst.children().firstOrNull { it.type == type } ?: return 0
            val value = itemValue(ilst, item) ?: return 0
            return if (value.size >= 6) value.beLong(4, 2).toInt() else 0
        }
        return buildList {
            changes.title?.takeIf { it.isNotEmpty() }?.let { add(textItem(NAM, it)) }
            changes.artist?.takeIf { it.isNotEmpty() }?.let { add(textItem(ART, it)) }
            changes.album?.takeIf { it.isNotEmpty() }?.let { add(textItem(ALB, it)) }
            changes.albumArtist?.takeIf { it.isNotEmpty() }?.let { add(textItem("aART", it)) }
            changes.genre?.takeIf { it.isNotEmpty() }?.let { add(textItem(GEN, it)) }
            changes.year?.takeIf { it > 0 }?.let { add(textItem(DAY, it.toString())) }
            changes.track?.takeIf { it > 0 }?.let { add(positionItem("trkn", it, total("trkn"), 8)) }
            changes.disc?.takeIf { it > 0 }?.let { add(positionItem("disk", it, total("disk"), 6)) }
            changes.cover?.let { add(box("covr", data(if (it.mime == "image/png") 14 else 13, it.bytes))) }
        }
    }

    private fun hdlr(): ByteArray {
        val body = ByteArray(25)
        "mdirappl".toByteArray(Charsets.US_ASCII).copyInto(body, 8)
        return box("hdlr", body)
    }

    private fun ByteArray.hasIlst(udta: Box): Boolean {
        val payload = payload(udta)
        val meta = payload.children().firstOrNull { it.type == "meta" } ?: return false
        return meta(payload.payload(meta)).children.children().any { it.type == "ilst" }
    }

    /**
     * [udta] with the changed items taken out of its list and, when [add], the new values put in. Loose
     * QuickTime-style atoms of the same fields, which some players read first, go too.
     */
    private fun editUdta(udta: ByteArray, changes: TagChanges, add: Boolean): ByteArray {
        val replaced = replacedTypes(changes)
        val loose = replaced + buildList {
            if (changes.title != null) add("titl")
            if (changes.artist != null) add("perf")
            if (changes.album != null) add("albm")
            if (changes.year != null) add("yrrc")
        }
        var metaSeen = false
        val children = udta.children().filter { it.type !in loose }.map { child ->
            if (child.type != "meta" || metaSeen) return@map udta.slice(child)
            metaSeen = true
            box("meta", editMeta(udta.payload(child), changes, add, replaced))
        }.toMutableList()
        if (!metaSeen && add) {
            val items = newItems(changes, null)
            if (items.isNotEmpty()) children += box("meta", concat(listOf(ByteArray(4), hdlr(), box("ilst", concat(items)))))
        }
        return box("udta", concat(children))
    }

    private fun editMeta(payload: ByteArray, changes: TagChanges, add: Boolean, replaced: Set<String>): ByteArray {
        val meta = meta(payload)
        if (handler(meta).let { it != null && it != "mdir" }) throw UnsupportedFile("metadata of another kind")
        var ilstSeen = false
        val children = meta.children.children().map { child ->
            if (child.type != "ilst" || ilstSeen) return@map meta.children.slice(child)
            ilstSeen = true
            val ilst = meta.children.payload(child)
            val kept = ilst.children().filter { it.type !in replaced }.map { ilst.slice(it) }
            box("ilst", concat(if (add) kept + newItems(changes, ilst) else kept))
        }.toMutableList()
        if (!ilstSeen && add) children += box("ilst", concat(newItems(changes, null)))
        return concat(listOf(meta.prefix) + children)
    }

    private fun editMoov(moov: ByteArray, changes: TagChanges): ByteArray {
        val children = moov.children()
        val udtas = children.filter { it.type == "udta" }
        val target = udtas.firstOrNull { moov.hasIlst(it) } ?: udtas.firstOrNull()
        val out = children.map { child ->
            if (child.type != "udta") moov.slice(child)
            else editUdta(moov.payload(child), changes, add = child.start == target?.start)
        }.toMutableList()
        if (target == null) {
            val items = newItems(changes, null)
            if (items.isNotEmpty()) {
                out += box("udta", box("meta", concat(listOf(ByteArray(4), hdlr(), box("ilst", concat(items))))))
            }
        }
        return concat(out)
    }

    // ── Positions that move with moov ───────────────────────────────────────

    private val TABLE_PARENTS = setOf("trak", "mdia", "minf", "stbl")

    /** Moves every chunk offset at or past [from] in `moov`'s children (a byte array edited in place) by [delta]. */
    private fun moveChunks(array: ByteArray, start: Long, end: Long, from: Long, delta: Long) {
        for (child in boxes(ArrayBytes(array), start, end)) {
            val width = when (child.type) {
                "stco" -> 4
                "co64" -> 8
                "saio" -> throw UnsupportedFile("auxiliary offsets")
                else -> {
                    if (child.type in TABLE_PARENTS) moveChunks(array, child.content, child.end, from, delta)
                    continue
                }
            }
            var at = child.content.toInt() + 8
            val count = array.beLong(child.content.toInt() + 4, 4)
            if (count < 0 || at + count * width > child.end) throw UnsupportedFile("broken offset table")
            repeat(count.toInt()) {
                val offset = array.beLong(at, width)
                if (offset >= from) {
                    val moved = offset + delta
                    if (width == 4 && moved > 0xFFFFFFFFL) throw UnsupportedFile("offsets no longer fit")
                    (if (width == 4) be32(moved) else be64(moved)).copyInto(array, at)
                }
                at += width
            }
        }
    }

    /** The splices that move the absolute offsets recorded in fragments and in the random-access index. */
    private fun moveFragments(bytes: Bytes, top: List<Box>, from: Long, delta: Long): List<Splice> {
        val out = ArrayList<Splice>()
        for (box in top) {
            if (box.start < from) continue
            if (box.type == "moof") {
                for (traf in boxes(bytes, box.content, box.end).filter { it.type == "traf" }) {
                    for (tfhd in boxes(bytes, traf.content, traf.end).filter { it.type == "tfhd" }) {
                        if (bytes.read(tfhd.content, 4).beLong(0, 4) and 1L == 0L) continue
                        val at = tfhd.content + 8
                        val offset = bytes.read(at, 8).beLong(0, 8)
                        if (offset >= from) out += Splice(at, at + 8, be64(offset + delta))
                    }
                }
            } else if (box.type == "mfra") {
                for (tfra in boxes(bytes, box.content, box.end).filter { it.type == "tfra" }) {
                    out += moveTfra(bytes, tfra, from, delta)
                }
            }
        }
        return out
    }

    private fun moveTfra(bytes: Bytes, tfra: Box, from: Long, delta: Long): List<Splice> {
        if (tfra.size > MAX_MOOV) throw UnsupportedFile("index too large")
        val payload = bytes.read(tfra.content, (tfra.end - tfra.content).toInt())
        if (payload.size < 16) throw UnsupportedFile("broken index")
        val width = if (payload.u(0) == 1) 8 else 4
        val lengths = payload.beLong(8, 4).toInt()
        val tail = ((lengths shr 4) and 3) + ((lengths shr 2) and 3) + (lengths and 3) + 3
        val count = payload.beLong(12, 4)
        if (16 + count * (2 * width + tail) > payload.size) throw UnsupportedFile("broken index")
        val out = ArrayList<Splice>()
        var at = 16
        repeat(count.toInt()) {
            val offset = payload.beLong(at + width, width)
            if (offset >= from) {
                val moved = offset + delta
                if (width == 4 && moved > 0xFFFFFFFFL) throw UnsupportedFile("offsets no longer fit")
                val where = tfra.content + at + width
                out += Splice(where, where + width, if (width == 4) be32(moved) else be64(moved))
            }
            at += 2 * width + tail
        }
        return out
    }

    // ── The plan ────────────────────────────────────────────────────────────

    private class File(val top: List<Box>, val moov: Box, val moovPayload: ByteArray)

    private fun parse(bytes: Bytes): File {
        val top = boxes(bytes, 0, bytes.length)
        if (top.firstOrNull()?.type != "ftyp") throw UnsupportedFile("not an MP4")
        val moov = top.singleOrNull { it.type == "moov" } ?: throw UnsupportedFile("no single moov")
        if (moov.size > MAX_MOOV) throw UnsupportedFile("moov too large")
        return File(top, moov, bytes.read(moov.content, (moov.end - moov.content).toInt()))
    }

    fun plan(bytes: Bytes, changes: TagChanges): EditPlan {
        val file = parse(bytes)
        if (changes.isEmpty) return EditPlan(emptyList(), audioInPlace = true)
        val moov = file.moov
        var newMoov = box("moov", editMoov(file.moovPayload, changes))
        val delta = newMoov.size - moov.size
        val next = file.top.getOrNull(file.top.indexOf(moov) + 1)
        val spare = next?.takeIf { it.type == "free" || it.type == "skip" }

        if (delta == 0L) return EditPlan(listOf(Splice(moov.start, moov.end, newMoov)), audioInPlace = true)
        // A free box right after moov takes up the difference, so nothing else moves.
        if (spare != null) {
            val left = spare.size - delta
            if (left == 0L || left >= 8) {
                val bytesAfter = if (left == 0L) newMoov else concat(listOf(newMoov, free(left)))
                return EditPlan(listOf(Splice(moov.start, spare.end, bytesAfter)), audioInPlace = true)
            }
        }
        if (delta <= -8) {
            return EditPlan(listOf(Splice(moov.start, moov.end, concat(listOf(newMoov, free(-delta))))), audioInPlace = true)
        }

        val moves = file.top.any { it.start >= moov.end && it.type in setOf("mdat", "moof", "mfra") }
        if (!moves) return EditPlan(listOf(Splice(moov.start, moov.end, newMoov)), audioInPlace = true)
        if (file.top.any { it.type == "meta" || (it.type == "sidx" && it.start < moov.start) }) {
            throw UnsupportedFile("positions this cannot move")
        }
        newMoov = newMoov.copyOf()
        moveChunks(newMoov, 8, newMoov.size.toLong(), moov.end, delta)
        val splices = listOf(Splice(moov.start, moov.end, newMoov)) + moveFragments(bytes, file.top, moov.end, delta)
        return EditPlan(splices, audioInPlace = false)
    }

    fun read(bytes: Bytes): ReadTags {
        val moov = parse(bytes).moovPayload
        val udta = moov.children().filter { it.type == "udta" }.firstOrNull { moov.hasIlst(it) } ?: return ReadTags()
        val udtaPayload = moov.payload(udta)
        val metaBox = udtaPayload.children().first { it.type == "meta" }
        val children = meta(udtaPayload.payload(metaBox)).children
        val ilst = children.payload(children.children().first { it.type == "ilst" })
        val items = ilst.children()
        fun value(type: String) = items.firstOrNull { it.type == type }?.let { itemValue(ilst, it) }
        fun text(type: String) = value(type)?.toString(Charsets.UTF_8)
        fun position(type: String) = value(type)?.takeIf { it.size >= 4 }?.beLong(2, 2)?.toInt()?.takeIf { it > 0 }
        return ReadTags(
            title = text(NAM),
            artist = text(ART),
            album = text(ALB),
            albumArtist = text("aART"),
            genre = text(GEN),
            year = leadingNumber(text(DAY)),
            track = position("trkn"),
            disc = position("disk"),
            cover = value("covr"),
        )
    }
}
