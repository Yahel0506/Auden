package com.music.bitchord.ui.screens

import com.music.bitchord.ui.components.continuous
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.ui.components.PopupBox
import com.music.bitchord.ui.components.alertGlass
import com.music.bitchord.ui.components.animatedExit
import com.music.bitchord.ui.components.lightweightLiquidGlass
import com.music.bitchord.ui.components.popupCard
import com.music.bitchord.ui.components.rememberPopupMotion

/** Gives the Library's grid pill the app's liquid glass. Called once, when the app starts. */
fun installLibraryRecentsGlass() {
    LibraryRecentsMenu.pillGlass = { shape, fallback -> Modifier.lightweightLiquidGlass(shape, fallback) }
}

/**
 * The choice of what the Library's grid shows, as the app's liquid glass: the menu Replay's kind pill opens, hung
 * under the pill it was opened from. Composed outside the page (see [LibraryRecentsMenu]).
 */
@Composable
fun LibraryRecentsMenuHost() {
    val request = LibraryRecentsMenu.request ?: return
    val reduceBlur by AppSettings.reduceDynamicBlur.collectAsStateWithLifecycle()
    val shape = RoundedCornerShape(33.dp).continuous(com.music.bitchord.ui.components.SQUIRCLE_PILL_SMOOTHING)
    val motion = rememberPopupMotion()
    val gap = with(androidx.compose.ui.platform.LocalDensity.current) { 8.dp.roundToPx() }
    PopupBox(
        motion = motion,
        onDismiss = LibraryRecentsMenu::close,
        scrim = MaterialTheme.colorScheme.scrim.copy(alpha = .35f),
        alignment = Alignment.TopStart,
    ) {
        Column(
            Modifier
                .offset { IntOffset(request.anchor.left.toInt(), request.anchor.bottom.toInt() + gap) }
                .widthIn(min = 230.dp)
                .popupCard(motion, from = 0.9f, origin = TransformOrigin(0f, 0f))
                .clip(shape)
                .then(if (reduceBlur) Modifier.background(MaterialTheme.colorScheme.surface) else Modifier.alertGlass(shape))
                .clickable(
                    indication = null,
                    interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                    onClick = {},
                )
                .padding(vertical = 8.dp),
        ) {
            request.options.forEach { (mode, label) ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable(
                            onClick = animatedExit {
                                LibraryRecentsMenu.close()
                                if (mode != request.selected) request.onChoose(mode)
                            },
                        )
                        .padding(start = 20.dp, end = 24.dp, top = 13.dp, bottom = 13.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(24.dp), Alignment.Center) {
                        if (mode == request.selected) {
                            Icon(Icons.Rounded.Check, null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(20.dp))
                        }
                    }
                    Spacer(Modifier.width(10.dp))
                    Text(label, color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.titleMedium)
                }
            }
        }
    }
}
