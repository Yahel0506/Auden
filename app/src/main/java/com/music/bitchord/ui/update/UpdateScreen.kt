package com.music.bitchord.ui.update

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect
import com.music.bitchord.data.settings.AppSettings
import kotlinx.coroutines.launch
import com.music.bitchord.ui.components.IosMenuPopover
import com.music.bitchord.ui.components.IosMenuRow
import com.music.bitchord.ui.components.LocalGlassExport
import com.music.bitchord.ui.components.backdrop.backdrops.rememberLayerBackdrop
import com.music.bitchord.ui.components.backdrop.backdrops.layerBackdrop
import com.music.bitchord.ui.components.menuAnchor
import com.music.bitchord.ui.components.glassPress
import com.music.bitchord.ui.components.navGlass
import com.music.bitchord.ui.components.MenuAnchor
import com.music.bitchord.ui.components.LocalAppBackdrop
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.halilibo.richtext.markdown.Markdown
import com.halilibo.richtext.ui.RichTextStyle
import com.halilibo.richtext.ui.material3.RichText
import com.music.bitchord.R
import com.music.bitchord.ui.components.lightweightLiquidGlass
import com.music.bitchord.data.AppUpdateChecker
import com.music.bitchord.ui.icons.SfIcons
import com.music.bitchord.ui.welcome.GlassPill
import com.music.bitchord.ui.welcome.WelcomeVideo

/** What the download button at the foot of [UpdateScreen] does; null hides the whole foot (the Settings page). */
class UpdateActions(
    val onDownload: () -> Unit,
    val onCancel: () -> Unit,
    val onInstall: () -> Unit,
)

/**
 * The page for an update and for "What's new in this update" in Settings: the logo's intro and loop of drops at the
 * top, the version under it, and the whole changelog in a container with Liquid Glass's look (its film and rim,
 * without its effects). With [actions], a download button stays at the foot with its progress bar above it; the
 * back button stays at the top left either way, and a ⋯ at the top right chooses whether betas are offered, calling
 * [onUpdateFound] when that choice turns one up.
 */
@Composable
fun UpdateScreen(
    version: String,
    notes: String?,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    actions: UpdateActions? = null,
    onUpdateFound: () -> Unit = {},
) {
    val p = com.music.bitchord.ui.welcome.welcomePalette()
    com.music.bitchord.ui.theme.SystemBarIcons(dark = p.light)
    // The page itself, recorded for the glass of the buttons and of the menu over it.
    val page = rememberLayerBackdrop()
    val betas by AppSettings.betaUpdates.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var menu by remember { mutableStateOf<Rect?>(null) }
    Box(
        modifier
            .fillMaxSize()
            .pointerInput(Unit) { detectTapGestures { } },
    ) {
        Column(Modifier.fillMaxSize().layerBackdrop(page).background(p.bg)) {
            Column(
                Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
            ) {
                // The video is square; a band of its middle is what shows.
                BoxWithConstraints(Modifier.fillMaxWidth().statusBarsPadding().height(250.dp).clip(RoundedCornerShape(0.dp)), contentAlignment = Alignment.Center) {
                    WelcomeVideo(
                        intro = p.intro, loop = p.logoLoop, play = true,
                        modifier = Modifier.requiredSize(maxWidth * 0.82f), square = false,
                    )
                }
                Text(
                    text = stringResource(R.string.update_screen_version, com.music.bitchord.data.AppVersion.label(version)),
                    color = p.fg,
                    fontSize = 34.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-1).sp,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
                )
                Spacer(Modifier.height(16.dp))
                ChangelogCard(notes)
                Spacer(Modifier.height(24.dp))
            }
            if (actions != null) {
                DownloadFoot(actions)
            }
        }
        CompositionLocalProvider(LocalAppBackdrop provides page, LocalGlassExport provides null) {
            Row(
                Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                GlassCircle(onClick = onBack) {
                    Icon(SfIcons.ArrowBack, contentDescription = stringResource(R.string.back), tint = p.fg)
                }
                GlassCircle(onClick = { menu = MenuAnchor.consume() }) {
                    Icon(Icons.Rounded.MoreHoriz, contentDescription = stringResource(R.string.more), tint = p.fg)
                }
            }
        }
        IosMenuPopover(item = menu, anchor = menu, onDismiss = { menu = null }, backdrop = page) {
            Column(Modifier.padding(vertical = 8.dp)) {
                IosMenuRow(
                    label = stringResource(R.string.update_screen_betas),
                    icon = if (betas) Icons.Rounded.Check else null,
                    leading = if (betas) null else ({ Spacer(Modifier.size(22.dp)) }),
                    onClick = {
                        menu = null
                        AppSettings.setBetaUpdates(!betas)
                        scope.launch { if (AppUpdateChecker.check()) onUpdateFound() }
                    },
                )
            }
        }
    }
}

/** A button of the page's glass, which the ⋯ menu can grow out of. */
@Composable
private fun GlassCircle(onClick: () -> Unit, content: @Composable () -> Unit) {
    Box(
        Modifier
            .size(46.dp)
            .menuAnchor()
            .glassPress(CircleShape)
            .navGlass(CircleShape)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { content() }
}

/** The changelog's container, in the app's glass without its blur and refraction. */
@Composable
private fun ChangelogCard(notes: String?) {
    val p = com.music.bitchord.ui.welcome.welcomePalette()
    val shape = RoundedCornerShape(34.dp)
    Column(
        Modifier
            .padding(horizontal = 20.dp)
            .fillMaxWidth()
            // The glass every liquid-glass surface is made of — its film, its rim lit from above and the black line at its
            // ends — without the blur and the lens, which have nothing here to sample.
            .lightweightLiquidGlass(shape, fallbackColor = p.fg.copy(alpha = 0.08f))
            .padding(20.dp),
    ) {
        if (notes.isNullOrBlank()) {
            Text(stringResource(R.string.whats_new_none), color = p.fg.copy(alpha = 0.6f), fontSize = 16.sp)
        } else {
            // One dropdown per module of the app, each closed until its row is pressed.
            com.music.bitchord.ui.components.ChangelogDropdowns(
                notes = notes,
                contentColor = p.fg,
                secondaryColor = p.fg.copy(alpha = 0.6f),
                ruleColor = p.fg.copy(alpha = 0.14f),
            )
        }
    }
}

/** Always at the foot: the progress bar once a download is on, and the button that starts, finishes or retries it. */
@Composable
private fun DownloadFoot(actions: UpdateActions) {
    val p = com.music.bitchord.ui.welcome.welcomePalette()
    val state by AppUpdateChecker.download.collectAsStateWithLifecycle()
    Column(
        Modifier
            .fillMaxWidth()
            .background(Brush.verticalGradient(listOf(Color.Transparent, p.bg.copy(alpha = 0.92f), p.bg)))
            .navigationBarsPadding()
            .padding(horizontal = 24.dp)
            .padding(top = 16.dp, bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        when (val s = state) {
            is AppUpdateChecker.DownloadState.Downloading -> {
                ProgressBar(s.fraction)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(
                        stringResource(R.string.update_screen_downloading, (s.fraction * 100).toInt()),
                        color = p.fg.copy(alpha = 0.7f), fontSize = 14.sp,
                    )
                    Text(
                        stringResource(R.string.cancel),
                        color = MaterialTheme.colorScheme.primary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clickable(onClick = actions.onCancel),
                    )
                }
                GlassPill(stringResource(R.string.update_screen_download), onClick = {}, enabled = false)
            }
            is AppUpdateChecker.DownloadState.Ready -> {
                ProgressBar(1f)
                GlassPill(stringResource(R.string.install_now), onClick = actions.onInstall)
            }
            is AppUpdateChecker.DownloadState.Failed -> {
                Text(s.message, color = Color(0xFFFF6B6B), fontSize = 14.sp)
                GlassPill(stringResource(R.string.try_again), onClick = actions.onDownload)
            }
            AppUpdateChecker.DownloadState.Idle ->
                GlassPill(stringResource(R.string.update_screen_download), onClick = actions.onDownload)
        }
    }
}

@Composable
private fun ProgressBar(fraction: Float) {
    val p = com.music.bitchord.ui.welcome.welcomePalette()
    Box(
        Modifier
            .fillMaxWidth()
            .height(6.dp)
            .clip(CircleShape)
            .background(p.fg.copy(alpha = 0.18f)),
    ) {
        Box(
            Modifier
                .fillMaxWidth(fraction.coerceIn(0f, 1f))
                .height(6.dp)
                .clip(CircleShape)
                .background(p.fg),
        )
    }
}
