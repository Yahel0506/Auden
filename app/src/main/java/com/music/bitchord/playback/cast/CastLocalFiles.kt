package com.music.bitchord.playback.cast

import android.content.Context
import android.graphics.Bitmap
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.net.wifi.WifiManager
import android.os.Build
import android.os.ParcelFileDescriptor
import android.os.PowerManager
import android.util.Log
import android.util.Size
import android.webkit.MimeTypeMap
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.FileInputStream
import java.io.InputStream
import java.net.Inet4Address
import java.net.InetAddress

/** Serves a `content://` or `file://` song to the receiver, keeping the phone awake and on Wi-Fi while it may be asked. */
internal class CastLocalFiles(private val context: Context) {

    private val server = LocalFileServer()
    private var wakeLock: PowerManager.WakeLock? = null
    private var wifiLock: WifiManager.WifiLock? = null

    /** The stream of the file at [uri], or null when it cannot be read, played by a receiver, or reached by one. */
    fun publish(uri: Uri): CastStream? = runCatching {
        val mime = mimeTypeOf(uri) ?: return null
        val size = open(uri).use { it.statSize }
        if (size <= 0) return null
        val host = lanAddress() ?: return null
        val source = LocalFileServer.Source(size, mime) { offset ->
            ParcelFileDescriptor.AutoCloseInputStream(open(uri)).also { (it as FileInputStream).channel.position(offset) }
        }
        val url = server.publish(host, uri.toString(), source)
        stayAwake()
        CastStream(url, mime)
    }.onFailure { Log.w(TAG, "could not serve a file to the receiver", it) }.getOrNull()

    /** The address of a cover kept on the phone, so the receiver shows it; null when it has no picture to read. */
    fun publishImage(uri: Uri): Uri? = runCatching {
        // Read whole: a cover is small, and not every provider says how long one is.
        val bytes = imageBytes(uri) ?: return null
        val mime = imageMimeType(bytes) ?: return null
        val host = lanAddress() ?: return null
        val source = LocalFileServer.Source(bytes.size.toLong(), mime) { offset ->
            ByteArrayInputStream(bytes, offset.toInt(), bytes.size - offset.toInt())
        }
        Uri.parse(server.publish(host, uri.toString(), source))
    }.onFailure { Log.w(TAG, "could not serve a cover to the receiver", it) }.getOrNull()

    private fun imageBytes(uri: Uri): ByteArray? {
        val read = runCatching {
            context.contentResolver.openInputStream(uri)?.use { input ->
                input.readNBytesCapped(MAX_IMAGE_BYTES)
            }
        }.getOrNull()
        if (read != null && imageMimeType(read) != null) return read
        // A MediaStore picture that is only there as a thumbnail: of the song itself, or of its album.
        if (uri.scheme != "content" || Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        val of = if (uri.lastPathSegment == "albumart") {
            uri.toString().removeSuffix("/albumart").let(Uri::parse)
        } else {
            uri
        }
        val bitmap = context.contentResolver.loadThumbnail(of, Size(IMAGE_SIDE, IMAGE_SIDE), null)
        return ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it) }.toByteArray()
    }

    private fun InputStream.readNBytesCapped(limit: Int): ByteArray? {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(64 * 1024)
        while (true) {
            val read = read(buffer)
            if (read < 0) return out.toByteArray()
            out.write(buffer, 0, read)
            if (out.size() > limit) return null
        }
    }

    private fun imageMimeType(bytes: ByteArray): String? {
        fun starts(vararg magic: Int) = bytes.size > magic.size && magic.indices.all { bytes[it] == magic[it].toByte() }
        return when {
            starts(0xFF, 0xD8, 0xFF) -> "image/jpeg"
            starts(0x89, 0x50, 0x4E, 0x47) -> "image/png"
            starts(0x52, 0x49, 0x46, 0x46) -> "image/webp"
            else -> null
        }
    }

    fun stop() {
        server.stop()
        runCatching { wakeLock?.takeIf { it.isHeld }?.release() }
        runCatching { wifiLock?.takeIf { it.isHeld }?.release() }
    }

    private fun open(uri: Uri): ParcelFileDescriptor =
        requireNotNull(context.contentResolver.openFileDescriptor(uri, "r"))

    /** What the default receiver plays, under the name it knows it by. */
    private fun mimeTypeOf(uri: Uri): String? {
        val reported = context.contentResolver.getType(uri)
            ?: MimeTypeMap.getSingleton().getMimeTypeFromExtension(uri.path.orEmpty().substringAfterLast('.').lowercase())
        return when (reported) {
            "audio/flac", "audio/x-flac" -> "audio/flac"
            "audio/mpeg", "audio/mp3" -> "audio/mpeg"
            "audio/mp4", "audio/mp4a-latm", "audio/x-m4a", "audio/aac", "audio/aac-adts" -> "audio/mp4"
            "audio/ogg", "audio/opus", "application/ogg" -> "audio/ogg"
            "audio/wav", "audio/x-wav" -> "audio/wav"
            "audio/webm" -> "audio/webm"
            else -> null
        }
    }

    /** This phone's address on the network a receiver can be on, not that of a VPN or of mobile data. */
    @Suppress("DEPRECATION")
    private fun lanAddress(): InetAddress? {
        val connectivity = context.getSystemService(ConnectivityManager::class.java) ?: return null
        return connectivity.allNetworks.firstNotNullOfOrNull { network ->
            val capabilities = connectivity.getNetworkCapabilities(network) ?: return@firstNotNullOfOrNull null
            val local = !capabilities.hasTransport(NetworkCapabilities.TRANSPORT_VPN) &&
                (capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                    capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET))
            if (!local) return@firstNotNullOfOrNull null
            connectivity.getLinkProperties(network)?.linkAddresses
                ?.map { it.address }?.firstOrNull { it is Inet4Address && !it.isLoopbackAddress }
        }
    }

    @Suppress("DEPRECATION")
    private fun stayAwake() {
        if (wakeLock == null) {
            wakeLock = context.getSystemService(PowerManager::class.java)
                ?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "$TAG:files")?.apply { setReferenceCounted(false) }
            wifiLock = context.getSystemService(WifiManager::class.java)
                ?.createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "$TAG:files")?.apply { setReferenceCounted(false) }
        }
        // Bounded, and renewed by each song published: a session that dies without saying so must not hold it.
        wakeLock?.acquire(WAKE_MS)
        wifiLock?.acquire()
    }

    private companion object {
        const val TAG = "BitChordCast"
        const val WAKE_MS = 30 * 60 * 1000L
        const val MAX_IMAGE_BYTES = 12 * 1024 * 1024
        const val IMAGE_SIDE = 720
    }
}
