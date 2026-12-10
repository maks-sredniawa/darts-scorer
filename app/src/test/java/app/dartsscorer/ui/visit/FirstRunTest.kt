package app.dartsscorer.ui.visit

import org.junit.Assert.assertEquals
import org.junit.Test

class FirstRunTest {
    @Test
    fun `the Photo advice shows in full at 0 to 2 Visits and folds from 3`() {
        assertEquals(listOf(true, true, true, false, false), (0..4).map(FirstRun::adviceInFull))
        assertEquals(false, FirstRun.adviceInFull(100))
    }

    @Test
    fun `the check line is on exactly five results, those read at 0 to 4 Visits`() {
        val shown = (0..20).filter(FirstRun::checkLine)
        assertEquals((0..4).toList(), shown)
    }
}
