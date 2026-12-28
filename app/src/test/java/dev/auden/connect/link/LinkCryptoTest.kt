package dev.auden.connect.link

import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/** Section 2 of CONNECT_LINK.md, with the values both sides check their derivations against. */
class LinkCryptoTest {
    private val key = LinkCrypto.linkChannel("cd".repeat(32)).key

    private fun json(value: String) = JsonObject(mapOf("k" to JsonPrimitive("x"), "v" to JsonPrimitive(value)))

    /** Text that does not compress away, so it takes several parts. */
    private fun noise(chars: Int): String = String(CharArray(chars) { "0123456789abcdef"[Random.nextInt(16)] })

    private suspend fun frames(message: JsonObject, with: ByteArray = key): List<String> {
        val sealed = LinkCrypto.seal(with) { it.write(message.toString().toByteArray()) }!!
        return List(sealed.count, sealed::part)
    }

    private fun Opener.takeAll(frames: List<String>): JsonObject? = frames.map { take(it) }.last()

    @Test
    fun derivesTheRoomsOfTheContract() = runTest {
        assertEquals("e2b59bf8023cc9e5d8b1f7029dc1ba20", LinkCrypto.pairChannel("ABCD2345").room)
        assertEquals("a197b7445da658dd995c80578507d595", LinkCrypto.linkChannel("ab".repeat(32)).room)
    }

    @Test
    fun aMessageComesBack() = runTest {
        val message = json("ñ♪")
        val frames = frames(message)
        assertEquals(1, frames.size)
        assertEquals(message, Opener(key).takeAll(frames))
        assertNull(Opener(LinkCrypto.linkChannel("ef".repeat(32)).key).takeAll(frames))
    }

    @Test
    fun aLongOneGoesInPartsThatFit() = runTest {
        val message = json(noise(400_000))
        val frames = frames(message)
        assertTrue(frames.size > 2)
        assertTrue(frames.all { it.length <= 65_536 })
        val opener = Opener(key)
        frames.dropLast(1).forEach { assertNull(opener.take(it)) }
        assertEquals(message, opener.take(frames.last()))
    }

    @Test
    fun aLostPartLosesTheMessage_andAFirstPartStartsOver() = runTest {
        val message = json(noise(300_000))
        val frames = frames(message)
        val opener = Opener(key)
        opener.take(frames[0])
        frames.drop(2).forEach { assertNull(opener.take(it)) }
        opener.take(frames[0])
        assertEquals(message, opener.takeAll(frames))
    }

    @Test
    fun whatWasTamperedWithOrIsNotAFrameIsNothing() = runTest {
        val frame = frames(json("hola")).single()
        val at = frame.lastIndexOf('.') + 20
        val tampered = frame.substring(0, at) + (if (frame[at] == 'A') 'B' else 'A') + frame.substring(at + 1)
        assertNull(Opener(key).take(tampered))
        assertNull(Opener(key).take(""))
        assertNull(Opener(key).take("0a0b0c0d.0.1.!!!!"))
        assertNull(Opener(key).take("0a0b0c0d.0.1501.AAAA"))
    }

    @Test
    fun tooBigIsNotSealedAndNotUnpacked() = runTest {
        val big = json(noise(200_000))
        assertNull(LinkCrypto.seal(key, maxParts = 1) { it.write(big.toString().toByteArray()) })
        val bomb = json("0".repeat(100_000))
        val frames = frames(bomb)
        assertNull(Opener(key, maxBytes = 10_000).takeAll(frames))
        assertNotNull(Opener(key).takeAll(frames))
    }

    @Test
    fun codesAreReadFromTypedTextAndFromTheAddress() {
        assertEquals("ABCD2345", LinkCode.parse(" abcd-23 45 "))
        assertEquals("ABCD2345", LinkCode.parse("auden://link/ABCD2345"))
        assertEquals("01100000", LinkCode.parse("oIL0-0000"))
        assertNull(LinkCode.parse("ABCD234"))
        assertNull(LinkCode.parse("ABCD234U"))
        assertNull(LinkCode.parse("https://example.com/ABCD2345"))
    }

    /** RFC 5903, 8.1, worked out on the computer as well (red-de-dispositivos.md, section 2). */
    @Test
    fun twoDevicesWorkOutTheSameSecretFromTheirKeys() {
        val a = "c88f01f510d9ac3f70a292daa2316de544e9aab8afe84049c62a9c57862d1433"
        val b = "04d12dfb5289c8d4f81208b70270398c342296970a0bccb74c736fc7554494bf6356fbf3ca366cc23e8157854c13c58d6aac23f046ada30f8353e74f33039872ab"
        val key = java.security.KeyFactory.getInstance("EC").generatePrivate(
            java.security.spec.ECPrivateKeySpec(java.math.BigInteger(a, 16), curve()),
        ).encoded.joinToString("") { "%02x".format(it) }
        val secret = LinkCrypto.networkSecret(key, b)
        assertEquals("845981559c1a5df55a4de983b0d86054b6fc0e9c2b48e284cc2fb92cbe10d6e5", secret)
        assertEquals("f2b1107524c310cefc55b16765d7991b", LinkCrypto.linkChannel(secret!!).room)

        val one = LinkCrypto.newDeviceKey()
        val other = LinkCrypto.newDeviceKey()
        assertEquals(130, one.public.length)
        assertEquals(LinkCrypto.networkSecret(one.private, other.public), LinkCrypto.networkSecret(other.private, one.public))
        // Not a point of the curve.
        org.junit.Assert.assertNull(LinkCrypto.networkSecret(one.private, other.public.dropLast(2) + if (other.public.endsWith("00")) "01" else "00"))
        org.junit.Assert.assertNull(LinkCrypto.networkSecret(one.private, "04"))
    }

    private fun curve() = java.security.AlgorithmParameters.getInstance("EC").run {
        init(java.security.spec.ECGenParameterSpec("secp256r1"))
        getParameterSpec(java.security.spec.ECParameterSpec::class.java)
    }
}
