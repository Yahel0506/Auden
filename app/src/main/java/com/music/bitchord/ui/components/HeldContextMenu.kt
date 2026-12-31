package com.music.bitchord.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.music.bitchord.data.model.BrowseType
import com.music.bitchord.data.model.CARD_ART_PX
import com.music.bitchord.data.model.ROW_ART_PX
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.artworkAt
import com.music.bitchord.ui.components.backdrop.Backdrop
import com.music.bitchord.ui.icons.SfIcons
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import dev.auden.metadata.edited

/**
 * The menu of something *held*: a row, a card or the mini player turns into it, as a ⋮ does into the one it opens
 * ([IosMenuPopover]). It leaves its place and takes the panel's shape as the glass comes in under it, its cover becoming the
 * one at the top of the panel, which says what the menu is about now that the item is not in its list; closing, it goes
 * back into its place.
 *
 * [item] and [held] come and go together: non-null while the menu is wanted, null once anything has closed it.
 */
@Composable
fun <T : Any> HeldContextMenu(
    item: T?,
    held: HeldItem?,
    backdrop: Backdrop,
    onDismiss: () -> Unit,
    /** What is at the top of the panel: the item again, small, or as a card where it was the player's bar that was held. */
    header: @Composable (T) -> Unit,
    actions: @Composable (T) -> Unit,
) {
    // Kept for the way out, when the caller has let go of it.
    var last by remember { mutableStateOf<HeldItem?>(null) }
    if (held != null && held !== last) last = held
    val onBar = last?.source?.isBubble == true
    val screenWidth = LocalConfiguration.current.screenWidthDp.dp
    MorphMenu(
        item = item.takeIf { held != null },
        anchor = null,
        held = held,
        onDismiss = onDismiss,
        backdrop = backdrop,
        // The bar's is about as wide as the bar is folded, and has room for its card.
        menuWidth = { if (onBar) compactMiniPlayerWidth(screenWidth) + 64.dp else HELD_MENU_WIDTH },
        additive = true,
        place = { screen, button, size, top, bottom, margin ->
            val lowest = (bottom - size.height).coerceAtLeast(top)
            val most = (screen.width - margin - size.width).coerceAtLeast(margin)
            if (button == null || onBar) {
                // Standing where the bar does, the middle over its middle.
                val foot = min(bottom, button?.bottom?.roundToInt() ?: bottom)
                val x = (button?.center?.x ?: (screen.width / 2f)) - size.width / 2f
                MorphPlace(IntOffset(x.roundToInt().coerceIn(margin, most), (foot - size.height).coerceIn(top, lowest)), hangs = 1f)
            } else {
                // Over the item, its corner on the item's own, as far as the screen lets it.
                val inset = HELD_COVER_INSET.roundToPx()
                val right = button.width < screen.width * 0.6f && button.center.x > screen.width / 2f
                val x = if (right) button.right.roundToInt() - size.width else button.left.roundToInt() - inset / 2
                val y = (button.top.roundToInt() - inset / 2).coerceIn(top, lowest)
                val along = (button.center.y - y) / max(1, size.height)
                MorphPlace(IntOffset(x.coerceIn(margin, most), y), hangs = if (along > 0.5f) 1f else 0f)
            }
        },
        header = { CompositionLocalProvider(LocalPlayerBarMenu provides onBar) { header(it) } },
    ) {
        CompositionLocalProvider(LocalPlayerBarMenu provides onBar) { actions(it) }
    }
}

/** A song at the top of its menu. [onClick] opens its album; null where that isn't known. */
@Composable
fun HeldSongHeader(song: Song, onClick: (() -> Unit)?) {
    if (LocalPlayerBarMenu.current) {
        PlayerMenuCard(
            song,
            Modifier.then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(start = 6.dp, end = 6.dp, top = 6.dp),
        )
    } else {
        HeldHeader(rememberRemoteArtworkUrl(song)?.artworkAt(ROW_ART_PX), song.edited().title, song.edited().artist, round = false, onClick)
    }
}

/** An album, a playlist or an artist at the top of its menu. */
@Composable
fun HeldBrowseHeader(target: BrowseTarget, onClick: (() -> Unit)?) =
    HeldHeader(target.thumbnailUrl?.artworkAt(CARD_ART_PX), target.title, target.subtitle, target.type == BrowseType.ARTIST, onClick)

@Composable
private fun HeldHeader(cover: String?, title: String, subtitle: String, round: Boolean, onClick: (() -> Unit)?) {
    val colors = iosMenuColors()
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val shape = if (round) CircleShape else RoundedCornerShape(10.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .background(if (pressed) colors.pressed else Color.Transparent)
            .then(
                if (onClick != null) {
                    Modifier.clickable(interactionSource = interaction, indication = null, onClick = onClick)
                } else {
                    Modifier
                },
            )
            .padding(start = HELD_COVER_INSET, end = 16.dp, top = HELD_COVER_INSET, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(HELD_COVER).clip(shape).background(colors.pressed), contentAlignment = Alignment.Center) {
            if (cover == null) {
                Icon(SfIcons.MusicNote, null, tint = colors.secondaryLabel, modifier = Modifier.size(22.dp))
            } else {
                AsyncImage(model = cover, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.size(HELD_COVER))
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                title,
                color = colors.label,
                fontSize = 16.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle.isNotBlank()) {
                Text(subtitle, color = colors.secondaryLabel, fontSize = 14.sp, lineHeight = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (onClick != null) {
            Spacer(Modifier.width(8.dp))
            Icon(SfIcons.ChevronRight, null, tint = colors.secondaryLabel, modifier = Modifier.size(15.dp))
        }
    }
}

/** A little more than a button's menu, for the cover and the title at its top. */
private val HELD_MENU_WIDTH = 280.dp
