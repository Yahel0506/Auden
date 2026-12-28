package dev.auden.connect.link

import android.content.Context
import com.music.bitchord.BuildConfig
import com.music.bitchord.data.connect.ConnectClient
import com.music.bitchord.data.connect.ConnectTransportFactory
import com.music.bitchord.data.connect.thisConnectDevice
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.data.stats.Backup
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Another device of this one's network. [platform] is as the Connect server has it: `android`, `pc`, `tv`… */
data class LinkedDevice(val id: String, val name: String, val online: Boolean, val platform: String = "pc")

enum class LinkFailure { BAD_CODE, NOT_FOUND, NO_ANSWER, OFFLINE, UNSUPPORTED, TOO_MANY }

sealed interface LinkResult {
    data class Linked(val name: String) : LinkResult
    data class Failed(val reason: LinkFailure) : LinkResult
}

object LinkCode {
    private const val PREFIX = "auden://link/"
    private const val ALPHABET = "0123456789ABCDEFGHJKMNPQRSTVWXYZ"

    /** The 8-character code in typed text or an `auden://link/<code>` address, normalised; null when it is neither. */
    fun parse(text: String): String? {
        var value = text.trim()
        if (value.startsWith(PREFIX, ignoreCase = true)) {
            value = value.substring(PREFIX.length).substringBefore('?').substringBefore('#').trimEnd('/')
        }
        val code = value.filterNot { it.isWhitespace() || it == '-' }
            .uppercase(java.util.Locale.ROOT)
            .replace('O', '0')
            .replace('I', '1')
            .replace('L', '1')
        return code.takeIf { it.length == 8 && it.all { c -> c in ALPHABET } }
    }
}

/**
 * The network this device is in: adding and taking out devices, their names, and the conversation with each while Connect
 * is on (see [LinkHub]). Every device of it can do the same. The only way two devices find each other.
 */
object LinkManager {
    private val linked = MutableStateFlow<List<LinkedDevice>>(emptyList())
    private val called = MutableStateFlow<String?>(null)
    private val syncing = MutableStateFlow(true)
    private val room = MutableStateFlow<String?>(null)

    /** The other devices of the network. */
    val devices: StateFlow<List<LinkedDevice>> = linked.asStateFlow()

    /** What this device is called; null until the links have been read. */
    val ownName: StateFlow<String?> = called.asStateFlow()

    /** The most devices a network has, this one included. */
    const val MAX_DEVICES = Network.MAX_DEVICES

    /** This device's id, in its network and in every room. */
    val myId: String get() = thisConnectDevice().deviceId

    /** "Sincronizar biblioteca", default true. */
    val syncEnabled: StateFlow<Boolean> = syncing.asStateFlow()

    /** The room where the network plays; null while there is no other device. */
    internal val playbackRoom: StateFlow<String?> = room.asStateFlow()

    @Volatile private var hub: LinkHub? = null

    /** Cheap, idempotent; called by whoever comes first. */
    @Synchronized
    fun init(context: Context) {
        if (hub != null) return
        val app = context.applicationContext
        @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))
        hub = LinkHub(
            scope = scope,
            openStore = { LinkStore.open(app) },
            library = SyncLibrary(app),
            transports = ConnectTransportFactory { id, device, listener ->
                ConnectClient(BuildConfig.CONNECT_SERVER, id, device, listener, CoroutineScope(SupervisorJob() + Dispatchers.IO))
            },
            device = ::thisConnectDevice,
            backup = { out -> Backup.writeTo(app, out, pretty = false) },
            enableConnect = { AppSettings.setConnectEnabled(true) },
            devices = linked,
            syncEnabled = syncing,
            playbackRoom = room,
            ownName = called,
        )
    }

    fun setSyncEnabled(value: Boolean) {
        hub?.setSyncEnabled(value)
    }

    /** Takes what [LinkCode.parse] returned; turns connectEnabled on when it links. */
    suspend fun link(code: String): LinkResult = hub?.link(code) ?: LinkResult.Failed(LinkFailure.OFFLINE)

    /** Shows a code for another device to read: see [LinkHub.show]. */
    suspend fun show(onCode: (String?) -> Unit): LinkResult = hub?.show(onCode) ?: LinkResult.Failed(LinkFailure.OFFLINE)

    /** Another [name] for a device, this one included, on all of them. */
    fun rename(id: String, name: String) {
        hub?.rename(id, name)
    }

    /** Takes a device out of the network. */
    fun remove(id: String) {
        hub?.remove(id)
    }

    /** Takes this device out of its network. */
    fun leave() {
        hub?.leave()
    }

    /** The link channels are open while the playback service runs and Connect is on. */
    internal fun setActive(on: Boolean) {
        hub?.setActive(on)
    }

    /** The network came back: do not wait out the backoff. */
    internal fun nudge() {
        hub?.nudge()
    }
}
