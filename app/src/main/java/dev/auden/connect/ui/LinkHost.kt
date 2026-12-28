package dev.auden.connect.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.unit.IntOffset
import dev.chrisbanes.haze.HazeState

/**
 * Everything the links draw over the app: the link screen, what is asked about a device and the note about Auden
 * Desktop. [onOpening] takes down whatever would stand over the screen, the player above all.
 */
@Composable
fun LinkHost(
    hazeState: HazeState,
    onboardingComplete: Boolean,
    somethingElseUp: () -> Boolean,
    onOpening: () -> Unit,
) {
    val session = LinkFlow.session
    val open = session.isOpen
    LaunchedEffect(open) { if (open) onOpening() }

    DesktopAnnouncement(hazeState, onboardingComplete) { open || somethingElseUp() }

    LinkFlow.asking?.let { DeviceAlerts(hazeState, it) }

    AnimatedVisibility(
        visible = open,
        enter = fadeIn(spring(dampingRatio = 1f, stiffness = 300f)) +
            slideInVertically(spring(1f, 300f, IntOffset.VisibilityThreshold)) { it / 12 },
        exit = fadeOut(spring(dampingRatio = 1f, stiffness = 300f)) +
            slideOutVertically(spring(1f, 300f, IntOffset.VisibilityThreshold)) { it / 12 },
    ) {
        BackHandler(enabled = open, onBack = session::close)
        LinkScreen(session)
    }
}
