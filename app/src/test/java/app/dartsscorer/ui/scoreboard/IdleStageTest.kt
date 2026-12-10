package app.dartsscorer.ui.scoreboard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class IdleStageTest {
    private val start = 1_000_000L
    private val clock = IdleClock(start)
    private val minute = 60_000L

    @Test
    fun `Awake below 2 minutes, Rest from 2, Sleep from 10`() {
        val timing = IdleTiming.Minutes
        assertEquals(IdleStage.Awake, clock.stage(start, timing))
        assertEquals(IdleStage.Awake, clock.stage(start + 2 * minute - 1, timing))
        assertEquals(IdleStage.Rest, clock.stage(start + 2 * minute, timing))
        assertEquals(IdleStage.Rest, clock.stage(start + 10 * minute - 1, timing))
        assertEquals(IdleStage.Sleep, clock.stage(start + 10 * minute, timing))
        assertEquals(IdleStage.Sleep, clock.stage(start + 600 * minute, timing))
    }

    @Test
    fun `the debug switch's seconds are Rest at 12 s and Sleep at 60 s`() {
        val timing = IdleTiming.Seconds
        assertEquals(IdleStage.Awake, clock.stage(start + 11_999, timing))
        assertEquals(IdleStage.Rest, clock.stage(start + 12_000, timing))
        assertEquals(IdleStage.Sleep, clock.stage(start + 60_000, timing))
    }

    @Test
    fun `a new reading wakes it`() {
        val now = start + 30 * minute
        assertEquals(IdleStage.Sleep, clock.stage(now, IdleTiming.Minutes))
        assertEquals(IdleStage.Awake, clock.woken(now).stage(now, IdleTiming.Minutes))
    }

    @Test
    fun `the same Visit shown again, as a recreated Activity does, keeps Rest or Sleep, and a change wakes it`() {
        val now = start + 30 * minute
        val visit = ScoreboardState.NoBoard
        assertEquals(clock, clock.after(visit, visit, now))
        assertEquals(IdleStage.Sleep, clock.after(visit, visit, now).stage(now, IdleTiming.Minutes))
        assertEquals(IdleStage.Awake, clock.after(visit, ScoreboardState.Reading, now).stage(now, IdleTiming.Minutes))
    }

    @Test
    fun `the layout moves each minute, one step, and never further than one step`() {
        val step = 32f
        var previous: Pair<Float, Float>? = null
        for (m in 2L..40L) {
            val now = start + m * minute
            val move = clock.move(now, IdleTiming.Minutes)
            assertEquals(m, move)
            val shift = restShift(move, step)
            assertTrue(shift.first in 0f..step && shift.second in 0f..step)
            previous?.let { assertNotEquals("minute $m", it, shift) }
            previous = shift
            assertEquals(clock.move(now + minute - 1, IdleTiming.Minutes), move)
        }
    }

    @Test
    fun `the sleeping line moves to another row each minute, inside the safe area`() {
        var previous: Pair<Float, Float>? = null
        for (move in 0L..40L) {
            val spot = sleepSpot(move)
            assertTrue(spot.first in -1f..1f && spot.second in -1f..1f)
            previous?.let { assertNotEquals(it.second, spot.second) }
            previous = spot
        }
    }

    @Test
    fun `the next change is never later than the next move`() {
        for (idle in listOf(0L, 1L, 59_999L, 60_000L, 119_999L, 600_000L)) {
            val wait = clock.untilNextChange(start + idle, IdleTiming.Minutes)
            assertTrue(wait in 1..minute)
        }
    }

    @Test
    fun `the phone's screen is kept on while Awake or at Rest, released at Sleep`() {
        assertTrue(IdleStage.Awake.keepsScreenOn)
        assertTrue(IdleStage.Rest.keepsScreenOn)
        assertFalse(IdleStage.Sleep.keepsScreenOn)
    }
}
