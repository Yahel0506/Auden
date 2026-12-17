package com.music.bitchord.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos

// The steps of the app's first composition under the launch splash: nothing but the shell, then the page, the top
// bar, the bottom bars. Each lands on frames of its own, so no one frame holds the main thread for all of it.
const val START_STAGE_PAGE = 1
const val START_STAGE_TOP_BAR = 2
const val START_STAGE_BOTTOM_BARS = 3
const val START_STAGE_DONE = START_STAGE_BOTTOM_BARS

/** Frames between two steps: the one that lands, and a few to let it be laid out and drawn. */
private const val START_STAGE_GAP_FRAMES = 3

/**
 * The step the app's first composition has reached. With [staged] off (every composition after the first launch's) it
 * is the last one from the start. [onSettled] is called once, when the last step is in and drawn.
 *
 * Lives here and not in `BitChordApp`, whose compiled body is at the JVM's size limit for a method.
 */
@Composable
fun rememberStartStage(staged: Boolean, onSettled: () -> Unit): Int {
    var stage by remember { mutableIntStateOf(if (staged) 0 else START_STAGE_DONE) }
    val settled by rememberUpdatedState(onSettled)
    LaunchedEffect(Unit) {
        while (stage < START_STAGE_DONE) {
            repeat(START_STAGE_GAP_FRAMES) { withFrameNanos { } }
            stage++
        }
        if (staged) {
            repeat(START_STAGE_GAP_FRAMES) { withFrameNanos { } }
            settled()
        }
    }
    return stage
}
