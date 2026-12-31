package com.music.bitchord.ui.player

/**
 * What a page moves for its own sake, and the moments it is to hold still for: the player on its way, and a panel over the
 * page. Every frame of it is the page drawn again under the glass, just when those need the frame. Read on the main thread,
 * in a frame's own turn.
 */
object AmbientMotion {
    /** Whether the player is on its way up or down. */
    var playerMoves: () -> Boolean = { false }

    /** How many panels are over the page. */
    var panels = 0

    val waits: Boolean get() = panels > 0 || playerMoves()
}
