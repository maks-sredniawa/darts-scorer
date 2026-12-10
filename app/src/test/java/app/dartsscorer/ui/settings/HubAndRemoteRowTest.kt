package app.dartsscorer.ui.settings

import app.dartsscorer.R
import app.dartsscorer.camera.PhoneRole
import org.junit.Assert.assertEquals
import org.junit.Test

/** Settings' *Hub and remote* row (`phase-H.md` §5, *Choosing the role*). */
class HubAndRemoteRowTest {
    @Test
    fun `the row says which role this phone has, and nothing for the Player's phone`() {
        assertEquals(R.string.settings_hub_remote_off, hubAndRemoteSubtitle(PhoneRole.PLAYER))
        assertEquals(R.string.settings_hub_remote_hub, hubAndRemoteSubtitle(PhoneRole.HUB))
        assertEquals(R.string.settings_hub_remote_remote, hubAndRemoteSubtitle(PhoneRole.REMOTE))
    }
}
