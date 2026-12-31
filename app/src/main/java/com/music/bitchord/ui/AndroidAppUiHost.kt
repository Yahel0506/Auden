package com.music.bitchord.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.data.AppleCatalogue
import com.music.bitchord.data.YtMusicRepository
import com.music.bitchord.data.canvas.AppleArtistArtRepository
import com.music.bitchord.data.canvas.CanvasArtwork
import com.music.bitchord.data.canvas.CanvasRepository
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.data.settings.LibraryViewType
import com.music.bitchord.data.model.Song
import com.music.bitchord.download.Downloads
import com.music.bitchord.playback.moveQueueEntryToUser

/** The shared pages' settings and downloads, answered from the phone's own stores. */
object AndroidAppUiHost : AppUiHost {
    override val swipeToPlayNext = AppSettings.swipeToPlayNext
    override val pinnedPlaylists = AppSettings.pinnedPlaylists
    override val librarySort = AppSettings.librarySort

    @Composable
    override fun downloadedIds(): Set<String> {
        val saved by Downloads.saved.collectAsStateWithLifecycle()
        return saved.keys
    }

    @Composable
    override fun isDownloaded(song: Song): Boolean {
        val saved by Downloads.saved.collectAsStateWithLifecycle()
        // Re-asked when the library index is rebuilt: a file may have appeared that is this song.
        val revision by dev.auden.library.links.LocalLinks.revision.collectAsStateWithLifecycle()
        // And when a download comes or goes: another version of this song may be the one that was downloaded.
        return song.videoId in saved || remember(song.videoId, revision, saved) { dev.auden.library.links.LocalLinks.has(song) }
    }

    override suspend fun moveQueueEntryToUser(index: Int, song: Song): Boolean =
        com.music.bitchord.playback.PlayerBinding.controller?.moveQueueEntryToUser(index, song) ?: false

    @Composable
    override fun QueueUndoNotice() {
        com.music.bitchord.ui.components.QueueUndoNoticeSlot()
    }

    override suspend fun releaseMotion(album: String, artist: String): CanvasArtwork? {
        if (!AppSettings.anyCanvas.value || album.isBlank() || artist.isBlank()) return null
        return CanvasRepository.canvasForAlbum(album, artist, deviceMusic = !dev.auden.profile.Profiles.usesSources)
    }

    /**
     * The clip the artist page plays, off the same proven Apple lookup — so
     * opening the artist from the card costs nothing more, and a card never
     * moves with somebody else's face. The YouTube page it is proved against is
     * fetched only when that lookup hasn't settled already.
     */
    override suspend fun artistMotion(browseId: String, artistName: String): CanvasArtwork? {
        if (!AppSettings.animatedCanvas.value) return null
        // A card in Local is about the device's music.
        if (!dev.auden.profile.Profiles.detailsOnline(deviceMusic = !dev.auden.profile.Profiles.usesSources)) return null
        val art = AppleArtistArtRepository.artFor(browseId, artistName) {
            YtMusicRepository.artistLanding(browseId).getOrNull()?.let(AppleCatalogue::titlesOf).orEmpty()
        }
        return art?.videoUrl?.let { CanvasArtwork(url = it) }
    }
}
