package dev.auden.library.folder

import android.content.Context
import com.music.bitchord.data.lyrics.EmbeddedLyrics
import com.music.bitchord.data.lyrics.LyricLine

/** The lyrics that came with a file of the device: the file beside it in its folder, else the ones in its own tags. */
object LocalLyrics {
    suspend fun of(context: Context, uri: String, title: String, artist: String): List<LyricLine>? =
        SongFolder.lyricsFor(context, uri, title, artist)?.let { FolderLyrics.lines(SongFolder.read(context, it)) }
            ?: EmbeddedLyrics.forUri(context, uri)
}
