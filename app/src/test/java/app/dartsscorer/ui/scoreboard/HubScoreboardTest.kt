package app.dartsscorer.ui.scoreboard

import app.dartsscorer.link.EditedDart
import app.dartsscorer.link.Frame
import app.dartsscorer.link.HubBusy
import app.dartsscorer.link.LastVisit
import app.dartsscorer.link.ReadDart
import app.dartsscorer.link.VisitPhoto
import app.dartsscorer.scoring.Board
import app.dartsscorer.scoring.Ring
import app.dartsscorer.scoring.Score
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HubScoreboardTest {
    /** Photo pixels are Board millimetres, so a Dart's point is its place on the Board. */
    private val identity = doubleArrayOf(1.0, 0.0, 0.0, 0.0, 1.0, 0.0, 0.0, 0.0, 1.0)

    private val t20 = Board.bedCentre(Score(Ring.TREBLE, 20))!!
    private val s5 = Board.bedCentre(Score(Ring.SINGLE, 5))!!

    private fun read(
        at: app.dartsscorer.scoring.Point,
        ring: Ring,
        segment: Int,
    ) = ReadDart(at.x, at.y, at.x, at.y, 0.99, ring, segment)

    private fun photo(
        number: Int,
        toBoard: DoubleArray?,
        vararg darts: ReadDart,
    ) = VisitPhoto(null, 400, 400, null, toBoard, darts.toList(), number)

    private val camera1 = photo(1, identity, read(t20, Ring.TREBLE, 20), read(t20, Ring.TREBLE, 20))
    private val camera2 = photo(2, identity, read(s5, Ring.SINGLE, 5))
    private val visit = LastVisit("v1", READ_AT, listOf(camera1, camera2), camera1)

    private fun edited(
        number: Int,
        score: Score,
    ) = EditedDart(number, null, null, score.ring, score.number, false, true, false, false, null)

    @Test
    fun `no Visit yet is Ready`() {
        assertEquals(ScoreboardState.Ready, hubScoreboardOf(HubBusy.Idle, null))
    }

    @Test
    fun `a read Visit is its Score, the Darts not found filled as Misses`() {
        val state = hubScoreboardOf(HubBusy.Idle, visit) as ScoreboardState.Result
        assertEquals(120, state.score)
        assertEquals(3, state.darts.size)
        assertEquals(Ring.MISS, state.darts[2].score.ring)
        assertEquals(READ_AT, state.readAt)
        assertFalse(state.enteredByHand)
    }

    @Test
    fun `taking keeps the last Visit behind it, and reading shows the reading`() {
        val taking = hubScoreboardOf(HubBusy.Taking(2), visit) as ScoreboardState.Taking
        assertEquals(2, taking.cameras)
        assertEquals(hubScoreboardOf(HubBusy.Idle, visit), taking.behind)
        assertEquals(1, (hubScoreboardOf(HubBusy.Taking(0), null) as ScoreboardState.Taking).cameras)
        assertEquals(ScoreboardState.Reading, hubScoreboardOf(HubBusy.Reading, visit))
    }

    @Test
    fun `a correction is drawn and keeps when the Visit was read`() {
        val edit = Frame.VisitEdit("v1", 1, false, listOf(edited(1, Score(Ring.BULL, 25))), scoring = 2)
        val state = hubScoreboardOf(HubBusy.Idle, visit.edited(edit)) as ScoreboardState.Result
        assertEquals(50, state.score)
        assertEquals(READ_AT, state.readAt)
        assertEquals(50, visit.edited(edit).score)
        assertEquals(camera2, visit.edited(edit).photo)
    }

    @Test
    fun `no Board found is NoBoard, and a keypad entry after it is entered by hand`() {
        val noBoard = LastVisit("v2", READ_AT, listOf(photo(0, null)), photo(0, null))
        assertEquals(ScoreboardState.NoBoard, hubScoreboardOf(HubBusy.Idle, noBoard))
        val entered = noBoard.edited(Frame.VisitEdit("v2", 1, true, listOf(edited(1, Score(Ring.SINGLE, 5)))))
        val state = hubScoreboardOf(HubBusy.Idle, entered) as ScoreboardState.Result
        assertEquals(5, state.score)
        assertTrue(state.enteredByHand)
    }

    private companion object {
        const val READ_AT = 1_765_000_000_000L
    }
}
