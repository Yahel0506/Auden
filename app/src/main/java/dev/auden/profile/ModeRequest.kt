package dev.auden.profile

/** What asking for a mode calls for, given the one on screen and whether a change is already under way. */
enum class ModeRequest { NOTHING, START, RETARGET }

/** [shown] is the mode the app is in, or the one it is on its way to while the change is [running]. */
fun modeRequest(target: MusicProfile, shown: MusicProfile, running: Boolean): ModeRequest = when {
    target == shown -> ModeRequest.NOTHING
    running -> ModeRequest.RETARGET
    else -> ModeRequest.START
}
