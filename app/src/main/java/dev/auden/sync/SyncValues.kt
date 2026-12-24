package dev.auden.sync

import com.music.bitchord.data.stats.DayStats
import com.music.bitchord.data.stats.NameEntry
import com.music.bitchord.data.stats.StoredBucket
import com.music.bitchord.data.stats.TrackEntry
import dev.auden.library.LibraryKind
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import java.time.YearMonth
import kotlin.math.roundToLong

/**
 * The values records carry: built from the library in a fixed field order (so the same thing always hashes the same),
 * and read back only after their shape is checked, since they come from another device.
 */

private val YOUTUBE_ID = Regex("^[A-Za-z0-9_-]{11}$")
private val MONTH = Regex("^\\d{4}-\\d{2}$")

/** Every field, defaults included: a month always has its `tracks`, `artists`, `albums`, `hours` and `days`. */
private val bucketJson = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
}

/** A picture both devices can show: not a file of this phone. */
internal fun webArt(art: String?): String? = art?.takeIf { it.startsWith("https:") || it.startsWith("http:") }

/** The notion Connect has of a song another device can load from YouTube. */
internal fun isYouTubeId(videoId: String): Boolean = YOUTUBE_ID.matches(videoId)

internal fun isMonth(month: String): Boolean =
    MONTH.matches(month) && runCatching { YearMonth.parse(month) }.isSuccess

/** "3:45" or "1:02:03" in ms; null for anything else. */
internal fun durationMsOf(text: String?): Long? {
    val parts = text?.trim()?.split(':') ?: return null
    if (parts.size !in 2..3) return null
    var seconds = 0L
    for (part in parts) seconds = seconds * 60 + (part.trim().toIntOrNull()?.takeIf { it >= 0 } ?: return null)
    return (seconds * 1000).takeIf { it > 0 }
}

internal fun durationTextOf(ms: Long?): String? {
    val total = (ms ?: return null) / 1000
    if (total <= 0) return null
    val hours = total / 3600
    val minutes = total % 3600 / 60
    val seconds = (total % 60).toString().padStart(2, '0')
    return if (hours > 0) "$hours:${minutes.toString().padStart(2, '0')}:$seconds" else "$minutes:$seconds"
}

private fun JsonObject.text(key: String): String? =
    (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content?.takeIf { it.isNotEmpty() }

/** A string that may be empty, as a title can be; null when the field is not a string. */
private fun JsonObject.string(key: String): String? = (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content

private fun JsonObject.number(key: String): Long? {
    val p = (this[key] as? JsonPrimitive)?.takeIf { !it.isString } ?: return null
    return p.longOrNull ?: p.doubleOrNull?.takeIf { it.isFinite() }?.roundToLong()
}

private fun JsonObject.flag(key: String): Boolean = (this[key] as? JsonPrimitive)?.takeIf { !it.isString }?.booleanOrNull == true

internal fun JsonElement?.strings(): List<String> =
    (this as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.takeIf { p -> p.isString }?.content }.orEmpty()

internal fun listValue(list: ListValue): JsonObject = buildJsonObject {
    put("title", list.title)
    put("createdAt", list.createdAt)
    put("sourceId", list.sourceId)
    put("kind", list.kind)
}

internal fun readList(value: JsonElement): ListValue? {
    val v = value as? JsonObject ?: return null
    val title = v.string("title") ?: return null
    val sourceId = v.text("sourceId")
    val kind = v.text("kind")?.takeIf { it == LibraryKind.ALBUM || it == LibraryKind.PLAYLIST } ?: LibraryKind.of(sourceId)
    return ListValue(title, v.number("createdAt") ?: 0L, sourceId, kind)
}

/** What can be told of a list, each a record `<list>\n<field>`. One with no record is as a new list has it. */
internal object ListField {
    const val TITLE = "title"
    const val PINNED = "pinned"
    const val COVER = "cover"
    const val NOTE = "note"
    const val ORDER = "order"
}

/**
 * The detail [field] of a list as received: a [String], `true`, or a list of keys. A field this app does not know is
 * kept as it came, to be handed on. Null when it is not what its field holds.
 */
internal fun readDetail(field: String, value: JsonElement): Any? {
    val text = (value as? JsonPrimitive)?.takeIf { it.isString }?.content
    return when (field) {
        ListField.TITLE -> text
        ListField.PINNED -> true.takeIf { value is JsonPrimitive && !value.isString && value.booleanOrNull == true }
        ListField.COVER -> webArt(text)
        ListField.NOTE -> text?.trim()?.takeIf { it.isNotEmpty() }
        ListField.ORDER -> (value as? JsonArray)?.strings()
        else -> value
    }
}

internal fun itemValue(song: SongData, addedAt: Long): JsonObject = buildJsonObject {
    put(
        "song",
        buildJsonObject {
            put("videoId", song.videoId)
            put("spotifyId", song.spotifyId)
            put("isrc", song.isrc)
            put("title", song.title)
            put("artist", song.artist)
            put("artistId", song.artistId)
            put("album", song.album)
            put("albumId", song.albumId)
            put("thumbnailUrl", webArt(song.thumbnailUrl))
            put("durationMs", song.durationMs)
            put("isVideo", song.isVideo)
        },
    )
    put("addedAt", addedAt)
}

internal fun readItem(value: JsonElement): Pair<SongData, Long>? {
    val v = value as? JsonObject ?: return null
    val s = v["song"] as? JsonObject ?: return null
    val song = SongData(
        videoId = s.text("videoId"),
        spotifyId = s.text("spotifyId"),
        isrc = s.text("isrc"),
        title = s.string("title") ?: return null,
        artist = s.string("artist") ?: return null,
        artistId = s.text("artistId"),
        album = s.text("album"),
        albumId = s.text("albumId"),
        thumbnailUrl = webArt(s.text("thumbnailUrl")),
        durationMs = s.number("durationMs"),
        isVideo = s.flag("isVideo"),
    )
    return song to (v.number("addedAt") ?: 0L)
}

internal fun artistValue(a: LibraryArtist): JsonObject = buildJsonObject {
    put("name", a.name)
    put("thumb", webArt(a.thumb))
    put("originService", a.originService)
    put("originId", a.originId)
    put("addedAt", a.addedAt)
}

internal fun readArtist(id: String, value: JsonElement): LibraryArtist? {
    val v = value as? JsonObject ?: return null
    return LibraryArtist(
        id = id,
        name = v.string("name") ?: return null,
        thumb = webArt(v.text("thumb")),
        originService = v.text("originService"),
        originId = v.text("originId"),
        addedAt = v.number("addedAt") ?: 0L,
    )
}

/** Fractions rounded: another writer of the format may not keep milliseconds whole. */
private fun whole(e: JsonElement): JsonElement = when (e) {
    is JsonObject -> JsonObject(e.mapValues { whole(it.value) })
    is JsonArray -> JsonArray(e.map(::whole))
    is JsonPrimitive ->
        if (e is JsonNull || e.isString || e.longOrNull != null) e
        else e.doubleOrNull?.takeIf { it.isFinite() }?.let { JsonPrimitive(it.roundToLong()) } ?: e
}

/** A received month; null when it is not one, or not the month [month]. */
internal fun readBucket(month: String, value: JsonElement): StoredBucket? {
    val v = value as? JsonObject ?: return null
    if (v.string("month") != month) return null
    if (v["tracks"] !is JsonArray || v["artists"] !is JsonArray || v["albums"] !is JsonArray) return null
    if (v["hours"] !is JsonArray || v["days"] !is JsonObject) return null
    return runCatching { bucketJson.decodeFromJsonElement(StoredBucket.serializer(), whole(v)) }.getOrNull()
}

internal fun isSilent(b: StoredBucket): Boolean = b.tracks.isEmpty() && b.artists.isEmpty() && b.hours.all { it < 1 }

private fun sortedDays(days: Map<String, DayStats>): MutableMap<String, DayStats> = LinkedHashMap<String, DayStats>().also { out ->
    days.keys.sorted().forEach { out[it] = days.getValue(it) }
}

/** A month of this phone as it is sent: no file pictures, and always in the same order. */
internal fun portableShare(b: StoredBucket): JsonObject {
    fun names(list: List<NameEntry>) = list
        .map { it.copy(art = webArt(it.art), days = sortedDays(it.days)) }
        .sortedBy { "${it.name}\n${it.sub.orEmpty()}\n${it.id.orEmpty()}" }
    val portable = b.copy(
        tracks = b.tracks.map { t: TrackEntry -> t.copy(art = webArt(t.art), days = sortedDays(t.days)) }.sortedBy { it.id },
        artists = names(b.artists),
        albums = names(b.albums),
        hours = List(24) { b.hours.getOrElse(it) { 0L } },
        days = LinkedHashMap<Int, Long>().also { out -> b.days.keys.sorted().forEach { out[it] = b.days.getValue(it) } },
        trackDays = b.trackDays?.let(::sortedDays),
        artistDays = b.artistDays?.let(::sortedDays),
        albumDays = b.albumDays?.let(::sortedDays),
    )
    return bucketJson.encodeToJsonElement(portable) as JsonObject
}
