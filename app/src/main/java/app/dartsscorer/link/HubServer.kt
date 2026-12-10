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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/** One Photo read on the Hub, and how long the reading took. */
class HubReading(
    val photo: VisitPhoto,
    val readMillis: Int,
)

/**
 * The Hub's last Visit, as its screen shows it: the Score, corrections included, or null while no
 * Board was found and nothing was entered, and when it was read.
 */
data class LastVisit(
    val score: Int?,
    val at: Long,
)

/** What the Hub does for its Remote: the camera and the reading are the Player's phone's, reused. */
interface HubWork {
    /** This Visit's Photo from the Hub's camera, read; [CaptureRefused] when there is none. */
    suspend fun take(): HubReading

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
 * A Visit whose `VISIT` reached the Remote keeps its Photos; one that never did is deleted, since the
 * Remote reads that Photo itself and pushes it, and keeping both would count the throw twice.
 */
internal suspend fun HubHistory.settle(
    visit: Frame.Visit,
    jpegs: List<ByteArray?>,
    delivered: Boolean,
) = if (delivered) keepPhotos(visit, jpegs) else delete(visit.visitId)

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

    @Volatile private var lastVisitId: String? = null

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
                    is Frame.Take -> launch { reply(session, frame.requestId, "TAKE", null) { work.take() } }
                    is Frame.Read ->
                        launch {
                            Log.i(LINK_TAG, "READ ${frame.requestId}: a Photo of ${frame.jpeg.size} bytes")
                            reply(session, frame.requestId, "READ", frame.jpeg) { work.read(frame.jpeg) }
                        }
                    is Frame.VisitEdit -> {
                        val ack = stored("VISIT_EDIT ${frame.visitId}") { store(frame) }
                        if (ack != null) session.send(ack)
                    }
                    is Frame.VisitPush -> {
                        val held = stored("VISIT_PUSH ${frame.visitId}") { history.push(frame) }
                        Log.i(LINK_TAG, "VISIT_PUSH ${frame.visitId} revision ${frame.revision}: holding $held")
                        session.send(pushAnswer(frame, held))
                    }
                    is Frame.VisitDelete ->
                        stored("VISIT_DELETE ${frame.visitId}") { history.delete(frame.visitId) }?.let {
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

    private suspend fun reply(
        session: LinkSession,
        requestId: Int,
        what: String,
        handheld: ByteArray?,
        reading: suspend () -> HubReading,
    ) {
        var jpeg: ByteArray? = null
        val reply =
            try {
                readings.incrementAndGet()
                statusChanged()
                val read =
                    try {
                        reading()
                    } finally {
                        readings.decrementAndGet()
                    }
                val visitId = UUID.randomUUID().toString()
                lastVisitId = visitId
                val score = read.photo.darts.sumOf { Score(it.ring, it.segment).value }
                mutableLastVisit.value =
                    LastVisit(score.takeIf { read.photo.toBoard != null }, System.currentTimeMillis())
                jpeg = handheld ?: read.photo.jpeg
                Frame.Visit(requestId, visitId, appVersion, read.readMillis, 0, listOf(read.photo))
            } catch (e: CancellationException) {
                throw e
            } catch (e: CaptureRefused) {
                Frame.Error(requestId, e.code)
            } catch (e: CaptureFailed) {
                val code =
                    when (e.failure) {
                        CaptureFailure.NOT_CONNECTED -> CaptureError.NOT_READY
                        else -> e.code ?: CaptureError.FAILED
                    }
                Frame.Error(requestId, code)
            } catch (e: Exception) {
                Log.w(LINK_TAG, "$what $requestId failed", e)
                Frame.Error(requestId, CaptureError.FAILED)
            }
        if (reply is Frame.Visit) stored("VISIT ${reply.visitId}") { history.read(reply) }
        val delivered =
            try {
                withContext(Dispatchers.IO) { session.send(reply) }
                Log.i(LINK_TAG, "Answered $what $requestId: ${reply.describe()}")
                true
            } catch (e: IOException) {
                Log.i(LINK_TAG, "$what $requestId's answer was dropped: $e")
                false
            }
        statusChanged()
        if (reply is Frame.Visit) {
            val photos = listOf(jpeg)
            stored("The Photos of ${reply.visitId}") { history.settle(reply, photos, delivered) }
        }
    }

    private suspend fun store(edit: Frame.VisitEdit): Frame.Ack {
        val held = history.edit(edit)
        val total = edit.darts.sumOf { Score(it.ring, it.segment).value }
        val kept = held == edit.revision
        if (kept && edit.visitId == lastVisitId) mutableLastVisit.value = mutableLastVisit.value?.copy(score = total)
        Log.i(
            LINK_TAG,
            "VISIT_EDIT ${edit.visitId} revision ${edit.revision}: " +
                (if (kept) "stored, $total points" else "ignored, revision $held held"),
        )
        return Frame.Ack(edit.visitId, held)
    }
}
