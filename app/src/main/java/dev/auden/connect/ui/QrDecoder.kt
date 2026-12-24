package dev.auden.connect.ui

import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.ReaderException
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader

private val QR_HINTS = mapOf(
    DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE),
    DecodeHintType.TRY_HARDER to true,
)

/**
 * The QR in a camera frame's luminance plane, or null. [rowStride] is the plane's width in bytes, which may be more
 * than the picture's; its last row may stop at [width]. A QR reads the same at any rotation, so the sensor's is not
 * undone. A light-on-dark code is tried too, as a computer in a dark theme may draw it.
 */
internal fun decodeQr(luminance: ByteArray, width: Int, height: Int, rowStride: Int = width): String? {
    if (width <= 0 || height <= 0 || rowStride < width) return null
    if (luminance.size < rowStride * (height - 1) + width) return null
    val source = PlanarYUVLuminanceSource(luminance, rowStride, height, 0, 0, width, height, false)
    for (candidate in listOf(source, source.invert())) {
        try {
            return QRCodeReader().decode(BinaryBitmap(HybridBinarizer(candidate)), QR_HINTS).text
        } catch (e: ReaderException) {
            // No code in this frame, or one too blurred to read: the next frame will do.
        }
    }
    return null
}
