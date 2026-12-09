package app.dartsscorer.link

import app.dartsscorer.camera.PhoneRole
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream

/**
 * `phase-H.md`, *Tests*: the version rule, and every camera-link `HELLO` an updated build writes
 * carrying version 1. Fails toward testers' cameras going dead on an update.
 */
class LinkVersionTest {
    @Test
    fun `equal versions run at that version`() {
        assertEquals(LinkVersion.Run(2), linkVersion(own = 2, peer = 2, floor = 2))
    }

    @Test
    fun `the lower version runs when both are at or above the floor`() {
        assertEquals(LinkVersion.Run(2), linkVersion(own = 3, peer = 2, floor = 2))
        assertEquals(LinkVersion.Run(2), linkVersion(own = 2, peer = 3, floor = 2))
    }

    @Test
    fun `below the floor names the phone to update`() {
        assertEquals(LinkVersion.UpdateOther, linkVersion(own = 3, peer = 2, floor = 3))
        assertEquals(LinkVersion.UpdateThis, linkVersion(own = 2, peer = 3, floor = 3))
    }

    @Test
    fun `a version-1 camera on the camera link runs at 1`() {
        assertEquals(
            LinkVersion.Run(1),
            linkVersion(own = CAMERA_LINK_VERSION, peer = 1, floor = CAMERA_LINK_VERSION),
        )
        assertTrue(cameraLinkAccepts(1))
    }

    @Test
    fun `a version-1 peer on the Remote link is told to update the other phone`() {
        assertEquals(LinkVersion.UpdateOther, linkVersion(LINK_VERSION, 1, REMOTE_LINK_FLOOR))
        assertEquals(Answer.OUTDATED, hubAnswerOf(cameraHello(PhoneRole.HUB, "0.5.0")))
    }

    @Test
    fun `the camera link accepts version 1 only, never the Remote link's highest`() {
        assertFalse(cameraLinkAccepts(LINK_VERSION))
        assertEquals(Answer.OUTDATED, answerOf(remoteHello(PhoneRole.MOUNTED_CAMERA, "0.7.0")))
        assertEquals(Answer.GREETED, answerOf(cameraHello(PhoneRole.MOUNTED_CAMERA, "0.7.0")))
    }

    @Test
    fun `every camera-link HELLO, a phone's greeting and a camera's reply alike, reads as 0_5_0 reads it`() {
        val nonce = ByteArray(NONCE_BYTES) { 1 }
        val proof = ByteArray(32) { 2 }
        val hellos =
            listOf(
                cameraHello(PhoneRole.PLAYER, "0.7.0"),
                cameraHello(PhoneRole.PLAYER, "0.7.0", nonce = nonce),
                cameraHello(PhoneRole.MOUNTED_CAMERA, "0.7.0"),
                cameraHello(PhoneRole.MOUNTED_CAMERA, "0.7.0", proof = proof),
            )
        for (hello in hellos) {
            val read = readAs050(bytesOf(hello))
            assertEquals("${hello.role}", 1, read.version)
            assertEquals(hello.role.name, read.role)
            assertEquals("0.7.0", read.appVersion)
        }
    }

    @Test
    fun `a Remote-link HELLO carries the highest version, which 0_5_0 reads as foreign`() {
        val bytes = bytesOf(remoteHello(PhoneRole.REMOTE, "0.7.0"))
        assertEquals(LINK_VERSION, readAs050(bytes).version)
        assertEquals(LINK_VERSION, (DataInputStream(ByteArrayInputStream(bytes)).readFrame() as Frame.Hello).version)
    }

    private fun bytesOf(frame: Frame): ByteArray {
        val out = ByteArrayOutputStream()
        DataOutputStream(out).use { it.writeFrame(frame) }
        return out.toByteArray()
    }

    private class Read050(
        val version: Int,
        val role: String?,
        val appVersion: String?,
    )

    /** `Frames.kt`'s HELLO reader at v0.5.0: type 1, then the version, and the rest only at version 1. */
    private fun readAs050(bytes: ByteArray): Read050 {
        val input = DataInputStream(ByteArrayInputStream(bytes))
        input.readInt()
        assertEquals(1, input.readUnsignedByte())
        val version = input.readInt()
        if (version != 1) return Read050(version, null, null)
        return Read050(version, input.readUTF(), input.readUTF())
    }
}
