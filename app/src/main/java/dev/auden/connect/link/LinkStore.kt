package dev.auden.connect.link

import android.content.Context
import android.content.SharedPreferences
import com.music.bitchord.auth.EncryptedPrefs
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/**
 * A device this one can talk to. Whoever has [secret] is that device to this one. The stored ones are those linked with a
 * code; between the rest of a network it is worked out (see [LinkCrypto.networkSecret]). [name] is what it last called itself.
 */
internal data class StoredLink(val secret: String, val id: String, val name: String) {
    override fun toString(): String = "StoredLink(...)"
}

/** Where [LinkStore] writes: a null value removes the key. */
internal interface LinkStorage {
    fun get(key: String): String?
    fun put(values: Map<String, String?>)
}

/**
 * The links, the network they make up, this device's key and the sync switch. In a file of its own, encrypted and left out of every
 * backup (the xml rules and Auden's own export): a restored secret would make two devices one.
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

    /** The network this device is in; null while it is in none. */
    var network: Network? = storage.get(KEY_NETWORK)?.let { text ->
        runCatching { Network.read(Json.parseToJsonElement(text) as JsonObject) }.getOrNull()
    }
        set(value) {
            if (field == value) return
            field = value
            storage.put(mapOf(KEY_NETWORK to value?.toJson()?.toString()))
        }

    /** What this device is called, when its listener gave it a name. */
    var ownName: String? = storage.get(KEY_NAME)
        set(value) {
            field = value
            storage.put(mapOf(KEY_NAME to value))
        }

    /** The room a version before networks left, which its computers still know. */
    val oldRoom: String? get() = storage.get(KEY_ROOM)?.takeIf { Network.isHex(it, 32) }

    private var made: LinkCrypto.DeviceKey? = storage.get(KEY_KEY)?.split(':')?.takeIf { it.size == 2 }?.let { LinkCrypto.DeviceKey(it[0], it[1]) }

    /** This device's own key, made the first time it is asked for. */
    val key: LinkCrypto.DeviceKey
        get() = made ?: LinkCrypto.newDeviceKey().also {
            made = it
            storage.put(mapOf(KEY_KEY to "${it.private}:${it.public}"))
        }

    /** Out of the network: nothing of it is kept, this device's key included. */
    fun forgetNetwork() {
        links = emptyList()
        network = null
        made = null
        storage.put(mapOf(KEY_KEY to null, KEY_ROOM to null))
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
        private const val KEY_NETWORK = "network"
        private const val KEY_KEY = "device_key"
        private const val KEY_NAME = "device_name"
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
