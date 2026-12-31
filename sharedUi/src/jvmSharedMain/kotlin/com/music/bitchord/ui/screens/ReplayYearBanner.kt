package com.music.bitchord.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.Stroke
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
import com.music.bitchord.ui.player.rememberDjClock
import kotlin.math.abs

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
    val clock = rememberDjClock(running = motion, yields = true)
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
                // Lines along the card's own rounded edge, which the GPU works out by itself. As shapes cut out of the page
                // they were five masks filled in by the processor on every frame.
                val radius = 26.dp.toPx()
                val center = Offset(size.width / 2f, size.height / 2f)
                val rings = RIM_ARCS.map { it to it.width.toPx() }
                onDrawWithContent {
                    drawContent()
                    val turn = clock.value / RIM_TURN_SECONDS
                    for ((arc, stroke) in rings) {
                        drawRoundRect(
                            brush = Brush.sweepGradient(*arc.stops(turn), center = center),
                            topLeft = Offset(stroke / 2f, stroke / 2f),
                            size = Size(size.width - stroke, size.height - stroke),
                            cornerRadius = CornerRadius(radius - stroke / 2f),
                            style = Stroke(stroke),
                        )
                    }
                }
            },
        )
    }
}

/** One stretch of the travelling rim: its width, how much of the way round it shows, how bright, and which way it turns. */
private data class RimArc(val width: androidx.compose.ui.unit.Dp, val span: Float, val strength: Float, val lead: Float)

/**
 * The light of this stretch once [turn] of the way round: nothing, up to its brightest and back to nothing. The stops of a
 * sweep start and end at the right of the card, so a stretch across there is cut in two at what it has come to.
 */
private fun RimArc.stops(turn: Float): Array<Pair<Float, Color>> {
    val middle = (0.25f + turn * lead).mod(1f)
    val reach = span / 2
    fun light(at: Float): Color {
        val off = abs(at - middle).let { minOf(it, 1f - it) }
        val share = (1f - off / reach).coerceAtLeast(0f)
        return Color.White.copy(alpha = share * strength)
    }
    val marks = listOf(middle - reach, middle, middle + reach).map { it.mod(1f) }.sorted()
    return (listOf(0f) + marks + 1f).map { it to light(it) }.toTypedArray()
}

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
private const val RIM_TURN_SECONDS = 7f
