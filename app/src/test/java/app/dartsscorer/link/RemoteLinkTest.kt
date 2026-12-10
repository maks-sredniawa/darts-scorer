package app.dartsscorer.link

import app.dartsscorer.camera.PhoneRole
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The Hub's first frame, and the revision order of corrections. Fails toward a Remote stuck on a Hub
 * that dropped it, or a late frame undoing a correction.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class RemoteLinkTest {
    @Test
    fun `a Hub's HELLO at version 2 greets`() {
        assertEquals(Answer.GREETED, hubAnswerOf(remoteHello(PhoneRole.HUB, "0.7.0")))
    }

    @Test
    fun `a Hub that offers pairing to a Remote in connected mode has dropped it`() {
        val offer = remoteHello(PhoneRole.HUB, "0.7.0", nonce = ByteArray(NONCE_BYTES))
        assertEquals(Answer.REFUSED, hubAnswerOf(offer))
        assertEquals(Answer.REFUSED, hubAnswerOf(Frame.NotPaired))
    }

    @Test
    fun `no HELLO is unreachable, never refused`() {
        assertEquals(Answer.UNREACHABLE, hubAnswerOf(null))
        assertEquals(Answer.UNREACHABLE, hubAnswerOf(Frame.Pong))
    }

    @Test
    fun `an edit at or below the stored revision never overwrites it`() {
        assertFalse(editWins(stored = 3, incoming = 3))
        assertFalse(editWins(stored = 3, incoming = 2))
        assertTrue(editWins(stored = 3, incoming = 4))
    }

    @Test
    fun `the reading itself is revision 0, so the first correction is 1`() {
        assertFalse(editWins(stored = 0, incoming = 0))
        assertTrue(editWins(stored = 0, incoming = 1))
        assertTrue(editWins(stored = null, incoming = 1))
        assertFalse(editWins(stored = null, incoming = 0))
    }

    @Test
    fun `a VISIT whose request is still waiting completes it and is not deleted`() {
        val waiting = CompletableDeferred<Frame>()
        val pending = mutableMapOf(7 to waiting)
        val visit = Frame.Visit(7, "v", "0.7.0", 1200, 0, emptyList())
        assertNull(pending.claim(visit, abandonedTakes = setOf("v")))
        assertSame(visit, waiting.getCompleted())
        assertTrue(pending.isEmpty())
    }

    @Test
    fun `a VISIT for a TAKE given up on is answered with its VISIT_DELETE`() {
        val pending = mutableMapOf<Int, CompletableDeferred<Frame>>()
        val late = Frame.Visit(7, "v", "0.7.0", 1200, 0, emptyList())
        assertEquals(Frame.VisitDelete("v"), pending.claim(late, abandonedTakes = setOf("v")))
    }

    @Test
    fun `a VISIT for a READ given up on is left to the Hub, which absorbs this phone's push of the same id`() {
        val pending = mutableMapOf<Int, CompletableDeferred<Frame>>()
        val late = Frame.Visit(7, "v", "0.7.0", 1200, 0, emptyList())
        assertNull(pending.claim(late, abandonedTakes = emptySet()))
    }

    @Test
    fun `a Remote says Hub not found sooner than a camera's phone says Camera not found`() {
        val silent = RemoteLink.NOT_FOUND_MILLIS + 1
        assertEquals(
            PlayerLinkState.NOT_FOUND,
            PlayerLinkState.LOOKING.after(Answer.UNREACHABLE, silent, RemoteLink.NOT_FOUND_MILLIS),
        )
        assertEquals(PlayerLinkState.LOOKING, PlayerLinkState.LOOKING.after(Answer.UNREACHABLE, silent))
    }
}
