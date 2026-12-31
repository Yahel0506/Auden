package dev.auden.profile

/** What a change in whether there is a music source calls for. */
data class SourceStep(val active: MusicProfile, val waiting: Boolean, val ask: Boolean)

/**
 * With no music source the app is in Local, and remembers that it is waiting for one; when the first appears it asks
 * once whether to switch to Streaming.
 */
fun onMusicSource(hasSource: Boolean, active: MusicProfile, waiting: Boolean): SourceStep = when {
    !hasSource -> SourceStep(MusicProfile.LOCAL, waiting = true, ask = false)
    // Already there by their own choice: nothing to ask, and nothing left to wait for.
    active == MusicProfile.STREAMING -> SourceStep(active, waiting = false, ask = false)
    else -> SourceStep(active, waiting, ask = waiting)
}
