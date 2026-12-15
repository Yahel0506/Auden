package com.music.bitchord.ui.screens

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.R
import com.music.bitchord.data.model.TopPick
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.ui.components.AppMixCoverVideos
import com.music.bitchord.ui.components.AppMixCoverVideos.CoverFilm
import com.music.bitchord.ui.components.PopupBox
import com.music.bitchord.ui.components.alertGlass
import com.music.bitchord.ui.components.popupCard
import com.music.bitchord.ui.components.rememberPopupMotion

/** The options of a generated Top Pick, opened by holding its card. */
object MixCoverMenu {
    var pick by mutableStateOf<TopPick?>(null)
        private set

    fun open(pick: TopPick) {
        this.pick = pick
    }

    fun close() {
        pick = null
    }
}

/**
 * "Animate cover" on a generated list's options: a cover that is not made, or did not finish or failed, is made again; while it
 * is being filmed the option shows a ring with its percentage; once made it offers to remake it from scratch, replacing the
 * current video when the new one is done.
 */
@Composable
fun MixCoverMenuHost() {
    val pick = MixCoverMenu.pick ?: return
    val context = LocalContext.current
    val reduceBlur by AppSettings.reduceDynamicBlur.collectAsStateWithLifecycle()
    val shape = RoundedCornerShape(28.dp)
    val motion = rememberPopupMotion()
    val state = AppMixCoverVideos.stateOf(pick.kind, pick.images, pick.title)
    PopupBox(
        motion = motion,
        onDismiss = MixCoverMenu::close,
        scrim = MaterialTheme.colorScheme.scrim.copy(alpha = .35f),
    ) {
        Column(
            Modifier
                .widthIn(min = 270.dp)
                .popupCard(motion, from = 0.9f)
                .clip(shape)
                .then(if (reduceBlur) Modifier.background(MaterialTheme.colorScheme.surface) else Modifier.alertGlass(shape))
                .clickable(
                    indication = null,
                    interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                    onClick = {},
                )
                .padding(vertical = 8.dp),
        ) {
            val filming = state as? CoverFilm.Filming
            val label = when (state) {
                is CoverFilm.Filming -> stringResource(R.string.animating_cover)
                CoverFilm.Ready -> stringResource(R.string.regenerate_cover)
                CoverFilm.Missing -> stringResource(R.string.animate_cover)
            }
            Row(
                Modifier
                    .fillMaxWidth()
                    .then(
                        if (filming != null) Modifier else Modifier.clickable {
                            val why = AppMixCoverVideos.animate(pick.kind, pick.images, pick.title, regenerate = state == CoverFilm.Ready)
                            if (why != null) {
                                Toast.makeText(context, context.getString(R.string.animate_cover_blocked, why), Toast.LENGTH_LONG).show()
                                MixCoverMenu.close()
                            }
                        },
                    )
                    .padding(start = 20.dp, end = 24.dp, top = 14.dp, bottom = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(28.dp), Alignment.Center) {
                    if (filming != null) {
                        CircularProgressIndicator(
                            progress = { filming.percent / 100f },
                            modifier = Modifier.size(24.dp),
                            strokeWidth = 2.5.dp,
                            color = MaterialTheme.colorScheme.onSurface,
                            trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.15f),
                        )
                    } else {
                        Icon(
                            if (state == CoverFilm.Ready) Icons.Rounded.Refresh else Icons.Rounded.PlayCircle,
                            null,
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                }
                Spacer(Modifier.width(12.dp))
                Text(label, color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                if (filming != null) {
                    Spacer(Modifier.width(12.dp))
                    Text(
                        "${filming.percent}%",
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
            }
        }
    }
}
