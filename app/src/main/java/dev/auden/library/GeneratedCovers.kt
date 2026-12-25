package dev.auden.library

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import com.music.bitchord.data.model.TopPickKind
import dev.auden.home.GeneratedMixes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.security.MessageDigest
import kotlin.math.max
import kotlin.math.min

/**
 * The covers of the playlists the app makes itself — Replay's, a DJ session's, a daily list kept in the library —
 * drawn once, as a picture, in the same language as the covers of the lists on Home: a quiet scene of the list's own
 * sleeves and photographs in one muted tone, fine grain, light type, and one piece of glass that does a job in it.
 *
 * A picture rather than the live cover, so every place that shows a playlist (the cards, the Library, Recents, its page,
 * the "add to playlist" sheet) shows the same thing without knowing what made it. It is saved as the playlist's own
 * cover ([CustomPlaylistCovers]), and made again only when what it is made of changes ([coverKey]), so it does not
 * shift between one opening and the next. The glass here is drawn, not refracted: a magnified patch, a film, a specular
 * edge lit from the top left and a shadow.
 */
object GeneratedCovers {
    private const val SIDE = 900
    private const val PREFS = "generated_covers"

    /** What a cover is made of; two playlists with the same ingredients get the same picture. */
    data class Recipe(
        val layout: Layout,
        /** The pictures, in the order the layout uses them. */
        val images: List<String>,
        /** The word on it: a year, a genre, an artist. */
        val label: String = "",
        /** Further lines, for the layouts that have them (Replay's period and artists). */
        val lines: List<String> = emptyList(),
    )

    enum class Layout { DISC, STRIPS, WALL, YEAR, ARTIST, LOUPE, REPLAY }

    fun recipeFor(mix: GeneratedMixes.Mix): Recipe = when (mix.kind) {
        TopPickKind.IN_LOOP -> Recipe(Layout.DISC, mix.images)
        TopPickKind.GENRE_MIX -> Recipe(Layout.STRIPS, mix.images, mix.title)
        TopPickKind.LIKES_MIX, TopPickKind.NEW_FOR_YOU -> Recipe(Layout.WALL, mix.images)
        TopPickKind.ONE_YEAR_AGO -> Recipe(Layout.YEAR, mix.images, mix.title)
        TopPickKind.DEEP_CUTS, TopPickKind.ARTIST_AND_SIMILAR, TopPickKind.FEATURED_ARTIST -> Recipe(Layout.ARTIST, mix.images, mix.title)
        else -> Recipe(Layout.LOUPE, mix.images)
    }

    /**
     * Replay's: the banner its playlist is opened from on the Replay page, as it is there — the warm gradient tinted by
     * the top artist's photograph, "Auden Stats", the year (or ∞) huge, the period and the top artists under it.
     */
    fun replayRecipe(big: String, periodLabel: String?, artists: String, artistPhoto: String?) =
        Recipe(Layout.REPLAY, listOfNotNull(artistPhoto), big, listOf(periodLabel.orEmpty(), artists))

    /** A DJ session's: the sleeves of its first songs. */
    fun sessionRecipe(songCovers: List<String>) = Recipe(Layout.WALL, songCovers)

    fun coverKey(recipe: Recipe): String {
        // The banner has the feature's name drawn on it, so a cover drawn under another name has to be drawn again.
        val layout = if (recipe.layout == Layout.REPLAY) "${recipe.layout.name}|Auden Stats" else recipe.layout.name
        return MessageDigest.getInstance("SHA-1").digest((layout + "|" + recipe.label + "|" + recipe.lines.joinToString("|") + "|" + recipe.images.joinToString("\n")).toByteArray())
            .joinToString("") { "%02x".format(it) }.take(16)
    }

    /**
     * Gives [playlistId] the cover [recipe] describes, unless it already wears it. Returns the cover's address, or null
     * when it could not be drawn (no picture to draw from, nothing loaded in time): the playlist is left as it was.
     */
    suspend fun ensure(context: Context, playlistId: String, recipe: Recipe): String? {
        val app = context.applicationContext
        val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val key = coverKey(recipe)
        val current = LocalPlaylists.get(playlistId)?.coverUrl
        if (prefs.getString(playlistId, null) == key && CustomPlaylistCovers.isCustom(current) && current != null && CustomPlaylistCovers.usable(current)) return current
        // A cover the listener chose themselves is theirs.
        if (CustomPlaylistCovers.isCustom(current) && prefs.getString(playlistId, null) == null) return current
        val bitmap = withTimeoutOrNull(6_000) { withContext(Dispatchers.IO) { render(app, recipe) } } ?: return null
        val url = CustomPlaylistCovers.save(app, playlistId, bitmap) ?: return null
        prefs.edit().putString(playlistId, key).apply()
        LocalPlaylists.setCover(playlistId, url)
        return url
    }

    // ---- Drawing ---------------------------------------------------------------------------------------------------

    private suspend fun load(context: Context, url: String?): Bitmap? {
        if (url.isNullOrBlank()) return null
        val result = SingletonImageLoader.get(context).execute(ImageRequest.Builder(context).data(url).size(600, 600).allowHardware(false).build())
        return (result as? SuccessResult)?.image?.toBitmap()
    }

    private suspend fun render(context: Context, recipe: Recipe): Bitmap? {
        val pics = recipe.images.map { load(context, it) }
        if (recipe.layout == Layout.REPLAY) {
            val out = Bitmap.createBitmap(SIDE, SIDE, Bitmap.Config.ARGB_8888)
            replay(Canvas(out), SIDE.toFloat(), pics.firstOrNull(), context.getString(com.music.bitchord.R.string.auden_stats), recipe.label, recipe.lines.getOrNull(0).orEmpty(), recipe.lines.getOrNull(1).orEmpty())
            return out
        }
        val first = pics.firstOrNull { it != null } ?: return null
        fun pic(i: Int) = pics.getOrNull(i) ?: pics.filterNotNull().let { it[i % it.size] }
        val out = Bitmap.createBitmap(SIDE, SIDE, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        val s = SIDE.toFloat()
        when (recipe.layout) {
            Layout.DISC -> disc(c, s, pic(0))
            Layout.STRIPS -> strips(c, s, pic(0), pic(1), pic(2), recipe.label)
            Layout.WALL -> wall(c, s, (0 until 9).map(::pic))
            Layout.YEAR -> year(c, s, pic(0), pic(1).takeIf { pics.size > 1 } ?: pic(0), recipe.label)
            Layout.ARTIST -> artist(c, s, pic(0), recipe.label)
            Layout.LOUPE -> loupe(c, s, first)
            Layout.REPLAY -> Unit
        }
        grain(c, s)
        return out
    }

    private val muted = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(1f) })
    private val quiet = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(1f) })
    private fun paint(filter: ColorMatrixColorFilter? = null) = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply { colorFilter = filter }

    /** The cover's one soft background: the picture shrunk and stretched back, muted and dimmed. */
    private fun backdrop(c: Canvas, s: Float, bmp: Bitmap, dim: Int = 120) {
        val small = Bitmap.createScaledBitmap(bmp, 24, 24, true)
        c.drawBitmap(small, null, RectF(-s * 0.15f, -s * 0.15f, s * 1.15f, s * 1.15f), paint(muted))
        c.drawColor(Color.argb(dim, 0, 0, 0))
    }

    private fun square(c: Canvas, bmp: Bitmap, box: RectF, radius: Float, filter: ColorMatrixColorFilter? = quiet) {
        val side = min(bmp.width, bmp.height)
        val src = android.graphics.Rect((bmp.width - side) / 2, (bmp.height - side) / 2, (bmp.width + side) / 2, (bmp.height + side) / 2)
        val path = Path().apply { addRoundRect(box, radius, radius, Path.Direction.CW) }
        c.save(); c.clipPath(path); c.drawBitmap(bmp, src, box, paint(filter)); c.restore()
    }

    /** The glass: [bmp]'s centre patch of [box] enlarged a tenth, a film, a fine edge lit from the top left, a shadow. */
    private fun glass(c: Canvas, box: RectF, radius: Float, drawScene: (Canvas) -> Unit) {
        val shadow = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(70, 0, 0, 0); setShadowLayer(box.height() * 0.22f, 0f, box.height() * 0.08f, Color.argb(90, 0, 0, 0)) }
        c.drawRoundRect(box, radius, radius, shadow)
        val path = Path().apply { addRoundRect(box, radius, radius, Path.Direction.CW) }
        c.save()
        c.clipPath(path)
        // What is under, drawn again enlarged about the lens's centre: its centre magnified.
        c.scale(1.1f, 1.1f, box.centerX(), box.centerY())
        drawScene(c)
        c.restore()
        c.drawRoundRect(box, radius, radius, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(34, 255, 255, 255) })
        val rim = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; strokeWidth = max(2f, box.height() * 0.018f)
            shader = LinearGradient(box.left, box.top, box.right, box.bottom, intArrayOf(Color.argb(235, 255, 255, 255), Color.argb(0, 255, 255, 255), Color.argb(0, 255, 255, 255)), floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP)
        }
        c.drawRoundRect(RectF(box).apply { inset(rim.strokeWidth / 2f, rim.strokeWidth / 2f) }, radius, radius, rim)
    }

    private fun text(c: Canvas, s: String, x: Float, baseline: Float, size: Float, weight: Int, alpha: Int, fitWidth: Float? = null, centre: Boolean = false): Float {
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(alpha, 255, 255, 255)
            typeface = Typeface.create("sans-serif", Typeface.NORMAL).let { if (android.os.Build.VERSION.SDK_INT >= 28) Typeface.create(it, weight, false) else it }
            textSize = size
        }
        if (fitWidth != null && p.measureText(s) > fitWidth) p.textSize = size * fitWidth / p.measureText(s)
        val w = p.measureText(s)
        c.drawText(s, if (centre) x - w / 2f else x, baseline, p)
        return p.textSize
    }

    private fun disc(c: Canvas, s: Float, bmp: Bitmap) {
        backdrop(c, s, bmp, 130)
        val r = s * 0.31f
        val cx = s / 2f; val cy = s / 2f
        c.save(); c.rotate(-18f, cx, cy)
        val path = Path().apply { addCircle(cx, cy, r, Path.Direction.CW) }
        c.save(); c.clipPath(path); square(c, bmp, RectF(cx - r, cy - r, cx + r, cy + r), 0f); c.restore()
        val groove = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 1.5f; color = Color.argb(28, 0, 0, 0) }
        for (i in 1..4) c.drawCircle(cx, cy, r * (0.55f + i * 0.1f), groove)
        c.drawCircle(cx, cy, r * 0.07f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(140, 0, 0, 0) })
        c.restore()
        val lr = r * 0.62f
        val nx = cx + r * 0.8f; val ny = cy - r * 0.64f
        c.drawLine(s * 1.02f, -s * 0.02f, nx, ny, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(80, 255, 255, 255); strokeWidth = 5f })
        val scene = { cv: Canvas ->
            backdrop(cv, s, bmp, 130)
            cv.save(); cv.rotate(-18f, cx, cy); cv.clipPath(path); square(cv, bmp, RectF(cx - r, cy - r, cx + r, cy + r), 0f); cv.restore()
        }
        glass(c, RectF(nx - lr, ny - lr, nx + lr, ny + lr), lr, scene)
    }

    private fun strips(c: Canvas, s: Float, a: Bitmap, b: Bitmap, d: Bitmap, label: String) {
        c.drawColor(Color.rgb(23, 23, 26))
        val bitmaps = listOf(a, b, d)
        val scene = { cv: Canvas ->
            bitmaps.forEachIndexed { i, bmp ->
                val box = RectF(s / 3f * i, 0f, s / 3f * (i + 1) + 1f, s)
                val side = min(bmp.width, bmp.height)
                val w = (side / 3f).toInt().coerceAtLeast(1)
                val src = android.graphics.Rect((bmp.width - w) / 2, (bmp.height - side) / 2, (bmp.width + w) / 2, (bmp.height + side) / 2)
                cv.drawBitmap(bmp, src, box, paint(muted))
            }
            cv.drawRect(0f, s * 0.4f, s, s, Paint().apply { shader = LinearGradient(0f, s * 0.4f, 0f, s, Color.TRANSPARENT, Color.argb(180, 0, 0, 0), Shader.TileMode.CLAMP) })
        }
        scene(c)
        if (label.isNotBlank()) text(c, label, s * 0.075f, s * 0.9f, s * 0.085f, 300, 235, s * 0.8f)
        val w = s * 0.2f
        glass(c, RectF(s * 0.5f - w / 2f, s * 0.4f - s * 0.31f, s * 0.5f + w / 2f, s * 0.4f + s * 0.31f), w / 2f, scene)
    }

    private fun wall(c: Canvas, s: Float, tiles: List<Bitmap>) {
        backdrop(c, s, tiles[4], 140)
        val side = s * 0.82f; val gap = side * 0.02f; val t = (side - 2 * gap) / 3f
        val left = (s - side) / 2f; val top = (s - side) / 2f
        fun box(i: Int) = RectF(left + (i % 3) * (t + gap), top + (i / 3) * (t + gap), left + (i % 3) * (t + gap) + t, top + (i / 3) * (t + gap) + t)
        val scene = { cv: Canvas -> backdrop(cv, s, tiles[4], 140); for (i in 0 until 9) square(cv, tiles[i], box(i), t * 0.06f, muted) }
        scene(c)
        val centre = box(4)
        val f = t * 0.61f
        glass(c, RectF(centre.centerX() - f, centre.centerY() - f, centre.centerX() + f, centre.centerY() + f), f * 0.4f, scene)
    }

    /** The Replay page's banner, square: the same gradient, words and sizes as its card there. */
    private fun replay(c: Canvas, s: Float, photo: Bitmap?, word: String, big: String, period: String, artists: String) {
        val base = intArrayOf(0xFFFFC107.toInt(), 0xFFFFA000.toInt(), 0xFFFF3D2E.toInt(), 0xFFB04A12.toInt())
        val tones = photo?.let { b -> Bitmap.createScaledBitmap(b, 2, 2, true).let { t -> intArrayOf(t.getPixel(0, 0), t.getPixel(1, 0), t.getPixel(0, 1), t.getPixel(1, 1)) } }
        fun mix(a: Int, b: Int, t: Float) = Color.rgb(
            (Color.red(a) + (Color.red(b) - Color.red(a)) * t).toInt(),
            (Color.green(a) + (Color.green(b) - Color.green(a)) * t).toInt(),
            (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * t).toInt(),
        )
        val colours = IntArray(4) { i -> if (tones == null) base[i] else mix(base[i], tones[i], 0.65f) }
        c.drawRect(0f, 0f, s, s, Paint().apply { shader = LinearGradient(0f, 0f, 0f, s, colours, floatArrayOf(0f, 0.4f, 0.62f, 1f), Shader.TileMode.CLAMP) })
        text(c, word, s * 0.075f, s * 0.16f, s * 0.115f, 800, 255)
        text(c, big, s / 2f, s * 0.6f, s * 0.33f, 800, 255, s * 0.88f, centre = true)
        // The top artists, in one or two centred lines, and the period over them when it is one.
        val lines = run {
            val probe = Paint().apply { textSize = s * 0.046f }
            if (probe.measureText(artists) <= s * 0.86f) listOf(artists) else {
                val cut = artists.indexOf(", ", artists.length / 2).takeIf { it > 0 } ?: artists.lastIndexOf(", ")
                if (cut > 0) listOf(artists.substring(0, cut + 1), artists.substring(cut + 2)) else listOf(artists)
            }
        }
        var y = s * 0.93f - (lines.size - 1) * s * 0.058f
        if (period.isNotBlank()) text(c, period, s / 2f, y - s * 0.075f, s * 0.05f, 700, 255, s * 0.86f, centre = true)
        lines.forEach { line ->
            text(c, line, s / 2f, y, s * 0.046f, 400, 255, s * 0.86f, centre = true)
            y += s * 0.058f
        }
    }

    private fun year(c: Canvas, s: Float, sleeve: Bitmap, photo: Bitmap, label: String) {
        backdrop(c, s, photo, 110)
        val side = s * 0.5f
        val yearY = s * 0.5f + side * 0.52f
        val scene = { cv: Canvas ->
            backdrop(cv, s, photo, 110)
            text(cv, label, s / 2f, yearY + s * 0.1f, s * 0.34f, 100, 90, s * 0.86f, centre = true)
            square(cv, sleeve, RectF((s - side) / 2f, s * 0.5f - side * 0.62f, (s + side) / 2f, s * 0.5f + side * 0.38f), side * 0.04f)
        }
        scene(c)
        val w = s * 0.78f; val h = s * 0.15f
        glass(c, RectF(s / 2f - w / 2f, yearY - h / 2f, s / 2f + w / 2f, yearY + h / 2f), h / 2f, scene)
    }

    private fun artist(c: Canvas, s: Float, photo: Bitmap, name: String) {
        val side = min(photo.width, photo.height)
        val src = android.graphics.Rect((photo.width - side) / 2, (photo.height - side) / 2, (photo.width + side) / 2, (photo.height + side) / 2)
        val scene = { cv: Canvas ->
            cv.drawBitmap(photo, src, RectF(0f, 0f, s, s), paint(quiet))
            cv.drawRect(0f, s * 0.35f, s, s, Paint().apply { shader = LinearGradient(0f, s * 0.35f, 0f, s, Color.TRANSPARENT, Color.argb(200, 0, 0, 0), Shader.TileMode.CLAMP) })
            text(cv, name, s * 0.075f, s * 0.9f, s * 0.19f, 500, 255, s * (370f / 400f) - s * 0.025f)
            Unit
        }
        scene(c)
        val size = text(Canvas(Bitmap.createBitmap(1, 1, Bitmap.Config.ALPHA_8)), name, 0f, 0f, s * 0.19f, 500, 0, s * (370f / 400f) - s * 0.025f)
        val p = Paint().apply { textSize = size }
        val pad = s * 0.0125f
        val h = size * 1.05f
        glass(c, RectF(s * 0.075f - pad, s * 0.9f - size * 0.85f, s * 0.075f + p.measureText(name) + pad, s * 0.9f - size * 0.85f + h), h / 2f, scene)
    }

    private fun loupe(c: Canvas, s: Float, bmp: Bitmap) {
        backdrop(c, s, bmp, 120)
        val side = s * 0.62f
        val box = RectF((s - side) / 2f, (s - side) / 2f, (s + side) / 2f, (s + side) / 2f)
        val scene = { cv: Canvas -> backdrop(cv, s, bmp, 120); square(cv, bmp, box, side * 0.04f) }
        scene(c)
        val r = side * 0.22f
        glass(c, RectF(s / 2f + side * 0.1f - r, s / 2f - side * 0.05f - r, s / 2f + side * 0.1f + r, s / 2f - side * 0.05f + r), r, scene)
    }

    private fun grain(c: Canvas, s: Float) {
        val random = java.util.Random(7)
        val p = Paint()
        val n = (s * s / 70f).toInt()
        repeat(n) {
            p.color = if (random.nextBoolean()) Color.argb(14 + random.nextInt(14), 255, 255, 255) else Color.argb(14 + random.nextInt(14), 0, 0, 0)
            val x = random.nextFloat() * s; val y = random.nextFloat() * s
            c.drawRect(x, y, x + 1.5f, y + 1.5f, p)
        }
    }
}
