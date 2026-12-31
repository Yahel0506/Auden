package com.music.bitchord.data.local

import android.content.SharedPreferences
import android.net.Uri
import android.provider.DocumentsContract
import com.music.bitchord.data.ArtistSplitter
import com.music.bitchord.data.LocalCovers
import com.music.bitchord.data.LocalMediaRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * The listener's [LocalMusicRules], kept in the settings file in two parts: [FOLDERS_KEY] names this device's own files
 * and stays out of backups, [READING_KEY] travels with them.
 */
object LocalMusicSettings {
    const val FOLDERS_KEY = "local_music_folders"
    const val READING_KEY = "local_music_rules"

    /** The two settings these rules replace, read once to carry them over. */
    const val LEGACY_FILTER_KEY = "filter_non_music_audio"
    const val LEGACY_FOLDER_KEY = "local_music_folder_uri"

    private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }
    private val state = MutableStateFlow(LocalMusicRules())
    val rules: StateFlow<LocalMusicRules> = state.asStateFlow()
    private var prefs: SharedPreferences? = null

    /** For a new install, which has nothing to carry over: written down so it is never taken for an update. */
    fun seed(editor: SharedPreferences.Editor) {
        editor.putString(FOLDERS_KEY, json.encodeToString(LocalFolderRules()))
        editor.putString(READING_KEY, json.encodeToString(LocalReadingRules()))
    }

    /** Reads the rules, first making them from the old settings where they were never written. */
    fun read(from: SharedPreferences) {
        prefs = from
        val filter = from.getBoolean(LEGACY_FILTER_KEY, true)
        val storedFolders = from.getString(FOLDERS_KEY, null)?.let { decode<LocalFolderRules>(it) }
        val storedReading = from.getString(READING_KEY, null)?.let { decode<LocalReadingRules>(it) }
        val migrated = if (storedFolders != null && storedReading != null) {
            null
        } else {
            val uri = from.getString(LEGACY_FOLDER_KEY, "").orEmpty()
            LocalMusicRules.migrated(filter, legacyFolder(uri))
        }
        val read = LocalMusicRules(storedFolders ?: migrated!!.folders, storedReading ?: migrated!!.reading)
        apply(read)
        if (migrated != null) store(read)
    }

    fun update(change: (LocalMusicRules) -> LocalMusicRules) {
        val before = state.value
        val after = synchronized(this) { change(state.value).also { apply(it); store(it) } }
        if (after.folders.included != before.folders.included) {
            dev.auden.library.folder.SongFolder.forget()
            LocalCovers.bump()
        }
    }

    private fun apply(rules: LocalMusicRules) {
        ArtistSplitter.separators = rules.reading.separators
        LocalSortNames.ignoreArticles = rules.reading.ignoreArticles
        state.value = rules
    }

    private fun store(rules: LocalMusicRules) {
        prefs?.edit()
            ?.putString(FOLDERS_KEY, json.encodeToString(rules.folders))
            ?.putString(READING_KEY, json.encodeToString(rules.reading))
            ?.apply()
    }

    private inline fun <reified T> decode(text: String): T? = runCatching { json.decodeFromString<T>(text) }.getOrNull()

    private fun legacyFolder(treeUri: String): FolderRef? {
        if (treeUri.isBlank()) return null
        val id = runCatching { DocumentsContract.getTreeDocumentId(Uri.parse(treeUri)) }.getOrNull() ?: return null
        // A kind of folder that is unknown here matched no file before, and still matches none.
        return FolderRef(LocalMediaRepository.pathOfTree(id) ?: "/storage/$id", treeUri)
    }
}
