package com.music.bitchord.ui.components

import android.provider.Settings
import com.music.bitchord.ui.player.PlayerBackHandler
import com.music.bitchord.ui.player.additiveChrome
import com.music.bitchord.ui.components.backdrop.Backdrop
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.geometry.center
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.unit.IntOffset
import kotlin.math.min
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.ui.components.backdrop.backdrops.SnapshotBackdrop
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.roundToInt

/**
 * The colours of an iOS-style menu panel: a charcoal or frost slab with its
 * own label greys, rather than the theme's surface roles — the panel floats
 * over artwork as often as over a page, and the theme's containers were tuned
 * for neither.
 */
@Immutable
data class IosMenuColors(
    val dark: Boolean,
    val fill: Color,
    val rim: Color,
    val label: Color,
    val secondaryLabel: Color,
    val separator: Color,
    /** The rounded fill under the row a finger is on. */
    val pressed: Color,
)

private val DarkMenu = IosMenuColors(
    dark = true,
    fill = Color(0xFF1C1C1E),
    rim = Color.White.copy(alpha = 0.10f),
    // Below full strength for [additiveChrome], which both panels draw their
    // rows through here: solid white would stay solid white under it.
    label = Color.White.copy(alpha = 0.75f),
    secondaryLabel = Color.White.copy(alpha = 0.60f),
    separator = Color.White.copy(alpha = 0.10f),
    pressed = Color.White.copy(alpha = 0.10f),
)

/** [DarkMenu] with "Disable blend effects" on: the rows laid over the frost at full strength again. */
private val PlainDarkMenu = DarkMenu.copy(
    label = Color.White,
    secondaryLabel = Color.White.copy(alpha = 0.70f),
)

private val LightMenu = IosMenuColors(
    dark = false,
    fill = Color(0xFFF6F6F7),
    rim = Color.Black.copy(alpha = 0.06f),
    label = Color(0xFF1A1A1A),
    secondaryLabel = Color(0xFF1A1A1A).copy(alpha = 0.55f),
    separator = Color.Black.copy(alpha = 0.09f),
    pressed = Color.Black.copy(alpha = 0.07f),
)

/**
 * Whether the rows of the menu on screen are added onto its glass (the dark panels' way: a glyph or a label takes the
 * colour behind it). A menu that carries a picture — the audio output's cover — turns it off: added onto glass that is
 * itself bright and saturated, a picture comes out far too bright.
 */
val LocalMenuAdditive = compositionLocalOf { true }

/** The panel colours for the theme in force. */
@Composable
fun iosMenuColors(): IosMenuColors {
    val plain by AppSettings.disableBlendEffects.collectAsStateWithLifecycle()
    val additive = LocalMenuAdditive.current
    return when {
        MaterialTheme.colorScheme.background.luminance() >= 0.5f -> LightMenu
        plain || !additive -> PlainDarkMenu
        else -> DarkMenu
    }
}

/** The panel's silhouette: a large, continuously curved corner. */
val IosMenuShape: Shape = RoundedCornerShape(33.dp).continuous(com.music.bitchord.ui.components.SQUIRCLE_PILL_SMOOTHING)

/** Wide enough for "Remove from listening history" on one line or two. */
val IosMenuWidth = 256.dp

/**
 * Shadow, slab and rim — the menu's material, without its contents.
 *
 * [translucent] lets what is behind show through the slab, as iOS menus do.
 * Something behind has to be blurred for that to read as frost rather than as
 * a page seen through tinted glass, so it is only translucent when it can blur
 * what is under it, under the slab only and for as long as the panel is up:
 * [backdrop] — the player recorded live, blurred with the page's hue drawn up —
 * or else [hazeState], the page's own haze, which every page is a source of.
 *
 * "Reduce dynamic blur" turns the frost off and the slab opaque: an unblurred
 * page seen through it is exactly what the frost was there to prevent.
 */
@Composable
fun Modifier.iosMenuPanel(
    colors: IosMenuColors = iosMenuColors(),
    translucent: Boolean = false,
    backdrop: Backdrop? = null,
    hazeState: HazeState? = null,
    /** Paints the slab in this instead, as the held-item menu does to match its item's plate. */
    fillOverride: Color? = null,
    rimOverride: Color? = null,
    /** False where the caller casts [iosMenuShadow] itself, apart from the panel. */
    castsShadow: Boolean = true,
    /** How much harder than usual the frost blurs what is under it. */
    blurGain: Float = 1f,
): Modifier {
    val reduceDynamicBlur by AppSettings.reduceDynamicBlur.collectAsStateWithLifecycle()
    val plain by AppSettings.disableBlendEffects.collectAsStateWithLifecycle()
    val blurs = translucent && !reduceDynamicBlur
    val backdropFrost = blurs && backdrop != null && isGlassSupported()
    val hazeFrost = blurs && !backdropFrost && hazeState != null
    val fill = fillOverride ?: if (backdropFrost || hazeFrost) {
        // The nav bar's own glass.
        navGlassTint()
    } else {
        colors.fill
    }
    val shadowed = if (castsShadow) iosMenuShadow() else this
    val surface = if (hazeFrost) {
        val style = remember(colors, fill) { menuFrost(fill, alpha = fill.alpha) }
        shadowed.clip(IosMenuShape).optimizedHazeEffect(state = hazeState, style = style)
    } else if (backdropFrost) {
        shadowed.menuBackdropFrost(backdrop, IosMenuShape, fill, blurGain)
    } else {
        shadowed.clip(IosMenuShape).background(if (reduceDynamicBlur) fill.tinted() else fill)
    }
    return surface
        .clip(IosMenuShape)
        // Liquid glass has its own edge.
        .then(if (backdropFrost && GlassChoice.hasEdge) Modifier else Modifier.border(maxOf(0.5.dp, GLASS_EDGE_WIDTH), solidRim(rimOverride ?: colors.rim, fill), IosMenuShape))
}

/** The shadow the menu panel casts. */
fun Modifier.iosMenuShadow(shape: Shape = IosMenuShape): Modifier = shadow(
    elevation = 24.dp,
    shape = shape,
    ambientColor = Color.Black.copy(alpha = 0.30f),
    spotColor = Color.Black.copy(alpha = 0.30f),
)

/**
 * The menu panel's glass drawn from a recorded [backdrop], in [shape] — the panel's own, and the player's drawers' and
 * popups', so they are one material (see [com.music.bitchord.ui.player.PlayerFrost]). Of [fill], the slab they would have
 * been, liquid glass takes only whether it is the dark one; the prism lays it over the blur.
 */
fun Modifier.menuBackdropFrost(backdrop: Backdrop, shape: Shape, fill: Color, blurGain: Float = 1f): Modifier = glassSurface(
    backdrop = backdrop,
    shape = shape as? CornerBasedShape ?: RoundedCornerShape(33.dp),
    dark = fill.luminance() <= 0.5f,
    opacity = AppSettings.glassOpacity.value,
    blur = blurGain,
    // The menus cast their own.
    castsShadow = false,
    role = GlassRole.MENU,
    fill = fill,
)

internal val MENU_CORNER = 33.dp

/** The longest a menu waits for its frost's still before growing without it. */
internal const val STILL_WAIT_MS = 150L

/** The break between groups: a hairline inset from the panel's edges, with air either side. */
@Composable
fun IosMenuSeparator(colors: IosMenuColors = iosMenuColors()) {
    Box(
        Modifier
            .fillMaxWidth()
            .height(17.dp)
            .padding(horizontal = 18.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(colors.separator),
        )
    }
}

/** The tiles across the top of a menu: the actions reached for most, side by side. */
@Composable
fun IosMenuQuickActions(content: @Composable RowScope.() -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(66.dp)
            .padding(horizontal = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        content = content,
    )
}

/** One tile of [IosMenuQuickActions]: the glyph over a short label. */
@Composable
fun RowScope.IosMenuQuickAction(
    icon: ImageVector,
    label: String,
    tint: Color? = null,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val colors = iosMenuColors()
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val color = if (enabled) colors.label else colors.secondaryLabel
    Column(
        modifier = Modifier
            .weight(1f)
            .fillMaxHeight()
            .clip(RoundedCornerShape(19.dp).continuous(com.music.bitchord.ui.components.SQUIRCLE_PILL_SMOOTHING))
            .background(if (pressed) colors.pressed else Color.Transparent)
            .clickable(interactionSource = interaction, indication = null, enabled = enabled, onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint ?: color,
            modifier = Modifier.size(23.dp),
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = label,
            color = color,
            fontSize = 12.sp,
            lineHeight = 15.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * One line of an iOS-style menu: the glyph leading in a fixed column, so the
 * labels line up whether a row has one or not, then the label with an
 * optional dimmer line under it, and an optional value at the far end.
 *
 * Pressing paints a rounded fill under the row rather than a ripple, the way
 * the panel's own platform does it.
 */
@Composable
fun IosMenuRow(
    label: String,
    icon: ImageVector?,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    description: String? = null,
    value: String? = null,
    iconTint: Color? = null,
    labelColor: Color? = null,
    valueColor: Color? = null,
    enabled: Boolean = true,
    trailing: (@Composable () -> Unit)? = null,
    /** Drawn in the icon's place, for an icon that is not a tinted vector — a logo, a progress ring. */
    leading: (@Composable () -> Unit)? = null,
) {
    val colors = iosMenuColors()
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val alpha = if (enabled) 1f else 0.4f
    val foreground = labelColor ?: colors.label
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp)
            .clip(RoundedCornerShape(17.dp).continuous(com.music.bitchord.ui.components.SQUIRCLE_PILL_SMOOTHING))
            .background(if (pressed) colors.pressed else Color.Transparent)
            .then(
                if (onClick != null) {
                    Modifier.clickable(
                        interactionSource = interaction,
                        indication = null,
                        enabled = enabled,
                        onClick = onClick,
                    )
                } else {
                    Modifier
                },
            )
            .heightIn(min = 44.dp)
            .padding(start = 12.dp, end = 14.dp, top = 11.dp, bottom = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(28.dp), contentAlignment = Alignment.Center) {
            if (leading != null) {
                leading()
            } else if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = (iconTint ?: foreground).let { it.copy(alpha = it.alpha * alpha) },
                    modifier = Modifier.size(21.dp),
                )
            }
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                text = label,
                color = foreground.copy(alpha = foreground.alpha * alpha),
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontSize = 17.sp,
                    lineHeight = 21.sp,
                    letterSpacing = (-0.3).sp,
                ),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (description != null) {
                Text(
                    text = description,
                    color = colors.secondaryLabel.copy(alpha = colors.secondaryLabel.alpha * alpha),
                    fontSize = 14.sp,
                    lineHeight = 17.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (value != null) {
            Spacer(Modifier.width(10.dp))
            Text(
                text = value,
                color = (valueColor ?: colors.secondaryLabel).let { it.copy(alpha = it.alpha * alpha) },
                fontSize = 15.sp,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        trailing?.invoke()
    }
}

/**
 * A menu hung off a button rather than lifted out of a list — every ⋮ and ⋯ in
 * the app opens its menu this way. The button itself becomes the menu, or the
 * whole bubble of glass it shares with others: it is taken out of its place,
 * swells into the panel, and is put back when the panel has gone back into it
 * (see [LiquidMorph] and [MenuSource]).
 * The iOS panel lines its trailing edge up with [anchor]'s: for a button in
 * the lower half of the screen, as the player's ⋯ is, it settles at the
 * bottom; for one higher up, a row's ⋮ near the top of a list, it hangs down
 * from the button's top. With no anchor it takes the bottom end, and comes out
 * of its own corner.
 *
 * Drawn in place, over whatever it is composed on top of — the player puts it
 * inside its own sheet, so [backdrop], the player recorded live or as a still,
 * can be blurred under the panel. Both of the app's accessibility switches
 * hold: "Reduce animation" (or the system's animator scale at zero) makes the
 * growth a short fade, and "Reduce dynamic blur" an opaque slab that moves the
 * same way.
 *
 * [item] is non-null while the menu is wanted. The last one is kept so the
 * panel can play its way out after the caller has already let go of it, the
 * same arrangement [HeldContextMenu] uses.
 */
@Composable
fun <T : Any> IosMenuPopover(
    item: T?,
    anchor: Rect?,
    onDismiss: () -> Unit,
    backdrop: Backdrop,
    /**
     * Centred across the screen instead of lined up with the button, still settling at the button's height
     * and growing out of it — for a menu with more in it than a column of verbs.
     */
    centered: Boolean = false,
    menuWidth: Dp = IosMenuWidth,
    /** False draws the rows plainly rather than added onto the glass; see [LocalMenuAdditive]. */
    additive: Boolean = true,
    content: @Composable (T) -> Unit,
) = MorphMenu(
    item = item,
    anchor = anchor,
    held = null,
    onDismiss = onDismiss,
    backdrop = backdrop,
    menuWidth = { menuWidth },
    additive = additive,
    place = { screen, button, size, top, bottom, margin ->
        val x = if (centered) {
            ((screen.width - size.width) / 2).coerceAtLeast(margin)
        } else {
            ((button?.right?.roundToInt() ?: (screen.width - margin)) - size.width)
                .coerceIn(margin, (screen.width - margin - size.width).coerceAtLeast(margin))
        }
        val lowest = (bottom - size.height).coerceAtLeast(top)
        val hangsDown = button != null && button.center.y < screen.height / 2f
        MorphPlace(
            IntOffset(x, if (hangsDown) button.top.roundToInt().coerceIn(top, lowest) else lowest),
            hangs = if (hangsDown) 0f else 1f,
        )
    },
    content = content,
)

/** The menu itself, made of the button at [anchor] or, where something was [held], of that: see [HeldContextMenu]. */
@Composable
internal fun <T : Any> MorphMenu(
    item: T?,
    anchor: Rect?,
    held: HeldItem?,
    onDismiss: () -> Unit,
    backdrop: Backdrop,
    menuWidth: Density.(screen: IntSize) -> Dp,
    additive: Boolean,
    place: Density.(screen: IntSize, button: Rect?, size: IntSize, top: Int, bottom: Int, margin: Int) -> MorphPlace,
    header: (@Composable (T) -> Unit)? = null,
    content: @Composable (T) -> Unit,
) {
    var last by remember { mutableStateOf<Triple<T, Rect?, HeldItem?>?>(null) }
    val requested = item?.let { Triple(it, held?.bounds ?: anchor, held) }
    if (requested != null && requested != last) {
        SideEffect { last = requested }
    }
    val shown = requested ?: last ?: return
    val (menuItem, menuAnchor, menuHeld) = shown
    val open = item != null
    DisposableEffect(Unit) {
        val menu = Any()
        AppMixCoverVideos.hold(menu, true)
        onDispose { AppMixCoverVideos.hold(menu, false) }
    }
    dev.auden.perf.SlowFrames.WatchMove("menu", open)

    val context = LocalContext.current
    val appReduceAnimation by AppSettings.reduceAnimation.collectAsStateWithLifecycle()
    val systemAnimationsOff = remember(context) {
        runCatching {
            Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
        }.getOrDefault(false)
    }
    val reduceMotion = appReduceAnimation || systemAnimationsOff
    val reduceDynamicBlur by AppSettings.reduceDynamicBlur.collectAsStateWithLifecycle()
    val glass = !reduceDynamicBlur && isGlassSupported()

    val morph = remember { LiquidMorph() }
    // What the menu is made of leaves its place now, and is drawn here until this is gone: both change hands within a
    // frame. Before the still is taken, so it is not in it either.
    val source = remember(menuAnchor, menuHeld) {
        if (menuHeld != null) menuHeld.source else menuAnchor?.let(MenuAnchor::sourceOf)
    }.takeIf { !reduceMotion }
    if (source != null) {
        DisposableEffect(source) {
            MenuAnchor.take(source)
            onDispose { MenuAnchor.giveBack(source) }
        }
    }
    LaunchedEffect(open) {
        if (open) {
            // Opened again while it was melting back into its bubble, which has its place already.
            source?.let(MenuAnchor::take)
            // The opening frame is the heaviest the menu has: every row
            // composed and measured, the player pausing its canvas, and the
            // still the glass is drawn from taken and read back. So the menu
            // waits, unseen, for that frame and the still to be done; not when
            // it is coming back from part-way out. Only a still the panel will
            // use is waited for: with no glass none is taken.
            if (!morph.isOut) {
                withFrameNanos { }
                withFrameNanos { }
                (backdrop as? SnapshotBackdrop)?.takeIf { glass }?.let { still ->
                    withTimeoutOrNull(STILL_WAIT_MS) { snapshotFlow { still.hasStill }.first { it } }
                    // Drawn over it once, still unseen (see MorphPanel's primed), before it moves.
                    withFrameNanos { }
                    withFrameNanos { }
                }
            }
            if (reduceMotion) morph.fade(open = true) else morph.open()
        } else {
            if (menuAnchor != null) PressOrigin.leaveMenu(MorphOrigin(menuAnchor, source))
            when {
                reduceMotion -> morph.fade(open = false)
                // Scrolled away, or its page is leaving: there is nothing to go back into.
                source?.isThere == false -> morph.rise(open = false)
                else -> morph.close(source.isStillThere(), source.isTouchedFromNow()) { source?.takeIf { it.isBubble }?.let(MenuAnchor::giveBack) }
            }
            last = null
        }
    }
    // Not a plain BackHandler: inside the player's sheet that loses to the
    // sheet's own dismiss, and back would take the player down under the menu.
    PlayerBackHandler(enabled = open, onBack = onDismiss)

    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val plain by AppSettings.disableBlendEffects.collectAsStateWithLifecycle()
    val colors = iosMenuColors()
    val insets = WindowInsets.safeDrawing
    MorphPanel(
        morph = morph,
        open = open,
        origin = menuAnchor?.let { MorphOrigin(it, source) },
        onDismiss = onDismiss,
        backdrop = backdrop.takeIf { glass },
        fill = colors.fill,
        rim = colors.rim,
        scrim = Color.Black.copy(alpha = if (dark) 0.30f else 0.14f),
        corner = MENU_CORNER,
        kind = FlexKind.Menu,
        // Added onto the glass on a dark panel; on a light one that would wash the dark labels out, so it is plain.
        additive = dark && !plain && additive,
        blurs = !reduceMotion,
        place = { screen, button, measure ->
            val margin = 14.dp.roundToPx()
            val top = insets.getTop(this) + 8.dp.roundToPx()
            val bottom = screen.height - insets.getBottom(this) - 12.dp.roundToPx()
            val width = menuWidth(screen).roundToPx().coerceAtMost(screen.width - margin * 2).coerceAtLeast(0)
            val size = measure(Constraints(minWidth = width, maxWidth = width, maxHeight = (bottom - top).coerceAtLeast(0)))
            place(screen, button, size, top, bottom, margin)
        },
        header = header?.let { { it(menuItem) } },
    ) {
        Column(Modifier.padding(top = if (header == null) 8.dp else 0.dp, bottom = 8.dp)) {
            CompositionLocalProvider(LocalMenuAdditive provides additive) {
                if (header != null) IosMenuSeparator(colors)
                content(menuItem)
            }
        }
    }
}
