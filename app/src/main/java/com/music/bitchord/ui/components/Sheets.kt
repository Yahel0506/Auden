package com.music.bitchord.ui.components

import androidx.compose.foundation.layout.heightIn
import android.os.Build
import android.view.WindowManager
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.R
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.ui.components.backdrop.backdrops.LayerBackdrop
import com.music.bitchord.ui.components.backdrop.backdrops.layerBackdrop
import com.music.bitchord.ui.components.backdrop.backdrops.rememberLayerBackdrop
import com.music.bitchord.ui.icons.SfIcons
import dev.auden.connect.ui.activity
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.max
import kotlin.math.roundToInt

/*
 * The app's sheets, after Apple's guidelines (developer.apple.com/design/human-interface-guidelines/sheets). Two of them:
 *
 *  - [FullSheet]: up to the top of the screen and against its sides, plain grey with its contents in lighter blocks. For
 *    a list to go through, or a page of its own.
 *  - [FloatingSheet]: a pane of the alerts' glass that never touches the screen's edges, half the screen tall and, dragged
 *    or scrolled, most of it. For something short done over what is behind it. [FloatingSheetSurface] is the same without
 *    its window or its dim, for a sheet that leaves what is behind it in use (nonmodal).
 *
 * What they share, and what a new one must keep to:
 *  - The grabber on top; under it Close at the start, the title in the middle and Done at the end. Done never comes
 *    alone. In a flow of several steps Back takes Close's place: never the three together.
 *  - A swipe down closes them. With something unsaved it asks first; Close is the answer already, and doesn't.
 *  - One at a time. A question over one is an alert, not another sheet.
 *  - Closing plays the way out first: what closes a sheet goes through [animatedExit].
 */

/** The button at the end of a sheet's bar. With no [icon] it is its [label], in words. */
@Immutable
class SheetAction(
    val label: String,
    val icon: ImageVector? = SfIcons.Check,
    val enabled: Boolean = true,
    /** Whether the sheet goes with it: then it is done once the sheet is gone. */
    val closes: Boolean = true,
    /** At work: it shows a spinner for its words, and the sheet can be neither closed nor dragged away. */
    val busy: Boolean = false,
    /** Whether a menu comes out of it, as out of a ⋯. */
    val opensMenu: Boolean = false,
    val onClick: () -> Unit,
) {
    internal fun through(exit: (() -> Unit) -> Unit) =
        if (!closes) this else SheetAction(label, icon, enabled, busy = busy, opensMenu = opensMenu) { exit(onClick) }
}

/** What a sheet looks like as an alert over it sees it, recorded only while one does. */
@Stable
internal class SheetRecording(val backdrop: LayerBackdrop) {
    var readers by mutableIntStateOf(0)
}

internal val LocalSheetRecording = staticCompositionLocalOf<SheetRecording?> { null }

@Composable
private fun rememberSheetRecording(): SheetRecording {
    val backdrop = rememberLayerBackdrop()
    return remember(backdrop) { SheetRecording(backdrop) }
}

/** The plain sheet's grey, and that of the blocks on it. */
internal fun sheetColor(dark: Boolean) = if (dark) Color(0xFF111113) else Color(0xFFF2F2F7)
internal fun sheetBlockColor(dark: Boolean) = if (dark) Color(0xFF1E1E21) else Color.White

private val FULL_CORNER = 38.dp
internal val SHEET_BLOCK_CORNER = 26.dp

// ---- The full sheet ----

/** A finger on a full sheet: how far down it has it. */
@Stable
internal class FullSheetDrag {
    var px by mutableFloatStateOf(0f)
    var height by mutableFloatStateOf(0f)
    private var job: Job? = null

    /** Where the sheet is, [progress] of the way up. */
    fun offset(progress: Animatable<Float, AnimationVector1D>): Density.() -> IntOffset = {
        IntOffset(0, (((1f - progress.value.coerceIn(0f, 1f)) * height) + px.coerceAtLeast(0f)).roundToInt())
    }

    fun by(delta: Float) {
        job?.cancel()
        px = (px + delta).coerceAtLeast(0f)
    }

    fun release(scope: kotlinx.coroutines.CoroutineScope, velocity: Float, mayLeave: () -> Boolean, gone: suspend () -> Unit) {
        val leaves = (px > 140f || velocity > 1400f) && mayLeave()
        job?.cancel()
        job = scope.launch {
            val from = Animatable(px)
            if (leaves) {
                // On from where the finger left it, off the screen, at the speed it had; only then is it put away.
                from.animateTo(height, spring(dampingRatio = 1f, stiffness = 420f), velocity.coerceAtLeast(0f)) { px = value }
                gone()
            } else {
                from.animateTo(0f, spring(dampingRatio = 0.85f, stiffness = 500f)) { px = value }
            }
        }
    }
}

/**
 * The full sheet itself, over a dimmed page: [progress] of the way up, its [header] and what is on it dragging it away.
 * The account sheet is this within its page; [FullSheet] is this in a window of its own.
 */
@Composable
internal fun FullSheetSurface(
    progress: Animatable<Float, AnimationVector1D>,
    drag: FullSheetDrag,
    /** A tap beside the sheet. */
    onScrim: () -> Unit,
    /** It was dragged off the screen. */
    onGone: () -> Unit,
    header: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    mayLeave: () -> Boolean = { true },
    maxWidth: Dp = Dp.Unspecified,
    content: @Composable ColumnScope.() -> Unit,
) {
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val scope = rememberCoroutineScope()
    val currentGone by rememberUpdatedState(onGone)
    val currentMayLeave by rememberUpdatedState(mayLeave)
    val release: (Float) -> Unit = { velocity ->
        drag.release(scope, velocity, { currentMayLeave() }) {
            progress.snapTo(0f)
            drag.px = 0f
            currentGone()
        }
    }
    // What is on it scrolls first; pulled down past its top it takes the sheet along.
    val pulled = remember(drag) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (drag.px <= 0f || available.y >= 0f || source != NestedScrollSource.UserInput) return Offset.Zero
                val before = drag.px
                drag.by(available.y)
                return Offset(0f, drag.px - before)
            }

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (available.y <= 0f || source != NestedScrollSource.UserInput) return Offset.Zero
                drag.by(available.y)
                return Offset(0f, available.y)
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (drag.px <= 0f) return Velocity.Zero
                release(available.y)
                return available
            }
        }
    }
    Box(modifier.fillMaxSize()) {
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    alpha = progress.value.coerceIn(0f, 1f) * (1f - (drag.px / drag.height.coerceAtLeast(1f)).coerceIn(0f, 1f))
                }
                .background(Color.Black.copy(alpha = 0.42f))
                .clickable(indication = null, interactionSource = remember { MutableInteractionSource() }, onClick = onScrim),
        )
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .widthIn(max = maxWidth)
                .fillMaxSize()
                .statusBarsPadding()
                .padding(top = 12.dp)
                .onSizeChanged { drag.height = it.height.toFloat() }
                .offset(drag.offset(progress))
                .clip(RoundedCornerShape(topStart = FULL_CORNER, topEnd = FULL_CORNER))
                .background(sheetColor(dark))
                .clickable(indication = null, interactionSource = remember { MutableInteractionSource() }, onClick = {})
                .nestedScroll(pulled),
        ) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .draggable(
                        orientation = Orientation.Vertical,
                        state = rememberDraggableState { drag.by(it) },
                        onDragStopped = { velocity -> release(velocity) },
                    ),
            ) {
                header()
                SheetGrabber(Modifier.align(Alignment.TopCenter))
            }
            content()
        }
    }
}

/** A sheet up to the top of the screen, over everything: see the rules above. */
@Composable
fun FullSheet(
    onDismiss: () -> Unit,
    title: String,
    subtitle: String? = null,
    done: SheetAction? = null,
    /** In a further step of a flow: the way to the one before, in Close's place. */
    onBack: (() -> Unit)? = null,
    /** Whether closing would lose something: a swipe, a tap beside it or the back gesture then asks. */
    unsaved: Boolean = false,
    /** Holds a browser: made only once the sheet is up, or it lays out at no height, and never recorded, or it is blank. */
    web: Boolean = false,
    /** In the sheet's window but not on the sheet: what is drawn over it and takes its glass from its recording. */
    over: @Composable () -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    val still by AppSettings.reduceAnimation.collectAsStateWithLifecycle()
    val leaving = rememberSheetLeaving(onDismiss, unsaved)
    SideEffect { leaving.locked = done?.busy == true }
    SheetWindow(onBack = leaving::request) {
        val scope = rememberCoroutineScope()
        val progress = remember { Animatable(0f) }
        val drag = remember { FullSheetDrag() }
        val recording = rememberSheetRecording().takeUnless { web }
        var up by remember { mutableStateOf(false) }
        leaving.play = { after ->
            scope.launch {
                if (still) progress.snapTo(0f) else progress.animateTo(0f, spring(1f, 420f, visibilityThreshold = 0.0005f))
                after()
            }
        }
        LaunchedEffect(Unit) {
            // The first frame is the heaviest: it sets off once that is over.
            withFrameNanos { }
            withFrameNanos { }
            if (still) progress.snapTo(1f) else progress.animateTo(1f, spring(1f, 300f, visibilityThreshold = 0.0005f))
            up = true
        }
        val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
        CompositionLocalProvider(LocalPopupExit provides leaving::exit, LocalSheetRecording provides recording) {
            FullSheetSurface(
                progress = progress,
                drag = drag,
                onScrim = leaving::request,
                onGone = onDismiss,
                mayLeave = leaving::mayLeave,
                maxWidth = 720.dp,
                modifier = Modifier.recorded(recording),
                header = {
                    SheetTheme(sheetColor(dark), sheetBlockColor(dark)) {
                        SheetBar(title, subtitle, onBack, leaving::close, done?.through(leaving::exit), glass = true)
                    }
                },
            ) {
                SheetTheme(sheetColor(dark), sheetBlockColor(dark)) {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .then(if (web) Modifier.navigationBarsPadding() else Modifier)
                            .imePadding(),
                    ) {
                        if (!web || up) {
                            content()
                        } else {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                        }
                    }
                }
            }
            over()
            leaving.Question()
        }
    }
}

// ---- The floating sheet ----

/** How far it keeps from the sides of the screen, whatever its height. */
private val FLOAT_MARGIN = 8.dp

/** A bar of buttons at the foot of the screen, and not the line of the gestures: the sheet stands over it. */
private val BUTTONS_BAR = 32.dp

/** A pane of glass floating over the page, that can be made taller: see the rules above. */
@Composable
fun FloatingSheet(
    onDismiss: () -> Unit,
    title: String,
    subtitle: String? = null,
    done: SheetAction? = null,
    onBack: (() -> Unit)? = null,
    /** Whether closing would lose something: a swipe, a tap beside it or the back gesture then asks. */
    unsaved: Boolean = false,
    /** False over something the glass can't see: a plain slab. */
    glass: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    val still by AppSettings.reduceAnimation.collectAsStateWithLifecycle()
    val leaving = rememberSheetLeaving(onDismiss, unsaved)
    SheetWindow(onBack = leaving::request) {
        val scope = rememberCoroutineScope()
        val detents = remember { SheetDetents(count = 2, start = 0, leaves = true, still = still) }
        val recording = rememberSheetRecording()
        val currentDismiss by rememberUpdatedState(onDismiss)
        SideEffect {
            detents.mayLeave = leaving::mayLeave
            detents.onRest = { if (it == 0) currentDismiss() }
        }
        leaving.play = { after ->
            detents.hold()
            scope.launch {
                detents.move(0)
                after()
            }
        }
        LaunchedEffect(Unit) {
            withFrameNanos { }
            withFrameNanos { }
            detents.go(scope, 1)
        }
        CompositionLocalProvider(LocalPopupExit provides leaving::exit, LocalSheetRecording provides recording) {
            Box(Modifier.fillMaxSize().recorded(recording)) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer { alpha = detents.at.coerceIn(0f, 1f) }
                        .background(SCRIM_COLOR)
                        .clickable(indication = null, interactionSource = remember { MutableInteractionSource() }, onClick = leaving::request),
                )
                FloatingSheetSurface(
                    detents = detents,
                    glass = glass,
                    header = { SheetBar(title, subtitle, onBack, leaving::close, done?.through(leaving::exit), glass = false) },
                    content = content,
                )
            }
            leaving.Question()
        }
    }
}

/**
 * The floating sheet itself. Drawn straight into a page it is nonmodal: what is round it is still touched, and it is seen
 * through its glass, so [LocalAppBackdrop] has to be a recording of the page without the sheet in it.
 *
 * With a [footer], what is always at hand, it has a height more, the first: [FOOTER_ALONE], of just that.
 */
@Composable
internal fun FloatingSheetSurface(
    detents: SheetDetents,
    header: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    glass: Boolean = true,
    /** What is left free over it at its tallest, under the status bar. */
    clearance: Dp = 0.dp,
    followsKeyboard: Boolean = true,
    footer: (@Composable () -> Unit)? = null,
    footerHeight: Dp = 0.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    val scope = rememberCoroutineScope()
    val dark = MaterialTheme.colorScheme.surface.luminance() <= 0.5f
    val corner = rememberFloatingCorner()
    val shape = remember(corner) {
        // The foot's corners run along the screen's own; the top's are a little tighter, as on the platform.
        val top = minOf(corner, 34.dp)
        RoundedCornerShape(topStart = top, topEnd = top, bottomStart = corner, bottomEnd = corner)
    }
    val ime = WindowInsets.ime
    val bars = WindowInsets.navigationBars
    val status = WindowInsets.statusBars
    val first = if (footer == null) 1 else 2
    val folded by remember(detents, first) { derivedStateOf { first == 2 && detents.at < 1.02f } }
    val scrolled = remember(detents, scope) { detents.scrolled(scope) }
    val rows = remember { intArrayOf(0) }

    SheetTheme(MaterialTheme.colorScheme.surface, MaterialTheme.colorScheme.onSurface.copy(alpha = if (dark) 0.10f else 0.06f)) {
        Layout(
            modifier = modifier.fillMaxSize(),
            content = {
                Box(if (glass && isGlassSupported()) Modifier.alertGlass(shape) else Modifier.background(MaterialTheme.colorScheme.surface, shape))
                Box(
                    Modifier
                        .clip(shape)
                        // What is between its contents is the sheet, not the page under it.
                        .clickable(indication = null, interactionSource = remember { MutableInteractionSource() }, onClick = {})
                        .draggable(
                            orientation = Orientation.Vertical,
                            state = rememberDraggableState { detents.drag(-it) },
                            onDragStopped = { velocity -> detents.release(scope, -velocity) },
                        )
                        .nestedScroll(scrolled),
                ) {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .then(if (folded) Modifier.clearAndSetSemantics { } else Modifier)
                            // Never laid out shorter than its first height: folded away it is covered, not squeezed.
                            .layout { measurable, constraints ->
                                val height = max(constraints.maxHeight, rows[0])
                                val placeable = measurable.measure(constraints.copy(minHeight = height, maxHeight = height))
                                layout(placeable.width, constraints.maxHeight) { placeable.place(0, 0) }
                            }
                            .graphicsLayer { if (first == 2) alpha = ((detents.at - 1f) * 1.6f - 0.6f).coerceIn(0f, 1f) }
                            .padding(bottom = footerHeight),
                    ) {
                        header()
                        content()
                    }
                    footer?.let { Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(footerHeight)) { it() } }
                    SheetGrabber(Modifier.align(Alignment.TopCenter)) { detents.next(scope) }
                }
            },
        ) { measurables, constraints ->
            val margin = FLOAT_MARGIN.roundToPx()
            val keyboard = if (followsKeyboard) ime.getBottom(this) else 0
            val bar = bars.getBottom(this)
            val rest = if (bar > BUTTONS_BAR.roundToPx()) bar + margin / 2 else margin
            val foot = if (keyboard > bar) keyboard + margin else rest
            val most = (constraints.maxHeight - foot - status.getTop(this) - margin - clearance.roundToPx()).coerceAtLeast(1)
            val half = (constraints.maxHeight * HALF).roundToInt().coerceAtMost(most)
            rows[0] = half
            detents.laidOut(
                if (first == 1) {
                    floatArrayOf(half.toFloat(), most.toFloat())
                } else {
                    val alone = (footerHeight + FOOTER_ALONE).toPx().coerceAtMost(half.toFloat())
                    floatArrayOf(alone, half.toFloat(), most.toFloat())
                },
                foot.toFloat(),
                rest.toFloat(),
            )
            val width = (constraints.maxWidth - 2 * margin).coerceAtMost(FLOAT_WIDEST.roundToPx())
            val height = detents.height().roundToInt()
            val size = Constraints.fixed(width, height)
            val placeables = measurables.map { it.measure(size) }
            layout(constraints.maxWidth, constraints.maxHeight) {
                val down = ((1f - detents.at).coerceAtLeast(0f) * (height + foot)).roundToInt()
                val at = IntOffset((constraints.maxWidth - width) / 2, constraints.maxHeight - foot - height + down)
                placeables.forEach { it.place(at) }
            }
        }
    }
}

private const val HALF = 0.5f
private val FLOAT_WIDEST = 560.dp

/** What is over the footer when the sheet is only that: the grabber's room. */
internal val FOOTER_ALONE = 18.dp

/** Concentric with the screen: its corner less the margin, where the screen tells of it. */
@Composable
private fun rememberFloatingCorner(): Dp {
    val view = LocalView.current
    val density = androidx.compose.ui.platform.LocalDensity.current
    val screen = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        view.rootWindowInsets?.getRoundedCorner(android.view.RoundedCorner.POSITION_BOTTOM_LEFT)?.radius
    } else {
        null
    }
    return if (screen == null || screen <= 0) 36.dp else with(density) { screen.toDp() - FLOAT_MARGIN }.coerceIn(30.dp, 48.dp)
}

// ---- What they share ----

private fun Modifier.recorded(recording: SheetRecording?): Modifier =
    if (recording != null && recording.readers > 0) layerBackdrop(recording.backdrop) else this

/** The theme's colours for what is on a sheet of [ground], with [block] for its blocks and fields. */
@Composable
private fun SheetTheme(ground: Color, block: Color, content: @Composable () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val ink = if (ground.luminance() < 0.5f) Color.White else Color.Black
    MaterialTheme(
        colorScheme = scheme.copy(
            background = ground,
            onBackground = ink,
            onSurface = ink,
            surfaceVariant = block,
            onSurfaceVariant = ink.copy(alpha = 0.6f),
            outline = ink.copy(alpha = 0.13f),
        ),
        typography = MaterialTheme.typography,
        shapes = MaterialTheme.shapes,
        content = content,
    )
}

/** The small bar that says it can be dragged. Tapped it goes through the sheet's heights, where it has more than one. */
@Composable
private fun SheetGrabber(modifier: Modifier = Modifier, onTap: (() -> Unit)? = null) {
    val label = stringResource(R.string.sheet_resize)
    Box(
        modifier
            .size(width = 72.dp, height = 18.dp)
            .then(
                if (onTap == null) {
                    Modifier
                } else {
                    Modifier
                        .clickable(indication = null, interactionSource = remember { MutableInteractionSource() }, role = Role.Button, onClick = onTap)
                        .semantics { contentDescription = label }
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(width = 36.dp, height = 5.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.28f)),
        )
    }
}

/** Close or Back at the start, the title in the middle, Done at the end. */
@Composable
internal fun SheetBar(
    title: String,
    subtitle: String?,
    onBack: (() -> Unit)?,
    onClose: () -> Unit,
    done: SheetAction?,
    /** Whether its buttons are glass: on the plain sheet, since glass has nothing to show on glass. */
    glass: Boolean,
) {
    Layout(
        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 10.dp),
        content = {
            if (onBack != null) {
                SheetButton(SheetAction(stringResource(R.string.back), SfIcons.ArrowBack, enabled = done?.busy != true, onClick = onBack), glass, prominent = false)
            } else {
                SheetButton(SheetAction(stringResource(R.string.close), SfIcons.Close, enabled = done?.busy != true, onClick = onClose), glass, prominent = false)
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    title,
                    modifier = Modifier.semantics { heading() },
                    fontSize = 17.sp,
                    lineHeight = 21.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                    maxLines = if (subtitle == null) 2 else 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (subtitle != null) {
                    Text(
                        subtitle,
                        fontSize = 12.sp,
                        lineHeight = 15.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (done != null) SheetButton(done, glass, prominent = true) else Box(Modifier)
        },
    ) { measurables, constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val start = measurables[0].measure(loose)
        val end = measurables[2].measure(loose)
        val gap = 10.dp.roundToPx()
        val from = start.width + gap
        val to = constraints.maxWidth - (if (end.width > 0) end.width + gap else 0)
        val words = measurables[1].measure(loose.copy(maxWidth = (to - from).coerceAtLeast(0)))
        val height = max(start.height, max(end.height, words.height))
        layout(constraints.maxWidth, height) {
            start.placeRelative(0, (height - start.height) / 2)
            // In the middle of the sheet, and off it only as far as a long title must.
            val middle = ((constraints.maxWidth - words.width) / 2).coerceIn(from, max(from, to - words.width))
            words.placeRelative(middle, (height - words.height) / 2)
            end.placeRelative(constraints.maxWidth - end.width, (height - end.height) / 2)
        }
    }
}

@Composable
private fun SheetButton(action: SheetAction, glass: Boolean, prominent: Boolean) {
    val accent = accentColor()
    val filled = prominent && (action.enabled || action.busy)
    val ink = when {
        filled -> if (accent.luminance() > 0.55f) Color.Black else Color.White
        else -> MaterialTheme.colorScheme.onSurface
    }
    Box(
        Modifier
            // Outermost: the whole button is what turns into the menu.
            .then(if (action.opensMenu) Modifier.menuAnchor() else Modifier)
            .then(if (action.enabled) Modifier.glassPress(CircleShape) else Modifier)
            .then(
                when {
                    filled -> Modifier.clip(CircleShape).background(accent)
                    glass -> Modifier.lightweightLiquidGlass(CircleShape, MaterialTheme.colorScheme.surfaceVariant)
                    else -> Modifier.clip(CircleShape).background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f))
                },
            )
            .clickable(enabled = action.enabled, role = Role.Button, onClick = action.onClick)
            .then(if (action.icon != null) Modifier.size(44.dp) else Modifier.heightIn(min = 44.dp).padding(horizontal = 16.dp)),
        contentAlignment = Alignment.Center,
    ) {
        // At work, the words keep their room under the spinner.
        val dimmed = Modifier.alpha(if (action.busy) 0f else if (action.enabled) 1f else 0.35f)
        if (action.icon != null) {
            Icon(action.icon, action.label, tint = ink, modifier = dimmed.size(18.dp))
        } else {
            Text(action.label, modifier = dimmed, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (action.busy) CircularProgressIndicator(Modifier.size(18.dp), color = ink, strokeWidth = 2.dp)
    }
}

/** The ways a sheet closes: at once, or asking first where something would be lost. */
@Stable
private class SheetLeaving {
    var onDismiss: () -> Unit = {}
    var unsaved = false

    /** While the sheet is at work nothing takes it away, and nothing is asked. */
    var locked = false

    /** Plays the way out, and then what it is given. */
    var play: (() -> Unit) -> Unit = { it() }
    private var going = false
    private var asking by mutableStateOf(false)

    fun exit(after: () -> Unit) {
        if (going) return
        going = true
        play(after)
    }

    fun close() = exit { onDismiss() }

    fun mayLeave(): Boolean {
        if (going || locked) return false
        if (unsaved) asking = true
        return !unsaved
    }

    fun request() {
        if (mayLeave()) close()
    }

    @Composable
    fun Question() {
        if (!asking) return
        GlassAlertDialog(
            onDismissRequest = { asking = false },
            title = { Text(stringResource(R.string.sheet_discard_title)) },
            text = { Text(stringResource(R.string.sheet_discard_message)) },
            confirmButton = {
                AlertTextButton(onClick = { asking = false; close() }) {
                    Text(stringResource(R.string.sheet_discard), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { AlertTextButton(onClick = { asking = false }) { Text(stringResource(R.string.sheet_keep_editing)) } },
        )
    }
}

@Composable
private fun rememberSheetLeaving(onDismiss: () -> Unit, unsaved: Boolean): SheetLeaving {
    val leaving = remember { SheetLeaving() }
    SideEffect {
        leaving.onDismiss = onDismiss
        leaving.unsaved = unsaved
    }
    return leaving
}

/** A window over everything, the player's too, that neither dims nor moves by itself: the sheet does both. */
@Composable
private fun SheetWindow(onBack: () -> Unit, content: @Composable () -> Unit) {
    OpenAlerts.Counted()
    val host = LocalContext.current.activity()?.window
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    Dialog(
        onDismissRequest = onBack,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false, dismissOnClickOutside = false),
    ) {
        val view = LocalView.current
        val window = (view.parent as? DialogWindowProvider)?.window
        DisposableEffect(window, dark) {
            if (window != null) {
                window.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
                window.setDimAmount(0f)
                window.setWindowAnimations(0)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) window.isNavigationBarContrastEnforced = false
                WindowCompat.getInsetsController(window, view).apply {
                    // The page is what is behind the clock; the sheet, what is behind the gestures' line.
                    isAppearanceLightStatusBars = host != null && WindowCompat.getInsetsController(host, host.decorView).isAppearanceLightStatusBars
                    isAppearanceLightNavigationBars = !dark
                }
            }
            onDispose { }
        }
        content()
    }
}

// ---- What goes on them ----

/** A block of a sheet: rows that belong together. */
@Composable
internal fun SheetBlock(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(RoundedCornerShape(SHEET_BLOCK_CORNER))
            .background(MaterialTheme.colorScheme.surfaceVariant),
        content = content,
    )
}

/** The same block a row at a time, for a list that is only made as it is scrolled: this is row [index] of [count]. */
@Composable
internal fun Modifier.sheetBlockRow(index: Int, count: Int): Modifier {
    val top = if (index == 0) SHEET_BLOCK_CORNER else 0.dp
    val bottom = if (index == count - 1) SHEET_BLOCK_CORNER else 0.dp
    return fillMaxWidth()
        .padding(horizontal = 16.dp)
        .clip(RoundedCornerShape(topStart = top, topEnd = top, bottomStart = bottom, bottomEnd = bottom))
        .background(MaterialTheme.colorScheme.surfaceVariant)
}

/** The line between two rows of a block, from [start] in. */
@Composable
internal fun SheetRule(start: Dp = 16.dp) {
    Box(
        Modifier
            .fillMaxWidth()
            .padding(start = start, end = 16.dp)
            .height(0.5.dp)
            .background(MaterialTheme.colorScheme.outline),
    )
}

/** What a block is of, over it. */
@Composable
internal fun SheetLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier = modifier.fillMaxWidth().padding(start = 32.dp, end = 32.dp, top = 20.dp, bottom = 8.dp),
        fontSize = 14.sp,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** A line of text where there would be rows. */
@Composable
internal fun SheetNote(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier = modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 20.dp),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
    )
}
