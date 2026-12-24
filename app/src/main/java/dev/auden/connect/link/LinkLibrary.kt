package dev.auden.connect.link

import android.content.Context
import dev.auden.sync.LibrarySyncs
import dev.auden.sync.SyncCollection
import dev.auden.sync.SyncExchange
import dev.auden.sync.SyncRecord
import dev.auden.sync.SyncRecords
import dev.auden.sync.SyncVersion
import kotlinx.coroutines.flow.Flow

/** What the link needs of [dev.auden.sync.LibrarySync], so a test can stand a fake in its place. */
internal interface LinkLibrary {
    suspend fun exchange(incoming: SyncRecords = emptyMap(), plays: Boolean = incoming.containsKey(SyncCollection.PLAY)): SyncExchange
    suspend fun digest(): Map<SyncCollection, String>
    suspend fun indexOf(c: SyncCollection): List<SyncVersion>
    suspend fun newerThan(c: SyncCollection, theirs: List<SyncVersion>): List<SyncRecord>
    suspend fun lacks(c: SyncCollection, theirs: List<SyncVersion>): Boolean
    suspend fun forget()
    fun setServerOffset(ms: Long)

    /** Something a record shows may have changed (not listening). */
    val changes: Flow<Unit>

    /** A backup replaced the library. */
    val restored: Flow<Unit>
}

/** The real one. The engine is only made when first used: linking is what makes it matter. */
internal class SyncLibrary(private val context: Context) : LinkLibrary {
    private val engine by lazy { LibrarySyncs.get(context) }

    override suspend fun exchange(incoming: SyncRecords, plays: Boolean) = engine.exchange(incoming, plays)
    override suspend fun digest() = engine.digest()
    override suspend fun indexOf(c: SyncCollection) = engine.indexOf(c)
    override suspend fun newerThan(c: SyncCollection, theirs: List<SyncVersion>) = engine.newerThan(c, theirs)
    override suspend fun lacks(c: SyncCollection, theirs: List<SyncVersion>) = engine.lacks(c, theirs)
    override suspend fun forget() = engine.forget()
    override fun setServerOffset(ms: Long) = LibrarySyncs.setServerOffset(ms)
    override val changes: Flow<Unit> get() = LibrarySyncs.libraryChanges(context)
    override val restored: Flow<Unit> get() = LibrarySyncs.restored
}
