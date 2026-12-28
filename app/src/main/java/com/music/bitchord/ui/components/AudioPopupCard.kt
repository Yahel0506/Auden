package com.music.bitchord.ui.components

import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.music.bitchord.R
import com.music.bitchord.ui.player.PlayerBackHandler
import dev.chrisbanes.haze.HazeState

private val POPUP_WIDTH = 320.dp
private val POPUP_CONTENT_MAX_HEIGHT = 420.dp

/** Concentric with the card: its corner less the inset the boxes in it sit at. */
internal val POPUP_BOX_CORNER = ALERT_CORNER - ALERT_ACTION_INSET

/** The fill of a box inside the glass, at rest. */
internal val PopupBoxFill: Color
    @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.09f)

/**
 * What the audio output menu leads to — the pipeline's readout, the receivers — as one of the app's alerts over the
 * player ([AlertScaffold]): a centred title and its line, a scrolling body and the capsule that closes it.
 *
 * [content] is the scrolling body, in a box of its own when [boxed]; it is handed a [BoxScope] so that it can lay
 * something behind its rows, as the pipeline does its signal line.
 */
@Composable
internal fun AudioPopupCard(
    hazeState: HazeState,
    title: String,
    subtitle: String,
    onDismiss: () -> Unit,
    boxed: Boolean = true,
    /** Over the capsule that closes it. */
    actions: @Composable ColumnScope.() -> Unit = {},
    content: @Composable BoxScope.() -> Unit,
) = AlertScaffold(hazeState = hazeState, onDismiss = onDismiss, width = POPUP_WIDTH, overPlayerLive = true) {
    val close = animatedExit(onDismiss)
    // Ahead of the player's own, which would take it away with no way out.
    PlayerBackHandler(enabled = true, onBack = close)
    val onSurface = MaterialTheme.colorScheme.onSurface
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 22.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge.copy(fontSize = 17.sp, fontWeight = FontWeight.W600),
            color = onSurface,
            textAlign = TextAlign.Center,
        )
        if (subtitle.isNotBlank()) {
            Text(
                text = subtitle,
                modifier = Modifier.padding(top = 4.dp),
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp, lineHeight = 17.sp),
                color = onSurface.copy(alpha = 0.6f),
                textAlign = TextAlign.Center,
            )
        }
    }
    Box(
        Modifier
            .fillMaxWidth()
            // What the title and the buttons leave, on a screen too short for all of it.
            .weight(1f, fill = false)
            .heightIn(max = POPUP_CONTENT_MAX_HEIGHT)
            .padding(horizontal = ALERT_ACTION_INSET)
            .clip(RoundedCornerShape(POPUP_BOX_CORNER).continuous())
            .then(if (boxed) Modifier.background(PopupBoxFill) else Modifier)
            .verticalScroll(rememberScrollState()),
        content = content,
    )
    Spacer(Modifier.height(14.dp))
    actions()
    AlertAction(label = stringResource(R.string.done), emphasised = true, onClick = close)
}
