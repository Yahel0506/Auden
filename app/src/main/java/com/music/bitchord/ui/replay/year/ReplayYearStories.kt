package com.music.bitchord.ui.replay.year

import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.first
import com.music.bitchord.ui.haptics.Haptic
import com.music.bitchord.ui.haptics.rememberHaptics
import android.content.Context
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.IosShare
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.derivedStateOf
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.offset
import com.music.bitchord.ui.components.AppAccent
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.R
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.ui.player.MeshGradientBackground
import com.music.bitchord.ui.player.rememberArtworkColors
import com.music.bitchord.ui.replay.rotated
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs

/**
 * The Replay year story: the year told as a run of loud, animated cards, each scored with the best part of a song that
 * belongs to it.
 *
 * Full screen, and told by scrolling: the cards are pages of a vertical pager, and only their content moves. Behind
 * them is one backdrop of liquid chrome ([ReplayBackdrop]), filmed once by the app ([ReplayBackdropFilm]) in the colours
 * of each card's picture: it stays put through the scroll, and once the next card has come to rest it flows into that
 * card's shape and colours in a short clip. A card plays its scene when it has settled, and when
 * that is over an arrow at the foot invites the next swipe. Nothing advances on its own.
 *
 * The one clock per card ([SlideClock]) drives every animation on it, so the audio, the scene and the haptics keep
 * together.
 */
@Composable
fun ReplayYearStories(
    year: ReplayYear,
    onClose: () -> Unit,
    /** Shares the card on screen, as its nearest card in the ordinary Replay. */
    onShare: (YearSlide) -> Unit,
    /** Holds everything while something (the share sheet) is up in front. */
    paused: Boolean = false,
    /** The listener's first name, for the card that asks if they are ready. */
    listener: String? = null,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val slides = year.slides
    val reduceMotion by AppSettings.reduceAnimation.collectAsStateWithLifecycle()

    val pager = androidx.compose.foundation.pager.rememberPagerState(pageCount = { slides.size })
    // The card at rest: the one that plays. While a swipe is under way it is still the one being left.
    val index = pager.settledPage
    var loaded by remember { mutableStateOf(false) }
    // The backdrop, filmed in the background since Home first had the year (see [ReplayBackdropFilms]); if it is not
    // finished yet, the story waits on its "building" screen until it is.
    val film = remember(year) { ReplayBackdropFilms.forYear(context, year) }
    val ready = loaded && film.done
    var muted by remember { mutableStateOf(readMuted(context)) }
    // Keyed by the card, so a card begins at zero in the same frame it settles — there is no frame of it finished.
    var progress by remember(index) { mutableFloatStateOf(0f) }

    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val onScreen by lifecycle.currentStateFlow.collectAsState()
    val hidden = !onScreen.isAtLeast(Lifecycle.State.STARTED)

    // ── The soundtrack ──
    val player = remember { YearClipPlayer(context.applicationContext, scope) }
    DisposableEffect(player) { onDispose { player.release() } }
    LaunchedEffect(muted) { player.muted = muted }
    val starts = remember { mutableStateMapOf<String, BestPartStart>() }

    LaunchedEffect(year) {
        val songs = slides.mapNotNull { year.clips[it] }.distinctBy { it.videoId }
        val gate = Semaphore(LOOKUPS_AT_ONCE)
        songs.forEach { song ->
            BestParts.known(song.videoId)?.let { starts[song.videoId] = it }
            launch {
                if (song.videoId in starts) return@launch
                gate.withPermit { starts[song.videoId] = BestParts.startFor(context.applicationContext, song) }
            }
        }
        val first = year.clips[slides.first()]
        val began = System.currentTimeMillis()
        withTimeoutOrNull(BUILD_MAX_MS) {
            while (first != null && first.videoId !in starts) delay(50)
        }
        clipOf(player, first, starts, slides.first())?.let(player::prime)
        delay((BUILD_MIN_MS - (System.currentTimeMillis() - began)).coerceAtLeast(0))
        loaded = true
    }

    val slide = slides[index.coerceIn(0, slides.lastIndex)]

    // A stretch of cards on one song keeps it playing: the song only changes, and the next one is only readied, where
    // the stretch does.
    var playingId by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(index, ready) {
        if (!ready) return@LaunchedEffect
        val song = year.clips[slide]
        if (song != null && song.videoId != playingId && slide.revealsSong) {
            // A song's place: what was playing carries on through the search, the place's song is readied, and it comes
            // in at its chorus the moment the song is shown.
            val cue = clipOf(player, song, starts, slide, atChorus = true)
            player.prime(cue)
            snapshotFlow { progress * PAGE_MS >= slide.revealAtMs - CUE_LEAD_MS }.first { it }
            playingId = song.videoId
            player.play(cue)
            return@LaunchedEffect
        }
        if (song == null || song.videoId != playingId) {
            playingId = song?.videoId
            player.play(clipOf(player, song, starts, slide))
        }
        val nextChange = slides.drop(index + 1).firstOrNull { year.clips[it]?.videoId != playingId } ?: return@LaunchedEffect
        if (slides.indexOf(nextChange) == index + 1 && !nextChange.revealsSong) {
            delay(PRIME_AFTER_MS)
            player.prime(clipOf(player, year.clips[nextChange], starts, nextChange))
        }
    }
    LaunchedEffect(paused, hidden) { player.hold(paused || hidden) }

    val beats = remember(index) { HapticBeats() }
    val haptics = rememberHaptics()
    LaunchedEffect(index, ready, beats) {
        if (!ready) return@LaunchedEffect
        var last = -1f
        snapshotFlow { progress * PAGE_MS }.collect { now ->
            val hit = beats.strongestBetween(last, now)
            last = now
            if (hit != null && !(reduceMotion && hit == Haptic.Tick)) haptics.play(hit)
        }
    }

    // A card runs its scene once and then holds, finished, until the next swipe: nothing moves on to the next card by itself.
    LaunchedEffect(index, paused, hidden, ready) {
        if (!ready || paused || hidden) return@LaunchedEffect
        val remaining = ((1f - progress) * PAGE_MS).toInt().coerceAtLeast(0)
        animate(progress, 1f, animationSpec = tween(remaining, easing = LinearEasing)) { value, _ -> progress = value }
    }


    // The arrow is up once the card's own scene has landed and settled, on every card but the last.
    val hintAt = slide.revealAtMs + SCENE_SETTLE_MS
    val hint by remember(index) { derivedStateOf { index < slides.lastIndex && progress * PAGE_MS >= hintAt } }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color(0xFF17171A)),
    ) {
        // Swaying gently at rest, a step's clip as the next card settles; all of it filmed beforehand, nothing drawn live.
        ReplayBackdrop(film, index, reduceMotion, running = !paused && !hidden, modifier = Modifier.fillMaxSize())

        // The cards run edge to edge, under the bars; each one keeps its own words clear of them.
        if (ready) {
            androidx.compose.foundation.pager.VerticalPager(
                state = pager,
                modifier = Modifier.fillMaxSize(),
                beyondViewportPageCount = 0,
                key = { slides[it].ordinal },
            ) { page ->
                val live = page == index
                val clock = remember(live, reduceMotion, beats) {
                    // The card at rest runs its clock; every other one waits at its first moment, so a card coming in
                    // is the empty start of its scene and plays once it has settled.
                    if (live) SlideClock({ progress * PAGE_MS }, reduceMotion, beats)
                    else SlideClock({ 0f }, reduceMotion)
                }
                Box(
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            // Not a slide. Most cards move only a little and dissolve into each other, the one leaving
                            // sinking back a touch. A card that fills the screen with a picture does not move at all:
                            // the camera goes through it — the one leaving grows past you as it fades, the one coming
                            // settles from a little far — so a picture is never seen dragged up the screen.
                            val offset = (pager.currentPage - page) + pager.currentPageOffsetFraction
                            val away = kotlin.math.abs(offset).coerceIn(0f, 1f)
                            if (slides[page] in FULL_SCREEN) {
                                translationY = offset * size.height
                                alpha = (1f - away * 1.6f).coerceIn(0f, 1f)
                                // Above the card at rest (offset > 0) it is the one leaving forward; below, the one coming.
                                // Between two songs' places it is a plain dissolve: the next one starts on the very
                                // frame the last one ended on.
                                val other = slides.getOrNull(if (offset > 0f) page + 1 else page - 1)
                                val songToSong = slides[page].revealsSong && other?.revealsSong == true
                                val s = when {
                                    songToSong -> 1f
                                    offset > 0f -> 1f + 0.12f * away
                                    else -> 1f - 0.08f * away
                                }
                                scaleX = s
                                scaleY = s
                            } else {
                                translationY = offset * size.height * 0.84f
                                alpha = (1f - away * 1.35f).coerceIn(0f, 1f)
                                val s = 1f - 0.06f * away
                                scaleX = s
                                scaleY = s
                            }
                        },
                ) {
                    androidx.compose.runtime.CompositionLocalProvider(LocalSlideClock provides clock, LocalListenerName provides listener) {
                        YearSlideContent(slides[page], year, paletteFor(year, slides[page]))
                    }
                }
            }
        }

        Box(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            if (!ready) {
                Building(progress = { if (loaded) film.progress else film.progress * 0.95f })
            }

            YearChrome(
                year = year.year,
                overall = { (pager.currentPage + pager.currentPageOffsetFraction) / slides.lastIndex.coerceAtLeast(1) },
                nowPlaying = year.clips[slide].takeIf { ready && !muted },
                muted = muted,
                onMute = {
                    muted = !muted
                    writeMuted(context, muted)
                },
                onClose = onClose,
            )

            if (ready) {
                SwipeHint(visible = hint, modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 14.dp))
                Box(
                    Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 20.dp, bottom = 18.dp)
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.18f))
                        .clickable { onShare(slide) },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.IosShare,
                        contentDescription = stringResource(R.string.share_my_replay),
                        tint = Color.White,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}

/**
 * A chevron pair at the foot that nods downward: the invitation to swipe. It fades in when the card's scene is over, and
 * its nod is a transform on a layer, so it costs no recomposition.
 */
@Composable
private fun SwipeHint(visible: Boolean, modifier: Modifier = Modifier) {
    val alpha by androidx.compose.animation.core.animateFloatAsState(
        if (visible) 1f else 0f,
        tween(500),
        label = "swipe-hint",
    )
    if (alpha <= 0.01f) return
    val nod = androidx.compose.animation.core.rememberInfiniteTransition(label = "swipe-nod")
    val shift by nod.animateFloat(
        0f, 1f,
        androidx.compose.animation.core.infiniteRepeatable(
            tween(1_100, easing = androidx.compose.animation.core.FastOutSlowInEasing),
            androidx.compose.animation.core.RepeatMode.Reverse,
        ),
        label = "swipe-nod-shift",
    )
    Column(
        modifier.graphicsLayer {
            this.alpha = alpha
            translationY = shift * 10.dp.toPx()
        },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = null, tint = Color.White.copy(alpha = 0.55f), modifier = Modifier.size(30.dp))
        Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = null, tint = Color.White, modifier = Modifier.size(30.dp).offset(y = (-14).dp))
    }
}

/**
 * The clip for [slide], started early enough that the chorus's first word lands
 * on the card's reveal. Its best part is whatever is known by now; a song still
 * being looked up starts at the fallback.
 */
private fun clipOf(
    player: YearClipPlayer,
    song: Song?,
    starts: Map<String, BestPartStart>,
    slide: YearSlide,
    /** Starting right on the chorus, for a song that comes in on its reveal rather than with its card. */
    atChorus: Boolean = false,
): YearClipPlayer.Clip? {
    song ?: return null
    val best = starts[song.videoId] ?: BestParts.known(song.videoId)
        ?: BestPartStart(BestPart.fallbackMs(0), BestPartStart.Source.FALLBACK)
    // The best part starts a quarter-second before its line is sung (see
    // BestPart.snap), so the word itself is at startMs + 250.
    val seek = if (atChorus) (best.startMs + SNAP_LEAD_MS - CUE_LEAD_MS).coerceAtLeast(0)
    else (best.startMs + SNAP_LEAD_MS - slide.revealAtMs).coerceAtLeast(0)
    return player.clipFor(song, seek)
}

/** While the story is being got ready: what it is doing, and a bar in the accent for how far along it is. */
@Composable
private fun Building(progress: () -> Float) {
    val accent = AppAccent.choice.collectAsStateWithLifecycle().value.color
    val shown by androidx.compose.animation.core.animateFloatAsState(progress(), tween(400), label = "building")
    Column(
        Modifier.fillMaxSize().padding(horizontal = 48.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            stringResource(R.string.replay_year_building),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.W800,
            color = Color.White,
        )
        Spacer(Modifier.height(22.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .height(4.dp)
                .clip(RoundedCornerShape(2.dp))
                .drawBehind {
                    drawRect(Color.White.copy(alpha = 0.18f))
                    drawRect(accent, size = androidx.compose.ui.geometry.Size(size.width * shown.coerceIn(0f, 1f), size.height))
                },
        )
        Spacer(Modifier.height(10.dp))
        Text(
            "${(shown * 100).toInt()}%",
            style = MaterialTheme.typography.bodyMedium,
            color = Color.White.copy(alpha = 0.6f),
        )
    }
}

/**
 * The cross, the progress segments, and the name — the Replay story's chrome,
 * with a mute button beside the cross since this one has a soundtrack.
 */
@Composable
private fun YearChrome(
    year: Int,
    /** How far through the whole run the story is, 0..1, read where it is drawn. */
    overall: () -> Float,
    muted: Boolean,
    onMute: () -> Unit,
    onClose: () -> Unit,
    /** The song playing under the card, shown under the bar in place of the name. */
    nowPlaying: Song? = null,
) {
    val accent = AppAccent.choice.collectAsStateWithLifecycle().value.color
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
        Spacer(Modifier.height(12.dp))
        // One bar for the whole run, in the listener's accent, redrawn as the scroll moves it and nothing else.
        Box(
            Modifier
                .fillMaxWidth()
                .height(4.dp)
                .clip(RoundedCornerShape(2.dp))
                .drawBehind {
                    drawRect(Color.White.copy(alpha = 0.22f))
                    drawRect(accent, size = androidx.compose.ui.geometry.Size(size.width * overall().coerceIn(0f, 1f), size.height))
                },
        )
        Spacer(Modifier.height(14.dp))
        // What is playing, and the story's two buttons on the same line.
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Box(Modifier.weight(1f)) {
                if (nowPlaying == null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "Replay ${year % 100}",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.W700,
                            color = Color.White,
                            modifier = Modifier.weight(1f),
                        )
                        Icon(
                            painter = painterResource(R.drawable.ic_logo),
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.9f),
                            modifier = Modifier.size(width = 26.dp, height = 17.dp),
                        )
                        Spacer(Modifier.width(7.dp))
                        Text(
                            text = "Auden",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.W700,
                            color = Color.White.copy(alpha = 0.9f),
                        )
                    }
                } else {
                    // What is playing under the card, changing with it.
                    androidx.compose.animation.Crossfade(nowPlaying, animationSpec = tween(450), label = "now-playing") { song ->
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                            com.music.bitchord.ui.replay.Cover(
                                url = song.thumbnailUrl,
                                fallbackText = song.title,
                                size = 36.dp,
                                shape = RoundedCornerShape(6.dp),
                                px = com.music.bitchord.data.model.ROW_ART_PX,
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    song.title,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.W700,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                )
                                Text(
                                    song.artist,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White.copy(alpha = 0.7f),
                                    maxLines = 1,
                                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.width(10.dp))
            Icon(
                imageVector = if (muted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                contentDescription = stringResource(if (muted) R.string.replay_year_unmute else R.string.replay_year_mute),
                tint = Color.White,
                modifier = Modifier.size(34.dp).clip(CircleShape).clickable(onClick = onMute).padding(5.dp),
            )
            Spacer(Modifier.width(6.dp))
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = stringResource(R.string.close_replay),
                tint = Color.White,
                modifier = Modifier.size(34.dp).clip(CircleShape).clickable(onClick = onClose).padding(5.dp),
            )
        }
    }
}

/** The same backdrop as the ordinary Replay story, card for card. */
@Composable
private fun YearBackdrop(slide: YearSlide, palette: com.music.bitchord.ui.player.MeshPalette) {
    MeshGradientBackground(palette = palette, trackKey = slide.name, animated = false)
    Box(
        Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    0.0f to Color.Black.copy(alpha = 0.45f),
                    0.35f to Color.Black.copy(alpha = 0.10f),
                    1.0f to Color.Black.copy(alpha = 0.34f),
                ),
            ),
    )
}

/** The picture [slide] shows, or the year's top song's when it has none: what its colours are taken from. */
internal fun pictureOf(year: ReplayYear, slide: YearSlide): String? = year.pictureOf(slide)

/** The colours [slide] is drawn in: its own picture's, as its backdrop's are. */
@Composable
private fun paletteFor(year: ReplayYear, slide: YearSlide): com.music.bitchord.ui.player.MeshPalette =
    rememberArtworkColors(pictureOf(year, slide))

/**
 * The card as a still, with only the Auden logo above its story content.
 */
@Composable
internal fun YearCardStill(year: ReplayYear, slide: YearSlide, film: ReplayBackdropFilm?, modifier: Modifier = Modifier) {
    val palette = paletteFor(year, slide)
    val clock = remember { SlideClock({ PAGE_MS }, reduceMotion = false) }
    val still = film?.stills?.get(year.slides.indexOf(slide))
    Box(
        modifier
            .background(Color(0xFF08080B))
            // The card is drawn the size of the picture, not the phone's screen: whatever bars the window has are not
            // part of it, so the card's own insets are nothing.
            .consumeWindowInsets(WindowInsets.systemBars),
    ) {
        if (still != null) {
            androidx.compose.foundation.Image(
                bitmap = still,
                contentDescription = null,
                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
        androidx.compose.runtime.CompositionLocalProvider(LocalSlideClock provides clock) {
            YearSlideContent(slide, year, palette)
        }
        Row(
            Modifier.fillMaxWidth().padding(top = 34.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_logo),
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(width = 28.dp, height = 32.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = "Auden",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.W800,
                color = Color.White,
            )
        }
    }
}

private fun prefs(context: Context) = context.getSharedPreferences("replay_year", Context.MODE_PRIVATE)

private fun readMuted(context: Context): Boolean =
    runCatching { prefs(context).getBoolean("muted", false) }.getOrDefault(false)

private fun writeMuted(context: Context, muted: Boolean) {
    runCatching { prefs(context).edit().putBoolean("muted", muted).apply() }
}

/** The cards whose picture fills the screen: they change by passing through, not by moving. */
private val FULL_SCREEN = setOf(
    YearSlide.ARTIST_THIRD, YearSlide.ARTIST_SECOND, YearSlide.ARTIST_REVEAL,
    YearSlide.SONG_THIRD, YearSlide.SONG_SECOND, YearSlide.SONG_REVEAL,
)

/** How long a card holds before moving on. About the length of a chorus. */
private const val PAGE_MS = 15_000f

/** The "building" screen shows at least this long, so it reads as a moment rather than a flicker… */
private const val BUILD_MIN_MS = 1_200L

/** …and never longer than this, whatever is still being looked up. */
private const val BUILD_MAX_MS = 2_500L

private const val LOOKUPS_AT_ONCE = 3
private const val PRIME_AFTER_MS = 1_200L

/** How far ahead of a song's reveal its clip is started, so its fade-in has the chorus arriving with the picture. */
private const val CUE_LEAD_MS = 250L
private const val SNAP_LEAD_MS = 250L
/** After a card's big moment lands, how long its scene takes to settle before the arrow invites the swipe. */
private const val SCENE_SETTLE_MS = 2_800L
