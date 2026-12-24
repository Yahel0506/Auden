package dev.auden.connect.link

import android.content.Context
import android.content.SharedPreferences
import com.music.bitchord.auth.EncryptedPrefs
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/** One computer this phone is linked to. Whoever has [secret] is that computer to the phone. */
internal data class StoredLink(val secret: String, val id: String, val name: String) {
    override fun toString(): String = "StoredLink(...)"
}

/** Where [LinkStore] writes: a null value removes the key. */
internal interface LinkStorage {
    fun get(key: String): String?
    fun put(values: Map<String, String?>)
}

/**
 * The links, the playback room and the sync switch. In a file of its own, encrypted and left out of every
 * backup (the xml rules and Auden's own export): a restored secret would make two phones one.
 */
internal class LinkStore(private val storage: LinkStorage) {

    var links: List<StoredLink> = read()
        set(value) {
            field = value
            storage.put(mapOf(KEY_LINKS to encode(value)))
        }

    /** "Sincronizar biblioteca", on unless turned off. */
    var sync: Boolean = storage.get(KEY_SYNC) != "false"
        set(value) {
            field = value
            storage.put(mapOf(KEY_SYNC to value.toString()))
        }

    /** The server's clock minus ours, as last heard: what is changed offline is dated by the server's clock too. */
    var serverOffset: Long = storage.get(KEY_OFFSET)?.toLongOrNull() ?: 0L
        set(value) {
            if (field == value) return
            field = value
            storage.put(mapOf(KEY_OFFSET to value.toString()))
        }

    private var made: String? = storage.get(KEY_ROOM)?.takeIf { it.length == 32 }

    /** The phone's one playback room, made the first time it is asked for. */
    val room: String get() = made ?: newRoom()

    /** A room nobody who has left knows. */
    fun newRoom(): String = LinkCrypto.randomHex(16).also {
        made = it
        storage.put(mapOf(KEY_ROOM to it))
    }

    private fun read(): List<StoredLink> = runCatching {
        (Json.parseToJsonElement(storage.get(KEY_LINKS) ?: "[]") as JsonArray).mapNotNull { entry ->
            val fields = entry as? JsonObject ?: return@mapNotNull null
            fun text(key: String) = (fields[key] as? JsonPrimitive)?.contentOrNull
            StoredLink(text("secret") ?: return@mapNotNull null, text("id") ?: return@mapNotNull null, text("name").orEmpty())
        }
    }.getOrDefault(emptyList())

    private fun encode(links: List<StoredLink>): String = JsonArray(
        links.map { JsonObject(mapOf("secret" to JsonPrimitive(it.secret), "id" to JsonPrimitive(it.id), "name" to JsonPrimitive(it.name))) },
    ).toString()

    companion object {
        private const val KEY_LINKS = "links"
        private const val KEY_ROOM = "room"
        private const val KEY_SYNC = "sync"
        private const val KEY_OFFSET = "server_offset"

        /** The files' names are also in `backup_rules.xml` and `data_extraction_rules.xml`. */
        private const val FILE = "auden_link"
        private const val PLAIN_FILE = "auden_link_plain"

        fun open(context: Context): LinkStore = LinkStore(PrefsStorage(EncryptedPrefs.open(context, FILE, PLAIN_FILE)))
    }

    private class PrefsStorage(private val prefs: SharedPreferences) : LinkStorage {
        override fun get(key: String): String? = prefs.getString(key, null)

        override fun put(values: Map<String, String?>) {
            val edit = prefs.edit()
            values.forEach { (key, value) -> if (value == null) edit.remove(key) else edit.putString(key, value) }
            edit.apply()
        }
    }
}
