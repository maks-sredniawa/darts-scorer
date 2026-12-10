package app.dartsscorer.ui.roles

import app.dartsscorer.link.PlayerLinkState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Dimming never strands focus (`phase-H.md` §5, *The hub's screen*). */
class HubControlsTest {
    private val paired =
        HubUiState(
            remotePaired = true,
            cameras = listOf(HubCameraRow(1, PlayerLinkState.CONNECTED)),
            canAddCamera = false,
        )

    @Test
    fun `the controls shown follow the remote and the cameras`() {
        val shown = presentControls(paired)
        assertTrue(HubControl.UnpairRemote in shown)
        assertTrue(HubControl.UnpairCamera(1) in shown)
        assertFalse(HubControl.AddCamera in shown)
        val unpaired = presentControls(HubUiState(remotePaired = false))
        assertFalse(HubControl.UnpairRemote in unpaired)
        assertTrue(HubControl.AddCamera in unpaired)
        assertTrue(HubControl.RemoteHeading in unpaired)
        assertTrue(HubControl.Settings in unpaired && HubControl.Settings in shown)
    }

    @Test
    fun `waking returns focus to the control that held it`() =
        assertEquals(HubControl.UnpairCamera(1), focusAfterWake(HubControl.UnpairCamera(1), presentControls(paired)))

    @Test
    fun `a control gone while dimmed hands focus to the heading`() =
        assertEquals(
            HubControl.Heading,
            focusAfterWake(HubControl.UnpairRemote, presentControls(HubUiState(remotePaired = false))),
        )
}
