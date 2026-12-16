package com.music.bitchord.ui.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MicExternalOn
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.sharedui.resources.Res
import com.music.bitchord.sharedui.resources.karaoke_downloading
import com.music.bitchord.sharedui.resources.karaoke_failed_retry
import com.music.bitchord.sharedui.resources.karaoke_too_slow
import com.music.bitchord.sharedui.resources.karaoke_preparing
import com.music.bitchord.sharedui.resources.karaoke_start
import com.music.bitchord.sharedui.resources.karaoke_stop
import com.music.bitchord.sharedui.resources.karaoke_vocal_level
import com.music.bitchord.ui.haptics.Haptic
import com.music.bitchord.ui.haptics.rememberHaptics
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt

/**
 * Karaoke in the lyrics view: a microphone disc beside Translate, shown only while the playing song's lyrics are timed
 * word by word. Tapping it turns Karaoke on (the first time, the host asks before downloading its model); while it is
 * on a slider to its left sets how much of the original vocal stays, and a line over it says when the model is
 * downloading, the stems are being worked out, or it failed (tap the line to try again).
 */
@Composable
internal fun KaraokeControl(enabled: Boolean = true) {
    val settings = PlayerSettings
    val canSing by settings.karaokeCanSing.collectAsStateWithLifecycle()
    val status by settings.karaokeStatus.collectAsStateWithLifecycle()
    val on by settings.karaokeEnabled.collectAsStateWithLifecycle()
    if (!canSing || status == KaraokeUiStatus.Unavailable) return
    var tooSlowShown by remember { mutableStateOf(false) }
    val tooSlow = status == KaraokeUiStatus.TooSlow

    val saved by settings.karaokeVocalLevel.collectAsStateWithLifecycle()
    var level by remember { mutableFloatStateOf(saved) }
    LaunchedEffect(saved) { level = saved }
    val chrome = LocalPlayerChrome.current
    val haptics = rememberHaptics()
    val motion = spring<Float>(dampingRatio = 1f, stiffness = 300f)

    val busy = on && (status is KaraokeUiStatus.Downloading || status == KaraokeUiStatus.Processing)
    val failed = on && status is KaraokeUiStatus.Failed
    val note = when {
        tooSlow -> if (tooSlowShown) stringResource(Res.string.karaoke_too_slow) else null
        !on -> null
        status is KaraokeUiStatus.Downloading ->
            stringResource(Res.string.karaoke_downloading, "${((status as KaraokeUiStatus.Downloading).fraction * 100).roundToInt()}%")
        status == KaraokeUiStatus.Processing -> stringResource(Res.string.karaoke_preparing)
        status is KaraokeUiStatus.Failed -> stringResource(Res.string.karaoke_failed_retry)
        else -> null
    }
    val discAlpha by animateFloatAsState(if (on) 0.34f else 0.18f, motion, label = "karaokeDisc")
    val tint = when {
        !enabled || failed || tooSlow -> chromeWhite(0.42f)
        on -> Color.White.copy(alpha = if (chrome) CHROME_FULL_ALPHA else 1f)
        else -> chromeWhite(0.78f)
    }
    val description = stringResource(if (on) Res.string.karaoke_stop else Res.string.karaoke_start)

    Column(horizontalAlignment = Alignment.End) {
        AnimatedVisibility(
            visible = note != null,
            enter = fadeIn(motion),
            exit = fadeOut(motion),
        ) {
            Text(
                text = note.orEmpty(),
                color = chromeWhite(0.62f),
                fontSize = 11.sp,
                lineHeight = 14.sp,
                textAlign = TextAlign.End,
                modifier = Modifier
                    .widthIn(max = 220.dp)
                    .padding(bottom = 6.dp)
                    .clickable(
                        enabled = failed,
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { haptics.play(Haptic.Tap); settings.retryKaraoke() },
                    ),
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            AnimatedVisibility(
                visible = on && (status == KaraokeUiStatus.Ready || status == KaraokeUiStatus.Processing),
                enter = fadeIn(motion) + expandHorizontally(spring(dampingRatio = 1f, stiffness = 300f), expandFrom = Alignment.End),
                exit = fadeOut(motion) + shrinkHorizontally(spring(dampingRatio = 1f, stiffness = 300f), shrinkTowards = Alignment.End),
            ) {
                val label = stringResource(Res.string.karaoke_vocal_level)
                val set = { value: Float ->
                    level = value.coerceIn(0f, 1f)
                    settings.setKaraokeVocalLevel(level)
                }
                ThinSlider(
                    value = level,
                    onValueChange = set,
                    idleHeight = 6.dp,
                    activeHeight = 10.dp,
                    modifier = Modifier
                        .width(112.dp)
                        .padding(end = 10.dp)
                        .semantics {
                            contentDescription = label
                            stateDescription = "${(level * 100).roundToInt()}%"
                            progressBarRangeInfo = ProgressBarRangeInfo(level, 0f..1f)
                            setProgress { set(it); true }
                        },
                )
            }
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .additiveChrome(chrome)
                    .background(Color.White.copy(alpha = discAlpha))
                    .clickable(
                        enabled = enabled,
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {
                            if (tooSlow) {
                                haptics.play(Haptic.Tap)
                                if (tooSlowShown) settings.retryKaraoke() else tooSlowShown = true
                            } else {
                                haptics.play(if (on) Haptic.ToggleOff else Haptic.ToggleOn)
                                settings.setKaraokeEnabled(!on)
                            }
                        },
                    )
                    .semantics { contentDescription = description },
                contentAlignment = Alignment.Center,
            ) {
                if (busy) {
                    val fraction = (status as? KaraokeUiStatus.Downloading)?.fraction
                    if (fraction != null) {
                        CircularProgressIndicator(progress = { fraction }, modifier = Modifier.size(16.dp), color = tint, strokeWidth = 1.7.dp)
                    } else {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), color = tint, strokeWidth = 1.7.dp)
                    }
                } else {
                    Icon(Icons.Rounded.MicExternalOn, contentDescription = null, tint = tint, modifier = Modifier.size(19.dp))
                }
            }
        }
    }
}
