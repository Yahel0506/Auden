package dev.auden.metadata

import java.io.File
import java.io.IOException
import java.io.InputStream
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** Whatever goes wrong, the listener's file is either the new one or exactly the one they had. */
class SafeRewriteTest {

    @get:Rule val folder = TemporaryFolder()

    private val original = ByteArray(100_000) { (it * 13).toByte() }
    private val edited = "tags".toByteArray() + original

    private val file by lazy { folder.newFile("song.flac").apply { writeBytes(original) } }
    private val work by lazy { folder.newFolder("work") }

    private fun rewrite(
        target: RewriteTarget = PlainFileTarget(file),
        build: (File, File) -> Unit = { _, out -> out.writeBytes(edited) },
        check: (File, File) -> Unit = { _, _ -> },
    ) = SafeRewrite(work).run(target, build, check)

    private fun assertNothingKept() = assertTrue(work.listFiles().orEmpty().toList().toString(), work.listFiles().orEmpty().isEmpty())

    @Test
    fun `the new file replaces the old one and nothing is left behind`() {
        rewrite()

        assertArrayEquals(edited, file.readBytes())
        assertNothingKept()
    }

    @Test
    fun `a shorter file is cut to length`() {
        rewrite(build = { _, out -> out.writeBytes(original.copyOf(10)) })

        assertArrayEquals(original.copyOf(10), file.readBytes())
    }

    @Test
    fun `a failed build or check leaves the original`() {
        assertThrows(IOException::class.java) { rewrite(build = { _, _ -> throw IOException("no") }) }
        assertThrows(IllegalStateException::class.java) { rewrite(check = { _, _ -> error("not audio") }) }

        assertArrayEquals(original, file.readBytes())
        assertNothingKept()
    }

    /** Writes half of what it is given and fails, [failures] times over. */
    private inner class Breaking(var failures: Int) : RewriteTarget {
        override val id = "breaking"
        override fun open(): InputStream = file.inputStream()
        override fun overwrite(from: File) {
            if (failures > 0) {
                failures--
                file.writeBytes(from.readBytes().let { it.copyOf(it.size / 2) })
                throw IOException("disk gone")
            }
            file.writeBytes(from.readBytes())
        }
    }

    @Test
    fun `a write that fails half way is undone`() {
        assertThrows(IOException::class.java) { rewrite(Breaking(failures = 1)) }

        assertArrayEquals(original, file.readBytes())
        assertNothingKept()
    }

    @Test
    fun `a write that silently comes out wrong is undone`() {
        var writes = 0
        val target = object : RewriteTarget {
            override val id = "lying"
            override fun open(): InputStream = file.inputStream()
            override fun overwrite(from: File) {
                file.writeBytes(if (writes++ == 0) from.readBytes().copyOf(50) else from.readBytes())
            }
        }

        assertThrows(IllegalStateException::class.java) { rewrite(target) }
        assertArrayEquals(original, file.readBytes())
    }

    @Test
    fun `when even the restore fails the original is kept and put back later`() {
        val target = Breaking(failures = 2)
        assertThrows(FileLeftDamaged::class.java) { rewrite(target) }
        assertFalse(original.contentEquals(file.readBytes()))

        assertTrue(SafeRewrite(work).recover(target))

        assertArrayEquals(original, file.readBytes())
        assertNothingKept()
    }

    @Test
    fun `the copies and the journal are on disk before the file is touched`() {
        val work = folder.newFolder("forced")
        val forced = mutableListOf<String>()
        var seen: List<String>? = null
        val target = object : RewriteTarget {
            override val id = "watched"
            override fun open(): InputStream = file.inputStream()
            override fun overwrite(from: File) {
                if (seen == null) seen = forced.toList()
                file.writeBytes(from.readBytes())
            }
        }

        SafeRewrite(work) { forced += it.name.substringAfter('.', it.name) }
            .run(target, build = { _, out -> out.writeBytes(original.reversedArray()) }, check = { _, _ -> })

        assertTrue(seen!!.containsAll(listOf("original", "edited", "journal", work.name)))
    }

    @Test
    fun `blocks written out of order by a power cut are put back`() {
        val before = ByteArray(20_000) { (it % 251).toByte() }
        val after = ByteArray(22_000) { (it % 241 + 1).toByte() }
        file.writeBytes(before)
        val target = Breaking(failures = 2)
        val rewrite = SafeRewrite(folder.newFolder("cut"))
        assertThrows(FileLeftDamaged::class.java) {
            rewrite.run(target, build = { _, out -> out.writeBytes(after) }, check = { _, _ -> })
        }
        // The third block arrived and the first did not; the second never left memory.
        val left = before.copyOf()
        after.copyInto(left, 8192, 8192, 12_288)
        left.fill(0, 4096, 8192)
        file.writeBytes(left)

        assertTrue(rewrite.recover(target))

        assertArrayEquals(before, file.readBytes())
    }

    @Test
    fun `recovering a file that is whole leaves it alone`() {
        val target = PlainFileTarget(file)

        assertFalse(SafeRewrite(work).recover(target))
        assertEquals(original.size, file.readBytes().size)
    }

    @Test
    fun `an unfinished rewrite is listed until it is recovered`() {
        val target = Breaking(failures = 2)
        assertThrows(FileLeftDamaged::class.java) { rewrite(target) }

        assertEquals(listOf("breaking"), SafeRewrite(work).pending())
        SafeRewrite(work).recover(target)
        assertEquals(emptyList<String>(), SafeRewrite(work).pending())
    }

    @Test
    fun `a file changed by something else since is not written over`() {
        val target = Breaking(failures = 2)
        assertThrows(FileLeftDamaged::class.java) { rewrite(target) }
        val theirs = "another app's version".toByteArray()
        file.writeBytes(theirs)

        assertFalse(SafeRewrite(work).recover(target))

        assertArrayEquals(theirs, file.readBytes())
        assertNothingKept()
    }
}
