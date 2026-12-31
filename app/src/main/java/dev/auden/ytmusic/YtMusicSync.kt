package dev.auden.ytmusic

import android.content.Context
import android.content.SharedPreferences
import com.music.bitchord.data.DebugLog as Log
import com.music.bitchord.data.LikeState
import com.music.bitchord.data.OfflinePlaylists
import com.music.bitchord.data.YtMusicRepository
import com.music.bitchord.data.YtPlaylistSync
import com.music.bitchord.data.innertube.Innertube
import com.music.bitchord.data.model.LikeStatus
import com.music.bitchord.data.model.PlaylistPrivacy
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.spotify.LocalPlaylist
import dev.auden.library.FollowedArtists
import dev.auden.library.ImportedOrigin
import dev.auden.library.LibraryKind
import dev.auden.library.LocalPlaylists
import dev.auden.library.PlaylistOrigin
import dev.auden.library.Service
import dev.auden.library.db.FollowedArtistEntity
import dev.auden.profile.Profiles
import dev.auden.transfer.RemoteCollection
import dev.auden.transfer.TransferMigrations
import dev.auden.transfer.YtMusicSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** What can be kept the same here and in the YouTube Music account, each on its own. */
enum class SyncKind { LIKES, PLAYLISTS, ALBUMS, ARTISTS }

/**
 * The library kept the same here and in the YouTube Music account, both ways, for whoever turned it on (all of it is
 * off as it comes, and it is turned on for one account: another starts off).
 *
 * Each kind is merged against what both sides had the last time ([AccountMerge]), so the first time only adds. A list
 * of the account that could not be read whole is not compared at all. A playlist deleted on one side is deleted on the
 * other only once the listener says so ([questions]).
 */
object YtMusicSync {
    private const val TAG = "YtMusicSync"
    private const val PREFS = "ytmusic_sync"

    /** Coming back to the app within this long of the last reading of the account is not worth another. */
    private const val READ_EVERY_MS = 30L * 60 * 1000

    /** A change made here is sent this long after, with whatever else was changed meanwhile. */
    private const val SETTLE_MS = 4_000L

    /** Between one change sent to the account and the next. */
    private const val PAUSE_MS = 350L

    /** This many refusals in a row is the account or the connection, not the songs. */
    private const val REFUSALS = 3

    /** How many playlists have their songs read in one go; the rest take their turn the next times. */
    private const val PLAYLISTS_AT_ONCE = 12
    private const val CHUNK = 50

    private val VIDEO_ID = Regex("[A-Za-z0-9_-]{11}")
    private val json = Json { ignoreUnknownKeys = true }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val running = Mutex()

    private lateinit var app: Context
    private lateinit var prefs: SharedPreferences
    private var signedIn: () -> Boolean = { false }
    private var session: () -> String? = { null }

    private val _on = MutableStateFlow<Set<SyncKind>>(emptySet())
    /** What is kept in step for the account signed in now. */
    val on: StateFlow<Set<SyncKind>> = _on.asStateFlow()

    enum class Status { IDLE, WORKING, DONE, FAILED }
    private val _status = MutableStateFlow(Status.IDLE)
    val status: StateFlow<Status> = _status.asStateFlow()

    /** A playlist gone from one side: whether it goes from the other too. [here]: the one left is Auden's. */
    data class Question(val title: String, val here: Boolean, val localId: String, val accountId: String)
    private val _questions = MutableStateFlow<List<Question>>(emptyList())
    val questions: StateFlow<List<Question>> = _questions.asStateFlow()

    /** Moved on by whatever makes a pass under way worthless: a switch turned off, a sign-out, a restored backup. */
    @Volatile private var epoch = 0
    @Volatile private var readAt = 0L
    /** What the account would not take, not tried again while the app lives. */
    private val refused = HashSet<String>()

    private class Outdated : CancellationException("the account or the switches changed")
    private class Refused(message: String) : IllegalStateException(message)

    fun init(context: Context, signedIn: () -> Boolean, session: () -> String?) {
        if (this::prefs.isInitialized) return
        app = context.applicationContext
        this.signedIn = signedIn
        this.session = session
        prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        reload()
        scope.launch {
            LocalPlaylists.awaitLoaded()
            val changed = MutableStateFlow<Set<SyncKind>>(emptySet())
            launch {
                merge(
                    OfflinePlaylists.playlists.drop(1).map { setOf(SyncKind.LIKES) },
                    LocalPlaylists.playlists.drop(1).map { setOf(SyncKind.PLAYLISTS, SyncKind.ALBUMS) },
                    FollowedArtists.items(app).drop(1).map { setOf(SyncKind.ARTISTS) },
                ).collect { kinds -> changed.update { it + kinds } }
            }
            changed.collect { kinds ->
                if (kinds.isEmpty()) return@collect
                delay(SETTLE_MS)
                pass(whole = false, changed.getAndUpdate { emptySet() })
            }
        }
    }

    private fun account(): String? = if (signedIn()) session() else null

    /** Which switches are on for the account signed in now: read again whenever that may have changed. */
    fun reload() {
        if (!this::prefs.isInitialized) return
        val names = account()?.let { prefs.getStringSet("on/$it", null) }.orEmpty()
        _on.value = SyncKind.entries.filterTo(LinkedHashSet()) { it.name in names }
    }

    fun setOn(kind: SyncKind, value: Boolean) = setOn(setOf(kind), value)

    fun setOn(kinds: Set<SyncKind>, value: Boolean) {
        val account = account() ?: return
        reload()
        val next = if (value) _on.value + kinds else _on.value - kinds
        if (next == _on.value) return
        _on.value = next
        synchronized(this) {
            prefs.edit().apply {
                putStringSet("on/$account", next.mapTo(HashSet()) { it.name })
                // Off forgets what both had: on again is a first time again, which only adds.
                if (!value) kinds.forEach { remove(key(account, it)) }
            }.apply()
            if (!value) epoch++
        }
        if (!value && SyncKind.PLAYLISTS in kinds) _questions.value = emptyList()
        if (next.isEmpty()) _status.value = Status.IDLE else scope.launch { pass(whole = true) }
    }

    /** Signed out for good: nothing of any account is kept. */
    fun forget() {
        if (!this::prefs.isInitialized) return
        synchronized(this) {
            epoch++
            prefs.edit().clear().apply()
        }
        _on.value = emptySet()
        _questions.value = emptyList()
        _status.value = Status.IDLE
    }

    /** The library was replaced by a backup's: what it lacks was not taken out by the listener. */
    fun libraryReplaced() {
        if (!this::prefs.isInitialized) return
        synchronized(this) {
            epoch++
            prefs.edit().apply { prefs.all.keys.filter { it.startsWith("base/") }.forEach(::remove) }.apply()
        }
        _questions.value = emptyList()
        readAt = 0
    }

    /** The app is open: reads the account again if it has been a while. */
    suspend fun runIfDue() {
        reload()
        if (_on.value.isEmpty() || System.currentTimeMillis() - readAt < READ_EVERY_MS) return
        withContext(Dispatchers.IO) { pass(whole = true) }
    }

    private fun mayRun() = account() != null && Profiles.mayUseInternet && !Profiles.sourcesBlocked

    /** One go at those of [kinds] that are on. [whole]: the likes are read from the account too, not only sent. */
    private suspend fun pass(whole: Boolean, kinds: Set<SyncKind> = SyncKind.entries.toSet()) = running.withLock {
        val account = account() ?: return@withLock
        if (!mayRun() || _on.value.none { it in kinds }) return@withLock
        val started = epoch
        val run = Run(account) { epoch == started && account() == account && mayRun() }
        if (whole) _status.value = Status.WORKING
        var failed = false
        try {
            Innertube.ensureSessionScope()
            LocalPlaylists.awaitLoaded()
            for (kind in SyncKind.entries) {
                if (kind !in kinds || kind !in _on.value) continue
                run.check()
                try {
                    when (kind) {
                        SyncKind.LIKES -> run.likes(whole)
                        SyncKind.PLAYLISTS -> run.playlists(whole)
                        SyncKind.ALBUMS -> run.albums()
                        SyncKind.ARTISTS -> run.artists()
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    failed = true
                    Log.w(TAG, "$kind not synced: ${e.message}")
                }
            }
            if (whole && !failed) readAt = System.currentTimeMillis()
            if (whole || failed) _status.value = if (failed) Status.FAILED else Status.DONE
        } catch (e: Outdated) {
            _status.value = Status.IDLE
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _status.value = Status.FAILED
            Log.w(TAG, "not synced: ${e.message}")
        }
    }

    private fun key(account: String, kind: SyncKind) = "base/$account/${kind.name}"

    /** A playlist here and the account's one it is. [seen]: the account has listed it, so not listing it means it is gone. */
    @Serializable
    private data class Pair(
        val here: String,
        val there: String,
        val seen: Boolean = false,
        val owned: Boolean? = null,
        val titleHere: String = "",
        val titleThere: String = "",
        val songs: Baseline? = null,
        /** The one here as it was when its songs were last compared, and when that was. */
        val changedAt: Long = 0,
        val comparedAt: Long = 0,
    )

    /** [aside]: playlists the listener chose to keep on one side only, by either's id. */
    @Serializable
    private data class Paired(val pairs: List<Pair> = emptyList(), val aside: Set<String> = emptySet())

    private inline fun <reified T> read(account: String, kind: SyncKind): T? =
        prefs.getString(key(account, kind), null)?.let { text -> runCatching { json.decodeFromString<T>(text) }.getOrNull() }

    /** The listener's answer to a [Question]. */
    fun answer(question: Question, delete: Boolean) {
        _questions.update { it - question }
        scope.launch {
            running.withLock {
                val account = account() ?: return@withLock
                val state = read<Paired>(account, SyncKind.PLAYLISTS) ?: return@withLock
                val pair = state.pairs.firstOrNull { it.here == question.localId && it.there == question.accountId } ?: return@withLock
                if (delete) {
                    if (question.here) {
                        withContext(Dispatchers.Main) { LocalPlaylists.delete(pair.here) }
                    } else {
                        Innertube.ensureSessionScope()
                        val owned = pair.owned ?: YtMusicRepository.wholePlaylist(pair.there).getOrNull()?.owned
                        // One that was only saved is taken out of the library; it is not the account's to delete.
                        val done = if (owned == true) YtMusicRepository.deletePlaylist(pair.there) else YtMusicRepository.setSaved(pair.there, false)
                        if (done.isFailure) {
                            _status.value = Status.FAILED
                            return@withLock
                        }
                    }
                }
                store(account, SyncKind.PLAYLISTS, json.encodeToString(state.copy(pairs = state.pairs - pair, aside = state.aside + pair.here + pair.there)))
            }
        }
    }

    private fun store(account: String, kind: SyncKind, text: String) {
        prefs.edit().putString(key(account, kind), text).apply()
    }

    private class Run(private val account: String, private val current: () -> Boolean) {
        fun check() {
            if (!current()) throw Outdated()
        }

        private fun keep(kind: SyncKind, text: String) = synchronized(YtMusicSync) {
            check()
            store(account, kind, text)
        }

        private fun keep(kind: SyncKind, base: Baseline) = keep(kind, json.encodeToString(base))

        private fun now() = System.currentTimeMillis()

        /**
         * Tells the account of [ids] one by one. What it refuses is left for another day; several refusals in a row
         * stop the pass, and are held against no song.
         */
        private suspend fun send(ids: Collection<String>, tag: String, put: suspend (String) -> Result<Unit>, done: (String) -> Unit) {
            val failing = ArrayList<String>()
            for (id in ids) {
                if ("$tag$id" in refused) continue
                check()
                val result = put(id)
                check()
                if (result.isSuccess) {
                    failing.forEach { refused += "$tag$it" }
                    failing.clear()
                    done(id)
                } else {
                    failing += id
                    if (failing.size >= REFUSALS) throw Refused("${result.exceptionOrNull()?.message}")
                }
                delay(PAUSE_MS)
            }
        }

        /** Sends both ways of [plan] to the account, noting each as it goes through. */
        private suspend fun tell(kind: SyncKind, plan: AccountMerge.Plan, from: Baseline, put: suspend (String, Boolean) -> Result<Unit>) {
            var base = from
            var unsaved = 0
            fun note(next: Baseline) {
                base = next
                if (++unsaved >= 10) {
                    keep(kind, base)
                    unsaved = 0
                }
            }
            try {
                send(plan.removeThere, "$kind-", { put(it, false) }) { note(AccountMerge.removed(base, it, now())) }
                send(plan.addThere, "$kind+", { put(it, true) }) { note(AccountMerge.sent(base, it, now())) }
            } finally {
                if (unsaved > 0 && current()) keep(kind, base)
            }
        }

        suspend fun likes(whole: Boolean) {
            if (!OfflinePlaylists.isReadable) return
            val was = read<Baseline>(account, SyncKind.LIKES)
            fun mine() = OfflinePlaylists.playlists.value.first { it.isLiked }.songs.filter { VIDEO_ID.matches(it.videoId) }
            val plan: AccountMerge.Plan
            var base: Baseline
            if (whole || was == null) {
                val theirs = LinkedHashMap<String, Song>()
                YtMusicSource().likedSongs { page -> check(); page.forEach { t -> t.song?.let { theirs[it.videoId] = it } } }
                check()
                // Taken off here while the account keeps it, from before this was on: it stays off, and stays there.
                val hidden = OfflinePlaylists.hiddenAccountLikes.value - was?.both.orEmpty() - was?.sent?.keys.orEmpty()
                val here = mine().mapTo(LinkedHashSet()) { it.videoId }
                plan = AccountMerge.plan(was, here, theirs.keys - (hidden - here), now())
                base = plan.base
                val fresh = theirs.values.filter { it.videoId in plan.addHere }
                if (plan.removeHere.isNotEmpty() || fresh.isNotEmpty()) {
                    val saved = OfflinePlaylists.applySync { songs ->
                        val have = songs.mapTo(HashSet()) { it.videoId }
                        val left = songs.filterNot { it.videoId in plan.removeHere }
                        val new = fresh.filter { it.videoId !in have }
                        // The first time the account's go under the ones here; after that, what is new there is the newest.
                        if (was == null) left + new else new + left
                    }
                    if (!saved) error("the likes could not be written")
                    withContext(Dispatchers.Main) {
                        plan.removeHere.forEach { LikeState.set(it, LikeStatus.INDIFFERENT) }
                        fresh.forEach { LikeState.set(it.videoId, LikeStatus.LIKE) }
                    }
                    base = base.copy(both = base.both + plan.addHere)
                }
                keep(SyncKind.LIKES, base)
            } else {
                plan = AccountMerge.push(was, mine().mapTo(LinkedHashSet()) { it.videoId })
                base = was
            }
            // The oldest first, so the account lists them in the same order.
            val inOrder = plan.copy(addThere = plan.addThere.reversed().toCollection(LinkedHashSet()))
            tell(SyncKind.LIKES, inOrder, base) { id, liked ->
                YtMusicRepository.rate(id, if (liked) LikeStatus.LIKE else LikeStatus.INDIFFERENT)
                    // It was hidden here for being liked there still, and now it is not.
                    .onSuccess { if (!liked) OfflinePlaylists.showAccountLike(id) }
            }
        }

        suspend fun albums() {
            fun mine() = LocalPlaylists.playlists.value.filter { it.kind == LibraryKind.ALBUM && it.sourceId?.startsWith("MPREb") == true }
            val theirs = YtMusicSource(albumCards = { YtMusicRepository.wholeAlbums() }).albums()
                .filter { it.sourceId.startsWith("MPREb") }.associateBy { it.sourceId }
            check()
            val plan = AccountMerge.plan(read(account, SyncKind.ALBUMS), mine().mapTo(LinkedHashSet()) { it.sourceId!! }, theirs.keys, now())
            var base = plan.base
            keep(SyncKind.ALBUMS, base)
            withContext(Dispatchers.Main) { mine().filter { it.sourceId in plan.removeHere }.forEach { LocalPlaylists.delete(it.id) } }
            val engine = TransferMigrations.engine(app)
            // Each goes in on top of the last: from the bottom of the account's list up.
            for (id in plan.addHere.reversed()) {
                if ("in$id" in refused) continue
                check()
                engine.importCollection(YtMusicSource(), theirs.getValue(id))
                if (LocalPlaylists.bySource(id) != null) {
                    base = base.copy(both = base.both + id)
                    keep(SyncKind.ALBUMS, base)
                } else {
                    refused += "in$id"
                }
                delay(PAUSE_MS)
            }
            tell(SyncKind.ALBUMS, plan, base) { id, saved ->
                YtMusicRepository.releaseLibraryState(id).mapCatching { state ->
                    val release = state ?: error("$id cannot be saved")
                    if (release.saved != saved) YtMusicRepository.setSaved(release.playlistId, saved).getOrThrow()
                }
            }
        }

        suspend fun artists() {
            val rows = FollowedArtists.all(app).filter { it.id.startsWith("UC") }
            val theirs = YtMusicSource(subscriptionCards = { YtMusicRepository.wholeSubscriptions() }).artists()
                .map { it.copy(id = it.id.removePrefix("MPLA")) }.filter { it.id.startsWith("UC") }.associateBy { it.id }
            check()
            // An artist can have two channels, and the account list the other one: the same name is the same artist.
            val alone = rows.filter { it.id !in theirs }.groupBy { it.name.trim().lowercase() }.filterValues { it.size == 1 }
            val mine = rows.mapTo(HashSet()) { it.id }
            // Kept, so that it is still known to be the same one once it is no longer followed here.
            val aliasKey = "base/$account/channels"
            val aliases = prefs.getString(aliasKey, null)?.let { runCatching { json.decodeFromString<Map<String, String>>(it) }.getOrNull() }.orEmpty().toMutableMap()
            val known = LinkedHashMap<String, String>()
            theirs.values.forEach { artist ->
                val same = if (artist.id in mine) null else aliases[artist.id] ?: alone[artist.name.trim().lowercase()]?.single()?.id
                if (same != null) aliases[artist.id] = same
                known.putIfAbsent(same ?: artist.id, artist.id)
            }
            prefs.edit().putString(aliasKey, json.encodeToString<Map<String, String>>(aliases)).apply()
            val plan = AccountMerge.plan(read(account, SyncKind.ARTISTS), mine, known.keys, now())
            keep(SyncKind.ARTISTS, plan.base)
            val follow = plan.addHere.mapNotNull { theirs[known[it]] }.map {
                FollowedArtistEntity(id = it.id, name = it.name, thumb = it.thumbnailUrl, originService = Service.YT_MUSIC.name, originId = it.id)
            }
            if (follow.isNotEmpty() || plan.removeHere.isNotEmpty()) FollowedArtists.applySync(app, follow, plan.removeHere.toList())
            val base = plan.base.copy(both = plan.base.both + plan.addHere)
            keep(SyncKind.ARTISTS, base)
            tell(SyncKind.ARTISTS, plan, base) { id, followed -> YtMusicRepository.setSubscribed(known[id] ?: id, followed) }
        }

        /** A YouTube Music playlist of somebody's, and not one the service makes up as it goes. */
        private fun isPlaylist(id: String) = id.startsWith("PL") || id.startsWith("RDCLAK")

        private fun accountIdOf(list: LocalPlaylist): String? =
            PlaylistOrigin.of(list.sourceId)?.takeIf { it.service == Service.YT_MUSIC }?.remoteId

        suspend fun playlists(whole: Boolean) {
            val listed = YtMusicRepository.wholePlaylistCards().getOrThrow()
            // Liked Music is always among them: nothing at all is a session that no longer reads the account.
            if (listed.isEmpty()) error("the account lists no playlists")
            val cards = YtMusicSource(playlistCards = { Result.success(listed) }).playlists()
                .filter { isPlaylist(it.sourceId) }.associateBy { it.sourceId }
            check()
            fun mine() = LocalPlaylists.playlists.value.filter { list ->
                list.kind == LibraryKind.PLAYLIST && PlaylistOrigin.of(list.sourceId)?.isLikesList != true &&
                    accountIdOf(list)?.let(::isPlaylist) != false
            }
            var state = read<Paired>(account, SyncKind.PLAYLISTS) ?: Paired()
            fun save(next: Paired) {
                keep(SyncKind.PLAYLISTS, json.encodeToString(next))
                state = next
            }
            fun put(pair: Pair) = save(state.copy(pairs = state.pairs.filterNot { it.here == pair.here } + pair))

            val here = mine().associateBy { it.id }
            state = state.copy(pairs = state.pairs.map { if (it.there in cards) it.copy(seen = true) else it })
            val lostHere = state.pairs.filter { it.here !in here }
            // The library is another one now: its lists are brought in again rather than asked about.
            val replaced = AccountMerge.unlikely(lostHere.size, state.pairs.size)
            val settled = state.pairs.filterNot { it.here !in here && (replaced || it.seen && it.there !in cards) }
            save(state.copy(pairs = settled))
            _questions.value = settled.mapNotNull { pair ->
                val list = here[pair.here]
                when {
                    list == null -> Question(cards[pair.there]?.title ?: pair.titleHere, here = false, pair.here, pair.there)
                    pair.seen && pair.there !in cards -> Question(list.title, here = true, pair.here, pair.there)
                    else -> null
                }
            }

            // The ones here that are not in the account yet, or not known to be.
            val links = YtPlaylistSync.links.value
            for (list in here.values) {
                if (list.id in state.aside || state.pairs.any { it.here == list.id }) continue
                check()
                val own = accountIdOf(list)
                val id = own ?: links[list.id]?.takeIf { it in cards }
                if (id != null) {
                    if (id in state.aside || state.pairs.any { it.there == id }) continue
                    if (id !in cards) {
                        if ("list$id" in refused) continue
                        if (YtMusicRepository.setSaved(id, true).isFailure) { refused += "list$id"; continue }
                        delay(PAUSE_MS)
                    }
                    put(Pair(list.id, id, seen = id in cards, titleHere = list.title, titleThere = cards[id]?.title ?: list.title))
                    continue
                }
                val ids = list.songs.mapNotNull { s -> s.videoId.takeIf(VIDEO_ID::matches) }
                // Only files the account could not hold.
                if (ids.isEmpty() && list.songs.isNotEmpty()) continue
                // The same playlist may be there already, from the same transfer or made by hand.
                val alike = cards.values.singleOrNull { card ->
                    card.title.trim().equals(list.title.trim(), ignoreCase = true) && card.sourceId !in state.aside &&
                        state.pairs.none { it.there == card.sourceId } && here.values.none { accountIdOf(it) == card.sourceId }
                }
                if (alike != null) {
                    val there = YtMusicRepository.wholePlaylist(alike.sourceId).getOrThrow()
                    if (there.owned == true && AccountMerge.sameList(ids.toSet(), there.songs.mapTo(HashSet()) { it.videoId })) {
                        YtPlaylistSync.adopt(app, list.id, alike.sourceId)
                        put(Pair(list.id, alike.sourceId, seen = true, owned = true, titleHere = list.title, titleThere = alike.title))
                        continue
                    }
                }
                val made = YtMusicRepository.createPlaylist(list.title, PlaylistPrivacy.PRIVATE).getOrThrow().removePrefix("VL")
                put(Pair(list.id, made, owned = true, titleHere = list.title, titleThere = list.title))
                YtPlaylistSync.adopt(app, list.id, made)
                songs(state.pairs.last(), list, justMade = true, ::put)
                delay(PAUSE_MS)
            }

            // The account's that are not here yet.
            for (card in cards.values.reversed()) {
                if (card.sourceId in state.aside || state.pairs.any { it.there == card.sourceId }) continue
                if (LocalPlaylists.bySource(card.sourceId) != null) continue
                one { bringIn(card, ::put) }
            }

            state.pairs.forEach { pair -> names(pair, here[pair.here] ?: return@forEach, cards[pair.there] ?: return@forEach, ::put) }

            val open = state.pairs.filter { it.here in here && (it.there in cards || !it.seen) }
            val changed = open.filter { it.songs == null || here.getValue(it.here).updatedAt != it.changedAt }
            val turn = if (whole) (open - changed.toSet()).sortedBy { it.comparedAt }.take(PLAYLISTS_AT_ONCE) else emptyList()
            for (pair in changed + turn) {
                val list = LocalPlaylists.get(pair.here) ?: continue
                one { songs(state.pairs.first { it.here == pair.here }, list, justMade = false, ::put) }
            }
            if (failures > 0) error("$failures playlists")
        }

        private var failures = 0

        /** One playlist that cannot be read does not keep the others from it; several do. */
        private suspend fun one(block: suspend () -> Unit) {
            check()
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "a playlist was not synced: ${e.message}")
                if (++failures >= REFUSALS) throw e
            }
            delay(PAUSE_MS)
        }

        private suspend fun bringIn(card: RemoteCollection, put: (Pair) -> Unit) {
            val there = YtMusicRepository.wholePlaylist(card.sourceId).getOrThrow()
            check()
            val ids = there.songs.map { it.videoId }.distinct()
            val made = withContext(Dispatchers.Main) {
                LocalPlaylists.create(card.title, there.songs, card.sourceId, card.thumbnailUrl, ImportedOrigin(ids, now(), card.title))
            }
            put(
                Pair(
                    made.id, card.sourceId, seen = true, owned = there.owned, titleHere = card.title, titleThere = card.title,
                    songs = Baseline(ids.toSet()), changedAt = made.updatedAt, comparedAt = now(),
                ),
            )
        }

        /** A new name on either side goes to the other; the one here wins when both have one. */
        private suspend fun names(pair: Pair, list: LocalPlaylist, card: RemoteCollection, put: (Pair) -> Unit) {
            val changedHere = list.title != pair.titleHere
            val changedThere = card.title != pair.titleThere
            when {
                changedHere && pair.owned == true && list.title != card.title -> {
                    check()
                    if (YtMusicRepository.renamePlaylist(pair.there, list.title).isSuccess) {
                        put(pair.copy(titleHere = list.title, titleThere = list.title))
                    }
                }
                changedThere && !changedHere && list.title != card.title -> {
                    withContext(Dispatchers.Main) { LocalPlaylists.rename(pair.here, card.title) }
                    put(pair.copy(titleHere = card.title, titleThere = card.title))
                }
                changedHere || changedThere -> put(pair.copy(titleHere = list.title, titleThere = card.title))
            }
        }

        /** The songs of one playlist, both ways when it is the account's own; one it only saved is only read. */
        private suspend fun songs(pair: Pair, list: LocalPlaylist, justMade: Boolean, put: (Pair) -> Unit) {
            val there = if (justMade) YtMusicRepository.WholePlaylist(emptyList(), true)
            else YtMusicRepository.wholePlaylist(pair.there).getOrThrow()
            check()
            val owned = there.owned ?: pair.owned
            val mine = list.songs.mapNotNullTo(LinkedHashSet()) { s -> s.videoId.takeIf(VIDEO_ID::matches) }
            val theirs = there.songs.mapTo(LinkedHashSet()) { it.videoId }
            val plan = AccountMerge.plan(pair.songs, mine, theirs, now())
            val fresh = there.songs.filter { it.videoId in plan.addHere }.distinctBy { it.videoId }
            var changedAt = list.updatedAt
            if (fresh.isNotEmpty() || plan.removeHere.isNotEmpty()) {
                val at = now()
                LocalPlaylists.applySync { lists ->
                    lists.map { old ->
                        if (old.id != pair.here) return@map old
                        // Edited since it was compared: that is for the next time, so the date must not say it was seen.
                        changedAt = if (old.updatedAt == list.updatedAt) at else 0
                        val have = old.songs.mapTo(HashSet()) { it.videoId }
                        val new = fresh.filter { it.videoId !in have }
                        old.copy(
                            songs = old.songs.filterNot { it.videoId in plan.removeHere } + new,
                            songsAddedAt = old.songsAddedAt - plan.removeHere + new.associate { it.videoId to at },
                            updatedAt = at,
                        )
                    }
                }
            }
            var base = plan.base.copy(both = plan.base.both + plan.addHere)
            // Until all of it is sent it counts as changed, to be gone on with the next time.
            fun note(done: Boolean) = put(pair.copy(owned = owned, songs = base, changedAt = if (done) changedAt else 0, comparedAt = now()))
            if (owned != true) {
                note(done = true)
                return
            }
            note(done = false)
            val entries = there.songs.filter { it.videoId in plan.removeThere }.mapNotNull { s -> s.setVideoId?.let { it to s.videoId } }
            for (chunk in entries.chunked(CHUNK)) {
                check()
                YtMusicRepository.removeFromPlaylist(pair.there, chunk).getOrThrow()
                chunk.forEach { base = AccountMerge.removed(base, it.second, now()) }
                note(done = false)
                delay(PAUSE_MS)
            }
            val adding = plan.addThere.filter { "song$it" !in refused }
            for (chunk in adding.chunked(CHUNK)) {
                check()
                if (YtMusicRepository.addToPlaylist(pair.there, chunk).isSuccess) {
                    chunk.forEach { base = AccountMerge.sent(base, it, now()) }
                } else {
                    // One song the account will not take refuses them all: without it, the rest go in.
                    send(chunk, "song", { id -> YtMusicRepository.addToPlaylist(pair.there, listOf(id)).map { } }) {
                        base = AccountMerge.sent(base, it, now())
                        note(done = false)
                    }
                }
                note(done = false)
                delay(PAUSE_MS)
            }
            note(done = true)
        }
    }
}
