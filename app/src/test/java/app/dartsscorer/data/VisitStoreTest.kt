package app.dartsscorer.data

import app.dartsscorer.link.EditedDart
import app.dartsscorer.link.Frame
import app.dartsscorer.link.ReadDart
import app.dartsscorer.link.UNKNOWN_REVISION
import app.dartsscorer.link.VisitPhoto
import app.dartsscorer.media.PhotoFiles
import app.dartsscorer.media.StoredFiles
import app.dartsscorer.scoring.Ring
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset

/**
 * `phase-H.md`, *Tests*: the revision order, the push and retention, over the store's rules with the
 * database and the files faked. Fails toward a late frame undoing a correction, a Visit lost or counted
 * twice, or a Photo the player kept deleted.
 */
class VisitStoreTest {
    private val zone: ZoneId = ZoneOffset.UTC
    private var now: Instant = at(2026, 12, 10, 21, 14)
    private val dao = FakeVisitDao()
    private val files = FakeFiles()
    private val store = VisitStore({ dao }, { dao.visits.isNotEmpty() }, files, { now }, { zone })

    private fun at(
        year: Int,
        month: Int,
        day: Int,
        hour: Int,
        minute: Int,
    ): Instant = LocalDateTime.of(year, month, day, hour, minute).toInstant(ZoneOffset.UTC)

    private val treble20 = ReadDart(100.0, 200.0, 0.0, 103.0, 0.9, Ring.TREBLE, 20)
    private val photo = VisitPhoto(null, 2048, 1536, null, DoubleArray(9) { 1.0 }, listOf(treble20))

    private fun visit(id: String) = Frame.Visit(1, id, "0.7.0", 1200, 0, listOf(photo))

    private fun edit(
        id: String,
        revision: Int,
        ring: Ring,
    ) = Frame.VisitEdit(id, revision, false, listOf(EditedDart(1, 1.0, 2.0, ring, 20, false, true, false, false, null)))

    private fun push(
        id: String,
        revision: Int = 1,
        darts: List<EditedDart> = readingDarts(photo),
    ) = Frame.VisitPush(
        id,
        now.toEpochMilli(),
        "0.7.0",
        revision,
        false,
        0,
        darts,
        listOf(photo.withJpeg()),
    )

    private fun VisitPhoto.withJpeg() = VisitPhoto(camera, width, height, byteArrayOf(1, 2, 3), toBoard, darts)

    @Test
    fun `a Visit's reading is revision 0 with its Score`() =
        runTest {
            store.read(visit("v"))
            val row = dao.visits.getValue("v")
            assertEquals(0, row.revision)
            assertEquals(60, row.score)
            assertEquals(ReadOn.HUB, row.readOn)
            assertFalse(row.waiting)
        }

    @Test
    fun `an edit at or below the stored revision never overwrites it`() =
        runTest {
            store.read(visit("v"))
            assertEquals(2, store.edit(edit("v", 2, Ring.DOUBLE)))
            assertEquals(2, store.edit(edit("v", 2, Ring.SINGLE)))
            assertEquals(2, store.edit(edit("v", 1, Ring.SINGLE)))
            assertEquals(40, dao.visits.getValue("v").score)
            assertEquals(3, store.edit(edit("v", 3, Ring.SINGLE)))
            assertEquals(20, dao.visits.getValue("v").score)
        }

    private fun camera(
        number: Int,
        board: Boolean = true,
    ) = VisitPhoto(
        "cam$number",
        2048,
        1536,
        byteArrayOf(number.toByte()),
        if (board) DoubleArray(9) { 1.0 } else null,
        if (board) listOf(treble20.copy(segment = number)) else emptyList(),
        number,
    )

    /** A `TAKE`'s `VISIT` as [photos] stand so far, [scoring] by index among them. */
    private fun take(
        scoring: Int,
        vararg photos: VisitPhoto,
    ) = Frame.Visit(1, "t", "0.8.0", 1200, scoring, photos.toList(), main = 2, asked = listOf(1, 2, 3))

    @Test
    fun `each camera's Photo keeps its place by camera however late it comes`() =
        runTest {
            val first = take(0, camera(2))
            store.read(first)
            store.keepPhotos(first, listOf(camera(2).jpeg))
            val later = take(1, camera(1), camera(2), camera(3))
            store.keepPhotos(later, listOf(camera(1).jpeg, null, camera(3).jpeg))
            assertEquals(
                mapOf("cam1" to 0, "cam2" to 1, "cam3" to 2),
                dao.photos.values.associate {
                    it.camera to
                        it.position
                },
            )
            assertEquals("the main camera scores, at Camera 2's place", 1, dao.visits.getValue("t").scoring)
            val listed = store.page(Long.MAX_VALUE, 10).single()
            assertEquals("cam2", listed.photos[listed.scoring].camera)
            assertEquals(listOf(1, 2, 3), listed.photos.map { it.number })
            assertEquals(listOf(1, 2, 3), listed.photos.map { it.darts.single().segment })
        }

    @Test
    fun `a later camera takes over the scoring only while nothing corrected the Visit`() =
        runTest {
            store.read(take(0, camera(2, board = false)))
            assertTrue(store.rescore(take(0, camera(1), camera(2, board = false))))
            assertEquals(0, dao.visits.getValue("t").scoring)
            assertEquals(3, dao.visits.getValue("t").score)
            store.edit(Frame.VisitEdit("t", 1, false, readingDarts(camera(1)), 1))
            assertFalse(store.rescore(take(2, camera(1), camera(2, board = false), camera(3))))
            assertEquals(0, dao.visits.getValue("t").scoring)
        }

    @Test
    fun `an edit that names a camera moves the scoring to it, and one that names none leaves it`() =
        runTest {
            store.read(take(1, camera(1), camera(2)))
            store.edit(Frame.VisitEdit("t", 1, false, readingDarts(camera(1)), 1))
            assertEquals(0, dao.visits.getValue("t").scoring)
            store.edit(Frame.VisitEdit("t", 2, false, readingDarts(camera(1)), null))
            assertEquals(0, dao.visits.getValue("t").scoring)
            store.edit(Frame.VisitEdit("t", 3, false, readingDarts(camera(3)), 3))
            assertEquals(2, dao.visits.getValue("t").scoring)
        }

    @Test
    fun `an edit of a Visit the Hub does not hold is not taken as stored`() =
        runTest {
            store.read(visit("v"))
            assertEquals(UNKNOWN_REVISION, store.edit(edit("other", 1, Ring.DOUBLE)))
            assertNull(dao.visits["other"])
        }

    @Test
    fun `a repeated push is stored once`() =
        runTest {
            assertEquals(1, store.push(push("p", revision = 1)))
            assertEquals(1, store.push(push("p", revision = 1)))
            assertEquals(1, dao.visits.size)
            assertEquals(1, dao.visits.getValue("p").revision)
            assertEquals(ReadOn.REMOTE, dao.visits.getValue("p").readOn)
            assertEquals(1, dao.photos.size)
            assertEquals("a repeated push leaves no stray files", 2, files.stored.size)
        }

    @Test
    fun `a push at a higher revision of a Visit already held applies the correction, and a lower one does not`() =
        runTest {
            store.push(push("p", revision = 1))
            assertEquals(3, store.push(push("p", revision = 3, darts = edit("p", 3, Ring.DOUBLE).darts)))
            assertEquals(40, dao.visits.getValue("p").score)
            assertEquals(3, store.push(push("p", revision = 2)))
            assertEquals(40, dao.visits.getValue("p").score)
            assertEquals(1, dao.photos.size)
            assertEquals("a repeated push leaves no stray files", 2, files.stored.size)
        }

    @Test
    fun `a READ whose VISIT a silent drop lost, read and pushed by the Remote under its id, is one Visit`() =
        runTest {
            val remoteDao = FakeVisitDao()
            val remote = VisitStore({ remoteDao }, { remoteDao.visits.isNotEmpty() }, FakeFiles(), { now }, { zone })

            assertTrue(store.read(visit("v")))
            store.keepPhotos(visit("v"), listOf(byteArrayOf(1)))
            remote.keepWaiting("photos/screen.jpg", photo, "0.7.0", visitId = "v")
            remote.waiting().forEach { store.push(it) }

            assertEquals(listOf("v"), dao.visits.keys.toList())
            assertEquals("the Hub keeps its own copy", ReadOn.HUB, dao.visits.getValue("v").readOn)
            assertEquals(1, dao.photos.size)
            assertEquals(2, files.stored.size)
        }

    @Test
    fun `a correction the Remote made to that Visit while the Hub was away still lands`() =
        runTest {
            store.read(visit("v"))
            assertEquals(1, store.push(push("v", revision = 1, darts = edit("v", 1, Ring.DOUBLE).darts)))
            assertEquals(1, dao.visits.size)
            assertEquals(40, dao.visits.getValue("v").score)
        }

    @Test
    fun `a READ the Hub finishes after the push of its id keeps the pushed Visit and no second Photo`() =
        runTest {
            store.push(push("v"))
            assertFalse(store.read(visit("v")))
            assertEquals(ReadOn.REMOTE, dao.visits.getValue("v").readOn)
            assertEquals(1, dao.photos.size)
        }

    @Test
    fun `a waiting Visit is deleted only on an ACK naming its id`() =
        runTest {
            val first = store.keepWaiting("photos/screen.jpg", photo, "0.7.0")
            val second = store.keepWaiting("photos/screen.jpg", photo, "0.7.0")
            assertEquals(2, store.waiting().size)

            store.delivered("someone-else")
            assertEquals(2, store.waiting().size)

            store.delivered(first)
            assertEquals(listOf(second), store.waiting().map { it.visitId })
            assertNull(dao.visits[first])
            assertEquals(2, files.stored.size)
        }

    @Test
    fun `an ACK never deletes a Visit that is not waiting`() =
        runTest {
            store.read(visit("hub"))
            store.delivered("hub")
            assertNotNull(dao.visits["hub"])
        }

    @Test
    fun `a waiting Visit carries its own copy of the Photo and its latest correction`() =
        runTest {
            val id = store.keepWaiting("photos/screen.jpg", photo, "0.7.0")
            store.editWaiting(id, 1, false, edit(id, 1, Ring.DOUBLE).darts)
            val pushed = store.waiting().single()
            assertEquals(1, pushed.revision)
            assertEquals(Ring.DOUBLE, pushed.darts.single().ring)
            assertTrue(
                pushed.photos
                    .single()
                    .jpeg!!
                    .isNotEmpty(),
            )
            assertFalse(files.stored.contains("photos/screen.jpg"))
        }

    @Test
    fun `retention takes the Photos past 30 days, files then paths, and no row`() =
        runTest {
            now = at(2026, 11, 9, 23, 59)
            store.read(visit("old"))
            store.keepPhotos(visit("old"), listOf(byteArrayOf(1)))
            now = at(2026, 11, 10, 0, 1)
            store.read(visit("kept"))
            store.keepPhotos(visit("kept"), listOf(byteArrayOf(2)))

            now = at(2026, 12, 10, 21, 14)
            store.forgetOldPhotos()

            assertEquals(setOf("old", "kept"), dao.visits.keys)
            val old = dao.photos.values.single { it.visitId == "old" }
            val kept = dao.photos.values.single { it.visitId == "kept" }
            assertNull(old.path)
            assertNull(old.thumbnail)
            assertNotNull(kept.path)
            assertEquals(listOf(kept.path, kept.thumbnail), files.stored)
        }

    @Test
    fun `Delete all Photos keeps every Visit and its Score`() =
        runTest {
            store.read(visit("v"))
            store.keepPhotos(visit("v"), listOf(byteArrayOf(1)))
            store.forgetAllPhotos()
            assertEquals(60, dao.visits.getValue("v").score)
            assertNull(
                dao.photos.values
                    .single()
                    .path,
            )
            assertTrue(files.stored.isEmpty())
        }

    @Test
    fun `a phone with no database creates none by reading`() =
        runTest {
            val created = mutableListOf<Unit>()
            val fresh = VisitStore({ created.add(Unit).let { dao } }, { false }, files, { now }, { zone })
            assertTrue(fresh.page(Long.MAX_VALUE, 50).isEmpty())
            assertTrue(fresh.waiting().isEmpty())
            fresh.delivered("x")
            fresh.forgetOldPhotos()
            assertTrue(fresh.keptPathsNow().isEmpty())
            assertTrue(created.isEmpty())
        }

    @Test
    fun `a Photo is kept all of its 30th day after the Visit's, by the Visit's date not the hour`() {
        val visit = at(2026, 11, 10, 23, 59)
        assertFalse(photoPastKeeping(visit, at(2026, 11, 10, 23, 59), zone))
        assertFalse(photoPastKeeping(visit, at(2026, 12, 10, 23, 59), zone))
        assertTrue(photoPastKeeping(visit, at(2026, 12, 11, 0, 0), zone))
        assertFalse("a clock set back keeps it", photoPastKeeping(visit, at(2026, 1, 1, 0, 0), zone))
    }

    @Test
    fun `the window follows the Visit's day in the phone's zone`() {
        val visit = Instant.parse("2026-11-10T23:30:00Z")
        val warsaw = ZoneId.of("Europe/Warsaw")
        assertTrue("11 November in Warsaw", photoPastKeeping(visit, Instant.parse("2026-12-12T00:00:00Z"), warsaw))
        assertFalse("10 November in UTC", photoPastKeeping(visit, Instant.parse("2026-12-10T12:00:00Z"), zone))
    }
}

private class FakeFiles : PhotoFiles {
    val stored = mutableListOf<String>()
    private var next = 0

    override suspend fun keep(jpeg: ByteArray): StoredFiles = files()

    override suspend fun copy(photo: String): StoredFiles = files()

    private fun files(): StoredFiles {
        next += 1
        return StoredFiles("photos/$next.jpg", "thumbnails/$next.jpg").also { stored += listOf(it.photo, it.thumbnail) }
    }

    override suspend fun read(path: String): ByteArray? = if (path in stored) byteArrayOf(9) else null

    override suspend fun size(path: String): Long = 1

    override fun delete(path: String) {
        stored -= path
    }
}

private class FakeVisitDao : VisitDao() {
    val visits = linkedMapOf<String, VisitEntity>()
    val photos = linkedMapOf<String, PhotoEntity>()
    private val changes = MutableStateFlow(0)

    override suspend fun insertVisit(visit: VisitEntity): Long {
        if (visit.id in visits) return -1
        visits[visit.id] = visit
        changes.value += 1
        return visits.size.toLong()
    }

    override suspend fun insertPhoto(photo: PhotoEntity) {
        check(photo.visitId in visits) { "FOREIGN KEY constraint failed" }
        photos[photo.id] = photo
        changes.value += 1
    }

    override suspend fun edit(
        id: String,
        revision: Int,
        entered: Boolean,
        score: Int,
        darts: String,
    ): Int {
        val row = visits[id]?.takeIf { it.revision < revision } ?: return 0
        visits[id] = row.copy(revision = revision, entered = entered, score = score, darts = darts)
        return 1
    }

    override suspend fun editScoring(
        id: String,
        revision: Int,
        entered: Boolean,
        score: Int,
        darts: String,
        scoring: Int,
    ): Int {
        val row = visits[id]?.takeIf { it.revision < revision } ?: return 0
        visits[id] = row.copy(revision = revision, entered = entered, score = score, darts = darts, scoring = scoring)
        return 1
    }

    override suspend fun rescore(
        id: String,
        scoring: Int,
        score: Int,
        darts: String,
    ): Int {
        val row = visits[id]?.takeIf { it.revision == 0 } ?: return 0
        visits[id] = row.copy(scoring = scoring, score = score, darts = darts)
        return 1
    }

    override suspend fun revision(id: String): Int? = visits[id]?.revision

    override suspend fun visit(id: String): VisitEntity? = visits[id]

    override suspend fun page(
        before: Long,
        limit: Int,
    ): List<VisitEntity> =
        visits.values
            .filter {
                !it.waiting && it.readAt < before
            }.sortedByDescending { it.readAt }
            .take(limit)

    override fun waiting(): Flow<List<VisitEntity>> = changes.map { visits.values.filter { it.waiting } }

    override suspend fun waitingNow(): List<VisitEntity> = visits.values.filter { it.waiting }.sortedBy { it.readAt }

    override suspend fun photosOf(visitIds: List<String>): List<PhotoEntity> =
        photos.values.filter { it.visitId in visitIds }.sortedBy { it.position }

    override suspend fun photo(id: String): PhotoEntity? = photos[id]

    override suspend fun delete(id: String): Int {
        photos.values.removeAll { it.visitId == id }
        return if (visits.remove(id) != null) 1 else 0
    }

    override suspend fun keptPhotos(): List<KeptPhoto> =
        photos.values
            .filter { it.path != null || it.thumbnail != null }
            .map { KeptPhoto(it.id, it.path, it.thumbnail, visits.getValue(it.visitId).readAt) }

    override fun keptPhotosChanges(): Flow<List<KeptPhoto>> = changes.map { emptyList() }

    override fun keptPathsNow(): List<String> = photos.values.flatMap { listOfNotNull(it.path, it.thumbnail) }

    override suspend fun forgetFiles(id: String) {
        photos[id] = photos.getValue(id).copy(path = null, thumbnail = null)
    }
}
