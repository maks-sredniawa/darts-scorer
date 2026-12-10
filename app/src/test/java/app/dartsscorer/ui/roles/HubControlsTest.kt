package app.dartsscorer.ui.roles

import app.dartsscorer.link.PlayerLinkState
import app.dartsscorer.ui.camera.PairedCameraUi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Dimming never strands focus (`phase-H.md` §5, *The hub's screen*). */
class HubControlsTest {
    private val paired =
        HubUiState(
            remotePaired = true,
            cameras = listOf(PairedCameraUi("a", 1, PlayerLinkState.CONNECTED, main = true)),
            canAddCamera = false,
        )

    @Test
    fun `the controls shown follow the remote and the cameras`() {
        val shown = presentControls(paired)
        assertTrue(HubControl.UnpairRemote in shown)
        assertTrue(HubControl.UnpairCamera(1) in shown)
        assertFalse(HubControl.MainCamera(1) in shown)
        assertFalse(HubControl.AddCamera in shown)
        val unpaired = presentControls(HubUiState(remotePaired = false))
        assertFalse(HubControl.UnpairRemote in unpaired)
        assertTrue(HubControl.AddCamera in unpaired)
        assertTrue(HubControl.RemoteHeading in unpaired)
        assertTrue(HubControl.Settings in unpaired && HubControl.Settings in shown)
    }

    @Test
    fun `each camera's main radio is a control once there are two`() {
        val two =
            paired.copy(
                cameras =
                    listOf(
                        PairedCameraUi("a", 1, PlayerLinkState.CONNECTED, main = true),
                        PairedCameraUi("b", 2, PlayerLinkState.NOT_FOUND, main = false),
                    ),
            )
        val shown = presentControls(two)
        assertTrue(HubControl.MainCamera(1) in shown && HubControl.MainCamera(2) in shown)
        assertEquals(HubControl.MainCamera(2), focusAfterWake(HubControl.MainCamera(2), shown))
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
