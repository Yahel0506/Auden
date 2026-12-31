package com.music.bitchord.data.connect

import com.music.bitchord.data.settings.MixChoice
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import kotlin.math.abs

/*
 * What the playing device tells the others beside its `state`: the exact clock, where the music comes from, AutoPlay
 * and which section each row belongs to (docs/AUDEN_CONNECT.md, "Side messages").
 *
 * It travels in the protocol's `data` frame, which the server passes on unread: a `state` cannot carry it (the server
 * rebuilds that one field by field, and drops a position close to the one it expects). A device that does not know
 * these messages ignores them.
 */

/** Where a queue was started from; [type] is one of [Types], shared with the computer. */
data class ConnectSource(
    val title: String,
    val type: String = Types.OTHER,
    val id: String? = null,
    /** For a list of the library that is a copy of another: that one's id, as the library keeps it. */
    val src: String? = null,
) {
    object Types {
        const val ALBUM = "album"
        const val PLAYLIST = "playlist"
        const val ARTIST = "artist"
        const val LIBRARY = "library"
        const val SEARCH = "search"
        const val HOME = "home"
        const val EXPLORE = "explore"
        const val HISTORY = "history"
        const val REPLAY = "replay"
        const val RADIO = "radio"
        const val LINK = "link"
        const val QUEUE = "queue"
        /** An Auden DJ session; [ConnectSource.id] is [DJ] too. No page: there is nothing to open. */
        const val DJ = "dj"
        const val OTHER = "other"
    }
}

/** AutoPlay on the playing device: on or off, the kinds of songs it offers (by id) and the chosen one. */
data class ConnectAuto(
    val on: Boolean,
    val chips: List<String> = emptyList(),
    val chip: String? = null,
    val loading: Boolean = false,
)

/** The playing device's Auden DJ session: [talking] while its voice is on, [line] what it is saying. */
data class ConnectDj(val on: Boolean, val talking: Boolean = false, val line: String? = null)

/**
 * The AutoMix settings, one state on every linked device: on or off, the transition (a [MixChoice] name) and the plain
 * crossfade in seconds. In a `now` it is the playing device's; in a `mix` message only what a remote changed is set.
 */
data class ConnectMix(val on: Boolean? = null, val transition: String? = null, val crossfade: Int? = null) {
    val isEmpty: Boolean get() = on == null && transition == null && crossfade == null

    /** This with what [change] sets. */
    fun merged(change: ConnectMix) =
        ConnectMix(change.on ?: on, change.transition ?: transition, change.crossfade ?: crossfade)

    companion object {
        const val MAX_CROSSFADE = 12
    }
}

/** The playing device's `now`. [positionMs] was true at the server time [atServerMs]. */
data class ConnectNow(
    val song: String,
    val positionMs: Long,
    val atServerMs: Long,
    /** The sound is really going on: false while paused and while loading. */
    val moving: Boolean,
    val lengthMs: Long? = null,
    val source: ConnectSource? = null,
    val auto: ConnectAuto? = null,
    /** One letter per row of the state's queue; see [TIER_CONTEXT], [TIER_USER] and [TIER_AUTO]. */
    val tiers: String = "",
    val dj: ConnectDj? = null,
    val mix: ConnectMix? = null,
) {
    /** Where the song is at the server time [serverNowMs]. */
    fun headMs(serverNowMs: Long): Long {
        val at = positionMs + if (moving) maxOf(0L, serverNowMs - atServerMs) else 0L
        return if (lengthMs != null && lengthMs > 0) minOf(at, lengthMs) else at
    }

    /** Whether [told], extrapolated, already says all of this within [driftMs]. */
    fun saysNoMoreThan(told: ConnectNow, driftMs: Long): Boolean =
        song == told.song && moving == told.moving && lengthMs == told.lengthMs && source == told.source &&
            auto == told.auto && tiers == told.tiers && dj == told.dj && mix == told.mix && abs(positionMs - told.headMs(atServerMs)) <= driftMs

    companion object {
        const val TIER_CONTEXT = 'c'
        const val TIER_USER = 'u'
        const val TIER_AUTO = 'a'
    }
}

/** What one device says to another in the playback room, in a `data` frame. */
sealed interface SideMessage {
    data class Now(val now: ConnectNow) : SideMessage

    /** A remote turns AutoPlay on or off. */
    data class AutoSwitch(val on: Boolean) : SideMessage

    /** A remote chooses a kind of songs, or none (the plain radio). */
    data class AutoChip(val chip: String?) : SideMessage

    /** A remote changes AutoMix: only what it changed is set. */
    data class Mix(val change: ConnectMix) : SideMessage

    /** Where the queue of the `load` command that follows comes from; it starts with [song]. */
    data class LoadSource(val song: String, val source: ConnectSource) : SideMessage

    /** A remote asks the playing device for its [Now]. */
    data object AskNow : SideMessage
}

/** Side messages as text and back. A wrong or unknown field is as if it were not there, and an unknown message is null. */
object SideCodec {
    private const val MAX_CHIPS = 32
    private const val MAX_ID = 128

    fun encode(message: SideMessage): String = when (message) {
        is SideMessage.Now -> buildJsonObject {
            val n = message.now
            put("k", "now")
            put("v", 1)
            put("song", n.song)
            put("pos", n.positionMs)
            put("at", n.atServerMs)
            put("moving", n.moving)
            n.lengthMs?.let { put("len", it) }
            n.source?.let { put("source", it.json()) }
            n.auto?.let { auto ->
                put(
                    "auto",
                    buildJsonObject {
                        put("on", auto.on)
                        put("chips", JsonArray(auto.chips.map(::JsonPrimitive)))
                        put("chip", auto.chip?.let(::JsonPrimitive) ?: JsonNull)
                        put("loading", auto.loading)
                    },
                )
            }
            put("tiers", n.tiers)
            n.dj?.let { dj ->
                put(
                    "dj",
                    buildJsonObject {
                        put("on", dj.on)
                        put("talking", dj.talking)
                        dj.line?.let { put("line", it.take(ConnectLimits.MAX_TEXT)) }
                    },
                )
            }
            n.mix?.let { put("mix", it.json()) }
        }
        is SideMessage.Mix -> buildJsonObject {
            put("k", "mix")
            message.change.json().forEach { (key, value) -> put(key, value) }
        }
        is SideMessage.AutoSwitch -> buildJsonObject { put("k", "auto"); put("on", message.on) }
        is SideMessage.AutoChip -> buildJsonObject {
            put("k", "auto")
            put("chip", message.chip?.let(::JsonPrimitive) ?: JsonNull)
        }
        is SideMessage.LoadSource -> buildJsonObject {
            put("k", "load")
            put("song", message.song)
            put("source", message.source.json())
        }
        SideMessage.AskNow -> buildJsonObject { put("k", "now?") }
    }.toString()

    fun parse(text: String): SideMessage? {
        val o = runCatching { ConnectCodec.json.parseToJsonElement(text) }.getOrNull() as? JsonObject ?: return null
        return when (o.text("k")) {
            "now" -> {
                val song = o.text("song")?.takeIf { it.isNotEmpty() && it.length <= ConnectLimits.MAX_VIDEO_ID } ?: return null
                val position = o.long("pos") ?: return null
                val at = o.long("at") ?: return null
                SideMessage.Now(
                    ConnectNow(
                        song = song,
                        positionMs = position.coerceAtLeast(0L),
                        atServerMs = at,
                        moving = o.flag("moving") ?: return null,
                        lengthMs = o.long("len")?.takeIf { it > 0 },
                        source = source(o["source"]),
                        auto = (o["auto"] as? JsonObject)?.let { a ->
                            a.flag("on")?.let { on ->
                                ConnectAuto(
                                    on = on,
                                    chips = (a["chips"] as? JsonArray).orEmpty().mapNotNull { it.string() }
                                        .filter { it.isNotEmpty() && it.length <= MAX_ID }.distinct().take(MAX_CHIPS),
                                    chip = a.text("chip")?.takeIf { it.isNotEmpty() && it.length <= MAX_ID },
                                    loading = a.flag("loading") ?: false,
                                )
                            }
                        },
                        tiers = o.text("tiers").orEmpty().take(ConnectLimits.MAX_QUEUE),
                        dj = (o["dj"] as? JsonObject)?.let { d ->
                            d.flag("on")?.let { on ->
                                ConnectDj(on, d.flag("talking") ?: false, d.text("line")?.take(ConnectLimits.MAX_TEXT)?.takeIf { it.isNotEmpty() })
                            }
                        },
                        mix = (o["mix"] as? JsonObject)?.let(::mix)?.takeIf { it.on != null },
                    ),
                )
            }

            "auto" -> {
                val on = o.flag("on")
                val chip = o["chip"]
                when {
                    on != null -> SideMessage.AutoSwitch(on)
                    chip is JsonNull -> SideMessage.AutoChip(null)
                    else -> chip.string()?.takeIf { it.isNotEmpty() && it.length <= MAX_ID }?.let(SideMessage::AutoChip)
                }
            }

            "mix" -> mix(o).takeUnless { it.isEmpty }?.let(SideMessage::Mix)

            "load" -> {
                val song = o.text("song") ?: return null
                source(o["source"])?.let { SideMessage.LoadSource(song, it) }
            }

            "now?" -> SideMessage.AskNow
            else -> null
        }
    }

    /** A transition this version does not know is AUTO; a value of the wrong kind is as if it were not there. */
    private fun mix(o: JsonObject) = ConnectMix(
        on = o.flag("on"),
        transition = o.text("transition")?.let { name -> MixChoice.entries.firstOrNull { it.name == name } ?: MixChoice.AUTO }?.name,
        crossfade = o.long("crossfade")?.coerceIn(0L, ConnectMix.MAX_CROSSFADE.toLong())?.toInt(),
    )

    private fun ConnectMix.json(): JsonObject = buildJsonObject {
        on?.let { put("on", it) }
        transition?.let { put("transition", it) }
        crossfade?.let { put("crossfade", it) }
    }

    private fun ConnectSource.json(): JsonObject = buildJsonObject {
        put("title", title.take(ConnectLimits.MAX_TEXT))
        put("type", type)
        id?.takeIf { it.length <= ConnectLimits.MAX_TEXT }?.let { put("id", it) }
        src?.takeIf { it.length <= ConnectLimits.MAX_TEXT }?.let { put("src", it) }
    }

    private fun source(raw: JsonElement?): ConnectSource? {
        val o = raw as? JsonObject ?: return null
        val title = o.text("title")?.trim()?.take(ConnectLimits.MAX_TEXT)?.takeIf { it.isNotEmpty() } ?: return null
        return ConnectSource(
            title,
            o.text("type") ?: ConnectSource.Types.OTHER,
            o.text("id")?.takeIf { it.isNotEmpty() && it.length <= ConnectLimits.MAX_TEXT },
            o.text("src")?.takeIf { it.isNotEmpty() && it.length <= ConnectLimits.MAX_TEXT },
        )
    }

    private fun JsonElement?.string(): String? = (this as? JsonPrimitive)?.takeIf { it.isString }?.content
    private fun JsonObject.text(key: String): String? = this[key].string()
    private fun JsonObject.long(key: String): Long? = (this[key] as? JsonPrimitive)?.takeIf { !it.isString }
        ?.let { it.longOrNull ?: it.content.toDoubleOrNull()?.takeIf(Double::isFinite)?.toLong() }
    private fun JsonObject.flag(key: String): Boolean? = (this[key] as? JsonPrimitive)?.takeIf { !it.isString }?.booleanOrNull
}

/**
 * [this] as a remote's own [command] leaves it, given the session [after] it: the clock starts again where the command
 * put the song, and the rows it added, moved or took out keep their sections.
 */
internal fun ConnectNow.afterCommand(command: Command, before: PlaybackState, after: PlaybackState, serverNowMs: Long): ConnectNow {
    val song = after.current?.videoId ?: return this
    val clocked = if (command.reanchors()) {
        val same = song == this.song
        // Play and pause leave the DJ saying what it was saying; anything that moves the playhead cuts it off.
        val cut = command.action != CommandAction.PLAY && command.action != CommandAction.PAUSE &&
            command.action != CommandAction.TOGGLE
        val talking = dj?.talking == true && !cut
        copy(
            song = song,
            positionMs = after.positionMs,
            atServerMs = serverNowMs,
            moving = after.isPlaying && !talking,
            lengthMs = lengthMs.takeIf { same },
            dj = dj?.copy(talking = talking, line = dj.line.takeIf { talking }),
        )
    } else {
        this
    }
    if (tiers.length != before.queue.size) return clocked
    val rows = StringBuilder(tiers)
    val at = command.index
    when (command.action) {
        CommandAction.PLAY_NEXT, CommandAction.ADD_TO_QUEUE -> {
            val where = if (command.action == CommandAction.PLAY_NEXT) (before.index + 1).coerceIn(0, rows.length) else rows.length
            rows.insert(where, ConnectNow.TIER_USER.toString().repeat(command.tracks.orEmpty().size))
        }
        CommandAction.REMOVE -> if (at != null && at in rows.indices) rows.deleteCharAt(at)
        CommandAction.MOVE -> {
            val to = command.to
            if (at != null && to != null && at in rows.indices && to in rows.indices) {
                val row = rows[at]
                rows.deleteCharAt(at)
                rows.insert(to, row)
            }
        }
        CommandAction.CLEAR_UPCOMING -> rows.setLength(minOf(rows.length, before.index + 1))
        CommandAction.LOAD -> {
            rows.setLength(0)
            rows.append(ConnectNow.TIER_CONTEXT.toString().repeat(after.queue.size))
        }
        else -> Unit
    }
    return clocked.copy(tiers = if (rows.length == after.queue.size) rows.toString() else "")
}
