package dev.auden.ytmusic

import com.music.bitchord.data.YtMusicRepository
import com.music.bitchord.data.model.LibraryPage
import com.music.bitchord.data.model.ShelfItem
import com.music.bitchord.data.model.UiState
import dev.auden.library.PlaylistOrigin
import dev.auden.library.Service

/**
 * What the YouTube Music account's library holds, for Auden's own Library to list among what is its own when the
 * listener asks for it (YouTube Music's options; off as it comes). It is read live and nothing of it is kept.
 */
data class YtMusicLibrary(
    val playlists: List<ShelfItem> = emptyList(),
    val albums: List<ShelfItem> = emptyList(),
    val artists: List<ShelfItem> = emptyList(),
    val podcasts: List<ShelfItem> = emptyList(),
) {
    companion object {
        val NONE = YtMusicLibrary()

        /**
         * The account's [state], without what the Library already has: [held] are the ids its lists are here under or
         * were copied from, whatever form each is in.
         */
        fun of(state: UiState<LibraryPage>, held: Collection<String?>): YtMusicLibrary {
            val page = (state as? UiState.Success)?.data ?: return NONE
            val here = held.mapNotNullTo(HashSet()) { remoteId(it) }
            fun shelf(title: String) = page.shelves.firstOrNull { it.title == title }?.items.orEmpty()
                .filter { it.browseId?.isNotBlank() == true }
            fun lists(title: String) = shelf(title).filter { remoteId(it.browseId) !in here }
            return YtMusicLibrary(
                // Liked Music has its own place in the section; a feed or a channel is not a list.
                playlists = lists(YtMusicRepository.PLAYLISTS_SHELF).filterNot { item ->
                    val id = remoteId(item.browseId).orEmpty()
                    id == "LM" || id.startsWith("FE") || id.startsWith("UC")
                },
                albums = lists("Albums"),
                // The artists with songs saved in it and those subscribed to are one section here.
                artists = (shelf("Subscriptions") + shelf("Artists")).distinctBy { it.title.trim().lowercase() }.map { it.copy(isArtist = true) },
                podcasts = shelf("Podcasts"),
            )
        }

        private fun remoteId(id: String?): String? =
            PlaylistOrigin.of(id)?.takeIf { it.service == Service.YT_MUSIC }?.remoteId ?: id
    }
}
