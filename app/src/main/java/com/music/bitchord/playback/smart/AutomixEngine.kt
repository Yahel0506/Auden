package com.music.bitchord.playback.smart

import android.content.Context
import android.os.Build
import android.os.SystemClock
import android.util.Log
import com.music.bitchord.data.Http
import com.music.bitchord.data.settings.AppSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest
import java.util.zip.ZipInputStream

/**
 * Automix's whole engine, kept out of the APK and fetched once from a GitHub release of its own.
 *
 * The engine is the two ONNX models (Beat This! and the vocal separator), ONNX Runtime's native library and the two
 * native libraries of Automix itself (the analyser and the loop-mix renderer). Together they were more than half of
 * what every download and every update carried, for a feature that is off until the listener turns it on. The APK now
 * holds none of it: switching Automix on asks first (see [AutomixEngineAlert][com.music.bitchord.ui.components.AutomixEngineAlert]),
 * fetches what is missing and only then turns Automix on.
 *
 * What the release holds, and the size and SHA-256 of each file, is pinned in `assets/automix-engine.json`, written by
 * `tools/automix-engine/pack.sh` when the engine is published. A file is only kept if it matches, so a new engine means
 * a new `automix-engine-N` release and an app that knows it.
 *
 *  - **Models**: one file each, the same for every phone. A copy that an earlier version unpacked from its APK into
 *    `filesDir` is the same file and is used where it is, so an update does not fetch it again.
 *  - **Native libraries**: one archive per ABI, unpacked file by file.
 *
 * Every file is kept under `files/automix/store/<first 16 of its SHA-256>/<name>`, not under the engine's version: a new
 * engine release that leaves a model or a library as it was finds it already there and fetches only what changed (the
 * archive of libraries is one download whenever any of its libraries changed). Files no manifest names are removed
 * once the engine is complete.
 *
 * The download belongs to the process, not to the dialog that asked for it: closing the dialog (or leaving the screen)
 * leaves it running, and opening it again shows where it has got to. A download cut short resumes from what it has.
 */
object AutomixEngine {

    class Item(val name: String, val bytes: Long, val sha256: String)
    class Lib(val name: String, val bytes: Long, val sha256: String)
    class Natives(val archive: Item, val libs: List<Lib>)
    class Manifest(val version: Int, val repo: String, val tag: String, val models: List<Item>, val natives: Map<String, Natives>)

    sealed interface State {
        /** Not on this phone, and nothing fetching it. */
        data object Missing : State

        /** Being fetched: [done] of [total] bytes, over every file still missing. */
        data class Downloading(val done: Long, val total: Long) : State {
            val fraction: Float get() = if (total <= 0) 0f else (done.toFloat() / total).coerceIn(0f, 1f)
        }

        /** Everything is here and loads. */
        data object Ready : State

        data class Failed(val reason: String) : State
    }

    private const val TAG = "AutomixEngine"
    private const val MANIFEST_ASSET = "automix-engine.json"

    /** Karaoke's SCNet model is released separately and fetched only on explicit enable. */
    val KARAOKE_MODEL = Item(
        "stems_scnet_q8.onnx",
        26_844_182,
        "2b7ea1b451dc18a4c51d25ffbd4e4b3d4570bd9a1798425ba421f05b29abede5",
    )
    private const val KARAOKE_MODEL_URL =
        "https://github.com/kushagrasinghx/BitChord/releases/download/v1.10.1/model_stems_scnet_q8.onnx"

    private val _state = MutableStateFlow<State>(State.Missing)
    val state: StateFlow<State> = _state.asStateFlow()

    private val _karaokeState = MutableStateFlow<State>(State.Missing)
    val karaokeState: StateFlow<State> = _karaokeState.asStateFlow()

    /**
     * Whether the dialog that offers the download is wanted on screen. Raised by [requestOn], lowered by the dialog's
     * own close. The download does not depend on it.
     */
    private val _offering = MutableStateFlow(false)
    val offering: StateFlow<Boolean> = _offering.asStateFlow()

    /** Whether the listener was turning Automix on when the engine was asked for: it is turned on when the engine arrives. */
    @Volatile private var turnOnWhenReady = false

    private val lock = Any()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null
    private var karaokeJob: Job? = null
    private val downloadMutex = Mutex()

    @Volatile private var filesDir: File? = null
    @Volatile private var manifest: Manifest? = null
    @Volatile private var abi: String? = null

    /** The engine's version, as the release names it, once the manifest is read. */
    val version: String? get() = manifest?.tag?.removePrefix("automix-engine-")

    /** Called once from [com.music.bitchord.BitChordApplication]; reads the manifest and what is already on disk. */
    fun install(context: Context) {
        synchronized(lock) {
            if (filesDir != null) return
            filesDir = context.applicationContext.filesDir
        }
        val read = runCatching {
            context.assets.open(MANIFEST_ASSET).use { parse(it.readBytes().decodeToString()) }
        }.onFailure { Log.w(TAG, "No Automix engine manifest", it) }.getOrNull()
        manifest = read
        abi = read?.let { m -> Build.SUPPORTED_ABIS.firstOrNull { it in m.natives } }
        _supportedState.value = supported
        refresh()
        refreshKaraoke()
        if (_state.value == State.Ready) scope.launch { filesDir?.let(::sweep) }
        // An update from a version that carried the engine: its models are still here but its libraries are not, so
        // Automix would be on and silent. It is turned off until the engine is fetched.
        if (_state.value != State.Ready && AppSettings.smartFadeEnabled.value) AppSettings.setSmartFadeEnabled(false, force = true)
    }

    /** Whether everything is on disk, so [ensureLoaded] can load it. */
    val isReady: Boolean get() = _state.value == State.Ready

    // ---- Asking ----------------------------------------------------------------------------------------------------

    /**
     * The listener asked to turn Automix on. With the engine here this says so; without it the offer is raised, and
     * Automix turns on by itself when the download finishes.
     */
    fun requestOn(): Boolean {
        refresh()
        if (isReady) return true
        turnOnWhenReady = true
        _offering.value = true
        return false
    }

    fun dismissOffer() {
        _offering.value = false
    }

    /** What is left to fetch, in bytes (zero when everything is here), for the dialog's line about size. */
    fun bytesToFetch(): Long = missing().sumOf { it.bytes }

    /** Starts the download of whatever is missing; a second call while one runs changes nothing. */
    fun start() {
        synchronized(lock) {
            val dir = filesDir ?: return
            if (manifest == null || abi == null) {
                _state.value = State.Failed("This phone's processor is not supported")
                return
            }
            if (job?.isActive == true) return
            if (missing().isEmpty() && natives().all(::libPresent)) {
                _state.value = State.Ready
                finished()
                return
            }
            turnOnWhenReady = true
            job = scope.launch { downloadMutex.withLock { fetchMissing(dir) } }
        }
    }

    /** Fetches only Karaoke's model and any shared runtime files it needs. */
    fun downloadKaraoke() {
        synchronized(lock) {
            if (filesDir == null) return
            if (manifest == null || abi == null) {
                _karaokeState.value = State.Failed("This phone's processor is not supported")
                return
            }
            if (karaokeJob?.isActive == true) return
            val dir = filesDir ?: return
            karaokeJob = scope.launch {
                downloadMutex.withLock {
                    if (karaokeModelPath() != null && natives().all(::libPresent)) {
                        runCatching { ensureOnnxLoaded() }
                            .onSuccess { _karaokeState.value = State.Ready }
                            .onFailure {
                                Log.w(TAG, "Karaoke ONNX runtime failed to load", it)
                                _karaokeState.value = State.Failed(it.message ?: it.javaClass.simpleName)
                            }
                    } else {
                        fetchKaraoke(dir)
                    }
                }
            }
        }
    }

    /** Whether this phone's processor has an engine at all; Karaoke and Automix both need it. */
    val supported: Boolean get() = manifest != null && abi != null

    /** [supported] as a flow, set once [install] has read the manifest. */
    private val _supportedState = MutableStateFlow(false)
    val supportedState: StateFlow<Boolean> = _supportedState.asStateFlow()

    /** What Karaoke still has to fetch, in bytes: its model, and the runtime when Automix has not brought it. */
    fun karaokeBytesToFetch(): Long {
        val native = abi?.let { manifest?.natives?.get(it) }
        var bytes = if (karaokeModelPath() == null) KARAOKE_MODEL.bytes else 0L
        if (native != null && !native.libs.all(::libPresent)) bytes += native.archive.bytes
        return bytes
    }

    /** Removes only Karaoke's model, for a phone found too slow to use it; the shared runtime stays. */
    fun deleteKaraoke() {
        synchronized(lock) {
            if (karaokeJob?.isActive == true) return
            val dir = filesDir ?: return
            store(dir).resolve(KARAOKE_MODEL.sha256.take(16)).deleteRecursively()
            _karaokeState.value = State.Missing
        }
    }

    /** Settles Karaoke's state from the disk, unless its download is under way. */
    private fun refreshKaraoke() {
        synchronized(lock) {
            if (karaokeJob?.isActive == true) return
            _karaokeState.value = if (supported && karaokeBytesToFetch() == 0L) State.Ready else State.Missing
        }
    }

    /** Where Karaoke's verified model lives, or null until downloaded. */
    fun karaokeModelPath(): String? {
        val dir = filesDir ?: return null
        val target = fileOf(dir, KARAOKE_MODEL.sha256, KARAOKE_MODEL.name)
        return target.takeIf { it.isFile && it.length() == KARAOKE_MODEL.bytes }?.absolutePath
    }

    /** Stops Karaoke's download under way, keeping what it has fetched so a new one resumes. */
    fun cancelKaraoke() {
        synchronized(lock) {
            karaokeJob?.cancel()
            karaokeJob = null
        }
        refreshKaraoke()
    }

    /** Stops a download under way, keeping what it has fetched so a new one resumes. */
    fun cancel() {
        synchronized(lock) {
            job?.cancel()
            job = null
        }
        turnOnWhenReady = false
        refresh()
    }

    /** Removes the engine from the phone, to free the space. Refused while a download runs. */
    fun delete(): Boolean {
        synchronized(lock) {
            if (job?.isActive == true || karaokeJob?.isActive == true) return false
            val dir = filesDir ?: return true
            File(dir, "automix").deleteRecursively()
            manifest?.models?.forEach { File(dir, it.name).delete() }
            _karaokeState.value = State.Missing
        }
        AppSettings.setSmartFadeEnabled(false, force = true)
        refresh()
        return true
    }

    // ---- Disk ------------------------------------------------------------------------------------------------------

    private fun store(dir: File) = File(dir, "automix/store")

    private fun fileOf(dir: File, sha256: String, name: String) = File(store(dir), "${sha256.take(16)}/$name")

    /** Where a model is, if it is here: the engine's store, or where an earlier version unpacked it from its APK. */
    fun modelPath(name: String): String? {
        val dir = filesDir ?: return null
        val item = manifest?.models?.firstOrNull { it.name == name } ?: return null
        return listOf(fileOf(dir, item.sha256, name), File(dir, name)).firstOrNull { it.length() == item.bytes }?.absolutePath
    }

    private fun natives(): List<Lib> = abi?.let { manifest?.natives?.get(it)?.libs }.orEmpty()

    private fun libFile(lib: Lib): File? = filesDir?.let { fileOf(it, lib.sha256, lib.name) }

    private fun libPresent(lib: Lib): Boolean = libFile(lib)?.length() == lib.bytes

    /** The files still to fetch: the models not on disk and the archive of libraries when any library is not. */
    private fun missing(): List<Item> {
        val m = manifest ?: return emptyList()
        val out = ArrayList<Item>()
        m.models.filter { modelPath(it.name) == null }.forEach(out::add)
        val native = abi?.let { m.natives[it] }
        if (native != null && !native.libs.all(::libPresent)) out += native.archive
        return out
    }

    /** Settles the state from the disk, unless a download is under way. */
    private fun refresh() {
        synchronized(lock) {
            if (job?.isActive == true) return
            val m = manifest
            _state.value = when {
                m == null || abi == null -> State.Missing
                missing().isEmpty() -> State.Ready
                else -> State.Missing
            }
        }
    }

    /** Removes what no file of the current manifest is: the files of an older engine, and leftovers of a cut download. */
    private fun sweep(dir: File) {
        val m = manifest ?: return
        val keep = HashSet<String>()
        m.models.forEach { keep += it.sha256.take(16) }
        keep += KARAOKE_MODEL.sha256.take(16)
        natives().forEach { keep += it.sha256.take(16) }
        store(dir).listFiles()?.forEach { if (it.name !in keep) it.deleteRecursively() }
        File(dir, "automix").listFiles()?.forEach { if (it.name.startsWith("v") && it.isDirectory) it.deleteRecursively() }
        // A model an older version unpacked from its APK is in the store now, or is the file in use; the old retired one goes.
    }

    // ---- Loading ---------------------------------------------------------------------------------------------------

    private val loadedLibs = HashSet<String>()

    /**
     * Loads a library of the engine by its file name, once. ONNX Runtime's own library is loaded before anything of
     * ONNX Runtime is touched: the small JNI library that stays in the APK finds it already loaded.
     */
    @Synchronized
    fun load(libName: String): Boolean {
        if (libName in loadedLibs) return true
        val lib = natives().firstOrNull { it.name == libName } ?: return false
        val file = libFile(lib)?.takeIf { it.isFile } ?: return false
        return runCatching { System.load(file.absolutePath) }
            .onFailure { Log.w(TAG, "Could not load $libName", it) }
            .isSuccess
            .also { if (it) loadedLibs += libName }
    }

    /** Loads ONNX Runtime's library; throws when the engine is not here, which the trackers answer with no model. */
    fun ensureOnnxLoaded() {
        check(load("libonnxruntime.so")) { "The Automix engine is not installed" }
    }

    // ---- Downloading -----------------------------------------------------------------------------------------------

    private fun urlOf(item: Item): String {
        val m = manifest!!
        return "https://github.com/${m.repo}/releases/download/${m.tag}/${item.name}"
    }

    private suspend fun fetchMissing(dir: File) {
        val todo = missing()
        val total = todo.sumOf { it.bytes }
        var before = 0L
        _state.value = State.Downloading(0, total)
        try {
            val folder = File(dir, "automix").apply { mkdirs() }
            for (item in todo) {
                val isArchive = manifest!!.natives.values.any { it.archive.name == item.name }
                val target = if (isArchive) File(folder, item.name) else fileOf(dir, item.sha256, item.name).also { it.parentFile?.mkdirs() }
                fetch(item, target) { read -> _state.value = State.Downloading(before + read, total) }
                before += item.bytes
                if (isArchive) unpack(dir, target, manifest!!.natives.getValue(abi!!))
            }
            sweep(dir)
            _state.value = State.Ready
            Log.i(TAG, "Automix engine ready")
            finished()
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Automix engine download failed", e)
            _state.value = State.Failed(e.message ?: e.javaClass.simpleName)
        }
    }

    private suspend fun fetchKaraoke(dir: File) {
        val native = abi?.let { manifest?.natives?.get(it) }
            ?: run {
                _karaokeState.value = State.Failed("This phone's processor is not supported")
                return
            }
        val needsArchive = !native.libs.all(::libPresent)
        val total = KARAOKE_MODEL.bytes + if (needsArchive) native.archive.bytes else 0L
        var before = 0L
        _karaokeState.value = State.Downloading(0, total)
        try {
            val directory = File(dir, "automix").apply { mkdirs() }
            if (needsArchive) {
                val archive = File(directory, native.archive.name)
                fetch(native.archive, archive) { read ->
                    _karaokeState.value = State.Downloading(before + read, total)
                }
                before += native.archive.bytes
                unpack(dir, archive, native)
            }
            if (karaokeModelPath() == null) {
                val target = fileOf(dir, KARAOKE_MODEL.sha256, KARAOKE_MODEL.name)
                    .also { it.parentFile?.mkdirs() }
                fetch(KARAOKE_MODEL, target, KARAOKE_MODEL_URL) { read ->
                    _karaokeState.value = State.Downloading(before + read, total)
                }
            }
            sweep(dir)
            ensureOnnxLoaded()
            _karaokeState.value = State.Ready
            Log.i(TAG, "Karaoke model and shared runtime ready")
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            // A download cancelled mid-read surfaces as an IOException: that is the listener's choice, not a failure.
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Karaoke model download failed", e)
            _karaokeState.value = State.Failed(e.message ?: e.javaClass.simpleName)
        }
    }

    /** Resumes from `.part` if there is one, and keeps the file only if it is the size and hash the manifest pins. */
    private suspend fun fetch(item: Item, target: File, url: String = urlOf(item), progress: (Long) -> Unit) {
        val part = File(target.parentFile, item.name + ".part")
        val digest = MessageDigest.getInstance("SHA-256")
        var have = 0L
        if (part.isFile && part.length() in 1 until item.bytes) {
            part.inputStream().use { input ->
                have += copyChecked(input, null) { buffer, n -> digest.update(buffer, 0, n) }
            }
        } else {
            part.delete()
        }
        if (have < item.bytes) {
            val builder = Request.Builder().url(url)
            if (have > 0) builder.header("Range", "bytes=$have-")
            val call = Http.client.newCall(builder.build())
            // A blocking read does not see the job cancelled: the call is cancelled with it, which ends the read at
            // once and so lets go of downloadMutex for Automix's own download.
            cancellingWith(call::cancel) {
                    call.execute().use { response ->
                        if (!response.isSuccessful) throw IOException("HTTP ${response.code} for ${item.name}")
                        val resumed = have > 0 && response.code == 206
                        if (have > 0 && !resumed) {
                            // The server sent the whole file again: start the hash over.
                            digest.reset()
                            have = 0
                        }
                        val body = response.body ?: throw IOException("Empty body for ${item.name}")
                        var read = have
                        var lastReport = SystemClock.elapsedRealtime()
                        // The .part file stays as it is when cancelled, for the next download to resume from.
                        java.io.FileOutputStream(part, resumed).use { output ->
                            body.byteStream().use { input ->
                                copyChecked(input, output) { buffer, n ->
                                    digest.update(buffer, 0, n)
                                    read += n
                                    if (read > item.bytes) throw IOException("${item.name} is larger than expected")
                                    val now = SystemClock.elapsedRealtime()
                                    if (now - lastReport >= 150) {
                                        lastReport = now
                                        progress(read)
                                    }
                                }
                            }
                        }
                        have = read
                    }
            }
        }
        val hash = digest.digest().joinToString("") { "%02x".format(it) }
        if (have != item.bytes || !hash.equals(item.sha256, ignoreCase = true)) {
            part.delete()
            throw IOException("${item.name} failed verification")
        }
        target.delete()
        if (!part.renameTo(target)) {
            part.delete()
            throw IOException("Could not move ${item.name} into place")
        }
        progress(item.bytes)
    }

    /** Unpacks the archive's libraries, and only those the manifest names, each into the store by its hash. */
    private suspend fun unpack(dir: File, archive: File, natives: Natives) {
        try {
            ZipInputStream(archive.inputStream().buffered()).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    val lib = natives.libs.firstOrNull { it.name == entry.name } ?: continue
                    val target = fileOf(dir, lib.sha256, lib.name)
                    target.parentFile?.mkdirs()
                    val part = File(target.parentFile, lib.name + ".part")
                    val digest = MessageDigest.getInstance("SHA-256")
                    part.outputStream().use { out ->
                        copyChecked(zip, out) { buffer, n -> digest.update(buffer, 0, n) }
                    }
                    val hash = digest.digest().joinToString("") { "%02x".format(it) }
                    if (part.length() != lib.bytes || !hash.equals(lib.sha256, ignoreCase = true)) {
                        part.delete()
                        throw IOException("${lib.name} failed verification")
                    }
                    target.delete()
                    if (!part.renameTo(target)) throw IOException("Could not move ${lib.name} into place")
                }
            }
            if (!natives.libs.all(::libPresent)) throw IOException("The engine archive is missing a library")
        } finally {
            archive.delete()
        }
    }

    /** The engine has arrived: turn Automix on if that is what the listener was doing, and let the offer go. */
    private fun finished() {
        if (turnOnWhenReady) AppSettings.setSmartFadeEnabled(true, force = true)
        turnOnWhenReady = false
    }

    // ---- Manifest --------------------------------------------------------------------------------------------------

    internal fun parse(text: String): Manifest {
        val root = Json.parseToJsonElement(text).jsonObject
        fun item(o: JsonObject) = Item(o["name"]!!.jsonPrimitive.content, o["bytes"]!!.jsonPrimitive.long, o["sha256"]!!.jsonPrimitive.content)
        val natives = root["natives"]!!.jsonObject.mapValues { (_, value) ->
            val o = value.jsonObject
            Natives(
                archive = item(o["archive"]!!.jsonObject),
                libs = o["libs"]!!.jsonArray.map { Lib(it.jsonObject["name"]!!.jsonPrimitive.content, it.jsonObject["bytes"]!!.jsonPrimitive.long, it.jsonObject["sha256"]!!.jsonPrimitive.content) },
            )
        }
        return Manifest(
            version = root["version"]!!.jsonPrimitive.content.toInt(),
            repo = root["repo"]!!.jsonPrimitive.content,
            tag = root["tag"]!!.jsonPrimitive.content,
            models = root["models"]!!.jsonArray.map { item(it.jsonObject) },
            natives = natives,
        )
    }

    /** Stops everything; for tests. */
    internal fun shutdown() {
        scope.cancel()
    }
}

/**
 * Copies [input] to [output] (when there is one) in chunks, telling [onChunk] about each, and stops with a
 * CancellationException at the first chunk after the caller's job is cancelled. Returns the bytes copied.
 */
internal suspend fun copyChecked(
    input: InputStream,
    output: OutputStream?,
    onChunk: (buffer: ByteArray, count: Int) -> Unit,
): Long {
    val buffer = ByteArray(64 * 1024)
    var total = 0L
    while (true) {
        currentCoroutineContext().ensureActive()
        val n = input.read(buffer)
        if (n < 0) break
        output?.write(buffer, 0, n)
        onChunk(buffer, n)
        total += n
    }
    return total
}

/**
 * Runs the blocking [block] and calls [cancel] when the caller's job is cancelled, on whatever path: before [block]
 * starts, during it, or while it is blocked. The watcher starts undispatched, so it is registered even when the job
 * is already cancelled; [cancel] also runs once [block] is over, which is harmless for a finished call.
 */
internal suspend fun <T> cancellingWith(cancel: () -> Unit, block: suspend () -> T): T = coroutineScope {
    val watcher = launch(start = CoroutineStart.UNDISPATCHED) {
        try { awaitCancellation() } finally { cancel() }
    }
    try {
        currentCoroutineContext().ensureActive()
        block()
    } finally {
        watcher.cancel()
    }
}
