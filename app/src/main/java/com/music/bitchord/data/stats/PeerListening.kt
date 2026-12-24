package com.music.bitchord.data.stats

import android.content.Context
import android.util.Log
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.security.MessageDigest
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

/**
 * The listening of this account's *other* devices, as last downloaded.
 *
 * Kept apart from [ListeningStats]' own folder on purpose, and never written
 * into it: a phone's own months are the only thing it uploads, so anything
 * folded in from another phone would go back up as this one's and be counted
 * twice by everybody. Here each device has a folder of its own, its months are
 * *replaced* whenever a newer copy comes down, and the Replay adds them in only
 * when it is read. Downloading the same month twice therefore changes nothing,
 * and the order devices sync in doesn't matter.
 *
 * ```
 * files/listening-peers/<deviceId>/index.json   — name, and each month's Drive checksum
 * files/listening-peers/<deviceId>/2026-11.json — that device's month, as it uploaded it
 * ```
 */
object PeerListening {

    /** What is held for one other device. */
    @Serializable
    data class Peer(
        val deviceId: String,
        val name: String = "",
        /** When that device last synced, from its manifest. */
        val updatedAt: Long = 0L,
        /** Month → Drive's md5 of the copy held here, to skip unchanged ones. */
        val months: Map<String, String> = emptyMap(),
    )

    private const val DIRECTORY = "listening-peers"
    private const val INDEX = "index.json"
    private const val TAG = "BitChordPeers"

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private lateinit var root: File
    private val lock = Any()

    fun init(context: Context) {
        root = File(context.filesDir, DIRECTORY)
        LinkedListening.init(context)
    }

    private val ready: Boolean get() = this::root.isInitialized

    /** Every other device with anything held, as last synced. */
    fun peers(): List<Peer> = synchronized(lock) {
        if (!ready) return emptyList()
        root.listFiles()?.filter { it.isDirectory }?.mapNotNull { readIndex(it) }.orEmpty()
    }

    /** Every month any other device, through Drive or a link, has listening in. */
    fun months(): Set<YearMonth> = peers()
        .flatMap { it.months.keys }
        .mapNotNull { runCatching { YearMonth.parse(it) }.getOrNull() }
        .toSet() + LinkedListening.months()

    /** Each other device's copy of [month], for adding into a Replay. */
    fun buckets(month: String): List<StoredBucket> = driveBuckets(month) + LinkedListening.buckets(month)

    private fun driveBuckets(month: String): List<StoredBucket> = synchronized(lock) {
        if (!ready) return emptyList()
        root.listFiles()?.filter { it.isDirectory }?.mapNotNull { dir ->
            val file = File(dir, "$month.json")
            if (!file.exists()) return@mapNotNull null
            runCatching { BucketMath.decode(file.readBytes()) }
                .onFailure { Log.w(TAG, "Discarding unreadable ${dir.name}/$month", it) }
                .getOrNull()
        }.orEmpty()
    }

    /**
     * Replaces [deviceId]'s copy of [month] with [bytes] (a month as
     * [BucketMath.canonicalBytes] wrote it) and records [md5] against it.
     * Written aside and renamed, so a kill mid-write leaves the old copy.
     */
    fun putMonth(deviceId: String, name: String, updatedAt: Long, month: String, bytes: ByteArray, md5: String) {
        synchronized(lock) {
            val dir = dir(deviceId)
            val file = File(dir, "$month.json")
            val temporary = File(dir, "$month.json.tmp")
            temporary.writeBytes(bytes)
            if (!temporary.renameTo(file)) {
                file.delete()
                temporary.renameTo(file)
            }
            val index = readIndex(dir) ?: Peer(deviceId)
            writeIndex(dir, index.copy(name = name, updatedAt = updatedAt, months = index.months + (month to md5)))
        }
    }

    /** Records [deviceId]'s name and sync time without touching its months. */
    fun touch(deviceId: String, name: String, updatedAt: Long) {
        synchronized(lock) {
            val dir = dir(deviceId)
            val index = readIndex(dir) ?: Peer(deviceId)
            writeIndex(dir, index.copy(name = name, updatedAt = updatedAt))
        }
    }

    /** Drops [month] of [deviceId]: it no longer has it either. */
    fun removeMonth(deviceId: String, month: String) {
        synchronized(lock) {
            if (!ready) return
            val dir = File(root, deviceId)
            File(dir, "$month.json").delete()
            readIndex(dir)?.let { writeIndex(dir, it.copy(months = it.months - month)) }
        }
    }

    /** Forgets [deviceId] entirely — removed from Drive, or now this phone. */
    fun removeDevice(deviceId: String) {
        synchronized(lock) {
            if (ready) File(root, deviceId).deleteRecursively()
        }
    }

    /** Forgets every other device, as disconnecting from Drive does. */
    fun clear() {
        synchronized(lock) {
            if (ready) root.deleteRecursively()
        }
    }

    private fun dir(deviceId: String): File {
        require(deviceId.isNotBlank() && deviceId.none { it == '/' || it == '\\' || it == '.' }) {
            "Not a device id: $deviceId"
        }
        return File(root, deviceId).apply { mkdirs() }
    }

    private fun readIndex(dir: File): Peer? {
        val file = File(dir, INDEX)
        if (!file.exists()) return null
        return runCatching { json.decodeFromString(Peer.serializer(), file.readText()) }.getOrNull()
    }

    private fun writeIndex(dir: File, peer: Peer) {
        File(dir, INDEX).writeText(json.encodeToString(Peer.serializer(), peer))
    }
}

/**
 * The listening of the linked devices (CONNECT_LINK.md): each device's months, replaced whole by a newer copy and
 * added into the Replay only when it is read, like Drive's peers above. Apart from them because disconnecting Drive
 * must not clear these, and apart from [ListeningStats]' own months because those are all this phone sends as its own.
 *
 * ```
 * files/listening-linked/<hash of the device id>/2026-11.json
 * ```
 */
object LinkedListening {
    private const val DIRECTORY = "listening-linked"
    private const val TAG = "BitChordPeers"
    private val MONTH_FILE = Regex("^(\\d{4}-\\d{2})\\.json$")

    private const val RESTORE_FILE = "listening-restore.json"

    private val json = Json { ignoreUnknownKeys = true }

    private lateinit var root: File
    private lateinit var marker: File
    private val lock = Any()

    fun init(context: Context) = init(context.filesDir)

    internal fun init(files: File) {
        root = File(files, DIRECTORY)
        marker = File(files, RESTORE_FILE)
    }

    /** This phone's own months, to take a restored share out of. Replaced in tests. */
    internal var ownMonth: (String, (StoredBucket) -> StoredBucket) -> Unit = ListeningStats::adjustMonth

    /**
     * What the last restore brought back, kept so that a device's month arriving for the first time is taken out
     * of it (see [BucketMath.takeOut]): once for each device and month. Not in backups.
     */
    @Serializable
    private data class Restore(
        val exportedAt: String,
        val months: Set<String>,
        val done: Set<String> = emptySet(),
    )

    /** [months] without what each linked device's held share already has of them; see [BucketMath.takeOut]. */
    fun withoutHeld(months: List<StoredBucket>, exportedAt: LocalDate): List<StoredBucket> = months.map { month ->
        buckets(month.month).fold(month) { own, share -> BucketMath.takeOut(own, share, exportedAt) }
    }

    /** A restore brought these months, from a file written at [exportedAt]. Replaces what the one before left. */
    fun restored(exportedAt: String, months: Collection<String>) {
        synchronized(lock) {
            if (this::marker.isInitialized) writeRestore(Restore(exportedAt, months.toSet()))
        }
    }

    /** The day a file's `exportedAt` falls on here; null when it says none. */
    fun exportDay(exportedAt: String): LocalDate? =
        runCatching { Instant.parse(exportedAt).atZone(ZoneId.systemDefault()).toLocalDate() }.getOrNull()

    private fun readRestore(): Restore? =
        marker.takeIf { it.exists() }?.let { runCatching { json.decodeFromString(Restore.serializer(), it.readText()) }.getOrNull() }

    private fun writeRestore(restore: Restore) {
        val temporary = File(marker.path + ".tmp")
        temporary.writeText(json.encodeToString(Restore.serializer(), restore))
        if (!temporary.renameTo(marker)) {
            marker.delete()
            check(temporary.renameTo(marker)) { "Could not note the restore" }
        }
    }

    /** Nothing is held of this device's month yet: what of it a restore already brought is taken out of our own. */
    private fun arrived(device: String, month: String, share: StoredBucket) {
        val restore = readRestore() ?: return
        val key = "${folder(device)}/$month"
        val day = exportDay(restore.exportedAt) ?: return
        if (month !in restore.months || key in restore.done) return
        ownMonth(month) { BucketMath.takeOut(it, share, day) }
        writeRestore(restore.copy(done = restore.done + key))
    }

    /** Replaces what is held of [device]'s [month]. Written aside and renamed. Throws when it cannot be written. */
    fun put(device: String, month: String, bucket: StoredBucket) {
        synchronized(lock) {
            check(this::root.isInitialized) { "Listening not opened yet" }
            val key = YearMonth.parse(month).toString()
            val dir = File(root, folder(device)).apply { mkdirs() }
            val file = File(dir, "$key.json")
            if (!file.exists()) arrived(device, key, bucket)
            val temporary = File(dir, "$key.json.tmp")
            temporary.writeBytes(BucketMath.canonicalBytes(bucket))
            if (!temporary.renameTo(file)) {
                file.delete()
                check(temporary.renameTo(file)) { "Could not write linked month $key" }
            }
        }
    }

    fun months(): Set<YearMonth> = synchronized(lock) {
        if (!this::root.isInitialized) return emptySet()
        root.listFiles()?.flatMap { dir ->
            dir.list()?.mapNotNull { name ->
                MONTH_FILE.matchEntire(name)?.let { runCatching { YearMonth.parse(it.groupValues[1]) }.getOrNull() }
            }.orEmpty()
        }.orEmpty().toSet()
    }

    fun buckets(month: String): List<StoredBucket> = synchronized(lock) {
        if (!this::root.isInitialized) return emptyList()
        root.listFiles()?.filter { it.isDirectory }?.mapNotNull { dir ->
            val file = File(dir, "$month.json")
            if (!file.exists()) return@mapNotNull null
            runCatching { BucketMath.decode(file.readBytes()) }
                .onFailure { Log.w(TAG, "Unreadable linked month $month", it) }
                .getOrNull()
        }.orEmpty()
    }

    /** The device id is another device's to choose, so only its hash ever names a folder. */
    private fun folder(device: String): String =
        MessageDigest.getInstance("SHA-256").digest(device.toByteArray()).joinToString("") { "%02x".format(it) }
}
