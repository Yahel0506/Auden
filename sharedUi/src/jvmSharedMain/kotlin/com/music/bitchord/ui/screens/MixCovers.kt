package com.music.bitchord.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.music.bitchord.data.model.TopPickKind
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sin

/*
 * The covers of the lists Auden makes each day. Each is a quiet scene made of the list's own pictures — a muted,
 * nearly monochrome tone taken from the image itself, fine grain, light system type — and one piece of Liquid Glass
 * that does a job in it (a needle, a frame, a magnifier, a label), never an ornament. One blur per cover, however
 * many pictures it holds. The glass itself is drawn by [LocalMixGlass].
 */

private val MUTED = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(1.0f) })
private val QUIET = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(1.0f) })
private val SansLight = FontFamily.SansSerif

/** The picture at [index], wrapping round when a list has fewer than that. */
private fun List<String>.at(index: Int): String? = if (isEmpty()) null else this[index % size]

@Composable
private fun Pic(url: String?, modifier: Modifier, filter: ColorFilter? = null) {
    if (url == null) Box(modifier.background(Color(0xFF2A2A2E)))
    else AsyncImage(
        model = url, contentDescription = null, contentScale = ContentScale.Crop, colorFilter = filter,
        modifier = modifier.background(Color(0xFF2A2A2E)),
    )
}

/** A picture, softened, laid out to fill the whole cover and dimmed: the cover's one blur and its tone. */
@Composable
private fun BlurredTone(url: String?, dim: Float = 0.42f, saturation: Float = 1f) {
    Box(Modifier.fillMaxSize()) {
        Pic(url, Modifier.fillMaxSize().graphicsLayer { scaleX = 1.35f; scaleY = 1.35f }.blur(28.dp), saturated(saturation))
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = dim)))
    }
}

private fun saturated(amount: Float): ColorFilter? =
    if (amount == 1f) null else ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(amount) })

/** What the glass is looking at, kept bright inside the lens while the rest of the scene is dimmed round it. */
@Composable
private fun Spotlit(lens: MixLens, content: @Composable BoxScope.() -> Unit) {
    Box(
        Modifier.fillMaxSize().drawWithContent {
            val r = lens.rect()
            val c = lens.cornerPx().coerceAtMost(r.minDimension / 2f)
            val path = androidx.compose.ui.graphics.Path().apply {
                addRoundRect(androidx.compose.ui.geometry.RoundRect(r, androidx.compose.ui.geometry.CornerRadius(c)))
            }
            clipPath(path) { this@drawWithContent.drawContent() }
        },
        content = content,
    )
}

private fun lerp(a: Offset, b: Offset, t: Float) = Offset(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t)

/** Fine film grain: one small tile of noise, repeated and kept very faint. */
private val GrainTile: androidx.compose.ui.graphics.ImageBitmap by lazy {
    val size = 96
    val bitmap = androidx.compose.ui.graphics.ImageBitmap(size, size)
    val canvas = androidx.compose.ui.graphics.Canvas(bitmap)
    val paint = androidx.compose.ui.graphics.Paint()
    val random = kotlin.random.Random(7)
    for (x in 0 until size) for (y in 0 until size) {
        val v = random.nextFloat()
        paint.color = if (v > 0.5f) Color.White.copy(alpha = (v - 0.5f) * 0.9f) else Color.Black.copy(alpha = (0.5f - v) * 0.9f)
        canvas.drawRect(x.toFloat(), y.toFloat(), x + 1f, y + 1f, paint)
    }
    bitmap
}

private fun Modifier.grain(): Modifier = drawWithContent {
    drawContent()
    val brush = androidx.compose.ui.graphics.ShaderBrush(
        androidx.compose.ui.graphics.ImageShader(GrainTile, androidx.compose.ui.graphics.TileMode.Repeated, androidx.compose.ui.graphics.TileMode.Repeated),
    )
    drawRect(brush, alpha = 0.16f)
}

private fun ease(t: Float) = t * t * (3f - 2f * t)

/** The cover's scene on the glass: [lens] over [scene], with the grain over both so the glass sits in the picture. */
@Composable
private fun Cover(lens: MixLens?, scene: @Composable BoxScope.() -> Unit) {
    LocalMixGlass.current.Scene(Modifier.fillMaxSize().grain(), lens, scene)
}

@Composable
private fun fontPx(px: Float) = with(LocalDensity.current) { px.toSp() }

// ---- In loop ---------------------------------------------------------------------------------------------------------

/**
 * The song played most, as a picture disc turning slowly over its own blurred sleeve — fine grooves, a dark rim and a
 * sheen that holds still while the disc turns under it, so it reads as vinyl. The glass is the stylus at the end of a
 * thin tonearm, lying across the disc's outer edge: the rim and the grooves bend under it as they pass.
 */
@Composable
internal fun LoopCover(images: List<String>, w: Float, h: Float, cy: Float) {
    val phase = loopPhase(40_000)
    val d = minOf(w * 0.84f, h * cy * 1.75f).coerceAtLeast(1f)
    val r = d / 2f
    val centre = Offset(w * 0.46f, h * cy)
    val lensR = r * 0.46f
    val stylus = Offset(centre.x + r * 0.62f, centre.y + r * 0.42f)
    val pivot = Offset(w * 0.92f, h * 0.2f)
    val lens = MixLens(
        rect = { centred(stylus.x, stylus.y, lensR * 2f, lensR * 2f) },
        cornerPx = { lensR },
        bendPx = lensR * 0.7f,
        zoom = 1.16f,
        amount = 0.9f,
        rim = 1.4f,
    )
    Cover(lens) {
        BlurredTone(images.at(0), 0.36f, saturation = 1.25f)
        Canvas(Modifier.fillMaxSize()) {
            val drop = centre + Offset(0f, r * 0.06f)
            drawCircle(Brush.radialGradient(listOf(Color.Black.copy(alpha = 0.6f), Color.Transparent), center = drop, radius = r * 1.2f), r * 1.2f, drop)
        }
        Box(
            Modifier
                .offset { IntOffset((centre.x - r).roundToInt(), (centre.y - r).roundToInt()) }
                .size(with(LocalDensity.current) { d.toDp() })
                .graphicsLayer { rotationZ = phase.value * 360f }
                .clip(CircleShape),
        ) {
            Pic(images.at(0), Modifier.fillMaxSize())
            Canvas(Modifier.fillMaxSize()) {
                val rr = size.minDimension / 2f
                var k = 0.37f
                var i = 0
                while (k < 0.97f) {
                    drawCircle(Color.Black.copy(alpha = if (i % 3 == 0) 0.09f else 0.04f), rr * k, style = androidx.compose.ui.graphics.drawscope.Stroke(0.9f))
                    k += 0.016f
                    i++
                }
                drawCircle(Color.Black.copy(alpha = 0.32f), rr * 0.34f, style = androidx.compose.ui.graphics.drawscope.Stroke(rr * 0.012f))
                drawCircle(Color(0xFF0B0B0D), rr * 0.045f)
                drawCircle(Color.Black.copy(alpha = 0.6f), rr * 0.985f, style = androidx.compose.ui.graphics.drawscope.Stroke(rr * 0.03f))
            }
        }
        Canvas(Modifier.fillMaxSize()) {
            // The light on the vinyl stays where it is; the disc turns under it.
            drawCircle(
                Brush.sweepGradient(
                    0f to Color.Transparent, 0.07f to Color.White.copy(alpha = 0.18f), 0.15f to Color.Transparent,
                    0.5f to Color.Transparent, 0.57f to Color.White.copy(alpha = 0.11f), 0.65f to Color.Transparent,
                    1f to Color.Transparent,
                    center = centre,
                ),
                r, centre,
            )
            // The tonearm, from its pivot to the edge of the glass.
            val toward = stylus - pivot
            val unit = toward / toward.getDistance()
            drawLine(
                Color.White.copy(alpha = 0.72f), pivot, stylus - unit * lensR,
                strokeWidth = (w * 0.009f).coerceAtLeast(2f), cap = androidx.compose.ui.graphics.StrokeCap.Round,
            )
            drawCircle(Color.White.copy(alpha = 0.16f), w * 0.034f, pivot)
            drawCircle(Color.White.copy(alpha = 0.6f), w * 0.034f, pivot, style = androidx.compose.ui.graphics.drawscope.Stroke(1.6f))
        }
    }
}

// ---- Genre -----------------------------------------------------------------------------------------------------------

/**
 * Three artists of the genre side by side, dimmed, and a tall glass needle tuning slowly across them: the one under it
 * comes up bright and close, as a station does on a dial. The genre's name is the card's own title, not repeated here.
 */
@Composable
internal fun GenreCover(images: List<String>, label: String, w: Float, h: Float, titleY: Float) {
    val phase = loopPhase(30_000)
    val needleW = w * 0.24f
    val needleH = h * 0.6f
    val lens = MixLens(
        rect = {
            // A dial's needle: it eases into each station and sweeps between them.
            val t = phase.value * 4f
            val stop = floor(t).toInt()
            val stations = floatArrayOf(1f / 6f, 0.5f, 5f / 6f, 0.5f)
            val from = stations[(stop + 3) % 4]
            val to = stations[stop % 4]
            val x = w * (from + (to - from) * ease(((t - stop) / 0.45f).coerceIn(0f, 1f)))
            centred(x, h * 0.36f, needleW, needleH)
        },
        cornerPx = { needleW / 2f },
        bendPx = needleW * 0.36f,
        zoom = 1.14f,
        amount = 0.85f,
        rim = 1.5f,
    )
    @Composable
    fun strips() {
        for (i in 0 until 3) {
            Pic(
                images.at(i),
                Modifier
                    .offset { IntOffset((w / 3f * i).roundToInt(), 0) }
                    .size(with(LocalDensity.current) { (w / 3f + 1f).toDp() }, with(LocalDensity.current) { (h * 0.78f).toDp() }),
            )
        }
    }
    Cover(lens) {
        Box(Modifier.fillMaxSize().background(Color(0xFF111114)))
        strips()
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.42f)))
        Spotlit(lens) { strips() }
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.5f to Color.Transparent, 0.78f to Color(0xFF111114))))
    }
}

// ---- Likes -----------------------------------------------------------------------------------------------------------

/**
 * Nine different sleeves from the likes in a 3×3 wall and a glass frame reading them in order, one after the next: like
 * a drop of liquid it pulls in and stretches as it travels, then swells and settles when it lands.
 */
@Composable
internal fun LikesCover(images: List<String>, w: Float, h: Float, cy: Float) {
    val phase = loopPhase(12_600)
    // The wall keeps above the card's caption, which is laid over the cover's lower third.
    // On the page (nothing laid over the lower third) it is larger and centred, a little above the middle.
    val onPage = cy >= 0.5f
    val side = minOf(w * 0.8f, h * (if (onPage) 0.72f else 0.57f)).coerceAtLeast(1f)
    val gap = side * 0.025f
    val tile = (side - 2f * gap) / 3f
    val left = (w - side) / 2f
    val top = if (onPage) (h - side) * 0.42f else h * 0.065f
    fun centreOf(index: Int) = Offset(left + (index % 3) * (tile + gap) + tile / 2f, top + (index / 3) * (tile + gap) + tile / 2f)
    val frame = tile * 1.16f
    val lens = MixLens(
        rect = {
            val clock = phase.value * 9f
            val step = floor(clock).toInt() % 9
            val f = clock - floor(clock)
            val t = (f / 0.42f).coerceIn(0f, 1f)
            val from = centreOf((step + 8) % 9)
            val to = centreOf(step)
            val c = lerp(from, to, ease(t))
            val squeeze = sin(PI.toFloat() * t)
            // A small swell on landing, then still.
            val land = if (f in 0.42f..0.72f) 0.07f * sin(PI.toFloat() * (f - 0.42f) / 0.3f) else 0f
            val dx = kotlin.math.abs(to.x - from.x)
            val dy = kotlin.math.abs(to.y - from.y)
            val along = if (dx + dy > 0f) dx / (dx + dy) else 0.5f
            val s = 1f - 0.3f * squeeze + land
            val fw = frame * s * (1f + 0.3f * squeeze * along - 0.12f * squeeze * (1f - along))
            val fh = frame * s * (1f + 0.3f * squeeze * (1f - along) - 0.12f * squeeze * along)
            centred(c.x, c.y, fw, fh)
        },
        cornerPx = {
            val f = phase.value * 9f
            val t = ((f - floor(f)) / 0.42f).coerceIn(0f, 1f)
            frame * (0.2f + 0.3f * sin(PI.toFloat() * t))
        },
        bendPx = frame * 0.26f,
        zoom = 1.12f,
        amount = 0.8f,
        rim = 2f,
    )
    val pics = images.distinct()
    @Composable
    fun wall() {
        val tileDp = with(LocalDensity.current) { tile.toDp() }
        val shape = androidx.compose.foundation.shape.RoundedCornerShape(with(LocalDensity.current) { (tile * 0.07f).toDp() })
        for (i in 0 until 9) {
            val c = centreOf(i)
            Pic(
                pics.at(i),
                Modifier
                    .offset { IntOffset((c.x - tile / 2f).roundToInt(), (c.y - tile / 2f).roundToInt()) }
                    .size(tileDp)
                    .clip(shape),
            )
        }
    }
    Cover(lens) {
        BlurredTone(pics.at(4), 0.6f)
        wall()
    }
}

// ---- One year ago ------------------------------------------------------------------------------------------------------

/** The sleeve sharp over its own blur, the year huge behind it and a horizontal glass capsule lying over the year. Still. */
@Composable
internal fun YearCover(images: List<String>, year: String, w: Float, h: Float, cy: Float) {
    val sleeve = minOf(w * 0.5f, h * cy * 1.05f).coerceAtLeast(1f)
    val yearY = h * cy + sleeve * 0.52f
    val capsuleW = w * 0.78f
    val capsuleH = w * 0.15f
    val lens = MixLens(
        rect = { centred(w / 2f, yearY, capsuleW, capsuleH) },
        cornerPx = { capsuleH / 2f },
        bendPx = capsuleH * 0.38f,
        zoom = 1.1f,
    )
    Cover(lens) {
        BlurredTone(images.at(0), 0.4f)
        Text(
            year, color = Color.White.copy(alpha = 0.34f), maxLines = 1, softWrap = false,
            style = TextStyle(fontFamily = SansLight, fontWeight = FontWeight.Thin, fontSize = fontPx(w * 0.34f), letterSpacing = (-2).sp),
            modifier = Modifier.align(Alignment.TopCenter).offset { IntOffset(0, (yearY - w * 0.23f).roundToInt()) },
        )
        Pic(
            images.at(0),
            Modifier
                .offset { IntOffset(((w - sleeve) / 2f).roundToInt(), (h * cy - sleeve * 0.62f).roundToInt()) }
                .size(with(LocalDensity.current) { sleeve.toDp() })
                .clip(androidx.compose.foundation.shape.RoundedCornerShape(with(LocalDensity.current) { (sleeve * 0.04f).toDp() })),
            QUIET,
        )
    }
}

// ---- An artist ---------------------------------------------------------------------------------------------------------

/**
 * The artist's photograph filling the cover and drifting, a dark fall under the name so the white reads, and the name
 * large and centred inside a drop of glass measured on it — a little wider than the letters, as tall as they are — that
 * breathes slowly and bends the ends of the name.
 */
@Composable
internal fun ArtistCover(images: List<String>, name: String, w: Float, h: Float, nameY: Float) {
    val phase = loopPhase(22_000)
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val margin = w * 0.0125f * 2f // 4 px of a 400 px cover, a side
    val cap = w * (370f / 400f)
    val baseSize = w * 0.19f
    val weight = FontWeight.SemiBold
    val (fontSize, textW) = remember(name, w) {
        val base = measurer.measure(name.ifBlank { " " }, TextStyle(fontFamily = SansLight, fontWeight = weight, fontSize = with(density) { baseSize.toSp() }), softWrap = false, maxLines = 1)
        val maxText = cap - 2f * margin
        val scale = if (base.size.width > maxText) maxText / base.size.width else 1f
        (baseSize * scale) to (base.size.width * scale)
    }
    val pillW = textW + 2f * margin
    val pillH = fontSize * 1.05f
    val left = (w - textW) / 2f
    val topY = h * nameY
    val lens = MixLens(
        rect = {
            val a = 2f * PI.toFloat() * phase.value
            val breathe = 1f + 0.025f * sin(a * 2f)
            centred(w / 2f, topY + fontSize * 0.08f + pillH / 2f + h * 0.004f * sin(a), pillW * breathe, pillH * (2f - breathe))
        },
        cornerPx = { pillH / 2f },
        bendPx = (pillH * 0.3f).coerceAtMost(44f),
        zoom = 1.04f,
        amount = 0.7f,
        rim = 1.5f,
    )
    Cover(lens) {
        Box(Modifier.fillMaxSize().background(Color(0xFF111114)))
        Pic(
            images.at(0),
            Modifier.fillMaxSize().graphicsLayer {
                val a = 2f * PI.toFloat() * phase.value
                val s = 1.12f + 0.1f * (0.5f - 0.5f * cos(a))
                scaleX = s; scaleY = s
                translationX = w * 0.05f * sin(a)
                translationY = -h * 0.03f * (0.5f - 0.5f * cos(a))
            },
        )
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.3f to Color.Transparent, 0.62f to Color.Black.copy(alpha = 0.55f), 1f to Color.Black.copy(alpha = 0.85f))))
        Text(
            name, color = Color.White, maxLines = 1, softWrap = false,
            style = TextStyle(fontFamily = SansLight, fontWeight = weight, fontSize = fontPx(fontSize)),
            modifier = Modifier.offset { IntOffset(left.roundToInt(), topY.roundToInt()) },
        )
    }
}

// ---- Because you like ------------------------------------------------------------------------------------------------------

/**
 * The song itself, sharp on its own blurred sleeve, as the year's sleeve is; under it, the songs like it running past in
 * a strip, and a glass frame held right under the song that brings up close whichever of them is passing: the ones
 * that are like this one, picked out from under it.
 */
@Composable
internal fun BecauseCover(images: List<String>, w: Float, h: Float, cy: Float) {
    val seed = images.firstOrNull()
    val others = images.drop(1).filter { it != seed }.distinct().take(6)
    if (seed == null || others.size < 2) { LoupeCover(images, w, h, cy); return }
    val phase = loopPhase(30_000)
    val sleeve = minOf(w * 0.46f, h * 0.36f).coerceAtLeast(1f)
    val sleeveTop = h * 0.07f
    val tile = w * 0.25f
    val gap = tile * 0.08f
    val pitch = tile + gap
    val stripY = sleeveTop + sleeve + h * 0.035f + tile / 2f
    val period = others.size * pitch
    val copies = kotlin.math.ceil((w + period) / period).toInt() + 1
    val frame = tile * 1.2f
    val lens = MixLens(
        rect = { centred(w / 2f, stripY, frame, frame) },
        cornerPx = { frame * 0.24f },
        bendPx = frame * 0.28f,
        zoom = 1.14f,
        amount = 0.85f,
        rim = 1.8f,
    )
    @Composable
    fun strip() {
        val tileDp = with(LocalDensity.current) { tile.toDp() }
        val shape = androidx.compose.foundation.shape.RoundedCornerShape(with(LocalDensity.current) { (tile * 0.08f).toDp() })
        for (copy in 0 until copies) {
            others.forEachIndexed { k, url ->
                Pic(
                    url,
                    Modifier
                        .offset {
                            val x = (copy * others.size + k) * pitch - phase.value * period - period + (w / 2f - tile / 2f) % pitch
                            IntOffset(x.roundToInt(), (stripY - tile / 2f).roundToInt())
                        }
                        .size(tileDp)
                        .clip(shape),
                )
            }
        }
    }
    Cover(lens) {
        BlurredTone(seed, 0.45f)
        strip()
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.38f)))
        Spotlit(lens) { strip() }
        Box(Modifier.align(Alignment.TopCenter).offset { IntOffset(0, sleeveTop.roundToInt()) }) {
            Pic(
                seed,
                Modifier
                    .size(with(LocalDensity.current) { sleeve.toDp() })
                    .clip(androidx.compose.foundation.shape.RoundedCornerShape(with(LocalDensity.current) { (sleeve * 0.05f).toDp() })),
            )
        }
    }
}

// ---- New for you -----------------------------------------------------------------------------------------------------------

/**
 * New music running past, a few large sleeves at a time: one column rising down the middle and the columns either side
 * falling, cut by the cover's edges. A round glass is held still in the middle of it as a viewfinder, and whatever is
 * passing under it comes up close.
 */
@Composable
internal fun NewCover(images: List<String>, w: Float, h: Float, cy: Float) {
    val phase = loopPhase(70_000)
    val distinct = images.distinct()
    // Each column closes on itself: a multiple of three covers, nine at least, repeating only with fewer than nine.
    val pool = if (distinct.size >= 9) distinct.take((distinct.size / 3) * 3).take(12) else List(9) { distinct.at(it) ?: "" }
    val m = pool.size / 3
    val tile = w * 0.48f
    val gap = w * 0.035f
    val pitch = tile + gap
    val period = m * pitch
    // The middle column centred; the others half off the edges.
    val left = w / 2f - tile / 2f - pitch
    val rows = kotlin.math.ceil(h / pitch).toInt() + m + 3
    val d = tile * 1.04f
    val lens = MixLens(
        rect = { centred(w / 2f, h * cy, d, d) },
        cornerPx = { d / 2f },
        bendPx = d * 0.3f,
        zoom = 1.16f,
        amount = 0.9f,
        rim = 1.6f,
    )
    Cover(lens) {
        Box(Modifier.fillMaxSize().background(Color(0xFF0E0E11)))
        val tileDp = with(LocalDensity.current) { tile.toDp() }
        val shape = androidx.compose.foundation.shape.RoundedCornerShape(with(LocalDensity.current) { (tile * 0.06f).toDp() })
        for (col in 0 until 3) {
            val rising = col == 1
            for (j in 0 until rows) {
                Pic(
                    pool[(j % m) * 3 + col],
                    Modifier
                        .offset {
                            val off = if (rising) period * (1f - phase.value) else period * phase.value
                            // The side columns sit half a tile lower, so the rows do not line up across.
                            val stagger = if (rising) 0f else pitch / 2f
                            IntOffset((left + col * pitch).roundToInt(), ((j - 1 - m) * pitch + off + stagger).roundToInt())
                        }
                        .size(tileDp)
                        .clip(shape),
                )
            }
        }
        // Only a soft fall under the caption, so its white reads.
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.45f to Color.Transparent, 0.68f to Color.Black.copy(alpha = 0.62f), 1f to Color.Black.copy(alpha = 0.9f))))
    }
}

// ---- Any other ---------------------------------------------------------------------------------------------------------------

/** A sleeve sharp over its own blur, with a round glass magnifier drifting over it: for the lists with no cover of their own. */
@Composable
internal fun LoupeCover(images: List<String>, w: Float, h: Float, cy: Float) {
    val phase = loopPhase(30_000)
    val sleeve = minOf(w * 0.62f, h * cy * 1.4f).coerceAtLeast(1f)
    val r = sleeve * 0.22f
    val lens = MixLens(
        rect = {
            val a = 2f * PI.toFloat() * phase.value
            centred(w / 2f + sleeve * 0.22f * cos(a), h * cy + sleeve * 0.18f * sin(a), r * 2f, r * 2f)
        },
        cornerPx = { r },
        bendPx = r * 0.5f,
        zoom = 1.1f,
    )
    Cover(lens) {
        BlurredTone(images.at(0), 0.45f)
        Pic(
            images.at(0),
            Modifier
                .offset { IntOffset(((w - sleeve) / 2f).roundToInt(), (h * cy - sleeve / 2f).roundToInt()) }
                .size(with(LocalDensity.current) { sleeve.toDp() })
                .clip(androidx.compose.foundation.shape.RoundedCornerShape(with(LocalDensity.current) { (sleeve * 0.04f).toDp() })),
            QUIET,
        )
    }
}

/** True for the kinds whose cover is an artist's photograph. */
internal fun TopPickKind.isArtistCover(): Boolean =
    this == TopPickKind.DEEP_CUTS || this == TopPickKind.ARTIST_AND_SIMILAR || this == TopPickKind.FEATURED_ARTIST
