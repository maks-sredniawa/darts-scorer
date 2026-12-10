package app.dartsscorer.data

import android.util.Log
import app.dartsscorer.link.EditedDart
import app.dartsscorer.link.Frame
import app.dartsscorer.link.HistoryPhoto
import app.dartsscorer.link.HistoryVisit
import app.dartsscorer.link.HubHistory
import app.dartsscorer.link.UNKNOWN_REVISION
import app.dartsscorer.link.VisitOutbox
import app.dartsscorer.link.VisitPhoto
import app.dartsscorer.link.editWins
import app.dartsscorer.media.PhotoFiles
import app.dartsscorer.media.StoredFiles
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import java.time.Instant
import java.time.ZoneId
import java.util.UUID

/**
 * The Visits a Hub keeps, and those a Remote holds until its Hub has them (ADR-0010, decisions 7 and
 * 9). The database is opened, and so created, only by a write or by a read on a phone where it already
 * exists: a Player's phone never gets one (`phase-H.md` D5 (b)).
 *
 * @param dao opens the database on first use, behind the launch gate.
 * @param exists whether the database file is already on this phone.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class VisitStore(
    private val dao: () -> VisitDao,
    private val exists: () -> Boolean,
    private val files: PhotoFiles,
    private val clock: () -> Instant = Instant::now,
    private val zone: () -> ZoneId = ZoneId::systemDefault,
) : HubHistory,
    VisitOutbox {
    private val opened = MutableStateFlow(false)

    private fun open(): VisitDao = dao().also { opened.value = true }

    private val present: Boolean get() = opened.value || exists()

    /** Null where there is no database, so a read creates none. */
    private fun ifPresent(): VisitDao? = if (present) open() else null

    private fun <T> whenPresent(
        none: T,
        read: (VisitDao) -> Flow<T>,
    ): Flow<T> = opened.flatMapLatest { if (it || exists()) read(open()) else flowOf(none) }

    override suspend fun read(visit: Frame.Visit): Boolean {
        val scoring = visit.photos[visit.scoring]
        val darts = readingDarts(scoring)
        return open().insertVisit(
            VisitEntity(
                id = visit.visitId,
                readAt = clock().toEpochMilli(),
                readOn = ReadOn.HUB,
                readBy = visit.readBy,
                scoring = scoring.position(visit.scoring),
                score = darts.total(),
                darts = encodeDarts(darts),
                revision = 0,
                entered = false,
                waiting = false,
            ),
        ) != -1L
    }

    override suspend fun rescore(visit: Frame.Visit): Boolean {
        val scoring = visit.photos[visit.scoring]
        val darts = readingDarts(scoring)
        return open().rescore(visit.visitId, scoring.position(visit.scoring), darts.total(), encodeDarts(darts)) > 0
    }

    override suspend fun keepPhotos(
        visit: Frame.Visit,
        jpegs: List<ByteArray?>,
    ) {
        visit.photos.forEachIndexed { index, photo ->
            val jpeg = jpegs.getOrNull(index) ?: return@forEachIndexed
            val kept = files.keep(jpeg)
            val position = photo.position(index)
            try {
                open().insertPhoto(photo.row(visit.visitId, position, kept))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Photo $position of ${visit.visitId} not stored", e)
                forget(kept)
            }
        }
    }

    override suspend fun edit(edit: Frame.VisitEdit): Int {
        val dao = open()
        val held = dao.revision(edit.visitId) ?: return UNKNOWN_REVISION
        if (!editWins(held, edit.revision)) return held
        val score = edit.darts.total()
        val darts = encodeDarts(edit.darts)
        when (val camera = edit.scoring) {
            null -> dao.edit(edit.visitId, edit.revision, edit.entered, score, darts)
            else -> dao.editScoring(edit.visitId, edit.revision, edit.entered, score, darts, positionOf(camera))
        }
        return dao.revision(edit.visitId) ?: UNKNOWN_REVISION
    }

    override suspend fun push(push: Frame.VisitPush): Int {
        val dao = open()
        dao.revision(push.visitId)?.let { held ->
            if (editWins(held, push.revision)) {
                dao.edit(push.visitId, push.revision, push.entered, push.darts.total(), encodeDarts(push.darts))
            }
            return dao.revision(push.visitId) ?: held
        }
        val kept = push.photos.map { photo -> photo.jpeg?.let { files.keep(it) } }
        val visit =
            VisitEntity(
                id = push.visitId,
                readAt = push.readAt,
                readOn = ReadOn.REMOTE,
                readBy = push.readBy,
                scoring = push.scoring,
                score = push.darts.total(),
                darts = encodeDarts(push.darts),
                revision = push.revision,
                entered = push.entered,
                waiting = false,
            )
        val photos = push.photos.mapIndexed { position, photo -> photo.row(push.visitId, position, kept[position]) }
        if (!dao.insertWhole(visit, photos)) kept.filterNotNull().forEach(::forget)
        return dao.revision(push.visitId) ?: push.revision
    }

    override suspend fun page(
        before: Long,
        limit: Int,
    ): List<HistoryVisit> {
        val dao = ifPresent() ?: return emptyList()
        return dao.page(before, limit).withPhotos(dao)
    }

    override suspend fun photo(
        photoId: String,
        thumbnail: Boolean,
    ): ByteArray? {
        val row = ifPresent()?.photo(photoId) ?: return null
        return (if (thumbnail) row.thumbnail else row.path)?.let { files.read(it) }
    }

    override suspend fun delete(visitId: String) {
        val dao = ifPresent() ?: return
        dao.photosOf(listOf(visitId)).forEach { photo ->
            listOfNotNull(photo.path, photo.thumbnail).forEach(files::delete)
        }
        dao.delete(visitId)
    }

    /**
     * A Visit read on this Remote while its Hub was away: its own copy of [photo], the Visit screen's,
     * and the reading as revision 0, marked waiting. [visitId] is the one a failed `READ` already gave
     * the Hub, so the Hub absorbs the push if that `READ` reached it after all. Its id.
     */
    suspend fun keepWaiting(
        photo: String,
        reading: VisitPhoto,
        readBy: String,
        visitId: String = UUID.randomUUID().toString(),
    ): String {
        val kept = files.copy(photo)
        val darts = readingDarts(reading)
        val inserted =
            open().insertWhole(
                VisitEntity(
                    id = visitId,
                    readAt = clock().toEpochMilli(),
                    readOn = ReadOn.REMOTE,
                    readBy = readBy,
                    scoring = 0,
                    score = darts.total(),
                    darts = encodeDarts(darts),
                    revision = 0,
                    entered = false,
                    waiting = true,
                ),
                listOf(reading.row(visitId, 0, kept)),
            )
        if (!inserted) forget(kept)
        return visitId
    }

    /** A correction on this Remote of a Visit still waiting; it is the Visit's only editor until the Hub has it. */
    suspend fun editWaiting(
        visitId: String,
        revision: Int,
        entered: Boolean,
        darts: List<EditedDart>,
    ) {
        ifPresent()?.edit(visitId, revision, entered, darts.total(), encodeDarts(darts))
    }

    /** The Visits this Remote holds for its Hub, newest first. */
    val waiting: Flow<List<HistoryVisit>> =
        whenPresent(emptyList()) { dao -> dao.waiting().map { it.withPhotos(dao) } }

    suspend fun waitingVisit(visitId: String): HistoryVisit? {
        val dao = ifPresent() ?: return null
        val visit = dao.visit(visitId)?.takeIf { it.waiting } ?: return null
        return listOf(visit).withPhotos(dao).single()
    }

    override suspend fun waiting(): List<Frame.VisitPush> {
        val dao = ifPresent() ?: return emptyList()
        return dao.waitingNow().map { visit ->
            val photos =
                dao.photosOf(listOf(visit.id)).map { photo ->
                    val reading = decodeReading(photo.reading)
                    VisitPhoto(
                        camera = photo.camera,
                        width = photo.width,
                        height = photo.height,
                        jpeg = photo.path?.let { files.read(it) },
                        toBoard = reading.toBoard?.toDoubleArray(),
                        darts = reading.readDarts(),
                    )
                }
            Frame.VisitPush(
                visit.id,
                visit.readAt,
                visit.readBy,
                visit.revision,
                visit.entered,
                visit.scoring,
                decodeDarts(visit.darts),
                photos,
            )
        }
    }

    override suspend fun delivered(visitId: String) {
        val dao = ifPresent() ?: return
        if (dao.visit(visitId)?.waiting == true) delete(visitId)
    }

    /** At start-up on the Hub (`phase-H.md` D3): each Photo past keeping loses its files, then its paths; no row goes. */
    suspend fun forgetOldPhotos() {
        val dao = ifPresent() ?: return
        val now = clock()
        dao
            .keptPhotos()
            .filter { photoPastKeeping(Instant.ofEpochMilli(it.readAt), now, zone()) }
            .forEach { forget(dao, it) }
    }

    /** Settings' *Delete all Photos*: every Visit and its Score stays. */
    suspend fun forgetAllPhotos() {
        val dao = ifPresent() ?: return
        dao.keptPhotos().forEach { forget(dao, it) }
    }

    /** The bytes the kept Photos and their thumbnails take. */
    val keptBytes: Flow<Long> =
        whenPresent(0L) { dao ->
            dao.keptPhotosChanges().map { photos ->
                photos.sumOf { photo -> listOfNotNull(photo.path, photo.thumbnail).sumOf { files.size(it) } }
            }
        }

    /** The files rows point at, which the Visit screen's sweep of `photos/` leaves alone; blocking. */
    fun keptPathsNow(): Set<String> = if (present) open().keptPathsNow().toSet() else emptySet()

    private suspend fun forget(
        dao: VisitDao,
        photo: KeptPhoto,
    ) {
        listOfNotNull(photo.path, photo.thumbnail).forEach(files::delete)
        dao.forgetFiles(photo.id)
    }

    private fun forget(kept: StoredFiles) {
        files.delete(kept.photo)
        files.delete(kept.thumbnail)
    }

    private suspend fun List<VisitEntity>.withPhotos(dao: VisitDao): List<HistoryVisit> {
        if (isEmpty()) return emptyList()
        val photos = dao.photosOf(map { it.id }).groupBy { it.visitId }
        return map { visit ->
            val own = photos[visit.id].orEmpty()
            val darts = decodeDarts(visit.darts)
            val readCount =
                own.firstOrNull { it.position == visit.scoring }?.let { decodeReading(it.reading).darts.size } ?: 0
            HistoryVisit(
                visitId = visit.id,
                readAt = visit.readAt,
                readBy = visit.readBy,
                revision = visit.revision,
                entered = visit.entered,
                corrected = !visit.entered && corrected(darts, readCount),
                scoring = own.indexOfFirst { it.position == visit.scoring }.coerceAtLeast(0),
                darts = darts,
                photos =
                    own.map { photo ->
                        val reading = decodeReading(photo.reading)
                        HistoryPhoto(
                            photo.id,
                            photo.camera,
                            photo.width,
                            photo.height,
                            kept = photo.path != null,
                            toBoard = reading.toBoard?.toDoubleArray(),
                            number = if (photo.camera != null) photo.position + 1 else 0,
                            darts = reading.readDarts(),
                        )
                    },
            )
        }
    }

    private companion object {
        const val TAG = "VisitStore"
    }
}

/**
 * Where a Photo sits in its Visit: a camera's Photo at its *Camera 1* to *3* less one, so a `TAKE`'s
 * Photos keep their places however late each arrives; a handheld Photo at [index].
 */
internal fun VisitPhoto.position(index: Int): Int = if (number > 0) positionOf(number) else index

/** The position of camera [number]'s Photo, 0 for a handheld one. */
internal fun positionOf(number: Int): Int = (number - 1).coerceAtLeast(0)

private fun VisitPhoto.row(
    visitId: String,
    position: Int,
    kept: StoredFiles?,
) = PhotoEntity(
    id = UUID.randomUUID().toString(),
    visitId = visitId,
    position = position,
    camera = camera,
    path = kept?.photo,
    thumbnail = kept?.thumbnail,
    width = width,
    height = height,
    boardFound = toBoard != null,
    reading = encodeReading(this),
)
