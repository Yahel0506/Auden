package dev.auden.profile

import android.content.SharedPreferences
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Restoring a backup from before the profiles over an install that has them. A restore empties the settings file and
 * writes the backup's entries (see AppSettings.importPrefs), so the mark of the move goes with them and it is made
 * again, from the old choices.
 */
class RestoreOldBackupTest {

    @Test
    fun `the old backup's choices are moved over, not ignored`() {
        val file = MapPreferences()
        Profiles.load(file)
        Profiles.update { it.copy(homeLocalWeight = 10, lyrics = LyricsLookup.NEVER) }

        file.edit().clear()
            .putBoolean("offline_defaults_set", true)
            .putBoolean("offline_dj", true)
            .putBoolean("offline_lyrics", false)
            .putBoolean("offline_top_picks", true)
            .putInt("home_local_weight", 80)
            .apply()
        Profiles.load(file)

        val restored = Profiles.settings.value
        assertEquals(MusicProfile.STREAMING, Profiles.active.value)
        assertEquals(80, restored.homeLocalWeight)
        assertEquals(DjPhrases.DOWNLOADED, restored.djPhrases)
        assertEquals(LyricsLookup.ON_REQUEST, restored.lyrics)
        assertEquals(true, restored.recommendAvailableOnly)
        assertEquals(true, file.all[ProfilePrefs.MIGRATED])
    }

    /** The settings file in memory. */
    private class MapPreferences : SharedPreferences {
        private val values = HashMap<String, Any>()

        override fun getAll(): Map<String, *> = HashMap(values)
        override fun getString(key: String, default: String?): String? = values[key] as? String ?: default

        @Suppress("UNCHECKED_CAST")
        override fun getStringSet(key: String, default: Set<String>?): Set<String>? = values[key] as? Set<String> ?: default
        override fun getInt(key: String, default: Int): Int = values[key] as? Int ?: default
        override fun getLong(key: String, default: Long): Long = values[key] as? Long ?: default
        override fun getFloat(key: String, default: Float): Float = values[key] as? Float ?: default
        override fun getBoolean(key: String, default: Boolean): Boolean = values[key] as? Boolean ?: default
        override fun contains(key: String): Boolean = key in values
        override fun registerOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener) = Unit
        override fun unregisterOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener) = Unit

        override fun edit(): SharedPreferences.Editor = object : SharedPreferences.Editor {
            private val changes = mutableListOf<() -> Unit>()
            private fun change(action: () -> Unit) = apply { changes += action }
            private fun put(key: String, value: Any?) = change { if (value == null) values.remove(key) else values[key] = value }

            override fun putString(key: String, value: String?) = put(key, value)
            override fun putStringSet(key: String, value: Set<String>?) = put(key, value)
            override fun putInt(key: String, value: Int) = put(key, value)
            override fun putLong(key: String, value: Long) = put(key, value)
            override fun putFloat(key: String, value: Float) = put(key, value)
            override fun putBoolean(key: String, value: Boolean) = put(key, value)
            override fun remove(key: String) = change { values.remove(key) }
            override fun clear() = change { values.clear() }
            override fun commit(): Boolean = true.also { apply() }
            override fun apply() {
                changes.forEach { it() }
                changes.clear()
            }
        }
    }
}
