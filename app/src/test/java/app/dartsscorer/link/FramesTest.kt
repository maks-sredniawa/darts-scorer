package app.dartsscorer.link

import app.dartsscorer.camera.PhoneRole
import app.dartsscorer.scoring.Ring
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.EOFException

/** `phase-G.md`, *Tests*: the frame reader's bound. Fails toward a peer crashing the app or exhausting its memory. */
class FramesTest {
    private fun bytesOf(vararg frames: Frame): ByteArray {
        val out = ByteArrayOutputStream()
        DataOutputStream(out).use { data -> frames.forEach { data.writeFrame(it) } }
        return out.toByteArray()
    }

    private fun reader(bytes: ByteArray) = DataInputStream(ByteArrayInputStream(bytes))

    private fun raw(
        length: Int,
        type: Int,
        body: ByteArray = ByteArray(0),
    ): ByteArray {
        val out = ByteArrayOutputStream()
        DataOutputStream(out).use {
            it.writeInt(length)
            it.writeByte(type)
            it.write(body)
        }
        return out.toByteArray()
    }

    @Test
    fun `every frame type survives a round trip`() {
        val nonce = ByteArray(NONCE_BYTES) { 7 }
        val jpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 1, 2, 3)
        val input =
            reader(
                bytesOf(
                    cameraHello(PhoneRole.PLAYER, "0.3.0", nonce = nonce),
                    Frame.Ping,
                    Frame.Pong,
                    Frame.Capture(42),
                    Frame.Photo(42, 1_700_000_000_000, 2048, 1536, jpeg),
                    Frame.Error(43, CaptureError.BUSY),
                    Frame.NotPaired,
                ),
            )
        val hello = input.readFrame() as Frame.Hello
        assertEquals(PhoneRole.PLAYER, hello.role)
        assertEquals("0.3.0", hello.appVersion)
        assertArrayEquals(nonce, hello.nonce)
        assertNull(hello.proof)
        assertEquals(Frame.Ping, input.readFrame())
        assertEquals(Frame.Pong, input.readFrame())
        assertEquals(Frame.Capture(42), input.readFrame())
        val photo = input.readFrame() as Frame.Photo
        assertEquals(42, photo.requestId)
        assertEquals(1_700_000_000_000, photo.takenAt)
        assertEquals(2048 to 1536, photo.width to photo.height)
        assertArrayEquals(jpeg, photo.jpeg)
        assertEquals(Frame.Error(43, CaptureError.BUSY), input.readFrame())
        assertEquals(Frame.NotPaired, input.readFrame())
    }

    @Test
    fun `a first frame over the HELLO bound is refused before anything is allocated`() {
        val claimsLots = raw(MAX_FRAME_BYTES, 1)
        assertThrows(FrameException::class.java) { reader(claimsLots).readFrame(MAX_HELLO_BYTES) }
        assertThrows(FrameException::class.java) { reader(raw(MAX_HELLO_BYTES + 1, 1)).readFrame(MAX_HELLO_BYTES) }
    }

    @Test
    fun `the largest HELLO either phone sends fits the HELLO bound`() {
        val hello =
            cameraHello(
                PhoneRole.MOUNTED_CAMERA,
                "999.999.999-debug+long.build.suffix",
                nonce = ByteArray(NONCE_BYTES),
                proof = ByteArray(32),
            )
        assertTrue(reader(bytesOf(hello)).readFrame(MAX_HELLO_BYTES) is Frame.Hello)
    }

    @Test
    fun `a declared length over 16 MiB is refused before the body is read`() {
        val oversized = raw(MAX_FRAME_BYTES + 1, 2)
        val error = assertThrows(FrameException::class.java) { reader(oversized).readFrame() }
        assertTrue(error.message!!.contains("refused"))
        assertThrows(FrameException::class.java) { reader(raw(-1, 2)).readFrame() }
    }

    @Test
    fun `a truncated frame ends the connection`() {
        val whole = bytesOf(Frame.Capture(1))
        assertThrows(EOFException::class.java) { reader(whole.copyOf(whole.size - 1)).readFrame() }
        assertThrows(EOFException::class.java) { reader(whole.copyOf(3)).readFrame() }
        assertThrows(EOFException::class.java) { reader(raw(4, 4)).readFrame() }
    }

    @Test
    fun `an unknown frame type ends the connection`() {
        assertThrows(FrameException::class.java) { reader(raw(0, 99)).readFrame() }
    }

    @Test
    fun `a HELLO below version 1 is read as foreign, whatever follows its version`() {
        val body =
            ByteArrayOutputStream()
                .also {
                    DataOutputStream(it).use { data ->
                        data.writeInt(0)
                    }
                }.toByteArray()
        val hello = reader(raw(body.size, 1, body)).readFrame()
        assertEquals(0, (hello as Frame.ForeignHello).version)
    }

    @Test
    fun `a newer peer's HELLO is read whole, its nonce and proof kept and anything after them ignored`() {
        val nonce = ByteArray(NONCE_BYTES) { 3 }
        val proof = ByteArray(32) { 5 }
        val body =
            ByteArrayOutputStream()
                .also {
                    DataOutputStream(it).use { data ->
                        data.writeInt(LINK_VERSION + 1)
                        data.writeUTF(PhoneRole.HUB.name)
                        data.writeUTF("0.9.0")
                        data.writeByte(nonce.size)
                        data.write(nonce)
                        data.writeByte(proof.size)
                        data.write(proof)
                        data.writeUTF("a field from later")
                    }
                }.toByteArray()
        val hello = reader(raw(body.size, 1, body)).readFrame(MAX_HELLO_BYTES) as Frame.Hello
        assertEquals(LINK_VERSION + 1, hello.version)
        assertEquals(PhoneRole.HUB, hello.role)
        assertArrayEquals(nonce, hello.nonce)
        assertArrayEquals(proof, hello.proof)
        assertEquals(LinkVersion.Run(LINK_VERSION), linkVersion(LINK_VERSION, hello.version, REMOTE_LINK_FLOOR))
        assertFalse(cameraLinkAccepts(hello.version))
    }

    @Test
    fun `a newer peer's HELLO with a role this build does not know is read as foreign`() {
        val body =
            ByteArrayOutputStream()
                .also {
                    DataOutputStream(it).use { data ->
                        data.writeInt(LINK_VERSION + 1)
                        data.writeUTF("SOMETHING_LATER")
                    }
                }.toByteArray()
        assertEquals(LINK_VERSION + 1, (reader(raw(body.size, 1, body)).readFrame() as Frame.ForeignHello).version)
    }

    @Test
    fun `a HELLO with a role this build does not know, at a version it speaks, is malformed`() {
        for (version in CAMERA_LINK_VERSION..LINK_VERSION) {
            val body =
                ByteArrayOutputStream()
                    .also {
                        DataOutputStream(it).use { data ->
                            data.writeInt(version)
                            data.writeUTF("SOMETHING_LATER")
                        }
                    }.toByteArray()
            assertThrows(FrameException::class.java) { reader(raw(body.size, 1, body)).readFrame() }
        }
    }

    @Test
    fun `an error code this version does not know reads as unknown`() {
        val body =
            ByteArrayOutputStream()
                .also {
                    DataOutputStream(it).use { data ->
                        data.writeInt(5)
                        data.writeUTF("SOMETHING_LATER")
                    }
                }.toByteArray()
        assertEquals(Frame.Error(5, CaptureError.UNKNOWN), reader(raw(body.size, 6, body)).readFrame())
    }

    private fun photo(
        darts: Int = 1,
        jpeg: ByteArray? = byteArrayOf(0xFF.toByte(), 0xD8.toByte()),
    ) = VisitPhoto(
        camera = "AB".repeat(32),
        width = 2048,
        height = 1536,
        jpeg = jpeg,
        toBoard = DoubleArray(9) { it.toDouble() },
        darts = List(darts) { ReadDart(1.0, 2.0, 3.0, 4.0, 0.9, Ring.TREBLE, 20) },
        number = 2,
    )

    private fun visit(vararg photos: VisitPhoto) =
        Frame.Visit(7, "visit-1", "0.7.0", 1180, 0, photos.toList(), main = 2, asked = listOf(1, 2, 3))

    private val edited =
        EditedDart(
            1,
            10.0,
            20.0,
            Ring.DOUBLE,
            16,
            false,
            true,
            false,
            false,
            EditedRead(11.0, 21.0, Ring.SINGLE, 16, true),
        )

    @Test
    fun `every Remote-link frame survives a round trip`() {
        val jpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 9)
        val status = Frame.Status(1, 1, true, 0, 1180)
        val edit =
            Frame.VisitEdit(
                "visit-1",
                2,
                false,
                listOf(edited, edited.copy(number = 2, x = null, y = null, read = null)),
                scoring = 3,
            )
        val input =
            reader(
                bytesOf(
                    Frame.Take(3, "visit-take"),
                    Frame.Read(4, "visit-read", jpeg),
                    status,
                    visit(photo(), VisitPhoto(null, 4000, 3000, null, null, emptyList())),
                    edit,
                    Frame.Ack("visit-1", 2),
                ),
            )
        assertEquals(Frame.Take(3, "visit-take"), input.readFrame())
        val read = input.readFrame() as Frame.Read
        assertEquals(4, read.requestId)
        assertEquals("visit-read", read.visitId)
        assertArrayEquals(jpeg, read.jpeg)
        assertEquals(status, input.readFrame())
        val visit = input.readFrame() as Frame.Visit
        assertEquals("visit-1", visit.visitId)
        assertEquals(1180, visit.readMillis)
        assertEquals(2, visit.photos.size)
        assertArrayEquals(DoubleArray(9) { it.toDouble() }, visit.photos[0].toBoard!!, 0.0)
        assertEquals(ReadDart(1.0, 2.0, 3.0, 4.0, 0.9, Ring.TREBLE, 20), visit.photos[0].darts.single())
        assertNull(visit.photos[1].camera)
        assertNull(visit.photos[1].jpeg)
        assertNull(visit.photos[1].toBoard)
        assertEquals(listOf(2, 0), visit.photos.map { it.number })
        assertEquals(2, visit.main)
        assertEquals(listOf(1, 2, 3), visit.asked)
        assertFalse(visit.complete)
        assertEquals(edit, input.readFrame())
        assertEquals(Frame.Ack("visit-1", 2), input.readFrame())
    }

    @Test
    fun `a VISIT over 16 MiB is refused before the body is read`() {
        assertThrows(FrameException::class.java) { reader(raw(MAX_FRAME_BYTES + 1, 11)).readFrame() }
    }

    @Test
    fun `a VISIT of more than three Photos is refused`() {
        val four = visit(photo(), photo(), photo())
        val bytes = bytesOf(four)
        // The count of Photos follows the request id, the two strings and two ints; the count of
        // cameras asked sits at the end, before the three asked and the three Photos' numbers.
        val countAt = 5 + 4 + (2 + "visit-1".length) + (2 + "0.7.0".length) + 4 + 4
        val askedAt = bytes.size - 4 - 3 * 4 - 3 * 4
        assertEquals(3, bytes[countAt + 3].toInt())
        assertEquals(3, bytes[askedAt + 3].toInt())
        bytes[countAt + 3] = 4
        assertThrows(FrameException::class.java) { reader(bytes).readFrame() }
        val asked = bytesOf(four)
        asked[askedAt + 3] = 4
        assertThrows(FrameException::class.java) { reader(asked).readFrame() }
        assertThrows(IllegalArgumentException::class.java) { bytesOf(visit(photo(), photo(), photo(), photo())) }
    }

    /** [frame]'s bytes without its last [count], as a phone that wrote no more would send them. */
    private fun cut(
        frame: Frame,
        count: Int,
    ): ByteArray {
        val bytes = bytesOf(frame)
        val out = ByteArrayOutputStream()
        DataOutputStream(out).use {
            it.writeInt(bytes.size - 5 - count)
            it.write(bytes, 4, bytes.size - 4 - count)
        }
        return out.toByteArray()
    }

    @Test
    fun `a 0_7_0 hub's VISIT, without the cameras' fields, reads as its one camera, Camera 1`() {
        val old = visit(photo())
        val read = reader(cut(old, 4 + 4 + 3 * 4 + 4)).readFrame() as Frame.Visit
        assertEquals(1, read.main)
        assertEquals(listOf(1), read.asked)
        assertEquals(1, read.photos.single().number)
        assertTrue(read.complete)
        val handheld =
            Frame.Visit(
                7,
                "visit-1",
                "0.7.0",
                1180,
                0,
                listOf(VisitPhoto(null, 1, 1, null, null, emptyList())),
            )
        val readHandheld = reader(cut(handheld, 4 + 4 + 4)).readFrame() as Frame.Visit
        assertEquals(0, readHandheld.main)
        assertEquals(emptyList<Int>(), readHandheld.asked)
        assertEquals(0, readHandheld.photos.single().number)
    }

    @Test
    fun `a 0_7_0 remote's VISIT_EDIT names no camera, and one that names none is written as 0_7_0 wrote it`() {
        val named = Frame.VisitEdit("visit-1", 2, false, listOf(edited), scoring = 2)
        val unnamed = named.copy(scoring = null)
        assertEquals(unnamed, reader(cut(named, 4)).readFrame())
        assertArrayEquals(cut(named, 4), bytesOf(unnamed))
    }

    @Test
    fun `a VISIT with more Darts than any Photo holds is refused`() {
        val bytes = bytesOf(visit(photo(darts = MAX_VISIT_DARTS + 1)))
        assertThrows(FrameException::class.java) { reader(bytes).readFrame() }
    }

    @Test
    fun `a Photo declared longer than its frame is refused before it is allocated`() {
        val bytes = bytesOf(visit(photo()))
        val jpegSizeAt =
            5 + 4 + (2 + "visit-1".length) + (2 + "0.7.0".length) + 4 + 4 + 4 + (2 + 64) + 4 + 4
        assertEquals(2, bytes[jpegSizeAt + 3].toInt())
        bytes[jpegSizeAt] = 0x7F
        assertThrows(FrameException::class.java) { reader(bytes).readFrame() }
    }

    @Test
    fun `each frame type is held to its own bound before anything is allocated`() {
        assertThrows(FrameException::class.java) { reader(raw(MAX_FRAME_BYTES, 99)).readFrame() }
        assertThrows(FrameException::class.java) { reader(raw(1, 2)).readFrame() }
        assertThrows(FrameException::class.java) { reader(raw(257, 8)).readFrame() }
        assertThrows(FrameException::class.java) { reader(raw(MAX_EDIT_BYTES + 1, 12)).readFrame() }
        assertThrows(FrameException::class.java) { reader(raw(MAX_HELLO_BYTES + 1, 1)).readFrame() }
    }

    private fun historyVisit(
        id: String,
        darts: Int = 3,
    ) = HistoryVisit(
        visitId = id,
        readAt = 1_765_000_000_000,
        readBy = "0.7.0",
        revision = 2,
        entered = false,
        corrected = true,
        scoring = 0,
        darts = List(darts) { edited.copy(number = it + 1) },
        photos = listOf(HistoryPhoto("photo-$id", "AB".repeat(32), 2048, 1536, kept = true, DoubleArray(9) { 1.0 })),
    )

    @Test
    fun `every history frame survives a round trip`() {
        val push = Frame.VisitPush("visit-2", 1_765_000_000_000, "0.7.0", 3, true, 0, listOf(edited), listOf(photo()))
        val input =
            reader(
                bytesOf(
                    Frame.History(5, Long.MAX_VALUE, MAX_HISTORY_VISITS),
                    Frame.HistoryPage(5, listOf(historyVisit("a"), historyVisit("b", darts = 0))),
                    Frame.PhotoGet(6, "photo-a", thumbnail = true),
                    push,
                    Frame.VisitDelete("visit-2"),
                    Frame.Ack("visit-2", DELETED_REVISION),
                ),
            )
        assertEquals(Frame.History(5, Long.MAX_VALUE, MAX_HISTORY_VISITS), input.readFrame())
        val page = input.readFrame() as Frame.HistoryPage
        assertEquals(listOf("a", "b"), page.visits.map { it.visitId })
        assertEquals(3, page.visits[0].darts.size)
        assertEquals(edited, page.visits[0].darts[0])
        assertTrue(page.visits[0].corrected)
        assertEquals(
            "photo-a",
            page.visits[0]
                .photos
                .single()
                .photoId,
        )
        assertTrue(
            page.visits[0]
                .photos
                .single()
                .kept,
        )
        assertEquals(Frame.PhotoGet(6, "photo-a", true), input.readFrame())
        val pushed = input.readFrame() as Frame.VisitPush
        assertEquals("visit-2", pushed.visitId)
        assertEquals(3, pushed.revision)
        assertTrue(pushed.entered)
        assertEquals(listOf(edited), pushed.darts)
        assertArrayEquals(photo().jpeg, pushed.photos.single().jpeg)
        assertEquals(Frame.VisitDelete("visit-2"), input.readFrame())
        assertEquals(Frame.Ack("visit-2", DELETED_REVISION), input.readFrame())
    }

    @Test
    fun `a HISTORY_PAGE carries each Photo's camera and reading, and a 0_7_0 hub's page reads without them`() {
        val read = ReadDart(10.0, 20.0, 1.0, 2.0, 0.9, Ring.TREBLE, 20)
        val cameras =
            HistoryVisit(
                "v",
                1_765_000_000_000,
                "0.8.0",
                0,
                false,
                false,
                1,
                listOf(edited),
                listOf(
                    HistoryPhoto("p1", "AB".repeat(32), 2048, 1536, true, null, number = 1),
                    HistoryPhoto("p3", "CD".repeat(32), 2048, 1536, true, DoubleArray(9) { 1.0 }, 3, listOf(read)),
                ),
            )
        val photos =
            (reader(bytesOf(Frame.HistoryPage(1, listOf(cameras)))).readFrame() as Frame.HistoryPage)
                .visits
                .single()
                .photos
        assertEquals(listOf(1, 3), photos.map { it.number })
        assertEquals(listOf(emptyList(), listOf(read)), photos.map { it.darts })

        val trailing = 2 * (4 + 4) + (8 * 5 + 2 + Ring.TREBLE.name.length + 4)
        val old = reader(cut(Frame.HistoryPage(1, listOf(cameras)), trailing)).readFrame() as Frame.HistoryPage
        assertEquals(
            listOf(0, 0),
            old.visits
                .single()
                .photos
                .map { it.number },
        )
        assertTrue(
            old.visits
                .single()
                .photos
                .all { it.darts.isEmpty() },
        )
    }

    @Test
    fun `a HISTORY_PAGE over 256 KiB is refused before the body is read`() {
        assertThrows(FrameException::class.java) { reader(raw(MAX_HISTORY_PAGE_BYTES + 1, 15)).readFrame() }
    }

    @Test
    fun `a HISTORY_PAGE of more than 50 Visits is refused`() {
        val bytes = bytesOf(Frame.HistoryPage(1, List(MAX_HISTORY_VISITS) { historyVisit("v$it", darts = 0) }))
        // The count follows the request id: patch it from 50 to 51.
        assertEquals(MAX_HISTORY_VISITS, bytes[5 + 4 + 3].toInt())
        bytes[5 + 4 + 3] = (MAX_HISTORY_VISITS + 1).toByte()
        assertThrows(FrameException::class.java) { reader(bytes).readFrame() }
    }

    @Test
    fun `the Hub's page stops at the newest Visits that fit 256 KiB, and always at 50`() {
        val heavy = List(MAX_HISTORY_VISITS) { historyVisit("v$it", darts = MAX_VISIT_DARTS) }
        val page = historyPage(1, heavy + historyVisit("more"))
        assertTrue(page.visits.size <= MAX_HISTORY_VISITS)
        assertEquals(heavy.take(page.visits.size).map { it.visitId }, page.visits.map { it.visitId })
        assertTrue(bytesOf(page).size - 5 <= MAX_HISTORY_PAGE_BYTES)
        reader(bytesOf(page)).readFrame()

        val huge = List(MAX_HISTORY_VISITS) { historyVisit("w$it", darts = MAX_VISIT_DARTS).copyWithLongId() }
        val trimmed = historyPage(2, huge)
        assertTrue(trimmed.visits.size < MAX_HISTORY_VISITS)
        assertTrue(bytesOf(trimmed).size - 5 <= MAX_HISTORY_PAGE_BYTES)
    }

    private fun HistoryVisit.copyWithLongId() =
        HistoryVisit(visitId + "x".repeat(6_000), readAt, readBy, revision, entered, corrected, scoring, darts, photos)
}
