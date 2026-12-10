package app.dartsscorer.camera

import app.dartsscorer.camera.ShotOutcome.BOARD
import app.dartsscorer.camera.ShotOutcome.NO_BOARD
import app.dartsscorer.camera.ShotOutcome.NO_PHOTO
import app.dartsscorer.camera.ShotOutcome.PENDING
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * `phase-H.md`, *Tests*: the camera that scores is the main one, or the next in the list after it
 * that found a Board; never the best reading. Fails toward a camera the player did not choose scoring
 * the Visit silently.
 */
class CameraChoiceTest {
    @Test
    fun `the main camera scores once it found a Board, whatever the others are still doing`() {
        assertEquals(CameraChoice(1, settled = true), chooseCamera(listOf(PENDING, BOARD, PENDING), main = 1))
        assertEquals(CameraChoice(0, settled = true), chooseCamera(listOf(BOARD, BOARD, BOARD), main = 0))
    }

    @Test
    fun `a main camera that sent nothing hands the Visit to the next in the list after it, wrapping round`() {
        assertEquals(CameraChoice(2, settled = true), chooseCamera(listOf(BOARD, NO_PHOTO, BOARD), main = 1))
        assertEquals(CameraChoice(0, settled = true), chooseCamera(listOf(BOARD, BOARD, NO_PHOTO), main = 2))
    }

    @Test
    fun `a main camera that found no Board hands the Visit to the next that found one`() {
        assertEquals(CameraChoice(2, settled = true), chooseCamera(listOf(NO_BOARD, NO_PHOTO, BOARD), main = 0))
    }

    @Test
    fun `a camera nearer the main one that has not answered keeps the choice open, showing what has come`() {
        assertEquals(CameraChoice(0, settled = false), chooseCamera(listOf(NO_BOARD, PENDING, BOARD), main = 0))
        assertEquals(CameraChoice(2, settled = false), chooseCamera(listOf(NO_PHOTO, PENDING, BOARD), main = 0))
        assertEquals(CameraChoice(null, settled = false), chooseCamera(listOf(PENDING, PENDING), main = 0))
    }

    @Test
    fun `with no Board anywhere the first camera from the main one that sent a Photo is shown`() {
        assertEquals(CameraChoice(2, settled = true), chooseCamera(listOf(NO_BOARD, NO_PHOTO, NO_BOARD), main = 1))
    }

    @Test
    fun `no Photo from any camera chooses none`() {
        assertEquals(CameraChoice(null, settled = true), chooseCamera(listOf(NO_PHOTO, NO_PHOTO), main = 0))
        assertEquals(CameraChoice(null, settled = true), chooseCamera(emptyList(), main = 0))
    }
}
