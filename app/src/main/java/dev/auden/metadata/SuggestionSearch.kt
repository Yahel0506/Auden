package dev.auden.metadata

import com.music.bitchord.data.YtMusicRepository
import com.music.bitchord.data.model.SearchFilter
import com.music.bitchord.data.model.SearchResult
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.artworkAt
import com.music.bitchord.data.sources.SourceRegistry
import dev.auden.profile.Profiles
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull

/** Asks the installed sources and YouTube Music what a song might really be called. */
object SuggestionSearch {

    private const val PER_SOURCE = 10
    private const val TIMEOUT_MS = 8_000L

    /** Empty offline, with covers and details online turned off, and for whichever source does not answer. */
    suspend fun matches(query: String): List<Song> = coroutineScope {
        if (query.isBlank() || !Profiles.answers.artworkOnline) return@coroutineScope emptyList()
        val youTube = async {
            answer {
                YtMusicRepository.search(query, SearchFilter.SONGS).getOrNull().orEmpty().mapNotNull {
                    when (it) {
                        is SearchResult.Track -> it.song
                        is SearchResult.TopTrack -> it.song
                        is SearchResult.Browse -> null
                    }
                }.take(PER_SOURCE)
            }
        }
        val sources = SourceRegistry.activeForPlayback().map { source ->
            async { answer { source.search(query, limit = PER_SOURCE) } }
        }
        (youTube.await() + sources.awaitAll().flatten())
            .distinctBy { listOf(it.title.lowercase(), it.artist.lowercase(), it.albumName.orEmpty().lowercase()) }
    }

    /**
     * Covers for what the listener typed, albums' first: the addresses, each picture once. Asked for by hand, so only a
     * missing connection stops it. The stills of videos are left out: they are not covers.
     */
    suspend fun covers(query: String): List<String> = coroutineScope {
        if (query.isBlank() || !Profiles.mayUseInternet) return@coroutineScope emptyList()
        val lists = listOf(SearchFilter.ALBUMS, SearchFilter.SONGS).map { filter ->
            async {
                answer {
                    YtMusicRepository.search(query, filter).getOrNull().orEmpty().map {
                        when (it) {
                            is SearchResult.Track -> it.song.thumbnailUrl
                            is SearchResult.TopTrack -> it.song.thumbnailUrl
                            is SearchResult.Browse -> it.item.thumbnailUrl
                        }
                    }
                }
            }
        } + SourceRegistry.activeForPlayback().map { source ->
            async { answer { source.search(query, limit = PER_SOURCE).map { it.thumbnailUrl } } }
        }
        distinctCovers(lists.awaitAll().flatten())
    }

    private suspend fun <T> answer(ask: suspend () -> List<T>): List<T> = withTimeoutOrNull(TIMEOUT_MS) {
        try {
            ask()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            emptyList()
        }
    }.orEmpty()
}

internal fun distinctCovers(urls: List<String?>): List<String> =
    urls.filterNotNull().filter { it.isNotBlank() && "ytimg.com/vi" !in it }.distinctBy { it.artworkAt(1000) }
