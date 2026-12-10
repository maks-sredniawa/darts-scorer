package app.dartsscorer.ui.history

import app.dartsscorer.link.EditedDart
import app.dartsscorer.link.HistoryPhoto
import app.dartsscorer.link.HistoryVisit
import app.dartsscorer.link.ReadDart
import app.dartsscorer.scoring.Ring
import app.dartsscorer.ui.visit.VisitPhase
import app.dartsscorer.ui.visit.total
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** `phase-H.md` §5, *History*: the detail shows the camera segments the Visit screen showed. */
class HistoryCamerasTest {
    private val identity = doubleArrayOf(1.0, 0.0, 0.0, 0.0, 1.0, 0.0, 0.0, 0.0, 1.0)

    private fun photo(
        number: Int,
        board: Boolean = true,
        vararg darts: ReadDart,
    ) = HistoryPhoto("p$number", "cam$number", 800, 800, true, identity.takeIf { board }, number, darts.toList())

    private fun visit(
        scoring: Int,
        darts: List<EditedDart>,
        vararg photos: HistoryPhoto,
    ) = HistoryVisit("v", 0, "0.8.0", 1, false, true, scoring, darts, photos.toList())

    private val single20 = EditedDart(1, 1.0, 1.0, Ring.SINGLE, 20, false, true, false, false, null)

    @Test
    fun `each camera's total is shown, the counting one with its Darts as they stand`() {
        val cameras =
            historyCameras(
                visit(
                    1,
                    listOf(single20),
                    photo(1, true, ReadDart(1.0, 1.0, 0.0, 0.0, 0.9, Ring.TREBLE, 20)),
                    photo(2),
                    photo(3, board = false),
                ),
            )!!
        assertEquals(2, cameras.counting)
        assertEquals(2, cameras.shown)
        assertEquals(listOf(1, 2, 3), cameras.photos.map { it.number })
        assertEquals(60, (cameras.photos[0].phase as VisitPhase.Shown).darts.total)
        assertEquals(20, (cameras.photos[1].phase as VisitPhase.Shown).darts.total)
        assertTrue(cameras.photos[2].phase is VisitPhase.NoBoard)
    }

    @Test
    fun `a Visit with one Photo, or handheld, shows no segments`() {
        assertNull(historyCameras(visit(0, listOf(single20), photo(1))))
        val handheld = HistoryPhoto("h", null, 800, 800, true, identity)
        assertNull(historyCameras(visit(0, listOf(single20), handheld)))
    }
}
