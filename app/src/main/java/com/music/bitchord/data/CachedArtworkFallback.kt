package com.music.bitchord.data

import coil3.SingletonImageLoader
import coil3.intercept.Interceptor
import coil3.request.CachePolicy
import coil3.request.ErrorResult
import coil3.request.ImageResult
import coil3.request.SuccessResult
import dev.auden.offline.OfflineMode
import com.music.bitchord.data.model.artworkAt

/**
 * A cover that was kept at another size stands in for the one asked for when that one cannot be fetched.
 *
 * A list row asks for its cover at 120 px and the player at 544 or more, and Coil keeps each size under its own address. A
 * song played once has the large one on disk, and its row, its playlist's mosaic and the library's grid ask for a small one that
 * was never fetched: with no connection they come back grey, although the picture is on the phone. This tries the sizes of the
 * same cover, largest first, that the disk cache does hold, reading them from disk alone, and Coil scales it down.
 *
 * With no connection the disk is read first, without asking the network; otherwise only after the request failed. Anything that
 * is not a web address passes through untouched.
 */
class CachedArtworkFallback : Interceptor {
    override suspend fun intercept(chain: Interceptor.Chain): ImageResult {
        val request = chain.request
        val url = request.data as? String
        val http = url != null && url.startsWith("http", ignoreCase = true)
        // No connection: nothing to ask the network, and no timeout to wait out. The picture is read from disk, stale or not.
        if (http && OfflineMode.disconnected.value) {
            fromDisk(chain, url!!, withSelf = true)?.let { return it }
        }
        val result = chain.proceed()
        if (result !is ErrorResult || !http) return result
        return fromDisk(chain, url!!, withSelf = true) ?: result
    }

    /**
     * The cover as the disk cache holds it: this address first (its entry may be past the server's max-age, which a covers' CDN
     * sets to a day, and a stale entry is only served when the network is not asked), then the same cover at the other sizes.
     */
    private suspend fun fromDisk(chain: Interceptor.Chain, url: String, withSelf: Boolean): ImageResult? {
        val request = chain.request
        val cache = SingletonImageLoader.get(request.context).diskCache ?: return null
        val candidates = if (withSelf) listOf(url) + alternatives(url) else alternatives(url)
        for (candidate in candidates) {
            val snapshot = cache.openSnapshot(candidate) ?: continue
            snapshot.close()
            val stored = chain.withRequest(
                request.newBuilder().data(candidate).networkCachePolicy(CachePolicy.DISABLED).build(),
            ).proceed()
            if (stored is SuccessResult) return stored
        }
        return null
    }

    internal companion object {
        private val SIZES = listOf(1200, 720, 544, 512, 360, 300, 226, 200, 160, 120, 100, 64, 60)
        private val YOUTUBE_RENDITIONS = listOf("maxresdefault", "sddefault", "hq720", "hqdefault", "mqdefault", "default")
        private val YOUTUBE_NAME = Regex("/(default|mqdefault|hqdefault|sddefault|hq720|maxresdefault)\\.([a-zA-Z0-9]+)")

        /** The same cover at the other sizes it is served in, the address asked for left out. */
        internal fun alternatives(url: String): List<String> {
            val out = LinkedHashSet<String>()
            SIZES.forEach { px -> url.artworkAt(px)?.let(out::add) }
            YOUTUBE_NAME.find(url)?.let { match ->
                YOUTUBE_RENDITIONS.forEach { name ->
                    out += url.replaceRange(match.groups[1]!!.range, name)
                }
            }
            out.remove(url)
            return out.toList()
        }
    }
}
