package dev.auden.connect.ui

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.music.bitchord.BuildConfig
import dev.auden.connect.link.LinkCode
import dev.auden.connect.link.LinkFailure
import dev.auden.connect.link.LinkManager
import dev.auden.connect.link.LinkResult
import dev.auden.connect.link.LinkedComputer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Where the link screen is. */
internal sealed interface LinkStep {
    /** Waiting for a code, from the camera or the keyboard. */
    data object Entry : LinkStep

    /** A link opened from outside the app: nothing happens until the listener agrees. */
    data class Confirm(val code: String) : LinkStep

    data object Linking : LinkStep

    data class Linked(val name: String) : LinkStep

    /** [code] is null when what arrived had none in it. */
    data class Failed(val reason: LinkFailure, val code: String?) : LinkStep
}

internal data class LinkScreenState(
    val step: LinkStep,
    /** The code is typed rather than scanned. */
    val typing: Boolean = false,
    val typed: String = "",
)

/**
 * The link screen's life, kept out of the composition so that an activity rebuilt under it neither loses the attempt in
 * progress nor starts it again. Main thread only.
 */
internal class LinkSession(
    private val scope: CoroutineScope,
    private val link: suspend (String) -> LinkResult,
) {
    var state: LinkScreenState? by mutableStateOf(null)
        private set

    /** Apart from [state] so that whoever only asks this is not recomposed by every key typed. */
    val isOpen: Boolean by derivedStateOf { state != null }

    /** The permission was asked for once since the screen opened. */
    var askedCamera = false

    /** The last answer to it was no; and whether Android will not ask again. */
    var cameraDenied by mutableStateOf(false)
    var cameraDeniedForGood by mutableStateOf(false)

    /** The camera would not open. */
    var cameraBroken by mutableStateOf(false)

    private var attempt: Job? = null

    /** Codes that did not link: the same QR still in front of the camera is not tried over and over. */
    private val refused = mutableSetOf<String>()

    /** Opens the screen; with a [code] from a link, on the question whether to use it. */
    fun open(code: String? = null) {
        if (state?.step == LinkStep.Linking) return
        val current = state ?: LinkScreenState(LinkStep.Entry)
        state = current.copy(step = if (code == null) LinkStep.Entry else LinkStep.Confirm(code))
    }

    /** A link address with no usable code in it. */
    fun openInvalid() {
        if (state?.step == LinkStep.Linking) return
        state = LinkScreenState(LinkStep.Failed(LinkFailure.BAD_CODE, null))
    }

    /** Leaving: whatever is being linked is dropped. */
    fun close() {
        attempt?.cancel()
        attempt = null
        refused.clear()
        askedCamera = false
        cameraDenied = false
        cameraDeniedForGood = false
        cameraBroken = false
        state = null
    }

    /** A QR the camera read. Anything that is not an Auden link is ignored without a word. */
    fun scanned(text: String) {
        val current = state ?: return
        if (current.typing || current.step != LinkStep.Entry) return
        val code = codeFromAddress(text) ?: return
        if (code !in refused) start(code)
    }

    fun type(text: String) {
        state = state?.copy(typed = typedCode(text))
    }

    fun submit() {
        val current = state ?: return
        if (current.step != LinkStep.Entry) return
        LinkCode.parse(current.typed)?.let(::start)
    }

    fun confirm() {
        (state?.step as? LinkStep.Confirm)?.let { start(it.code) }
    }

    fun typeInstead() {
        state = state?.copy(typing = true)
    }

    /** From a failure, straight to the keyboard. */
    fun typeAnother() {
        state = state?.copy(step = LinkStep.Entry, typing = true)
    }

    fun scanInstead() {
        state = state?.copy(typing = false, step = LinkStep.Entry)
    }

    /**
     * After a failure. The connection's own failures try the same code again; a code that was turned down takes the
     * listener back to give another.
     */
    fun retry() {
        val failed = state?.step as? LinkStep.Failed ?: return
        val again = failed.code.takeIf { failed.reason == LinkFailure.OFFLINE || failed.reason == LinkFailure.NO_ANSWER }
        if (again != null) start(again) else state = state?.copy(step = LinkStep.Entry)
    }

    private fun start(code: String) {
        if (attempt?.isActive == true) return
        state = state?.copy(step = LinkStep.Linking) ?: return
        attempt = scope.launch {
            val result = try {
                link(code)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                LinkResult.Failed(LinkFailure.NO_ANSWER)
            }
            state = state?.copy(
                step = when (result) {
                    is LinkResult.Linked -> LinkStep.Linked(result.name)
                    is LinkResult.Failed -> {
                        refused += code
                        LinkStep.Failed(result.reason, code)
                    }
                },
            )
        }
    }
}

/** The app's one link screen, and what else the listener asked of the links that is drawn over the app. */
object LinkFlow {
    private const val EXTRA_CONSUMED = "auden.linkConsumed"

    internal val session by lazy {
        LinkSession(CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)) { LinkManager.link(it) }
    }

    /** The computer the listener is being asked about unlinking. */
    internal var unlinking: LinkedComputer? by mutableStateOf(null)

    val isOpen: Boolean get() = session.isOpen

    /** Opens the link screen, on a phone. */
    fun open(context: Context) {
        if (BuildConfig.CONNECT_PLATFORM != "android") return
        LinkManager.init(context.applicationContext)
        session.open()
    }

    fun askUnlink(computer: LinkedComputer) {
        unlinking = computer
    }

    /**
     * Takes an `auden://link/` address off an incoming intent, once. It only ever asks: any web page can open one, so
     * nothing is linked without the listener's yes.
     */
    fun consume(context: Context, intent: Intent?) {
        if (BuildConfig.CONNECT_PLATFORM != "android") return
        if (intent?.action != Intent.ACTION_VIEW) return
        val address = intent.dataString?.takeIf(::isLinkAddress) ?: return
        // Reopened from Recents, the task hands over the link it was first started with.
        if (intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return
        if (intent.getBooleanExtra(EXTRA_CONSUMED, false)) return
        intent.putExtra(EXTRA_CONSUMED, true)
        LinkManager.init(context.applicationContext)
        val code = codeFromAddress(address)
        if (code == null) session.openInvalid() else session.open(code)
    }
}
