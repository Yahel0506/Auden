package dev.auden.connect.link

import com.music.bitchord.data.connect.ConnectLimits
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put

/** When something was said, by the server's clock, and by whom: the later one stands, and the greater id on a tie. */
internal data class Stamp(val t: Long, val d: String) : Comparable<Stamp> {
    override fun compareTo(other: Stamp): Int = if (t != other.t) t.compareTo(other.t) else d.compareTo(other.d)

    /** What device [by] says now, after this. */
    fun next(now: Long, by: String) = Stamp(maxOf(now, t + 1), by)
}

/** A device of the network, or one that was: being in it and being called something are told apart, each with its own time. */
internal data class Member(
    val id: String,
    val platform: String,
    val inside: Boolean,
    val at: Stamp,
    /** Its public key; null for a version of Auden that has none. */
    val pub: String?,
    val name: String,
    val named: Stamp,
)

/** The room where the network plays. */
internal data class NetRoom(val id: String, val at: Stamp)

/**
 * The devices that are one network, as every one of them keeps it (red-de-dispositivos.md, section 3): nobody has the
 * last word, so two copies are merged piece by piece and end up the same whatever the order.
 */
internal data class Network(val room: NetRoom?, val members: Map<String, Member>) {

    val inside: List<Member> get() = members.values.filter { it.inside }

    operator fun get(id: String): Member? = members[id]

    /** Whether someone went after the room was made, and so knows it. */
    val needsRoom: Boolean get() = room == null || members.values.any { !it.inside && it.at.t > room.at.t }

    fun merge(other: Network): Network {
        val all = LinkedHashMap(members)
        for (theirs in other.members.values) {
            val mine = all[theirs.id]
            all[theirs.id] = if (mine == null) theirs else {
                val being = if (theirs.at > mine.at) theirs else mine
                val called = if (theirs.named > mine.named) theirs else mine
                being.copy(name = called.name, named = called.named)
            }
        }
        return Network(listOfNotNull(room, other.room).maxByOrNull { it.at }, trimmed(all))
    }

    fun with(member: Member): Network = copy(members = trimmed(members + (member.id to member)))

    fun renamed(id: String, name: String, now: Long, by: String): Network {
        val member = members[id] ?: return this
        return with(member.copy(name = name, named = member.named.next(now, by)))
    }

    /** Puts [id] out. Whoever goes knows the room, so [room] is to follow it. */
    fun without(id: String, now: Long, by: String): Network {
        val member = members[id] ?: return this
        return with(member.copy(inside = false, at = member.at.next(now, by)))
    }

    /** Moves to a [room] of [by]'s, later than whatever went before. */
    fun movedTo(roomId: String, now: Long, by: String): Network {
        val since = members.values.filterNot { it.inside }.maxOfOrNull { it.at.t } ?: 0L
        return copy(room = NetRoom(roomId, Stamp(maxOf(now, since, (room?.at?.t ?: 0L) + 1), by)))
    }

    fun write(into: JsonObjectBuilder) = with(into) {
        put("v", VERSION)
        this@Network.room?.let { put("room", buildJsonObject { put("id", it.id); put("t", it.at.t); put("d", it.at.d) }) }
        put(
            "dev",
            JsonArray(
                members.values.map { m ->
                    buildJsonObject {
                        put("id", m.id)
                        put("plat", m.platform)
                        put("in", m.inside)
                        put("t", m.at.t)
                        put("d", m.at.d)
                        m.pub?.let { put("pub", it) }
                        put("name", m.name)
                        put("nt", m.named.t)
                        put("nd", m.named.d)
                    }
                },
            ),
        )
    }

    fun toJson(): JsonObject = buildJsonObject { write(this) }

    companion object {
        const val VERSION = 1

        /** The most devices a room of the server takes, and so a network. */
        const val MAX_DEVICES = 8
        private const val MAX_GONE = 64

        val EMPTY = Network(null, emptyMap())

        /** What [json] says that can be read; a piece that can't is as if it were not there. */
        fun read(json: JsonObject): Network {
            val room = (json["room"] as? JsonObject)?.let { r ->
                NetRoom(r.text("id")?.takeIf { isHex(it, 32) } ?: return@let null, r.stamp("t", "d") ?: return@let null)
            }
            val members = (json["dev"] as? JsonArray).orEmpty().mapNotNull(::member).associateBy { it.id }
            return Network(room, trimmed(members))
        }

        private fun member(json: JsonElement): Member? {
            val m = json as? JsonObject ?: return null
            return Member(
                id = m.text("id")?.takeIf { it.isNotEmpty() && it.length <= ConnectLimits.MAX_VIDEO_ID } ?: return null,
                platform = m.text("plat")?.take(16).orEmpty(),
                inside = (m["in"] as? JsonPrimitive)?.takeIf { !it.isString }?.booleanOrNull ?: return null,
                at = m.stamp("t", "d") ?: return null,
                pub = m.text("pub")?.takeIf { isHex(it, 130) && it.startsWith("04") },
                name = cleanName(m.text("name")) ?: return null,
                named = m.stamp("nt", "nd") ?: return null,
            )
        }

        /** In the order of their ids, so that two copies of one network are equal, and only the last to go remembered. */
        private fun trimmed(members: Map<String, Member>): Map<String, Member> {
            val gone = members.values.filterNot { it.inside }
            val forgotten = if (gone.size <= MAX_GONE) emptySet() else {
                gone.sortedWith(compareByDescending<Member> { it.at }.thenBy { it.id }).drop(MAX_GONE).mapTo(HashSet()) { it.id }
            }
            return members.values.filter { it.id !in forgotten }.sortedBy { it.id }.associateByTo(LinkedHashMap()) { it.id }
        }

        fun cleanName(name: String?): String? = name?.trim()?.take(ConnectLimits.MAX_DEVICE_NAME)?.trim()?.takeIf { it.isNotEmpty() }

        fun isHex(text: String, digits: Int): Boolean = text.length == digits && text.all { it in '0'..'9' || it in 'a'..'f' }

        private fun JsonObject.text(key: String): String? = (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content

        private fun JsonObject.stamp(t: String, d: String): Stamp? {
            val at = (this[t] as? JsonPrimitive)?.takeIf { !it.isString }?.longOrNull?.takeIf { it >= 0 } ?: return null
            return Stamp(at, text(d)?.takeIf { it.length <= ConnectLimits.MAX_VIDEO_ID } ?: return null)
        }
    }
}
