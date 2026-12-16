package com.music.bitchord.data.sources.module

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExecutorCoroutineDispatcher
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import java.util.concurrent.Executors

/**
 * The one thread that owns every QuickJS runtime in the app.
 *
 * QuickJS is not thread-safe, and it records the creating thread's stack top
 * to decide when recursion has gone too deep. A runtime created on one
 * `Dispatchers.Default` worker and evaluated on another compares the wrong
 * stack against its limit, which is how a deep (but legal) recursion ends in a
 * null dereference inside the interpreter instead of a catchable
 * "stack overflow". So every runtime is created, evaluated and closed here,
 * and nowhere else. Runtimes are independent of each other, so interleaving
 * them at suspension points on one thread is safe; what is never allowed is
 * two threads inside the library at once.
 *
 * The stack is larger than a default worker's so the interpreter's own stack
 * limit (set per runtime) is the one that trips first.
 */
internal object QuickJsThread {
    const val STACK_BYTES = 4L * 1024 * 1024

    val dispatcher: ExecutorCoroutineDispatcher by lazy { newDispatcher("quickjs", STACK_BYTES) }

    /** For work that must run there with no caller to wait on it, such as closing a runtime. */
    val scope: CoroutineScope by lazy { CoroutineScope(SupervisorJob() + dispatcher) }

    /** A single-thread dispatcher; the thread is created on first use, not at startup. */
    fun newDispatcher(name: String, stackBytes: Long): ExecutorCoroutineDispatcher =
        Executors.newSingleThreadExecutor { r ->
            Thread(null, r, name, stackBytes).apply { isDaemon = true }
        }.asCoroutineDispatcher()
}
