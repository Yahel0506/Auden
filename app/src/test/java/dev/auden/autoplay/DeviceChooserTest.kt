package dev.auden.autoplay

import com.music.bitchord.data.model.Song
import com.music.bitchord.playback.AutoplayMood
import com.music.bitchord.playback.MoodChip
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DeviceChooserTest {
    private fun song(
        id: String,
        artist: String = "Artist $id",
        title: String = "Title $id",
        album: String? = null,
        duration: String? = "3:00",
    ) = Song(
        videoId = "content://media/$id",
        title = title,
        artist = artist,
        thumbnailUrl = null,
        durationText = duration,
        albumName = album,
        localUri = "content://media/$id",
    )

    private fun track(song: Song, genre: String? = null, year: Int? = null, plays: Int = 0) =
        DeviceTrack(song, families = listOfNotNull(genre), year = year, plays = plays)

    private fun choose(
        library: List<DeviceTrack>,
        seed: Song,
        existing: List<Song> = listOf(seed),
        upcoming: List<Song> = listOf(seed),
        limit: Int = 10,
        genre: String? = null,
    ) = chooseDeviceSongs(library, seed, genre, existing, upcoming, limit, Random(1))

    @Test
    fun `songs near the one playing come first`() {
        val seed = song("seed", artist = "Caifanes")
        val near = song("near", artist = "Caifanes")
        val kin = song("kin", artist = "Soda Stereo")
        val far = (1..20).map { track(song("far$it"), genre = "pop", year = 2020) }
        val library = far + track(seed, "rock", 1990) + track(near, "rock", 1992) + track(kin, "rock", 1991)

        val picked = choose(library, seed, limit = 2)

        assertEquals(setOf(near.videoId, kin.videoId), picked.map { it.videoId }.toSet())
    }

    @Test
    fun `what the listener plays counts`() {
        val seed = song("seed")
        val loved = song("loved")
        val library = (1..30).map { track(song("s$it")) } + track(loved, plays = 200)

        assertEquals(loved.videoId, choose(library, seed, limit = 1).single().videoId)
    }

    @Test
    fun `artists vary and an album does not follow itself`() {
        val seed = song("seed", artist = "A", album = "One")
        val library = (1..8).map { track(song("a$it", artist = "A", album = "One"), "rock") } +
            (1..6).map { track(song("b$it", artist = "B$it", album = "Album $it")) }

        val picked = choose(library, seed, limit = 6)

        assertTrue(picked.count { it.artist == "A" } <= 3)
        (listOf(seed) + picked).zipWithNext { a, b -> assertTrue(a.albumName != b.albumName) }
    }

    @Test
    fun `nothing queued or already suggested comes back while there is other music`() {
        val songs = (1..10).map { song("s$it") }
        val library = songs.map { track(it) }
        val queue = songs.take(2)
        val suggested = songs.subList(2, 5)

        val picked = choose(library, queue.first(), existing = queue + suggested, upcoming = queue, limit = 5)

        assertEquals(songs.drop(5).map { it.videoId }.toSet(), picked.map { it.videoId }.toSet())
    }

    @Test
    fun `a library of three songs carries on, oldest first, never what is still to play`() {
        val (a, b, c) = listOf(song("a"), song("b"), song("c"))
        val library = listOf(a, b, c).map { track(it) }

        assertEquals(setOf(b.videoId, c.videoId), choose(library, a).map { it.videoId }.toSet())
        // B is playing with C still to come: only A can follow.
        val second = choose(library, b, existing = listOf(a, b, c), upcoming = listOf(b, c))
        assertEquals(listOf(a.videoId), second.map { it.videoId })
        // C plays with A after it: B, heard longest ago.
        val third = choose(library, c, existing = listOf(a, b, c, b, c, a), upcoming = listOf(c, a))
        assertEquals(listOf(b.videoId), third.map { it.videoId })
    }

    @Test
    fun `a library of one song gives nothing rather than the song again`() {
        val only = song("only")
        assertTrue(choose(listOf(track(only)), only).isEmpty())
    }

    @Test
    fun `a file with no tags can seed and be chosen`() {
        val seed = song("x", artist = "Unknown Artist", title = "01", duration = "2:00")
        val other = song("y", artist = "Unknown Artist", title = "01", duration = "4:00")
        val copy = song("z", artist = "Unknown Artist", title = "01", duration = "2:00")

        val picked = choose(listOf(seed, other, copy).map { track(it) }, seed)

        // The same name and length is the same file twice; a different length is another song.
        assertEquals(listOf(other.videoId), picked.map { it.videoId })
    }

    @Test
    fun `a download and its local file never both come up`() {
        val seed = song("seed")
        val download = song("d", artist = "Zoe & Friend", title = "Labios Rotos")
            .copy(videoId = "abc123", localUri = "file:///music/labios.m4a")
        val file = song("f", artist = "Zoe", title = "Labios rotos (Official Audio)")
        val library = listOf(track(download), track(file))

        assertEquals(1, choose(library, seed).size)
        val streamed = download.copy(localUri = null)
        assertTrue(choose(library, seed, existing = listOf(seed, streamed), upcoming = listOf(seed, streamed)).isEmpty())
    }

    @Test
    fun `a copy under another name is left out by its file`() {
        val seed = song("seed")
        val file = song("f")
        val picked = chooseDeviceSongs(
            listOf(track(file), track(song("g"))), seed, null, listOf(seed), listOf(seed), 1, Random(1),
            heardUris = listOf(file.localUri!!),
        )
        assertEquals("content://media/g", picked.single().videoId)
    }

    @Test
    fun `a genre with few songs keeps to them and goes round`() {
        val jazz = (1..3).map { song("j$it") }
        val library = jazz.map { track(it, "jazz") } + (1..20).map { track(song("p$it"), "pop") }
        val seed = jazz[0]

        val first = choose(library, seed, genre = "jazz")
        assertEquals(setOf(jazz[1].videoId, jazz[2].videoId), first.map { it.videoId }.toSet())
        // Nothing of the genre is left to add while two are still to come.
        val more = choose(library, seed, existing = jazz, upcoming = jazz, genre = "jazz")
        assertTrue(more.isEmpty())
        // At the end of the queue the last song is followed by the genre heard longest ago.
        val again = choose(library, jazz[2], existing = jazz, upcoming = listOf(jazz[2]), genre = "jazz")
        assertEquals(jazz[0].videoId, again.first().videoId)
    }

    @Test
    fun `a genre with nothing but the song playing does not stop the music`() {
        val seed = song("j")
        val library = listOf(track(seed, "jazz"), track(song("p"), "pop"))

        assertEquals(listOf("content://media/p"), choose(library, seed, genre = "jazz").map { it.videoId })
    }

    @Test
    fun `ten thousand songs are chosen from quickly`() {
        val library = (1..10_000).map {
            track(song("s$it", artist = "Artist ${it % 400}", album = "Album ${it % 900}"), "rock", 1970 + it % 50, it % 7)
        }
        val existing = library.take(3_000).map { it.song }
        val started = System.nanoTime()

        val picked = choose(library, existing.first(), existing = existing, upcoming = existing.take(10))

        assertEquals(10, picked.size)
        assertTrue((System.nanoTime() - started) / 1_000_000 < 3_000)
    }

    @Test
    fun `the device's genres are counted with what is played`() {
        val library = listOf(track(song("a"), "pop"), track(song("b"), "pop"), track(song("c"), "rock", plays = 9))

        assertEquals(listOf("rock", "pop"), deviceGenres(library, 7))
        assertTrue(deviceGenres(listOf(track(song("d"))), 7).isEmpty())
    }

    @Test
    fun `a streaming chip falls back while it is not offered and comes back`() {
        val popular = MoodChip("popular", "Popular")
        val rock = MoodChip("genre:rock", "Rock")
        AutoplayMood.setChips(listOf(popular, rock))
        AutoplayMood.choose("popular")
        val choices = AutoplayMood.choices.value

        AutoplayMood.retainChips(MoodEngine::isGenreChip)
        assertEquals(listOf(rock), AutoplayMood.chips.value)
        assertNull(AutoplayMood.selected.value)
        AutoplayMood.setChips(listOf(popular, rock))
        assertEquals("popular", AutoplayMood.selected.value)
        // Neither was a choice of the listener's, so the queue is not emptied for them.
        assertEquals(choices, AutoplayMood.choices.value)

        // Another device's chips come and go without becoming this one's.
        AutoplayMood.retainChips(MoodEngine::isGenreChip)
        AutoplayMood.mirror(listOf(popular), "popular", false)
        AutoplayMood.endMirror()
        assertEquals(listOf(rock), AutoplayMood.chips.value)
        assertNull(AutoplayMood.selected.value)
        AutoplayMood.setChips(listOf(popular, rock))
        assertEquals("popular", AutoplayMood.selected.value)

        // A choice made meanwhile is the one that stays.
        AutoplayMood.retainChips(MoodEngine::isGenreChip)
        AutoplayMood.choose("genre:rock")
        AutoplayMood.setChips(listOf(popular, rock))
        assertEquals("genre:rock", AutoplayMood.selected.value)
        AutoplayMood.choose(null)
        AutoplayMood.setChips(emptyList())
    }
}
