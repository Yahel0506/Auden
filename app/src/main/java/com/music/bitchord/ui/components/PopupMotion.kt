package com.music.bitchord.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf

/** What a closing action runs through: plays the exit, then the action. Null outside a popup that animates. */
val LocalPopupExit = compositionLocalOf<((() -> Unit) -> Unit)?> { null }

/** [action] — which closes the popup — behind the exit animation, when there is one. */
@Composable
fun animatedExit(action: () -> Unit): () -> Unit {
    val exit = LocalPopupExit.current ?: return action
    return { exit(action) }
}
