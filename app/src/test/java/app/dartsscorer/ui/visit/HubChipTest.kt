package app.dartsscorer.ui.visit

import app.dartsscorer.link.PlayerLinkState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The Remote's chip and its main button (`phase-H.md` §5, *The remote's Visit screen*). */
class HubChipTest {
    @Test
    fun `a connected hub names its cameras, or says it has none`() {
        assertEquals(HubChip.Cameras(1, 2), hubChip(PlayerLinkState.CONNECTED, HubView(2, 1)))
        assertEquals(HubChip.NoCamera, hubChip(PlayerLinkState.CONNECTED, HubView(0, 0)))
    }

    @Test
    fun `a connected hub reads as still looking until its first STATUS`() {
        assertEquals(HubChip.Looking, hubChip(PlayerLinkState.CONNECTED, HubView()))
        assertTrue(takesWithCamera(PlayerLinkState.CONNECTED, HubView()))
    }

    @Test
    fun `the other states say the hub's, and outdated names the phone to update`() {
        assertEquals(HubChip.Looking, hubChip(PlayerLinkState.LOOKING, HubView()))
        assertEquals(HubChip.NotFound, hubChip(PlayerLinkState.NOT_FOUND, HubView()))
        assertEquals(HubChip.PairAgain, hubChip(PlayerLinkState.PAIR_AGAIN, HubView()))
        assertEquals(HubChip.UpdateHub, hubChip(PlayerLinkState.OUTDATED, HubView(updateThis = false)))
        assertEquals(HubChip.UpdateRemote, hubChip(PlayerLinkState.OUTDATED, HubView(updateThis = true)))
    }

    @Test
    fun `the Player's phone always takes with its camera`() {
        PlayerLinkState.entries.forEach { assertTrue(takesWithCamera(it, hub = null)) }
    }

    @Test
    fun `a remote takes with the hub's camera while looking and once the hub has one`() {
        assertTrue(takesWithCamera(PlayerLinkState.LOOKING, HubView()))
        assertTrue(takesWithCamera(PlayerLinkState.CONNECTED, HubView(1, 0)))
        assertFalse(takesWithCamera(PlayerLinkState.CONNECTED, HubView(0, 0)))
    }

    @Test
    fun `a remote whose hub cannot be reached makes Take a Photo the main button`() {
        listOf(PlayerLinkState.NOT_FOUND, PlayerLinkState.PAIR_AGAIN, PlayerLinkState.OUTDATED).forEach {
            assertFalse(takesWithCamera(it, HubView(1, 1)))
        }
    }
}
