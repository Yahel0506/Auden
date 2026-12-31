package dev.auden.metadata

import android.content.Context
import android.graphics.Bitmap
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Covers chosen in the editor, brought to the one shape they are kept and written in. */
object CoverImages {

    private const val SIDE = 1000

    /** The middle square of [bitmap] as a JPEG no larger than [SIDE] a side. */
    suspend fun squareJpeg(bitmap: Bitmap): ByteArray = withContext(Dispatchers.Default) {
        val side = minOf(bitmap.width, bitmap.height)
        var square = Bitmap.createBitmap(bitmap, (bitmap.width - side) / 2, (bitmap.height - side) / 2, side, side)
        if (side > SIDE) square = Bitmap.createScaledBitmap(square, SIDE, SIDE, true)
        ByteArrayOutputStream().also { square.compress(Bitmap.CompressFormat.JPEG, 90, it) }.toByteArray()
    }

    /** The picture at [address], or null when it cannot be had. */
    suspend fun load(context: Context, address: String): Bitmap? = withContext(Dispatchers.IO) {
        val request = ImageRequest.Builder(context).data(address).size(SIDE).allowHardware(false).build()
        runCatching { (SingletonImageLoader.get(context).execute(request) as? SuccessResult)?.image?.toBitmap() }
            .getOrNull()
    }
}
