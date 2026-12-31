package com.music.bitchord.data.local

import org.junit.Assert.assertEquals
import org.junit.Test

class LocalMusicFilterTest {
    private val root = "/storage/emulated/0"

    private fun row(
        path: String? = "Music/Song.mp3",
        seconds: Long = 180,
        size: Long? = 4_000_000,
        music: Boolean = true,
        ringtone: Boolean = false,
        notification: Boolean = false,
        alarm: Boolean = false,
        podcast: Boolean = false,
        download: Boolean = false,
    ) = LocalRow(
        uri = "content://media/external/audio/media/1",
        path = path?.let { if (it.startsWith("/")) it else "$root/$it" },
        displayName = path?.substringAfterLast('/') ?: "Song.mp3",
        durationMs = seconds * 1000,
        sizeBytes = size,
        isMusic = music,
        isRingtone = ringtone,
        isNotification = notification,
        isAlarm = alarm,
        isPodcast = podcast,
        isDownload = download,
    )

    private fun verdict(
        row: LocalRow,
        reading: LocalReadingRules = LocalReadingRules(),
        folders: LocalFolderRules = LocalFolderRules(),
    ) = LocalMusicFilter(LocalMusicRules(folders, reading)).verdict(row)

    private fun folders(included: List<String> = emptyList(), excluded: List<String> = emptyList(), back: Set<String> = emptySet()) =
        LocalFolderRules(included.map { FolderRef("$root/$it") }, excluded.map { FolderRef("$root/$it") }, back)

    @Test
    fun anOrdinarySongIsShown() {
        assertEquals(Verdict.SHOWN, verdict(row()))
        for (name in listOf("a.flac", "a.mp4", "a.dsf", "a.dff", "a.OPUS")) assertEquals(name, Verdict.SHOWN, verdict(row("Music/$name")))
    }

    @Test
    fun theMinimumLengthLeavesShortClipsButNotUnreadLengths() {
        assertEquals(Verdict.TOO_SHORT, verdict(row(seconds = 29)))
        assertEquals(Verdict.SHOWN, verdict(row(seconds = 30)))
        assertEquals(Verdict.SHOWN, verdict(row(seconds = 0)))
        assertEquals(Verdict.SHOWN, verdict(row(seconds = 2), LocalReadingRules(minSeconds = 0)))
        assertEquals(Verdict.TOO_SHORT, verdict(row(seconds = 90), LocalReadingRules(minSeconds = 120)))
    }

    @Test
    fun theMinimumSizeIsOffByDefaultAndLetsUnknownSizesThrough() {
        assertEquals(Verdict.SHOWN, verdict(row(size = 10)))
        val rules = LocalReadingRules(minSizeKb = 100)
        assertEquals(Verdict.TOO_SMALL, verdict(row(size = 99 * 1024L), rules))
        assertEquals(Verdict.SHOWN, verdict(row(size = 100 * 1024L), rules))
        assertEquals(Verdict.SHOWN, verdict(row(size = null), rules))
    }

    @Test
    fun formatsOutsideTheUsualOnesWaitToBeSwitchedOn() {
        assertEquals(Verdict.FORMAT, verdict(row("Music/a.wav")))
        assertEquals(Verdict.FORMAT, verdict(row("Music/noextension")))
        assertEquals(Verdict.SHOWN, verdict(row("Music/a.wav"), LocalReadingRules(formatsOn = setOf("wav"))))
        assertEquals(Verdict.FORMAT, verdict(row("Music/a.mp3"), LocalReadingRules(formatsOff = setOf("mp3"))))
        assertEquals(Verdict.SHOWN, verdict(row("Music/a.wav"), LocalReadingRules(unusualFormats = true)))
    }

    @Test
    fun systemSoundsAreToldApartByFlagAndByFolder() {
        assertEquals(Verdict.RINGTONE, verdict(row(ringtone = true)))
        assertEquals(Verdict.NOTIFICATION, verdict(row(notification = true)))
        assertEquals(Verdict.ALARM, verdict(row(alarm = true)))
        assertEquals(Verdict.PODCAST, verdict(row(podcast = true)))
        assertEquals(Verdict.RINGTONE, verdict(row("Ringtones/a.mp3", music = false)))
        assertEquals(Verdict.AUDIOBOOK, verdict(row("Audiobooks/a.mp3")))
        assertEquals(Verdict.RECORDING, verdict(row("Recordings/a.mp3")))
        assertEquals(Verdict.RECORDING, verdict(row("Voice Recorder/a.mp3")))
    }

    @Test
    fun messagingAppAudioIsLeftOutButNotABandOfTheSameName() {
        for (path in listOf(
            "Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Audio/a.mp3",
            "WhatsApp/Media/WhatsApp Voice Notes/202601/a.opus",
            "Telegram/Telegram Audio/a.mp3",
            "Download/Telegram/a.mp3",
        )) assertEquals(path, Verdict.MESSAGING, verdict(row(path)))
        assertEquals(Verdict.SHOWN, verdict(row("Music/Telegram/a.mp3")))
        assertEquals(Verdict.SHOWN, verdict(row("Music/WhatsApp/a.mp3")))
    }

    @Test
    fun theSwitchOffShowsSystemSoundsButNotWhatAndroidSaysIsNotMusic() {
        val off = LocalReadingRules(leaveOutNonMusic = false)
        assertEquals(Verdict.SHOWN, verdict(row("Recordings/a.mp3"), off))
        assertEquals(Verdict.SHOWN, verdict(row(podcast = true), off))
        assertEquals(Verdict.NOT_MUSIC, verdict(row(music = false), off))
        assertEquals(Verdict.NOT_MUSIC, verdict(row(music = false)))
    }

    @Test
    fun includedFoldersTakeTheirSubfoldersAndNothingElse() {
        val rules = folders(included = listOf("Music", "Albums"))
        assertEquals(Verdict.SHOWN, verdict(row("Music/a.mp3"), folders = rules))
        assertEquals(Verdict.SHOWN, verdict(row("albums/Rock/a.mp3"), folders = rules))
        assertEquals(Verdict.OUTSIDE_FOLDERS, verdict(row("Music2/a.mp3"), folders = rules))
        assertEquals(Verdict.OUTSIDE_FOLDERS, verdict(row(null), folders = rules))
    }

    @Test
    fun exclusionWinsOverInclusionSubfoldersIncluded() {
        val rules = folders(included = listOf("Music"), excluded = listOf("Music/Kids"))
        assertEquals(Verdict.EXCLUDED_FOLDER, verdict(row("Music/Kids/a.mp3"), folders = rules))
        assertEquals(Verdict.EXCLUDED_FOLDER, verdict(row("Music/Kids/Deep/a.mp3"), folders = rules))
        assertEquals(Verdict.SHOWN, verdict(row("Music/Kidsongs/a.mp3"), folders = rules))
        assertEquals(Verdict.EXCLUDED_FOLDER, verdict(row("Music/a.mp3"), folders = folders(listOf("Music"), listOf("Music"))))
    }

    @Test
    fun aFileBroughtBackPassesEveryRule() {
        val path = "Music/Kids/tiny.wav"
        val rules = folders(excluded = listOf("Music/Kids"), back = setOf("$root/$path"))
        assertEquals(Verdict.SHOWN, verdict(row(path, seconds = 1, music = false), folders = rules))
        assertEquals(Verdict.EXCLUDED_FOLDER, verdict(row("Music/Kids/other.mp3"), folders = rules))
    }

    @Test
    fun audensOwnDownloadsAreNeverLeftOut() {
        val rules = folders(included = listOf("Elsewhere"), excluded = listOf("Music"))
        assertEquals(Verdict.SHOWN, verdict(row("Download/x.wav", seconds = 2, download = true), folders = rules))
        assertEquals(Verdict.SHOWN, verdict(row("Music/Auden/Artist/a.mp3", seconds = 2), folders = rules))
        assertEquals(Verdict.SHOWN, verdict(row("Music/BitChord/a.mp3"), folders = rules))
    }

    @Test
    fun theFolderRulesCanBeLeftOutToCountWhatAFolderHolds() {
        val filter = LocalMusicFilter(LocalMusicRules(folders(excluded = listOf("Music"))))
        assertEquals(Verdict.SHOWN, filter.verdict(row(), folders = false))
        assertEquals(Verdict.TOO_SHORT, filter.verdict(row(seconds = 3), folders = false))
    }

    @Test
    fun theFolderListCountsWhatEachHoldsAndSaysWhatItsParentDecides() {
        val rows = listOf(row("Music/a.mp3"), row("Music/Kids/b.mp3"), row("Music/Kids/Deep/c.mp3"), row("Ringtones/r.mp3", ringtone = true))
        val found = foundFolders(LocalMusicRules(folders(excluded = listOf("Music/Kids"))), rows)
        assertEquals(listOf("$root/Music", "$root/Music/Kids", "$root/Music/Kids/Deep"), found.map { it.path })
        assertEquals(listOf(1, 1, 1), found.map { it.songs })
        assertEquals(listOf(false, true, true), found.map { it.excluded })
        assertEquals(listOf(false, false, true), found.map { it.byParent })
    }

    @Test
    fun aPickedFolderIsReadAsWhereItIsOnDisk() {
        val local = "com.android.externalstorage.documents"
        assertEquals("$root/Music/Rock", pickedFolderPath(local, "primary:Music/Rock"))
        assertEquals("/storage/1A2B-3C4D", pickedFolderPath(local, "1A2B-3C4D:"))
        assertEquals("$root/Download", pickedFolderPath("com.android.providers.downloads.documents", "downloads"))
        assertEquals(null, pickedFolderPath("com.google.android.apps.docs.storage", "acc=1;doc=2"))
        assertEquals(null, pickedFolderPath("com.android.providers.downloads.documents", "msf:12"))
    }
}
