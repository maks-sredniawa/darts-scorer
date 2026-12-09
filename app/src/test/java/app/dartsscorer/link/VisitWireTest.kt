package app.dartsscorer.link

import app.dartsscorer.scoring.FoundDart
import app.dartsscorer.scoring.Homography
import app.dartsscorer.scoring.Located
import app.dartsscorer.scoring.Point
import app.dartsscorer.scoring.Ring
import app.dartsscorer.scoring.Score
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The Hub's reading as the Remote draws it. Fails toward a Dart drawn off where the Hub read it. */
class VisitWireTest {
    private val toBoard = Homography(doubleArrayOf(0.5, 0.01, -500.0, 0.02, 0.5, -400.0, 0.00001, 0.00002, 1.0))
    private val located =
        Located(toBoard, darts = listOf(FoundDart(1000.0, 800.0, 0.9, Score(Ring.TREBLE, 20))))

    @Test
    fun `the reading comes back as it was read`() {
        val back = located.toVisitPhoto(null, 2048, 1536, null).toLocated()
        assertEquals(located.darts, back.darts)
        assertEquals(toBoard, back.toBoard)
    }

    @Test
    fun `on a Photo stored at another size the Darts and the Board scale with it`() {
        val back = located.toVisitPhoto(null, 2048, 1536, null).toLocated(1024, 768)
        val dart = back.darts.single()
        assertEquals(Point(500.0, 400.0), Point(dart.x, dart.y))
        val mm = back.toBoard!!.project(dart.x, dart.y)
        val expected = toBoard.project(1000.0, 800.0)
        assertEquals(expected.x, mm.x, 1e-9)
        assertEquals(expected.y, mm.y, 1e-9)
    }

    @Test
    fun `no Board found travels as none`() {
        val photo = Located(null).toVisitPhoto("AB".repeat(32), 2048, 1536, ByteArray(3))
        assertNull(photo.toBoard)
        assertNull(photo.toLocated().toBoard)
    }
}
