package com.music.bitchord.data

import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue

class AppUpdateCheckerTest {
    private val raw = "https://raw.githubusercontent.com/Yahel0506/Auden"

    @Test
    fun changelogUrls_prefersTheAppLanguageThenEnglish() {
        assertEquals(
            listOf("$raw/v1.12.0/changelog/1.12.0/es.md", "$raw/v1.12.0/changelog/1.12.0/en.md"),
            AppUpdateChecker.changelogUrls("v1.12.0", "1.12.0", "es"),
        )
    }

    @Test
    fun changelogUrls_englishAloneIsNotRepeated() {
        assertEquals(
            listOf("$raw/v1.12.0/changelog/1.12.0/en.md"),
            AppUpdateChecker.changelogUrls("v1.12.0", "1.12.0", "en"),
        )
    }

    @Test
    fun changelogUrls_aBetaReadsItsVersionsFolder() {
        assertEquals(
            listOf("$raw/v1.12.0-beta2/changelog/1.12.0/en.md"),
            AppUpdateChecker.changelogUrls("v1.12.0-beta2", "1.12.0-beta2", ""),
        )
    }

    @Test
    fun isNewer_aLaterBetaIsNewerThanTheOneInstalled() {
        assertTrue(AppUpdateChecker.isNewer("2.5.0-beta2", "2.5.0-beta1"))
        assertTrue(AppUpdateChecker.isNewer("2.5.0-beta10", "2.5.0-beta9"))
        assertFalse(AppUpdateChecker.isNewer("2.5.0-beta1", "2.5.0-beta2"))
        assertFalse(AppUpdateChecker.isNewer("2.5.0-beta2", "2.5.0-beta2"))
    }

    @Test
    fun isNewer_theReleaseOutranksItsBetas() {
        assertTrue(AppUpdateChecker.isNewer("2.5.0", "2.5.0-beta3"))
        assertFalse(AppUpdateChecker.isNewer("2.5.0-beta3", "2.5.0"))
        assertFalse(AppUpdateChecker.isNewer("2.5.0", "2.5.0"))
    }

    @Test
    fun isNewer_numbersComeBeforeTheSuffix() {
        assertTrue(AppUpdateChecker.isNewer("2.10.0", "2.9.9"))
        assertTrue(AppUpdateChecker.isNewer("2.5.1-beta1", "2.5.0"))
        assertFalse(AppUpdateChecker.isNewer("2.4.2", "2.5.0-beta1"))
    }

    @Test
    fun highestVersionTag_skipsWhatIsNotAnAppVersion() {
        assertEquals(
            "v2.5.0-beta2",
            AppUpdateChecker.highestVersionTag(listOf("automix-engine-2", "v2.4.3", "v2.5.0-beta2", "v2.5.0-beta1")),
        )
    }
}
