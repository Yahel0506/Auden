package com.music.bitchord.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.R
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.data.settings.DevicePreset
import com.music.bitchord.data.settings.DeviceRange
import com.music.bitchord.ui.components.LiquidSlider
import com.music.bitchord.ui.components.accentColor
import com.music.bitchord.ui.icons.SfIcons
import kotlin.math.roundToInt

/** How much the phone is given to draw, level by level: the phones each is for, and what comes on with it. */
@Composable
internal fun DevicePresetSlider(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val look by AppSettings.deviceLook.collectAsStateWithLifecycle(AppSettings.currentLook())
    val on = DevicePreset.of(look)
    // With settings of the listener's own the thumb waits at the level nearest to them.
    val shown = on ?: DevicePreset.nearest(look)
    val recommended = remember { DevicePreset.recommended(context) }
    val last = DevicePreset.entries.lastIndex
    val quiet = MaterialTheme.colorScheme.onSurfaceVariant
    Column(modifier.fillMaxWidth().padding(horizontal = ROW_INSET, vertical = 14.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.device_preset_level, shown.ordinal + 1),
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum"),
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(rangeName(shown.range), style = MaterialTheme.typography.bodyMedium, color = quiet, maxLines = 1)
        }
        LiquidSlider(
            value = shown.ordinal / last.toFloat(),
            onValueChange = { at ->
                val level = DevicePreset.entries[(at * last).roundToInt().coerceIn(0, last)]
                if (DevicePreset.of(AppSettings.currentLook()) != level) AppSettings.applyPreset(level)
            },
            steps = last - 1,
            modifier = Modifier.padding(vertical = 8.dp),
        )
        val note = when (on) {
            null -> R.string.device_preset_custom
            recommended -> R.string.device_preset_recommended
            else -> null
        }
        // Its line is kept when there is nothing to say, so that the page stays put under the thumb.
        Text(
            note?.let { stringResource(it) }.orEmpty(),
            style = MaterialTheme.typography.bodySmall,
            color = quiet,
            minLines = 1,
            modifier = Modifier.padding(bottom = 6.dp),
        )
        // From what is the last to be given up to the first, so that what is on always runs from the start: the slider
        // lights them one after another.
        Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
            Feature(SfIcons.PresetMotion, stringResource(R.string.preset_animations), !look.reduceAnimation)
            Feature(SfIcons.PresetSeeThrough, stringResource(R.string.solid_transparency), !look.solid || look.solidTransparency)
            Feature(SfIcons.PresetCovers, stringResource(R.string.download_animated_covers), look.animatedCovers)
        }
        Row(Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 2.dp)) {
            val glass = if (!look.solid && look.lightGlass) R.string.light_glass else R.string.glass_material_glass
            Feature(SfIcons.PresetGlass, stringResource(glass), !look.solid)
            Feature(SfIcons.PresetLyrics, stringResource(R.string.preset_lyrics_blur), look.lyricsBlur)
            Feature(SfIcons.PresetVideo, stringResource(R.string.background_video), look.backgroundVideo)
        }
    }
}

/** One of the things a level brings: a tile full of the accent when it does, an empty one when not. */
@Composable
private fun RowScope.Feature(icon: ImageVector, name: String, on: Boolean) {
    val accent = accentColor()
    val scheme = MaterialTheme.colorScheme
    val state = stringResource(if (on) R.string.enabled else R.string.off)
    val ground by animateColorAsState(if (on) accent else scheme.onSurface.copy(alpha = 0.07f), featureSpring, label = "featureGround")
    val ink by animateColorAsState(
        when {
            !on -> scheme.onSurfaceVariant.copy(alpha = 0.5f)
            accent.luminance() > 0.5f -> Color.Black
            else -> Color.White
        },
        featureSpring, label = "featureInk",
    )
    val words by animateColorAsState(if (on) scheme.onSurface else scheme.onSurfaceVariant.copy(alpha = 0.7f), featureSpring, label = "featureName")
    Column(
        Modifier.weight(1f).padding(horizontal = 4.dp).semantics(mergeDescendants = true) { stateDescription = state },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(48.dp).drawBehind { drawRoundRect(ground, cornerRadius = CornerRadius(14.dp.toPx())) },
            contentAlignment = Alignment.Center,
        ) { Icon(icon, contentDescription = null, tint = ink, modifier = Modifier.size(24.dp)) }
        Text(
            name,
            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
            color = words,
            textAlign = TextAlign.Center,
            minLines = 2,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 6.dp),
        )
    }
}

private val featureSpring = spring<Color>(dampingRatio = 1f, stiffness = 300f)

@Composable
private fun rangeName(range: DeviceRange): String {
    val entry = stringResource(R.string.device_preset_low)
    val mid = stringResource(R.string.device_preset_mid)
    val high = stringResource(R.string.device_preset_high)
    return when (range) {
        DeviceRange.ENTRY -> entry
        DeviceRange.ENTRY_TO_MID -> "$entry – $mid"
        DeviceRange.MID -> mid
        DeviceRange.MID_TO_HIGH -> "$mid – $high"
        DeviceRange.HIGH -> high
    }
}
