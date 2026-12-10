package app.dartsscorer.ui.scoreboard

import app.dartsscorer.camera.PhoneRole
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ScoreboardChoiceTest {
    private val screen = SecondScreen(2, "HDMI", 1920, 1080)

    @Test
    fun `the chip shows only while a Second screen is connected`() {
        assertEquals(ScoreboardChip.On, scoreboardChip(switchOn = true, connected = true))
        assertEquals(ScoreboardChip.Show, scoreboardChip(switchOn = false, connected = true))
        assertNull(scoreboardChip(switchOn = true, connected = false))
        assertNull(scoreboardChip(switchOn = false, connected = false))
    }

    @Test
    fun `the Scoreboard shows only with the switch on, a screen and a role that feeds it`() {
        assertTrue(showScoreboard(true, screen, PhoneRole.PLAYER))
        assertTrue(showScoreboard(true, screen, PhoneRole.REMOTE))
        assertFalse(showScoreboard(true, screen, PhoneRole.MOUNTED_CAMERA))
        assertFalse(showScoreboard(true, screen, PhoneRole.HUB))
        assertFalse(showScoreboard(false, screen, PhoneRole.PLAYER))
        assertFalse(showScoreboard(true, null, PhoneRole.PLAYER))
    }

    @Test
    fun `the Second screen coming and going is announced only with the switch on`() {
        val on = ScoreboardUi(on = true, connected = true)
        val dropped = ScoreboardUi(on = true, connected = false)
        assertEquals(ScoreboardNews.Disconnected, scoreboardNews(on, dropped))
        assertEquals(ScoreboardNews.Connected, scoreboardNews(dropped, on))
        assertNull(scoreboardNews(null, on))
        assertNull(scoreboardNews(on, on))
        assertNull(scoreboardNews(ScoreboardUi(false, true), ScoreboardUi(false, false)))
        assertNull(scoreboardNews(ScoreboardUi(false, true), on))
        assertNull(scoreboardNews(on, ScoreboardUi(false, true)))
    }

    @Test
    fun `the switch turned on is announced only when the chip turned it on`() {
        val off = ScoreboardUi(on = false, connected = true)
        val on = ScoreboardUi(on = true, connected = true)
        assertEquals(ScoreboardNews.TurnedOn, scoreboardNews(off, on, shownFromChip = true))
        assertNull(scoreboardNews(off, on, shownFromChip = false))
        assertNull(scoreboardNews(null, on, shownFromChip = true))
        assertNull(scoreboardNews(on, on, shownFromChip = true))
    }
}
