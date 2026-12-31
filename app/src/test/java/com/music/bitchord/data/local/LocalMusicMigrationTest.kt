package com.music.bitchord.data.local

import org.junit.Assert.assertEquals
import org.junit.Test

/** The old two settings and the rules made from them must give the same list. */
class LocalMusicMigrationTest {
    private val folder = FolderRef("/storage/emulated/0/Music", "content://tree/primary%3AMusic")

    private fun row(name: String, seconds: Long = 180, music: Boolean = true, ringtone: Boolean = false, dir: String = "Music") =
        LocalRow(
            uri = "content://x/$name", path = "/storage/emulated/0/$dir/$name", displayName = name,
            durationMs = seconds * 1000, isMusic = music, isRingtone = ringtone,
        )

    private val rows = listOf(
        row("song.mp3"),
        row("short.mp3", seconds = 10),
        row("wave.wav"),
        row("tone.mp3", ringtone = true),
        row("rec.mp3", dir = "Recordings"),
        row("system.mp3", music = false),
        row("elsewhere.mp3", dir = "Download"),
    )

    private fun shown(rules: LocalMusicRules) =
        rows.filter { LocalMusicFilter(rules).verdict(it) == Verdict.SHOWN }.map { it.displayName }

    @Test
    fun theFilterOnShowsWhatItShowed() {
        assertEquals(listOf("song.mp3", "elsewhere.mp3"), shown(LocalMusicRules.migrated(true, null)))
    }

    @Test
    fun theFilterOffShowsEverythingAndroidCallsMusic() {
        assertEquals(
            listOf("song.mp3", "short.mp3", "wave.wav", "tone.mp3", "rec.mp3", "elsewhere.mp3"),
            shown(LocalMusicRules.migrated(false, null)),
        )
    }

    @Test
    fun theChosenFolderStaysTheOnlyOneRead() {
        val rules = LocalMusicRules.migrated(true, folder)
        assertEquals(listOf("song.mp3"), shown(rules))
        assertEquals(listOf(folder), rules.folders.included)
    }

    @Test
    fun messagingAudioTheOldFilterShowedStaysButNewFilesDoNot() {
        val had = row("a.mp3", dir = "Telegram/Telegram Audio")
        val voice = row("v.opus", dir = "WhatsApp/Media/WhatsApp Voice Notes")
        val short = row("s.mp3", seconds = 5, dir = "Download/Telegram")
        val rules = LocalMusicFilter.keepingShownMessaging(LocalMusicRules.migrated(true, null), listOf(had, voice, short))
        assertEquals(false, rules.folders.keepShownMessaging)
        assertEquals(setOf(had.key), rules.folders.broughtBack)
        val filter = LocalMusicFilter(rules)
        assertEquals(Verdict.SHOWN, filter.verdict(had))
        assertEquals(Verdict.MESSAGING, filter.verdict(row("new.mp3", dir = "Telegram/Telegram Audio")))
    }

    @Test
    fun aChosenFolderLimitedTheDownloadsTooSoItStillDoes() {
        val download = row("d.mp3", dir = "Music/Auden").copy(path = "/storage/emulated/0/Other/d.mp3", isDownload = true)
        for (filter in listOf(true, false)) {
            val chosen = LocalMusicRules.migrated(filter, folder)
            assertEquals(false, chosen.folders.alwaysShowDownloads)
            assertEquals(Verdict.OUTSIDE_FOLDERS, LocalMusicFilter(chosen).verdict(download))
            val none = LocalMusicRules.migrated(filter, null)
            assertEquals(true, none.folders.alwaysShowDownloads)
            assertEquals(Verdict.SHOWN, LocalMusicFilter(none).verdict(download))
        }
        assertEquals(true, LocalMusicRules().folders.alwaysShowDownloads)
    }

    @Test
    fun onlyAFilteredListHasMessagingAudioToHoldOnTo() {
        assertEquals(true, LocalMusicRules.migrated(true, null).folders.keepShownMessaging)
        assertEquals(false, LocalMusicRules.migrated(false, null).folders.keepShownMessaging)
        assertEquals(false, LocalMusicRules().folders.keepShownMessaging)
    }
}
