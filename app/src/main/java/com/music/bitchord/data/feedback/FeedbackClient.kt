package com.music.bitchord.data.feedback

import android.app.ActivityManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.os.StatFs
import com.music.bitchord.BuildConfig
import com.music.bitchord.data.CrashReport
import com.music.bitchord.data.Http
import com.music.bitchord.data.TrackLog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okio.Buffer
import java.io.ByteArrayOutputStream
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.TimeUnit
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/** What a report is about. [key] is what the Worker in web/feedback knows it by. */
enum class FeedbackTag(val key: String) { BUG("bug"), IDEA("idea"), DESIGN("design"), PERFORMANCE("performance"), PLAYBACK("playback"), OTHER("other") }

class FeedbackReport(
    val description: String,
    val tags: Set<FeedbackTag>,
    val contact: String,
    val images: List<Uri>,
    val video: Uri?,
    val logs: Boolean,
    val device: Boolean,
)

enum class FeedbackResult { SENT, TOO_MANY, TOO_LARGE, IMAGE_UNREADABLE, VIDEO_UNREADABLE, FAILED }

/**
 * Sends a report to the service in `web/feedback`, which posts it to Discord. Signed as the DJ's asks are (see
 * [dev.auden.dj.DjInterpreter]), over the body's digest since the body carries images.
 */
object FeedbackClient {
    private const val MAX_IMAGE_SIDE = 1920
    private const val MAX_LOG_CHARS = 600_000

    /** What everything attached may add up to, under the Worker's limit and Discord's. */
    private const val MAX_ATTACHED_BYTES = 9_000_000L

    /** A build without the secret has nowhere to send to, and offers no feedback. */
    val configured: Boolean get() = BuildConfig.FEEDBACK_URL.isNotBlank() && BuildConfig.FEEDBACK_APP_SECRET.isNotBlank()

    suspend fun send(context: Context, report: FeedbackReport): FeedbackResult = withContext(Dispatchers.IO) {
        try {
            val images = report.images.map { jpeg(context, it) ?: return@withContext FeedbackResult.IMAGE_UNREADABLE }
            val body = MultipartBody.Builder().setType(MultipartBody.FORM)
            val json = JsonObject(
                mapOf(
                    "description" to JsonPrimitive(report.description.trim()),
                    "tags" to JsonArray(report.tags.map { JsonPrimitive(it.key) }),
                    "contact" to JsonPrimitive(report.contact.trim()),
                    "app" to JsonPrimitive("${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) ${context.packageName}"),
                    "device" to JsonPrimitive(if (report.device) deviceData(context) else ""),
                ),
            )
            body.addFormDataPart("report", json.toString())
            images.forEachIndexed { index, bytes ->
                body.addFormDataPart("image", "image-$index.jpg", bytes.toRequestBody("image/jpeg".toMediaType()))
            }
            var attached = images.sumOf { it.size.toLong() }
            if (report.logs) {
                val logs = (CrashReport.text(context, report.device) + "\n── App log ──\n" + TrackLog.everything())
                    .takeLast(MAX_LOG_CHARS)
                    .toByteArray()
                attached += logs.size
                body.addFormDataPart("logs", "logs.txt", logs.toRequestBody("text/plain".toMediaType()))
            }
            // Last, into what the rest has left.
            report.video?.let { uri ->
                val budget = MAX_ATTACHED_BYTES - attached
                val video = FeedbackVideo.compress(context, uri, budget) ?: return@withContext FeedbackResult.VIDEO_UNREADABLE
                if (video.size > budget) return@withContext FeedbackResult.TOO_LARGE
                body.addFormDataPart("video", "video.mp4", video.toRequestBody("video/mp4".toMediaType()))
            }

            val multipart = body.build()
            val bytes = Buffer().also(multipart::writeTo).readByteArray()
            val timestamp = System.currentTimeMillis() / 1000
            val request = Request.Builder()
                .url("${BuildConfig.FEEDBACK_URL}/feedback")
                .header("x-auden-ts", timestamp.toString())
                .header("x-auden-sig", sign(BuildConfig.FEEDBACK_APP_SECRET, timestamp, bytes))
                .post(bytes.toRequestBody(multipart.contentType()))
                .build()
            Http.client.newBuilder().callTimeout(60, TimeUnit.SECONDS).build().newCall(request).execute().use {
                when {
                    it.isSuccessful -> FeedbackResult.SENT
                    it.code == 429 -> FeedbackResult.TOO_MANY
                    it.code == 413 -> FeedbackResult.TOO_LARGE
                    else -> FeedbackResult.FAILED
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            TrackLog.w("Feedback", "not sent: ${e.javaClass.simpleName}: ${e.message}")
            FeedbackResult.FAILED
        }
    }

    /** HMAC-SHA256 of "timestamp.sha256(body)" under the app's secret, as hex. */
    internal fun sign(secret: String, timestamp: Long, body: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(body).hex()
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(secret.toByteArray(Charsets.UTF_8), "HmacSHA256"))
        return mac.doFinal("$timestamp.$digest".toByteArray(Charsets.UTF_8)).hex()
    }

    private fun ByteArray.hex() = joinToString("") { "%02x".format(it) }

    /** The picture re-encoded smaller: it fits Discord's limit, and whatever the file said about where it was taken is gone. */
    private fun jpeg(context: Context, uri: Uri): ByteArray? = runCatching {
        val bitmap = if (Build.VERSION.SDK_INT >= 28) {
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
                val scale = MAX_IMAGE_SIDE.toFloat() / maxOf(info.size.width, info.size.height)
                if (scale < 1f) decoder.setTargetSize((info.size.width * scale).toInt(), (info.size.height * scale).toInt())
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            }
        } else {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            val options = BitmapFactory.Options()
            options.inSampleSize = 1
            while (maxOf(bounds.outWidth, bounds.outHeight) / options.inSampleSize > MAX_IMAGE_SIDE) options.inSampleSize *= 2
            context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
        } ?: return null
        ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.JPEG, 85, it) }.toByteArray()
    }.getOrNull()

    private fun deviceData(context: Context): String {
        val activity = context.getSystemService(ActivityManager::class.java)
        val memory = ActivityManager.MemoryInfo().also { activity?.getMemoryInfo(it) }
        val connectivity = context.getSystemService(ConnectivityManager::class.java)
        val network = runCatching { connectivity?.getNetworkCapabilities(connectivity.activeNetwork) }.getOrNull()
        val kind = when {
            network == null -> "none"
            network.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> "VPN"
            network.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            network.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "mobile"
            else -> "other"
        }
        val screen = context.resources.displayMetrics
        return listOf(
            "${Build.MANUFACTURER} ${Build.MODEL} (${Build.DEVICE})",
            "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}), ${Build.SUPPORTED_ABIS.firstOrNull()}",
            "screen ${screen.widthPixels}x${screen.heightPixels} @ ${screen.densityDpi} dpi",
            "locale ${Locale.getDefault().toLanguageTag()}, network $kind",
            "RAM free ${memory.availMem / 1_048_576} of ${memory.totalMem / 1_048_576} MB",
            "storage free ${StatFs(context.filesDir.path).availableBytes / 1_048_576} MB",
        ).joinToString("\n")
    }
}
