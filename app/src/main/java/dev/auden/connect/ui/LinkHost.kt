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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import com.music.bitchord.R
import com.music.bitchord.ui.components.ConfirmAlert
import dev.auden.connect.link.LinkManager
import dev.chrisbanes.haze.HazeState

/**
 * Everything the links draw over the app: the link screen, the question before unlinking and the note about Auden
 * Desktop. [onOpening] takes down whatever would stand over the screen, the player above all.
 */
@Composable
fun LinkHost(
    hazeState: HazeState,
    onboardingComplete: Boolean,
    somethingElseUp: () -> Boolean,
    onOpening: () -> Unit,
) {
    val context = LocalContext.current
    val session = LinkFlow.session
    val open = session.isOpen
    LaunchedEffect(open) { if (open) onOpening() }

    DesktopAnnouncement(hazeState, onboardingComplete) { open || somethingElseUp() }

    LinkFlow.unlinking?.let { computer ->
        ConfirmAlert(
            hazeState = hazeState,
            title = stringResource(R.string.link_unlink_title, computer.name),
            message = stringResource(R.string.link_unlink_message),
            confirmLabel = stringResource(R.string.link_unlink),
            onConfirm = {
                LinkManager.init(context.applicationContext)
                LinkManager.unlink(computer.id)
                LinkFlow.unlinking = null
            },
            onDismiss = { LinkFlow.unlinking = null },
        )
    }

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
