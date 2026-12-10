package app.dartsscorer.link

import android.os.SystemClock
import android.util.Log
import app.dartsscorer.camera.PhoneRole
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException
import java.net.InetSocketAddress
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/** What the Player's phone says about its camera (ADR-0009, decision 8). */
enum class PlayerLinkState {
    LOOKING,
    CONNECTED,
    NOT_FOUND,

    /** The pinned camera, proven by a completed handshake, said it is no longer paired with this phone. */
    PAIR_AGAIN,
    OUTDATED,
}

/** What one attempt at a camera came to, strongest first. */
internal enum class Answer {
    GREETED,
    REFUSED,
    OUTDATED,
    UNREACHABLE,
}

/**
 * The camera's first frame, read only after this phone's pinned handshake completed, or null when
 * none was: a TLS failure or a reset on the way is [Answer.UNREACHABLE]. Only the camera's own
 * [Frame.NotPaired], over the authenticated channel, is [Answer.REFUSED].
 */
internal fun answerOf(reply: Frame?): Answer =
    when (reply) {
        is Frame.Hello -> if (cameraLinkAccepts(reply.version)) Answer.GREETED else Answer.OUTDATED
        Frame.NotPaired -> Answer.REFUSED
        is Frame.ForeignHello -> Answer.OUTDATED
        else -> Answer.UNREACHABLE
    }

/**
 * The state after a round of attempts. Silence turns *Looking* into *Camera not found*, and a stale
 * *Pair again* too, once the camera has said nothing for [notFoundAfter].
 */
internal fun PlayerLinkState.after(
    answer: Answer,
    silentFor: Long,
    notFoundAfter: Long = PlayerLink.NOT_FOUND_MILLIS,
): PlayerLinkState =
    when (answer) {
        Answer.GREETED -> PlayerLinkState.LOOKING
        Answer.REFUSED -> PlayerLinkState.PAIR_AGAIN
        Answer.OUTDATED -> PlayerLinkState.OUTDATED
        Answer.UNREACHABLE ->
            if ((this == PlayerLinkState.LOOKING || this == PlayerLinkState.PAIR_AGAIN) &&
                silentFor > notFoundAfter
            ) {
                PlayerLinkState.NOT_FOUND
            } else {
                this
            }
    }

private class Attempt(
    val answer: Answer,
    val session: LinkSession? = null,
)

class ReceivedPhoto(
    val jpeg: ByteArray,
    val width: Int,
    val height: Int,
    val takenAt: Long,
)

enum class CaptureFailure {
    NOT_CONNECTED,
    TIMED_OUT,
    LINK_LOST,
    CAMERA_ERROR,
}

class CaptureFailed(
    val failure: CaptureFailure,
    val code: CaptureError? = null,
) : Exception(listOfNotNull(failure.name, code?.name).joinToString(" "))

/** What a screen needs of the link to its paired camera; [PlayerLink] is the one on a phone. */
interface CameraLink {
    val state: StateFlow<PlayerLinkState>

    suspend fun run(pin: String)

    /** One Photo from the connected camera, or [CaptureFailed]. */
    suspend fun capture(): ReceivedPhoto
}

/**
 * The Player's phone's end of the link (ADR-0009, decisions 3, 4 and 8): pairs with a camera that
 * proves it holds the QR's token, then connects to the pinned camera, pings it every 5 s and asks
 * it for Photos. One per app, held by `AppContainer`, and it runs only while a screen collects it:
 * nothing runs in the background. A second screen that starts it takes it over from the first.
 */
class PlayerLink(
    private val identity: suspend () -> LinkIdentity,
    finder: LinkFinder,
    private val appVersion: String,
    debugTarget: StateFlow<InetSocketAddress?>,
    acceptsLoopback: Boolean,
    private val clock: () -> Long = SystemClock::elapsedRealtime,
) : CameraLink {
    private val dialer = LinkDialer(finder, debugTarget, acceptsLoopback)

    private val mutableState = MutableStateFlow(PlayerLinkState.LOOKING)
    override val state: StateFlow<PlayerLinkState> = mutableState.asStateFlow()

    @Volatile private var session: LinkSession? = null
    private val pending = ConcurrentHashMap<Int, CompletableDeferred<Frame>>()
    private val requestIds = AtomicInteger()
    private val ignored = ConcurrentHashMap.newKeySet<String>()

    private val turns = Turns()

    private suspend fun <T> exclusively(work: suspend CoroutineScope.() -> T): T = turns.exclusively(work)

    /**
     * Pairing mode: offers this phone's certificate to every camera found until one answers with a
     * proof of [token]; returns that camera's fingerprint, the one to pin. A camera already [paired]
     * is never offered it: a pinned phone pairing again without a token unpins itself on the camera
     * (ADR-0009), so pairing a second camera would drop the first.
     */
    suspend fun pair(
        token: String,
        paired: Set<String> = emptySet(),
    ): String =
        exclusively {
            val skipped = paired.map { it.fingerprintPrefix() }.toSet()
            val me = identity()
            mutableState.value = PlayerLinkState.LOOKING
            val advertised = dialer.advertised().stateIn(this)
            Log.i(LINK_TAG, "Pairing as ${me.fingerprint}")
            try {
                var camera: String? = null
                while (camera == null) {
                    camera =
                        race(
                            dialer.targets(advertised.value).filter { it.mayPair(skipped) },
                            { pairWith(me, token, it) },
                            { it != null },
                        ).firstNotNullOfOrNull { it }
                    if (camera == null) delay(RETRY_MILLIS)
                }
                camera
            } finally {
                coroutineContext.cancelChildren()
            }
        }

    /** A target that names no fingerprint, the debug address, could be a paired camera: only while none is. */
    private fun LinkTarget.mayPair(skipped: Set<String>): Boolean =
        if (fingerprintPrefix == null) skipped.isEmpty() else fingerprintPrefix !in skipped

    private suspend fun pairWith(
        me: LinkIdentity,
        token: String,
        target: LinkTarget,
    ): String? {
        val nonce = freshNonce()
        val tls = linkTlsContext(me, trusts = { true })
        val opened =
            try {
                dialer.open(target, tls, cameraHello(PhoneRole.PLAYER, appVersion, nonce = nonce))
            } catch (e: IOException) {
                Log.i(LINK_TAG, "Camera ${target.label} not reachable for pairing: $e")
                return null
            }
        val camera = opened.session.peerFingerprint
        opened.session.close()
        val hello = opened.reply
        if (answerOf(hello) == Answer.OUTDATED) {
            mutableState.value = PlayerLinkState.OUTDATED
            return null
        }
        return when (hello) {
            is Frame.Hello ->
                if (proofHolds(hello.proof, token, nonce, camera, me.fingerprint)) {
                    Log.i(LINK_TAG, "Camera ${target.label} proved the token: pinned $camera")
                    camera
                } else {
                    Log.w(LINK_TAG, "Camera ${target.label} ($camera) gave no valid proof: not accepted")
                    null
                }
            else -> {
                Log.i(LINK_TAG, "Camera ${target.label} has not taken this code")
                null
            }
        }
    }

    /** Connected mode: keeps the link to the camera pinned as [pin] up until cancelled. */
    override suspend fun run(pin: String): Unit =
        exclusively {
            val me = identity()
            val advertised = dialer.advertised().stateIn(this)
            var heardAt = clock()
            mutableState.value = PlayerLinkState.LOOKING
            Log.i(LINK_TAG, "Looking for the camera $pin")
            while (true) {
                val candidates = dialer.targets(advertised.value).filter { it.mayBe(pin) }
                val attempts =
                    race(
                        candidates,
                        { greet(me, pin, it) },
                        wins = { it.answer == Answer.GREETED },
                        discard = { it.session?.close() },
                    )
                val answer = attempts.minOfOrNull { it.answer } ?: Answer.UNREACHABLE
                attempts.firstNotNullOfOrNull { it.session }?.let { stayConnected(it) }
                if (answer != Answer.UNREACHABLE) heardAt = clock()
                mutableState.value = mutableState.value.after(answer, clock() - heardAt)
                delay(RETRY_MILLIS)
            }
        }

    private fun LinkTarget.mayBe(pin: String): Boolean {
        if (fingerprintPrefix == null || fingerprintPrefix == pin.fingerprintPrefix()) return true
        if (ignored.add(label)) Log.i(LINK_TAG, "Camera $label is not the paired one: not accepted")
        return false
    }

    /** The handshake pinned to [pin] and the camera's first frame; a greeted attempt keeps its session open. */
    private suspend fun greet(
        me: LinkIdentity,
        pin: String,
        target: LinkTarget,
    ): Attempt {
        val opened =
            try {
                dialer.open(
                    target,
                    linkTlsContext(me, trusts = { it == pin }),
                    cameraHello(PhoneRole.PLAYER, appVersion),
                )
            } catch (e: IOException) {
                Log.i(LINK_TAG, "Camera ${target.label} unreachable: $e")
                null
            }
        val answer = answerOf(opened?.reply)
        if (answer == Answer.GREETED) return Attempt(answer, opened?.session)
        when (val reply = opened?.reply) {
            null -> Unit
            Frame.NotPaired -> Log.w(LINK_TAG, "The paired camera says it is no longer paired with this phone")
            is Frame.ForeignHello, is Frame.Hello ->
                Log.w(LINK_TAG, "The camera speaks link version ${reply.helloVersion}, this phone $CAMERA_LINK_VERSION")
            else -> Log.w(LINK_TAG, "Camera ${target.label} sent ${reply.describe()} first")
        }
        opened?.session?.close()
        return Attempt(answer)
    }

    /** Until a greeted session drops. */
    private suspend fun stayConnected(session: LinkSession) {
        Log.i(LINK_TAG, "Connected to the camera at ${session.peerAddress}, ${session.protocol}")
        mutableState.value = PlayerLinkState.CONNECTED
        try {
            session.useCancellably { hold(it) }
        } catch (e: IOException) {
            Log.i(LINK_TAG, "The link dropped: $e")
        } finally {
            session.close()
        }
    }

    private suspend fun CoroutineScope.hold(session: LinkSession) {
        this@PlayerLink.session = session
        var lastPong = clock()
        val pinger =
            launch {
                while (true) {
                    delay(PING_MILLIS)
                    if (clock() - lastPong > PING_MILLIS * MISSED_PINGS) {
                        Log.w(LINK_TAG, "$MISSED_PINGS pings missed: the link is down")
                        session.close()
                        break
                    }
                    session.send(Frame.Ping)
                }
            }
        try {
            while (true) {
                when (val frame = session.read()) {
                    Frame.Pong -> lastPong = clock()
                    is Frame.Photo -> pending.remove(frame.requestId)?.complete(frame)
                    is Frame.Error -> pending.remove(frame.requestId)?.complete(frame)
                    else -> throw FrameException("Unexpected ${frame::class.simpleName} from the camera")
                }
            }
        } finally {
            pinger.cancel()
            this@PlayerLink.session = null
            pending.values.forEach { it.completeExceptionally(CaptureFailed(CaptureFailure.LINK_LOST)) }
            pending.clear()
        }
    }

    /** One Photo from the connected camera, within 10 s (ADR-0009, decision 8). */
    override suspend fun capture(): ReceivedPhoto {
        val current = session ?: throw CaptureFailed(CaptureFailure.NOT_CONNECTED)
        val id = requestIds.incrementAndGet()
        val reply = CompletableDeferred<Frame>()
        pending[id] = reply
        try {
            try {
                withContext(Dispatchers.IO) { current.send(Frame.Capture(id)) }
            } catch (e: IOException) {
                throw CaptureFailed(CaptureFailure.LINK_LOST)
            }
            return when (val frame = withTimeoutOrNull(CAPTURE_TIMEOUT_MILLIS) { reply.await() }) {
                null -> throw CaptureFailed(CaptureFailure.TIMED_OUT)
                is Frame.Photo -> ReceivedPhoto(frame.jpeg, frame.width, frame.height, frame.takenAt)
                is Frame.Error -> throw CaptureFailed(CaptureFailure.CAMERA_ERROR, frame.code)
                else -> throw CaptureFailed(CaptureFailure.LINK_LOST)
            }
        } finally {
            pending.remove(id)
        }
    }

    companion object {
        const val PING_MILLIS = 5_000L
        const val MISSED_PINGS = 3
        const val CAPTURE_TIMEOUT_MILLIS = 10_000L
        const val NOT_FOUND_MILLIS = 10_000L
        internal const val RETRY_MILLIS = 2_000L
    }
}
