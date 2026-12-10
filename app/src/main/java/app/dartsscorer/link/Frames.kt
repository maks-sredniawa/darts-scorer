package app.dartsscorer.link

import app.dartsscorer.camera.PhoneRole
import app.dartsscorer.scoring.Ring
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException

/** The highest version this build speaks: the Remote link's, negotiated by [linkVersion] (ADR-0010, decision 6). */
const val LINK_VERSION = 2

/**
 * The camera link's version, written by every camera-link `HELLO` from either end and the only one it
 * accepts: a 0.5.0 build reads nothing else (ADR-0010, decision 6).
 */
const val CAMERA_LINK_VERSION = 1

/** The lowest version the Remote link runs at: both of its ends exist only from version 2. */
const val REMOTE_LINK_FLOOR = 2

/** A declared length over this is refused before anything is allocated (ADR-0009, decision 3). */
const val MAX_FRAME_BYTES = 16 * 1024 * 1024

/** The first frame each side reads is a `HELLO`, read before the peer is known, so it is held far tighter. */
const val MAX_HELLO_BYTES = 512

/** A `VISIT` carries one Photo per camera, and a Hub has at most three (ADR-0010, decision 8). */
const val MAX_VISIT_PHOTOS = 3

/** More than any Photo holds; a list longer than this is refused before it is allocated. */
const val MAX_VISIT_DARTS = 32

/** A `VISIT_EDIT` carries Darts and no Photo. */
const val MAX_EDIT_BYTES = 64 * 1024

/** A page of the Hub's history carries no Photo (ADR-0010, decision 3). */
const val MAX_HISTORY_PAGE_BYTES = 256 * 1024

/** The most Visits a `HISTORY` asks for and a `HISTORY_PAGE` carries (`phase-H.md` §6). */
const val MAX_HISTORY_VISITS = 50

/** The revision an `ACK` names for a Visit the Hub has deleted. */
const val DELETED_REVISION = -1

/** The revision an `ACK` names for a Visit the Hub does not hold, so the Remote never takes it as stored. */
const val UNKNOWN_REVISION = -2

class FrameException(
    message: String,
) : IOException(message)

/** Why a Mounted camera answered a `CAPTURE` without a Photo. Sent by name. */
enum class CaptureError {
    NOT_READY,
    PERMISSION,
    BUSY,
    FAILED,
    UNKNOWN,
}

/**
 * A frame is a 4-byte length, a 1-byte type and that many bytes of body (ADR-0009, decision 3).
 * [Hello]'s first field is always the protocol version. From version 1 up its layout is frozen, a
 * newer one only appending after the proof, so a newer peer's `HELLO` is read whole, nonce and proof
 * included, and each link judges its version: the Remote link by [linkVersion], the camera link by
 * [cameraLinkAccepts]. Below version 1 it is [ForeignHello]; above [LINK_VERSION] so is one with a
 * role this build does not know; either is told so rather than dropped as garbage. An unknown role at
 * a version this build speaks is a malformed frame.
 */
sealed interface Frame {
    class Hello(
        val version: Int,
        val role: PhoneRole,
        val appVersion: String,
        /** Sent by the Player's phone in pairing mode only. */
        val nonce: ByteArray? = null,
        /** The Mounted camera's answer to [nonce]: [pairingProof]. */
        val proof: ByteArray? = null,
    ) : Frame

    class ForeignHello(
        val version: Int,
    ) : Frame

    data object Ping : Frame

    data object Pong : Frame

    data class Capture(
        val requestId: Int,
    ) : Frame

    class Photo(
        val requestId: Int,
        val takenAt: Long,
        val width: Int,
        val height: Int,
        val jpeg: ByteArray,
    ) : Frame

    data class Error(
        val requestId: Int,
        val code: CaptureError,
    ) : Frame

    /** The Mounted camera's answer to a phone it is not paired with, sent over the completed handshake. */
    data object NotPaired : Frame

    /**
     * The Remote asks its Hub for this Visit's Photo from the Hub's camera (ADR-0010, decision 3), to be
     * kept under [visitId], which the Remote chose.
     */
    data class Take(
        val requestId: Int,
        val visitId: String,
    ) : Frame

    /** A handheld Photo from the Remote, to be read on the Hub and kept under [visitId], which the Remote chose. */
    class Read(
        val requestId: Int,
        val visitId: String,
        val jpeg: ByteArray,
    ) : Frame

    /** The Hub's state, on change and with every `PONG`; [thermal] is `PowerManager`'s status, or -1. */
    data class Status(
        val camerasPaired: Int,
        val camerasConnected: Int,
        val reading: Boolean,
        val thermal: Int,
        val readMillis: Int,
    ) : Frame

    /**
     * A Visit read on the Hub, answering the `TAKE` or `READ` with [requestId]. A `TAKE` is answered
     * once the main camera's Photo is read and again, same [visitId], as each other camera's is
     * (ADR-0010, decision 8): [photos] are the cameras that answered so far, by number, [asked] the
     * numbers of every camera asked, [main] the main camera's number, 0 for a handheld Photo.
     */
    class Visit(
        val requestId: Int,
        val visitId: String,
        val readBy: String,
        val readMillis: Int,
        val scoring: Int,
        val photos: List<VisitPhoto>,
        val main: Int = 0,
        val asked: List<Int> = emptyList(),
    ) : Frame {
        /** Every camera asked has answered: no update follows. */
        val complete: Boolean get() = asked.all { number -> photos.any { it.number == number } }
    }

    /**
     * The Remote's corrected Visit, whole, at [revision], and the number of the camera whose Photo
     * [scoring] it, 0 for handheld; null from a 0.7.0 Remote, which never switches cameras.
     */
    data class VisitEdit(
        val visitId: String,
        val revision: Int,
        val entered: Boolean,
        val darts: List<EditedDart>,
        val scoring: Int? = null,
    ) : Frame

    /**
     * The revision of [visitId] the Hub holds after a `VISIT_EDIT` or a `VISIT_PUSH`;
     * [DELETED_REVISION] after a `VISIT_DELETE`, [UNKNOWN_REVISION] for an edit of a Visit it lacks.
     */
    data class Ack(
        val visitId: String,
        val revision: Int,
    ) : Frame

    /** The Remote asks for up to [limit] of the Hub's Visits read before [before], in epoch ms, newest first. */
    data class History(
        val requestId: Int,
        val before: Long,
        val limit: Int,
    ) : Frame

    class HistoryPage(
        val requestId: Int,
        val visits: List<HistoryVisit>,
    ) : Frame

    /** A stored Photo or its thumbnail, answered with a [Photo] or, when its files are gone, an [Error]. */
    data class PhotoGet(
        val requestId: Int,
        val photoId: String,
        val thumbnail: Boolean,
    ) : Frame

    /** A Visit the Remote read while its Hub was away, with its Photo, to be stored once (ADR-0010, decision 9). */
    class VisitPush(
        val visitId: String,
        val readAt: Long,
        val readBy: String,
        val revision: Int,
        val entered: Boolean,
        val scoring: Int,
        val darts: List<EditedDart>,
        val photos: List<VisitPhoto>,
    ) : Frame

    /** *Delete Visit* on the Remote's history, or a `TAKE` it gave up on: the Visit and its Photos go from the Hub. */
    data class VisitDelete(
        val visitId: String,
    ) : Frame
}

/** One Visit of a `HISTORY_PAGE`: its Darts as they stand, and its Photos without their pixels. */
class HistoryVisit(
    val visitId: String,
    val readAt: Long,
    val readBy: String,
    val revision: Int,
    val entered: Boolean,
    val corrected: Boolean,
    val scoring: Int,
    val darts: List<EditedDart>,
    val photos: List<HistoryPhoto>,
)

/**
 * [kept] is false once retention or *Delete all Photos* removed its files; [toBoard], [darts] and
 * [number] as in [VisitPhoto], [darts] the reading before any correction.
 */
class HistoryPhoto(
    val photoId: String,
    val camera: String?,
    val width: Int,
    val height: Int,
    val kept: Boolean,
    val toBoard: DoubleArray?,
    val number: Int = 0,
    val darts: List<ReadDart> = emptyList(),
)

/**
 * One Photo of a `VISIT`: [camera] is the Mounted camera's fingerprint and [number] its *Camera 1* to
 * *3*, null and 0 for a handheld Photo, which the Remote already holds and so comes without [jpeg]. A
 * camera without [jpeg] sent no Photo. [toBoard] is the homography's nine values, null when no Board
 * was found.
 */
class VisitPhoto(
    val camera: String?,
    val width: Int,
    val height: Int,
    val jpeg: ByteArray?,
    val toBoard: DoubleArray?,
    val darts: List<ReadDart>,
    val number: Int = 0,
)

/** The app's reading of one Dart: in Photo pixels, in Board mm, its confidence and its Score. */
data class ReadDart(
    val x: Double,
    val y: Double,
    val mmX: Double,
    val mmY: Double,
    val confidence: Double,
    val ring: Ring,
    val segment: Int,
)

/** A Dart as the Remote shows it after corrections; [read] is the app's reading, kept beside it. */
data class EditedDart(
    val number: Int,
    val x: Double?,
    val y: Double?,
    val ring: Ring,
    val segment: Int,
    val unsure: Boolean,
    val corrected: Boolean,
    val moved: Boolean,
    val filled: Boolean,
    val read: EditedRead?,
)

data class EditedRead(
    val x: Double,
    val y: Double,
    val ring: Ring,
    val segment: Int,
    val unsure: Boolean,
)

private const val HELLO = 1
private const val PING = 2
private const val PONG = 3
private const val CAPTURE = 4
private const val PHOTO = 5
private const val ERROR = 6
private const val NOT_PAIRED = 7
private const val TAKE = 8
private const val READ = 9
private const val STATUS = 10
private const val VISIT = 11
private const val VISIT_EDIT = 12
private const val ACK = 13
private const val HISTORY = 14
private const val HISTORY_PAGE = 15
private const val PHOTO_GET = 16
private const val VISIT_PUSH = 17
private const val VISIT_DELETE = 18

/** The largest body each type may declare; a type missing here is unknown. */
private val BODY_LIMITS =
    mapOf(
        HELLO to MAX_HELLO_BYTES,
        PING to 0,
        PONG to 0,
        CAPTURE to 4,
        PHOTO to MAX_FRAME_BYTES,
        ERROR to 256,
        NOT_PAIRED to 0,
        TAKE to 256,
        READ to MAX_FRAME_BYTES,
        STATUS to 64,
        VISIT to MAX_FRAME_BYTES,
        VISIT_EDIT to MAX_EDIT_BYTES,
        ACK to 256,
        HISTORY to 16,
        HISTORY_PAGE to MAX_HISTORY_PAGE_BYTES,
        PHOTO_GET to 256,
        VISIT_PUSH to MAX_FRAME_BYTES,
        VISIT_DELETE to 256,
    )

/**
 * Reads one frame. A truncated frame throws `EOFException`; one over [limit], over its type's own
 * bound or of an unknown type, [FrameException], before its body is allocated.
 */
fun DataInputStream.readFrame(limit: Int = MAX_FRAME_BYTES): Frame {
    val length = readInt()
    if (length < 0 || length > limit) throw FrameException("Frame of $length bytes refused")
    val type = readUnsignedByte()
    val bound = BODY_LIMITS[type] ?: throw FrameException("Unknown frame type $type")
    if (length > bound) throw FrameException("Frame type $type of $length bytes refused")
    val body = ByteArray(length).also { readFully(it) }
    val input = DataInputStream(ByteArrayInputStream(body))
    return when (type) {
        HELLO -> input.readHello()
        PING -> Frame.Ping
        PONG -> Frame.Pong
        CAPTURE -> Frame.Capture(input.readInt())
        PHOTO -> {
            val requestId = input.readInt()
            val takenAt = input.readLong()
            val width = input.readInt()
            val height = input.readInt()
            Frame.Photo(requestId, takenAt, width, height, input.readBytes())
        }
        ERROR -> {
            val requestId = input.readInt()
            val name = input.readUTF()
            Frame.Error(requestId, CaptureError.entries.firstOrNull { it.name == name } ?: CaptureError.UNKNOWN)
        }
        NOT_PAIRED -> Frame.NotPaired
        TAKE -> Frame.Take(input.readInt(), input.readUTF())
        READ -> {
            val requestId = input.readInt()
            val visitId = input.readUTF()
            Frame.Read(requestId, visitId, input.readBytes())
        }
        STATUS ->
            Frame.Status(input.readInt(), input.readInt(), input.readBoolean(), input.readInt(), input.readInt())
        VISIT -> input.readVisit()
        VISIT_EDIT -> input.readVisitEdit()
        ACK -> Frame.Ack(input.readUTF(), input.readInt())
        HISTORY -> Frame.History(input.readInt(), input.readLong(), input.readInt())
        HISTORY_PAGE -> input.readHistoryPage()
        PHOTO_GET -> Frame.PhotoGet(input.readInt(), input.readUTF(), input.readBoolean())
        VISIT_PUSH -> input.readVisitPush()
        VISIT_DELETE -> Frame.VisitDelete(input.readUTF())
        else -> throw FrameException("Unknown frame type $type")
    }
}

fun DataOutputStream.writeFrame(frame: Frame) {
    val body = ByteArrayOutputStream()
    val type =
        DataOutputStream(body).use { out ->
            when (frame) {
                is Frame.Hello -> {
                    out.writeInt(frame.version)
                    out.writeUTF(frame.role.name)
                    out.writeUTF(frame.appVersion)
                    out.writeOptional(frame.nonce)
                    out.writeOptional(frame.proof)
                    HELLO
                }
                is Frame.ForeignHello -> throw IllegalArgumentException("A foreign HELLO is only ever read")
                Frame.Ping -> PING
                Frame.Pong -> PONG
                is Frame.Capture -> {
                    out.writeInt(frame.requestId)
                    CAPTURE
                }
                is Frame.Photo -> {
                    out.writeInt(frame.requestId)
                    out.writeLong(frame.takenAt)
                    out.writeInt(frame.width)
                    out.writeInt(frame.height)
                    out.write(frame.jpeg)
                    PHOTO
                }
                is Frame.Error -> {
                    out.writeInt(frame.requestId)
                    out.writeUTF(frame.code.name)
                    ERROR
                }
                Frame.NotPaired -> NOT_PAIRED
                is Frame.Take -> {
                    out.writeInt(frame.requestId)
                    out.writeUTF(frame.visitId)
                    TAKE
                }
                is Frame.Read -> {
                    out.writeInt(frame.requestId)
                    out.writeUTF(frame.visitId)
                    out.write(frame.jpeg)
                    READ
                }
                is Frame.Status -> {
                    out.writeInt(frame.camerasPaired)
                    out.writeInt(frame.camerasConnected)
                    out.writeBoolean(frame.reading)
                    out.writeInt(frame.thermal)
                    out.writeInt(frame.readMillis)
                    STATUS
                }
                is Frame.Visit -> {
                    out.writeVisit(frame)
                    VISIT
                }
                is Frame.VisitEdit -> {
                    out.writeVisitEdit(frame)
                    VISIT_EDIT
                }
                is Frame.Ack -> {
                    out.writeUTF(frame.visitId)
                    out.writeInt(frame.revision)
                    ACK
                }
                is Frame.History -> {
                    out.writeInt(frame.requestId)
                    out.writeLong(frame.before)
                    out.writeInt(frame.limit)
                    HISTORY
                }
                is Frame.HistoryPage -> {
                    out.writeHistoryPage(frame)
                    HISTORY_PAGE
                }
                is Frame.PhotoGet -> {
                    out.writeInt(frame.requestId)
                    out.writeUTF(frame.photoId)
                    out.writeBoolean(frame.thumbnail)
                    PHOTO_GET
                }
                is Frame.VisitPush -> {
                    out.writeVisitPush(frame)
                    VISIT_PUSH
                }
                is Frame.VisitDelete -> {
                    out.writeUTF(frame.visitId)
                    VISIT_DELETE
                }
            }
        }
    writeInt(body.size())
    writeByte(type)
    body.writeTo(this)
    flush()
}

private fun DataInputStream.readHello(): Frame {
    val version = readInt()
    if (version < CAMERA_LINK_VERSION) return Frame.ForeignHello(version)
    val roleName = readUTF()
    val role = PhoneRole.entries.firstOrNull { it.name == roleName }
    if (role == null) {
        if (version > LINK_VERSION) return Frame.ForeignHello(version)
        throw FrameException("Unknown role $roleName")
    }
    return Frame.Hello(version, role, readUTF(), readOptional(), readOptional())
}

private fun DataOutputStream.writeVisit(visit: Frame.Visit) {
    require(visit.photos.size in 1..MAX_VISIT_PHOTOS) { "A VISIT carries 1 to $MAX_VISIT_PHOTOS Photos" }
    writeInt(visit.requestId)
    writeUTF(visit.visitId)
    writeUTF(visit.readBy)
    writeInt(visit.readMillis)
    writeInt(visit.scoring)
    writeVisitPhotos(visit.photos)
    writeVisitCameras(visit)
}

/**
 * Several cameras' fields, after everything a 0.7.0 phone reads, which ignores what follows: the
 * main camera's number, the numbers asked, and each Photo's number.
 */
private fun DataOutputStream.writeVisitCameras(visit: Frame.Visit) {
    require(visit.asked.size <= MAX_VISIT_PHOTOS) { "A VISIT asks at most $MAX_VISIT_PHOTOS cameras" }
    writeInt(visit.main)
    writeInt(visit.asked.size)
    visit.asked.forEach(::writeInt)
    visit.photos.forEach { writeInt(it.number) }
}

/** A 0.7.0 Hub's `VISIT` ends before them: its one camera is *Camera 1*, main and the only one asked. */
private fun DataInputStream.readVisitCameras(visit: Frame.Visit): Frame.Visit {
    val main: Int
    val asked: List<Int>
    val photos: List<VisitPhoto>
    if (available() == 0) {
        val camera = visit.photos.any { it.camera != null }
        main = if (camera) 1 else 0
        asked = if (camera) listOf(1) else emptyList()
        photos = visit.photos.map { if (it.camera != null) it.numbered(1) else it }
    } else {
        main = readInt()
        asked = List(readCount(MAX_VISIT_PHOTOS)) { readInt() }
        photos = visit.photos.map { it.numbered(readInt()) }
    }
    return Frame.Visit(
        visit.requestId,
        visit.visitId,
        visit.readBy,
        visit.readMillis,
        visit.scoring,
        photos,
        main,
        asked,
    )
}

private fun VisitPhoto.numbered(number: Int) = VisitPhoto(camera, width, height, jpeg, toBoard, darts, number)

private fun DataOutputStream.writeVisitPhotos(photos: List<VisitPhoto>) {
    writeInt(photos.size)
    for (photo in photos) {
        writeUTF(photo.camera ?: "")
        writeInt(photo.width)
        writeInt(photo.height)
        writeInt(photo.jpeg?.size ?: -1)
        photo.jpeg?.let(::write)
        writeToBoard(photo.toBoard)
        writeReadDarts(photo.darts)
    }
}

private fun DataOutputStream.writeReadDarts(darts: List<ReadDart>) {
    writeInt(darts.size)
    for (dart in darts) {
        writeDouble(dart.x)
        writeDouble(dart.y)
        writeDouble(dart.mmX)
        writeDouble(dart.mmY)
        writeDouble(dart.confidence)
        writeUTF(dart.ring.name)
        writeInt(dart.segment)
    }
}

private fun DataInputStream.readVisitPhotos(): List<VisitPhoto> {
    val count = readInt()
    if (count !in 1..MAX_VISIT_PHOTOS) throw FrameException("A Visit of $count Photos refused")
    return List(count) {
        val camera = readUTF().ifEmpty { null }
        val width = readInt()
        val height = readInt()
        val jpeg = readSized(readInt())
        val toBoard = readToBoard()
        val darts = List(readCount(MAX_VISIT_DARTS)) { readDart() }
        VisitPhoto(camera, width, height, jpeg, toBoard, darts)
    }
}

private fun DataOutputStream.writeToBoard(toBoard: DoubleArray?) {
    writeBoolean(toBoard != null)
    toBoard?.forEach(::writeDouble)
}

private fun DataInputStream.readToBoard(): DoubleArray? = if (readBoolean()) DoubleArray(9) { readDouble() } else null

private fun DataInputStream.readVisit(): Frame.Visit {
    val requestId = readInt()
    val visitId = readUTF()
    val readBy = readUTF()
    val readMillis = readInt()
    val scoring = readInt()
    val photos = readVisitPhotos()
    if (scoring !in photos.indices) throw FrameException("A VISIT scored by Photo $scoring of ${photos.size} refused")
    return readVisitCameras(Frame.Visit(requestId, visitId, readBy, readMillis, scoring, photos))
}

private fun DataInputStream.readDart(): ReadDart =
    ReadDart(readDouble(), readDouble(), readDouble(), readDouble(), readDouble(), readRing(), readInt())

private fun DataOutputStream.writeVisitEdit(edit: Frame.VisitEdit) {
    writeUTF(edit.visitId)
    writeInt(edit.revision)
    writeBoolean(edit.entered)
    writeEditedDarts(edit.darts)
    edit.scoring?.let(::writeInt)
}

private fun DataInputStream.readVisitEdit(): Frame.VisitEdit {
    val visitId = readUTF()
    val revision = readInt()
    val entered = readBoolean()
    val darts = readEditedDarts()
    val scoring = if (available() > 0) readInt() else null
    return Frame.VisitEdit(visitId, revision, entered, darts, scoring)
}

private fun DataOutputStream.writeEditedDarts(darts: List<EditedDart>) {
    writeInt(darts.size)
    for (dart in darts) {
        writeInt(dart.number)
        writeBoolean(dart.x != null && dart.y != null)
        if (dart.x != null && dart.y != null) {
            writeDouble(dart.x)
            writeDouble(dart.y)
        }
        writeUTF(dart.ring.name)
        writeInt(dart.segment)
        writeBoolean(dart.unsure)
        writeBoolean(dart.corrected)
        writeBoolean(dart.moved)
        writeBoolean(dart.filled)
        writeBoolean(dart.read != null)
        dart.read?.let { read ->
            writeDouble(read.x)
            writeDouble(read.y)
            writeUTF(read.ring.name)
            writeInt(read.segment)
            writeBoolean(read.unsure)
        }
    }
}

private fun DataInputStream.readEditedDarts(): List<EditedDart> =
    List(readCount(MAX_VISIT_DARTS)) {
        val number = readInt()
        val at = if (readBoolean()) readDouble() to readDouble() else null
        val ring = readRing()
        val segment = readInt()
        val unsure = readBoolean()
        val corrected = readBoolean()
        val moved = readBoolean()
        val filled = readBoolean()
        val read =
            if (readBoolean()) {
                EditedRead(readDouble(), readDouble(), readRing(), readInt(), readBoolean())
            } else {
                null
            }
        EditedDart(number, at?.first, at?.second, ring, segment, unsure, corrected, moved, filled, read)
    }

private fun DataOutputStream.writeVisitPush(push: Frame.VisitPush) {
    require(push.photos.size in 1..MAX_VISIT_PHOTOS) { "A VISIT_PUSH carries 1 to $MAX_VISIT_PHOTOS Photos" }
    writeUTF(push.visitId)
    writeLong(push.readAt)
    writeUTF(push.readBy)
    writeInt(push.revision)
    writeBoolean(push.entered)
    writeInt(push.scoring)
    writeEditedDarts(push.darts)
    writeVisitPhotos(push.photos)
}

private fun DataInputStream.readVisitPush(): Frame.VisitPush {
    val visitId = readUTF()
    val readAt = readLong()
    val readBy = readUTF()
    val revision = readInt()
    val entered = readBoolean()
    val scoring = readInt()
    val darts = readEditedDarts()
    val photos = readVisitPhotos()
    if (scoring !in photos.indices) throw FrameException("A VISIT_PUSH scored by Photo $scoring refused")
    return Frame.VisitPush(visitId, readAt, readBy, revision, entered, scoring, darts, photos)
}

private fun DataOutputStream.writeHistoryPage(page: Frame.HistoryPage) {
    require(page.visits.size <= MAX_HISTORY_VISITS) { "A HISTORY_PAGE carries at most $MAX_HISTORY_VISITS Visits" }
    writeInt(page.requestId)
    writeInt(page.visits.size)
    page.visits.forEach { writeHistoryVisit(it) }
    page.visits.forEach { writeHistoryCameras(it) }
}

/** Each Photo's camera number and reading, after everything a 0.7.0 phone reads, which ignores what follows. */
private fun DataOutputStream.writeHistoryCameras(visit: HistoryVisit) {
    visit.photos.forEach { photo ->
        writeInt(photo.number)
        writeReadDarts(photo.darts)
    }
}

/** A 0.7.0 Hub's `HISTORY_PAGE` ends before them: its Photos then carry no number and no reading. */
private fun DataInputStream.readHistoryCameras(visit: HistoryVisit): HistoryVisit {
    val photos =
        visit.photos.map { photo ->
            HistoryPhoto(
                photo.photoId,
                photo.camera,
                photo.width,
                photo.height,
                photo.kept,
                photo.toBoard,
                number = readInt(),
                darts = List(readCount(MAX_VISIT_DARTS)) { readDart() },
            )
        }
    return HistoryVisit(
        visit.visitId,
        visit.readAt,
        visit.readBy,
        visit.revision,
        visit.entered,
        visit.corrected,
        visit.scoring,
        visit.darts,
        photos,
    )
}

private fun DataOutputStream.writeHistoryVisit(visit: HistoryVisit) {
    writeUTF(visit.visitId)
    writeLong(visit.readAt)
    writeUTF(visit.readBy)
    writeInt(visit.revision)
    writeBoolean(visit.entered)
    writeBoolean(visit.corrected)
    writeInt(visit.scoring)
    writeEditedDarts(visit.darts)
    writeInt(visit.photos.size)
    for (photo in visit.photos) {
        writeUTF(photo.photoId)
        writeUTF(photo.camera ?: "")
        writeInt(photo.width)
        writeInt(photo.height)
        writeBoolean(photo.kept)
        writeToBoard(photo.toBoard)
    }
}

private fun DataInputStream.readHistoryPage(): Frame.HistoryPage {
    val requestId = readInt()
    val visits =
        List(readCount(MAX_HISTORY_VISITS)) {
            val visitId = readUTF()
            val readAt = readLong()
            val readBy = readUTF()
            val revision = readInt()
            val entered = readBoolean()
            val corrected = readBoolean()
            val scoring = readInt()
            val darts = readEditedDarts()
            val photos =
                List(readCount(MAX_VISIT_PHOTOS)) {
                    HistoryPhoto(
                        readUTF(),
                        readUTF().ifEmpty { null },
                        readInt(),
                        readInt(),
                        readBoolean(),
                        readToBoard(),
                    )
                }
            HistoryVisit(visitId, readAt, readBy, revision, entered, corrected, scoring, darts, photos)
        }
    if (available() == 0) return Frame.HistoryPage(requestId, visits)
    return Frame.HistoryPage(requestId, visits.map { readHistoryCameras(it) })
}

/**
 * The newest of [visits] that fit one `HISTORY_PAGE` under [MAX_HISTORY_PAGE_BYTES]: the Remote asks
 * for the rest before the last one it got, so nothing is lost by stopping early.
 */
fun historyPage(
    requestId: Int,
    visits: List<HistoryVisit>,
): Frame.HistoryPage {
    var size = 8
    val fitting =
        visits.take(MAX_HISTORY_VISITS).takeWhile { visit ->
            val bytes = ByteArrayOutputStream()
            DataOutputStream(bytes).use {
                it.writeHistoryVisit(visit)
                it.writeHistoryCameras(visit)
            }
            size += bytes.size()
            size <= MAX_HISTORY_PAGE_BYTES
        }
    return Frame.HistoryPage(requestId, fitting)
}

private fun DataInputStream.readRing(): Ring {
    val name = readUTF()
    return Ring.entries.firstOrNull { it.name == name } ?: throw FrameException("Unknown ring $name")
}

private fun DataInputStream.readCount(max: Int): Int {
    val count = readInt()
    if (count !in 0..max) throw FrameException("A list of $count refused")
    return count
}

/** -1 for none; a size past what the frame still holds is refused before it is allocated. */
private fun DataInputStream.readSized(size: Int): ByteArray? {
    if (size == -1) return null
    if (size < 0 || size > available()) throw FrameException("A field of $size bytes refused")
    return ByteArray(size).also { readFully(it) }
}

private const val MAX_FIELD_BYTES = 64

private fun DataOutputStream.writeOptional(bytes: ByteArray?) {
    writeByte(bytes?.size ?: 0)
    if (bytes != null) write(bytes)
}

private fun DataInputStream.readOptional(): ByteArray? {
    val size = readUnsignedByte()
    if (size > MAX_FIELD_BYTES) throw FrameException("Field of $size bytes refused")
    return if (size == 0) null else ByteArray(size).also { readFully(it) }
}
