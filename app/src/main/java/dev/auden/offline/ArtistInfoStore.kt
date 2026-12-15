package dev.auden.offline

import android.content.Context
import android.util.Log
import com.music.bitchord.data.Http
import com.music.bitchord.data.canvas.ArtistSignature
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import java.text.Normalizer
import java.util.Locale

/**
 * What an artist's page says about them that is theirs alone — the "About" text and the handwritten signature — kept on the
 * phone, one record per artist, so the page of an artist the music here groups (see `LocalGroups`) can show them with no
 * connection. Written whenever the artist's page, or its signature, is read with one.
 */
object ArtistInfoStore {
    private const val TAG = "ArtistInfoStore"
    private lateinit var dir: File

    fun install(context: Context) {
        dir = File(context.applicationContext.filesDir, "artist_info").also { it.mkdirs() }
    }

    internal fun keyOf(name: String): String {
        val folded = Normalizer.normalize(name.trim().lowercase(Locale.ROOT), Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")
        return MessageDigest.getInstance("SHA-1").digest(folded.toByteArray()).joinToString("") { "%02x".format(it) }.take(20)
    }

    private fun record(name: String) = File(dir, keyOf(name) + ".json")

    private fun read(name: String): JSONObject? = runCatching {
        if (!::dir.isInitialized) return null
        record(name).takeIf { it.isFile }?.let { JSONObject(it.readText()) }
    }.getOrNull()

    @Synchronized
    private fun update(name: String, change: JSONObject.() -> Unit) {
        runCatching {
            if (!::dir.isInitialized || name.isBlank()) return
            val json = read(name) ?: JSONObject()
            json.change()
            val tmp = File(dir, keyOf(name) + ".tmp")
            tmp.writeText(json.toString())
            tmp.renameTo(record(name))
        }
    }

    /** The "About" text kept for [name], if the page was ever read with a connection. */
    fun description(name: String): String? = read(name)?.optString("description")?.takeIf { it.isNotBlank() }

    fun saveDescription(name: String, text: String?) {
        if (text.isNullOrBlank()) return
        if (description(name) == text) return
        update(name) { put("description", text) }
    }

    /** The signature kept for [name], its picture read from a file of the phone's own. */
    fun signature(name: String): ArtistSignature? {
        val json = read(name) ?: return null
        val file = json.optString("signatureFile").takeIf { it.isNotBlank() }?.let { File(dir, it) }?.takeIf { it.isFile } ?: return null
        return ArtistSignature(
            imageUrl = "file://" + file.absolutePath,
            aspect = json.optDouble("aspect", 1.0).toFloat(),
            format = json.optString("format"),
        )
    }

    /** Keeps [signature] for [name]: its picture is fetched once, and again only if the signature changed. */
    suspend fun saveSignature(name: String, signature: ArtistSignature) = withContext(Dispatchers.IO) {
        runCatching {
            if (!::dir.isInitialized || signature.imageUrl.startsWith("file:")) return@runCatching
            val known = read(name)
            val file = File(dir, keyOf(name) + ".sig")
            if (known?.optString("signatureSource") == signature.imageUrl && file.isFile) return@runCatching
            val request = okhttp3.Request.Builder().url(signature.imageUrl).build()
            val bytes = Http.client.newCall(request).execute().use { r -> if (r.isSuccessful) r.body?.bytes() else null } ?: return@runCatching
            if (bytes.isEmpty()) return@runCatching
            file.writeBytes(bytes)
            update(name) {
                put("signatureFile", file.name)
                put("signatureSource", signature.imageUrl)
                put("aspect", signature.aspect.toDouble())
                put("format", signature.format)
            }
        }.onFailure { Log.d(TAG, "signature of $name not kept: ${it.message}") }
        Unit
    }
}
