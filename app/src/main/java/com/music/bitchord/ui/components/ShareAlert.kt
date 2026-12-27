package com.music.bitchord.ui.components

import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.music.bitchord.R
import com.music.bitchord.ui.haptics.Haptic
import com.music.bitchord.ui.haptics.rememberHaptics
import com.music.bitchord.ui.icons.SfIcons
import dev.chrisbanes.haze.HazeState

private val SHARE_ALERT_WIDTH = 340.dp

/**
 * A picture about to be shared, as one of the app's alerts ([AlertScaffold]): its title, the picture in a slot of
 * a fixed height, the looks it can take and the answers. Everything inside the glass is flat.
 */
@Composable
internal fun ShareAlert(
    hazeState: HazeState,
    title: String,
    onDismiss: () -> Unit,
    /** Dark whatever the theme is: over a story, which always is. */
    dark: Boolean = false,
    overPlayerLive: Boolean = false,
    /** The preview's height, as a share of the screen's. */
    previewHeight: Float,
    options: (@Composable () -> Unit)? = null,
    /** Stacked, the preferred one first; Cancel is always there under them. */
    actions: @Composable () -> Unit,
    preview: @Composable BoxScope.() -> Unit,
) {
    val slotHeight = (LocalConfiguration.current.screenHeightDp * previewHeight).dp
    AlertScaffold(
        hazeState = hazeState,
        onDismiss = onDismiss,
        width = SHARE_ALERT_WIDTH,
        dark = dark,
        fitScreen = true,
        overPlayerLive = overPlayerLive,
    ) {
        Text(
            text = title,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 22.dp),
            style = MaterialTheme.typography.bodyLarge.copy(fontSize = 17.sp, fontWeight = FontWeight.W600),
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
        )
        // A fixed slot, so the card stays put when the picture changes shape; on a short screen it gives way first.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = false)
                .height(slotHeight)
                .padding(horizontal = ALERT_ACTION_INSET),
            contentAlignment = Alignment.Center,
            content = preview,
        )
        if (options != null) {
            Spacer(Modifier.height(14.dp))
            options()
        }
        Spacer(Modifier.height(14.dp))
        actions()
        AlertAction(
            label = stringResource(R.string.cancel),
            emphasised = false,
            onClick = animatedExit(onDismiss),
        )
    }
}

private enum class CapsuleState { IDLE, BUSY, DONE }

/** [AlertAction]'s capsule with an icon, which can also say it is working on it or has finished. */
@Composable
internal fun ShareCapsule(
    label: String,
    icon: ImageVector,
    emphasised: Boolean,
    enabled: Boolean,
    busy: Boolean = false,
    progress: Int? = null,
    done: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    doneLabel: String = stringResource(R.string.saved_bang),
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scheme = MaterialTheme.colorScheme
    val accent = accentColor()
    val fill = if (emphasised) accent else scheme.onSurface.copy(alpha = 0.12f)
    // Black or white on the accent, whichever holds against it.
    val textColor = when {
        !emphasised -> scheme.onSurface
        fill.luminance() > 0.55f -> Color.Black
        else -> Color.White
    }
    // Working on it or finished, it keeps its full strength though it cannot be pressed.
    val lit = enabled || busy || done
    val content = textColor.copy(alpha = if (lit) 1f else 0.5f)
    val textStyle = MaterialTheme.typography.bodyLarge.copy(
        fontSize = 17.sp,
        fontWeight = if (emphasised) FontWeight.W600 else FontWeight.W500,
    )
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = ALERT_ACTION_INSET, vertical = 3.dp)
            .height(ACTION_HEIGHT + 2.dp)
            .clip(SquirclePillShape())
            .background(fill.copy(alpha = fill.alpha * if (lit) 1f else 0.4f))
            .background(if (pressed) Color.Black.copy(alpha = 0.14f) else Color.Transparent)
            .clickable(
                enabled = enabled,
                indication = null,
                interactionSource = interactionSource,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        val state = when {
            busy -> CapsuleState.BUSY
            done -> CapsuleState.DONE
            else -> CapsuleState.IDLE
        }
        Crossfade(targetState = state, label = "shareCapsule") { now ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val measured = progress != null && progress > 0
                when (now) {
                    CapsuleState.BUSY -> {
                        if (measured) {
                            CircularProgressIndicator(
                                progress = { (progress ?: 0) / 100f },
                                modifier = Modifier.size(17.dp),
                                strokeWidth = 2.dp,
                                color = content,
                            )
                        } else {
                            CircularProgressIndicator(
                                modifier = Modifier.size(17.dp),
                                strokeWidth = 2.dp,
                                color = content,
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                    }
                    CapsuleState.DONE, CapsuleState.IDLE -> {
                        Icon(
                            imageVector = if (now == CapsuleState.DONE) SfIcons.Check else icon,
                            contentDescription = null,
                            tint = content,
                            modifier = Modifier.size(19.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                    }
                }
                Text(
                    text = when (now) {
                        CapsuleState.BUSY ->
                            if (measured) "$progress%" else stringResource(R.string.lyrics_share_saving)
                        CapsuleState.DONE -> doneLabel
                        CapsuleState.IDLE -> label
                    },
                    style = textStyle,
                    color = content,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** One of a picture's looks: a round disc, lit while it is on, and what it is set to beneath. */
@Composable
internal fun RowScope.ShareOption(
    icon: Painter,
    label: String,
    lit: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    stateDescription: String? = null,
    /** Non-null for an on/off option, which is then a switch rather than a button. */
    checked: Boolean? = null,
) {
    val haptics = rememberHaptics()
    val onSurface = MaterialTheme.colorScheme.onSurface
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val fill by animateColorAsState(
        targetValue = onSurface.copy(alpha = if (lit) 0.28f else 0.12f),
        animationSpec = spring(dampingRatio = 1f, stiffness = 300f),
        label = "shareOptionFill",
    )
    val tap = {
        haptics.play(Haptic.Tap)
        onClick()
    }
    val action = if (checked == null) {
        Modifier.clickable(
            interactionSource = interactionSource,
            indication = null,
            enabled = enabled,
            role = Role.Button,
            onClick = tap,
        )
    } else {
        Modifier.toggleable(
            value = checked,
            interactionSource = interactionSource,
            indication = null,
            enabled = enabled,
            role = Role.Switch,
            onValueChange = { tap() },
        )
    }
    Column(
        modifier = Modifier
            .weight(1f)
            .alpha(if (enabled) 1f else 0.4f)
            .then(action)
            .semantics {
                contentDescription = label
                if (stateDescription != null) this.stateDescription = stateDescription
            },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(fill)
                .background(if (pressed) Color.Black.copy(alpha = 0.14f) else Color.Transparent),
            contentAlignment = Alignment.Center,
        ) {
            Icon(painter = icon, contentDescription = null, tint = onSurface, modifier = Modifier.size(21.dp))
        }
        Crossfade(targetState = label, label = "shareOptionLabel") { shown ->
            Text(
                text = shown,
                // The column already says it.
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp, start = 2.dp, end = 2.dp).clearAndSetSemantics {},
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 15.sp),
                color = onSurface.copy(alpha = 0.8f),
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
