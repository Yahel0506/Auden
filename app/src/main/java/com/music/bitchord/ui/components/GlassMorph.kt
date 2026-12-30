/*
 * The way a menu is born from its button, after UiUi's LiquidMorphAnimation (https://github.com/ktiays/UiUi, 02fb420):
 * its two drops, its springs and its timing. MIT License, Copyright (c) 2026 ktiays: see GlassMaterial.kt.
 */
package com.music.bitchord.ui.components

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/** Pieces of glass drawn as one, run together where they are close. */
internal sealed interface GlassForm {
    /** The side the glass is as deep as now, and at its largest. */
    val side: Float
    val fullSide: Float
}

/** A row of drops as they are to be drawn: the middle and half the size of each, in pixels, and round at their ends. */
internal class GlassPool(rects: List<Rect>, val blend: Float, override val side: Float) : GlassForm {
    override val fullSide: Float get() = side
    val rects = rects.take(MOST)

    /** How many a shader is given: there is one shader for each of [SIZES], as it goes through all it has for every pixel. */
    val held = SIZES.first { it >= this.rects.size }

    /** For a shader of [held]: those there are none of lie far away. */
    val packed = FloatArray(held * 4).also { all ->
        for (i in 0 until held) {
            val rect = this.rects.getOrNull(i)
            all[i * 4] = rect?.center?.x ?: -100_000f
            all[i * 4 + 1] = rect?.center?.y ?: -100_000f
            all[i * 4 + 2] = max(0.5f, (rect?.width ?: 0f) / 2f)
            all[i * 4 + 3] = max(0.5f, (rect?.height ?: 0f) / 2f)
        }
    }

    /** All that is drawn of it or read round it, [reach] pixels past its pieces: whole pixels of [within], in steps. */
    fun bounds(reach: Float, within: IntSize): IntRect {
        val all = IntRect(0, 0, within.width, within.height)
        if (rects.isEmpty()) return all
        fun down(at: Float) = floor(at / STEP).toInt() * STEP
        fun up(at: Float) = ceil(at / STEP).toInt() * STEP
        val part = IntRect(
            down(rects.minOf { it.left } - reach).coerceAtLeast(0),
            down(rects.minOf { it.top } - reach).coerceAtLeast(0),
            up(rects.maxOf { it.right } + reach).coerceAtMost(within.width),
            up(rects.maxOf { it.bottom } + reach).coerceAtMost(within.height),
        )
        return if (part.width > 0 && part.height > 0) part else all
    }

    companion object {
        /** So that a piece giving under a finger is not a picture of another size on every frame. */
        private const val STEP = 32
        const val MOST = 6
        val SIZES = intArrayOf(1, 2, 4, MOST)
    }
}

/** The two drops as they are to be drawn, in pixels, and how far ([blend]) they reach out for each other. */
internal data class GlassDrops(
    val panel: Rect,
    val panelRadius: Float,
    val button: Rect,
    val buttonRadius: Float,
    val blend: Float,
    /** The side the glass is as deep as now, and the open panel's: it deepens as the drop grows. */
    override val side: Float,
    override val fullSide: Float,
    /** The side of the bubble the button's drop is, and how much of its shadow that has under it. */
    val bubbleSide: Float = 0f,
    val shade: Float = 0f,
) : GlassForm {
    val panelRound: RoundRect get() = RoundRect(panel, CornerRadius(panelRadius))
    val buttonRound: RoundRect get() = RoundRect(button, CornerRadius(buttonRadius))
}

/**
 * A panel growing out of a button, and going back into it.
 *
 * Two drops of glass. The panel's starts as a circle in the middle of the button and is thrown towards its place, a pill
 * until it is nearly there; the button's own shrinks after it and is swallowed by it. For the first moments the two run
 * together where they are close, so one stretches out of the other rather than leaving it. Going back is the same with the
 * panel drawn in.
 *
 * It is the button that becomes the panel, not a panel over it. One in a bubble of glass starts as that whole bubble, and
 * ends as it. A bare glyph has no glass to begin with: it rides in the panel's drop, whose glass is there only as far as
 * the drop is larger than the glyph, so nothing is left lying over it when it is back.
 *
 * What is held in a list — a row, a card — has a shape of its own and no glass: it is one drop from the start, as large as
 * the item, that takes the panel's shape as its glass comes in ([place]'s card).
 *
 * Driven by [open] and [close], which run for as long as there is something moving; one can cut the other short, and it
 * goes on from where it was. Everything is in pixels, [density] of them to a dp.
 */
internal class LiquidMorph(
    /** How long going back takes against a menu's. */
    closing: Float = 1f,
) {
    private val absorb = Pull(0.8f, 0.7f * closing)
    private val rejoin = Pull(1f, 0.6f * closing)
    private val closingPace = SPEED * closing

    private class Channel(value: Float) {
        val spring = FlexSpring(value)
        var target = value
        private var response = 0.35f
        private var damping = 1f
        val value get() = spring.value

        fun aim(to: Float, how: Pull) {
            target = to
            response = how.response * SPEED
            damping = how.damping
        }

        fun snap(to: Float) {
            target = to
            spring.snap(to)
        }

        fun advance(seconds: Float) = spring.advance(seconds, target, response, damping)
        fun rests(within: Float) = spring.restsAt(target, within)

        /** Within a pixel, and slow. */
        val near get() = abs(value - target) < 1f && abs(spring.velocity) < 60f
    }

    private class Pull(val damping: Float, val response: Float)

    private class Form(val center: Offset, val size: Size, val scale: Float, val radius: Float)

    private enum class PanelForm { Button, Pill, Panel, Small }

    private enum class ButtonForm { Button, Swallowed, Gone }

    private class Drop {
        val x = Channel(0f)
        val y = Channel(0f)
        val width = Channel(0f)
        val height = Channel(0f)
        val scale = Channel(1f)
        val radius = Channel(0f)
        val kick = Channel(0f)
        val lengths = listOf(x, y, width, height, radius, kick)

        fun aim(form: Form, how: Pull) = each(form) { channel, to -> channel.aim(to, how) }
        fun snap(form: Form) = each(form) { channel, to -> channel.snap(to) }

        /** Where it was going, moved: on the springs it is already on. */
        fun redirect(form: Form) = each(form) { channel, to -> channel.target = to }

        private inline fun each(form: Form, write: (Channel, Float) -> Unit) {
            write(x, form.center.x)
            write(y, form.center.y)
            write(width, form.size.width)
            write(height, form.size.height)
            write(scale, form.scale)
            write(radius, form.radius)
        }

        fun advance(seconds: Float) {
            lengths.forEach { it.advance(seconds) }
            scale.advance(seconds)
        }

        val landed get() = x.near && y.near && scale.rests(0.03f) && kick.near
        val rests get() = lengths.all { it.rests(0.1f) } && scale.rests(0.0004f)

        val rect: Rect
            get() {
                val w = max(0f, width.value * scale.value)
                val h = max(0f, height.value * scale.value)
                val top = y.value + scale.value * kick.value - h / 2f
                return Rect(x.value - w / 2f, top, x.value + w / 2f, top + h)
            }

        val corner: Float
            get() = (radius.value.coerceIn(0f, max(0f, min(width.value, height.value) / 2f)) * scale.value).coerceAtLeast(0f)
    }

    private var panel = Rect.Zero
    private var button = Rect.Zero

    /** The bubble of glass the button is in; null for one that is only a glyph. */
    private var bubble: Rect? = null

    /** Whether the button is a row or a card, all of which is the panel's drop to begin with. */
    var isCard = false
        private set
    private var corner = 0f

    /** Where what they are drawn in starts: they are given out from there. */
    private var origin = Offset.Zero
    private var density = 1f

    /** Which end of the panel the button is at: 0 its top, 1 its foot. */
    private var anchor = 0f

    private val panelDrop = Drop()
    private val buttonDrop = Drop()
    private var panelForm = PanelForm.Button
    private var buttonForm = ButtonForm.Button
    private val shown = Channel(0f)
    private val fusion = Channel(0f)
    private val faded = Channel(1f)

    /** How far it has handed over to the bubble itself, back in its place under this. */
    private val handing = Channel(0f)
    private var isHanding = false
    private var isThere: () -> Boolean = { true }
    private var isTouched: () -> Boolean = { false }
    private var onLanded: () -> Unit = {}
    private var visible by mutableStateOf(false)
    private var opening = false
    private var time = 0f
    private val steps = ArrayDeque<Pair<Float, () -> Unit>>()

    /** Moves with every frame there is something new to draw. */
    private var frame by mutableIntStateOf(0)

    /** Where the panel is to end up and the button it comes from. Moving either carries what is under way along with it. */
    fun place(
        panel: Rect, button: Rect, bubble: Rect?, corner: Float, anchor: Float, density: Float, origin: Offset = Offset.Zero,
        card: Boolean = false,
    ) {
        if (origin != this.origin) {
            this.origin = origin
            frame++
        }
        if (panel == this.panel && button == this.button && bubble == this.bubble && corner == this.corner &&
            density == this.density && card == isCard
        ) return
        isCard = card
        this.bubble = bubble
        this.panel = panel
        this.button = button
        this.corner = corner
        this.anchor = anchor
        this.density = density
        if (moving) {
            panelDrop.redirect(form(panelForm))
            buttonDrop.redirect(form(buttonForm))
        } else {
            panelDrop.snap(form(panelForm))
            buttonDrop.snap(form(buttonForm))
        }
        frame++
    }

    private var moving by mutableStateOf(false)

    /** Open and still: there is nothing of it but the panel. */
    val isSettled: Boolean get() = !moving && visible

    private fun form(of: PanelForm): Form = if (isCard && of == PanelForm.Button) {
        Form(button.center, button.size, 1f, CARD_CORNER * density)
    } else if (isCard && of == PanelForm.Pill) {
        form(PanelForm.Panel)
    } else when (of) {
        // A circle half as tall as the button, in its middle: as wide as the panel, scaled down to that.
        PanelForm.Button -> Form(
            button.center,
            Size(panel.width, panel.width),
            button.height * 0.5f / max(1f, max(panel.width, panel.height)),
            panel.width / 2f,
        )
        PanelForm.Pill -> Form(panel.center, panel.size, 1f, panel.width)
        PanelForm.Panel -> Form(panel.center, panel.size, 1f, corner)
        PanelForm.Small -> Form(panel.center, panel.size, SMALL, corner)
    }

    private fun form(of: ButtonForm): Form {
        // There is only the one drop: this is nothing, in the middle of it.
        if (isCard) return Form(if (of == ButtonForm.Swallowed) panel.center else button.center, Size.Zero, 1f, 0f)
        val bubble = bubble
        val whole = bubble?.size ?: (button.size * 0.5f)
        val side = whole.minDimension
        return when (of) {
            ButtonForm.Button -> Form((bubble ?: button).center, whole, 1f, side / 2f)
            ButtonForm.Gone -> Form(button.center, whole, 0f, side / 2f)
            ButtonForm.Swallowed -> {
                val inset = side * SWALLOWED / 2f
                val to = button.center + (panel.center - button.center) * SWALLOWED
                fun within(value: Float, from: Float, until: Float) =
                    if (until - from <= 2f * inset) (from + until) / 2f else value.coerceIn(from + inset, until - inset)
                Form(
                    Offset(within(to.x, panel.left, panel.right), within(to.y, panel.top, panel.bottom)),
                    Size(side, side),
                    SWALLOWED,
                    side / 2f,
                )
            }
        }
    }

    private fun aim(panelForm: PanelForm, buttonForm: ButtonForm, how: Pull) {
        this.panelForm = panelForm
        this.buttonForm = buttonForm
        panelDrop.aim(form(panelForm), how)
        buttonDrop.aim(form(buttonForm), how)
    }

    /** The nudge along the way, in pixels: more for a taller panel, and away from the end the button is at. */
    private fun kick(base: Float): Float {
        if (isCard) return 0f
        val share = ((panel.height / density - 60f) / 140f).coerceIn(0.5f, 1f)
        return (2f * anchor - 1f) * base * share * density
    }

    /** Grows out of the button. Returns once at rest. */
    suspend fun open() {
        startOpening()
        run()
    }

    /**
     * Goes back into the button. Returns once there is nothing left of it. A bubble is to be in its place again from
     * [onLanded]: this lies over it then, and melts into it. Where it no longer [isThere] there is nothing to go back to,
     * and it is gone at once. Nor does it melt into a bubble that [isTouched]: that one is giving under the finger, and
     * this, which is as it is at rest, would be seen as a second one over it.
     */
    suspend fun close(isThere: () -> Boolean = { true }, isTouched: () -> Boolean = { false }, onLanded: () -> Unit = {}) {
        this.isThere = isThere
        this.isTouched = isTouched
        this.onLanded = onLanded
        startClosing()
        run()
    }

    /** There, or gone, with no way between: it only fades. */
    suspend fun fade(open: Boolean) = appear(open, PanelForm.Panel)

    /** For a panel nothing was pressed for: it fades, and grows the last of the way where it is. */
    suspend fun rise(open: Boolean) = appear(open, PanelForm.Small)

    private suspend fun appear(open: Boolean, from: PanelForm) {
        val fresh = !visible
        if (fresh) faded.snap(0f)
        visible = true
        opening = open
        steps.clear()
        panelForm = if (open) PanelForm.Panel else from
        buttonForm = ButtonForm.Swallowed
        if (fresh || from == PanelForm.Panel) panelDrop.snap(form(from))
        panelDrop.aim(form(panelForm), RISE)
        buttonDrop.snap(form(buttonForm))
        panelDrop.kick.snap(0f)
        buttonDrop.kick.snap(0f)
        fusion.snap(0f)
        shown.aim(if (open) 1f else 0f, FADE)
        faded.aim(if (open) 1f else 0f, FADE)
        run()
    }

    fun startOpening() {
        if (!visible) {
            panelForm = PanelForm.Button
            buttonForm = ButtonForm.Button
            panelDrop.snap(form(panelForm))
            buttonDrop.snap(form(buttonForm))
        }
        visible = true
        opening = true
        faded.aim(1f, FADE)
        begin()
        aim(PanelForm.Pill, ButtonForm.Swallowed, EJECT)
        shown.aim(1f, EJECT)
        panelDrop.kick.aim(kick(PANEL_KICK), KICK)
        buttonDrop.kick.aim(0f, EJECT)
        after(0.1f * SPEED) {
            aim(PanelForm.Panel, ButtonForm.Swallowed, EJECT)
            panelDrop.kick.aim(0f, EJECT)
        }
        after(0.3f * SPEED) { fusion.aim(0f, PART) }
    }

    fun startClosing() {
        opening = false
        begin()
        // A bubble comes back together; a lone glyph comes back with the panel, and nothing waits for it.
        aim(PanelForm.Button, if (bubble != null) ButtonForm.Button else ButtonForm.Gone, absorb)
        shown.aim(0f, absorb)
        panelDrop.kick.aim(kick(PANEL_KICK), KICK)
        buttonDrop.kick.aim(kick(BUTTON_KICK), absorb)
        after(0.1f * closingPace) {
            panelDrop.kick.aim(0f, absorb)
            fusion.aim(0f, rejoin)
        }
        after(0.15f * closingPace) { buttonDrop.kick.aim(0f, absorb) }
    }

    private fun begin() {
        time = 0f
        isHanding = false
        handing.snap(0f)
        steps.clear()
        fusion.aim(if (isCard) 0f else FUSION * density, FUSE)
        moving = true
    }

    private fun after(seconds: Float, step: () -> Unit) {
        steps.addLast(seconds to step)
    }

    private suspend fun run() {
        moving = true
        var last = withFrameNanos { it }
        do {
            val now = withFrameNanos { it }
            // A frame that came late is a frame drawn late, not a stretch of the way missed.
            val going = advance(((now - last) / 1_000_000_000f).coerceIn(0f, LONGEST_FRAME))
            last = now
        } while (going)
    }

    /** [seconds] on; false once it is at rest. */
    fun advance(seconds: Float): Boolean {
        panelDrop.advance(seconds)
        buttonDrop.advance(seconds)
        shown.advance(seconds)
        fusion.advance(seconds)
        if (!opening && faded.target != 0f && !isThere()) faded.aim(0f, GONE)
        faded.advance(seconds)
        handing.advance(seconds)
        time += seconds
        while (steps.isNotEmpty() && steps.first().first <= time) steps.removeFirst().second()
        frame++
        // Going back it is over once it is where the button is to the pixel, though the springs would go on a little.
        val back = !opening && steps.isEmpty() && shown.value < 0.004f && panelDrop.landed && buttonDrop.landed &&
            (!isCard || panelDrop.width.near && panelDrop.height.near) &&
            fusion.value < density
        val home = steps.isEmpty() && panelDrop.rests && buttonDrop.rests && fusion.rests(0.1f) &&
            shown.rests(0.001f) && faded.rests(0.002f)
        val gone = !opening && faded.target == 0f && faded.value < 0.004f
        if (isHanding && !gone) {
            if (handing.value < 0.99f && !isTouched()) return true
        } else if (!back && !home && !gone) {
            return true
        } else if (!opening && !gone && bubble != null && buttonForm == ButtonForm.Button) {
            onLanded()
            if (!isTouched()) {
                isHanding = true
                handing.aim(1f, HAND)
                return true
            }
        }
        isHanding = false
        handing.snap(0f)
        steps.clear()
        panelDrop.snap(form(panelForm))
        buttonDrop.snap(form(buttonForm))
        panelDrop.kick.snap(0f)
        buttonDrop.kick.snap(0f)
        fusion.snap(0f)
        shown.snap(if (opening) 1f else 0f)
        faded.snap(1f)
        visible = opening
        moving = false
        return false
    }

    /** The drops as they are now. Read in a layer or a draw, it follows every frame. */
    fun drops(): GlassDrops {
        frame
        return GlassDrops(
            panel = panelDrop.rect.translate(-origin),
            panelRadius = panelDrop.corner,
            button = buttonDrop.rect.translate(-origin),
            buttonRadius = buttonDrop.corner,
            blend = fusion.value.coerceAtLeast(0f),
            side = bubble?.let { it.minDimension + (panel.minDimension - it.minDimension) * shown.value.coerceIn(0f, 1f) }
                ?: panelDrop.rect.minDimension,
            fullSide = panel.minDimension,
            bubbleSide = bubble?.minDimension ?: 0f,
            shade = bubbleShade(),
        )
    }

    /** All of it where the drop is the bubble, as the one in its place has; that one casts it from when it is back there. */
    private fun bubbleShade(): Float {
        val from = bubble ?: return 0f
        if (isHanding) return 0f
        return ((buttonDrop.rect.height / max(1f, from.height) - 0.35f) / 0.6f).coerceIn(0f, 1f)
    }

    /** How much of the open panel there is, 0 to 1: what the page behind dims by and the rows fade in with. */
    fun share(): Float {
        frame
        return shown.value.coerceIn(0f, 1f)
    }

    /** Whether any of it is under way or open. Until it is, and once it is over, the button is to be seen as it was. */
    val isOut: Boolean
        get() {
            frame
            return visible
        }

    /** How much of it there is still to see as it melts into the bubble it came back to. */
    fun held(): Float {
        frame
        return 1f - handing.value.coerceIn(0f, 1f)
    }

    /** How solid the glass is: a bubble's always, a glyph's as far as the drop has outgrown the glyph. */
    fun presence(): Float {
        frame
        if (!visible) return 0f
        if (bubble != null) return faded.value.coerceIn(0f, 1f)
        if (isCard) return (shown.value / CARD_GLASS).coerceIn(0f, 1f) * faded.value.coerceIn(0f, 1f)
        val grown = (panelDrop.rect.minDimension / max(1f, button.height) - 0.5f) / OUTGROWN
        return grown.coerceIn(0f, 1f) * faded.value.coerceIn(0f, 1f)
    }

    /** The button's own glyphs: how far from their place, how large, and how much of them there is. */
    fun glyphs(): Glyphs {
        frame
        if (!visible) return Glyphs(Offset.Zero, 1f, 1f)
        if (isCard) {
            return Glyphs(panelDrop.rect.topLeft - button.topLeft, 1f, (1f - (shown.value / CARD_GONE).coerceIn(0f, 1f)) * faded.value.coerceIn(0f, 1f))
        }
        val from = bubble
        if (from != null) {
            // They shrink with the bubble's own drop, and are gone by the time it is swallowed.
            val size = (buttonDrop.rect.height / max(1f, from.height)).coerceAtLeast(0f)
            return Glyphs(buttonDrop.rect.center - from.center, size, ((size - 0.35f) / 0.6f).coerceIn(0f, 1f) * faded.value.coerceIn(0f, 1f))
        }
        val grown = panelDrop.rect.minDimension / max(1f, button.height * 0.5f)
        return Glyphs(panelDrop.rect.center - button.center, grown.coerceIn(1f, 1.8f), (1f - (shown.value / 0.4f).coerceIn(0f, 1f)) * faded.value.coerceIn(0f, 1f))
    }

    class Glyphs(val away: Offset, val scale: Float, val alpha: Float)

    /** Where the button, or its bubble, was. */
    val from: Rect
        get() {
            frame
            return (bubble ?: button).translate(-origin)
        }

    /** How far the panel's drop is from where the open panel lies, middle to middle; for a card, from corner to corner. */
    fun away(): Offset {
        frame
        if (isCard) return panelDrop.rect.topLeft - panel.topLeft
        return panelDrop.rect.center - panel.center
    }

    /** The scale the panel's contents are drawn at. */
    fun scale(): Float {
        frame
        return panelDrop.scale.value.coerceAtLeast(0.001f)
    }

    private companion object {
        const val SPEED = 0.7f
        const val SWALLOWED = 0.25f
        const val SMALL = 0.88f
        const val PANEL_KICK = -80f
        const val BUTTON_KICK = 40f
        const val LONGEST_FRAME = 1f / 40f

        /** How far apart, in dp, the drops still run together: about what UiUi's 20 pt blur of their outline does. */
        const val FUSION = 32f

        /** Over how much of the glyph's height its drop's glass comes in. */
        const val OUTGROWN = 0.9f

        /** A card's own corners, in dp, where its glass has any. */
        const val CARD_CORNER = 10f

        /** How far on the way its glass is all there, and what was on it all gone. */
        const val CARD_GLASS = 0.35f
        const val CARD_GONE = 0.6f

        val EJECT = Pull(0.75f, 0.5f)
        val KICK = Pull(1f, 0.2f)
        val FUSE = Pull(1f, 0.1f)
        val PART = Pull(1f, 0.6f)
        val FADE = Pull(1f, 0.25f)
        val GONE = Pull(1f, 0.16f)
        val HAND = Pull(1f, 0.18f)
        val RISE = Pull(0.82f, 0.25f)
    }
}
