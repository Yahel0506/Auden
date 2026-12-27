package com.music.bitchord.ui.components

import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.LocalContentColor
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.ui.components.backdrop.Backdrop
import com.music.bitchord.ui.components.backdrop.backdrops.SnapshotBackdrop
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/**
 * An alert's coming and going. What was pressed turns into it, and it goes back into that; one that came up on its own
 * grows a little where it is.
 *
 * Whoever owns the state an alert is shown from takes it away the instant that changes, so every way of closing it goes
 * through [exit]: it plays the way back and only then does what was asked.
 */
@Stable
internal class AlertMotion(val origin: AlertOrigin?) {
    val morph = LiquidMorph(closing = CLOSING)
    var open by mutableStateOf(true)
        private set

    /** What it comes out of, and on the way out what it goes into. */
    var place by mutableStateOf(origin?.from)
        private set
    private var after: (() -> Unit)? = null

    fun exit(after: () -> Unit) {
        if (!open) return
        this.after = after
        PressOrigin.leaveAlert(origin)
        open = false
    }

    suspend fun enter(still: Boolean) = when {
        still -> morph.fade(open = true)
        place == null -> morph.rise(open = true)
        else -> morph.open()
    }

    suspend fun leave(still: Boolean, home: MorphOrigin?) {
        if (!still && home != null && home !== place) {
            place = home
            // Laid out from there before it sets off, and the button out of its place and in its picture.
            withFrameNanos { }
            if (home.source != null) withFrameNanos { }
        }
        when {
            still -> morph.fade(open = false)
            home == null -> morph.rise(open = false)
            else -> morph.close({ home.source?.isThere != false }) { home.source?.takeIf { it.isBubble }?.let(MenuAnchor::giveBack) }
        }
        after?.invoke()
        after = null
        // What was asked did not take the alert away: it comes back.
        delay(120)
        open = true
    }

    private companion object {
        /** An alert's answer waits for it to be gone, so it goes faster than a menu does. */
        const val CLOSING = 0.6f
    }
}

/** Made where the alert is asked for: in a window of its own, what was pressed is not in it. */
@Composable
internal fun rememberAlertMotion(): AlertMotion {
    val view = LocalView.current
    return remember { AlertMotion(PressOrigin.latest(view)) }
}

/** The card of an alert in the middle of the screen, with the page dimmed behind it: see [AlertMotion]. */
@Composable
internal fun MorphAlert(
    motion: AlertMotion,
    onDismiss: () -> Unit,
    width: Dp,
    backdrop: Backdrop?,
    modifier: Modifier = Modifier,
    /** The view of the page it is over. */
    page: android.view.View = LocalView.current,
    scrim: Color = SCRIM_COLOR,
    frost: Modifier? = null,
    behind: Modifier = Modifier,
    /** The least it keeps from the sides of the screen. */
    margin: Dp = 0.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    OpenAlerts.Counted()
    val context = LocalContext.current
    val appReduceAnimation by AppSettings.reduceAnimation.collectAsStateWithLifecycle()
    val systemAnimationsOff = remember(context) {
        runCatching {
            Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
        }.getOrDefault(false)
    }
    val still = appReduceAnimation || systemAnimationsOff
    val open = motion.open
    val dismiss = { motion.exit(onDismiss) }
    BackHandler(onBack = dismiss)

    val source = motion.place?.source.takeIf { !still }
    if (source != null) {
        DisposableEffect(source) {
            MenuAnchor.take(source)
            onDispose { MenuAnchor.giveBack(source) }
        }
    }
    LaunchedEffect(open) {
        if (open) {
            // As a menu does: unseen until its first frame, the heaviest, is over and what its glass is over is in.
            withFrameNanos { }
            withFrameNanos { }
            (backdrop as? SnapshotBackdrop)?.let { taken ->
                withTimeoutOrNull(STILL_WAIT_MS) { snapshotFlow { taken.hasStill }.first { it } }
                withFrameNanos { }
                withFrameNanos { }
            }
            motion.enter(still)
        } else {
            motion.leave(still, motion.origin?.home(page))
        }
    }
    CompositionLocalProvider(LocalPopupExit provides motion::exit) {
        MorphPanel(
            morph = motion.morph,
            open = open,
            origin = motion.place?.let { if (still) MorphOrigin(it.button) else it },
            onDismiss = dismiss,
            backdrop = backdrop,
            frost = frost,
            fill = MaterialTheme.colorScheme.surface,
            rim = iosMenuColors().rim,
            scrim = scrim,
            corner = ALERT_CORNER,
            kind = FlexKind.Control,
            blurs = !still,
            behind = behind,
            modifier = modifier.semantics { this[PressOrigin.OverPage] = Unit },
            place = { screen, button, measure ->
                val across = width.roundToPx().coerceAtMost(screen.width - 2 * margin.roundToPx())
                val size = measure(Constraints(minWidth = across, maxWidth = across, maxHeight = screen.height))
                MorphPlace(
                    IntOffset((screen.width - size.width) / 2, (screen.height - size.height) / 2),
                    hangs = if (button != null && button.center.y > screen.height / 2f) 1f else 0f,
                )
            },
        ) {
            CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
                Column(Modifier.padding(bottom = ALERT_ACTIONS_BOTTOM), content = content)
            }
        }
    }
}

/** An answer of a [GlassAlertDialog]: it does what it is for once the alert has gone. It is all of its capsule. */
@Composable
internal fun AlertTextButton(onClick: () -> Unit, enabled: Boolean = true, content: @Composable RowScope.() -> Unit) =
    TextButton(onClick = animatedExit(onClick), enabled = enabled, modifier = Modifier.alertAnswer(), content = content)

/** What makes a button of an alert the whole of the capsule it is drawn on, and not only the width of its words. */
internal fun Modifier.alertAnswer(): Modifier = fillMaxWidth().heightIn(min = 44.dp)
