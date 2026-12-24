package com.music.bitchord.ui.share

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import androidx.core.content.res.ResourcesCompat
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import com.music.bitchord.R
import com.music.bitchord.data.model.CARD_ART_PX
import com.music.bitchord.data.model.artworkAt
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.sin
import kotlin.random.Random

/*
 * What every picture Auden sends out is made of, so that all of them are
 * recognisably from the same app: the cover melted into a liquid backdrop, the
 * app's glass, its type, its sleeves and its signature.
 *
 * Drawn on a software canvas rather than composed offscreen: that renders the
 * same on every version the app supports, at a size no phone's screen decides.
 */

/** 9:16, what a story surface expects. */
internal const val SHARE_W = 1080
internal const val SHARE_H = 1920
internal const val SHARE_MARGIN = 72f
internal const val SHARE_CENTER = SHARE_W / 2f
internal const val SHARE_RIGHT = SHARE_W - SHARE_MARGIN
internal const val SHARE_CONTENT_W = SHARE_W - SHARE_MARGIN * 2

/** What a full-height picture has between its header and its signature. */
internal const val SHARE_TOP = 300f
internal const val SHARE_BOTTOM = 1720f

/** Where the signature sits on a full-height picture. */
internal const val SIGNATURE_BASELINE = 1806f

internal const val INK = Color.WHITE
internal const val INK_SOFT = 0xB8FFFFFF.toInt()
internal const val INK_FAINT = 0x85FFFFFF.toInt()

// ── Type ────────────────────────────────────────────────────────────────────

/** Inter, on a canvas. A face that can't be loaded is a plainer picture, not a crash on the share button. */
internal class ShareType(
    context: Context,
    /** Over a backdrop with white lights in it: a soft dark under every letter, and the quieter inks less quiet. */
    private val shaded: Boolean = false,
) {
    private val bold = font(context, R.font.inter_bold) ?: Typeface.DEFAULT_BOLD
    private val semibold = font(context, R.font.inter_semibold) ?: Typeface.DEFAULT_BOLD
    private val medium = font(context, R.font.inter_medium) ?: Typeface.DEFAULT

    /** Figures and headlines. */
    fun display(size: Float, color: Int = INK) = paint(bold, size, color, -0.025f)

    /** Names. */
    fun title(size: Float, color: Int = INK) = paint(semibold, size, color, -0.015f)

    /** Everything that explains a name. */
    fun text(size: Float, color: Int = INK_SOFT) = paint(medium, size, color, -0.005f)

    private fun paint(face: Typeface, size: Float, color: Int, tracking: Float) =
        Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
            typeface = face
            textSize = size
            letterSpacing = tracking
            this.color = color
            if (shaded) {
                if (color == INK_SOFT) this.color = 0xE0FFFFFF.toInt()
                if (color == INK_FAINT) this.color = 0xC2FFFFFF.toInt()
                setShadowLayer(26f, 0f, 2f, 0xD9000000.toInt())
            }
        }

    private fun font(context: Context, id: Int): Typeface? =
        runCatching { ResourcesCompat.getFont(context, id) }.getOrNull()
}

/** Trims [text] to [width] with an ellipsis, never through the middle of an emoji. */
internal fun ellipsised(text: String, paint: Paint, width: Float): String {
    if (paint.measureText(text) <= width) return text
    var end = text.length
    while (end > 1 && paint.measureText(text.take(end) + "…") > width) {
        end--
        if (Character.isHighSurrogate(text[end - 1])) end--
    }
    return text.take(end).trimEnd() + "…"
}

/** Brings [paint] down until [text] fits [width], but not under [floor]. */
internal fun fitted(text: String, paint: Paint, width: Float, floor: Float = paint.textSize * 0.6f): Paint {
    val measured = paint.measureText(text)
    if (measured > width) paint.textSize = (paint.textSize * width / measured).coerceAtLeast(floor)
    return paint
}

/** One line of [text], trimmed to [width] and set off [align]'s edge at [x]. */
internal fun Canvas.line(
    text: String,
    paint: Paint,
    x: Float,
    baseline: Float,
    width: Float,
    align: Paint.Align = Paint.Align.LEFT,
) {
    paint.textAlign = align
    drawText(ellipsised(text, paint, width), x, baseline, paint)
}

// ── Backdrop ────────────────────────────────────────────────────────────────

/**
 * [cover] melted: its own colours, where they were, stirred until nothing of
 * the picture is left but light.
 *
 * Worked out small and drawn large. The tone is pulled into a band that white
 * type reads on whatever the sleeve, a white one included, and a sleeve without
 * colour gives a backdrop without colour rather than an invented one.
 */
internal fun drawLiquidBackdrop(canvas: Canvas, cover: Bitmap?, width: Int = SHARE_W, height: Int = SHARE_H) {
    val field = ColorField.of(cover)
    val w = width / BACKDROP_STEP
    val h = (height / BACKDROP_STEP).coerceAtLeast(1)
    val pixels = IntArray(w * h)
    val rgb = FloatArray(3)
    // The stir keeps its scale on a short card instead of being squashed into it.
    val tall = h / (w * 16f / 9f)
    for (y in 0 until h) {
        val v = y.toFloat() / h * tall
        for (x in 0 until w) {
            val u = x.toFloat() / w
            val su = u * 0.8f + 0.1f + 0.20f * wave(v * 1.05f + 0.10f) + 0.07f * wave(u * 1.2f + v * 1.7f)
            val sv = v * 0.8f + 0.1f + 0.15f * wave(u * 0.85f + 0.35f) + 0.06f * wave(v * 1.9f - u * 0.8f)
            field.sample(su, sv, rgb)
            // Lit from above, so that even a flat sleeve has some depth to it.
            pixels[y * w + x] = toned(rgb, 1.12f - 0.34f * y / h)
        }
    }
    val small = Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888)
    val smooth = Paint(Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)
    canvas.drawBitmap(small, null, RectF(0f, 0f, width.toFloat(), height.toFloat()), smooth)
    small.recycle()

    // A grain too fine to see, which is what keeps wide gradients from banding once a chat app recompresses them.
    val grain = Paint().apply { shader = BitmapShader(grain(), Shader.TileMode.REPEAT, Shader.TileMode.REPEAT) }
    canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), grain)
}

private fun wave(turns: Float): Float = sin(turns * 2.0 * PI).toFloat()

/** More colour, and a lightness white type can sit on. */
private fun toned(rgb: FloatArray, light: Float): Int {
    val luma = (rgb[0] * 0.299f + rgb[1] * 0.587f + rgb[2] * 0.114f).coerceIn(0.02f, 1f)
    val target = (0.10f + 0.40f * luma) * light
    // Less added to what is already vivid, and a ceiling on it: violets and blues weigh so little that
    // bringing them up to the tone would otherwise turn them neon.
    val most = maxOf(rgb[0], rgb[1], rgb[2]).coerceAtLeast(0.02f)
    val boost = 1.7f - 0.8f * (most - minOf(rgb[0], rgb[1], rgb[2])) / most
    val top = luma + (most - luma) * boost
    val scale = minOf(target / luma, 0.66f / top)
    fun channel(c: Float): Int = ((luma + (c - luma) * boost).coerceAtLeast(0f) * scale * 255f).toInt().coerceIn(0, 255)
    return Color.rgb(channel(rgb[0]), channel(rgb[1]), channel(rgb[2]))
}

/** A sleeve reduced to a handful of blurred cells that can be read anywhere between them. */
private class ColorField(private val cells: FloatArray) {
    fun sample(u: Float, v: Float, out: FloatArray) {
        val x = mirrored(u) * (SIDE - 1)
        val y = mirrored(v) * (SIDE - 1)
        val x0 = x.toInt().coerceAtMost(SIDE - 2)
        val y0 = y.toInt().coerceAtMost(SIDE - 2)
        val fx = eased(x - x0)
        val fy = eased(y - y0)
        for (c in 0..2) {
            val top = at(x0, y0, c) * (1 - fx) + at(x0 + 1, y0, c) * fx
            val bottom = at(x0, y0 + 1, c) * (1 - fx) + at(x0 + 1, y0 + 1, c) * fx
            out[c] = top * (1 - fy) + bottom * fy
        }
    }

    private fun at(x: Int, y: Int, c: Int) = cells[(y * SIDE + x) * 3 + c]

    private fun eased(t: Float) = t * t * (3 - 2 * t)

    private fun mirrored(t: Float): Float {
        val turn = t - 2f * floor(t / 2f)
        return 1f - abs(1f - turn)
    }

    companion object {
        private const val SIDE = 7

        fun of(cover: Bitmap?): ColorField {
            val cells = FloatArray(SIDE * SIDE * 3)
            if (cover == null) {
                for (y in 0 until SIDE) for (x in 0 until SIDE) {
                    val color = AUDEN_COLORS[(x / 2 + y / 2 * 2 + (x * y) % 3) % AUDEN_COLORS.size]
                    put(cells, x, y, color)
                }
                return ColorField(cells)
            }
            // Halving in steps averages the whole sleeve; one jump to seven pixels would only pick at it.
            var small = Bitmap.createScaledBitmap(cover, SIDE * 16, SIDE * 16, true)
            while (small.width > SIDE) small = Bitmap.createScaledBitmap(small, small.width / 2, small.height / 2, true)
            for (y in 0 until SIDE) for (x in 0 until SIDE) put(cells, x, y, small.getPixel(x, y))
            spread(cells)
            return ColorField(cells)
        }

        /**
         * Averaging a sleeve brings all of it towards one mud. This pushes its light and dark
         * apart again and centres them, so a dim sleeve and a pale one both give a lit backdrop.
         */
        private fun spread(cells: FloatArray) {
            val lumas = FloatArray(SIDE * SIDE) { cells[it * 3] * 0.299f + cells[it * 3 + 1] * 0.587f + cells[it * 3 + 2] * 0.114f }
            val mean = lumas.average().toFloat()
            val reach = lumas.maxOf { abs(it - mean) }.coerceAtLeast(0.03f)
            // A flat sleeve stays nearly flat: there is only so much to find in it.
            val gain = (0.42f / reach).coerceAtMost(3f)
            lumas.forEachIndexed { index, luma ->
                val wanted = (0.52f + (luma - mean) * gain).coerceIn(0.06f, 1f)
                val by = wanted / luma.coerceAtLeast(0.03f)
                for (c in 0..2) cells[index * 3 + c] = cells[index * 3 + c] * by
            }
        }

        private fun put(cells: FloatArray, x: Int, y: Int, color: Int) {
            val at = (y * SIDE + x) * 3
            cells[at] = Color.red(color) / 255f
            cells[at + 1] = Color.green(color) / 255f
            cells[at + 2] = Color.blue(color) / 255f
        }
    }
}

private fun grain(): Bitmap {
    val random = Random(7)
    val pixels = IntArray(GRAIN * GRAIN) {
        val alpha = random.nextInt(9)
        if (random.nextBoolean()) Color.argb(alpha, 255, 255, 255) else Color.argb(alpha, 0, 0, 0)
    }
    return Bitmap.createBitmap(pixels, GRAIN, GRAIN, Bitmap.Config.ARGB_8888)
}

private const val BACKDROP_STEP = 4
private const val GRAIN = 256

/** The colours of the app's own liquid icon, for a picture with no sleeve to take them from. */
private val AUDEN_COLORS = intArrayOf(
    0xFF16204A.toInt(), 0xFF3F6BFF.toInt(), 0xFF8A6BFF.toInt(), 0xFF101426.toInt(), 0xFFE77FC4.toInt(), 0xFF57C7E8.toInt(),
)

// ── Pieces ──────────────────────────────────────────────────────────────────

/** The app's glass: smoked, a little light falling on it from above, and a rim that catches it. */
internal fun Canvas.glass(rect: RectF, radius: Float) {
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    paint.color = 0x52000000
    drawRoundRect(rect, radius, radius, paint)
    paint.color = Color.BLACK
    paint.shader = LinearGradient(
        0f, rect.top, 0f, rect.bottom,
        0x1FFFFFFF, 0x08FFFFFF, Shader.TileMode.CLAMP,
    )
    drawRoundRect(rect, radius, radius, paint)
    paint.style = Paint.Style.STROKE
    paint.strokeWidth = 2f
    paint.shader = LinearGradient(
        0f, rect.top, 0f, rect.bottom,
        0x5CFFFFFF, 0x14FFFFFF, Shader.TileMode.CLAMP,
    )
    val inset = RectF(rect).apply { inset(1f, 1f) }
    drawRoundRect(inset, radius - 1f, radius - 1f, paint)
}

/**
 * A cover cropped to [rect]; where none loaded, a quiet tile with the app's mark
 * on it. [lift] puts it above the backdrop instead of on it.
 */
internal fun Canvas.sleeve(
    context: Context,
    bitmap: Bitmap?,
    rect: RectF,
    radius: Float,
    lift: Boolean = false,
) {
    if (lift) {
        val shadow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x73000000
            maskFilter = BlurMaskFilter(rect.width() * 0.09f, BlurMaskFilter.Blur.NORMAL)
        }
        val fallen = RectF(rect).apply { offset(0f, rect.width() * 0.045f) }
        drawRoundRect(fallen, radius, radius, shadow)
    }
    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    if (bitmap != null) {
        val scale = maxOf(rect.width() / bitmap.width, rect.height() / bitmap.height)
        paint.shader = BitmapShader(bitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
            setLocalMatrix(
                Matrix().apply {
                    setScale(scale, scale)
                    postTranslate(
                        rect.centerX() - bitmap.width * scale / 2f,
                        rect.centerY() - bitmap.height * scale / 2f,
                    )
                },
            )
        }
        drawRoundRect(rect, radius, radius, paint)
    } else {
        paint.color = 0xFF2A2A2E.toInt()
        drawRoundRect(rect, radius, radius, paint)
        val markH = rect.height() * 0.34f
        mark(context, rect.centerX() - markH * MARK_RATIO / 2f, rect.centerY() - markH / 2f, markH, 0x66FFFFFF)
    }
}

/** The mark alone, [height] tall from its top left. Returns its width. */
internal fun Canvas.mark(context: Context, left: Float, top: Float, height: Float, color: Int = INK): Float {
    val width = height * MARK_RATIO
    val logo = runCatching { ResourcesCompat.getDrawable(context.resources, R.drawable.ic_logo, null) }
        .getOrNull()?.mutate() ?: return width
    logo.setTint(color)
    val save = save()
    translate(left, top)
    // Bounds are whole pixels: set large and scaled, so a small mark keeps its shape.
    val unit = 1000
    scale(height / unit, height / unit)
    logo.setBounds(0, 0, (unit * MARK_RATIO).toInt(), unit)
    logo.draw(this)
    restoreToCount(save)
    return width
}

/** The mark and the name, centred on [centerX]: how every one of these pictures is signed. */
internal fun Canvas.signature(context: Context, type: ShareType, centerX: Float, baseline: Float = SIGNATURE_BASELINE) {
    val name = type.title(44f)
    val markH = 46f
    val gap = 14f
    val width = markH * MARK_RATIO + gap + name.measureText(BRAND)
    val left = centerX - width / 2f
    mark(context, left, baseline - 39f, markH)
    drawText(BRAND, left + markH * MARK_RATIO + gap, baseline, name)
}

private const val BRAND = "Auden"
private const val MARK_RATIO = 1261f / 1435f

internal suspend fun loadBitmap(context: Context, url: String, px: Int = CARD_ART_PX): Bitmap? = runCatching {
    val request = ImageRequest.Builder(context)
        .data(url.artworkAt(px))
        // A hardware bitmap can't be read, nor drawn into a software canvas.
        .allowHardware(false)
        .build()
    (SingletonImageLoader.get(context).execute(request) as? SuccessResult)?.image?.toBitmap()
}.getOrNull()
