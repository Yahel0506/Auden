package dev.auden.sync

import android.content.Context
import com.music.bitchord.data.OfflinePlaylists
import com.music.bitchord.data.connect.ConnectLimits
import com.music.bitchord.data.listentogether.ListenTogether
import com.music.bitchord.data.settings.AppSettings
import dev.auden.library.FollowedArtists
import dev.auden.library.LocalPlaylists
import dev.auden.library.PlaylistNotes
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge

/** The one engine of this process and what tells it to look. */
object LibrarySyncs {
    @Volatile private var engine: LibrarySync? = null
    @Volatile private var offsetMs = 0L

    private val _restored = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    /** A backup replaced the library; the engine has already forgotten what it knew, as of then. */
    val restored: SharedFlow<Unit> = _restored.asSharedFlow()

    fun get(context: Context): LibrarySync = engine ?: synchronized(this) {
        engine ?: context.applicationContext.let { app ->
            LibrarySync(
                library = PhoneLibrary(app),
                store = ShadowDb(app),
                me = ListenTogether.installDeviceId().take(ConnectLimits.MAX_VIDEO_ID),
                now = { System.currentTimeMillis() + offsetMs },
            )
        }.also { engine = it }
    }

    /** The server's clock minus ours: every device dates its changes by the server's. */
    fun setServerOffset(ms: Long) {
        offsetMs = ms
    }

    /** Something a record shows may have changed. Listening is not among it: it changes with every song. */
    fun libraryChanges(context: Context): Flow<Unit> = merge(
        LocalPlaylists.playlists.drop(1).map { },
        OfflinePlaylists.playlists.drop(1).map { },
        FollowedArtists.items(context).drop(1).map { },
        PlaylistNotes.notes.drop(1).map { },
        AppSettings.pinnedPlaylists.drop(1).map { },
    )

    internal fun notifyRestored() {
        _restored.tryEmit(Unit)
    }
}
