package dev.auden.dj.voice

import android.content.Context
import com.music.bitchord.data.settings.AppSettings
import dev.auden.dj.AndroidPhrases
import dev.auden.dj.DjMood
import dev.auden.dj.DjTheme
import dev.auden.dj.DjWriter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import java.util.Random

/**
 * The DJ's voice for when there is no internet at all: a pack of lines spoken once, while there was a connection, and kept on
 * the device. None of them names an artist, a song or an album — they cannot know what comes next — but each one announces the
 * kind of set that follows (a mood, a decade, a genre, the listener's favourites, what they asked for…), so the DJ still
 * introduces what it plays.
 *
 * The lines are the DJ's own templates with the sentences that name something cut away, and a few written for this (see
 * `dj_offline_*` in the resources). They are rendered with the same voice as the online DJ ([FishVoice]), once per language.
 */
object OfflineVoice {
    /** Where the download stands: [done] of [total] lines, [error] the reason it stopped, if it did. */
    data class Progress(val running: Boolean = false, val done: Int = 0, val total: Int = 0, val error: String? = null)

    private val _progress = MutableStateFlow(Progress())
    val progress: StateFlow<Progress> = _progress.asStateFlow()

    /** Bumped whenever a pack is written or removed, for screens that show whether one is there. */
    private val _revision = MutableStateFlow(0)
    val revision: StateFlow<Int> = _revision.asStateFlow()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private class Entry(val key: String, val text: String, val file: File)

    @Volatile private var cached: Pair<String, List<Entry>>? = null

    private fun dir(context: Context, language: String) = File(context.applicationContext.filesDir, "dj/offline-voice/$language")

    /** Whether the whole pack for [language] is on the device. */
    fun ready(context: Context, language: String): Boolean = File(dir(context, language), COMPLETE).exists()

    /** Whether this build can make a pack for [language]: a key, and a voice that speaks it. */
    fun canDownload(language: String): Boolean = FishVoice().configured && FishVoice.voiceFor(language) != null

    fun remove(context: Context, language: String) {
        dir(context, language).deleteRecursively()
        cached = null
        _revision.value++
    }

    /** Starts the download in the background; one at a time. */
    fun download(context: Context, language: String) {
        if (_progress.value.running) return
        val app = context.applicationContext
        _progress.value = Progress(running = true)
        scope.launch {
            val result = runCatching { render(app, language) }
            _progress.value = result.fold(
                onSuccess = { Progress(done = it, total = it) },
                onFailure = { Progress(error = it.message ?: it.javaClass.simpleName) },
            )
            cached = null
            _revision.value++
        }
    }

    private suspend fun render(app: Context, language: String): Int {
        val voice = FishVoice()
        if (!voice.configured) throw IllegalStateException("no_key")
        if (FishVoice.voiceFor(language) == null) throw IllegalStateException("no_voice")
        val lines = catalog(app, language)
        if (lines.isEmpty()) throw IllegalStateException("no_lines")
        val target = dir(app, language).apply { mkdirs() }
        File(target, COMPLETE).delete()
        val manifest = File(target, MANIFEST)
        val kept = HashMap<String, String>()
        if (manifest.exists()) manifest.readLines().forEach { row ->
            val c = row.split('\t')
            if (c.size == 3 && File(target, c[2]).length() > 44) kept[c[0] + "\t" + c[1]] = c[2]
        }
        val rows = ArrayList<String>()
        _progress.value = Progress(running = true, done = 0, total = lines.size)
        lines.forEachIndexed { index, (key, text) ->
            val known = kept[key + "\t" + text]
            val name = known ?: "line-$index.wav"
            if (known == null) {
                var attempt = 0
                while (true) {
                    try {
                        val pcm = withContext(Dispatchers.IO) { voice.say(language, text) }
                        ClipWriter.writeWav(File(target, name), pcm, FishVoice.SAMPLE_RATE)
                        break
                    } catch (e: FishVoice.FishException) {
                        // A busy or rate-limited voice is waited for; a key it refuses, or no credit, is not.
                        val retry = e.message in setOf("rate_limited", "busy", "network")
                        if (!retry || ++attempt >= 4) throw e
                        delay(1_500L * attempt)
                    }
                }
            }
            rows += "$key\t$text\t$name"
            manifest.writeText(rows.joinToString("\n"))
            _progress.value = Progress(running = true, done = index + 1, total = lines.size)
        }
        File(target, COMPLETE).writeText("ok")
        return lines.size
    }

    // ── Reading the pack back ──────────────────────────────────────────────

    private fun entries(context: Context, language: String): List<Entry> {
        cached?.takeIf { it.first == language }?.let { return it.second }
        val target = dir(context, language)
        val rows = runCatching { File(target, MANIFEST).readLines() }.getOrDefault(emptyList()).mapNotNull { row ->
            val c = row.split('\t')
            if (c.size != 3) return@mapNotNull null
            val file = File(target, c[2])
            if (file.length() <= 44) null else Entry(c[0], c[1], file)
        }
        cached = language to rows
        return rows
    }

    private val rng = Random()
    private val recent = ArrayDeque<String>()

    /** One line of [key], or of the first of [fallbacks] that has any, not the one said last. */
    private fun pick(context: Context, language: String, key: String, vararg fallbacks: String): Entry? {
        val all = entries(context, language)
        for (k in listOf(key) + fallbacks) {
            val options = all.filter { it.key == k }
            if (options.isEmpty()) continue
            val fresh = options.filter { it.file.name !in recent }.ifEmpty { options }
            val chosen = fresh[rng.nextInt(fresh.size)]
            recent.addLast(chosen.file.name)
            while (recent.size > 6) recent.removeFirst()
            return chosen
        }
        return null
    }

    /** The key of the lines that announce a set of [theme]; [match] when the set is what was asked for. */
    private fun keysFor(theme: DjTheme, match: Boolean): List<String> = when {
        match -> listOf("request", "mix")
        theme is DjTheme.ByArtist -> listOf("artist", "mix")
        theme is DjTheme.ByAlbum -> listOf("album", "mix")
        theme is DjTheme.ByPlaylist -> listOf("playlist", "mix")
        theme is DjTheme.ByMood -> listOf("mood:" + theme.mood.name.lowercase(Locale.ROOT), "mix")
        theme is DjTheme.ByDecade -> listOf("decade:${theme.decade}", "mix")
        theme is DjTheme.ByGenre -> listOf("genre:" + normalize(theme.genre), "mix")
        theme is DjTheme.ByRequest -> listOf("request", "mix")
        theme == DjTheme.Favorites -> listOf("favorites", "mix")
        theme == DjTheme.Rediscover -> listOf("rediscover", "mix")
        theme == DjTheme.Fresh -> listOf("fresh", "mix")
        else -> listOf("mix")
    }

    private fun momentOf(hour: Int) = when (hour) {
        in 5..11 -> "morning"
        in 12..18 -> "afternoon"
        in 19..22 -> "evening"
        else -> "night"
    }

    /** What the DJ says as a session opens: a greeting for the hour, then the set. Null when there is no pack. */
    fun opening(context: Context, language: String, theme: DjTheme, match: Boolean, hour: Int, outDir: File, seed: Long): LineClip? {
        val keys = keysFor(theme, match)
        val parts = listOfNotNull(
            pick(context, language, "greet:" + momentOf(hour)),
            pick(context, language, keys[0], *keys.drop(1).toTypedArray()),
        )
        return join(parts, outDir, "open-$seed")
    }

    /** What the DJ says as a set begins. */
    fun intro(context: Context, language: String, theme: DjTheme, match: Boolean, outDir: File, seed: Long): LineClip? {
        val keys = keysFor(theme, match)
        val entry = pick(context, language, keys[0], *keys.drop(1).toTypedArray()) ?: return null
        return join(listOf(entry), outDir, "intro-$seed")
    }

    /** A clip made of pack lines: its file (a copy, which the session may delete), length, loudness and words. */
    class LineClip(val file: File, val durationMs: Long, val envelope: FloatArray, val text: String)

    private fun join(parts: List<Entry>, outDir: File, name: String): LineClip? {
        if (parts.isEmpty()) return null
        val pcm = ArrayList<FloatArray>()
        val gap = FloatArray(FishVoice.SAMPLE_RATE / 5)
        parts.forEachIndexed { i, entry ->
            if (i > 0) pcm += gap
            pcm += readWav(entry.file) ?: return null
        }
        val samples = FloatArray(pcm.sumOf { it.size }).also { all ->
            var at = 0
            pcm.forEach { it.copyInto(all, at); at += it.size }
        }
        outDir.mkdirs()
        val file = File(outDir, "$name.wav")
        ClipWriter.writeWav(file, samples, FishVoice.SAMPLE_RATE)
        return LineClip(
            file = file,
            durationMs = samples.size * 1000L / FishVoice.SAMPLE_RATE,
            envelope = ClipWriter.envelope(samples, 120),
            text = parts.joinToString(" ") { it.text },
        )
    }

    private fun readWav(file: File): FloatArray? = runCatching {
        val bytes = file.readBytes()
        if (bytes.size <= 44) return null
        FishVoice.decode(bytes.copyOfRange(44, bytes.size))
    }.getOrNull()

    // ── What is said ───────────────────────────────────────────────────────

    private const val MANIFEST = "manifest.tsv"
    private const val COMPLETE = "complete"

    private val DECADES = listOf(1960, 1970, 1980, 1990, 2000, 2010, 2020)
    private val GENRES = listOf(
        "pop", "rock", "hip hop", "electronic", "indie", "jazz", "reggaeton", "latin", "r&b", "metal", "classical",
        "folk", "country", "salsa", "punk", "rap", "soul", "blues", "reggae", "dance",
    )

    private fun normalize(genre: String) = genre.trim().lowercase(Locale.ROOT).replace("-", " ")

    /**
     * The lines of the pack, as (key, words): the templates of the DJ with every sentence that names a song, an artist, an
     * album or a playlist cut out, and what is left kept when it still says something.
     */
    internal fun catalog(app: Context, language: String): List<Pair<String, String>> {
        val phrases = AndroidPhrases(app, language)
        val seeded = Random(language.hashCode().toLong())
        val out = ArrayList<Pair<String, String>>()
        fun add(key: String, lines: List<String>, take: Int) {
            lines.distinct().shuffled(kotlin.random.Random(seeded.nextLong())).take(take).forEach { out += key to it }
        }
        fun generic(key: String) = phrases.templates(key).mapNotNull(::withoutNames)

        listOf("morning", "afternoon", "evening", "night").forEach { add("greet:$it", generic("greeting_$it"), 3) }
        add("relaxed", generic("relaxed"), 2)
        add("unrecognized", generic("unrecognized"), 3)
        add("signoff", generic("signoff"), 3)
        DjMood.entries.forEach { mood ->
            val name = mood.name.lowercase(Locale.ROOT)
            add("mood:$name", generic("intro_mood_$name"), 3)
        }
        add("favorites", generic("intro_favorites"), 3)
        add("rediscover", generic("intro_rediscover_plain") + generic("intro_rediscover"), 3)
        add("fresh", generic("intro_fresh"), 3)
        add("mix", generic("intro_mix") + offlineArray(app, language, "dj_offline_mix"), 3)
        // Written for this: what the sets that name something say without naming it.
        listOf("artist", "album", "playlist", "request").forEach { key ->
            add(key, offlineArray(app, language, "dj_offline_$key"), 3)
        }
        // A decade or a genre is a theme, not a name: its lines say which.
        val writer = DjWriter(phrases, language, seed = 1L)
        val themeLines = offlineArray(app, language, "dj_offline_theme")
        DECADES.forEach { decade ->
            val what = writer.whatOf(DjTheme.ByDecade(decade)) ?: return@forEach
            add("decade:$decade", themeLines.map { it.replace("{what}", what) }, 2)
        }
        GENRES.forEach { genre ->
            val what = writer.whatOf(DjTheme.ByGenre(genre)) ?: return@forEach
            add("genre:$genre", themeLines.map { it.replace("{what}", what) }, 2)
        }
        return out
    }

    private fun offlineArray(app: Context, language: String, name: String): List<String> {
        val id = app.resources.getIdentifier(name, "array", app.packageName)
        if (id == 0) return emptyList()
        val config = android.content.res.Configuration(app.resources.configuration).apply { setLocale(Locale(language)) }
        return app.createConfigurationContext(config).resources.getStringArray(id).toList()
    }

    /**
     * [template] with the sentences that carry a {slot} removed: what is left says nothing about this song, artist or
     * album. Null when nothing worth saying remains.
     */
    internal fun withoutNames(template: String): String? {
        val sentences = template.split(Regex("(?<=[.!?¡¿])\\s+"))
        val kept = sentences.filterNot { '{' in it }.joinToString(" ").trim()
        return kept.takeIf { it.length >= 12 }
    }
}
