package dev.auden.connect.ui

import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class QrDecoderTest {
    private val address = "auden://link/ABCD2345"
    private val side = 240

    /** The code as a camera's luminance plane, [padding] unused bytes at the end of each row but the last. */
    private fun frame(inverted: Boolean = false, turned: Boolean = false, padding: Int = 0): ByteArray {
        val matrix = QRCodeWriter().encode(address, BarcodeFormat.QR_CODE, side, side)
        val stride = side + padding
        val bytes = ByteArray(stride * (side - 1) + side)
        for (y in 0 until side) {
            for (x in 0 until side) {
                val dark = if (turned) matrix.get(y, side - 1 - x) else matrix.get(x, y)
                bytes[y * stride + x] = if (dark != inverted) 0 else 0xFF.toByte()
            }
        }
        return bytes
    }

    @Test
    fun readsAPlainCode() = assertEquals(address, decodeQr(frame(), side, side))

    @Test
    fun readsALightOnDarkCode() = assertEquals(address, decodeQr(frame(inverted = true), side, side))

    @Test
    fun readsATurnedCode() = assertEquals(address, decodeQr(frame(turned = true), side, side))

    @Test
    fun honoursRowStride() = assertEquals(address, decodeQr(frame(padding = 16), side, side, side + 16))

    @Test
    fun aBlankOrShortFrameHasNothing() {
        assertNull(decodeQr(ByteArray(side * side), side, side))
        assertNull(decodeQr(ByteArray(10), side, side))
    }
}
