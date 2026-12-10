package app.dartsscorer.ui.history

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** The privacy policy's *What the remote keeps*. Fails toward a History Photo outliving its screen. */
class HistoryPhotoSweepTest {
    @get:Rule val folder = TemporaryFolder()

    @Test
    fun `the sweep removes every History Photo, a half-written one included, and nothing else in the cache`() {
        val cache = folder.newFolder("cache")
        val history = File(cache, "history").apply { mkdirs() }
        File(history, "a.jpg").writeBytes(byteArrayOf(1))
        File(history, "b.part").writeBytes(byteArrayOf(2))
        val other = File(cache, "other.jpg").apply { writeBytes(byteArrayOf(3)) }

        sweepHistoryPhotos(cache)

        assertEquals(emptyList<String>(), history.list()?.toList())
        assertTrue(other.isFile)
    }

    @Test
    fun `a phone that never opened a History Photo sweeps nothing`() {
        val cache = folder.newFolder("cache")
        sweepHistoryPhotos(cache)
        assertEquals(emptyList<String>(), cache.list()?.toList())
    }
}
