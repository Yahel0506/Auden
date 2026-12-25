package com.music.bitchord.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import com.music.bitchord.ui.haptics.HapticsSettings
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.music.bitchord.ui.components.PAGE_GUTTER

/**
 * What fills the Replay banner: the logo's drops, in the dark clip whatever the theme. Handed the modifier that sizes it
 * to the card and whether it may move. Null on a platform that has nothing, which leaves the card black.
 */
val LocalReplayBannerBackground = compositionLocalOf<(@Composable (Modifier, Boolean) -> Unit)?> { null }

/**
 * The year story's way in, at the very top of Home while it is on offer: a card of the drops on black, the year in
 * large type where the eye lands, and `REWIND` small above it. Dark in either theme, like the clip it is made on.
 */
@Composable
fun ReplayYearBanner(badge: ReplayYearBadge, modifier: Modifier = Modifier, motion: Boolean = true) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.98f else 1f, spring(stiffness = 900f), label = "replayBannerScale")
    val haptics = LocalHapticFeedback.current
    val shape = RoundedCornerShape(26.dp)
    val angle = rememberInfiniteTransition(label = "replayRim").animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(RIM_TURN_MS, easing = LinearEasing)),
        label = "replayRimAngle",
    )
    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = PAGE_GUTTER, vertical = 8.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .height(BANNER_HEIGHT)
            .clip(shape)
            .background(Color.Black)
            .clickable(interactionSource = interaction, indication = null, role = Role.Button) {
                if (HapticsSettings.enabled) {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                }
                badge.onOpen()
            }
            .semantics { contentDescription = badge.contentDescription },
        contentAlignment = Alignment.Center,
    ) {
        LocalReplayBannerBackground.current?.invoke(Modifier.matchParentSize(), motion)
        // The year as large as the card lets it be; REWIND, bold, centred over it.
        val yearSize = (maxWidth.value * 0.35f).coerceAtMost(132f).sp
        // Lowered so the words, not their line boxes, sit in the middle: the same gap from REWIND to the top edge as from
        // the year to the bottom one.
        Column(Modifier.offset(y = 19.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "REWIND",
                style = MaterialTheme.typography.labelLarge,
                fontSize = 15.sp,
                fontWeight = FontWeight.W900,
                letterSpacing = 2.sp,
                color = Color.White,
            )
            Text(
                text = badge.year.toString(),
                style = MaterialTheme.typography.displayLarge,
                modifier = Modifier.offset(y = (-yearSize.value * 0.13f).dp),
                fontSize = yearSize,
                fontWeight = FontWeight.W900,
                letterSpacing = (-3).sp,
                lineHeight = yearSize,
                color = Color.White,
                maxLines = 1,
            )
        }
        // The glass edge: where the card's own thin rim runs, a bright arc of light travels round it, thin at its ends and
        // swelling to its thickest at the middle, as light does along the edge of a lens; a fainter one comes the other
        // way round. The thickness is made of three rings of rising width, each shown over a shorter stretch.
        Box(
            Modifier.matchParentSize().drawWithCache {
                // Made once per size, not once per frame: a path made anew each frame is a clip mask rasterised on the
                // CPU each frame (five of them), where the same path is rasterised once and reused.
                val radius = 26.dp.toPx()
                val reach = size.width + size.height
                val center = Offset(size.width / 2f, size.height / 2f)
                val rings = RIM_ARCS.map { arc ->
                    val stroke = arc.width.toPx()
                    val outer = RoundRect(0f, 0f, size.width, size.height, CornerRadius(radius))
                    val inner = RoundRect(stroke, stroke, size.width - stroke, size.height - stroke, CornerRadius((radius - stroke).coerceAtLeast(0f)))
                    val ring = Path().apply {
                        fillType = PathFillType.EvenOdd
                        addRoundRect(outer)
                        addRoundRect(inner)
                    }
                    val brush = Brush.sweepGradient(
                        0.00f to Color.Transparent,
                        (0.25f - arc.span / 2) to Color.Transparent,
                        0.25f to Color.White.copy(alpha = arc.strength),
                        (0.25f + arc.span / 2) to Color.Transparent,
                        1.00f to Color.Transparent,
                        center = center,
                    )
                    Triple(ring, brush, arc.lead)
                }
                onDrawWithContent {
                    drawContent()
                    val turn = angle.value
                    for ((ring, brush, lead) in rings) {
                        clipPath(ring) {
                            rotate(turn * lead, pivot = center) {
                                drawRect(
                                    brush = brush,
                                    topLeft = Offset(center.x - reach, center.y - reach),
                                    size = Size(reach * 2, reach * 2),
                                )
                            }
                        }
                    }
                }
            },
        )
    }
}

/** One stretch of the travelling rim: its width, how much of the way round it shows, how bright, and which way it turns. */
private data class RimArc(val width: androidx.compose.ui.unit.Dp, val span: Float, val strength: Float, val lead: Float)

private val RIM_ARCS = listOf(
    // The way round it goes: long and thin to short and thick, over one another.
    RimArc(1.4.dp, 0.46f, 0.80f, 1f),
    RimArc(2.6.dp, 0.30f, 0.90f, 1f),
    RimArc(4.2.dp, 0.15f, 1.00f, 1f),
    // And a fainter one the other way, a half turn behind.
    RimArc(1.2.dp, 0.34f, 0.55f, -1f),
    RimArc(2.2.dp, 0.18f, 0.65f, -1f),
)

private val BANNER_HEIGHT = 176.dp
private const val RIM_TURN_MS = 7_000
