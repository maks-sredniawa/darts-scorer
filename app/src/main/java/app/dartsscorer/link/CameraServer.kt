package app.dartsscorer.link

import android.content.Context
import android.util.Log
import app.dartsscorer.camera.PairingPayload
import app.dartsscorer.camera.PairingStore
import app.dartsscorer.camera.PhoneRole
import app.dartsscorer.media.EncodedPhoto
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

/** What the camera screen's status line says (ADR-0009, decision 8). */
enum class CameraLinkState {
    WAITING,
    CONNECTED,

    /** The pinned Player's phone came back in pairing mode: it dropped its pin, so this one went too. */
    PAIR_AGAIN,
    OUTDATED,
}

/** Thrown by a capture that cannot take a Photo, with the code the Player's phone is sent. */
class CaptureRefused(
    val code: CaptureError,
) : Exception(code.name)

/** The Mounted camera's end of the link, as its screen sees it. */
interface CameraListener {
    val state: StateFlow<CameraLinkState>

    /** The camera scanned or was pasted [payload]; its pin is stored by the caller. */
    fun expectPairing(payload: PairingPayload)

    /** Unpaired here: the token goes, and so does every open connection. */
    fun forget()

    /** Listens until cancelled; [capture] runs on the main thread. */
    suspend fun serve(capture: suspend () -> EncodedPhoto)
}

/**
 * The Mounted camera's end of the link (ADR-0009, decisions 2 to 4): listens on a port the system
 * picks, advertises it by NSD, and answers only the pinned Player's phone over mutual TLS.
 */
class CameraServer(
    context: Context,
    private val identity: suspend () -> LinkIdentity,
    private val pairing: PairingStore,
    private val appVersion: String,
    acceptsLoopback: Boolean,
    skipLock: () -> Boolean,
) : CameraListener {
    private val listener =
        LinkListener(
            LinkAdvertiser(context, MulticastHold(context, skipLock), LinkService.CAMERA),
            acceptsLoopback,
            "Player's phone",
        )
    private val sessions = ConcurrentHashMap.newKeySet<LinkSession>()
    private val capturing = AtomicBoolean(false)
    private val mutableState = MutableStateFlow(CameraLinkState.WAITING)
    override val state: StateFlow<CameraLinkState> = mutableState.asStateFlow()

    @Volatile private var pin: String? = null

    /**
     * Held in memory only, until the pinned Player's phone connects without a nonce: that is its word
     * that the proof arrived, so a proof lost on the way can be asked for again.
     */
    @Volatile private var token: String? = null

    override fun expectPairing(payload: PairingPayload) {
        token = payload.token
        mutableState.value = CameraLinkState.WAITING
    }

    override fun forget() {
        token = null
        pin = null
        sessions.forEach { it.close() }
    }

    override suspend fun serve(capture: suspend () -> EncodedPhoto): Unit =
        coroutineScope {
            val me = identity()
            pin = pairing.playerPin.first()
            launch { pairing.playerPin.collect { pin = it } }
            listener.serve(me) { session, hello, vouch -> answer(me, session, hello, vouch, capture) }
        }

    /**
     * The handshake takes any client certificate and the pin is checked straight after it, so a
     * phone this camera dropped hears [Frame.NotPaired] over a channel that proves who sent it,
     * rather than a TLS failure a reset looks the same as. Nothing past that answer is reachable
     * without the pin.
     */
    private suspend fun CoroutineScope.answer(
        me: LinkIdentity,
        session: LinkSession,
        hello: Frame,
        vouch: () -> Unit,
        capture: suspend () -> EncodedPhoto,
    ) {
        val peer = session.peerFingerprint
        if (peer != pin) {
            session.send(Frame.NotPaired)
            Log.i(LINK_TAG, "Refused $peer at ${session.peerAddress}: not the paired phone")
            return
        }
        vouch()
        Log.i(LINK_TAG, "Handshake with $peer at ${session.peerAddress}, ${session.protocol}")
        if (greet(me, session, peer, hello)) serveFrames(session, capture)
    }

    /** True when this is a working connection rather than pairing or a version mismatch. */
    private suspend fun greet(
        me: LinkIdentity,
        session: LinkSession,
        peer: String,
        hello: Frame,
    ): Boolean {
        val ours = cameraHello(PhoneRole.MOUNTED_CAMERA, appVersion)
        val version = hello.helloVersion ?: throw FrameException("Expected HELLO first")
        if (hello !is Frame.Hello || !cameraLinkAccepts(version)) {
            session.send(ours)
            Log.w(LINK_TAG, "The Player's phone speaks link version $version, this one $CAMERA_LINK_VERSION")
            mutableState.value = CameraLinkState.OUTDATED
            return false
        }
        val nonce =
            hello.nonce ?: run {
                token = null
                session.send(ours)
                return true
            }
        val pending = token
        if (pending != null) {
            session.send(
                cameraHello(
                    PhoneRole.MOUNTED_CAMERA,
                    appVersion,
                    proof = pairingProof(pending, nonce, me.fingerprint, peer),
                ),
            )
            Log.i(LINK_TAG, "Sent the pairing proof to $peer, pinned as the Player's phone")
        } else {
            pairing.unpairPlayer()
            pin = null
            mutableState.value = CameraLinkState.PAIR_AGAIN
            session.send(ours)
            Log.i(LINK_TAG, "The pinned phone $peer is pairing again without a token here: unpinned it")
        }
        return false
    }

    private suspend fun CoroutineScope.serveFrames(
        session: LinkSession,
        capture: suspend () -> EncodedPhoto,
    ) {
        sessions += session
        mutableState.value = CameraLinkState.CONNECTED
        try {
            while (true) {
                when (val frame = session.read()) {
                    Frame.Ping -> session.send(Frame.Pong)
                    is Frame.Capture -> launch { answerCapture(session, frame.requestId, capture) }
                    else -> throw FrameException("Unexpected ${frame::class.simpleName} from the Player's phone")
                }
            }
        } finally {
            sessions -= session
            mutableState.update {
                if (sessions.isEmpty() &&
                    it == CameraLinkState.CONNECTED
                ) {
                    CameraLinkState.WAITING
                } else {
                    it
                }
            }
        }
    }

    private suspend fun answerCapture(
        session: LinkSession,
        requestId: Int,
        capture: suspend () -> EncodedPhoto,
    ) {
        if (!capturing.compareAndSet(false, true)) {
            session.send(Frame.Error(requestId, CaptureError.BUSY))
            return
        }
        try {
            val takenAt = System.currentTimeMillis()
            val reply =
                try {
                    val photo = withContext(Dispatchers.Main) { capture() }
                    Frame.Photo(requestId, takenAt, photo.width, photo.height, photo.bytes)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: CaptureRefused) {
                    Frame.Error(requestId, e.code)
                } catch (e: IllegalStateException) {
                    Frame.Error(requestId, CaptureError.NOT_READY)
                } catch (e: Exception) {
                    Log.w(LINK_TAG, "The capture for request $requestId failed", e)
                    Frame.Error(requestId, CaptureError.FAILED)
                }
            session.send(reply)
            Log.i(LINK_TAG, "Answered request $requestId: ${reply.describe()}")
        } catch (e: IOException) {
            Log.i(LINK_TAG, "Request $requestId's answer was dropped: $e")
        } finally {
            capturing.set(false)
        }
    }

    companion object {
        /** Three of the Player's phone's 5 s pings missed, and a little more. */
        const val READ_TIMEOUT_MILLIS = 20_000
    }
}

internal fun Frame.describe(): String =
    when (this) {
        is Frame.Photo -> "a Photo of ${jpeg.size} bytes, ${width}x$height"
        is Frame.Error -> "error ${code.name}"
        is Frame.Visit -> "a Visit of cameras ${photos.map {
            it.number
        }} of $asked, scored by ${photos[scoring].number}"
        else -> this::class.simpleName ?: "frame"
    }
