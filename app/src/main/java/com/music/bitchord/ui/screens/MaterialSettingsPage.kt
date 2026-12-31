package com.music.bitchord.ui.screens

import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.music.bitchord.R
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.artworkAt
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.ui.components.BottomTab
import com.music.bitchord.ui.components.GlassNavBar
import com.music.bitchord.ui.components.IosMenuPopover
import com.music.bitchord.ui.components.IosMenuRow
import com.music.bitchord.ui.components.LocalAppBackdrop
import com.music.bitchord.ui.components.LocalGlassExport
import com.music.bitchord.ui.components.MenuAnchor
import com.music.bitchord.ui.components.SquirclePillShape
import com.music.bitchord.ui.components.backdrop.backdrops.layerBackdrop
import com.music.bitchord.ui.components.backdrop.backdrops.rememberLayerBackdrop
import com.music.bitchord.ui.components.floatingtabbar.FloatingTabBarInlineBehavior
import com.music.bitchord.ui.components.floatingtabbar.rememberFloatingTabBarScrollConnection
import com.music.bitchord.ui.components.glassContentColor
import com.music.bitchord.ui.components.glassPress
import com.music.bitchord.ui.components.isGlassSupported
import com.music.bitchord.ui.components.menuAnchor
import com.music.bitchord.ui.components.navGlass
import com.music.bitchord.ui.icons.BitChordIcons
import com.music.bitchord.ui.icons.SfIcons
import dev.auden.metadata.edited

/** The material's own page: the glass over the current cover, held at the top, and what changes it under it. */
@Composable
internal fun MaterialSettingsPage(song: Song?, contentPadding: PaddingValues, modifier: Modifier = Modifier) {
    val direction = LocalLayoutDirection.current
    // The page as its menus see it: they open over it, past the edges of the preview.
    val page = rememberLayerBackdrop()
    val ground = MaterialTheme.colorScheme.background
    val sorts = listOf(
        stringResource(R.string.sort_default),
        stringResource(R.string.sort_title_toggle),
        stringResource(R.string.sort_date_added_toggle),
    )
    var sort by rememberSaveable { mutableIntStateOf(0) }
    // Where each menu hangs from, while it is open.
    var dropdown by remember { mutableStateOf<Rect?>(null) }
    var menu by remember { mutableStateOf<Rect?>(null) }

    Box(modifier.fillMaxSize()) {
        Column(
            Modifier
                .fillMaxSize()
                .layerBackdrop(page)
                .background(ground)
                .padding(
                    start = contentPadding.calculateStartPadding(direction),
                    end = contentPadding.calculateEndPadding(direction),
                    top = contentPadding.calculateTopPadding(),
                ),
        ) {
            SettingsPageTitle(stringResource(R.string.material_settings))
            GlassPreview(
                song = song,
                sort = sorts[sort],
                onDropdown = { dropdown = it },
                onMenu = { menu = it },
                modifier = Modifier.padding(horizontal = 20.dp).fillMaxWidth().height(PREVIEW_HEIGHT),
            )
            Column(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = contentPadding.calculateBottomPadding()),
            ) {
                val solid by AppSettings.solidMaterial.collectAsStateWithLifecycle()
                val seeThrough by AppSettings.solidTransparency.collectAsStateWithLifecycle()
                val glass = isGlassSupported()
                SettingsGroup(topSpacing = 14.dp) {
                    MaterialRow()
                    if (glass) {
                        RowDivider(start = ROW_INSET)
                        if (solid) {
                            SolidTransparencyRow()
                        } else {
                            GlassStyleRow()
                            RowDivider(start = ROW_INSET)
                            LightGlassRow()
                        }
                        if (!solid || seeThrough) {
                            RowDivider(start = ROW_INSET)
                            GlassOpacityRow()
                        }
                    }
                    RowDivider(start = ROW_INSET)
                    GlassAccentRow()
                }
            }
        }

        IosMenuPopover(item = dropdown, anchor = dropdown, onDismiss = { dropdown = null }, backdrop = page) {
            sorts.forEachIndexed { index, label ->
                IosMenuRow(
                    label = label,
                    icon = if (index == sort) Icons.Rounded.Check else null,
                    leading = if (index == sort) null else ({ Spacer(Modifier.size(22.dp)) }),
                    onClick = {
                        sort = index
                        dropdown = null
                    },
                )
            }
        }
        IosMenuPopover(item = menu, anchor = menu, onDismiss = { menu = null }, backdrop = page) {
            listOf(
                R.string.play_next to Icons.Rounded.PlaylistPlay,
                R.string.add_to_queue to Icons.Rounded.QueueMusic,
                R.string.add_to_playlist to Icons.Rounded.PlaylistAdd,
                R.string.share to Icons.Rounded.Share,
            ).forEach { (label, icon) ->
                IosMenuRow(label = stringResource(label), icon = icon, onClick = { menu = null })
            }
        }
    }
}

/**
 * The app's own glass over the cover, to be used: the nav bar, a back button, a dropdown and a menu. The cover is dragged
 * about under them.
 */
@Composable
private fun GlassPreview(
    song: Song?,
    sort: String,
    onDropdown: (Rect?) -> Unit,
    onMenu: (Rect?) -> Unit,
    modifier: Modifier,
) {
    val cover = rememberLayerBackdrop()
    var pan by remember(song?.videoId) { mutableStateOf(Offset.Zero) }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val home = stringResource(R.string.home)
    val library = stringResource(R.string.library)
    val search = stringResource(R.string.search)
    val tabs = remember(home, library, search) {
        listOf(
            BottomTab(home, BitChordIcons.Home),
            BottomTab(library, BitChordIcons.TabLibrary),
            BottomTab(search, BitChordIcons.TabSearch),
        )
    }
    val scroll = rememberFloatingTabBarScrollConnection(inlineBehavior = FloatingTabBarInlineBehavior.Never)
    BoxWithConstraints(modifier.clip(RoundedCornerShape(28.dp))) {
        val side = maxOf(maxWidth, maxHeight) * COVER_ZOOM
        val reach = with(LocalDensity.current) { Offset((side - maxWidth).toPx() / 2f, (side - maxHeight).toPx() / 2f) }
        Box(
            Modifier
                .fillMaxSize()
                .layerBackdrop(cover)
                // Something for the glass to bend with no song, or before its cover is in.
                .background(Brush.linearGradient(listOf(Color(0xFFFF5E62), Color(0xFF7B4DFF), Color(0xFF12C2E9))))
                .pointerInput(reach) {
                    detectDragGestures { change, delta ->
                        change.consume()
                        pan = Offset(
                            (pan.x + delta.x).coerceIn(-reach.x, reach.x),
                            (pan.y + delta.y).coerceIn(-reach.y, reach.y),
                        )
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            AsyncImage(
                model = song?.edited()?.thumbnailUrl.artworkAt(COVER_PX),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .requiredSize(side)
                    .graphicsLayer {
                        translationX = pan.x
                        translationY = pan.y
                    },
            )
        }
        CompositionLocalProvider(LocalAppBackdrop provides cover, LocalGlassExport provides null) {
            val ink = glassContentColor()
            Row(
                Modifier.fillMaxWidth().padding(14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // It presses as the real one does, and leads nowhere: there is the bar's own to go back with.
                Box(
                    Modifier
                        .size(46.dp)
                        .glassPress(CircleShape)
                        .navGlass(CircleShape)
                        .clip(CircleShape)
                        .clickable {},
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(SfIcons.ArrowBack, contentDescription = stringResource(R.string.back), tint = ink, modifier = Modifier.size(22.dp))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Row(
                        Modifier
                            .height(46.dp)
                            .menuAnchor()
                            .glassPress(SquirclePillShape())
                            .navGlass(SquirclePillShape())
                            .clip(SquirclePillShape())
                            .clickable { onDropdown(MenuAnchor.consume()) }
                            .padding(start = 16.dp, end = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(sort, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Spacer(Modifier.width(4.dp))
                        Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = null, tint = ink, modifier = Modifier.size(20.dp))
                    }
                    Box(
                        Modifier
                            .size(46.dp)
                            .menuAnchor()
                            .glassPress(CircleShape)
                            .navGlass(CircleShape)
                            .clip(CircleShape)
                            .clickable { onMenu(MenuAnchor.consume()) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Rounded.MoreHoriz, contentDescription = null, tint = ink, modifier = Modifier.size(22.dp))
                    }
                }
            }
            GlassNavBar(
                tabs = tabs,
                selectedIndex = tab,
                onTabSelected = { tab = it },
                scrollConnection = scroll,
                song = null,
                isPlaying = false,
                isLoading = false,
                onPlayPause = {},
                onNext = {},
                onPrevious = {},
                onExpand = {},
                // In a box in the middle of a page it has no system bar to stand clear of.
                modifier = Modifier.align(Alignment.BottomCenter).consumeWindowInsets(WindowInsets.navigationBars),
            )
        }
    }
}

private val PREVIEW_HEIGHT = 240.dp
private const val COVER_ZOOM = 1.3f
private const val COVER_PX = 1080
