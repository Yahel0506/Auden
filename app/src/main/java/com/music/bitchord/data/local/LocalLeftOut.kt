package com.music.bitchord.data.local

import android.content.Context
import dev.auden.library.db.TrackEntity
import java.io.File

/**
 * The files on the device that the rules leave out, as the last scan found them. Their rows stay in the library, with
 * their likes, playlists and history; whoever draws from the library index asks here what not to offer. Kept on disk so
 * it is right from the start of the next process, before anything has scanned.
 */
object LocalLeftOut {
    private const val FILE = "local_left_out.txt"

    @Volatile private var held: Set<String>? = null

    fun uris(context: Context): Set<String> = held ?: synchronized(this) {
        held ?: runCatching { file(context).readLines().filterTo(HashSet()) { it.isNotBlank() } }
            .getOrDefault(emptySet<String>())
            .also { held = it }
    }

    @Synchronized
    fun publish(context: Context, uris: Set<String>) {
        if (uris == uris(context)) return
        held = uris
        runCatching { file(context).writeText(uris.joinToString("\n")) }
    }

    private fun file(context: Context) = File(context.applicationContext.filesDir, FILE)
}

/**
 * The library's rows as they are to be offered: a song that is only a left-out file is not there, and one that can also
 * be streamed is there without its file.
 */
fun List<TrackEntity>.withoutLeftOut(leftOut: Set<String>): List<TrackEntity> = if (leftOut.isEmpty()) {
    this
} else {
    mapNotNull { row ->
        when {
            row.localUri == null || row.localUri !in leftOut -> row
            row.videoId == null -> null
            else -> row.copy(localUri = null, path = null, folder = null)
        }
    }
}
