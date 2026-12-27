package com.music.bitchord.ui.components

import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.unit.dp
import com.music.bitchord.R
import com.music.bitchord.ui.welcome.WelcomeVideo

/**
 * The sign-in card's background: the welcome's loop of drops, filling the card edge to edge (the video is square, so
 * its middle band is what shows), with the navbar's glass edge drawn round it.
 */
@Composable
fun SignInBannerBackground(modifier: Modifier, motion: Boolean, forceDark: Boolean = false, doubled: Boolean = false) {
    val shape = RoundedCornerShape(26.dp)
    // The Replay banner is made on the dark clip whatever the theme.
    val p = if (forceDark) androidx.compose.runtime.remember { com.music.bitchord.ui.welcome.WelcomePalette(light = false) } else com.music.bitchord.ui.welcome.welcomePalette()
    BoxWithConstraints(modifier.clip(shape).background(p.bg), contentAlignment = Alignment.Center) {
        val setUp by com.music.bitchord.data.settings.AppSettings.onboardingComplete.collectAsStateWithLifecycle()
        if (!setUp) {
            // Home is made ready under the last page of the first-run setup, which has a video of its own playing.
        } else if (doubled && forceDark) {
            // The two copies of the drops, laid one over the other, made into a single clip beforehand (the second turned
            // about, larger, added to the first as light and 0.6 s out of step, as they were put together here): one video
            // decoded instead of two, and no offscreen layer blended over it on every frame.
            WelcomeVideo(
                intro = null, loop = R.raw.welcome_drops_loop_doubled, play = motion,
                modifier = Modifier.requiredSize(maxWidth), square = false,
            )
        } else {
            WelcomeVideo(
                intro = null, loop = p.dropsLoop, play = motion,
                modifier = Modifier.requiredSize(maxWidth), square = false,
            )
            if (doubled) {
                // A second copy of the drops laid over the first, turned about and larger, added to it as light, and half a
                // loop out of step: the loop is black for its last stretch, and that is when the other copy is at its busiest.
                WelcomeVideo(
                    intro = null, loop = p.dropsLoop, play = motion, startMs = SECOND_COPY_OFFSET_MS,
                    modifier = Modifier
                        .requiredSize(maxWidth)
                        .graphicsLayer { scaleX = -1.45f; scaleY = 1.45f; rotationZ = 180f }
                        .drawWithContent {
                            drawIntoCanvas { canvas ->
                                val paint = Paint().apply { blendMode = BlendMode.Screen }
                                canvas.saveLayer(Rect(Offset.Zero, size), paint)
                                drawContent()
                                canvas.restore()
                            }
                        },
                    square = false,
                )
            }
        }
        Box(Modifier.matchParentSize().liquidGlassRim(shape).border(GLASS_EDGE_WIDTH, GLASS_EDGE_COLOR, shape))
    }
}

/**
 * Where the second copy begins in the drops clip's 2.4 s. The clip has a big flash near 0.3 s and a small one near 1.35 s,
 * and black from 1.6 s: half a loop apart (1.2 s) each copy's small flash fell beside the other's big one, two in a
 * breath and then a long wait; a quarter and a bit (0.6 s) puts the four evenly round the loop and leaves black for 0.2 s.
 */
private const val SECOND_COPY_OFFSET_MS = 600L
