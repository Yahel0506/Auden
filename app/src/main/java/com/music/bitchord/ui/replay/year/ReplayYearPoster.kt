package com.music.bitchord.ui.replay.year

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import com.music.bitchord.R
import com.music.bitchord.data.model.CARD_ART_PX
import com.music.bitchord.data.model.HEADER_ART_PX
import com.music.bitchord.ui.replay.ReplayPoster
import com.music.bitchord.ui.replay.ReplayRow
import com.music.bitchord.ui.replay.albumRows
import com.music.bitchord.ui.replay.artistRows
import com.music.bitchord.ui.replay.formatHour
import com.music.bitchord.ui.replay.grouped
import com.music.bitchord.ui.replay.replayCount
import com.music.bitchord.ui.replay.songRows
import com.music.bitchord.ui.share.INK_SOFT
import com.music.bitchord.ui.share.SHARE_BOTTOM
import com.music.bitchord.ui.share.SHARE_CENTER
import com.music.bitchord.ui.share.SHARE_CONTENT_W
import com.music.bitchord.ui.share.SHARE_H
import com.music.bitchord.ui.share.SHARE_MARGIN
import com.music.bitchord.ui.share.SHARE_RIGHT
import com.music.bitchord.ui.share.SHARE_TOP
import com.music.bitchord.ui.share.SHARE_W
import com.music.bitchord.ui.share.ShareType
import com.music.bitchord.ui.share.fitted
import com.music.bitchord.ui.share.line
import com.music.bitchord.ui.share.loadBitmap
import com.music.bitchord.ui.share.signature
import com.music.bitchord.ui.share.sleeve
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import dev.auden.metadata.edited

/**
 * One card of the year story as a picture to send: over [backdrop], the card's
 * own liquid from the story, laid out as the rest of the app's pictures are.
 */
internal suspend fun renderYearPoster(
    context: Context,
    year: ReplayYear,
    slide: YearSlide,
    holder: String,
    backdrop: Bitmap?,
): Bitmap = coroutineScope {
    val pictures = yearPictures(year, slide)
    // A picture on its own is drawn nearly as wide as the card; the rest are thumbnails.
    val px = if (pictures.size == 1) HEADER_ART_PX else CARD_ART_PX
    val covers = pictures
        .associateWith { url -> async(Dispatchers.IO) { loadBitmap(context, url, px) } }
        .mapValues { it.value.await() }
    withContext(Dispatchers.Default) { drawYearPoster(context, year, slide, holder, backdrop, covers) }
}

/** The pictures [slide] is drawn with, and no others: a year has many. */
private fun yearPictures(year: ReplayYear, slide: YearSlide): List<String> {
    val summary = year.data.summary
    return when (slide) {
        YearSlide.OPENER, YearSlide.MINUTES ->
            summary.songs.map { it.song.edited().thumbnailUrl }.filterNotNull().distinct().take(3)
        YearSlide.BUSIEST_SONG -> listOf(year.data.busiestDaySong?.thumbnailUrl)
        YearSlide.TOP_ARTISTS -> summary.artistRows(ROWS).map { it.artworkUrl }
        YearSlide.TOP_SONGS -> summary.songRows(ROWS).map { it.artworkUrl }
        YearSlide.ALBUMS -> summary.albumRows(ROWS).map { it.artworkUrl }
        YearSlide.MONTHS -> year.data.monthTops.map { it.song.song.edited().thumbnailUrl }
        YearSlide.SUMMARY -> listOf(
            summary.songRows(1).firstOrNull()?.artworkUrl,
            summary.artistRows(1).firstOrNull()?.artworkUrl,
        )
        else -> listOf(placeOf(year, slide)?.row?.artworkUrl)
    }.filterNotNull().distinct()
}

/** A place in one of the countdowns: which chart, and who holds it. */
private class Place(val title: Int, val row: ReplayRow, val circular: Boolean)

private fun placeOf(year: ReplayYear, slide: YearSlide): Place? {
    val summary = year.data.summary
    fun song(at: Int) = summary.songRows(3).getOrNull(at)?.let { Place(R.string.replay_year_summary_songs, it, false) }
    fun artist(at: Int) = summary.artistRows(3).getOrNull(at)?.let { Place(R.string.replay_year_top_artists, it, true) }
    fun album(at: Int) = summary.albumRows(3).getOrNull(at)?.let { Place(R.string.replay_year_albums, it, false) }
    return when (slide) {
        YearSlide.SONG_REVEAL -> song(0)
        YearSlide.SONG_SECOND -> song(1)
        YearSlide.SONG_THIRD -> song(2)
        YearSlide.ARTIST_REVEAL -> artist(0)
        YearSlide.ARTIST_SECOND -> artist(1)
        YearSlide.ARTIST_THIRD -> artist(2)
        YearSlide.ALBUM_REVEAL -> album(0)
        YearSlide.ALBUM_SECOND -> album(1)
        YearSlide.ALBUM_THIRD -> album(2)
        else -> null
    }
}

internal fun drawYearPoster(
    context: Context,
    year: ReplayYear,
    slide: YearSlide,
    holder: String,
    backdrop: Bitmap?,
    covers: Map<String, Bitmap?>,
): Bitmap {
    val bitmap = Bitmap.createBitmap(SHARE_W, SHARE_H, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    canvas.drawColor(BASE)
    backdrop?.let {
        // Filmed in the phone's shape, which is longer than the picture's.
        val scale = maxOf(SHARE_W.toFloat() / it.width, SHARE_H.toFloat() / it.height)
        val w = it.width * scale
        val h = it.height * scale
        val at = RectF((SHARE_W - w) / 2f, (SHARE_H - h) / 2f, (SHARE_W + w) / 2f, (SHARE_H + h) / 2f)
        canvas.drawBitmap(it, null, at, Paint(Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG))
        // Just off full brightness, so that the white of its lights is not the white of the type.
        canvas.drawColor(0x2E000000)
    }
    val poster = YearPoster(context, canvas, ShareType(context, shaded = true), year, holder, covers)
    poster.draw(slide)
    canvas.signature(context, poster.type, SHARE_CENTER)
    return bitmap
}

private class YearPoster(
    context: Context,
    canvas: Canvas,
    type: ShareType,
    val year: ReplayYear,
    holder: String,
    covers: Map<String, Bitmap?>,
) : ReplayPoster(context, canvas, type, year.data.summary, holder, covers) {
    private val locale = Locale.getDefault()
    override val product get() = R.string.auden_rewind

    private fun plural(id: Int, count: Long): String =
        context.resources.getQuantityString(id, count.coerceIn(0L, Int.MAX_VALUE.toLong()).toInt())

    fun draw(slide: YearSlide) {
        val summary = year.data.summary
        when (slide) {
            YearSlide.OPENER -> opener()
            YearSlide.MINUTES_TEASE -> tease(R.string.replay_year_minutes_tease_title, R.string.replay_year_minutes_tease_detail)
            YearSlide.MINUTES -> yearMinutes()
            YearSlide.BUSIEST_DAY -> busiestDay()
            YearSlide.BUSIEST_SONG -> busiestSong()
            YearSlide.CLOCK -> clock()
            YearSlide.PERSONALITY -> personality()
            YearSlide.GENRES -> genres(R.string.replay_year_genres_start)
            YearSlide.ARTIST_TEASE -> tease(R.string.replay_year_artist_start, R.string.replay_year_artist_tease_detail)
            YearSlide.ALBUM_TEASE -> tease(R.string.replay_year_albums, R.string.replay_year_artist_tease_detail)
            YearSlide.SONG_TEASE -> songTease()
            YearSlide.TOP_ARTISTS -> ranking(R.string.replay_year_top_artists, summary.artistRows(ROWS), circular = true)
            YearSlide.TOP_SONGS -> ranking(R.string.replay_year_summary_songs, summary.songRows(ROWS), circular = false)
            YearSlide.ALBUMS -> ranking(R.string.replay_year_albums, summary.albumRows(ROWS), circular = false)
            YearSlide.MONTHS -> months()
            YearSlide.DISCOVERY -> discovery()
            YearSlide.SUMMARY -> everything()
            else -> placeOf(year, slide)?.let(::place)
        }
    }

    // ── Words ───────────────────────────────────────────────────────────────

    /** Lines in the middle of the card, each [Said.lead] under the one before. */
    private class Said(val text: String, val paint: Paint, val lead: Float)

    private fun say(lines: List<Said>, top: Float = SHARE_TOP, bottom: Float = SHARE_BOTTOM) {
        val first = lines.firstOrNull() ?: return
        val rise = first.paint.textSize * CAP
        val used = rise + lines.drop(1).sumOf { it.lead.toDouble() }.toFloat()
        var y = top + (bottom - top - used) / 2f + rise
        lines.forEachIndexed { index, said ->
            if (index > 0) y += said.lead
            canvas.line(said.text, said.paint, SHARE_CENTER, y, SHARE_CONTENT_W, Paint.Align.CENTER)
        }
    }

    /** [text] over as many lines as it needs, the first of them [lead] under what comes before. */
    private fun MutableList<Said>.lines(text: String, paint: Paint, lead: Float, most: Int = 4) {
        // One long word is brought down to the card's width; the rest is wrapped.
        text.split(' ').maxByOrNull { paint.measureText(it) }?.let { fitted(it, paint, SHARE_CONTENT_W) }
        balanced(text, paint, SHARE_CONTENT_W).take(most).forEachIndexed { index, line ->
            add(Said(line, paint, if (index == 0) lead else paint.textSize * 1.14f))
        }
    }

    private fun MutableList<Said>.figure(text: String, size: Float, lead: Float) {
        add(Said(text, fitted(text, type.display(size), SHARE_CONTENT_W), lead))
    }

    private fun tease(title: Int, detail: Int) {
        header(string(product))
        say(
            buildList {
                lines(string(title), type.display(124f), 0f)
                lines(string(detail), type.text(48f), 104f)
            },
        )
    }

    // ── Cards ───────────────────────────────────────────────────────────────

    private fun opener() {
        header(string(product))
        fan(FAN_TOP)
        say(
            buildList {
                add(Said(string(R.string.replay_year_opener_start), type.title(60f), 0f))
                figure(year.year.toString(), 340f, 278f)
                add(Said(string(R.string.replay_year_opener_end), type.title(60f), 100f))
            },
            top = UNDER_FAN,
        )
    }

    private fun yearMinutes() {
        header(string(product))
        fan(FAN_TOP)
        val minutes = year.data.summary.minutes
        val days = minutes / 1_440.0
        val amount = if (days >= 1) {
            context.getString(R.string.replay_year_minutes_days_value, String.format(locale, "%.1f", days))
        } else {
            context.getString(R.string.replay_year_minutes_hours_value, grouped(year.data.summary.hours))
        }
        val told = "${string(R.string.replay_year_minutes_days_start)} $amount ${string(R.string.replay_year_minutes_days_end)}"
        say(
            buildList {
                add(Said(string(R.string.replay_year_minutes_start), type.text(46f), 0f))
                figure(grouped(minutes), 272f, 238f)
                add(Said(plural(R.plurals.replay_year_minutes_word, minutes), type.title(60f), 96f))
                lines(told, type.text(46f), 116f, most = 2)
            },
            top = UNDER_FAN,
        )
    }

    private fun busiestDay() {
        header(string(product))
        val summary = year.data.summary
        val date = summary.busiestDay?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: return
        fun capital(text: String) = text.replaceFirstChar { it.titlecase(locale) }
        val minutes = summary.busiestDayMs / 60_000
        say(
            buildList {
                lines(string(R.string.replay_year_busiest_start), type.text(48f), 0f)
                add(Said(capital(date.dayOfWeek.getDisplayName(TextStyle.FULL, locale)), type.title(68f), 118f))
                figure(date.dayOfMonth.toString(), 540f, 436f)
                figure(capital(DateTimeFormatter.ofPattern("LLLL", locale).format(date)), 116f, 158f)
                add(
                    Said(
                        "${grouped(minutes)} ${plural(R.plurals.replay_year_minutes_word, minutes)}",
                        type.title(54f), 168f,
                    ),
                )
            },
        )
    }

    private fun busiestSong() {
        val song = year.data.busiestDaySong ?: return
        header(string(product))
        picture(song.edited().thumbnailUrl?.let(covers::get), circular = false, over = string(R.string.replay_year_busiest_song_start)) {
            lines(song.edited().title, type.display(84f), 0f, most = 2)
            lines(song.edited().artist, type.text(46f), 72f, most = 1)
        }
    }

    private fun clock() {
        header(string(product))
        val peak = year.data.summary.peakHour ?: return
        val chart = 560f
        say(
            buildList {
                lines(string(R.string.replay_year_clock_start), type.text(48f), 0f)
                figure(formatHour(context, peak), 230f, 232f)
            },
            top = SHARE_TOP + 90f, bottom = SHARE_BOTTOM - chart - 180f,
        )
        val bottom = SHARE_BOTTOM - 110f
        day(RectF(SHARE_MARGIN, bottom - chart, SHARE_RIGHT, bottom))
    }

    private fun personality() {
        header(string(product))
        val (title, detail) = when (year.personality ?: return) {
            ListeningPersonality.NIGHT_OWL -> R.string.replay_year_night_owl to R.string.replay_year_night_owl_detail
            ListeningPersonality.EARLY_BIRD -> R.string.replay_year_early_bird to R.string.replay_year_early_bird_detail
            ListeningPersonality.GOLDEN_HOUR -> R.string.replay_year_golden_hour to R.string.replay_year_golden_hour_detail
            ListeningPersonality.DAYTIME -> R.string.replay_year_daytime to R.string.replay_year_daytime_detail
            ListeningPersonality.ALL_DAY -> R.string.replay_year_all_day to R.string.replay_year_all_day_detail
        }
        say(
            buildList {
                add(Said(string(R.string.replay_year_personality_start), type.text(48f), 0f))
                lines(string(title), type.display(176f), 208f)
                lines(string(detail), type.text(48f), 112f)
            },
        )
    }

    private fun songTease() {
        header(string(product))
        val songs = year.data.summary.distinctSongs.toLong()
        say(
            buildList {
                add(Said(string(R.string.replay_year_song_tease_start), type.text(48f), 0f))
                figure(grouped(songs), 320f, 284f)
                add(Said(plural(R.plurals.replay_year_songs_word, songs), type.title(64f), 104f))
                lines(string(R.string.replay_year_song_tease_detail), type.text(48f), 150f)
            },
        )
    }

    private fun discovery() {
        header(string(product))
        val summary = year.data.summary
        say(
            buildList {
                add(Said(string(R.string.replay_year_discovery_start), type.text(48f), 0f))
                listOf(
                    summary.distinctSongs to R.plurals.replay_year_songs_word,
                    summary.distinctArtists to R.plurals.replay_year_artists_word,
                    summary.distinctAlbums to R.plurals.replay_year_albums_word,
                ).filter { it.first > 0 }.forEach { (count, word) ->
                    figure(grouped(count.toLong()), 210f, 240f)
                    add(Said(plural(word, count.toLong()), type.text(48f), 74f))
                }
            },
        )
    }

    /** Each month's song, the year over the whole card. */
    private fun months() {
        header(string(R.string.replay_year_months))
        val tops = year.data.monthTops.takeLast(12)
        val columns = if (tops.size <= 4) 2 else 3
        val rows = (tops.size + columns - 1) / columns
        val side = when {
            columns == 2 -> 430f
            rows == 4 -> 252f
            else -> 286f
        }
        val step = side + 104f
        val gap = (SHARE_CONTENT_W - side * columns) / (columns - 1)
        var top = SHARE_TOP + (SHARE_BOTTOM - SHARE_TOP - (step * rows - 24f)) / 2f
        tops.chunked(columns).forEach { row ->
            row.forEachIndexed { column, month ->
                val x = SHARE_MARGIN + column * (side + gap)
                val song = month.song.song
                canvas.sleeve(context, song.edited().thumbnailUrl?.let(covers::get), RectF(x, top, x + side, top + side), side * 0.09f, lift = true)
                val name = month.month.month.getDisplayName(TextStyle.FULL_STANDALONE, locale).replaceFirstChar { it.titlecase(locale) }
                canvas.line(name, type.text(26f, INK_SOFT), x, top + side + 38f, side)
                canvas.line(song.edited().title, type.title(30f), x, top + side + 74f, side)
            }
            top += step
        }
    }

    private fun place(place: Place) {
        val row = place.row
        header(string(place.title))
        val plays = if (place.title == R.string.replay_year_summary_songs) {
            context.replayCount(row.plays, R.plurals.replay_year_played_times)
        } else {
            context.getString(R.string.replay_year_minutes_together, grouped(row.ms / 60_000)) + " · " +
                context.replayCount(row.plays, R.plurals.replay_play_count)
        }
        picture(art(row), place.circular) {
            add(Said(context.getString(R.string.replay_year_rank, row.rank), type.title(52f, INK_SOFT), 0f))
            lines(row.title, type.display(if (row.rank == 1) 104f else 88f), 112f, most = 2)
            row.subtitle?.takeIf { it.isNotBlank() }?.let { lines(it, type.text(46f), 72f, most = 1) }
            lines(plays, type.text(40f), 66f, most = 1)
        }
    }

    /** One picture, large, and what it is under it. */
    private fun picture(cover: Bitmap?, circular: Boolean, over: String? = null, under: MutableList<Said>.() -> Unit) {
        val said = buildList(under)
        val words = said.first().paint.textSize * CAP + said.drop(1).sumOf { it.lead.toDouble() }.toFloat()
        val above = if (over == null) 0f else 92f
        val side = 740f
        var y = SHARE_TOP + (SHARE_BOTTOM - SHARE_TOP - above - side - 96f - words) / 2f
        over?.let { canvas.line(it, type.text(48f), SHARE_CENTER, y + 36f, SHARE_CONTENT_W, Paint.Align.CENTER) }
        y += above
        val left = SHARE_CENTER - side / 2f
        canvas.sleeve(context, cover, RectF(left, y, left + side, y + side), if (circular) side / 2f else 48f, lift = true)
        y += side + 96f
        say(said, top = y, bottom = y + words)
    }
}

private const val ROWS = 5

/** How much of a letter's size stands above its baseline. */
private const val CAP = 0.73f

private const val FAN_TOP = 330f
private const val UNDER_FAN = 990f

/** What the story shows where it has no liquid to show. */
private val BASE = Color.rgb(8, 8, 11)
