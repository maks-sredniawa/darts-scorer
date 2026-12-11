package app.dartsscorer.link

import android.content.Context
import android.util.Log
import app.dartsscorer.camera.PairingStore
import app.dartsscorer.camera.PhoneRole
import app.dartsscorer.scoring.Score
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/** One Photo read on the Hub, and how long the reading took. */
class HubReading(
    val photo: VisitPhoto,
    val readMillis: Int,
)

/**
 * The Hub's last Visit, as its screen and its Scoreboard show it: the counting camera's [photo], the
 * cameras' [photos] without their pixels, and [darts] as the Remote last corrected them, null while
 * they stand as read. [at] is when it was first read, kept through corrections and other cameras.
 */
data class LastVisit(
    val visitId: String,
    val at: Long,
    val photos: List<VisitPhoto>,
    val photo: VisitPhoto?,
    val darts: List<EditedDart>? = null,
    val entered: Boolean = false,
) {
    /** Corrections included; null while no Board was found and nothing was entered. */
    val score: Int?
        get() {
            val edited =
                darts ?: return photo?.takeIf { it.toBoard != null }?.darts?.sumOf { Score(it.ring, it.segment).value }
            if (!entered && photo?.toBoard == null && edited.isEmpty()) return null
            return edited.sumOf { Score(it.ring, it.segment).value }
        }

    /** A `VISIT_EDIT` the Hub kept: [Frame.VisitEdit.scoring] names a camera by number, 0 for handheld. */
    fun edited(edit: Frame.VisitEdit): LastVisit =
        copy(
            darts = edit.darts,
            entered = edit.entered,
            photo = edit.scoring?.let { number -> photos.firstOrNull { it.number == number } } ?: photo,
        )
}

/** What the Hub is doing for its Remote, for its Scoreboard (`phase-T.md` §5). */
sealed interface HubBusy {
    data object Idle : HubBusy

    data class Taking(
        val cameras: Int,
    ) : HubBusy

    data object Reading : HubBusy
}

private fun VisitPhoto.withoutPixels() = VisitPhoto(camera, width, height, null, toBoard, darts, number)

/** What the Hub does for its Remote: the cameras and the reading are the Player's phone's, reused. */
interface HubWork {
    /**
     * This Visit's Photos from every connected camera, read the main camera's first: the Visit so far
     * after each ([hubTake]). [CaptureRefused] or [CaptureFailed] when no camera sent one.
     */
    fun take(): Flow<HubVisit>

    /** A handheld Photo's JPEG, read. */
    suspend fun read(jpeg: ByteArray): HubReading

    /** The Hub's state but [Frame.Status.reading], which [HubServer] sets around each reading it asks for. */
    fun status(): Frame.Status
}

/**
 * Whether a `VISIT_EDIT` at [incoming] replaces what the Hub holds at [stored]: only a higher
 * revision does, so a late frame never undoes a correction (ADR-0010, decision 2). The reading
 * itself is revision 0.
 */
fun editWins(
    stored: Int?,
    incoming: Int,
): Boolean = incoming > (stored ?: 0)

/**
 * The answer to a `VISIT_PUSH`: the revision held, or, when the Hub could not store it, an `ERROR`
 * that names no request, so the Visit stays waiting on the Remote and the link stays up.
 */
internal fun pushAnswer(
    push: Frame.VisitPush,
    held: Int?,
): Frame = held?.let { Frame.Ack(push.visitId, it) } ?: Frame.Error(NO_REQUEST, CaptureError.FAILED)

/** No request carries this id: [RemoteLink] numbers its requests from 1. */
internal const val NO_REQUEST = 0

/**
 * The Hub's end of the Remote link (ADR-0010, decisions 3 and 5): listens as a Mounted camera does,
 * on `_dartshub._tcp`, answers only its pinned Remote, and pairs a new one that proves it holds the
 * token of the code this Hub shows.
 */
class HubServer(
    context: Context,
    private val identity: suspend () -> LinkIdentity,
    private val pairing: PairingStore,
    private val appVersion: String,
    acceptsLoopback: Boolean,
    skipLock: () -> Boolean,
    private val work: HubWork,
    private val history: HubHistory,
) {
    private val listener =
        LinkListener(
            LinkAdvertiser(context, MulticastHold(context, skipLock), LinkService.HUB),
            acceptsLoopback,
            "remote",
        )
    private val sessions = ConcurrentHashMap.newKeySet<LinkSession>()
    private val mutableConnected = MutableStateFlow(false)
    val remoteConnected: StateFlow<Boolean> = mutableConnected.asStateFlow()

    private val mutableLastVisit = MutableStateFlow<LastVisit?>(null)
    val lastVisit: StateFlow<LastVisit?> = mutableLastVisit.asStateFlow()

    private val mutableBusy = MutableStateFlow<HubBusy>(HubBusy.Idle)
    val busy: StateFlow<HubBusy> = mutableBusy.asStateFlow()

    @Volatile private var pins: List<String> = emptyList()

    /** The token of the code on screen, in memory only, forgotten once a Remote proves it. */
    @Volatile private var token: String? = null

    private val readings = AtomicInteger()

    fun expectRemote(token: String) {
        this.token = token
    }

    fun forgetToken() {
        token = null
    }

    /** Unpaired here: every open connection goes. */
    fun dropRemotes() {
        sessions.forEach { it.close() }
    }

    fun statusChanged() {
        val status = status()
        sessions.forEach { session -> runCatching { session.send(status) } }
    }

    private fun status(): Frame.Status = work.status().copy(reading = readings.get() > 0)

    suspend fun serve(): Unit =
        coroutineScope {
            val me = identity()
            pins = pairing.remotePins.first()
            launch { pairing.remotePins.collect { pins = it } }
            listener.serve(me) { session, hello, vouch -> answer(me, session, hello, vouch) }
        }

    private suspend fun CoroutineScope.answer(
        me: LinkIdentity,
        session: LinkSession,
        hello: Frame,
        vouch: () -> Unit,
    ) {
        val peer = session.peerFingerprint
        val version = hello.helloVersion ?: throw FrameException("Expected HELLO first")
        when (val rule = linkVersion(LINK_VERSION, version, REMOTE_LINK_FLOOR)) {
            is LinkVersion.Run -> Unit
            else -> {
                session.send(remoteHello(PhoneRole.HUB, appVersion))
                Log.w(LINK_TAG, "The remote $peer speaks link version $version, this hub $LINK_VERSION: $rule")
                return
            }
        }
        if (peer in pins) {
            vouch()
            session.send(remoteHello(PhoneRole.HUB, appVersion))
            Log.i(LINK_TAG, "Handshake with the remote $peer at ${session.peerAddress}, ${session.protocol}")
            serveFrames(session)
            return
        }
        val pending = token
        if (pending == null) {
            session.send(Frame.NotPaired)
            Log.i(LINK_TAG, "Refused $peer at ${session.peerAddress}: not the paired remote")
            return
        }
        val nonce = freshNonce()
        val proven =
            withContext(Dispatchers.IO) {
                session.within(GREETING_MILLIS) {
                    session.send(remoteHello(PhoneRole.HUB, appVersion, nonce = nonce))
                    val second = session.read(MAX_HELLO_BYTES)
                    second is Frame.Hello && remoteProofHolds(second.proof, pending, nonce, me.fingerprint, peer)
                }
            }
        if (!proven || token != pending) {
            session.send(Frame.NotPaired)
            Log.w(LINK_TAG, "The remote $peer gave no valid proof: not paired")
            return
        }
        token = null
        pairing.pinRemote(peer)
        pins = listOf(peer)
        sessions.filter { it.peerFingerprint != peer }.forEach { it.close() }
        session.send(remoteHello(PhoneRole.HUB, appVersion))
        Log.i(LINK_TAG, "The remote $peer proved the token: pinned it")
    }

    private suspend fun CoroutineScope.serveFrames(session: LinkSession) {
        sessions += session
        mutableConnected.value = true
        try {
            session.send(status())
            while (true) {
                when (val frame = session.read()) {
                    Frame.Ping -> {
                        session.send(Frame.Pong)
                        session.send(status())
                    }
                    is Frame.Take -> launch { replyTake(session, frame.requestId, frame.visitId) }
                    is Frame.Read ->
                        launch {
                            Log.i(LINK_TAG, "READ ${frame.requestId}: a Photo of ${frame.jpeg.size} bytes")
                            reply(session, frame.requestId, frame.visitId, "READ", frame.jpeg) { work.read(frame.jpeg) }
                        }
                    is Frame.VisitEdit -> {
                        val ack = stored("VISIT_EDIT ${frame.visitId}") { store(frame) }
                        if (ack != null) session.send(ack)
                    }
                    is Frame.VisitPush -> {
                        val held = stored("VISIT_PUSH ${frame.visitId}") { history.push(frame) }
                        Log.i(LINK_TAG, "VISIT_PUSH ${frame.visitId} revision ${frame.revision}: holding $held")
                        if (held == frame.revision) caughtUp(frame)
                        session.send(pushAnswer(frame, held))
                    }
                    is Frame.VisitDelete ->
                        stored("VISIT_DELETE ${frame.visitId}") { history.delete(frame.visitId) }?.let {
                            mutableLastVisit.update { last -> last?.takeIf { it.visitId != frame.visitId } }
                            session.send(Frame.Ack(frame.visitId, DELETED_REVISION))
                        }
                    is Frame.History ->
                        launch {
                            val limit = frame.limit.coerceIn(0, MAX_HISTORY_VISITS)
                            stored("HISTORY ${frame.requestId}") { history.page(frame.before, limit) }?.let { visits ->
                                withContext(Dispatchers.IO) { session.send(historyPage(frame.requestId, visits)) }
                            }
                        }
                    is Frame.PhotoGet ->
                        launch {
                            val jpeg =
                                stored("PHOTO_GET ${frame.photoId}") { history.photo(frame.photoId, frame.thumbnail) }
                            // The Remote decodes the JPEG's own size, so the frame's fields stay 0.
                            val answer =
                                jpeg?.let { Frame.Photo(frame.requestId, 0, 0, 0, it) }
                                    ?: Frame.Error(frame.requestId, CaptureError.FAILED)
                            withContext(Dispatchers.IO) { session.send(answer) }
                        }
                    else -> throw FrameException("Unexpected ${frame::class.simpleName} from the remote")
                }
            }
        } finally {
            sessions -= session
            mutableConnected.value = sessions.isNotEmpty()
        }
    }

    /**
     * A failed read or write of the history, a full disk's `IOException` included, is logged and leaves
     * the link up: the Remote sends an edit or a push again on its next connection, since only an `ACK`
     * settles one. Null when it failed.
     */
    private suspend fun <T> stored(
        what: String,
        work: suspend () -> T,
    ): T? =
        try {
            work()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(LINK_TAG, "$what not kept", e)
            null
        }

    /**
     * A sent `VISIT` may sit in a dead link's buffer, so the Hub keeps the Visit whatever the send did:
     * the Remote's push of the same id is absorbed, and a `TAKE` it gave up on it deletes (ADR-0010,
     * decision 9).
     */
    private suspend fun reply(
        session: LinkSession,
        requestId: Int,
        visitId: String,
        what: String,
        handheld: ByteArray?,
        reading: suspend () -> HubReading,
    ) {
        var jpeg: ByteArray? = null
        val reply =
            try {
                readings.incrementAndGet()
                mutableBusy.value = HubBusy.Reading
                statusChanged()
                val read =
                    try {
                        reading()
                    } finally {
                        readings.decrementAndGet()
                    }
                lastVisitOf(visitId, listOf(read.photo), 0)
                jpeg = handheld ?: read.photo.jpeg
                Frame.Visit(requestId, visitId, appVersion, read.readMillis, 0, listOf(read.photo))
            } catch (e: CancellationException) {
                throw e
            } catch (e: CaptureRefused) {
                Frame.Error(requestId, e.code)
            } catch (e: CaptureFailed) {
                Frame.Error(requestId, e.toError())
            } catch (e: Exception) {
                Log.w(LINK_TAG, "$what $requestId failed", e)
                Frame.Error(requestId, CaptureError.FAILED)
            } finally {
                mutableBusy.value = HubBusy.Idle
            }
        val fresh = reply is Frame.Visit && stored("VISIT ${reply.visitId}") { history.read(reply) } == true
        send(session, reply, "$what $requestId")
        statusChanged()
        if (fresh && reply is Frame.Visit) {
            val photos = listOf(jpeg)
            stored("The Photos of ${reply.visitId}") { history.keepPhotos(reply, photos) }
        }
    }

    /**
     * The first `VISIT` once a camera's Photo is read, then the same Visit again with each camera that
     * answers after it (ADR-0010, decision 8). Each Photo is kept as it comes, and a later camera that
     * takes over the scoring moves the stored Visit to it while the Remote has not corrected it.
     */
    private suspend fun replyTake(
        session: LinkSession,
        requestId: Int,
        visitId: String,
    ) {
        var sent: Frame.Visit? = null
        var fresh = false
        val kept = mutableSetOf<Int>()
        readings.incrementAndGet()
        mutableBusy.value = HubBusy.Taking(work.status().camerasConnected)
        statusChanged()
        val failure =
            try {
                work.take().collect { visit ->
                    val frame =
                        Frame.Visit(
                            requestId,
                            visitId,
                            appVersion,
                            visit.readMillis,
                            visit.scoring,
                            visit.photos,
                            visit.main,
                            visit.asked,
                        )
                    val first = sent == null
                    val moved =
                        if (first) {
                            fresh = stored("VISIT $visitId") { history.read(frame) } == true
                            true
                        } else {
                            fresh && stored("VISIT $visitId's update") { history.rescore(frame) } == true
                        }
                    if (moved) lastVisitOf(visitId, frame.photos, frame.scoring)
                    mutableBusy.value = HubBusy.Idle
                    send(session, frame, "TAKE $requestId")
                    sent = frame
                    if (fresh) {
                        val jpegs = frame.photos.map { photo -> photo.jpeg?.takeIf { kept.add(photo.number) } }
                        stored("The Photos of $visitId") { history.keepPhotos(frame, jpegs) }
                    }
                }
                null
            } catch (e: CancellationException) {
                throw e
            } catch (e: CaptureRefused) {
                Frame.Error(requestId, e.code)
            } catch (e: CaptureFailed) {
                Frame.Error(requestId, e.toError())
            } catch (e: Exception) {
                Log.w(LINK_TAG, "TAKE $requestId failed", e)
                Frame.Error(requestId, CaptureError.FAILED)
            } finally {
                readings.decrementAndGet()
                mutableBusy.value = HubBusy.Idle
            }
        if (failure != null && sent == null) send(session, failure, "TAKE $requestId")
        statusChanged()
    }

    /** A later camera's answer to the same `TAKE` keeps the time it was first read. */
    private fun lastVisitOf(
        visitId: String,
        photos: List<VisitPhoto>,
        scoring: Int,
    ) {
        val bare = photos.map { it.withoutPixels() }
        mutableLastVisit.update { last ->
            val at = last?.takeIf { it.visitId == visitId }?.at ?: System.currentTimeMillis()
            LastVisit(visitId, at, bare, bare.getOrNull(scoring))
        }
    }

    /** A Visit the Remote read while this Hub was away (phase H's D4): shown when it is the newest. */
    private fun caughtUp(push: Frame.VisitPush) {
        val bare = push.photos.map { it.withoutPixels() }
        mutableLastVisit.update { last ->
            when {
                last != null && last.visitId != push.visitId && last.at > push.readAt -> last
                else ->
                    LastVisit(
                        push.visitId,
                        push.readAt,
                        bare,
                        bare.getOrNull(push.scoring) ?: bare.firstOrNull(),
                        push.darts,
                        push.entered,
                    )
            }
        }
    }

    /** A dropped answer is logged: the Visit is kept whatever the send did. */
    private suspend fun send(
        session: LinkSession,
        frame: Frame,
        what: String,
    ) {
        try {
            withContext(Dispatchers.IO) { session.send(frame) }
            Log.i(LINK_TAG, "Answered $what: ${frame.describe()}")
        } catch (e: IOException) {
            Log.i(LINK_TAG, "$what's answer was dropped: $e")
        }
    }

    private fun CaptureFailed.toError(): CaptureError =
        when (failure) {
            CaptureFailure.NOT_CONNECTED -> CaptureError.NOT_READY
            else -> code ?: CaptureError.FAILED
        }

    private suspend fun store(edit: Frame.VisitEdit): Frame.Ack {
        val held = history.edit(edit)
        val total = edit.darts.sumOf { Score(it.ring, it.segment).value }
        val kept = held == edit.revision
        if (kept) mutableLastVisit.update { last -> last?.takeIf { it.visitId == edit.visitId }?.edited(edit) ?: last }
        Log.i(
            LINK_TAG,
            "VISIT_EDIT ${edit.visitId} revision ${edit.revision}: " +
                if (kept) {
                    "stored, $total points, scored by camera ${edit.scoring ?: "unchanged"}"
                } else {
                    "ignored, revision $held held"
                },
        )
        return Frame.Ack(edit.visitId, held)
    }
}
