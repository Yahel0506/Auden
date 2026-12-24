package com.music.bitchord.ui.replay.year

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.res.stringResource
import androidx.media3.session.MediaController
import com.music.bitchord.R
import com.music.bitchord.ui.screens.ReplayYearBadge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.data.settings.AppSettings

/**
 * The year story and its share sheet, as the app mounts them over everything.
 *
 * A function of its own rather than more of the app's body, which is already
 * as large as one JVM method is allowed to be. Back unwinds them in the order
 * they opened: the share sheet first, then the story.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReplayYearHost(year: ReplayYear?, open: Boolean, onClose: () -> Unit) {
    var sharing by rememberSaveable { mutableStateOf<YearSlide?>(null) }
    year ?: return
    val reduceMotion by AppSettings.reduceAnimation.collectAsStateWithLifecycle()

    BackHandler(enabled = open && sharing == null, onBack = onClose)
    BackHandler(enabled = open && sharing != null) { sharing = null }

    LaunchedEffect(open) { if (!open) sharing = null }
    val settle = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
    AnimatedVisibility(
        visible = open,
        modifier = Modifier.fillMaxSize(),
        enter = if (reduceMotion) EnterTransition.None else
            fadeIn(tween(240)) +
                scaleIn(tween(360, easing = settle), initialScale = 0.96f) +
                slideInVertically(tween(360, easing = settle)) { it / 28 },
        exit = if (reduceMotion) ExitTransition.None else
            fadeOut(tween(190)) +
                scaleOut(tween(220, easing = settle), targetScale = 0.98f) +
                slideOutVertically(tween(220, easing = settle)) { it / 36 },
    ) {
        val profile = dev.auden.profile.rememberProfileDisplay()
        ReplayYearStories(
            year = year,
            listener = profile.name.takeIf { !profile.isPlaceholder }?.trim()?.substringBefore(' ')?.takeIf { it.isNotBlank() },
            onClose = onClose,
            onShare = { slide -> sharing = slide },
            paused = !open || sharing != null,
        )
    }
    // Its own sheet: a card of the year story is shared as that card, as it
    // stood when it finished, not as one of the ordinary Replay's posters.
    sharing?.takeIf { open }?.let { slide ->
        ModalBottomSheet(
            onDismissRequest = { sharing = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.background,
        ) {
            val profile = dev.auden.profile.rememberProfileDisplay()
            ReplayYearShareSheet(
                year = year,
                slide = slide,
                holder = profile.name.takeIf { !profile.isPlaceholder }?.trim().orEmpty(),
                onDismiss = { sharing = null },
            )
        }
    }
}

/**
 * What the app keeps of the year story: the year Home offers, whether the story is open, and the button
 * that opens it. A function of its own, like [ReplayYearHost], so the app's body only holds one value.
 */
class ReplayYearEntry(
    val year: ReplayYear?,
    val open: Boolean,
    /** The Home button, or null when there is no year to tell. */
    val badge: ReplayYearBadge?,
    val close: () -> Unit,
)

/**
 * The year story's state. Read only while Home or the story is up ([homeShown]). The story has its own
 * soundtrack: whatever was playing stops for it, and stays stopped after, rather than coming back in under
 * the last card.
 */
@Composable
fun rememberReplayYearEntry(homeShown: Boolean, controller: MediaController?): ReplayYearEntry {
    var open by rememberSaveable { mutableStateOf(false) }
    val year = rememberReplayYear(active = homeShown || open)
    // The story's backdrop starts filming as soon as there is a year to tell, so it is ready before the story is opened.
    val context = androidx.compose.ui.platform.LocalContext.current
    LaunchedEffect(year) { year?.let { ReplayBackdropFilms.forYear(context, it) } }
    val description = year?.let { stringResource(R.string.replay_year_open, it.year.toString()) }
    val badge = remember(year, description) {
        year?.let { shown ->
            ReplayYearBadge(
                year = shown.year,
                artworkUrl = shown.data.summary.songs.firstOrNull()?.song?.thumbnailUrl,
                contentDescription = description.orEmpty(),
                onOpen = { open = true },
            )
        }
    }
    LaunchedEffect(open) { if (open) controller?.pause() }
    return ReplayYearEntry(year, open, badge) { open = false }
}
