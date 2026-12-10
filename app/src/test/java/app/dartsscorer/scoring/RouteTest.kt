package app.dartsscorer.scoring

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RouteTest {
    @Test
    fun aBoardSeenStraightOnReadsOne() {
        assertEquals(1.0, Route.axisRatio(squashed(1.0)), 1e-12)
        assertTrue(Route.faceOn(squashed(1.0)))
    }

    @Test
    fun anAngledBoardReadsWhatPythonReads() {
        assertEquals(ANGLED_RATIO, Route.axisRatio(ANGLED_TO_PHOTO.inverse()), 1e-12)
        assertFalse(Route.faceOn(ANGLED_TO_PHOTO.inverse()))
        assertEquals(0.5, Route.axisRatio(squashed(0.5)), 1e-12)
    }

    @Test
    fun theCutOffItselfIsFaceOn() {
        assertTrue(Route.faceOn(squashed(Route.FACE_ON_CUTOFF + 1e-9)))
        assertFalse(Route.faceOn(squashed(Route.FACE_ON_CUTOFF - 1e-9)))
        val board = squashed(Route.FACE_ON_CUTOFF)
        val ratio = Route.axisRatio(board)
        assertTrue(Route.faceOn(board, ratio))
        assertFalse(Route.faceOn(board, Math.nextUp(ratio)))
    }

    private fun squashed(ratio: Double) =
        Homography(doubleArrayOf(2.5, 0.0, 900.0, 0.0, 2.5 * ratio, 1200.0, 0.0, 0.0, 1.0)).inverse()

    private companion object {
        /** `ml/tests/test_route.py`'s matrix: a camera 40° to the side and 10° above, Board to Photo. */
        val ANGLED_TO_PHOTO =
            Homography(
                doubleArrayOf(
                    0.6309997025196203,
                    0.037044944568945144,
                    320.00000000000006,
                    -0.21290245249846793,
                    -0.9570240445854993,
                    240.00000000000003,
                    -0.0004220148143729927,
                    0.00011576545177795358,
                    1.0,
                ),
            )
        const val ANGLED_RATIO = 0.7565027663367286
    }
}
