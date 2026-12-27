package com.music.bitchord.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.data.settings.AppSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first

// The steps of the app's first composition under the launch splash: nothing but the shell, then the page, the top
// bar, the bottom bars. Each lands on frames of its own, so no one frame holds the main thread for all of it.
const val START_STAGE_PAGE = 1
const val START_STAGE_TOP_BAR = 2
const val START_STAGE_BOTTOM_BARS = 3
const val START_STAGE_DONE = START_STAGE_BOTTOM_BARS

/** Frames between two steps: the one that lands, and a few to let it be laid out and drawn. */
private const val START_STAGE_GAP_FRAMES = 3

/**
 * What stands in front of the app while it starts. The first-run setup covers all of it, and Home, its bars and their
 * glass used to be composed and drawn under it the whole time; now they wait until the setup is about to leave.
 */
object StartCover {
    /** The launch splash is still up, playing its own video. True until the app says otherwise on its first composition. */
    var splashing by mutableStateOf(true)
        internal set

    /** Set by the setup on its last page, so the app is standing when it slides away. */
    var appWanted by mutableStateOf(false)

    /** How far a first launch has got: nothing to wait for, on the setup's first page, or on the ones after it. */
    private enum class Setup { NONE, OPENING, UNDER_WAY }

    private val setup = MutableStateFlow(Setup.NONE)

    /** The splash is up and the setup comes after it. Only ever said by the launch splash, so nowhere else waits. */
    fun setupBegins() { setup.value = Setup.OPENING }

    /** Its first page, where the logo lands and its video plays, has been left. */
    fun setupOpened() { setup.compareAndSet(Setup.OPENING, Setup.UNDER_WAY) }

    /** The app is wanted, or the setup gone. */
    fun setupEnds() { setup.value = Setup.NONE }

    val isOpening: Boolean get() = setup.value == Setup.OPENING
    val isSettingUp: Boolean get() = setup.value != Setup.NONE

    /** For what can load behind the setup, but not over its opening. */
    suspend fun awaitOpening() { setup.first { it != Setup.OPENING } }

    /** For work that nothing in the setup needs. */
    suspend fun awaitSetup() { setup.first { it == Setup.NONE } }
}

/**
 * The step the app's first composition has reached. With [staged] off (every composition after the first launch's) it
 * is the last one from the start, unless the first-run setup covers the app: then it is held at nothing until the setup
 * asks for it or is done. [onSettled] is called once, when the last step is in and drawn, or at once if it is held.
 *
 * Lives here and not in `BitChordApp`, whose compiled body is at the JVM's size limit for a method.
 */
@Composable
fun rememberStartStage(staged: Boolean, onSettled: () -> Unit): Int {
    val setUp by AppSettings.onboardingComplete.collectAsStateWithLifecycle()
    val held = !setUp && !StartCover.appWanted
    var stage by remember { mutableIntStateOf(if (staged || held) 0 else START_STAGE_DONE) }
    var told by remember { mutableStateOf(!staged) }
    val settled by rememberUpdatedState(onSettled)
    SideEffect { StartCover.splashing = staged }
    LaunchedEffect(held) {
        while (!held && stage < START_STAGE_DONE) {
            repeat(START_STAGE_GAP_FRAMES) { withFrameNanos { } }
            stage++
        }
        if (!told) {
            repeat(START_STAGE_GAP_FRAMES) { withFrameNanos { } }
            told = true
            settled()
        }
    }
    return stage
}
