package com.music.bitchord.ui.replay

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.data.stats.ReplaySummary
import com.music.bitchord.ui.components.LocalAppBackdrop
import com.music.bitchord.ui.components.backdrop.backdrops.layerBackdrop
import com.music.bitchord.ui.components.backdrop.backdrops.rememberLayerBackdrop
import com.music.bitchord.ui.components.isGlassSupported
import dev.chrisbanes.haze.HazeState

/**
 * The Auden Stats stories and the share alert, as the app mounts them over everything.
 *
 * A function of its own rather than more of the app's body, which is already as large as one JVM method is
 * allowed to be.
 */
@Composable
internal fun ReplayStoryHost(
    hazeState: HazeState,
    /** Nothing is drawn without one that has something in it. */
    summary: ReplaySummary?,
    holder: String,
    /** The card the story is opened at, or null while there is no story up. */
    story: ReplayStoryPage?,
    sharing: Boolean,
    /** The story card being shared, or null for the whole Replay. */
    sharePage: ReplayStoryPage?,
    onCloseStory: () -> Unit,
    onShareCard: (ReplayStoryPage) -> Unit,
    onCloseShare: () -> Unit,
) {
    val shown = summary?.takeUnless { it.isEmpty } ?: return
    val reduceDynamicBlur by AppSettings.reduceDynamicBlur.collectAsStateWithLifecycle()
    // The story as recorded for the share alert's glass: the app's own backdrop is the page under it.
    val storyBackdrop = rememberLayerBackdrop()
    val record = sharing && story != null && !reduceDynamicBlur && isGlassSupported()

    if (story != null) {
        Box(Modifier.fillMaxSize().then(if (record) Modifier.layerBackdrop(storyBackdrop) else Modifier)) {
            ReplayStories(
                summary = shown,
                start = story,
                onClose = onCloseStory,
                onShare = onShareCard,
                paused = sharing,
            )
        }
    }

    // Beside what is recorded, never inside it.
    if (sharing) {
        val backdrop = if (record) storyBackdrop else LocalAppBackdrop.current
        CompositionLocalProvider(LocalAppBackdrop provides backdrop) {
            ReplayShareAlert(
                hazeState = hazeState,
                summary = shown,
                holder = holder,
                page = sharePage,
                onDismiss = onCloseShare,
            )
        }
    }
}
