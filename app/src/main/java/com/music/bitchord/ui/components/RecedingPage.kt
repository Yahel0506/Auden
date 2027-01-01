package com.music.bitchord.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import com.music.bitchord.ui.components.backdrop.backdrops.snapshotBackdropSource

/** How much smaller the page is drawn at its furthest. */
private const val AWAY_SHRINK = 0.08f
private val AWAY_CORNER = 38.dp

/** How much a dark page is lightened at its furthest: black on black has no edge to see. */
private const val AWAY_LIFT = 0.09f

/**
 * The page behind the player, standing back by [away] (0 in its place and filling the screen, 1 at its furthest): smaller,
 * about its centre, a card with rounded corners on black.
 *
 * Only drawn so. The page is laid out where it always is: moved for real, everything on it that asks where it is would be
 * placed again on every frame of the player's way. While the player is on its way what stands back is a still of the page
 * ([MorphStill.page]), taken as it set off; the page itself, live, until that is in and once the player is up.
 */
@Composable
internal fun Modifier.recedingPage(floor: Color, away: () -> Float): Modifier {
    val path = remember { Path() }
    // The still is taken of what is inside, by the last of these: as it is in its place, not as it stands back.
    return drawWithContent {
        val share = away()
        if (share <= 0f) {
            drawContent()
            return@drawWithContent
        }
        drawRect(Color.Black)
        scale(1f - AWAY_SHRINK * share) {
            path.rewind()
            path.addRoundRect(
                RoundRect(0f, 0f, size.width, size.height, CornerRadius((AWAY_CORNER * share).toPx())),
            )
            clipPath(path) {
                drawRect(floor)
                if (floor.luminance() < 0.05f) drawRect(Color.White, alpha = AWAY_LIFT * share)
                val still = MorphStill.page.image
                if (still != null) drawImage(still) else this@drawWithContent.drawContent()
            }
        }
    }.graphicsLayer { }.snapshotBackdropSource(MorphStill.page)
}
