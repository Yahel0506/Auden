package com.music.bitchord.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.music.bitchord.ui.haptics.Haptic
import com.music.bitchord.ui.haptics.rememberHaptics
import kotlinx.coroutines.delay

/**
 * UiUi's stepper: less and more in one capsule, a hairline between them, each half shading while it is pressed. Held, it
 * goes on by itself, faster and faster.
 */
@Composable
fun GlassStepper(value: Int, range: IntRange, onChange: (Int) -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val label = MaterialTheme.colorScheme.onSurface
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    Row(
        modifier
            .size(94.dp, 32.dp)
            .clip(CircleShape)
            .background(if (dark) Color(0x2E747480) else Color(0x1F767680)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Half("\u2212", enabled && value > range.first, label, plus = false) { onChange(value - 1) }
        Box(Modifier.size(1.dp, 24.dp).background(label.copy(alpha = 0.3f)))
        Half("+", enabled && value < range.last, label, plus = true) { onChange(value + 1) }
    }
}

@Composable
private fun Half(name: String, enabled: Boolean, color: Color, plus: Boolean, onStep: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val shade by animateFloatAsState(if (pressed) 0.08f else 0f, spring(dampingRatio = 2f, stiffness = 2742f), label = "stepperHalf")
    val step by rememberUpdatedState(onStep)
    val on by rememberUpdatedState(enabled)
    val haptics = rememberHaptics()
    // Whether this press has stepped by itself, so that letting go does not step once more.
    val ran = remember { booleanArrayOf(false) }
    LaunchedEffect(pressed) {
        if (!pressed) return@LaunchedEffect
        ran[0] = false
        delay(500)
        var times = 0
        while (on) {
            ran[0] = true
            haptics.play(Haptic.Tick)
            step()
            delay(if (times++ < 5) 100 else 50)
        }
    }
    Box(
        Modifier
            .fillMaxHeight()
            .width(46.5.dp)
            .semantics { contentDescription = name }
            .clickable(interactionSource = interaction, indication = null, enabled = enabled, role = Role.Button) {
                if (!ran[0]) {
                    haptics.play(Haptic.Tick)
                    step()
                }
                ran[0] = false
            }
            .drawBehind {
                if (shade > 0f) drawRect(color.copy(alpha = shade))
                val ink = color.copy(alpha = if (enabled) 1f else 0.3f)
                val arm = 6.5.dp.toPx()
                val line = 1.7.dp.toPx()
                drawLine(ink, center - Offset(arm, 0f), center + Offset(arm, 0f), line, StrokeCap.Round)
                if (plus) drawLine(ink, center - Offset(0f, arm), center + Offset(0f, arm), line, StrokeCap.Round)
            },
    )
}
