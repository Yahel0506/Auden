package com.music.bitchord.ui.components

import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.R
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.ui.icons.SfIcons
import dev.auden.profile.ModeRequest
import dev.auden.profile.MusicProfile
import dev.auden.profile.Profiles
import dev.auden.profile.modeRequest
import kotlin.math.hypot
import kotlin.math.max
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** The glyph a mode is known by, and how large it is drawn for the two to look the same size. */
internal val MusicProfile.glyph: ImageVector
    get() = if (this == MusicProfile.STREAMING) SfIcons.CloudFill else SfIcons.FolderFill

internal val MusicProfile.glyphScale: Float
    get() = if (this == MusicProfile.STREAMING) 1f else 0.92f

internal val MusicProfile.modeName: Int
    get() = if (this == MusicProfile.STREAMING) R.string.profile_streaming_mode else R.string.profile_local_mode

/**
 * The listener's change of mode, seen: the page's colour grows over the whole app from where it was asked for, the mode
 * is changed once nothing shows, and the cover dissolves over the app already made again. Every way to the other mode
 * goes through [request]; [ModeTransitionHost] draws it.
 */
internal object ModeTransition {
    class Run(target: MusicProfile, val origin: Offset) {
        var target by mutableStateOf(target)
    }

    var current by mutableStateOf<Run?>(null)
        private set

    private var hosts = 0

    /** [origin] is in window coordinates; unspecified is the middle of the window. */
    fun request(mode: MusicProfile, origin: Offset = Offset.Unspecified) {
        val run = current
        val step = modeRequest(mode, run?.target ?: Profiles.active.value, run != null)
        if (step == ModeRequest.NOTHING || !Profiles.mayChoose(mode)) return
        when {
            // Nothing to draw it on: the mode changes all the same.
            hosts == 0 -> Profiles.select(mode)
            step == ModeRequest.RETARGET -> run?.target = mode
            else -> current = Run(mode, origin)
        }
    }

    fun attach() {
        hosts++
    }

    fun detach() {
        hosts--
    }

    /** Leaves the app in the asked mode and uncovered, however [run] ended. */
    fun finish(run: Run) {
        if (current !== run) return
        runCatching { if (Profiles.active.value != run.target) Profiles.select(run.target) }
        current = null
    }
}

private const val HOLD_MILLIS = 220L
private const val GLYPH_DELAY_MILLIS = 140L
private const val LIMIT_MILLIS = 2_500L

/** Draws [ModeTransition] over everything it is placed above. Hosted once. */
@Composable
internal fun ModeTransitionHost() {
    DisposableEffect(Unit) {
        ModeTransition.attach()
        onDispose(ModeTransition::detach)
    }
    val run = ModeTransition.current ?: return
    val context = LocalContext.current
    val appReduce by AppSettings.reduceAnimation.collectAsStateWithLifecycle()
    val still = appReduce || remember(context) {
        runCatching { Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }
            .getOrDefault(false)
    }
    val grow = remember(run) { Animatable(if (still) 1f else 0f) }
    val veil = remember(run) { Animatable(if (still) 0f else 1f) }
    val glyph = remember(run) { Animatable(if (still) 1f else 0f) }

    LaunchedEffect(run) {
        try {
            withTimeoutOrNull(LIMIT_MILLIS) {
                if (still) {
                    veil.animateTo(1f, spring(dampingRatio = 1f, stiffness = 400f))
                } else {
                    launch {
                        delay(GLYPH_DELAY_MILLIS)
                        glyph.animateTo(1f, spring(dampingRatio = 1f, stiffness = 300f))
                    }
                    grow.animateTo(1f, spring(dampingRatio = 1f, stiffness = 400f, visibilityThreshold = 0.002f))
                }
                Profiles.select(run.target)
                // The lists are made again under the cover, not while it lifts.
                withFrameNanos {}
                withFrameNanos {}
                delay(HOLD_MILLIS)
                veil.animateTo(0f, spring(dampingRatio = 1f, stiffness = 300f, visibilityThreshold = 0.01f))
            }
        } finally {
            ModeTransition.finish(run)
        }
    }

    BackHandler {}
    val background = MaterialTheme.colorScheme.background
    val corner = remember(run) { floatArrayOf(0f, 0f) }
    Box(
        Modifier
            .fillMaxSize()
            .onGloballyPositioned {
                val at = it.positionInWindow()
                corner[0] = at.x
                corner[1] = at.y
            }
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) awaitPointerEvent().changes.forEach { it.consume() }
                }
            }
            .graphicsLayer { alpha = veil.value },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val from = if (run.origin.isSpecified) run.origin - Offset(corner[0], corner[1]) else center
            val reach = hypot(max(from.x, size.width - from.x), max(from.y, size.height - from.y))
            drawCircle(background, radius = reach * grow.value, center = from)
        }
        val mode = run.target
        Column(
            Modifier.graphicsLayer {
                alpha = glyph.value.coerceIn(0f, 1f)
                scaleX = 0.86f + 0.14f * glyph.value
                scaleY = scaleX
            },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Icon(mode.glyph, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(88.dp * mode.glyphScale))
            Text(stringResource(mode.modeName), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onBackground)
        }
    }
}
