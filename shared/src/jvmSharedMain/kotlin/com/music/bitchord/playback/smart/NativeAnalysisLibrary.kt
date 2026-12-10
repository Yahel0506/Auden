package com.music.bitchord.playback.smart

/** Loads the analyser's native library, however the platform keeps it. */
object NativeAnalysisLibrary {

    private var loader: (() -> Unit)? = null

    /** Must be called before anything touches the analyser. */
    fun install(loader: () -> Unit) {
        this.loader = loader
    }

    @Volatile private var loaded = false
    private var warned = false

    /**
     * Whether the library is loaded. Tried again at every ask until it loads: on the phone the library arrives with
     * Automix's engine, after the app has started, so a first failure must not be remembered.
     */
    val available: Boolean
        get() {
            if (loaded) return true
            synchronized(this) {
                if (loaded) return true
                loaded = runCatching {
                    val install = loader
                    if (install != null) install() else System.loadLibrary(LIBRARY_NAME)
                }.onFailure {
                    if (!warned) {
                        warned = true
                        AnalysisLog.warn("Analysis library unavailable; Automix will not run", it)
                    }
                }.isSuccess
                return loaded
            }
        }

    /** The name both builds give it, so neither spells it out separately. */
    const val LIBRARY_NAME = "bitchord_analysis"
}
