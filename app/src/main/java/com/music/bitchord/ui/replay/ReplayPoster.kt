package com.music.bitchord.ui.replay

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import com.music.bitchord.R
import com.music.bitchord.data.stats.ReplaySummary
import com.music.bitchord.ui.share.INK
import com.music.bitchord.ui.share.INK_FAINT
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
import com.music.bitchord.ui.share.drawLiquidBackdrop
import com.music.bitchord.ui.share.fitted
import com.music.bitchord.ui.share.glass
import com.music.bitchord.ui.share.line
import com.music.bitchord.ui.share.loadBitmap
import com.music.bitchord.ui.share.signature
import com.music.bitchord.ui.share.sleeve
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import dev.auden.metadata.edited

/**
 * The Replay as a picture to send: all of it, or the one story card [page].
 *
 * Drawn for the purpose rather than captured from the screen, so it carries no
 * status bar and comes out the same from every phone.
 */
suspend fun renderReplayPoster(
    context: Context,
    summary: ReplaySummary,
    holder: String,
    page: ReplayStoryPage? = null,
): Bitmap = coroutineScope {
    // All in Coil's disk cache already: the page they came from has been on screen.
    val covers = (summary.songRows(ROWS) + summary.artistRows(ROWS) + summary.albumRows(ROWS))
        .mapNotNull { it.artworkUrl }
        .plus(listOfNotNull(page?.let { summary.storyArtwork(it) }))
        .distinct()
        .associateWith { url -> async(Dispatchers.IO) { loadBitmap(context, url) } }
        .mapValues { it.value.await() }
    withContext(Dispatchers.Default) { drawReplayPoster(context, summary, holder, page, covers) }
}

internal fun drawReplayPoster(
    context: Context,
    summary: ReplaySummary,
    holder: String,
    page: ReplayStoryPage?,
    covers: Map<String, Bitmap?>,
): Bitmap {
    val bitmap = Bitmap.createBitmap(SHARE_W, SHARE_H, Bitmap.Config.ARGB_8888)
    val poster = ReplayPoster(context, Canvas(bitmap), ShareType(context), summary, holder, covers)
    val lit = page?.let { summary.storyArtwork(it) }?.let(covers::get)
        ?: summary.songs.firstNotNullOfOrNull { covers[it.song.edited().thumbnailUrl] }
    drawLiquidBackdrop(poster.canvas, lit)
    when (page) {
        ReplayStoryPage.INTRO -> poster.intro()
        ReplayStoryPage.MINUTES -> poster.minutes()
        ReplayStoryPage.SONGS -> poster.ranking(R.string.top_songs, summary.songRows(ROWS), circular = false)
        ReplayStoryPage.ARTISTS -> poster.ranking(R.string.top_artists, summary.artistRows(ROWS), circular = true)
        ReplayStoryPage.ALBUMS -> poster.ranking(R.string.top_albums, summary.albumRows(ROWS), circular = false)
        ReplayStoryPage.GENRES -> poster.genres()
        ReplayStoryPage.HABITS -> poster.habits()
        ReplayStoryPage.SUMMARY, null -> poster.everything()
    }
    poster.canvas.signature(context, poster.type, SHARE_W / 2f)
    return bitmap
}

/** The Replay cards' pieces, and the cards themselves; the year's are built from the same ones. */
internal open class ReplayPoster(
    val context: Context,
    val canvas: Canvas,
    val type: ShareType,
    val summary: ReplaySummary,
    val holder: String,
    val covers: Map<String, Bitmap?>,
) {
    protected fun string(id: Int) = context.getString(id)

    protected fun art(row: ReplayRow) = row.artworkUrl?.let(covers::get)

    /** What these pictures belong to; the year's are drawn by the same hand under another name. */
    protected open val product: Int get() = R.string.auden_stats

    /** What the picture is of, and of when; whose it is, on the other side. */
    protected fun header(title: String) {
        val product = string(product)
        val period = summary.localizedLabel(context)
        // Under the name of the thing itself only the period; under any other title, which thing it belongs to.
        val under = if (title == product) period else "$product · $period"
        val name = type.text(38f, INK_SOFT)
        val nameW = if (holder.isBlank()) 0f else name.measureText(holder).coerceAtMost(SHARE_CONTENT_W * 0.36f)
        if (nameW > 0f) canvas.line(holder, name, SHARE_RIGHT, HEADER, nameW + 1f, Paint.Align.RIGHT)
        val room = SHARE_CONTENT_W - if (nameW > 0f) nameW + 40f else 0f
        canvas.line(title, fitted(title, type.display(64f), room, 46f), SHARE_MARGIN, HEADER, room)
        canvas.line(under, type.text(38f, INK_SOFT), SHARE_MARGIN, HEADER + 58f, SHARE_CONTENT_W)
    }

    // ── The whole of it ─────────────────────────────────────────────────────

    fun everything() {
        header(string(product))
        val minutes = formatMinutes(summary.totalMs)
        canvas.line(minutes, fitted(minutes, type.display(212f), SHARE_CONTENT_W), SHARE_MARGIN - 8f, 480f, SHARE_CONTENT_W + 16f)
        canvas.line(string(R.string.minutes_listened), type.title(46f), SHARE_MARGIN, 570f, SHARE_CONTENT_W)

        val charts = listOfNotNull(
            Triple(R.string.top_songs, summary.songRows(ROWS), false).takeIf { summary.songs.isNotEmpty() },
            Triple(R.string.top_artists, summary.artistRows(ROWS), true).takeIf { summary.artists.isNotEmpty() },
        )
        val top = 650f
        charts.forEachIndexed { index, (label, chart, circular) ->
            chart(string(label), chart, SHARE_MARGIN + index * (HALF_W + GAP), top, circular)
        }

        val y = top + HALF_W + 84f + (charts.maxOfOrNull { it.second.size } ?: 0) * 60f + 92f
        listOfNotNull(
            summary.albumRows(1).firstOrNull()?.let { R.string.top_album to it },
            summary.genreRows(1).firstOrNull()?.let { R.string.top_genre to it },
        ).forEachIndexed { index, (label, row) ->
            val x = SHARE_MARGIN + index * (HALF_W + GAP)
            canvas.line(string(label), type.text(30f, INK_SOFT), x, y, HALF_W)
            canvas.line(row.title, type.title(42f), x, y + 54f, HALF_W)
        }
    }

    /** A chart as a column: the winner's picture, and the five names under it. */
    private fun chart(label: String, rows: List<ReplayRow>, x: Float, top: Float, circular: Boolean) {
        canvas.sleeve(
            context, art(rows.first()), RectF(x, top, x + HALF_W, top + HALF_W),
            if (circular) HALF_W / 2f else 40f, lift = true,
        )
        var y = top + HALF_W + 72f
        canvas.line(label, type.text(30f, INK_SOFT), x, y, HALF_W)
        rows.forEach { row ->
            y += 60f
            canvas.line(row.rank.toString(), type.title(36f, INK_FAINT), x, y, 40f)
            canvas.line(row.title, type.title(36f), x + 42f, y, HALF_W - 42f)
        }
    }

    // ── One card of it ──────────────────────────────────────────────────────

    /** The first of a chart, given the picture; the rest under it. */
    fun ranking(title: Int, rows: List<ReplayRow>, circular: Boolean) {
        header(string(title))
        val lead = rows.firstOrNull() ?: return
        val rest = rows.drop(1)
        val hero = if (rest.size > 2) 560f else 720f
        val listH = if (rest.isEmpty()) 0f else rest.size * ROW
        val under = if (lead.subtitle == null) 172f else 232f
        val used = hero + under + if (rest.isEmpty()) 0f else 56f + listH
        var y = SHARE_TOP + (SHARE_BOTTOM - SHARE_TOP - used) / 2f

        val left = (SHARE_W - hero) / 2f
        val radius = if (circular) hero / 2f else 44f
        canvas.sleeve(context, art(lead), RectF(left, y, left + hero, y + hero), radius, lift = true)
        y += hero + 106f
        val name = fitted(lead.title, type.display(76f), SHARE_CONTENT_W, 56f)
        canvas.line(lead.title, name, SHARE_CENTER, y, SHARE_CONTENT_W, Paint.Align.CENTER)
        lead.subtitle?.let {
            y += 60f
            canvas.line(it, type.text(44f), SHARE_CENTER, y, SHARE_CONTENT_W, Paint.Align.CENTER)
        }
        y += 60f
        val told = "${formatListening(context, lead.ms)} · ${context.replayCount(lead.plays, R.plurals.replay_play_count)}"
        canvas.line(told, type.text(36f, INK_FAINT), SHARE_CENTER, y, SHARE_CONTENT_W, Paint.Align.CENTER)
        if (rest.isEmpty()) return

        y += 56f
        rest.forEach { row ->
            row(row, y, circular)
            y += ROW
        }
    }

    private fun row(row: ReplayRow, top: Float, circular: Boolean) {
        val middle = top + ROW / 2f
        canvas.line(row.rank.toString(), type.title(38f, INK_FAINT), SHARE_MARGIN, middle + 13f, 40f)
        val size = 88f
        val artX = SHARE_MARGIN + 52f
        val box = RectF(artX, middle - size / 2f, artX + size, middle + size / 2f)
        canvas.sleeve(context, art(row), box, if (circular) size / 2f else 16f)
        val time = formatListening(context, row.ms)
        val stat = type.text(32f, INK_SOFT)
        val x = artX + size + 26f
        val room = SHARE_RIGHT - stat.measureText(time) - 28f - x
        canvas.line(time, stat, SHARE_RIGHT, middle + 12f, SHARE_CONTENT_W, Paint.Align.RIGHT)
        val subtitle = row.subtitle
        if (subtitle == null) {
            canvas.line(row.title, type.title(40f), x, middle + 14f, room)
        } else {
            canvas.line(row.title, type.title(38f), x, middle - 6f, room)
            canvas.line(subtitle, type.text(31f, INK_SOFT), x, middle + 36f, room)
        }
    }

    fun intro() {
        header(string(product))
        fan(380f)
        val said = summary.storyHeadline(context, ReplayStoryPage.INTRO).joinToString("") { it.text }
            .replace(Regex("\\s+"), " ").trim()
        val paint = type.display(108f)
        val lines = balanced(said, paint, SHARE_CONTENT_W)
        var y = 1240f
        lines.take(3).forEach {
            canvas.line(it, paint, SHARE_CENTER, y, SHARE_CONTENT_W, Paint.Align.CENTER)
            y += 122f
        }
        counts(y - 20f)
    }

    fun minutes() {
        header(string(product))
        fan(380f)
        val minutes = formatMinutes(summary.totalMs)
        val figure = fitted(minutes, type.display(272f), SHARE_CONTENT_W)
        canvas.line(minutes, figure, SHARE_CENTER, 1300f, SHARE_CONTENT_W + 20f, Paint.Align.CENTER)
        canvas.line(string(R.string.minutes_listened), type.title(52f), SHARE_CENTER, 1412f, SHARE_CONTENT_W, Paint.Align.CENTER)
        counts(1496f)
    }

    /** How much of what, on the one piece of glass these cards have. */
    private fun counts(top: Float) {
        val said = context.replayCount(summary.distinctSongs, R.plurals.replay_song_count) + " · " +
            context.replayCount(summary.distinctArtists, R.plurals.replay_artist_count)
        val paint = type.title(38f)
        val width = (paint.measureText(said) + 88f).coerceAtMost(SHARE_CONTENT_W)
        canvas.glass(RectF(SHARE_CENTER - width / 2f, top, SHARE_CENTER + width / 2f, top + 96f), 48f)
        canvas.line(said, paint, SHARE_CENTER, top + 61f, width - 60f, Paint.Align.CENTER)
    }

    /** Three sleeves held like cards. */
    protected fun fan(top: Float) {
        val held = (summary.songs.map { it.song.edited().thumbnailUrl } + summary.albums.map { it.artworkUrl })
            .filterNotNull().distinct().mapNotNull(covers::get).take(3)
        val size = 540f
        val y = top + 40f
        fun card(cover: Bitmap?, scale: Float, dx: Float, turn: Float) {
            val s = size * scale
            val cx = SHARE_CENTER + dx
            val cy = y + size / 2f + abs(dx) * 0.1f
            val save = canvas.save()
            canvas.rotate(turn, cx, cy)
            canvas.sleeve(context, cover, RectF(cx - s / 2f, cy - s / 2f, cx + s / 2f, cy + s / 2f), 40f, lift = true)
            canvas.restoreToCount(save)
        }
        held.getOrNull(1)?.let { card(it, 0.80f, -236f, -9f) }
        held.getOrNull(2)?.let { card(it, 0.80f, 236f, 9f) }
        card(held.firstOrNull(), 1f, 0f, 0f)
    }

    fun genres(title: Int = R.string.top_genres) {
        header(string(title))
        val lead = summary.genreRows(1).firstOrNull() ?: return
        val rows = summary.genreRows(ROWS).drop(1)
        val used = 400f + rows.size * GENRE_ROW
        var y = SHARE_TOP + (SHARE_BOTTOM - SHARE_TOP - used) / 2f + 210f
        canvas.line(lead.title, fitted(lead.title, type.display(190f), SHARE_CONTENT_W, 84f), SHARE_MARGIN - 4f, y, SHARE_CONTENT_W + 8f)
        y += 104f
        val told = "${formatListening(context, lead.ms)} · ${context.replayCount(lead.plays, R.plurals.replay_play_count)}"
        canvas.line(told, type.text(44f), SHARE_MARGIN, y, SHARE_CONTENT_W)
        y += 88f
        val most = lead.ms.coerceAtLeast(1L)
        rows.forEach { row ->
            val time = formatListening(context, row.ms)
            val stat = type.text(36f)
            canvas.line(time, stat, SHARE_RIGHT, y + 48f, SHARE_CONTENT_W, Paint.Align.RIGHT)
            canvas.line(row.title, type.title(48f), SHARE_MARGIN, y + 48f, SHARE_CONTENT_W - stat.measureText(time) - 32f)
            // Against the first genre, which is the whole width.
            val bar = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x2EFFFFFF }
            canvas.drawRoundRect(RectF(SHARE_MARGIN, y + 78f, SHARE_RIGHT, y + 90f), 6f, 6f, bar)
            bar.color = INK
            val length = (SHARE_CONTENT_W * row.ms / most).coerceAtLeast(12f)
            canvas.drawRoundRect(RectF(SHARE_MARGIN, y + 78f, SHARE_MARGIN + length, y + 90f), 6f, 6f, bar)
            y += GENRE_ROW
        }
    }

    fun habits() {
        header(string(R.string.when_you_listen_the_most))
        var y = 550f
        summary.peakHour?.let { hour ->
            val said = formatHour(context, hour)
            canvas.line(said, fitted(said, type.display(190f), SHARE_CONTENT_W, 84f), SHARE_MARGIN - 4f, y, SHARE_CONTENT_W + 8f)
        }
        y += 80f
        day(RectF(SHARE_MARGIN, y, SHARE_RIGHT, y + 640f))
        y += 640f + 150f

        listOfNotNull(
            summary.busiestDay?.let {
                formatDay(context, it) to
                    context.getString(R.string.your_biggest_day, formatListening(context, summary.busiestDayMs))
            },
            grouped(summary.distinctAlbums.toLong()).takeIf { summary.distinctAlbums > 0 }
                ?.let { it to string(R.string.different_albums) },
        ).forEachIndexed { index, (value, label) ->
            val left = SHARE_MARGIN + index * (HALF_W + GAP)
            canvas.line(value, fitted(value, type.display(72f), HALF_W, 40f), left, y, HALF_W)
            val paint = type.text(36f)
            wrapped(label, paint, HALF_W - 30f).take(3).forEachIndexed { row, said ->
                canvas.line(said, paint, left, y + 60f + row * 46f, HALF_W)
            }
        }
    }

    /** The day in twenty-four bars, the busiest hour lit. */
    protected fun day(box: RectF) {
        val hours = summary.hourOfDay
        if (hours.isEmpty()) return
        val most = hours.max().coerceAtLeast(1L)
        val floor = box.bottom - 56f
        val step = box.width() / hours.size
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        hours.forEachIndexed { hour, ms ->
            val height = ((floor - box.top) * ms / most).coerceAtLeast(step * 0.6f)
            val left = box.left + hour * step + step * 0.2f
            paint.color = if (hour == summary.peakHour) INK else 0x57FFFFFF
            canvas.drawRoundRect(RectF(left, floor - height, left + step * 0.6f, floor), step * 0.3f, step * 0.3f, paint)
        }
        listOf(0, 6, 12, 18).forEach { hour ->
            canvas.line(hour.toString(), type.text(30f, INK_SOFT), box.left + (hour + 0.5f) * step, box.bottom, 80f, Paint.Align.CENTER)
        }
    }

    /** [wrapped] with its lines about as long as each other, so no word is left alone at the end. */
    protected fun balanced(text: String, paint: Paint, width: Float): List<String> {
        val wanted = wrapped(text, paint, width).size
        var room = width
        while (room > width * 0.4f && wrapped(text, paint, room - 20f).let { it.size == wanted && it.all { l -> paint.measureText(l) <= width } }) room -= 20f
        return wrapped(text, paint, room)
    }

    private fun wrapped(text: String, paint: Paint, width: Float): List<String> {
        val lines = mutableListOf<String>()
        var line = ""
        text.split(' ').filter { it.isNotEmpty() }.forEach { word ->
            val next = if (line.isEmpty()) word else "$line $word"
            if (line.isNotEmpty() && paint.measureText(next) > width) {
                lines += line
                line = word
            } else {
                line = next
            }
        }
        if (line.isNotEmpty()) lines += line
        return lines
    }

    private fun abs(value: Float) = kotlin.math.abs(value)
}

private const val ROWS = 5

private const val GAP = 40f
private const val HALF_W = (SHARE_CONTENT_W - GAP) / 2f
private const val ROW = 128f
private const val GENRE_ROW = 176f

private const val HEADER = 180f

