package dev.auden.library.links

import com.music.bitchord.data.model.Song
import com.music.bitchord.download.SavedSongMetadata
import dev.auden.library.SongIdentity

/**
 * Whether two catalogue entries are the same audio: the single and the album version of one song, which have their own ids,
 * covers and release dates but are one recording.
 *
 * The question [SongIdentity.same] answers for any two rows, asked more strictly where it is about the app's own downloads:
 * both runtimes must be known and agree, so a file is only ever offered as another version of a song when the lengths bear it
 * out, never because one side left its length out. A live take, a remix or a sped-up copy has a title or a runtime of its own
 * and is not matched.
 */
internal object SameAudio {

    fun of(song: Song, download: SavedSongMetadata): Boolean {
        if (song.videoId.isBlank() || song.videoId == download.videoId) return false
        if (SongIdentity.seconds(song.durationText) == null || SongIdentity.seconds(download.durationText) == null) return false
        return SongIdentity.same(
            song,
            Song(
                videoId = download.videoId,
                title = download.title,
                artist = download.artist,
                thumbnailUrl = null,
                durationText = download.durationText,
                albumName = download.albumName,
            ),
        )
    }
}
