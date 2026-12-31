package dev.auden.library.lyrics

import android.content.Context
import com.music.bitchord.data.lyrics.LyricsRepository
import com.music.bitchord.data.lyrics.LyricsSource
import com.music.bitchord.data.settings.AppSettings
import dev.auden.profile.Profiles
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

/**
 * The provider the listener marked as the favourite of a song, always used first for that song.
 * The provider order and the lookup of every other song are left as they are.
 */
object LyricsFavorites {
    private const val TIMEOUT_MS = 10_000L
    private val serializer = MapSerializer(String.serializer(), String.serializer())

    /** Song key to provider, as the one string kept in the preferences. */
    fun encode(favorites: Map<String, LyricsSource>): String =
        Json.encodeToString(serializer, favorites.mapValues { it.value.name })

    /** Reads [encode]'s string. Unreadable text is no favourites; a provider no longer known is skipped. */
    fun decode(text: String?): Map<String, LyricsSource> {
        if (text == null) return emptyMap()
        val names = runCatching { Json.decodeFromString(serializer, text) }.getOrNull() ?: return emptyMap()
        return buildMap {
            names.forEach { (key, name) ->
                LyricsSource.entries.firstOrNull { it.name == name }?.let { put(key, it) }
            }
        }
    }

    /**
     * The favourite's lyrics for a lookup nobody is watching: the stored copy, or else asked of that provider alone.
     * Null when the song has no favourite or it has nothing to give, so the caller does what it always does.
     */
    suspend fun lyrics(
        context: Context,
        songKey: String,
        title: String,
        artist: String,
        durationMs: Long,
        album: String?,
        /** The listener asked for this lookup (a download), rather than the app making it by itself. */
        asked: Boolean = false,
    ): LyricsRepository.Result? {
        val favorite = AppSettings.lyricsFavorites.value[songKey] ?: return null
        val kept = try {
            LyricsStore.variants(context, songKey).firstOrNull { it.provider == favorite }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
        if (kept != null) return kept.result
        if (if (asked) !Profiles.lyricsAllowed else !Profiles.lyricsAuto) return null
        return withTimeoutOrNull(TIMEOUT_MS) {
            try {
                LyricsRepository.lyrics(
                    videoId = songKey,
                    title = title,
                    artist = artist,
                    durationMs = durationMs,
                    album = album,
                    sources = setOf(favorite),
                    order = listOf(favorite),
                    prioritizeSyllableSync = false,
                )
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
        }
    }
}
