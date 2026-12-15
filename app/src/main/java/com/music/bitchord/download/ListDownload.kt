package com.music.bitchord.download

import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.isMatchMissing
import com.music.bitchord.data.model.isMatchPending

/**
 * Where the download of a whole list stands, for the button on a library list's page.
 *
 * Read off the songs themselves, not off a record of the tap: a list can be half on the device from earlier single
 * downloads, and a queue restored after a restart has no memory of who asked for it.
 */
data class ListDownload(
    val phase: Phase,
    /** How much of the list is on the device, 0..1, the songs still being fetched counted by how far each has come. */
    val progress: Float,
    /** The songs of the list that are queued or running now: what stopping the download calls off. */
    val inFlight: List<String>,
) {
    enum class Phase {
        /** Nothing in the list can be downloaded: it is all files already on the device, or rows with no match. */
        NONE,

        /** Some of it is still to fetch, and nothing is fetching. */
        IDLE,

        /** Songs are queued or running. */
        RUNNING,

        /** Every song that can be downloaded is. */
        DONE,
    }

    companion object {
        /**
         * [isLocalFile] says a song is a file already on the device (a linked local copy), which has nothing to fetch.
         * A song saved by Auden counts as downloaded whatever else is true of it, so a downloaded release's page, whose
         * rows are the files, reads as complete.
         */
        fun of(
            songs: List<Song>,
            saved: Map<String, String>,
            active: Map<String, DownloadState>,
            isLocalFile: (Song) -> Boolean = { false },
        ): ListDownload {
            val unique = songs.distinctBy { it.videoId }
            val done = unique.count { it.videoId in saved }
            val toFetch = unique.filter {
                it.videoId !in saved && it.localUri == null && !it.isMatchPending && !it.isMatchMissing && !isLocalFile(it)
            }
            val total = done + toFetch.size
            if (total == 0) return ListDownload(Phase.NONE, 0f, emptyList())
            val inFlight = toFetch.filter { active[it.videoId].let { s -> s is DownloadState.Queued || s is DownloadState.Running } }
            val partial = inFlight.sumOf { (active[it.videoId] as? DownloadState.Running)?.fraction?.toDouble() ?: 0.0 }
            val progress = ((done + partial) / total).toFloat().coerceIn(0f, 1f)
            val phase = when {
                inFlight.isNotEmpty() -> Phase.RUNNING
                toFetch.isEmpty() -> Phase.DONE
                else -> Phase.IDLE
            }
            return ListDownload(phase, progress, inFlight.map { it.videoId })
        }
    }
}
