package dev.auden.library

import android.content.Context
import androidx.room.withTransaction
import com.music.bitchord.data.model.ShelfItem
import dev.auden.library.db.AudenDb
import dev.auden.library.db.FollowedArtistEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/**
 * The artists (and podcast shows) followed in Auden, as cards for the Library's sections, newest first.
 *
 * Following is Auden's own and needs no account of any kind: [follow] writes the library's table whether or not
 * anyone is signed in to YouTube Music or Spotify. What a service held (its follows, brought over with "Transfer
 * your music") only left a hidden hint in the row (`originService` / `originId`) and shows no mark of where it came
 * from. The card opens the artist's page when it has one on YouTube Music; one only known by its Spotify id is
 * listed by name and has nothing to open.
 */
object FollowedArtists {
    fun items(context: Context): Flow<List<ShelfItem>> =
        AudenDb.get(context.applicationContext).origins().observeArtists().map { rows -> rows.map(::card) }

    /** The ids followed now (a row's [FollowedArtistEntity.id], and the id it was followed under on its service). */
    fun followedIds(context: Context): Flow<Set<String>> =
        AudenDb.get(context.applicationContext).origins().observeArtists().map { rows ->
            rows.flatMapTo(HashSet()) { listOfNotNull(it.id, it.originId) }
        }

    /** Follows the artist [id] (a YouTube Music channel id) — no account needed. Following again keeps the first date. */
    suspend fun follow(context: Context, id: String, name: String, thumbnailUrl: String?) = withContext(Dispatchers.IO) {
        AudenDb.get(context.applicationContext).origins().followAll(
            listOf(FollowedArtistEntity(id = id, name = name, thumb = thumbnailUrl, originService = null, originId = null)),
        )
        Unit
    }

    suspend fun unfollow(context: Context, id: String) = withContext(Dispatchers.IO) {
        val dao = AudenDb.get(context.applicationContext).origins()
        // Whichever row stands for this artist: under its own id, or under the id a service knew it by.
        dao.artists().filter { it.id == id || it.originId == id }.forEach { dao.unfollow(it.id) }
    }

    /** Every row, for a sync with linked devices. */
    internal suspend fun all(context: Context): List<FollowedArtistEntity> = withContext(Dispatchers.IO) {
        AudenDb.get(context.applicationContext).origins().artists()
    }

    /** A linked device's changes: [follow] replaces the rows of the same ids, [unfollow] takes out exactly those ids. */
    internal suspend fun applySync(context: Context, follow: List<FollowedArtistEntity>, unfollow: List<String>) =
        withContext(Dispatchers.IO) {
            val database = AudenDb.get(context.applicationContext)
            database.withTransaction {
                if (follow.isNotEmpty()) database.origins().putArtists(follow)
                unfollow.forEach { database.origins().unfollow(it) }
            }
        }

    internal fun card(artist: FollowedArtistEntity) = ShelfItem(
        title = artist.name,
        subtitle = "",
        thumbnailUrl = artist.thumb,
        videoId = null,
        browseId = artist.id.takeUnless { it.contains(":artist:") },
        // A followed show (MPSP…) shares the table but is not an artist.
        isArtist = !artist.id.startsWith("MPSP"),
        addedAt = artist.addedAt,
    )
}
