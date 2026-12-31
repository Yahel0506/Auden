package com.music.bitchord.playback

import android.content.Context
import com.music.bitchord.data.YtMusicRepository
import com.music.bitchord.data.listentogether.ListenTogether
import com.music.bitchord.data.model.SearchFilter
import com.music.bitchord.data.model.SearchResult
import com.music.bitchord.data.model.QueueTier
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.sources.SourceRegistry
import com.music.bitchord.data.sources.TrackMatcher
import com.music.bitchord.playback.QueueCoordinator.asQueueEntry
import dev.auden.autoplay.DeviceAutoplay
import dev.auden.autoplay.MoodEngine
import kotlinx.coroutines.CancellationException

/** Most AutoPlay-suggested tracks kept queued ahead of the current one at once. */
const val MAX_QUEUED_AUTOPLAY = 10

/**
 * Whether AutoPlay is on for the music this device is playing.
 *
 * In a party it is the party's setting and not this phone's: AutoPlay is shared
 * there, so one member's preference cannot be what decides. [localPreference] is
 * `AppSettings.autoplay` and applies everywhere else.
 *
 * Shared by the playback service and by every surface that draws the toggle,
 * because they went their own ways once and the result was a button that lied:
 * the player read the local preference while the service obeyed the party's, so
 * a listener could sit under "AutoPlay on" getting no suggestions at all, press
 * it, and watch the label stay exactly as it was.
 */
fun autoplayEnabledFor(party: ListenTogether.State, localPreference: Boolean): Boolean =
    if (party.inParty) party.playback.autoplayEnabled else localPreference

/**
 * The one device in a party that tops the queue up, or null if there is none.
 *
 * Everybody runs this over the same membership and gets the same answer, which
 * is what stops five phones appending five different sets of suggestions to one
 * queue. The host supplies while it is connected; otherwise the lowest member id
 * takes over, chosen for being stable rather than for meaning anything.
 *
 * Except in a party locked to its host, where there is no stand-in. The server
 * refuses a `queueAdd` from a listener outright — `host_only`, whatever the
 * listener believes it is doing — so electing one produced a control that was
 * always refused, an error on that listener's phone and suggestions for nobody.
 * Returning null instead lets AutoPlay wait for the host, which is what the
 * party's own policy already says should happen.
 */
fun autoplaySupplierId(party: ListenTogether.State): String? {
    if (!party.inParty) return null
    val host = party.members.firstOrNull { it.isHost && it.connected }?.memberId
    if (party.hostOnlyControl) return host
    return host ?: party.members.asSequence()
        .filter { it.connected }
        .minByOrNull { it.memberId }
        ?.memberId
}

/**
 * Whether AutoPlay should forget its last seed and try the current track again.
 *
 * A completed load normally leaves its seed behind to de-duplicate the several
 * player callbacks caused by one queue edit. If that edit leaves the current
 * track with nothing after it, however, the seed is no longer useful: keeping
 * it would make an enabled AutoPlay queue stay empty forever.
 */
fun autoplayQueueNeedsRefresh(
    enabled: Boolean,
    repeatAll: Boolean,
    currentIndex: Int,
    itemCount: Int,
    loadInProgress: Boolean,
): Boolean = enabled &&
    !repeatAll &&
    !loadInProgress &&
    currentIndex >= 0 &&
    currentIndex == itemCount - 1

/**
 * Finds the YouTube id that should seed AutoPlay for a song. Module tracks do not
 * carry YouTube ids, so they are matched on YouTube before the radio request.
 */
suspend fun youtubeSeedFor(song: Song): String? {
    if (SourceRegistry.parseTrackKey(song.videoId) == null) return song.videoId
    val target = TrackMatcher.targetOf(song)
    val query = TrackMatcher.queries(target).firstOrNull() ?: return null
    return YtMusicRepository.search(query, SearchFilter.SONGS)
        .getOrNull()
        ?.filterIsInstance<SearchResult.Track>()
        ?.map { it.song }
        ?.let { TrackMatcher.best(it, target) }
        ?.videoId
}

/**
 * Loads, de-duplicates and resolves one AutoPlay batch. The playback service is
 * the only caller for the AutoPlay toggle; the player UI's explicit radio start
 * uses this same helper for its initial station batch.
 */
suspend fun loadAutoplayTracks(
    context: Context,
    existing: List<Song>,
    seedSong: Song,
    limit: Int = MAX_QUEUED_AUTOPLAY,
    /** What is in the queue now, without the songs only suggested earlier: a chip of known songs repeats those. */
    queued: List<Song> = existing,
    /** The playing song and what follows it: with the device's own music these are what can never come again yet. */
    upcoming: List<Song> = queued,
): Result<List<Song>> {
    // With no source music (offline, or in Local) there is no station to ask for: the device's own songs play on.
    if (dev.auden.profile.Profiles.sourcesBlocked) {
        // A party plays what every member can fetch, which a file on this phone is not.
        if (ListenTogether.state.value.inParty) return Result.success(emptyList())
        val genre = AutoplayMood.selected.value?.takeIf(MoodEngine::isGenreChip)?.let(MoodEngine::genreOf)
        return try {
            Result.success(DeviceAutoplay.songs(context, seedSong, genre, existing, upcoming, limit).asAutoplayOf(seedSong))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
    val seed = youtubeSeedFor(seedSong) ?: return Result.success(emptyList())
    // A music video plays on with music videos, as YouTube Music does — unless
    // they would only be converted again, when the station's songs are the answer.
    val videos = seedSong.isVideo && seed == seedSong.videoId && !MusicOnlyPlayback.isActive()
    // The kind of songs the listener chose over the queue, from Auden's own engine; if it has nothing (or nothing
    // is chosen) the plain radio of the song: songs related to the one playing.
    val chosen = AutoplayMood.selected.value
    val own = if (chosen != null) {
        val leaveOut = if (chosen == "known") queued else existing
        runCatching { AutoplayMood.provider?.invoke(chosen, seedSong, leaveOut, limit) }.getOrNull().orEmpty()
    } else {
        emptyList()
    }
    // A genre is played as it is, even if short: its radio would be anything. Any other chip, when it has fewer songs
    // than the queue wants, is filled out with the song's own radio, so the queue is whole at once.
    val base = if (chosen == "known") queued else existing
    val picked = QueueBuilder.extend(base, own, limit)
    val extra = if (chosen != null && chosen.startsWith("genre:") && own.isNotEmpty()) {
        picked
    } else if (picked.size >= limit) {
        picked
    } else {
        val radio = YtMusicRepository.radio(seed, preferVideo = videos).getOrElse {
            if (picked.isEmpty()) return Result.failure(it) else emptyList()
        }
        picked + QueueBuilder.extend(existing + picked, radio, limit - picked.size, preferVideos = videos)
    }
    return Result.success(extra.asAutoplayOf(seedSong))
}

/** These songs as AutoPlay's entries of the queue [seedSong] is part of. */
private fun List<Song>.asAutoplayOf(seedSong: Song): List<Song> = map {
    it.copy(
        radioName = seedSong.radioName,
        playbackSource = seedSong.playbackSource,
        playbackSourceType = seedSong.playbackSourceType,
        playbackSourceId = seedSong.playbackSourceId,
    ).asQueueEntry(QueueTier.AUTOPLAY)
}
