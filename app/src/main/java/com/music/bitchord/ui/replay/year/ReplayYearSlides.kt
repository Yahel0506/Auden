package com.music.bitchord.ui.replay.year

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.core.graphics.ColorUtils
import com.music.bitchord.R
import com.music.bitchord.data.model.CARD_ART_PX
import com.music.bitchord.data.model.HEADER_ART_PX
import com.music.bitchord.data.model.ROW_ART_PX
import com.music.bitchord.data.model.artworkAt
import com.music.bitchord.ui.haptics.Haptic
import com.music.bitchord.ui.player.MeshPalette
import com.music.bitchord.ui.replay.CHROME_HEIGHT
import com.music.bitchord.ui.replay.Cover
import com.music.bitchord.ui.replay.ReplayRow
import com.music.bitchord.ui.replay.ReplayArtworkImage
import com.music.bitchord.ui.replay.albumRows
import com.music.bitchord.ui.replay.artistRows
import com.music.bitchord.ui.replay.formatDay
import com.music.bitchord.ui.replay.formatHour
import com.music.bitchord.ui.replay.grouped
import com.music.bitchord.ui.replay.songRows
import java.time.LocalDate
import java.time.format.TextStyle as DateTextStyle
import dev.auden.metadata.edited

/**
 * One card of the year story, drawn over the backdrop the shell has already laid down.
 *
 * Each card says one thing, in the middle of the screen, the way a good year-in-review does: a short line that sets
 * it up, the thing itself large, and a line under it. Things arrive by rising a little and coming into focus, numbers
 * count up, pictures settle into place from a touch too close; nothing slams, shakes or spins. A card's colours are
 * its own picture's, so the words and the liquid behind them belong together.
 */
@Composable
fun YearSlideContent(slide: YearSlide, year: ReplayYear, palette: MeshPalette) {
    val accent = remember(palette) { accentOf(palette) }
    val summary = year.data.summary
    // The countdowns' places fill the whole card, the picture running edge to edge.
    when (slide) {
        YearSlide.SONG_THIRD, YearSlide.SONG_SECOND, YearSlide.SONG_REVEAL -> {
            val place = when (slide) { YearSlide.SONG_THIRD -> 3; YearSlide.SONG_SECOND -> 2; else -> 1 }
            summary.songRows(3).getOrNull(place - 1)?.let { row ->
                val plays = pluralStringResource(R.plurals.replay_year_played_times, row.plays, grouped(row.plays.toLong()))
                SongRoulette(year, place, row, plays, accent, cameFrom = summary.songRows(3).getOrNull(place))
            }
            return
        }
        YearSlide.ARTIST_THIRD, YearSlide.ARTIST_SECOND, YearSlide.ARTIST_REVEAL -> {
            val place = when (slide) { YearSlide.ARTIST_THIRD -> 3; YearSlide.ARTIST_SECOND -> 2; else -> 1 }
            summary.artistRows(3).getOrNull(place - 1)?.let { row ->
                ArtistStage(place, row, together(row), accent, slide.revealAtMs)
            }
            return
        }
        YearSlide.ALBUM_THIRD, YearSlide.ALBUM_SECOND, YearSlide.ALBUM_REVEAL -> {
            val place = when (slide) { YearSlide.ALBUM_THIRD -> 3; YearSlide.ALBUM_SECOND -> 2; else -> 1 }
            summary.albumRows(3).getOrNull(place - 1)?.let { row ->
                AlbumSpotlight(place, row, together(row), accent, slide.revealAtMs, kicker = null)
            }
            return
        }
        else -> Unit
    }
    Box(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 26.dp)
            .padding(top = CHROME_HEIGHT + 6.dp, bottom = 72.dp),
    ) {
        when (slide) {
            YearSlide.OPENER -> Opener(year)
            YearSlide.MINUTES_TEASE -> Tease(
                stringResource(R.string.replay_year_minutes_tease_title),
                stringResource(R.string.replay_year_minutes_tease_detail),
                accent,
            )
            YearSlide.MINUTES -> Minutes(year, accent)
            YearSlide.BUSIEST_DAY -> BusiestDay(year, accent)
            YearSlide.BUSIEST_SONG -> BusiestSong(year, accent)
            YearSlide.CLOCK -> Clock(year, accent)
            YearSlide.PERSONALITY -> Personality(year, accent)
            YearSlide.GENRES -> Genres(year, accent)
            YearSlide.ARTIST_TEASE -> Tease(
                stringResource(R.string.replay_year_artist_start),
                stringResource(R.string.replay_year_artist_tease_detail),
                Color.White,
            )
            YearSlide.ALBUM_TEASE -> Tease(
                stringResource(R.string.replay_year_albums),
                stringResource(R.string.replay_year_artist_tease_detail),
                Color.White,
            )
            YearSlide.TOP_ARTISTS -> Ranking(stringResource(R.string.replay_year_top_artists), summary.artistRows(5), circular = true, accent = accent)
            YearSlide.SONG_TEASE -> SongTease(year, accent)
            YearSlide.TOP_SONGS -> Ranking(stringResource(R.string.replay_year_summary_songs), summary.songRows(5), circular = false, accent = accent)
            YearSlide.ALBUMS -> Ranking(stringResource(R.string.replay_year_albums), summary.albumRows(5), circular = false, accent = accent)
            YearSlide.MONTHS -> Months(year, accent)
            YearSlide.DISCOVERY -> Discovery(year, accent)
            YearSlide.SUMMARY -> Column(Modifier.fillMaxSize()) { Summary(year, accent) }
            else -> Unit
        }
    }
}

/** Who is listening, by first name, for the card that asks if they are ready. Null when the profile has no name. */
val LocalListenerName = androidx.compose.runtime.staticCompositionLocalOf<String?> { null }

@Composable
private fun together(row: ReplayRow): String =
    stringResource(R.string.replay_year_minutes_together, grouped(row.ms / 60_000)) +
        "  ·  " + pluralStringResource(R.plurals.replay_play_count, row.plays, grouped(row.plays.toLong()))

// ── Type ────────────────────────────────────────────────────────────────────

/**
 * Inter's ExtraBold cut, for everything large on a card. The app's own family stops at Bold (its W900 falls back to
 * that), which is too light for a card's one big word.
 */
private val YearDigits = FontFamily(Font(R.font.inter_extrabold, FontWeight.W900))

private fun display(size: TextUnit) = TextStyle(
    fontFamily = YearDigits,
    fontWeight = FontWeight.W900,
    fontSize = size,
    lineHeight = size * 1.04f,
    letterSpacing = (-0.02).em,
    textAlign = TextAlign.Center,
    color = Color.White,
)

private val KickerStyle = TextStyle(fontSize = 19.sp, lineHeight = 25.sp, fontWeight = FontWeight.W600, textAlign = TextAlign.Center)
private val DetailStyle = TextStyle(fontSize = 17.sp, lineHeight = 23.sp, fontWeight = FontWeight.W500, textAlign = TextAlign.Center)

/** The old cards' heavy type, still used by the summary. */
private val Huge = TextStyle(fontWeight = FontWeight.W900, letterSpacing = (-3).sp, color = Color.White)
private fun huge(size: TextUnit) = Huge.copy(fontSize = size, lineHeight = size * 0.95f)

// ── Motion ──────────────────────────────────────────────────────────────────

private fun easeOutQuint(x: Float): Float = 1f - (1f - x).let { it * it * it * it * it }

/**
 * Comes in at [start]: rising [fromY] and settling from [fromScale], fading up on the way, on a long, soft ease with no
 * overshoot. With motion reduced it only fades.
 */
private fun Modifier.appear(
    clock: SlideClock,
    start: Long,
    duration: Long = 750,
    fromY: Dp = 16.dp,
    fromScale: Float = 1f,
    haptic: Haptic? = null,
): Modifier {
    if (haptic != null) clock.beat(start + duration / 3, haptic)
    return graphicsLayer {
        val p = window(clock.elapsed(), start, duration)
        alpha = easeOutCubic((p * 1.5f).coerceAtMost(1f))
        if (clock.reduceMotion) return@graphicsLayer
        val e = easeOutQuint(p)
        translationY = fromY.toPx() * (1f - e)
        val s = fromScale + (1f - fromScale) * e
        scaleX = s
        scaleY = s
    }
}

/** A card's content, one column in the middle of the screen. */
@Composable
private fun Stage(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
        content = content,
    )
}

/** The small line that sets a card up. */
@Composable
private fun Kicker(text: String, start: Long, color: Color = Color.White.copy(alpha = 0.86f)) {
    Text(text, style = KickerStyle, color = color, modifier = Modifier.appear(LocalSlideClock.current, start))
}

/** The line under the thing, quieter. */
@Composable
private fun Detail(text: String, start: Long, color: Color = Color.White.copy(alpha = 0.72f)) {
    Text(text, style = DetailStyle, color = color, modifier = Modifier.appear(LocalSlideClock.current, start))
}

/** A word, a name or a figure, large, shrinking to fit [maxLines] rather than running off the card. */
@Composable
private fun Big(text: String, start: Long, size: TextUnit, color: Color = Color.White, maxLines: Int = 2, haptic: Haptic? = null) {
    BasicText(
        text,
        style = display(size).copy(color = color),
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
        autoSize = TextAutoSize.StepBased(minFontSize = size * 0.5f, maxFontSize = size, stepSize = 1.sp),
        modifier = Modifier.appear(LocalSlideClock.current, start, fromY = 22.dp, fromScale = 0.96f, haptic = haptic),
    )
}

/** A sentence that comes in a word at a time, centred. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Words(text: String, start: Long, style: TextStyle, color: Color = Color.White, stagger: Long = 70) {
    val clock = LocalSlideClock.current
    val words = remember(text) { text.split(' ').filter { it.isNotEmpty() } }
    val gap = style.fontSize.value.dp * 0.24f
    FlowRow(horizontalArrangement = Arrangement.spacedBy(gap, Alignment.CenterHorizontally)) {
        words.forEachIndexed { i, word ->
            Text(word, style = style, color = color, modifier = Modifier.appear(clock, start + i * stagger, fromY = 14.dp))
        }
    }
}

/** A picture coming into place: settling from a touch too close as it comes into view, then very slowly breathing. */
@Composable
private fun Picture(url: String?, fallback: String, size: Dp, shape: Shape, start: Long, turn: Boolean = false) {
    val clock = LocalSlideClock.current
    clock.beat(start + 320, Haptic.Tap)
    Cover(
        url = url,
        fallbackText = fallback,
        size = size,
        shape = shape,
        px = HEADER_ART_PX,
        elevated = true,
        modifier = Modifier
            .breathe(clock, start + 1_100, amount = 0.012f, periodMs = 4_200f)
            .graphicsLayer {
                val p = window(clock.elapsed(), start, 1_000)
                alpha = easeOutCubic((p * 1.6f).coerceAtMost(1f))
                if (clock.reduceMotion) return@graphicsLayer
                val e = easeOutQuint(p)
                val s = 1.10f - 0.10f * e
                scaleX = s
                scaleY = s
                if (turn) {
                    // The number one turns to face you as it arrives.
                    rotationY = 55f * (1f - e)
                    cameraDistance = 16f * density
                }
            },
    )
}

// ── Cards ───────────────────────────────────────────────────────────────────

@Composable
private fun Opener(year: ReplayYear) {
    val clock = LocalSlideClock.current
    val reveal = YearSlide.OPENER.revealAtMs
    val q = OPENER_QUESTION_MS
    val name = LocalListenerName.current
    val question = if (name != null) stringResource(R.string.replay_year_ready_named, name) else stringResource(R.string.replay_year_ready)
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        // First the question, alone on the dark, a word at a time; it lifts away as the wall comes in behind it.
        Box(
            Modifier.fillMaxWidth().graphicsLayer {
                val out = window(clock.elapsed(), q - 500, 500)
                alpha = 1f - out
                if (!clock.reduceMotion) {
                    val s = 1f + 0.06f * out
                    scaleX = s
                    scaleY = s
                    translationY = -24.dp.toPx() * out
                }
            },
            contentAlignment = Alignment.Center,
        ) {
            Words(question, 300, display(44.sp), stagger = 160)
        }
        CoverWall(year, start = q, modifier = Modifier.fillMaxWidth().height(420.dp))
        // A pool of shade under the year, so it reads over any artwork.
        Box(
            Modifier
                .fillMaxWidth()
                .height(420.dp)
                .graphicsLayer { alpha = window(clock.elapsed(), q, 800) }
                .background(Brush.radialGradient(0f to Color.Black.copy(alpha = 0.72f), 0.75f to Color.Black.copy(alpha = 0.25f), 1f to Color.Transparent)),
        )
        Stage {
            Kicker(stringResource(R.string.replay_year_opener_start), q + 250)
            BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                val size = (maxWidth.value * 0.36f).coerceAtMost(132f).sp
                Row {
                    year.year.toString().forEachIndexed { index, digit ->
                        Text(
                            digit.toString(),
                            style = display(size).copy(lineHeight = size),
                            modifier = Modifier.appear(clock, reveal - 600 + index * 140L, fromY = 40.dp, fromScale = 0.9f, haptic = Haptic.Tap),
                        )
                    }
                }
            }
            Kicker(stringResource(R.string.replay_year_opener_end), reveal + 200)
            Spacer(Modifier.height(26.dp))
            Detail(stringResource(R.string.replay_year_opener_detail), reveal + 900)
        }
    }
}

/** A card that only sets the next one up: one line, large, and a quiet one under it. */
@Composable
private fun Tease(title: String, detail: String, accent: Color) {
    Stage {
        Words(title, 250, display(36.sp), color = accent)
        Spacer(Modifier.height(18.dp))
        Detail(detail, 1_200)
    }
}

@Composable
private fun Minutes(year: ReplayYear, accent: Color) {
    val clock = LocalSlideClock.current
    val summary = year.data.summary
    val reveal = YearSlide.MINUTES.revealAtMs
    val countFor = 2_000L
    Stage {
        Kicker(stringResource(R.string.replay_year_minutes_start), 200)
        Spacer(Modifier.height(16.dp))
        val digits = grouped(summary.minutes).length
        CountUp(
            target = summary.minutes,
            start = reveal,
            duration = countFor,
            style = display(if (digits > 7) 70.sp else 92.sp),
            color = accent,
            format = ::grouped,
            modifier = Modifier.appear(clock, reveal - 150, fromY = 0.dp, fromScale = 0.92f),
        )
        Text(
            pluralStringResource(R.plurals.replay_year_minutes_word, summary.minutes.toInt().coerceAtLeast(0)),
            style = display(34.sp),
            modifier = Modifier.appear(clock, reveal + 300),
        )
        Spacer(Modifier.height(30.dp))
        val days = summary.minutes / 1_440.0
        val amount = if (days >= 1) {
            stringResource(R.string.replay_year_minutes_days_value, String.format(java.util.Locale.getDefault(), "%.1f", days))
        } else {
            stringResource(R.string.replay_year_minutes_hours_value, grouped(summary.hours))
        }
        Words(
            stringResource(R.string.replay_year_minutes_days_start) + " " + amount + " " + stringResource(R.string.replay_year_minutes_days_end),
            start = reveal + countFor + 300,
            style = KickerStyle.copy(fontSize = 21.sp),
        )
    }
}

@Composable
private fun BusiestDay(year: ReplayYear, accent: Color) {
    val clock = LocalSlideClock.current
    val summary = year.data.summary
    val reveal = YearSlide.BUSIEST_DAY.revealAtMs
    val busiest = summary.busiestDay ?: return
    val date = remember(busiest) { runCatching { LocalDate.parse(busiest) }.getOrNull() } ?: return
    val locale = java.util.Locale.getDefault()
    val weekday = remember(date) { date.dayOfWeek.getDisplayName(DateTextStyle.FULL, locale).replaceFirstChar { it.titlecase(locale) } }
    val month = remember(date) { java.time.format.DateTimeFormatter.ofPattern("LLLL", locale).format(date).replaceFirstChar { it.titlecase(locale) } }
    val minutes = summary.busiestDayMs / 60_000
    Stage {
        Kicker(stringResource(R.string.replay_year_busiest_start), 200)
        Spacer(Modifier.height(22.dp))
        Kicker(weekday, reveal - 200, accent)
        // The day itself, as large as the card allows, and its month under it.
        BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            val size = (maxWidth.value * 0.52f).coerceAtMost(200f).sp
            Text(
                date.dayOfMonth.toString(),
                style = display(size).copy(lineHeight = size * 0.92f),
                color = accent,
                modifier = Modifier.appear(clock, reveal, duration = 900, fromY = 30.dp, fromScale = 0.85f, haptic = Haptic.Slam),
            )
        }
        Big(month, reveal + 250, 40.sp, maxLines = 1)
        Spacer(Modifier.height(34.dp))
        CountUp(
            target = minutes,
            start = reveal + 900,
            duration = 1_400,
            style = display(54.sp),
            format = ::grouped,
            modifier = Modifier.appear(clock, reveal + 800, fromY = 10.dp),
        )
        Text(
            pluralStringResource(R.plurals.replay_year_minutes_word, minutes.toInt().coerceAtLeast(0)),
            style = display(22.sp),
            color = Color.White.copy(alpha = 0.8f),
            modifier = Modifier.appear(clock, reveal + 1_100),
        )
    }
}



/** A glow of the card's colour behind the first place, slowly breathing. */
@Composable
private fun Glow(accent: Color, start: Long, size: Dp) {
    val clock = LocalSlideClock.current
    Box(
        Modifier
            .width(size * 1.7f)
            .height(size * 1.7f)
            .graphicsLayer {
                val t = clock.elapsed()
                val p = window(t, start, 900)
                alpha = easeOutCubic(p) * (0.85f + 0.15f * kotlin.math.sin(t / 700f))
            }
            .background(Brush.radialGradient(listOf(accent.copy(alpha = 0.55f), accent.copy(alpha = 0.15f), Color.Transparent))),
    )
}

/** Under each place's picture: its number, large, the name, who it is by, and what it came to. */
@Composable
private fun PlaceCaption(place: Int, row: ReplayRow, detail: String, accent: Color, reveal: Long) {
    val clock = LocalSlideClock.current
    val first = place == 1
    val numberSize = if (first) 96.sp else 72.sp
    Text(
        stringResource(R.string.replay_year_rank, place),
        style = display(numberSize).copy(lineHeight = numberSize * 0.9f),
        color = accent,
        modifier = Modifier.graphicsLayer {
            val p = window(clock.elapsed(), reveal, if (first) 800 else 650)
            alpha = easeOutCubic((p * 1.6f).coerceAtMost(1f))
            if (clock.reduceMotion) return@graphicsLayer
            val from = if (first) 1.7f else 1.25f
            val s = from + (1f - from) * easeOutQuint(p)
            scaleX = s
            scaleY = s
        },
    )
    Spacer(Modifier.height(4.dp))
    Big(row.title, reveal + 300, if (first) 40.sp else 34.sp, haptic = if (first) Haptic.Slam else Haptic.Tap)
    row.subtitle?.takeIf { it.isNotBlank() }?.let {
        Spacer(Modifier.height(2.dp))
        Detail(it, reveal + 550, accent)
    }
    Spacer(Modifier.height(4.dp))
    Detail(detail, reveal + 800)
}

/** A place's frame: the content in the middle, clear of the bars and the controls. */
@Composable
private fun PlaceFrame(@Suppress("UNUSED_PARAMETER") url: String?, @Suppress("UNUSED_PARAMETER") start: Long, content: @Composable ColumnScope.() -> Unit) {
    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 26.dp)
                .padding(top = CHROME_HEIGHT + 6.dp, bottom = 76.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
            content = content,
        )
    }
}




/** The caption at the foot of a full-screen place: its number, the name, who it is by and what it came to. */
@Composable
private fun FootCaption(place: Int, row: ReplayRow, detail: String, accent: Color, start: Long, kicker: String? = null) {
    Column(
        Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 26.dp).padding(bottom = 80.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        kicker?.let { Kicker(it, start - 200) }
        Kicker(stringResource(R.string.replay_year_rank, place), start, accent)
        Spacer(Modifier.height(4.dp))
        Big(row.title, start + 200, if (place == 1) 42.sp else 36.sp, haptic = if (place == 1) Haptic.Slam else Haptic.Tap)
        row.subtitle?.takeIf { it.isNotBlank() }?.let {
            Spacer(Modifier.height(2.dp))
            Detail(it, start + 450, accent)
        }
        Spacer(Modifier.height(6.dp))
        Detail(detail, start + 700, Color.White.copy(alpha = 0.8f))
    }
}

/** The dark that rises from the foot of a full-screen picture, under its caption. */
@Composable
private fun FootShade(start: Long) {
    val clock = LocalSlideClock.current
    Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = easeOutCubic(window(clock.elapsed(), start, 700)) }
            .background(Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.35f), 0.35f to Color.Transparent, 0.55f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.88f))),
    )
}

/**
 * A song's place, told as a search. A lens of Liquid Glass holds still in the middle of the screen while the year's
 * sleeves pass under it, the camera whipping from one to the next and overshooting each a little as it stops, slowing
 * as it goes; the sleeves swell under the lens and shrink and dim fast the further they are from it. Each stop is
 * felt. When it stops for good, the sleeve under it lights up and holds for a breath.
 *
 * It begins where the place before it ended: that song's sleeve filling the screen, pulling back until it is one
 * sleeve among the rest, the field closing in around it — so going from one place to the next is one continuous shot.
 *
 * For the third and second places the chosen sleeve then grows on its own until it is the screen, the rest flung out
 * past the edges, and the sharp full-size picture takes its place, framed the same. For the first, the search runs
 * longer, and the sleeve grows where it lies, up into the middle of the card, whole, in a glow, while everything else
 * falls away into the dark.
 */
@Composable
private fun SongRoulette(year: ReplayYear, place: Int, row: ReplayRow, detail: String, accent: Color, cameFrom: ReplayRow?) {
    val clock = LocalSlideClock.current
    val density = androidx.compose.ui.platform.LocalDensity.current
    val first = place == 1
    val search = if (first) SONG_TOP_SEARCH_MS else SONG_SEARCH_MS
    val intro = SONG_INTRO_MS
    val settle = intro + search
    val hold = 450L
    val art = remember(year) { year.data.summary.songs.mapNotNull { it.song.edited().thumbnailUrl }.distinct() }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val w = constraints.maxWidth.toFloat()
        val h = constraints.maxHeight.toFloat()
        val centre = Offset(w / 2f, h * 0.46f)
        val cell = w / 3.0f
        val gap = cell * 0.12f
        val side = cell - gap
        val cols = 11
        val rows = 15
        val cc = cols / 2
        val cr = rows / 2
        // Where the place before sits in the field: where the shot starts.
        val prevCell = (cc - 2) to (cr - 2)
        val field = remember(art, row.artworkUrl, cameFrom?.artworkUrl) {
            val others = art.filter { it != row.artworkUrl && it != cameFrom?.artworkUrl }.ifEmpty { listOfNotNull(row.artworkUrl) }
            val shuffled = others.shuffled(kotlin.random.Random(place * 31 + 7))
            List(rows * cols) { i ->
                when (i) {
                    cr * cols + cc -> row.artworkUrl
                    prevCell.second * cols + prevCell.first -> cameFrom?.artworkUrl ?: shuffled.getOrNull(i % shuffled.size.coerceAtLeast(1))
                    else -> shuffled.getOrNull(i % shuffled.size.coerceAtLeast(1))
                }
            }
        }
        // The hunt: from the place before, wide whips across the field, the last stop the chosen one.
        val hops = remember(place) {
            val r = kotlin.random.Random(place * 97 + 3)
            val n = if (first) 9 else 7
            List(n) { k ->
                when (k) {
                    0 -> prevCell
                    n - 1 -> cc to cr
                    else -> (cc + r.nextInt(-2, 3)) to (cr + r.nextInt(-3, 4))
                }
            }
        }
        // Each hop longer than the one before: quick at first, then slower and slower into the last.
        val hopAt = remember(hops, search) {
            List(hops.size) { k -> intro + (search * Math.pow(k.toDouble() / (hops.size - 1), 1.8)).toLong() }
        }
        hopAt.drop(1).forEachIndexed { k, at -> clock.beat(at, if (k == hops.size - 2) Haptic.Tap else Haptic.Tick) }
        fun world(c: Int, r: Int) = Offset((c - cc) * cell, (r - cr) * cell)
        fun camera(t: Float): Offset {
            var from = world(hops[0].first, hops[0].second)
            if (t <= intro) return from
            var fromT = intro.toFloat()
            for (k in 1 until hops.size) {
                val to = world(hops[k].first, hops[k].second)
                val at = hopAt[k].toFloat()
                if (t < at) {
                    // A whip with a little overshoot past each stop, settling back onto it.
                    val p = easeOutBack(((t - fromT) / (at - fromT).coerceAtLeast(1f)).coerceIn(0f, 1f), 1.15f)
                    return Offset(from.x + (to.x - from.x) * p, from.y + (to.y - from.y) * p)
                }
                from = to
                fromT = at
            }
            return Offset.Zero
        }
        fun pulse(t: Float): Float {
            val last = hopAt.drop(1).lastOrNull { it <= t } ?: return 0f
            val after = (t - last) / 240f
            return if (after in 0f..1f) kotlin.math.sin(after * Math.PI.toFloat()) else 0f
        }
        val diveAt = settle + hold
        val dive = 1_000L
        val grow = 1_100L
        val big = minOf(w * 0.78f, with(density) { 330.dp.toPx() })
        val bigCentreY = h * 0.38f
        // How large the sleeve is when it is the screen: a touch past it, and the sharp picture is framed the same.
        val fill = h * FILL_OVER / side
        // The fisheye: across the field a sleeve's place is pulled in toward the lens along a curve whose slope is its
        // size, so the ones near the lens are large and almost touching, and the far ones small and packed together.
        val swell = 1.4f
        // Reaches chosen so a sleeve at the screen's edge is half the size of one at the lens.
        val reachX = w * 0.5f
        val reachY = h * 0.5f
        val lensSide = side * swell * 1.06f
        // The glass comes up as the hunt starts and goes, still in place, before the dive: its enlargement and its
        // bending ease down to nothing, so letting go of it changes nothing on screen.
        val strength = {
            val t = clock.elapsed()
            easeOutCubic(window(t, intro - 350, 450)) * (1f - easeInOutCubic(window(t, settle + 80, hold - 80)))
        }
        val lens = com.music.bitchord.ui.screens.MixLens(
            rect = { androidx.compose.ui.geometry.Rect(Offset(centre.x - lensSide / 2f, centre.y - lensSide / 2f), Size(lensSide, lensSide)) },
            cornerPx = { lensSide * 0.24f },
            bendPx = lensSide * 0.3f,
            zoom = 1.45f,
            amount = 0.9f,
            rim = 2f,
            strength = strength,
        )
        val searching by remember(clock) { androidx.compose.runtime.derivedStateOf { !clock.reduceMotion && clock.elapsed() in (intro - 350f)..(settle + hold.toFloat()) } }
        val sideDp = with(density) { side.toDp() }
        Box(Modifier.fillMaxSize()) {
            com.music.bitchord.ui.screens.LocalMixGlass.current.Scene(Modifier.fillMaxSize(), lens.takeIf { searching }) {
                Box(Modifier.fillMaxSize().background(Color(0xFF0A0A0D)))
                val chosenIndex = cr * cols + cc
                val prevIndex = prevCell.second * cols + prevCell.first
                val order = remember { (0 until rows * cols).filter { it != chosenIndex && it != prevIndex } + prevIndex + chosenIndex }
                order.forEach { i ->
                    val c = i % cols
                    val r = i / cols
                    val chosen = i == chosenIndex
                    val previous = i == prevIndex && cameFrom != null
                    Cover(
                        url = field[i],
                        fallbackText = "",
                        size = sideDp,
                        shape = RoundedCornerShape(8.dp),
                        px = if (chosen || previous) HEADER_ART_PX else ROW_ART_PX,
                        elevated = chosen,
                        modifier = Modifier.graphicsLayer {
                            val t = clock.elapsed()
                            val cam = if (clock.reduceMotion) Offset.Zero else camera(t)
                            val wp = world(c, r)
                            val lx = wp.x - cam.x
                            val ly = wp.y - cam.y
                            // Each axis bent on its own, so rows stay rows and columns columns: a grid swelling at its
                            // middle, not a ball.
                            val tx = kotlin.math.tanh(lx / reachX)
                            val ty = kotlin.math.tanh(ly / reachY)
                            var x = centre.x + swell * reachX * tx
                            var y = centre.y + swell * reachY * ty
                            // A sleeve's size is the curve's slope where it lies, the smaller of the two, never below half.
                            val slope = minOf(1f - tx * tx, 1f - ty * ty)
                            var scale = (swell * slope).coerceAtLeast(MIN_SLEEVE)
                            var a = 0.35f + 0.65f * slope
                            // The shot in: the place before fills the screen and pulls back into the field, which closes in
                            // around it from outside.
                            val back = if (clock.reduceMotion || cameFrom == null) 1f else easeInOutCubic(window(t, 0, intro))
                            if (previous) {
                                scale = fill + (scale - fill) * back
                                a = 1f
                            } else if (cameFrom != null) {
                                val push = 1f + 2.4f * (1f - back)
                                x = centre.x + (x - centre.x) * push
                                y = centre.y + (y - centre.y) * push
                                a *= back
                            } else {
                                a *= easeOutCubic(window(t, 0, intro))
                            }
                            if (chosen) a = maxOf(a, easeOutCubic(window(t, settle - 100, 400)))
                            if (!clock.reduceMotion) {
                                if (first) {
                                    val g = easeOutQuint(window(t, diveAt, grow))
                                    if (chosen) {
                                        scale += (big / side - scale) * g
                                        y += (bigCentreY - centre.y) * g
                                        a = 1f
                                    } else {
                                        a *= 1f - 0.9f * g
                                    }
                                } else {
                                    // The dive: the chosen sleeve grows until it is the screen, the rest flung outwards.
                                    val e = easeInOutCubic(window(t, diveAt, dive))
                                    if (chosen) {
                                        scale += (fill - scale) * e
                                        a = 1f
                                    } else {
                                        val push = 1f + 3.5f * e
                                        x = centre.x + (x - centre.x) * push
                                        y = centre.y + (y - centre.y) * push
                                        a *= 1f - e
                                    }
                                }
                            }
                            alpha = a.coerceIn(0f, 1f)
                            translationX = x - side / 2f
                            translationY = y - side / 2f
                            scaleX = scale
                            scaleY = scale
                        },
                    )
                }
            }
        }
        // The place before, sharp and filling the screen, for the first moment of the shot: the frame the last card
        // ended on.
        if (cameFrom != null) {
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = 1f - easeOutCubic(window(clock.elapsed(), 0, intro / 3)) },
            ) {
                ReplayArtworkImage(
                    model = cameFrom.artworkUrl.artworkAt(FULL_ART_PX),
                    modifier = Modifier.fillMaxSize().graphicsLayer {
                        val t = clock.elapsed()
                        // From the frame the last card ended on (pushed in to FILL_PUSHED), pulling back with the field.
                        val s = FILL_PUSHED - (FILL_PUSHED - 0.5f) * easeInOutCubic(window(t, 0, intro))
                        scaleX = s
                        scaleY = s
                        transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, centre.y / h)
                    },
                )
            }
        }
        if (!first) {
            // Where the dive lands: the sharp full-size picture, framed as the sleeve that grew into it, then pushing in.
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val t = clock.elapsed()
                        alpha = easeOutCubic(window(t, diveAt + dive * 8 / 10, dive * 3 / 10))
                        if (!clock.reduceMotion) {
                            // Framed as the sleeve that grew into it, then pushing slowly in.
                            val s = FILL_OVER + (FILL_PUSHED - FILL_OVER) * easeOutCubic(window(t, diveAt + dive, 9_000))
                            scaleX = s
                            scaleY = s
                            transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, centre.y / h)
                        }
                    },
            ) {
                ReplayArtworkImage(
                    model = row.artworkUrl.artworkAt(FULL_ART_PX),
                    modifier = Modifier.fillMaxSize(),
                )
            }
            FootShade(diveAt + dive)
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
                FootCaption(place, row, detail, accent, diveAt + dive + 150)
            }
        } else {
            val bigDp = with(density) { big.toDp() }
            Box(Modifier.offset { androidx.compose.ui.unit.IntOffset((w / 2f - big * 0.85f).toInt(), (bigCentreY - big * 0.85f).toInt()) }) {
                Glow(accent, diveAt + 300, bigDp)
            }
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
                FootCaption(place, row, detail, accent, diveAt + grow - 200, kicker = stringResource(R.string.replay_year_song_start))
            }
        }
    }
}

/**
 * An artist's place, told as a stage in the dark. Their photograph fills the screen, sharp, but in shadow and without
 * colour; a spotlight wanders across it, bringing the colour back wherever it falls, and comes to rest on them. For the
 * first place the light then opens out until the whole stage is lit.
 */
@Composable
private fun ArtistStage(place: Int, row: ReplayRow, detail: String, accent: Color, reveal: Long) {
    val clock = LocalSlideClock.current
    val first = place == 1
    val seek = 300L
    val rest = reveal - 300
    clock.beat(rest, if (first) Haptic.Slam else Haptic.Tap)
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val w = constraints.maxWidth.toFloat()
        val h = constraints.maxHeight.toFloat()
        val photo = row.artworkUrl.artworkAt(FULL_ART_PX)
        fun spot(t: Float): Pair<Offset, Float> {
            // Three stops across the stage, then the middle: a wandering beam finding its mark.
            val path = listOf(Offset(w * 0.18f, h * 0.22f), Offset(w * 0.82f, h * 0.30f), Offset(w * 0.28f, h * 0.48f), Offset(w * 0.5f, h * 0.38f))
            val p = ((t - seek) / (rest - seek).toFloat()).coerceIn(0f, 1f)
            val seg = (p * (path.size - 1)).coerceAtMost(path.size - 1.0001f)
            val k = seg.toInt()
            val f = easeInOutCubic(seg - k)
            val a = path[k]
            val b = path[k + 1]
            val at = Offset(a.x + (b.x - a.x) * f, a.y + (b.y - a.y) * f)
            var radius = w * (0.17f + 0.33f * easeInOutCubic(p))
            if (first) radius += h * 1.3f * easeInOutCubic(window(t, rest + 900, 1_400))
            return at to radius
        }
        // The stage in shadow: the photograph without colour, darkened.
        val grey = remember { androidx.compose.ui.graphics.ColorFilter.colorMatrix(androidx.compose.ui.graphics.ColorMatrix().apply { setToSaturation(0f) }) }
        // Dark at first: only the beam shows anything, so the face is guessed at before it is seen. Once the light has
        // found them, the rest of the stage comes up, faint.
        Box(Modifier.fillMaxSize().graphicsLayer { alpha = 0.55f * easeOutCubic(window(clock.elapsed(), rest + 200, 1_200)) }) {
            ReplayArtworkImage(
                model = photo,
                colorFilter = grey,
                modifier = Modifier.fillMaxSize(),
            )
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.62f)))
        }
        // The lit part: the same photograph in colour, seen only inside the beam.
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    compositingStrategy = CompositingStrategy.Offscreen
                    alpha = easeOutCubic(window(clock.elapsed(), seek, 500))
                }
                .drawWithContent {
                    drawContent()
                    val (at, radius) = if (clock.reduceMotion) Offset(w / 2f, h / 2f) to h * 2f else spot(clock.elapsed())
                    drawRect(
                        Brush.radialGradient(0f to Color.Black, 0.62f to Color.Black, 1f to Color.Transparent, center = at, radius = radius),
                        blendMode = BlendMode.DstIn,
                    )
                },
        ) {
            ReplayArtworkImage(
                model = photo,
                modifier = Modifier.fillMaxSize(),
            )
        }
        // The beam's own light on the floor of the stage, faint, in the card's colour.
        Box(
            Modifier
                .fillMaxSize()
                .drawBehind {
                    if (clock.reduceMotion) return@drawBehind
                    val t = clock.elapsed()
                    val (at, radius) = spot(t)
                    val a = 0.22f * easeOutCubic(window(t, seek, 500)) * (1f - window(t, rest + 900, 1_200))
                    drawCircle(Brush.radialGradient(listOf(accent.copy(alpha = a), Color.Transparent), at, radius * 1.2f), radius * 1.2f, at)
                },
        )
        FootShade(rest)
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
            FootCaption(place, row, detail, accent, rest + 200, kicker = if (first) stringResource(R.string.replay_year_artist_start) else null)
        }
    }
}

/** The smallest a sleeve in the songs' field gets, against one under the lens. */
private const val MIN_SLEEVE = 0.55f

/** A sleeve filling the screen: a touch taller than it, so no edge shows. */
private const val FILL_OVER = 1.12f

/** And where its slow push-in ends, which is the frame the next song's place starts from. */
private const val FILL_PUSHED = 1.2f

/** How large a picture is asked for when it fills the screen. */
private const val FULL_ART_PX = 1400

/**
 * An album's place: the sleeve lands, and the record slides half out of it to the side and turns, its label the
 * cover itself. The first one's record comes all the way out, in a glow of the card's colour.
 */
@Composable
private fun AlbumSpotlight(place: Int, row: ReplayRow, detail: String, accent: Color, reveal: Long, @Suppress("UNUSED_PARAMETER") kicker: String?) {
    val clock = LocalSlideClock.current
    val first = place == 1
    val open = reveal - 750
    PlaceFrame(row.artworkUrl, 0L) {
        BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            val side = minOf(maxWidth * (if (first) 0.6f else 0.54f), if (first) 250.dp else 220.dp)
            val out = if (first) 0.55f else 0.42f
            if (first) Glow(accent, open, side)
            // Sleeve and record together, set left of centre by half of how far the record comes out.
            Box(
                Modifier
                    .width(side)
                    .height(side)
                    .graphicsLayer { translationX = -side.toPx() * out / 2f * easeOutQuint(window(clock.elapsed(), open + 500, 1_000)) },
            ) {
                Vinyl(
                    label = row.artworkUrl,
                    size = side * 0.96f,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .graphicsLayer {
                            val t = clock.elapsed()
                            val slide = if (clock.reduceMotion) 1f else easeOutQuint(window(t, open + 500, 1_000))
                            translationX = side.toPx() * out * slide
                            alpha = if (window(t, open + 450, 1) > 0f) 1f else 0f
                            rotationZ = if (clock.reduceMotion) 0f else (t - open) * 0.06f
                        },
                )
                Cover(
                    row.artworkUrl, row.title, side, RoundedCornerShape(4.dp), HEADER_ART_PX, elevated = true,
                    modifier = Modifier.graphicsLayer {
                        val p = window(clock.elapsed(), open, 700)
                        alpha = easeOutCubic((p * 1.6f).coerceAtMost(1f))
                        if (clock.reduceMotion) return@graphicsLayer
                        val e = easeOutQuint(p)
                        translationY = -50.dp.toPx() * (1f - e)
                        rotationZ = -6f * (1f - e)
                    },
                )
            }
        }
        Spacer(Modifier.height(26.dp))
        PlaceCaption(place, row, detail, accent, reveal)
    }
    clock.beat(open + 300, Haptic.Tap)
    clock.beat(open + 900, if (first) Haptic.Slam else Haptic.Tick)
}

/** A record: black, with its grooves catching the light, and the album's cover as its label. */
@Composable
private fun Vinyl(label: String?, size: Dp, modifier: Modifier = Modifier) {
    Box(
        modifier
            .width(size)
            .height(size)
            .drawBehind {
                val r = size.toPx() / 2f
                drawCircle(Color(0xFF0E0E10), r, center)
                var k = 0.38f
                while (k < 0.97f) {
                    drawCircle(Color.White.copy(alpha = 0.045f), r * k, center, style = Stroke(1f))
                    k += 0.035f
                }
                drawCircle(
                    Brush.sweepGradient(
                        0f to Color.Transparent, 0.12f to Color.White.copy(alpha = 0.10f), 0.25f to Color.Transparent,
                        0.5f to Color.Transparent, 0.62f to Color.White.copy(alpha = 0.08f), 0.75f to Color.Transparent,
                        1f to Color.Transparent, center = center,
                    ),
                    r, center,
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Cover(label, "", size * 0.36f, CircleShape, CARD_ART_PX)
        Box(Modifier.width(size * 0.04f).height(size * 0.04f).background(Color(0xFF0E0E10), CircleShape))
    }
}

/** A picture's URL at the size a whole-width picture needs. */
private fun String?.artworkSized(): String? = artworkAt(HEADER_ART_PX)

@Composable
private fun BusiestSong(year: ReplayYear, accent: Color) {
    val song = year.data.busiestDaySong ?: return
    val reveal = YearSlide.BUSIEST_SONG.revealAtMs
    Stage {
        Kicker(stringResource(R.string.replay_year_busiest_song_start), 200)
        Spacer(Modifier.height(24.dp))
        BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Picture(song.edited().thumbnailUrl, song.edited().title, minOf(maxWidth * 0.68f, 280.dp), RoundedCornerShape(16.dp), reveal - 400)
        }
        Spacer(Modifier.height(24.dp))
        Big(song.edited().title, reveal + 300, 30.sp)
        Spacer(Modifier.height(4.dp))
        Detail(song.edited().artist, reveal + 600, accent)
    }
}

@Composable
private fun Clock(year: ReplayYear, accent: Color) {
    val context = LocalContext.current
    val clock = LocalSlideClock.current
    val summary = year.data.summary
    val peak = summary.peakHour ?: return
    val reveal = YearSlide.CLOCK.revealAtMs
    Stage {
        Kicker(stringResource(R.string.replay_year_clock_start), 200)
        Spacer(Modifier.height(8.dp))
        Big(formatHour(context, peak), reveal, 80.sp, accent, maxLines = 1, haptic = Haptic.Tap)
        Spacer(Modifier.height(34.dp))
        HourBars(summary.hourOfDay, peak, accent, reveal - 500, Modifier.fillMaxWidth().height(120.dp))
    }
    for (h in 0 until 24) clock.beat(reveal - 500 + h * 35L + 200L, Haptic.Tick)
}

/**
 * The day as twenty-four bars, how much was played in each hour, growing in from midnight; the busiest one in the
 * card's colour and the rest in faint white.
 */
@Composable
private fun HourBars(hours: List<Long>, peak: Int, accent: Color, start: Long, modifier: Modifier) {
    val clock = LocalSlideClock.current
    val heights = remember(hours) {
        val max = hours.maxOrNull()?.coerceAtLeast(1L) ?: 1L
        FloatArray(24) { hours.getOrElse(it) { 0L }.toFloat() / max }
    }
    Box(
        modifier.drawBehind {
            val t = clock.elapsed()
            val slot = size.width / 24f
            val bar = slot * 0.56f
            for (h in 0 until 24) {
                val grow = if (clock.reduceMotion) 1f else easeOutQuint(window(t, start + h * 35L, 700))
                if (grow <= 0f) continue
                val tall = size.height * (0.05f + 0.95f * heights[h]) * grow
                drawRoundRect(
                    color = if (h == peak) accent else Color.White.copy(alpha = 0.32f),
                    topLeft = Offset(h * slot + (slot - bar) / 2f, size.height - tall),
                    size = Size(bar, tall),
                    cornerRadius = CornerRadius(bar / 2f),
                )
            }
        },
    )
}

@Composable
private fun Personality(year: ReplayYear, accent: Color) {
    val personality = year.personality ?: return
    val reveal = YearSlide.PERSONALITY.revealAtMs
    val (title, detail) = when (personality) {
        ListeningPersonality.NIGHT_OWL -> R.string.replay_year_night_owl to R.string.replay_year_night_owl_detail
        ListeningPersonality.EARLY_BIRD -> R.string.replay_year_early_bird to R.string.replay_year_early_bird_detail
        ListeningPersonality.GOLDEN_HOUR -> R.string.replay_year_golden_hour to R.string.replay_year_golden_hour_detail
        ListeningPersonality.DAYTIME -> R.string.replay_year_daytime to R.string.replay_year_daytime_detail
        ListeningPersonality.ALL_DAY -> R.string.replay_year_all_day to R.string.replay_year_all_day_detail
    }
    Stage {
        Kicker(stringResource(R.string.replay_year_personality_start), 200)
        Spacer(Modifier.height(14.dp))
        Words(stringResource(title), reveal, display(50.sp), color = accent, stagger = 110)
        Spacer(Modifier.height(18.dp))
        Detail(stringResource(detail), reveal + 800)
    }
}

/** The year's genres as a list, the first in the card's colour, each line rising in after the one above it. */
@Composable
private fun Genres(year: ReplayYear, accent: Color) {
    val clock = LocalSlideClock.current
    val genres = year.data.summary.genres.take(5)
    val reveal = YearSlide.GENRES.revealAtMs
    Stage {
        Big(stringResource(R.string.replay_year_genres_start), 200, 32.sp)
        Spacer(Modifier.height(26.dp))
        genres.forEachIndexed { index, genre ->
            val start = reveal + index * 180L
            Column(Modifier.fillMaxWidth().appear(clock, start, fromY = 20.dp, haptic = Haptic.Tick)) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 10.dp)) {
                    Text(
                        "${index + 1}",
                        style = display(20.sp).copy(textAlign = TextAlign.Start),
                        color = if (index == 0) accent else Color.White.copy(alpha = 0.6f),
                        modifier = Modifier.width(34.dp),
                    )
                    BasicText(
                        genre.title.replaceFirstChar { it.titlecase() },
                        style = display(if (index == 0) 32.sp else 27.sp).copy(
                            textAlign = TextAlign.Start,
                            color = if (index == 0) accent else Color.White,
                        ),
                        maxLines = 1,
                        softWrap = false,
                        autoSize = TextAutoSize.StepBased(minFontSize = 14.sp, maxFontSize = if (index == 0) 32.sp else 27.sp, stepSize = 1.sp),
                    )
                }
                if (index < genres.lastIndex) {
                    Box(Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.14f)))
                }
            }
        }
    }
}


@Composable
private fun SongTease(year: ReplayYear, accent: Color) {
    val clock = LocalSlideClock.current
    val summary = year.data.summary
    val reveal = YearSlide.SONG_TEASE.revealAtMs
    Stage {
        Kicker(stringResource(R.string.replay_year_song_tease_start), 150)
        Spacer(Modifier.height(10.dp))
        CountUp(
            target = summary.distinctSongs.toLong(),
            start = reveal,
            duration = 1_500,
            style = display(88.sp),
            color = accent,
            format = ::grouped,
            modifier = Modifier.appear(clock, reveal - 150, fromY = 0.dp, fromScale = 0.92f),
        )
        Text(
            pluralStringResource(R.plurals.replay_year_songs_word, summary.distinctSongs),
            style = display(32.sp),
            modifier = Modifier.appear(clock, reveal + 250),
        )
        Spacer(Modifier.height(30.dp))
        Detail(stringResource(R.string.replay_year_song_tease_detail), reveal + 1_900, Color.White.copy(alpha = 0.86f))
    }
}


/** A top five as a list: the first larger, in the card's colour, each line rising in after the one above it. */
@Composable
private fun Ranking(title: String, rows: List<ReplayRow>, circular: Boolean, accent: Color) {
    val clock = LocalSlideClock.current
    val reveal = 700L
    Stage {
        Big(title, 150, 32.sp)
        Spacer(Modifier.height(24.dp))
        rows.forEachIndexed { index, row ->
            val lead = index == 0
            val art = if (lead) 76.dp else 54.dp
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp)
                    .appear(clock, reveal + index * 160L, fromY = 22.dp, haptic = Haptic.Tick),
            ) {
                Text(
                    "${row.rank}",
                    style = display(if (lead) 26.sp else 20.sp).copy(textAlign = TextAlign.Start),
                    color = if (lead) accent else Color.White.copy(alpha = 0.6f),
                    modifier = Modifier.width(36.dp),
                )
                Cover(
                    url = row.artworkUrl,
                    fallbackText = row.title,
                    size = art,
                    shape = if (circular) CircleShape else RoundedCornerShape(8.dp),
                    px = if (lead) CARD_ART_PX else ROW_ART_PX,
                    elevated = lead,
                )
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        row.title,
                        style = TextStyle(fontSize = if (lead) 22.sp else 18.sp, fontWeight = FontWeight.W800),
                        color = if (lead) accent else Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    row.subtitle?.takeIf { it.isNotBlank() }?.let {
                        Text(
                            it,
                            style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.W500),
                            color = Color.White.copy(alpha = 0.66f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

/** Each month's top song, the year running past as a row of sleeves, each named by its month. */
@Composable
private fun Months(year: ReplayYear, accent: Color) {
    val clock = LocalSlideClock.current
    val tops = year.data.monthTops
    Stage {
        Big(stringResource(R.string.replay_year_months), 150, 32.sp)
        Spacer(Modifier.height(28.dp))
        val card = 150.dp
        val gap = 16.dp
        BoxWithConstraints(Modifier.fillMaxWidth().height(card + 70.dp).clipToBounds()) {
            val travel = ((card + gap) * tops.size - gap - maxWidth).coerceAtLeast(0.dp)
            val passes = (travel / (card + gap)).toInt()
            for (k in 1..passes) {
                val p = inverseOf(::easeInOutCubic, (card + gap).value * k / travel.value)
                clock.beat(RIBBON_START + (RIBBON_MS * p).toLong(), Haptic.Tick)
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(gap),
                modifier = Modifier
                    .wrapContentWidth(Alignment.Start, unbounded = true)
                    .graphicsLayer {
                        val p = if (clock.reduceMotion) 0f else easeInOutCubic(window(clock.elapsed(), RIBBON_START, RIBBON_MS))
                        translationX = -travel.toPx() * p
                    },
            ) {
                tops.forEachIndexed { index, top ->
                    Column(Modifier.width(card).appear(clock, 450L + index * 80L, fromY = 30.dp)) {
                        Text(
                            top.month.month.getDisplayName(DateTextStyle.SHORT, java.util.Locale.getDefault()).uppercase(),
                            style = display(22.sp).copy(textAlign = TextAlign.Start),
                            color = accent,
                        )
                        Spacer(Modifier.height(8.dp))
                        Cover(top.song.song.edited().thumbnailUrl, top.song.song.edited().title, card, RoundedCornerShape(12.dp), CARD_ART_PX, elevated = true)
                        Spacer(Modifier.height(8.dp))
                        Text(
                            top.song.song.edited().title,
                            style = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.W700),
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

/** How widely the year went: songs, artists and albums, counted up one after another. */
@Composable
private fun Discovery(year: ReplayYear, accent: Color) {
    val clock = LocalSlideClock.current
    val summary = year.data.summary
    val reveal = YearSlide.DISCOVERY.revealAtMs
    val stats = listOf(
        summary.distinctSongs to R.plurals.replay_year_songs_word,
        summary.distinctArtists to R.plurals.replay_year_artists_word,
        summary.distinctAlbums to R.plurals.replay_year_albums_word,
    ).filter { it.first > 0 }
    Stage {
        Kicker(stringResource(R.string.replay_year_discovery_start), 150)
        Spacer(Modifier.height(22.dp))
        stats.forEachIndexed { index, (count, word) ->
            val start = reveal + index * 650L
            CountUp(
                target = count.toLong(),
                start = start,
                duration = 1_300,
                style = display(66.sp),
                color = if (index == 0) accent else Color.White,
                format = ::grouped,
                modifier = Modifier.appear(clock, start - 100, fromY = 18.dp),
            )
            Text(
                pluralStringResource(word, count),
                style = display(24.sp),
                color = Color.White.copy(alpha = 0.86f),
                modifier = Modifier.appear(clock, start + 150),
            )
            if (index < stats.lastIndex) Spacer(Modifier.height(20.dp))
        }
    }
}

// ── Pieces kept from the first cards ────────────────────────────────────────

/**
 * The year's covers as a tilted wall: three rows drifting in turn left and
 * right, wider than the card so it runs off both edges, and fading out at the
 * top and bottom. The rows sweep in from their own sides at [start] while the
 * whole wall settles back from a little too close.
 *
 * Each row is the same few covers over and over, so it loops without a seam:
 * it moves by less than one run of covers, then starts again where the next
 * run is identical. All the movement is read in layers off the slide's clock,
 * so nothing here recomposes as it drifts.
 */
@Composable
private fun CoverWall(year: ReplayYear, start: Long, modifier: Modifier) {
    val clock = LocalSlideClock.current
    val summary = year.data.summary
    val rows = remember(summary) {
        val art = (summary.songs.mapNotNull { it.song.edited().thumbnailUrl } + summary.albums.mapNotNull { it.artworkUrl })
            .distinct()
            .take(WALL_ROWS * 7)
        if (art.isEmpty()) {
            emptyList()
        } else {
            List(WALL_ROWS) { r ->
                val own = art.filterIndexed { i, _ -> i % WALL_ROWS == r }
                own.ifEmpty { art.drop(r % art.size) + art.take(r % art.size) }
            }
        }
    }
    if (rows.isEmpty()) return
    Box(
        modifier
            // Wider than the card by a margin each side, so the tilt never shows a
            // corner. Outside the layer below, which would otherwise clip it back
            // to the column's own width.
            .layout { measurable, constraints ->
                val bleed = WALL_BLEED.roundToPx()
                val width = constraints.maxWidth + bleed * 2
                val placeable = measurable.measure(constraints.copy(minWidth = width, maxWidth = width))
                layout(constraints.maxWidth, placeable.height) { placeable.place(-bleed, 0) }
            }
            // Faded out top and bottom: drawn offscreen, then cut by a gradient.
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithContent {
                drawContent()
                drawRect(
                    Brush.verticalGradient(
                        0f to Color.Transparent,
                        0.2f to Color.Black,
                        0.8f to Color.Black,
                        1f to Color.Transparent,
                    ),
                    blendMode = BlendMode.DstIn,
                )
            },
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(WALL_GAP, Alignment.CenterVertically),
            modifier = Modifier
                .matchParentSize()
                .graphicsLayer {
                    rotationZ = -9f
                    if (clock.reduceMotion) {
                        alpha = 0.6f
                        return@graphicsLayer
                    }
                    val p = easeOutCubic(window(clock.elapsed(), start, 1_500))
                    val s = 1.18f - 0.18f * p
                    scaleX = s
                    scaleY = s
                    alpha = 0.6f * easeOutCubic((p * 1.8f).coerceAtMost(1f))
                },
        ) {
            rows.forEachIndexed { r, covers ->
                // Most of the sweep is done a third of the way in, on its ease-out.
                clock.beat(start + r * 120L + 360L, Haptic.Tick)
                val leftward = r % 2 == 0
                // Enough copies to cover the card twice over plus one run to loop through.
                val shown = remember(covers) { List(covers.size + 10) { covers[it % covers.size] } }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(WALL_GAP),
                    modifier = Modifier
                        .wrapContentWidth(Alignment.Start, unbounded = true)
                        .graphicsLayer {
                            val step = (WALL_COVER + WALL_GAP).toPx()
                            val run = covers.size * step
                            val t = clock.elapsed()
                            val drift = if (clock.reduceMotion) 0f else (t * WALL_SPEED_DP * density / 1000f) % run
                            // Rows enter from their own side, then keep drifting the same way.
                            val sweep = if (clock.reduceMotion) {
                                0f
                            } else {
                                (1f - easeOutCubic(window(t, start + r * 120L, 1_100))) * 340.dp.toPx()
                            }
                            translationX = if (leftward) sweep - drift - step else drift - run - sweep
                        },
                ) {
                    shown.forEach { url ->
                        Cover(
                            url = url,
                            fallbackText = "",
                            size = WALL_COVER,
                            shape = RoundedCornerShape(10.dp),
                            px = CARD_ART_PX,
                        )
                    }
                }
            }
        }
    }
}


private val WALL_COVER = 96.dp
private val WALL_GAP = 10.dp
private val WALL_BLEED = 90.dp
private const val WALL_ROWS = 3
private const val WALL_SPEED_DP = 16f

/**
 * The whole year as twelve rows of days, each lit by how much was played on
 * it, drawing in a month at a time; then the busiest day flares.
 */
@Composable
private fun YearGrid(year: ReplayYear, busiest: String, accent: Color, reveal: Long, modifier: Modifier) {
    val clock = LocalSlideClock.current
    val cells = remember(year) {
        val max = year.data.dayMs.values.maxOrNull()?.coerceAtLeast(1L) ?: 1L
        Array(12) { m ->
            val month = java.time.YearMonth.of(year.year, m + 1)
            FloatArray(31) { d ->
                if (d >= month.lengthOfMonth()) -1f
                else (year.data.dayMs["%04d-%02d-%02d".format(java.util.Locale.ROOT, year.year, m + 1, d + 1)] ?: 0L)
                    .toFloat() / max
            }
        }
    }
    val target = remember(busiest) {
        runCatching { LocalDate.parse(busiest) }.getOrNull()?.let { it.monthValue - 1 to it.dayOfMonth - 1 }
    }
    val monthLabels = remember {
        java.time.Month.entries.map { it.getDisplayName(DateTextStyle.NARROW, java.util.Locale.getDefault()) }
    }
    Row(modifier) {
        Column(Modifier.padding(end = 6.dp), verticalArrangement = Arrangement.SpaceEvenly) {
            monthLabels.forEachIndexed { m, label ->
                Text(
                    label,
                    style = TextStyle(fontSize = 10.sp, fontWeight = FontWeight.W700),
                    color = Color.White.copy(alpha = 0.6f),
                    modifier = Modifier.weight(1f).enter(clock, 200L + m * 70L, fromY = 0.dp, fromX = (-12).dp),
                )
            }
        }
        Spacer(
            Modifier
                .weight(1f)
                .fillMaxSize()
                .drawBehind {
                    val t = clock.elapsed()
                    val rowH = size.height / 12f
                    val cell = minOf(size.width / 31f, rowH)
                    val gap = cell * 0.18f
                    val box = cell - gap
                    for (m in 0 until 12) {
                        val rowIn = easeOutCubic(window(t, 200L + m * 70L, 420))
                        if (rowIn <= 0f) continue
                        val y = m * rowH + (rowH - box) / 2f
                        for (d in 0 until 31) {
                            val v = cells[m][d]
                            if (v < 0f) continue
                            val x = d * cell
                            val lit = if (v > 0f) 0.25f + 0.75f * v else 0.08f
                            drawRoundRect(
                                color = (if (v > 0f) accent else Color.White).copy(alpha = lit * rowIn),
                                topLeft = Offset(x, y),
                                size = Size(box, box),
                                cornerRadius = CornerRadius(box * 0.28f),
                            )
                        }
                    }
                    target?.let { (m, d) ->
                        val p = window(t, reveal, 900)
                        if (p <= 0f) return@let
                        val cx = d * cell + box / 2f
                        val cy = m * rowH + rowH / 2f
                        drawRoundRect(
                            color = Color.White,
                            topLeft = Offset(cx - box / 2f, cy - box / 2f),
                            size = Size(box, box),
                            cornerRadius = CornerRadius(box * 0.28f),
                        )
                        val ring = if (clock.reduceMotion) 0f else easeOutCubic(p)
                        if (ring in 0.01f..0.99f) {
                            drawCircle(
                                color = Color.White.copy(alpha = 1f - ring),
                                radius = box * (1f + ring * 6f),
                                center = Offset(cx, cy),
                                style = Stroke(width = 2.dp.toPx()),
                            )
                        }
                    }
                },
        )
    }
}

@Composable
private fun ColumnScope.Summary(year: ReplayYear, accent: Color) {
    val clock = LocalSlideClock.current
    val summary = year.data.summary
    val artist = summary.artists.firstOrNull()
    val albums = summary.albums.take(5)
    val compact = albums.isNotEmpty()
    Row(verticalAlignment = Alignment.CenterVertically) {
        Cover(
            url = artist?.artworkUrl ?: summary.songs.firstOrNull()?.song?.thumbnailUrl,
            fallbackText = artist?.title.orEmpty(),
            size = if (compact) 80.dp else 112.dp,
            shape = if (artist != null) CircleShape else RoundedCornerShape(8.dp),
            px = CARD_ART_PX,
            elevated = true,
            modifier = Modifier.appear(clock, 200, fromY = 0.dp, fromScale = 0.9f),
        )
        Spacer(Modifier.width(16.dp))
        Text(
            stringResource(R.string.replay_year_summary_title, year.year.toString()),
            style = huge(if (compact) 38.sp else 44.sp).copy(letterSpacing = (-1.5).sp),
            modifier = Modifier.enter(clock, 450),
        )
    }
    Spacer(Modifier.height(if (compact) 16.dp else 26.dp))
    Row(Modifier.fillMaxWidth()) {
        SummaryColumn(
            stringResource(R.string.replay_year_summary_artists),
            summary.artists.take(5).map { it.title },
            start = 700,
            accent = accent,
            modifier = Modifier.weight(1f),
            compact = compact,
        )
        Spacer(Modifier.width(14.dp))
        SummaryColumn(
            stringResource(R.string.replay_year_summary_songs),
            summary.songs.take(5).map { it.song.edited().title },
            start = 950,
            accent = accent,
            modifier = Modifier.weight(1f),
            compact = compact,
        )
    }
    if (compact) {
        Spacer(Modifier.height(12.dp))
        SummaryColumn(
            stringResource(R.string.top_albums),
            albums.map { it.title },
            start = 1_200,
            accent = accent,
            modifier = Modifier.fillMaxWidth(),
            compact = true,
        )
    }
    Spacer(Modifier.weight(1f))
    Row(Modifier.fillMaxWidth()) {
        SummaryStat(stringResource(R.string.replay_year_summary_minutes), grouped(summary.minutes), 1_900, Modifier.weight(1f))
        summary.genres.firstOrNull()?.let {
            Spacer(Modifier.width(14.dp))
            SummaryStat(stringResource(R.string.top_genre), it.title.replaceFirstChar { c -> c.titlecase() }, 2_100, Modifier.weight(1f))
        }
    }
}

@Composable
private fun SummaryColumn(title: String, names: List<String>, start: Long, accent: Color, modifier: Modifier, compact: Boolean) {
    val clock = LocalSlideClock.current
    val rowSize = if (compact) 15.sp else 17.sp
    Column(modifier) {
        Text(
            title,
            style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.W700),
            color = Color.White.copy(alpha = 0.7f),
            modifier = Modifier.enter(clock, start),
        )
        Spacer(Modifier.height(if (compact) 4.dp else 6.dp))
        names.forEachIndexed { index, name ->
            Row(Modifier.padding(vertical = if (compact) 1.dp else 3.dp).enter(clock, start + 120L + index * 110L, fromY = 18.dp)) {
                Text(
                    "${index + 1}",
                    style = TextStyle(fontSize = rowSize, fontWeight = FontWeight.W900),
                    color = accent,
                    modifier = Modifier.width(20.dp),
                )
                Text(
                    name,
                    style = TextStyle(fontSize = rowSize, fontWeight = FontWeight.W700),
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun SummaryStat(label: String, value: String, start: Long, modifier: Modifier) {
    val clock = LocalSlideClock.current
    Column(modifier.enter(clock, start, fromScale = 0.7f)) {
        Text(label, style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.W700), color = Color.White.copy(alpha = 0.7f))
        Text(value, style = huge(30.sp).copy(letterSpacing = (-0.8).sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

// ── Colour ──────────────────────────────────────────────────────────────────

/**
 * The card's highlight: the most colourful of its four mesh colours, lifted
 * until it reads against the darkened backdrop. Sampled from the card's own
 * palette so every card's accent belongs to its backdrop.
 */
internal fun accentOf(palette: MeshPalette): Color {
    val hsl = FloatArray(3)
    val best = palette.colors.maxByOrNull { color ->
        ColorUtils.colorToHSL(color.toArgb(), hsl)
        hsl[1] * (1f - kotlin.math.abs(hsl[2] - 0.5f))
    } ?: return Color.White
    ColorUtils.colorToHSL(best.toArgb(), hsl)
    hsl[1] = hsl[1].coerceAtLeast(0.55f)
    hsl[2] = 0.72f
    return Color(ColorUtils.HSLToColor(hsl))
}

private fun confettiOf(palette: MeshPalette): List<Color> {
    val hsl = FloatArray(3)
    return palette.colors.map { color ->
        ColorUtils.colorToHSL(color.toArgb(), hsl)
        hsl[1] = hsl[1].coerceAtLeast(0.6f)
        hsl[2] = 0.68f
        Color(ColorUtils.HSLToColor(hsl))
    } + Color.White
}

// ── Timings shared by an animation and its haptics ──────────────────────────

private const val BAR_START = 150L
private const val BAR_STAGGER = 45L
private const val BAR_GROW = 520L
private const val TYPE_DELAY = 250L
private const val TYPE_MS = 38L
private const val TYPED_FELT = 40
private const val RIBBON_START = 1_500L
private const val RIBBON_MS = 9_000L

/** Where a rising [curve] over 0..1 reaches [y], by halving. */
private fun inverseOf(curve: (Float) -> Float, y: Float): Float {
    var lo = 0f
    var hi = 1f
    repeat(24) {
        val mid = (lo + hi) / 2f
        if (curve(mid) < y) lo = mid else hi = mid
    }
    return (lo + hi) / 2f
}
