package app.dartsscorer.data

import android.database.sqlite.SQLiteConstraintException
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * `docs/DOD.md`'s schema point 4 at version 1: rows written through Room are read back whole, on the
 * device's SQLite, under the rules the store leans on (the revision order, a push stored once, a
 * deleted Visit taking its Photos, retention clearing paths and keeping rows).
 */
@RunWith(AndroidJUnit4::class)
class VisitDaoTest {
    private val database =
        Room
            .inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java)
            .setJournalMode(RoomDatabase.JournalMode.TRUNCATE)
            .build()
    private val dao = database.visitDao()

    @After
    fun close() = database.close()

    private fun visit(
        id: String,
        readAt: Long = 1_000,
        waiting: Boolean = false,
    ) = VisitEntity(
        id = id,
        readAt = readAt,
        readOn = if (waiting) ReadOn.REMOTE else ReadOn.HUB,
        readBy = "0.7.0",
        scoring = 0,
        score = 81,
        darts = """[{"number":1,"ring":"TREBLE","segment":20}]""",
        revision = 0,
        entered = false,
        waiting = waiting,
    )

    private fun photo(
        id: String,
        visitId: String,
    ) = PhotoEntity(
        id = id,
        visitId = visitId,
        position = 0,
        camera = "AB".repeat(32),
        path = "photos/$id.jpg",
        thumbnail = "thumbnails/$id.jpg",
        width = 2048,
        height = 1536,
        boardFound = true,
        reading = """{"toBoard":[1.0,0.0,0.0,0.0,1.0,0.0,0.0,0.0,1.0]}""",
    )

    @Test
    fun aVisitAndItsPhotoReadBackWhole() =
        runTest {
            assertTrue(dao.insertWhole(visit("v"), listOf(photo("p", "v"))))
            assertEquals(visit("v"), dao.visit("v"))
            assertEquals(listOf(photo("p", "v")), dao.photosOf(listOf("v")))
            assertEquals(photo("p", "v"), dao.photo("p"))
            assertEquals(listOf(visit("v")), dao.page(Long.MAX_VALUE, 50))
        }

    @Test
    fun aRepeatedInsertStoresNothingTwice() =
        runTest {
            assertTrue(dao.insertWhole(visit("v"), listOf(photo("p", "v"))))
            assertFalse(dao.insertWhole(visit("v").copy(score = 5), listOf(photo("q", "v"))))
            assertEquals(81, dao.visit("v")!!.score)
            assertEquals(listOf("p"), dao.photosOf(listOf("v")).map { it.id })
        }

    @Test
    fun aVisitHoldsOnePhotoAtEachPosition() =
        runTest {
            dao.insertWhole(visit("v"), listOf(photo("p", "v")))
            assertThrows(SQLiteConstraintException::class.java) { runBlocking { dao.insertPhoto(photo("q", "v")) } }
            assertEquals(listOf("p"), dao.photosOf(listOf("v")).map { it.id })
        }

    @Test
    fun onlyAHigherRevisionReplacesTheStoredOne() =
        runTest {
            dao.insertVisit(visit("v"))
            assertEquals(1, dao.edit("v", 2, false, 40, "[]"))
            assertEquals(0, dao.edit("v", 2, false, 1, "[]"))
            assertEquals(0, dao.edit("v", 1, false, 1, "[]"))
            assertEquals(40, dao.visit("v")!!.score)
            assertEquals(2, dao.revision("v"))
        }

    @Test
    fun anotherCameraRescoresOnlyAnUncorrectedVisit() =
        runTest {
            dao.insertVisit(visit("v"))
            assertEquals(1, dao.rescore("v", 1, 60, "[]"))
            assertEquals(1, dao.visit("v")!!.scoring)
            assertEquals(60, dao.visit("v")!!.score)
            assertEquals(1, dao.edit("v", 1, true, 40, "[]"))
            assertEquals(0, dao.rescore("v", 2, 5, "[]"))
            assertEquals(1, dao.visit("v")!!.scoring)
            assertEquals(40, dao.visit("v")!!.score)
        }

    @Test
    fun onlyAHigherRevisionMovesTheScoringPhoto() =
        runTest {
            dao.insertVisit(visit("v"))
            assertEquals(1, dao.editScoring("v", 2, false, 60, "[]", 1))
            assertEquals(0, dao.editScoring("v", 2, false, 5, "[]", 2))
            assertEquals(0, dao.editScoring("v", 1, false, 5, "[]", 2))
            assertEquals(1, dao.visit("v")!!.scoring)
            assertEquals(60, dao.visit("v")!!.score)
            assertEquals(2, dao.revision("v"))
        }

    @Test
    fun pagesAreNewestFirstAndLeaveWaitingVisitsOut() =
        runTest {
            dao.insertVisit(visit("old", readAt = 1))
            dao.insertVisit(visit("new", readAt = 3))
            dao.insertVisit(visit("waiting", readAt = 2, waiting = true))
            assertEquals(listOf("new", "old"), dao.page(Long.MAX_VALUE, 50).map { it.id })
            assertEquals(listOf("old"), dao.page(3, 50).map { it.id })
            assertEquals(listOf("waiting"), dao.waiting().first().map { it.id })
            assertEquals(listOf("waiting"), dao.waitingNow().map { it.id })
        }

    @Test
    fun deletingAVisitTakesItsPhotos() =
        runTest {
            dao.insertWhole(visit("v"), listOf(photo("p", "v")))
            assertEquals(1, dao.delete("v"))
            assertNull(dao.visit("v"))
            assertNull(dao.photo("p"))
        }

    @Test
    fun forgettingAPhotosFilesKeepsItsRowAndItsVisit() =
        runTest {
            dao.insertWhole(visit("v", readAt = 7), listOf(photo("p", "v")))
            assertEquals(listOf(KeptPhoto("p", "photos/p.jpg", "thumbnails/p.jpg", 7)), dao.keptPhotos())
            assertEquals(setOf("photos/p.jpg", "thumbnails/p.jpg"), dao.keptPathsNow().toSet())
            dao.forgetFiles("p")
            assertTrue(dao.keptPhotos().isEmpty())
            assertNull(dao.photo("p")!!.path)
            assertEquals(81, dao.visit("v")!!.score)
        }
}
