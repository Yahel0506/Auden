package com.music.bitchord.data.settings

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import com.music.bitchord.ui.theme.cutFor
import java.io.File
import java.io.RandomAccessFile

/** The font files the person has imported: copied into the app, listed from there, named by their file. */
object CustomFonts {

    data class Imported(val id: String, val name: String)

    private const val PREFIX = "custom:"
    private const val FOLDER = "fonts"
    private const val MAX_BYTES = 32L * 1024 * 1024
    private val EXTENSIONS = setOf("ttf", "otf", "ttc")

    fun isCustom(id: String): Boolean = id.startsWith(PREFIX)

    private fun folder(context: Context) = File(context.filesDir, FOLDER)

    private fun file(context: Context, id: String): File? =
        id.removePrefix(PREFIX).takeIf { isCustom(id) && '/' !in it }
            ?.let { File(folder(context), it) }?.takeIf { it.isFile }

    fun list(context: Context): List<Imported> =
        folder(context).listFiles().orEmpty()
            .filter { it.extension.lowercase() in EXTENSIONS }
            .sortedBy { it.lastModified() }
            .map { Imported(PREFIX + it.name, it.nameWithoutExtension) }

    /** Copies the file at [uri] in and returns its id, or null when it is not a font the phone can read. */
    fun import(context: Context, uri: Uri): String? = runCatching {
        val shown = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { if (it.moveToFirst()) it.getString(0) else null }
            ?: uri.lastPathSegment.orEmpty()
        val folder = folder(context).apply { mkdirs() }
        val temporary = File(folder, "import.tmp")
        try {
            context.contentResolver.openInputStream(uri)!!.use { input ->
                temporary.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var total = 0L
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        total += read
                        require(total <= MAX_BYTES)
                        output.write(buffer, 0, read)
                    }
                }
            }
            val extension = extensionOf(temporary) ?: return null
            val name = fileName(shown.substringBeforeLast('.'))
            // A second file of the same name is another font, not the first one changed under whoever is using it.
            val target = generateSequence(1) { it + 1 }
                .map { File(folder, if (it == 1) "$name.$extension" else "$name $it.$extension") }
                .first { !it.exists() }
            if (!temporary.renameTo(target)) return null
            target.setLastModified(System.currentTimeMillis())
            PREFIX + target.name
        } finally {
            temporary.delete()
        }
    }.getOrNull()

    fun delete(context: Context, id: String) {
        file(context, id)?.delete()
    }

    /** A name safe to be a file's; never empty. */
    internal fun fileName(shown: String): String =
        shown.replace(Regex("[^\\p{L}\\p{N} _-]"), "").trim().take(60).ifEmpty { "Font" }

    /** What a file is by its first bytes, whatever it was called; null when it is no font. */
    internal fun extensionOf(file: File): String? = runCatching {
        RandomAccessFile(file, "r").use { input ->
            when (input.readInt()) {
                0x00010000, 0x74727565 -> "ttf"
                0x4F54544F -> "otf"
                0x74746366 -> "ttc"
                else -> null
            }
        }
    }.getOrNull()

    /** Whether the font carries its weights in one file, as a list of tables that has `fvar` in it. */
    internal fun isVariable(file: File): Boolean = runCatching {
        RandomAccessFile(file, "r").use { input ->
            input.seek(4)
            val tables = input.readUnsignedShort()
            (0 until tables).any {
                input.seek(12L + 16L * it)
                input.readInt() == 0x66766172
            }
        }
    }.getOrDefault(false)

    /**
     * A variable file draws each of the app's weights. A single cut is declared once, as Regular, so that the phone
     * thickens it where the app asks for bold.
     */
    @OptIn(ExperimentalTextApi::class)
    fun family(context: Context, id: String, bold: Boolean): FontFamily? {
        val file = file(context, id) ?: return null
        return runCatching {
            if (isVariable(file)) {
                FontFamily(
                    listOf(FontWeight.W400, FontWeight.W500, FontWeight.W600, FontWeight.W700, FontWeight.W800).map {
                        Font(file, it, variationSettings = FontVariation.Settings(FontVariation.weight(cutFor(it, bold))))
                    },
                )
            } else {
                FontFamily(Font(file, FontWeight.W400))
            }
        }.getOrNull()
    }
}
