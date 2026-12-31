package com.music.bitchord.data.scrobbling

import com.music.bitchord.data.DebugLog as Log
import com.music.bitchord.data.Http
import com.music.bitchord.data.model.Song
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.URLEncoder
import java.time.Instant
import dev.auden.metadata.edited

/** Client for a listener's self-hosted Resonance scrobble endpoints. */
object ResonanceManager {
    private const val TAG = "ResonanceManager"
    const val HTTP_TRANSPORT_FAILURE = -1
    private const val MIN_LISTEN_TIMESTAMP = 1_033_430_400L
    private const val MAX_SERVER_LENGTH = 500

    /** Returns a normalized bare server URL, or an empty string for malformed input. */
    fun normalizeServer(raw: String?): String {
        var candidate = raw?.trim().orEmpty().trimEnd('/')
        if (candidate.isEmpty()) return ""
        if (!candidate.contains("://")) candidate = "https://$candidate"
        if (candidate.length > MAX_SERVER_LENGTH) return ""
        val url = candidate.toHttpUrlOrNull() ?: return ""
        if (url.scheme != "https" && url.scheme != "http") return ""
        if (url.username.isNotEmpty() || url.password.isNotEmpty()) return ""
        if (url.encodedPath != "/" || url.encodedQuery != null || url.encodedFragment != null) return ""
        return url.toString().removeSuffix("/")
    }

    /** True when this server URL uses plain HTTP. */
    fun isCleartextServer(server: String?): Boolean = normalizeServer(server).startsWith("http://", ignoreCase = true)

    fun isConfigured(server: String, username: String, apiKey: String): Boolean =
        (normalizeServer(server).startsWith("https://") ||
            (isCleartextServer(server) && com.music.bitchord.data.sources.cleartextPermitted(server))) &&
            username.trim().isNotEmpty() && apiKey.isNotBlank()

    internal fun listensUrl(server: String, username: String): String =
        "${normalizeServer(server)}/api/v1/users/${encode(username.trim())}/listens"

    internal fun nowPlayingUrl(server: String, username: String): String =
        "${normalizeServer(server)}/api/v1/users/${encode(username.trim())}/nowplaying"

    internal fun profileUrl(server: String, username: String): String =
        "${normalizeServer(server)}/api/v1/users/${encode(username.trim())}/profile"

    private fun encode(segment: String): String = URLEncoder.encode(segment, Charsets.UTF_8.name())

    fun listenedAtIso(seconds: Long): String {
        val timestamp = if (seconds < MIN_LISTEN_TIMESTAMP) System.currentTimeMillis() / 1000L else seconds
        return Instant.ofEpochSecond(timestamp).toString()
    }

    /** Threshold position in milliseconds, or -1 when the duration is unknown. */
    fun thresholdMs(durationMs: Long, percent: Int): Long {
        if (durationMs <= 0) return -1L
        return durationMs * percent.coerceIn(1, 100) / 100
    }

    suspend fun submitPlayingNow(
        server: String,
        username: String,
        apiKey: String,
        song: Song?,
        positionMs: Long,
        durationMsOverride: Long? = null,
        primaryArtistOnly: Boolean = false,
    ): Boolean {
        if (!isConfigured(server, username, apiKey) || song == null) return false
        // Reported as the listener names it.
        @Suppress("NAME_SHADOWING")
        val song = song.edited()
        val artist = if (primaryArtistOnly) song.artist.primaryArtist() else song.artist
        val durationMs = durationMsOverride ?: parseDurationMs(song.durationText)
        val remainingSeconds = ((durationMs - positionMs.coerceAtLeast(0L)) / 1000L).coerceIn(1L, 86_400L)
        val expiresIn = if (durationMs > 0) remainingSeconds else 60L
        val json = buildString {
            append("{\"artist\":\"${escapeJson(artist)}\",")
            append("\"track\":\"${escapeJson(song.title)}\",")
            song.albumName?.takeIf(String::isNotBlank)?.let { append("\"album\":\"${escapeJson(it)}\",") }
            append("\"expires_in\":$expiresIn}")
        }
        return post(apiKey, nowPlayingUrl(server, username), json, "nowplaying") in 200..299
    }

    suspend fun submitListen(
        server: String,
        username: String,
        apiKey: String,
        artist: String,
        track: String,
        album: String?,
        durationMs: Long?,
        listenedAtSeconds: Long,
    ): Int {
        if (!isConfigured(server, username, apiKey)) return 401
        val json = buildString {
            append("{\"artist\":\"${escapeJson(artist)}\",")
            append("\"track\":\"${escapeJson(track)}\",")
            album?.takeIf(String::isNotBlank)?.let { append("\"album\":\"${escapeJson(it)}\",") }
            val millis = (durationMs ?: 0L).coerceAtLeast(0L)
            if (millis > 0) append("\"duration_ms\":$millis,")
            append("\"listened_at\":\"${listenedAtIso(listenedAtSeconds)}\"}")
        }
        return post(apiKey, listensUrl(server, username), json, "listen")
    }

    suspend fun checkCredentials(server: String, username: String, apiKey: String): Boolean {
        if (!isConfigured(server, username, apiKey)) return false
        return get(apiKey, profileUrl(server, username)) in 200..299
    }

    private suspend fun post(apiKey: String, url: String, json: String, label: String): Int =
        withContext(Dispatchers.IO) {
            try {
                Log.d(TAG, "resonance $label: $url $json")
                val body = json.toRequestBody("application/json".toMediaType())
                val request = Request.Builder()
                    .url(url)
                    .post(body)
                    .addHeader("Content-Type", "application/json")
                    .addHeader("Authorization", "Bearer $apiKey")
                    .build()
                Http.transportClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        val bodyText = runCatching { response.body?.string().orEmpty() }.getOrDefault("")
                        Log.w(TAG, "resonance $label failed: ${response.code} - $bodyText")
                    } else {
                        Log.d(TAG, "resonance $label submitted")
                    }
                    response.code
                }
            } catch (failure: Exception) {
                Log.e(TAG, "resonance $label failed", failure)
                HTTP_TRANSPORT_FAILURE
            }
        }

    private suspend fun get(apiKey: String, url: String): Int = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder().url(url).get().addHeader("Authorization", "Bearer $apiKey").build()
            Http.transportClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) Log.w(TAG, "resonance credential check failed: ${response.code}")
                response.code
            }
        } catch (failure: Exception) {
            Log.e(TAG, "resonance credential check failed", failure)
            HTTP_TRANSPORT_FAILURE
        }
    }

    private fun parseDurationMs(text: String?): Long {
        val parts = text?.split(":") ?: return 0L
        if (parts.size != 2) return 0L
        val minutes = parts[0].toLongOrNull() ?: return 0L
        val seconds = parts[1].toLongOrNull() ?: return 0L
        return (minutes * 60 + seconds) * 1000L
    }

    internal fun escapeJson(value: String): String = buildString {
        for (character in value) {
            when (character) {
                '\\' -> append("\\\\")
                '"' -> append("\\\"")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                '\b' -> append("\\b")
                '\u000C' -> append("\\f")
                else -> if (character < ' ') append("\\u%04x".format(character.code)) else append(character)
            }
        }
    }
}
