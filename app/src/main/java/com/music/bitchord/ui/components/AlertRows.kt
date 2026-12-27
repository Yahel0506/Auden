package com.music.bitchord.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.music.bitchord.ui.haptics.Haptic
import com.music.bitchord.ui.haptics.rememberHaptics
import com.music.bitchord.ui.icons.SfIcons

/** Concentric with the card: its corner less the inset its boxes sit at. */
internal val ALERT_BOX_CORNER = ALERT_CORNER - ALERT_ACTION_INSET

/** The head of an alert that has something to choose or fill in: what it is, and a line on it. */
@Composable
internal fun AlertHeader(title: String, message: String? = null) {
    Column(
        Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 22.dp, bottom = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge.copy(fontSize = 17.sp, fontWeight = FontWeight.W600),
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
        )
        if (!message.isNullOrBlank()) {
            Text(
                text = message,
                modifier = Modifier.padding(top = 4.dp),
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp, lineHeight = 17.sp),
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                textAlign = TextAlign.Center,
            )
        }
    }
}

/** What is between an alert's head and its buttons, in boxes: it scrolls where the screen is too short for all of it. */
@Composable
internal fun ColumnScope.AlertBody(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .weight(1f, fill = false)
            .heightIn(max = 380.dp)
            .padding(horizontal = ALERT_ACTION_INSET)
            .clip(RoundedCornerShape(ALERT_BOX_CORNER).continuous())
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        content = content,
    )
    Spacer(Modifier.size(12.dp))
}

/** A box in an [AlertBody] that is only looked at, or holds a control of its own. */
@Composable
internal fun AlertBox(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(ALERT_BOX_CORNER).continuous())
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.09f))
            .padding(horizontal = 16.dp, vertical = 12.dp),
        content = content,
    )
}

/** A row of an [AlertBody] to press, in a box of its own: lit while it is [selected]. */
@Composable
internal fun AlertRow(
    label: String,
    onClick: (() -> Unit)?,
    detail: String? = null,
    selected: Boolean = false,
    /** Whether the one lit says so with a tick as well: where several can be. */
    ticked: Boolean = false,
    role: Role = Role.RadioButton,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable RowScope.() -> Unit)? = null,
) {
    val haptics = rememberHaptics()
    val onSurface = MaterialTheme.colorScheme.onSurface
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val fill by animateColorAsState(
        targetValue = onSurface.copy(alpha = if (selected) 0.28f else if (pressed) 0.16f else 0.09f),
        animationSpec = spring(dampingRatio = 1f, stiffness = 300f),
        label = "alertRowFill",
    )
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clip(RoundedCornerShape(ALERT_BOX_CORNER).continuous())
            .background(fill)
            .then(
                if (onClick == null) {
                    Modifier
                } else {
                    Modifier.selectable(
                        selected = selected,
                        interactionSource = interactionSource,
                        indication = null,
                        role = role,
                    ) {
                        haptics.play(Haptic.Select)
                        onClick()
                    }
                },
            )
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leading != null) {
            leading()
            Spacer(Modifier.width(12.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontSize = 16.sp,
                    fontWeight = if (selected) FontWeight.W600 else FontWeight.W400,
                ),
                color = onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (detail != null) {
                Text(
                    text = detail,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 15.sp),
                    color = onSurface.copy(alpha = if (selected) 0.8f else 0.6f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (ticked && selected) {
            Icon(SfIcons.Check, contentDescription = null, tint = onSurface, modifier = Modifier.padding(start = 10.dp).size(16.dp))
        }
        trailing?.invoke(this)
    }
}

/** Why the last attempt did not work, next to what was attempted. */
@Composable
internal fun AlertError(message: String?) {
    if (message.isNullOrBlank()) return
    Text(
        text = message,
        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp, lineHeight = 17.sp),
        color = MaterialTheme.colorScheme.error,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 10.dp),
    )
}
