package com.music.bitchord.download

import com.music.bitchord.data.model.Song
import java.text.Normalizer
import java.util.Locale

/** Lays an album's downloaded files over the album's own list of tracks. */
internal object CollectionTracklist {

    /**
     * [downloaded] — the files that are here — in the order of [tracks], the album's official list, with a row for
     * every track that has no file. A file the list does not name (a bonus track, a replaced upload) follows the
     * list, so nothing downloaded is lost from the page. With no [tracks] the files stand as they came.
     *
     * A file answers to a track by its id, else by its title, since one file can carry the id of a music video where
     * the album lists the catalogue track.
     */
    fun merge(downloaded: List<Song>, tracks: List<SavedTrack>): List<Song> {
        if (tracks.isEmpty()) return downloaded
        android.os.Trace.beginSection("CollectionTracklist.merge")
        try {
            return mergeOrdered(downloaded, tracks)
        } finally {
            android.os.Trace.endSection()
        }
    }

    internal fun mergeOrdered(downloaded: List<Song>, tracks: List<SavedTrack>): List<Song> {
        if (tracks.isEmpty()) return downloaded
        val used = HashSet<Song>()
        val byId = downloaded.associateBy { it.videoId }
        // Files by folded title, in their own order, each folded once; a track takes the first of its title still unused.
        val byTitle = HashMap<String, ArrayDeque<Song>>()
        for (file in downloaded) byTitle.getOrPut(fold(file.title)) { ArrayDeque() }.addLast(file)
        val merged = tracks.map { track ->
            val file = byId[track.videoId]?.takeIf { it !in used } ?: byTitle[fold(track.title)]?.let { queue ->
                while (queue.isNotEmpty() && queue.first() in used) queue.removeFirst()
                queue.firstOrNull()
            }
            if (file != null) {
                used += file
                file
            } else {
                Song(
                    videoId = track.videoId,
                    title = track.title,
                    artist = track.artist,
                    thumbnailUrl = track.thumbnailUrl,
                    durationText = track.durationText,
                    artistId = track.artistId,
                    albumId = track.albumId,
                    albumName = track.albumName,
                )
            }
        }
        return merged + downloaded.filter { it !in used }
    }

    private val MARKS = Regex("\\p{M}+")

    private fun fold(text: String): String =
        Normalizer.normalize(text, Normalizer.Form.NFD).replace(MARKS, "").lowercase(Locale.ROOT).trim()
}
