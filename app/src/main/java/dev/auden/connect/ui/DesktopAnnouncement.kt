package dev.auden.connect.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.music.bitchord.BuildConfig
import com.music.bitchord.R
import com.music.bitchord.ui.components.AlertAction
import com.music.bitchord.ui.components.AlertScaffold
import com.music.bitchord.ui.components.animatedExit
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.delay

private const val DESKTOP_RELEASES = "https://github.com/Yahel0506/Auden-PC/releases"
private const val PREFS = "auden_desktop_announcement"
private const val KEY_SEEN = "seen"

/** Long enough for the app to have opened and for the update check to have had its say. */
private const val SETTLE_MS = 2_500L

/**
 * Whether the one-time note about Auden Desktop may come up now. [onboardedThisRun] is the welcome having been on screen
 * since the process started: a new install hears of it on a later launch, not on the heels of the welcome.
 */
internal fun mayAnnounceDesktop(
    phone: Boolean,
    seen: Boolean,
    onboardingComplete: Boolean,
    onboardedThisRun: Boolean,
    somethingElseUp: Boolean,
): Boolean = phone && !seen && onboardingComplete && !onboardedThisRun && !somethingElseUp

private object Announcement {
    var onboardedThisRun = false

    /** On screen, or waiting under something that came up after it; kept until the listener closes it. */
    var showing by mutableStateOf(false)

    fun seen(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_SEEN, false)

    fun markSeen(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_SEEN, true).apply()
    }
}

/**
 * The note, once. [somethingElseUp] is asked again until it says no, so the note queues behind the app's other startup
 * dialogs and pages, and steps aside for one that arrives late.
 */
@Composable
internal fun DesktopAnnouncement(
    hazeState: HazeState,
    onboardingComplete: Boolean,
    somethingElseUp: () -> Boolean,
) {
    val context = LocalContext.current
    val busy by rememberUpdatedState(somethingElseUp)
    val onboarded by rememberUpdatedState(onboardingComplete)
    LaunchedEffect(Unit) {
        val phone = BuildConfig.CONNECT_PLATFORM == "android"
        if (!phone || Announcement.seen(context)) return@LaunchedEffect
        while (true) {
            if (!onboarded) Announcement.onboardedThisRun = true
            if (Announcement.onboardedThisRun) return@LaunchedEffect
            delay(SETTLE_MS)
            if (mayAnnounceDesktop(phone, Announcement.seen(context), onboarded, Announcement.onboardedThisRun, busy())) {
                break
            }
        }
        // Spent as it comes up, so that it is seen once however it is closed, the app being killed included.
        Announcement.markSeen(context)
        Announcement.showing = true
    }
    if (!Announcement.showing || somethingElseUp()) return

    val close = { Announcement.showing = false }
    AlertScaffold(hazeState = hazeState, onDismiss = close) {
        val tallest = (LocalConfiguration.current.screenHeightDp * 0.8f).dp
        Column(Modifier.heightIn(max = tallest).verticalScroll(rememberScrollState())) {
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 19.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = stringResource(R.string.link_announce_title),
                    style = MaterialTheme.typography.bodyLarge.copy(fontSize = 17.sp, fontWeight = FontWeight.W600),
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.semantics { heading() },
                )
                Text(
                    text = stringResource(R.string.link_announce_message),
                    modifier = Modifier.padding(top = 6.dp),
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp, lineHeight = 17.sp),
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                )
            }
            AlertAction(
                label = stringResource(R.string.link_announce_see),
                emphasised = true,
                onClick = animatedExit {
                    close()
                    runCatching {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(DESKTOP_RELEASES)))
                    }
                },
            )
            AlertAction(
                label = stringResource(R.string.link_computer),
                emphasised = false,
                onClick = animatedExit {
                    close()
                    LinkFlow.open(context)
                },
            )
            AlertAction(
                label = stringResource(R.string.link_announce_later),
                emphasised = false,
                onClick = animatedExit(close),
            )
        }
    }
}
