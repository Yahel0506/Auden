package com.music.bitchord.ui.onboarding

import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.R
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.ui.components.GLASS_EDGE_COLOR
import com.music.bitchord.ui.components.GLASS_EDGE_WIDTH
import com.music.bitchord.ui.components.IosSwitch
import com.music.bitchord.ui.components.LiquidPool
import com.music.bitchord.ui.components.LiquidPoolGhosts
import com.music.bitchord.ui.components.LiquidPoolGlass
import com.music.bitchord.ui.components.LiquidSlot
import com.music.bitchord.ui.components.MiniPlayerNextGlyph
import com.music.bitchord.ui.components.SquirclePillShape
import com.music.bitchord.ui.components.backdrop.Backdrop
import com.music.bitchord.ui.components.dropsGlass
import com.music.bitchord.ui.components.glassFlex
import com.music.bitchord.ui.components.glassFlexTouch
import com.music.bitchord.ui.components.glassSurface
import com.music.bitchord.ui.components.isGlassSupported
import com.music.bitchord.ui.components.liquidContent
import com.music.bitchord.ui.components.liquidGlassOf
import com.music.bitchord.ui.components.liquidSlot
import com.music.bitchord.ui.components.navGlass
import com.music.bitchord.ui.components.pageBackdrop
import com.music.bitchord.ui.components.pooledFlex
import com.music.bitchord.ui.components.rememberGlassFlex
import com.music.bitchord.ui.components.rememberLiquidPool
import com.music.bitchord.ui.components.rememberLiquidSlot
import com.music.bitchord.ui.components.rememberPageBackdrop
import com.music.bitchord.ui.icons.SfIcons
import kotlinx.coroutines.delay

/** What the glass on the setup's pages is looked through at: the page's colour and the clip on it, without the page. */
internal val LocalSetupStage = staticCompositionLocalOf<Backdrop?> { null }

private val BarControl = 44.dp
private val BarGap = 8.dp
private val LabelInset = 18.dp

/** How long the wide drop is there by itself before the back button comes out of it. */
private const val BACK_IS_BORN_AFTER_MS = 520L

@Composable
private fun isGlassOn(): Boolean {
    val solid by AppSettings.reduceDynamicBlur.collectAsStateWithLifecycle()
    return isGlassSupported() && !solid
}

@Composable
private fun isDark() = MaterialTheme.colorScheme.surface.luminance() <= 0.5f

/**
 * The setup's bar: one wide drop with the switch for the app's glass, that comes up out of nothing and then lets go of a
 * smaller one, the back button. They are one liquid ([LiquidPool]), as the app's own top bar is, so while there is nowhere
 * to go back to the button runs into the drop again. Turned off, everything on the page is solid, this too.
 *
 * Where there is no glass to turn off there is only the button.
 */
@Composable
internal fun SetupBar(
    shown: Boolean,
    canGoBack: Boolean,
    solid: Boolean,
    onSolid: (Boolean) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AnimatedVisibility(shown, enter = fadeIn(tween(420)), exit = fadeOut(settle()), modifier = modifier) {
        // Made anew each time the bar comes: the first drop of a pool is simply there, and the ones after it are born.
        val pool = rememberLiquidPool(flows = true)
        val hasSwitch = isGlassSupported()
        var isBorn by remember { mutableStateOf(!hasSwitch) }
        LaunchedEffect(Unit) {
            delay(BACK_IS_BORN_AFTER_MS)
            isBorn = true
        }
        val back = isBorn && canGoBack
        BoxWithConstraints(
            // The room under it is for the drops' shadows, which the fade would cut at its edge.
            Modifier.fillMaxWidth().statusBarsPadding().padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 28.dp).height(BarControl),
        ) {
            val width = constraints.maxWidth
            // The label keeps to the drop's edge as that draws back, on the app's spring, and does not jump with the layout.
            val labelAt = animateDpAsState(LabelInset + if (back) BarControl + BarGap else 0.dp, settle(), label = "label")
            if (hasSwitch) LiquidPoolGlass(pool)
            Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(BarGap)) {
                if (back) {
                    BarDrop(pool, CircleShape, Modifier.size(BarControl)) { slot ->
                        Box(
                            Modifier
                                .fillMaxSize()
                                .liquidContent(pool, slot)
                                .clickable(remember { MutableInteractionSource() }, indication = null, role = Role.Button, onClick = onBack),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(SfIcons.ArrowBack, stringResource(R.string.onboarding_back), tint = MaterialTheme.colorScheme.onBackground)
                        }
                    }
                }
                if (hasSwitch) {
                    BarDrop(pool, remember { SquirclePillShape() }, Modifier.weight(1f).height(BarControl)) {
                        Box(Modifier.fillMaxSize()) {
                            val label = stringResource(R.string.app_icon_liquid_glass)
                            Text(
                                label,
                                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onBackground,
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .align(Alignment.CenterStart)
                                    .layout { measurable, constraints ->
                                        val text = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
                                        val left = width - constraints.maxWidth
                                        layout(text.width, text.height) { text.placeRelative(labelAt.value.roundToPx() - left, 0) }
                                    },
                            )
                            CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides BarControl) {
                                IosSwitch(
                                    checked = !solid,
                                    onCheckedChange = { onSolid(!it) },
                                    modifier = Modifier.align(Alignment.CenterEnd).padding(end = 9.dp).semantics { contentDescription = label },
                                )
                            }
                        }
                    }
                }
            }
            if (hasSwitch) LiquidPoolGhosts(pool)
        }
    }
}

/** One drop of [SetupBar], whose glass is the pool's while they are on the move. */
@Composable
private fun BarDrop(pool: LiquidPool, shape: CornerBasedShape, modifier: Modifier, content: @Composable (LiquidSlot) -> Unit) {
    val flex = rememberGlassFlex()
    val slot = rememberLiquidSlot(pool, flex)
    val surface = MaterialTheme.colorScheme.surface
    Box(modifier.liquidSlot(pool, slot).glassFlexTouch(flex).pooledFlex(pool, slot, flex)) {
        Box(
            Modifier
                .fillMaxSize()
                .liquidGlassOf(pool, slot)
                .then(if (isGlassSupported()) Modifier.navGlass(shape) else Modifier.background(surface, shape).border(GLASS_EDGE_WIDTH, GLASS_EDGE_COLOR, shape)),
        )
        content(slot)
    }
}

/**
 * Drops of the app's glass drawn as one: however many there are, it is a single surface reading the page, and those within
 * [reach] of each other run together. [content] puts the modifier it is given for each on what that drop is. Turned off,
 * each is filled with the app's card colour.
 */
@Composable
internal fun GlassDrops(
    count: Int,
    modifier: Modifier = Modifier,
    reach: Dp = 0.dp,
    content: @Composable BoxScope.(drop: @Composable (Int) -> Modifier) -> Unit,
) {
    val rects = remember(count) { mutableStateListOf<Rect?>().apply { repeat(count) { add(null) } } }
    val flexes = List(count) { key(it) { rememberGlassFlex() } }
    var box by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val opacity by AppSettings.glassOpacity.collectAsStateWithLifecycle()
    val stage = LocalSetupStage.current
    val isGlass = isGlassOn() && stage != null
    val reachPx = with(LocalDensity.current) { reach.toPx() }
    val fill = MaterialTheme.colorScheme.surfaceVariant
    val shape = remember { SquirclePillShape() }
    Box(modifier.onPlaced { box = it }) {
        if (isGlass) {
            Box(Modifier.matchParentSize().dropsGlass(stage!!, flexes, opacity, isDark(), rects = { rects.toList() }, reach = { reachPx }))
        }
        content { i ->
            Modifier
                .onPlaced { at -> box?.takeIf { it.isAttached }?.let { rects[i] = it.localBoundingBoxOf(at, clipBounds = false).takeIf { drop -> drop.width > 1f } } }
                .glassFlexTouch(flexes[i])
                .glassFlex(flexes[i], shape)
                .then(if (isGlass) Modifier else Modifier.background(fill, shape))
        }
    }
}

/** The app's own icons, for covers. */
private val Covers = listOf(
    R.drawable.ic_icon_blue, R.drawable.ic_icon_orange, R.drawable.ic_icon_green, R.drawable.ic_icon_pink,
    R.drawable.ic_icon_yellow, R.drawable.ic_icon_violet, R.drawable.ic_icon_red, R.drawable.ic_icon_lime,
)
private val CoverSize = 132.dp
private val CoverGap = 12.dp
private const val SHELF_LAP_MS = 48_000

/**
 * The app in one strip, for the choices on the page to be seen on: a shelf of covers going by under the mini player. It is
 * the same glass, over something with colour in it, and it turns solid with the switch in the bar.
 */
@Composable
internal fun GlassShelf(still: Boolean) {
    val page = MaterialTheme.colorScheme.background
    val shelf = rememberPageBackdrop(page)
    val lap = with(LocalDensity.current) { (CoverSize + CoverGap).toPx() } * Covers.size
    val gone = if (still) null else {
        rememberInfiniteTransition(label = "shelf").animateFloat(0f, 1f, infiniteRepeatable(tween(SHELF_LAP_MS, easing = LinearEasing)), label = "shelf")
    }
    Box(Modifier.fillMaxWidth().height(CoverSize + 24.dp).clearAndSetSemantics { }) {
        Box(Modifier.fillMaxSize().pageBackdrop(shelf)) {
            Row(
                Modifier
                    .wrapContentWidth(Alignment.Start, unbounded = true)
                    .graphicsLayer { translationX = -(gone?.value ?: 0f) * lap },
                horizontalArrangement = Arrangement.spacedBy(CoverGap),
            ) {
                (Covers + Covers).forEach { cover ->
                    Image(painterResource(cover), null, Modifier.size(CoverSize).clip(RoundedCornerShape(16.dp)))
                }
            }
        }
        val shape = remember { SquirclePillShape() }
        val opacity by AppSettings.glassOpacity.collectAsStateWithLifecycle()
        val ink = MaterialTheme.colorScheme.onBackground
        Row(
            Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = 28.dp)
                .fillMaxWidth()
                .height(56.dp)
                .then(
                    if (isGlassOn()) Modifier.glassSurface(shelf, shape, isDark(), opacity)
                    else Modifier.background(MaterialTheme.colorScheme.surface, shape).border(GLASS_EDGE_WIDTH, GLASS_EDGE_COLOR, shape),
                )
                .padding(start = 10.dp, end = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Image(painterResource(R.drawable.ic_icon_blue), null, Modifier.size(38.dp).clip(RoundedCornerShape(12.dp)))
            Text("Auden", style = MaterialTheme.typography.titleMedium.copy(fontSize = 16.sp), color = ink, modifier = Modifier.weight(1f).padding(start = 12.dp))
            Icon(SfIcons.Play, null, tint = ink, modifier = Modifier.size(24.dp))
            Box(Modifier.padding(start = 16.dp)) { MiniPlayerNextGlyph(ink) }
        }
    }
}
