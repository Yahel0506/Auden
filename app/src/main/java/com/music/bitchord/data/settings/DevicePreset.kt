package com.music.bitchord.data.settings

import android.app.ActivityManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build

/** The settings that cost a phone the most to draw, together. */
data class DeviceLook(
    val solid: Boolean = false,
    val solidTransparency: Boolean = false,
    val lightGlass: Boolean = false,
    val reduceAnimation: Boolean = false,
    val plainInk: Boolean = false,
    val animatedCovers: Boolean = true,
    val backgroundVideo: Boolean = true,
    val lyricsBlur: Boolean = true,
)

/** The phones a [DevicePreset] is for. */
enum class DeviceRange { ENTRY, ENTRY_TO_MID, MID, MID_TO_HIGH, HIGH }

/**
 * A [DeviceLook] for each range of phones, from the least there is to draw to all of it, each with one thing more than the
 * last. Which one is on is not kept: it is the one the settings are at, or none.
 */
enum class DevicePreset(val range: DeviceRange) {
    /** Nothing blurred, and nothing moving that does not have to. */
    MINIMAL(DeviceRange.ENTRY) {
        override fun applied(to: DeviceLook) = STILL.copy(solid = true)
    },

    /** The same, with its motion. */
    BASIC(DeviceRange.ENTRY_TO_MID) {
        override fun applied(to: DeviceLook) = STILL.copy(solid = true, reduceAnimation = false, plainInk = false)
    },

    /** What is behind shows through, and the covers move. */
    BALANCED(DeviceRange.MID) {
        override fun applied(to: DeviceLook) = DeviceLook(
            solid = true, solidTransparency = true, backgroundVideo = false, lyricsBlur = false,
        )
    },

    /** Glass, worked out the short way. */
    GLASS(DeviceRange.MID_TO_HIGH) {
        override fun applied(to: DeviceLook) = DeviceLook(lightGlass = true, backgroundVideo = false)
    },

    /** Everything. */
    FULL(DeviceRange.HIGH) {
        override fun applied(to: DeviceLook) = DeviceLook()
    };

    /** [to] with this preset's settings in place of its own; what the preset has no say in stays. */
    abstract fun applied(to: DeviceLook): DeviceLook

    companion object {
        private val STILL = DeviceLook(
            reduceAnimation = true, plainInk = true, animatedCovers = false, backgroundVideo = false, lyricsBlur = false,
        )

        /** The level that leaves the least of [look] to change. */
        fun nearest(look: DeviceLook): DevicePreset = entries.maxBy { level ->
            val its = level.applied(look)
            listOf(
                its.solid == look.solid, its.solidTransparency == look.solidTransparency, its.lightGlass == look.lightGlass,
                its.reduceAnimation == look.reduceAnimation, its.animatedCovers == look.animatedCovers,
                its.backgroundVideo == look.backgroundVideo, its.lyricsBlur == look.lyricsBlur,
            ).count { it }
        }

        /** The one [look] already is, if any. */
        fun of(look: DeviceLook): DevicePreset? = entries.firstOrNull { it.applied(look) == look }

        /** By what the maker vouches for, and by memory where they say nothing. */
        fun recommended(performanceClass: Int, sdk: Int, memoryBytes: Long, lowMemory: Boolean): DevicePreset {
            val gigabytes = memoryBytes / 1_000_000_000.0
            return when {
                lowMemory || gigabytes < 3.0 -> MINIMAL
                performanceClass >= Build.VERSION_CODES.S || sdk >= Build.VERSION_CODES.TIRAMISU && gigabytes > 10.0 -> FULL
                gigabytes < 4.5 -> BASIC
                // The short way is a shader, which Android 13 brought.
                sdk >= Build.VERSION_CODES.TIRAMISU && gigabytes > 6.5 -> GLASS
                else -> BALANCED
            }
        }

        fun recommended(context: Context): DevicePreset {
            val manager = context.getSystemService(ActivityManager::class.java) ?: return FULL
            val memory = ActivityManager.MemoryInfo().also(manager::getMemoryInfo)
            val rated = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) Build.VERSION.MEDIA_PERFORMANCE_CLASS else 0
            return recommended(rated, Build.VERSION.SDK_INT, memory.totalMem, manager.isLowRamDevice)
        }

        /** A TV has settings of its own for this. */
        internal fun isFor(context: Context) = !context.packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK)
    }
}
