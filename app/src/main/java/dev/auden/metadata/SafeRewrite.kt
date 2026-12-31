package dev.auden.metadata

import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.RandomAccessFile
import java.nio.channels.FileChannel
import java.nio.file.StandardOpenOption
import java.security.MessageDigest

/** A file of the listener's that is about to be rewritten: a MediaStore item, a document or a plain path. */
interface RewriteTarget {
    /** Tells this file from others, across runs of the app. */
    val id: String

    fun open(): InputStream

    /** Makes the content exactly that of [from]. */
    fun overwrite(from: File)
}

/** The new file could not be put in place and the original could not be written back; the copy is kept. */
class FileLeftDamaged(cause: Throwable) : Exception("the original is kept by the app and will be written back", cause)

/**
 * Replaces the content of a listener's file without ever leaving it half written.
 *
 * The new file is built from a copy of the original in [workDir] and checked before the original is touched. A
 * MediaStore item cannot be swapped by a rename, so the last step overwrites it; a journal beside the copy of the
 * original lets [recover] put it back if the app dies, the power goes or the write fails in the middle. The copies
 * and the journal are on the disk itself before the first byte of the listener's file is overwritten.
 *
 * @param toDisk forces a file, or a folder's list of names, out of the system's memory.
 */
class SafeRewrite(private val workDir: File, private val toDisk: (File) -> Unit = ::forceToDisk) {

    /**
     * @param build writes the new file into its second argument from the original in its first.
     * @param check throws when the new file is not fit to replace the original.
     * @return what [build] returned.
     */
    fun <T> run(
        target: RewriteTarget,
        build: (original: File, edited: File) -> T,
        check: (original: File, edited: File) -> Unit,
    ): T {
        workDir.mkdirs()
        recover(target)
        val files = Files(target)
        var keep = false
        try {
            target.open().use { input -> files.original.outputStream().use { input.copyTo(it) } }
            val needed = files.original.length() * 2 + SPARE_BYTES
            check(workDir.usableSpace == 0L || workDir.usableSpace > needed) { "not enough free space" }
            val result = build(files.original, files.edited)
            check(files.original, files.edited)

            val before = sha256(files.original)
            val after = sha256(files.edited)
            toDisk(files.original)
            toDisk(files.edited)
            files.journal.writeText("$before\n$after\n${target.id}")
            toDisk(files.journal)
            // Their names too, and the folder's own if it is new. Not every filesystem lets a folder be forced.
            runCatching { toDisk(workDir) }
            runCatching { workDir.parentFile?.let(toDisk) }
            try {
                target.overwrite(files.edited)
                check(sha256(target) == after) { "the file did not come out as written" }
            } catch (failure: Throwable) {
                try {
                    target.overwrite(files.original)
                    check(sha256(target) == before) { "the original did not come back as it was" }
                } catch (second: Throwable) {
                    keep = true
                    throw FileLeftDamaged(second)
                }
                throw failure
            }
            return result
        } finally {
            if (!keep) files.delete()
        }
    }

    /** The [RewriteTarget.id] of every file a rewrite was cut off in. */
    fun pending(): List<String> = workDir.listFiles { file -> file.name.endsWith(".journal") }.orEmpty()
        .mapNotNull { it.readText().lines().getOrNull(2)?.takeIf(String::isNotEmpty) }

    /**
     * Writes the original back if an earlier rewrite left [target] torn. True when it did. A file that is whole,
     * old or new, or that something else has changed since, is left alone. Keeps the copy, and throws, when the
     * file cannot be read or written now.
     */
    fun recover(target: RewriteTarget): Boolean {
        val files = Files(target)
        if (!files.journal.isFile) {
            // Without a journal the original was never touched; these are only leftovers.
            files.delete()
            return false
        }
        val before = files.journal.readText().lineSequence().first()
        if (!files.original.isFile || !files.edited.isFile || sha256(files.original) != before) {
            files.delete()
            return false
        }
        target.open().use { input -> files.current.outputStream().use { input.copyTo(it) } }
        val torn = !same(files.current, files.original) && !same(files.current, files.edited) &&
            (tornBetween(files.current, files.edited, files.original) ||
                tornBetween(files.current, files.original, files.edited) ||
                piecesOf(files.current, files.original, files.edited))
        if (torn) {
            target.overwrite(files.original)
            check(sha256(target) == before) { "the original did not come back as it was" }
        }
        files.delete()
        return torn
    }

    private fun same(a: File, b: File): Boolean = a.length() == b.length() && sha256(a) == sha256(b)

    /**
     * Whether [current] is what a write of [writing] over [over], cut off part way, leaves: the start of the one
     * and, where the writing had not reached, the rest of the other.
     */
    private fun tornBetween(current: File, writing: File, over: File): Boolean {
        var reached = 0L
        current.inputStream().buffered().use { a ->
            writing.inputStream().buffered().use { b ->
                while (true) {
                    val x = a.read()
                    if (x < 0 || x != b.read()) break
                    reached++
                }
            }
        }
        if (reached == current.length()) return true
        if (current.length() != over.length()) return false
        current.inputStream().buffered().use { a ->
            over.inputStream().buffered().use { b ->
                var at = 0L
                while (true) {
                    val x = a.read()
                    if (x < 0) return true
                    if (x != b.read() && at >= reached) return false
                    at++
                }
            }
        }
    }

    /**
     * Whether [current] is what a power cut leaves of a write: the disk takes the blocks in no particular order, so
     * each one is the old file's, the new file's, or empty because neither had got there.
     */
    private fun piecesOf(current: File, old: File, new: File): Boolean {
        if (current.length() > maxOf(old.length(), new.length())) return false
        RandomAccessFile(current, "r").use { c ->
            RandomAccessFile(old, "r").use { a ->
                RandomAccessFile(new, "r").use { b ->
                    var at = 0L
                    while (at < c.length()) {
                        val block = ByteArray(minOf(BLOCK.toLong(), c.length() - at).toInt()).also(c::readFully)
                        fun same(other: RandomAccessFile): Boolean {
                            if (at + block.size > other.length()) return false
                            other.seek(at)
                            return ByteArray(block.size).also(other::readFully).contentEquals(block)
                        }
                        if (!same(a) && !same(b) && block.any { it.toInt() != 0 }) return false
                        at += block.size
                    }
                }
            }
        }
        return true
    }

    private inner class Files(target: RewriteTarget) {
        private val name = hex(MessageDigest.getInstance("SHA-256").digest(target.id.toByteArray())).take(32)
        val original = File(workDir, "$name.original")
        val edited = File(workDir, "$name.edited")
        val journal = File(workDir, "$name.journal")
        val current = File(workDir, "$name.current")

        fun delete() {
            journal.delete()
            edited.delete()
            original.delete()
            current.delete()
        }
    }

    private fun sha256(file: File): String = FileInputStream(file).use(::sha256)

    private fun sha256(target: RewriteTarget): String = target.open().use(::sha256)

    private fun sha256(input: InputStream): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(64 * 1024)
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            digest.update(buffer, 0, read)
        }
        return hex(digest.digest())
    }

    private fun hex(bytes: ByteArray) = bytes.joinToString("") { "%02x".format(it.toInt() and 0xFF) }

    private companion object {
        const val SPARE_BYTES = 8L * 1024 * 1024
        const val BLOCK = 4096
    }
}

private fun forceToDisk(file: File) {
    FileChannel.open(file.toPath(), StandardOpenOption.READ).use { it.force(true) }
}

/**
 * Writes [from] over [channel] from the start and only then cuts what is left over, so a player reading the file
 * never sees it shorter than it is going to be.
 */
internal fun overwriteInPlace(channel: FileChannel, from: File) {
    FileInputStream(from).use { input ->
        val source = input.channel
        var at = 0L
        channel.position(0)
        while (at < source.size()) at += source.transferTo(at, source.size() - at, channel)
        channel.truncate(source.size())
        channel.force(false)
    }
}

/** A plain file. */
class PlainFileTarget(private val file: File) : RewriteTarget {
    override val id: String get() = file.toURI().toString()
    override fun open(): InputStream = FileInputStream(file)
    override fun overwrite(from: File) {
        // Opened for writing without being emptied first.
        RandomAccessFile(file, "rw").use { overwriteInPlace(it.channel, from) }
    }
}
