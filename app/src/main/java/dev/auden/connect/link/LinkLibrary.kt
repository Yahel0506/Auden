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
    suspend fun exchange(
        incoming: SyncRecords = emptyMap(),
        plays: Boolean = incoming.containsKey(SyncCollection.PLAY),
        from: String? = null,
    ): SyncExchange
    suspend fun digest(): Map<SyncCollection, String>
    suspend fun indexOf(c: SyncCollection): List<SyncVersion>
    suspend fun newerThan(c: SyncCollection, theirs: List<SyncVersion>): List<SyncRecord>
    suspend fun lacks(c: SyncCollection, theirs: List<SyncVersion>): Boolean
    /** The computer [peer] has these versions; with none named, every one of [c] there is here. */
    suspend fun told(c: SyncCollection, peer: String, versions: List<SyncVersion>? = null)

    /** Which of [records], taken from a computer, to tell it this phone has. */
    suspend fun has(c: SyncCollection, records: List<SyncRecord>): List<SyncVersion>
    suspend fun setPeers(ids: Set<String>)
    suspend fun joined(id: String)

    /** The same album or playlist saved on two devices becomes one list; returns what is to be told. */
    suspend fun mergeTwins(): SyncExchange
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

    override suspend fun exchange(incoming: SyncRecords, plays: Boolean, from: String?) = engine.exchange(incoming, plays, from)
    override suspend fun told(c: SyncCollection, peer: String, versions: List<SyncVersion>?) = engine.told(c, peer, versions)
    override suspend fun has(c: SyncCollection, records: List<SyncRecord>) = engine.has(c, records)
    override suspend fun setPeers(ids: Set<String>) = engine.setPeers(ids)
    override suspend fun joined(id: String) = engine.joined(id)
    override suspend fun mergeTwins() = engine.mergeTwins()
    override suspend fun digest() = engine.digest()
    override suspend fun indexOf(c: SyncCollection) = engine.indexOf(c)
    override suspend fun newerThan(c: SyncCollection, theirs: List<SyncVersion>) = engine.newerThan(c, theirs)
    override suspend fun lacks(c: SyncCollection, theirs: List<SyncVersion>) = engine.lacks(c, theirs)
    override suspend fun forget() = engine.forget()
    override fun setServerOffset(ms: Long) = LibrarySyncs.setServerOffset(ms)
    override val changes: Flow<Unit> get() = LibrarySyncs.libraryChanges(context)
    override val restored: Flow<Unit> get() = LibrarySyncs.restored
}
