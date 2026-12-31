package com.music.bitchord.data.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DevicePresetTest {
    private val looks = listOf(true, false).flatMap { solid ->
        listOf(true, false).flatMap { through -> listOf(true, false).map { DeviceLook(solid = solid, solidTransparency = through, lightGlass = it) } }
    }

    @Test
    fun `a preset is the one that is on once it is applied, whatever was set before`() {
        for (look in looks) for (preset in DevicePreset.entries) assertEquals(preset, DevicePreset.of(preset.applied(look)))
    }

    @Test
    fun `a level is never less than the one under it`() {
        fun DeviceLook.has() = listOf(!reduceAnimation, animatedCovers, backgroundVideo, lyricsBlur, !solid, !solid || solidTransparency)
        val levels = DevicePreset.entries.map { it.applied(DeviceLook()).has() }
        for ((less, more) in levels.zipWithNext()) for (i in less.indices) assertEquals(true, more[i] || !less[i])
    }

    @Test
    fun `nobody who updates finds their look changed by name`() {
        assertEquals(DevicePreset.FULL, DevicePreset.of(DeviceLook()))
        assertNull(DevicePreset.of(DeviceLook(reduceAnimation = true)))
    }

    @Test
    fun `a phone is recommended by what it is`() {
        fun by(rated: Int, sdk: Int, gigabytes: Double, low: Boolean = false) =
            DevicePreset.recommended(rated, sdk, (gigabytes * 1_000_000_000).toLong(), low)
        assertEquals(DevicePreset.FULL, by(34, 36, 7.6))
        assertEquals(DevicePreset.FULL, by(0, 35, 11.0))
        assertEquals(DevicePreset.GLASS, by(0, 34, 7.6))
        assertEquals(DevicePreset.BALANCED, by(0, 34, 5.8))
        assertEquals(DevicePreset.BALANCED, by(0, 30, 11.0))
        assertEquals(DevicePreset.BASIC, by(0, 34, 3.7))
        assertEquals(DevicePreset.MINIMAL, by(0, 34, 2.8))
        assertEquals(DevicePreset.MINIMAL, by(0, 34, 7.6, low = true))
    }
}
