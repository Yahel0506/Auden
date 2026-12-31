package com.music.bitchord.data.local

import com.music.bitchord.data.ArtistSplitter
import kotlinx.serialization.Serializable

/**
 * A folder the listener chose. [path] is where it is on disk, which is what the filter reads; [uri] is the picker's
 * grant, kept for the folders picked to be read so their covers and lyrics files can still be opened.
 */
@Serializable
data class FolderRef(val path: String, val uri: String? = null)

/** The part of the rules that names this device's own files. Never carried in a backup. */
@Serializable
data class LocalFolderRules(
    /** Read only these. None means everything. */
    val included: List<FolderRef> = emptyList(),
    /** Never read these, whatever [included] says. Subfolders too. */
    val excluded: List<FolderRef> = emptyList(),
    /** Files brought back one by one: their path, or their uri when the scanner gave none. */
    val broughtBack: Set<String> = emptySet(),
    /** On, Auden's downloads are listed wherever they sit; off, [included] and [excluded] apply to them too. */
    val alwaysShowDownloads: Boolean = true,
    /**
     * Set by the update from the old filter until the first scan: the messaging-app audio the old rules showed is
     * then brought back, so nothing the listener had disappears.
     */
    val keepShownMessaging: Boolean = false,
)

/** How files are judged and read, the same on any device. */
@Serializable
data class LocalReadingRules(
    /** Shorter than this is left out; 0 reads everything. A length the scanner could not read passes. */
    val minSeconds: Int = 30,
    val minSizeKb: Int = 0,
    /** Ringtones, notifications, alarms, podcasts, recordings and messaging-app audio. */
    val leaveOutNonMusic: Boolean = true,
    /** Whether a format outside [LocalMusicFilter.USUAL_FORMATS] is shown before the listener has said. */
    val unusualFormats: Boolean = false,
    val formatsOn: Set<String> = emptySet(),
    val formatsOff: Set<String> = emptySet(),
    /** "Artist - Title" and "NN - Title" read from the file name of a file with no tags. */
    val fileNameTags: Boolean = true,
    val albumArtist: Boolean = false,
    val separators: List<String> = ArtistSplitter.DEFAULT_SEPARATORS,
    val ignoreArticles: Boolean = false,
)

data class LocalMusicRules(
    val folders: LocalFolderRules = LocalFolderRules(),
    val reading: LocalReadingRules = LocalReadingRules(),
) {
    companion object {
        /**
         * The rules that give the list the old two settings gave: [filterNonMusic] bundled a 30 s minimum, the usual
         * formats only and no system sounds, and [folder] was the one folder read, for downloads too.
         */
        fun migrated(filterNonMusic: Boolean, folder: FolderRef?) = LocalMusicRules(
            folders = LocalFolderRules(
                included = listOfNotNull(folder),
                alwaysShowDownloads = folder == null,
                keepShownMessaging = filterNonMusic,
            ),
            reading = migratedReading(filterNonMusic),
        )

        fun migratedReading(filterNonMusic: Boolean) = if (filterNonMusic) {
            LocalReadingRules()
        } else {
            LocalReadingRules(minSeconds = 0, leaveOutNonMusic = false, unusualFormats = true)
        }
    }
}
