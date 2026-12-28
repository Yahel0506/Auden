package dev.auden.connect.link

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.OutputStream
import java.math.BigInteger
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.interfaces.ECPrivateKey
import java.security.interfaces.ECPublicKey
import java.security.spec.ECFieldFp
import java.security.spec.ECGenParameterSpec
import java.security.spec.ECPoint
import java.security.spec.ECPublicKeySpec
import java.security.spec.PKCS8EncodedKeySpec
import java.util.Base64
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import javax.crypto.Cipher
import javax.crypto.KeyAgreement
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec
import kotlin.coroutines.CoroutineContext

/** A room only two devices know, and the key to what they say in it. */
internal class LinkChannel(val room: String, val key: ByteArray)

/**
 * How two linked devices find each other and keep what they say to themselves (section 2 of CONNECT_LINK.md),
 * byte for byte what the computer's `crypto.ts` does: gzip, AES-256-GCM with its 12-byte iv first, base64, cut
 * into `<id>.<part>.<parts>.<text>`.
 */
internal object LinkCrypto {

    /** A part's text: a multiple of 4, so each part is the base64 of its own [PART_BYTES] bytes. */
    const val PART_CHARS = 65_472
    private const val PART_BYTES = PART_CHARS / 4 * 3

    /** The most a message may take, sealed: a whole library with its covers. */
    const val MAX_PARTS = 1500

    const val IV_BYTES = 12
    const val TAG_BYTES = 16

    private val random = SecureRandom()

    /** [bytes] random bytes as lower-case hex: a link's secret, the playback room. */
    fun randomHex(bytes: Int): String = hex(ByteArray(bytes).also(random::nextBytes))

    fun hex(bytes: ByteArray): String = bytes.joinToString("") { "%02x".format(it.toInt() and 0xff) }

    /**
     * Where the two meet the first time. Slow on purpose (the code is short and the room's name must not give it
     * away), so it is worked out on [context], never on the caller's thread.
     */
    suspend fun pairChannel(code: String, context: CoroutineContext = Dispatchers.Default): LinkChannel = withContext(context) {
        val spec = PBEKeySpec(code.toCharArray(), "auden-connect:pair".toByteArray(), 200_000, 384)
        val bits = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        LinkChannel(hex(bits.copyOfRange(0, 16)), bits.copyOfRange(16, 48))
    }

    /** Where they meet from then on, from the secret the phone made for this link (64 hex digits). */
    fun linkChannel(secret: String): LinkChannel =
        LinkChannel(hex(sha256("auden-connect:link:$secret")).take(32), sha256("auden-connect:key:$secret"))

    /** A device's key pair: the private half as PKCS #8, the public one as the uncompressed point, both in hex. */
    class DeviceKey(val private: String, val public: String)

    fun newDeviceKey(): DeviceKey {
        val pair = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec(CURVE)) }.generateKeyPair()
        val point = (pair.public as ECPublicKey).w
        fun side(n: BigInteger) = n.toByteArray().let { raw ->
            ByteArray(32).also { out -> raw.takeLast(32).toByteArray().let { it.copyInto(out, 32 - it.size) } }
        }
        return DeviceKey(hex(pair.private.encoded), "04" + hex(side(point.affineX)) + hex(side(point.affineY)))
    }

    /**
     * The secret of the link between whoever has [private] and whoever [public] is of, which each works out on its own:
     * two devices of a network need nobody to introduce them. Null when [public] is no point of the curve.
     */
    fun networkSecret(private: String, public: String): String? = runCatching {
        val keys = KeyFactory.getInstance("EC")
        val own = keys.generatePrivate(PKCS8EncodedKeySpec(unhex(private))) as ECPrivateKey
        val raw = unhex(public)
        require(raw.size == 65 && raw[0].toInt() == 4)
        val x = BigInteger(1, raw.copyOfRange(1, 33))
        val y = BigInteger(1, raw.copyOfRange(33, 65))
        val field = (own.params.curve.field as ECFieldFp).p
        require(y.pow(2).mod(field) == (x.pow(3) + own.params.curve.a * x + own.params.curve.b).mod(field))
        val shared = KeyAgreement.getInstance("ECDH").run {
            init(own)
            doPhase(keys.generatePublic(ECPublicKeySpec(ECPoint(x, y), own.params)), true)
            generateSecret()
        }
        hex(sha256("auden-connect:net:" + hex(shared)))
    }.getOrNull()

    /** A code to show on a screen: [LinkCode]'s alphabet, eight of them. */
    fun newCode(): String = String(CharArray(8) { CODE_ALPHABET[random.nextInt(CODE_ALPHABET.length)] })

    private const val CURVE = "secp256r1"
    private const val CODE_ALPHABET = "0123456789ABCDEFGHJKMNPQRSTVWXYZ"

    private fun unhex(text: String): ByteArray = ByteArray(text.length / 2) { text.substring(it * 2, it * 2 + 2).toInt(16).toByte() }

    private fun sha256(text: String): ByteArray = MessageDigest.getInstance("SHA-256").digest(text.toByteArray())

    /**
     * Seals the JSON [write] puts out, compressing it as it is written so a backup is never held whole as a tree
     * or a string. Null when it would take more than [maxParts] frames.
     */
    suspend fun seal(key: ByteArray, maxParts: Int = MAX_PARTS, write: suspend (OutputStream) -> Unit): Sealed? {
        val packed = Bounded(maxParts.toLong() * PART_BYTES - IV_BYTES - TAG_BYTES)
        try {
            GZIPOutputStream(packed).use { write(it) }
        } catch (e: TooBig) {
            return null
        }
        val iv = ByteArray(IV_BYTES).also(random::nextBytes)
        val cipher = cipher(Cipher.ENCRYPT_MODE, key, iv)
        val out = ByteArray(IV_BYTES + packed.size() + TAG_BYTES)
        iv.copyInto(out)
        cipher.doFinal(packed.buffer(), 0, packed.size(), out, IV_BYTES)
        return Sealed(randomHex(4), out, PART_BYTES)
    }

    fun cipher(mode: Int, key: ByteArray, iv: ByteArray): Cipher = Cipher.getInstance("AES/GCM/NoPadding").apply {
        init(mode, SecretKeySpec(key, "AES"), GCMParameterSpec(TAG_BYTES * 8, iv))
    }

    private class TooBig : IOException("sealed message too big")

    private class Bounded(private val max: Long) : ByteArrayOutputStream() {
        override fun write(b: Int) {
            if (count + 1L > max) throw TooBig()
            super.write(b)
        }

        override fun write(b: ByteArray, off: Int, len: Int) {
            if (count + len.toLong() > max) throw TooBig()
            super.write(b, off, len)
        }

        /** The bytes without the copy [toByteArray] makes. */
        fun buffer(): ByteArray = buf
    }
}

/** A sealed message, encoded a part at a time as it leaves. */
internal class Sealed(private val id: String, private val bytes: ByteArray, private val partBytes: Int) {
    val count: Int = (bytes.size + partBytes - 1) / partBytes

    fun part(index: Int): String {
        val from = index * partBytes
        val body = Base64.getEncoder().encodeToString(bytes.copyOfRange(from, minOf(bytes.size, from + partBytes)))
        return "$id.$index.$count.$body"
    }
}

/**
 * Puts frames back together. A message starts over what was left of another: a socket delivers in order.
 * [maxBytes] bounds what a received message may unpack to, so a small frame cannot fill the memory.
 */
internal class Opener(private val key: ByteArray, private val maxBytes: Int = MAX_OPENED) {
    private var id = ""
    private var next = 0
    private var bytes = ByteArrayOutputStream()

    /** Base64 characters of the last part that did not make up a group of four yet. */
    private var rest = ""

    /** The message [data] completes; null while there is more to come, or for what is not of this link. */
    fun take(data: String): JsonObject? {
        val pieces = data.split('.')
        if (pieces.size != 4) return null
        val (messageId, at, of, body) = pieces
        if (messageId.length != 8 || messageId.any { it !in HEX } || body.isEmpty() || body.length > LinkCrypto.PART_CHARS) return null
        val part = at.toIntOrNull() ?: return null
        val parts = of.toIntOrNull() ?: return null
        if (parts < 1 || parts > LinkCrypto.MAX_PARTS || part < 0 || part >= parts) return null
        if (part == 0) {
            reset()
            id = messageId
        }
        if (messageId != id || part != next) return null
        next++
        try {
            val text = rest + body
            val whole = text.length - text.length % 4
            bytes.write(Base64.getDecoder().decode(text.substring(0, whole)))
            rest = text.substring(whole)
        } catch (e: IllegalArgumentException) {
            reset()
            return null
        }
        if (next < parts) return null
        val sealed = bytes.toByteArray()
        val complete = rest.isEmpty()
        reset()
        return if (complete) open(sealed) else null
    }

    private fun reset() {
        id = ""
        next = 0
        rest = ""
        bytes = ByteArrayOutputStream()
    }

    private fun open(sealed: ByteArray): JsonObject? = runCatching {
        require(sealed.size > LinkCrypto.IV_BYTES + LinkCrypto.TAG_BYTES)
        val cipher = LinkCrypto.cipher(javax.crypto.Cipher.DECRYPT_MODE, key, sealed.copyOfRange(0, LinkCrypto.IV_BYTES))
        val packed = cipher.doFinal(sealed, LinkCrypto.IV_BYTES, sealed.size - LinkCrypto.IV_BYTES)
        val plain = ByteArrayOutputStream()
        GZIPInputStream(ByteArrayInputStream(packed)).use { input ->
            val buffer = ByteArray(8192)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                require(plain.size() + read <= maxBytes)
                plain.write(buffer, 0, read)
            }
        }
        Json.parseToJsonElement(plain.toString("UTF-8")) as? JsonObject
    }.getOrNull()

    private companion object {
        const val MAX_OPENED = 64 * 1024 * 1024
        const val HEX = "0123456789abcdef"
    }
}
