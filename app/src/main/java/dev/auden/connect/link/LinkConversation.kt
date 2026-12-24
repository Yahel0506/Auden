package dev.auden.connect.link

import com.music.bitchord.data.DebugLog as Log
import com.music.bitchord.data.connect.ClientMessage
import com.music.bitchord.data.connect.ConnectDevice
import com.music.bitchord.data.connect.ConnectStatus
import com.music.bitchord.data.connect.ConnectTransportFactory
import com.music.bitchord.data.connect.ConnectTransportListener
import com.music.bitchord.data.connect.ServerMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import java.io.OutputStream
import kotlin.coroutines.CoroutineContext

/** What a [LinkConversation] hears, in the order it arrived, on the conversation's scope. */
internal interface ConversationListener {
    fun onServer(message: ServerMessage) = Unit

    /** The socket is not in the room (any more). */
    fun onOffline() = Unit

    fun onMessage(message: JsonObject, from: String)
}

/**
 * A sealed conversation over one room of the Connect server. What is sent goes one message at a time, so the
 * parts of two never interleave, and what is received is opened off the socket's thread, in order.
 */
internal class LinkConversation(
    private val channel: LinkChannel,
    device: ConnectDevice,
    transports: ConnectTransportFactory,
    scope: CoroutineScope,
    /** Where compressing and encrypting happen. */
    private val work: CoroutineContext,
    private val listener: ConversationListener,
) {
    private val inbox = Channel<Any>(Channel.UNLIMITED)
    private val sending = Mutex()
    private val opener = Opener(channel.key)

    private val reading = scope.launch {
        for (event in inbox) {
            try {
                when (event) {
                    is ServerMessage.Data -> withContext(work) { opener.take(event.data) }?.let { listener.onMessage(it, event.from) }
                    is ServerMessage -> listener.onServer(event)
                    else -> listener.onOffline()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "link frame failed: ${e.javaClass.simpleName}")
            }
        }
    }

    private val transport = transports.create(
        channel.room,
        device,
        object : ConnectTransportListener {
            override fun onMessage(message: ServerMessage) {
                inbox.trySend(message)
            }

            override fun onStatus(status: ConnectStatus) {
                if (status != ConnectStatus.ONLINE) inbox.trySend(status)
            }
        },
    )

    init {
        transport.start()
    }

    /** True when every part left: a message cut short counts as not sent. */
    suspend fun send(to: String, message: JsonObject): Boolean = sending.withLock {
        val sealed = withContext(work) { LinkCrypto.seal(channel.key) { it.write(message.toString().toByteArray()) } }
        sealed != null && leave(to, sealed)
    }

    /** A message written as it is sealed (see [LinkCrypto.seal]); null when it is too big to send. */
    suspend fun seal(write: suspend (OutputStream) -> Unit): Sealed? = withContext(work) { LinkCrypto.seal(channel.key, write = write) }

    suspend fun send(to: String, sealed: Sealed): Boolean = sending.withLock { leave(to, sealed) }

    private suspend fun leave(to: String, sealed: Sealed): Boolean {
        for (i in 0 until sealed.count) {
            // OkHttp refuses to queue past 16 MB and closes the socket: let it drain first.
            if (!drained(MAX_QUEUED_BYTES)) return false
            if (!transport.send(ClientMessage.Data(to, sealed.part(i)))) return false
        }
        return true
    }

    /** Waits until no more than [bytes] are waiting to leave; false when nothing moves for [STALL_MS]. */
    suspend fun drained(bytes: Long = 0): Boolean {
        var last = transport.queuedBytes
        var still = 0L
        while (transport.queuedBytes > bytes) {
            delay(POLL_MS)
            val now = transport.queuedBytes
            still = if (now < last) 0L else still + POLL_MS
            last = now
            if (still >= STALL_MS) return false
        }
        return true
    }

    fun nudge() = transport.nudge()

    fun close() {
        inbox.close()
        reading.cancel()
        transport.stop()
    }

    private companion object {
        const val TAG = "AudenLink"
        const val MAX_QUEUED_BYTES = 1024L * 1024
        const val POLL_MS = 20L
        const val STALL_MS = 60_000L
    }
}
