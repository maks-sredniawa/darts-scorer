package app.dartsscorer.ui.visit

import app.dartsscorer.scoring.Score
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class FirstRunTest {
    @Test
    fun `the Photo advice shows in full at 0 to 2 Visits and folds from 3`() {
        assertEquals(listOf(true, true, true, false, false), (0..4).map(FirstRun::adviceInFull))
        assertEquals(false, FirstRun.adviceInFull(100))
    }

    @Test
    fun `the check line is on the first five scored results, those read at 0 to 4 Visits`() {
        val shown = (0..20).filter { FirstRun.checkLine(it, listOf(dart)) }
        assertEquals((0..4).toList(), shown)
    }

    @Test
    fun `a No Darts found result shows no check line`() {
        val misses = (1..3).map { ShownDart(it, null, Score.MISS, filled = true) }
        assertFalse(FirstRun.checkLine(0, misses))
    }

    @Test
    fun `the Sample Photo is offered only while no Visit is scored`() {
        assertEquals(listOf(true, false, false, false), listOf(0, 1, 3, 100).map(FirstRun::sampleOffered))
    }

    private val dart = ShownDart(1, null, Score.BULL)
}
