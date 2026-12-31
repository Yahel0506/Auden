package dev.auden.metadata

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.auden.library.db.TrackEditEntity

/**
 * What the editor's fields say, each a state of its own, so that a letter typed into one redraws that one alone.
 * The fields start with what the song says; the file's tags arrive later and only reach what was not touched.
 */
class EditorFields(initial: SongForm) {
    private val texts = SongField.entries.associateWith { mutableStateOf(initial.value(it)) }

    var cover by mutableStateOf(initial.cover)
        private set

    /** Whether the listener has changed any field, typing or taking a suggestion. */
    var touched by mutableStateOf(emptySet<SongField>())
        private set

    operator fun get(field: SongField): String = texts.getValue(field).value

    /** All of them at once. Reading it subscribes to every field. */
    val form: SongForm
        get() = SongField.entries.fold(SongForm(cover = cover)) { form, field -> form.with(field, get(field)) }

    fun type(field: SongField, value: String) {
        val text = SongForm().with(field, value).value(field)
        val state = texts.getValue(field)
        if (state.value == text) return
        state.value = text
        touched = touched + field
    }

    /** Takes every field of [form] that says something else, as if typed. */
    fun fill(form: SongForm) = SongField.entries.forEach { type(it, form.value(it)) }

    /** Takes what was read late, leaving alone what the listener already touched. */
    fun settle(form: SongForm) {
        SongField.entries.filter { it !in touched }.forEach { texts.getValue(it).value = form.value(it) }
        cover = form.cover
    }
}

/** What "Save" can do with the fields as they are. */
data class SaveChoices(val onlyAuden: Boolean = false, val inFile: Boolean = false) {
    val any: Boolean get() = onlyAuden || inFile
}

/**
 * Each way of saving is offered only where it would change something.
 *
 * @param row what would be stored for the fields now, with the stored cover as its cover.
 * @param newCover whether a cover was picked and not yet kept.
 * @param storedInFile whether the file already says the whole of [stored].
 */
fun saveChoices(
    form: SongForm,
    row: TrackEditEntity?,
    stored: TrackEditEntity?,
    newCover: Boolean,
    hasFile: Boolean,
    storedInFile: Boolean,
): SaveChoices {
    if (!form.isValid) return SaveChoices()
    val onlyAuden = newCover || row?.copy(updatedAt = 0) != stored?.copy(updatedAt = 0)
    val inFile = hasFile && (newCover || (row != null && (onlyAuden || !storedInFile)))
    return SaveChoices(onlyAuden, inFile)
}
