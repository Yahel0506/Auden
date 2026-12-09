package com.music.bitchord.data

import coil3.SingletonImageLoader
import coil3.intercept.Interceptor
import coil3.request.CachePolicy
import coil3.request.ErrorResult
import coil3.request.ImageResult
import coil3.request.SuccessResult
import com.music.bitchord.data.model.artworkAt

/**
 * A cover that was kept at another size stands in for the one asked for when that one cannot be fetched.
 *
 * A list row asks for its cover at 120 px and the player at 544 or more, and Coil keeps each size under its own address. A
 * song played once has the large one on disk, and its row, its playlist's mosaic and the library's grid ask for a small one that
 * was never fetched: with no connection they come back grey, although the picture is on the phone. This tries the sizes of the
 * same cover, largest first, that the disk cache does hold, reading them from disk alone, and Coil scales it down.
 *
 * Only after the request failed, and only for an address with sizes to try: everything else passes through untouched.
 */
class CachedArtworkFallback : Interceptor {
    override suspend fun intercept(chain: Interceptor.Chain): ImageResult {
        val result = chain.proceed()
        if (result !is ErrorResult) return result
        val request = chain.request
        val url = request.data as? String ?: return result
        if (!url.startsWith("http", ignoreCase = true)) return result
        val cache = SingletonImageLoader.get(request.context).diskCache ?: return result
        for (candidate in alternatives(url)) {
            val snapshot = cache.openSnapshot(candidate) ?: continue
            snapshot.close()
            val stored = chain.withRequest(
                request.newBuilder().data(candidate).networkCachePolicy(CachePolicy.DISABLED).build(),
            ).proceed()
            if (stored is SuccessResult) return stored
        }
        return result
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
