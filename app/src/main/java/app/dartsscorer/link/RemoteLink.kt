package app.dartsscorer.link

import android.os.SystemClock
import android.util.Log
import app.dartsscorer.camera.PairingPayload
import app.dartsscorer.camera.PhoneRole
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException
import java.net.InetSocketAddress
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/**
 * The Hub's first frame to a Remote in connected mode: a `HELLO` at a version both run, or a refusal.
 * A `HELLO` carrying a nonce means the Hub does not know this Remote and offers pairing, which in
 * connected mode is the same as [Frame.NotPaired]: *Pair again*.
 */
internal fun hubAnswerOf(reply: Frame?): Answer {
    val version = reply?.helloVersion
    return when {
        reply == Frame.NotPaired -> Answer.REFUSED
        version == null -> Answer.UNREACHABLE
        linkVersion(LINK_VERSION, version, REMOTE_LINK_FLOOR) !is LinkVersion.Run -> Answer.OUTDATED
        reply is Frame.Hello && reply.nonce != null -> Answer.REFUSED
        else -> Answer.GREETED
    }
}

/**
 * A `VISIT` completes the request waiting for it. One for a `TAKE` given up on is answered with a
 * `VISIT_DELETE`, since the player was told it failed. One for a `READ` given up on is left to the Hub:
 * this phone read that Photo under the same id, and the Hub absorbs its push.
 */
internal fun MutableMap<Int, CompletableDeferred<Frame>>.claim(
    visit: Frame.Visit,
    abandonedTakes: Set<String>,
): Frame.VisitDelete? {
    val request = remove(visit.requestId)
    if (request == null) return Frame.VisitDelete(visit.visitId).takeIf { visit.visitId in abandonedTakes }
    request.complete(visit)
    return null
}

/** What one pairing attempt at a Hub came to. */
enum class RemotePairing {
    PAIRED,
    REFUSED,
    OUTDATED,
    UNREACHABLE,
}

/**
 * The Remote's end of the Remote link (ADR-0010, decisions 3, 5, 6 and 9): pairs with the Hub whose
 * code it was given, then connects to the pinned Hub while the Visit screen is open, pings it every
 * 5 s, and asks it to take or read a Photo. The Player's phone's dialing, reused.
 */
class RemoteLink(
    private val identity: suspend () -> LinkIdentity,
    finder: LinkFinder,
    private val appVersion: String,
    debugTarget: StateFlow<InetSocketAddress?>,
    acceptsLoopback: Boolean,
    private val outbox: VisitOutbox? = null,
    private val clock: () -> Long = SystemClock::elapsedRealtime,
) {
    private val dialer = LinkDialer(finder, debugTarget, acceptsLoopback)
    private val turns = Turns()
    private val mutableState = MutableStateFlow(PlayerLinkState.LOOKING)
    val state: StateFlow<PlayerLinkState> = mutableState.asStateFlow()

    private val mutableStatus = MutableStateFlow<Frame.Status?>(null)

    /** The Hub's last `STATUS`, null while not connected. */
    val status: StateFlow<Frame.Status?> = mutableStatus.asStateFlow()

    private val mutableVersion = MutableStateFlow<LinkVersion?>(null)

    /** Which phone to update when the state is *Outdated*. */
    val version: StateFlow<LinkVersion?> = mutableVersion.asStateFlow()

    @Volatile private var session: LinkSession? = null
    private val pending = ConcurrentHashMap<Int, CompletableDeferred<Frame>>()

    /** A `TAKE`'s later `VISIT`s by Visit id, one per other camera's Photo, once its first has come. */
    private val updates = ConcurrentHashMap<String, Channel<Frame.Visit>>()
    private val requestIds = AtomicInteger()

    /** The last Hub that greeted, tried first next time, before NSD has found anything. */
    @Volatile private var lastGood: LinkTarget? = null

    /** The latest correction not yet acknowledged; sent again when the link comes back. */
    @Volatile private var unacked: Frame.VisitEdit? = null

    private val deletions = ConcurrentHashMap<String, CompletableDeferred<Unit>>()

    /**
     * The Visit ids of `TAKE`s not answered, from the moment each is sent: the Hub may have kept the
     * Visit though its `VISIT` never arrived, so each goes as a `VISIT_DELETE` on the next connection,
     * until its `ACK`. In memory only.
     */
    private val abandonedTakes = ConcurrentHashMap.newKeySet<String>()

    /** Pairing mode: proves [payload]'s token to the Hub it names, until one answers or the caller gives up. */
    suspend fun pair(payload: PairingPayload): RemotePairing =
        turns.exclusively {
            val me = identity()
            mutableState.value = PlayerLinkState.LOOKING
            val advertised = dialer.advertised().stateIn(this)
            Log.i(LINK_TAG, "Pairing as a remote, ${me.fingerprint}, with the hub ${payload.fingerprint}")
            try {
                var outcome: RemotePairing? = null
                while (outcome == null) {
                    val targets = dialer.targets(advertised.value).filter { it.mayBe(payload.fingerprint) }
                    val outcomes = race(targets, { pairWith(me, payload, it) }, { it != RemotePairing.UNREACHABLE })
                    outcome = outcomes.minOrNull()?.takeIf { it != RemotePairing.UNREACHABLE }
                    if (outcome == null) delay(PlayerLink.RETRY_MILLIS)
                }
                outcome
            } finally {
                coroutineContext.cancelChildren()
            }
        }

    private suspend fun pairWith(
        me: LinkIdentity,
        payload: PairingPayload,
        target: LinkTarget,
    ): RemotePairing {
        val tls = linkTlsContext(me, trusts = { it == payload.fingerprint })
        val opened =
            try {
                dialer.open(target, tls, remoteHello(PhoneRole.REMOTE, appVersion))
            } catch (e: IOException) {
                Log.i(LINK_TAG, "The hub ${target.label} not reachable for pairing: $e")
                return RemotePairing.UNREACHABLE
            }
        val session = opened.session
        try {
            val reply = opened.reply
            val version = reply.helloVersion
            if (version != null) {
                val rule = linkVersion(LINK_VERSION, version, REMOTE_LINK_FLOOR)
                if (rule !is LinkVersion.Run) {
                    mutableVersion.value = rule
                    mutableState.value = PlayerLinkState.OUTDATED
                    return RemotePairing.OUTDATED
                }
            }
            val nonce = (reply as? Frame.Hello)?.nonce
            if (reply !is Frame.Hello) {
                Log.i(LINK_TAG, "The hub ${target.label} has not taken this code: ${reply.describe()}")
                return RemotePairing.REFUSED
            }
            if (nonce == null) return RemotePairing.PAIRED
            val proof = remoteProof(payload.token, nonce, session.peerFingerprint, me.fingerprint)
            val answer =
                withContext(Dispatchers.IO) {
                    session.within(GREETING_MILLIS) {
                        session.send(remoteHello(PhoneRole.REMOTE, appVersion, proof = proof))
                        session.read(MAX_HELLO_BYTES)
                    }
                }
            return if (answer is Frame.Hello) {
                Log.i(LINK_TAG, "The hub ${target.label} took the proof: paired")
                RemotePairing.PAIRED
            } else {
                Log.w(LINK_TAG, "The hub ${target.label} refused the proof")
                RemotePairing.REFUSED
            }
        } catch (e: IOException) {
            Log.i(LINK_TAG, "Pairing with the hub ${target.label} dropped: $e")
            return RemotePairing.UNREACHABLE
        } finally {
            session.close()
        }
    }

    /** Connected mode: keeps the link to the Hub pinned as [pin] up until cancelled. */
    suspend fun run(pin: String): Unit =
        turns.exclusively {
            val me = identity()
            val advertised = dialer.advertised().stateIn(this)
            var heardAt = clock()
            mutableState.value = PlayerLinkState.LOOKING
            Log.i(LINK_TAG, "Looking for the hub $pin")
            try {
                while (true) {
                    val found = dialer.targets(advertised.value).filter { it.mayBe(pin) }
                    val remembered = lastGood?.takeIf { last -> found.none { it.label == last.label } }
                    val attempts =
                        race(
                            listOfNotNull(remembered) + found,
                            { greet(me, pin, it) },
                            wins = { it.answer == Answer.GREETED },
                            discard = { it.session?.close() },
                        )
                    val answer = attempts.minOfOrNull { it.answer } ?: Answer.UNREACHABLE
                    attempts.firstOrNull { it.session != null }?.let { attempt ->
                        lastGood = attempt.target
                        stayConnected(attempt.session!!)
                    }
                    if (answer != Answer.UNREACHABLE) heardAt = clock()
                    mutableState.value = mutableState.value.after(answer, clock() - heardAt, NOT_FOUND_MILLIS)
                    val seen = advertised.value
                    withTimeoutOrNull(PlayerLink.RETRY_MILLIS) { advertised.first { it != seen && it.isNotEmpty() } }
                }
            } finally {
                mutableState.value = PlayerLinkState.LOOKING
            }
        }

    private class Attempt(
        val answer: Answer,
        val target: LinkTarget,
        val session: LinkSession? = null,
    )

    private fun LinkTarget.mayBe(pin: String): Boolean =
        fingerprintPrefix == null || fingerprintPrefix == pin.fingerprintPrefix()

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
                    remoteHello(PhoneRole.REMOTE, appVersion),
                )
            } catch (e: IOException) {
                Log.i(LINK_TAG, "The hub ${target.label} unreachable: $e")
                null
            }
        val answer = hubAnswerOf(opened?.reply)
        if (answer == Answer.GREETED) return Attempt(answer, target, opened?.session)
        when (answer) {
            Answer.REFUSED -> Log.w(LINK_TAG, "The paired hub says it is no longer paired with this remote")
            Answer.OUTDATED -> {
                val version = opened?.reply?.helloVersion ?: 0
                mutableVersion.value = linkVersion(LINK_VERSION, version, REMOTE_LINK_FLOOR)
                Log.w(LINK_TAG, "The hub speaks link version $version, this remote $LINK_VERSION")
            }
            else -> Unit
        }
        opened?.session?.close()
        return Attempt(answer, target)
    }

    private suspend fun stayConnected(session: LinkSession) {
        Log.i(LINK_TAG, "Connected to the hub at ${session.peerAddress}, ${session.protocol}")
        mutableVersion.value = null
        mutableState.value = PlayerLinkState.CONNECTED
        try {
            session.useCancellably { hold(it) }
        } catch (e: IOException) {
            Log.i(LINK_TAG, "The hub link dropped: $e")
        } finally {
            session.close()
            mutableStatus.value = null
        }
    }

    private suspend fun CoroutineScope.hold(session: LinkSession) {
        val givenUp = abandonedTakes.toList()
        this@RemoteLink.session = session
        var lastPong = clock()
        givenUp.forEach { session.send(Frame.VisitDelete(it)) }
        outbox?.let { push(session, it) }
        unacked?.let { session.send(it) }
        val pinger =
            launch {
                while (true) {
                    delay(PlayerLink.PING_MILLIS)
                    if (clock() - lastPong > PlayerLink.PING_MILLIS * PlayerLink.MISSED_PINGS) {
                        Log.w(LINK_TAG, "${PlayerLink.MISSED_PINGS} pings missed: the hub link is down")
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
                    is Frame.Status -> mutableStatus.value = frame
                    is Frame.Visit -> {
                        val update = updates[frame.visitId]?.takeIf { !pending.containsKey(frame.requestId) }
                        if (update != null) {
                            update.trySend(frame)
                        } else {
                            pending.claim(frame, abandonedTakes)?.let { session.send(it) }
                        }
                    }
                    is Frame.Error -> pending.remove(frame.requestId)?.complete(frame)
                    is Frame.HistoryPage -> pending.remove(frame.requestId)?.complete(frame)
                    is Frame.Photo -> pending.remove(frame.requestId)?.complete(frame)
                    is Frame.Ack -> acknowledged(frame)
                    else -> throw FrameException("Unexpected ${frame::class.simpleName} from the hub")
                }
            }
        } finally {
            pinger.cancel()
            this@RemoteLink.session = null
            pending.values.forEach { it.completeExceptionally(CaptureFailed(CaptureFailure.LINK_LOST)) }
            pending.clear()
            updates.values.forEach { it.close() }
        }
    }

    private fun CoroutineScope.acknowledged(ack: Frame.Ack) {
        Log.i(LINK_TAG, "ACK ${ack.visitId} at revision ${ack.revision}")
        if (ack.revision == DELETED_REVISION) {
            abandonedTakes.remove(ack.visitId)
            deletions.remove(ack.visitId)?.complete(Unit)
            return
        }
        if (ack.revision < 0) return
        val waiting = unacked
        if (waiting != null && waiting.visitId == ack.visitId && ack.revision >= waiting.revision) unacked = null
        outbox?.let { launch { it.delivered(ack.visitId) } }
    }

    /** Each Visit read here while the Hub was away, sent before any correction so the Hub holds it first. */
    private suspend fun push(
        session: LinkSession,
        outbox: VisitOutbox,
    ) {
        for (push in outbox.waiting()) {
            Log.i(LINK_TAG, "VISIT_PUSH ${push.visitId} revision ${push.revision}")
            session.send(push)
        }
    }

    /** A Visit just read here in fallback, sent at once if the Hub came back meanwhile. */
    suspend fun pushWaiting() {
        val current = session ?: return
        val outbox = outbox ?: return
        try {
            withContext(Dispatchers.IO) { push(current, outbox) }
        } catch (e: IOException) {
            Log.i(LINK_TAG, "VISIT_PUSH waits for the hub: $e")
        }
    }

    /** One page of the Hub's history, newest first, read before [before]; null when the Hub cannot be asked. */
    suspend fun history(before: Long): List<HistoryVisit>? =
        (exchange(READ_TIMEOUT_MILLIS) { Frame.History(it, before, MAX_HISTORY_VISITS) } as? Frame.HistoryPage)?.visits

    /** A stored Photo's JPEG, or its thumbnail's; null when its files are gone or the Hub cannot be asked. */
    suspend fun photo(
        photoId: String,
        thumbnail: Boolean,
    ): ByteArray? = (exchange(READ_TIMEOUT_MILLIS) { Frame.PhotoGet(it, photoId, thumbnail) } as? Frame.Photo)?.jpeg

    /** *Delete Visit*: true once the Hub has deleted it. */
    suspend fun deleteVisit(visitId: String): Boolean {
        val current = session ?: return false
        val done = CompletableDeferred<Unit>()
        deletions[visitId] = done
        return try {
            withContext(Dispatchers.IO) { current.send(Frame.VisitDelete(visitId)) }
            withTimeoutOrNull(READ_TIMEOUT_MILLIS) { done.await() } != null
        } catch (e: IOException) {
            false
        } finally {
            deletions.remove(visitId, done)
        }
    }

    /** The answer to a request, or null when there is no link, it drops, or nothing comes in time. */
    private suspend fun exchange(
        timeout: Long,
        frame: (Int) -> Frame,
    ): Frame? =
        try {
            ask(timeout, frame)
        } catch (e: CaptureFailed) {
            null
        }

    /**
     * This Visit's Photos through the Hub's cameras, read on the Hub: the first `VISIT` within the
     * camera's 10 s and the time the Hub's reading takes, which its `STATUS` announces (ADR-0010,
     * decision 3), then the same Visit again as each other camera's Photo is read, until every camera
     * it asked has answered. A failure after the first `VISIT` ends the updates, never the Visit.
     */
    fun take(): Flow<Frame.Visit> =
        flow {
            val readAllowance = maxOf(MIN_READ_ALLOWANCE_MILLIS, 3L * (status.value?.readMillis ?: 0))
            val wait = PlayerLink.CAPTURE_TIMEOUT_MILLIS + readAllowance
            val visitId = UUID.randomUUID().toString()
            val later = Channel<Frame.Visit>(Channel.UNLIMITED)
            updates[visitId] = later
            try {
                var visit = firstVisit(visitId, wait)
                emit(visit)
                while (!visit.complete) {
                    visit = withTimeoutOrNull(wait) { later.receiveCatching().getOrNull() } ?: break
                    emit(visit)
                }
            } finally {
                updates.remove(visitId)
            }
        }

    private suspend fun firstVisit(
        visitId: String,
        wait: Long,
    ): Frame.Visit {
        abandonedTakes += visitId
        try {
            val visit = request(wait) { Frame.Take(it, visitId) }
            abandonedTakes -= visitId
            return visit
        } catch (e: CaptureFailed) {
            if (e.failure == CaptureFailure.NOT_CONNECTED || e.failure == CaptureFailure.CAMERA_ERROR) {
                abandonedTakes -= visitId
            }
            throw e
        }
    }

    /**
     * A handheld Photo read on the Hub, kept there as [visitId]; a failure is the caller's cue to read it
     * on this phone under the same id, so the Hub, should it have read it after all, keeps one Visit.
     */
    suspend fun read(
        visitId: String,
        jpeg: ByteArray,
    ): Frame.Visit = request(READ_TIMEOUT_MILLIS) { Frame.Read(it, visitId, jpeg) }

    private suspend fun request(
        timeout: Long,
        frame: (Int) -> Frame,
    ): Frame.Visit =
        when (val answer = ask(timeout, frame)) {
            is Frame.Visit -> answer
            is Frame.Error -> throw CaptureFailed(CaptureFailure.CAMERA_ERROR, answer.code)
            else -> throw CaptureFailed(CaptureFailure.LINK_LOST)
        }

    private suspend fun ask(
        timeout: Long,
        frame: (Int) -> Frame,
    ): Frame {
        val current = session ?: throw CaptureFailed(CaptureFailure.NOT_CONNECTED)
        val id = requestIds.incrementAndGet()
        val reply = CompletableDeferred<Frame>()
        pending[id] = reply
        try {
            try {
                withContext(Dispatchers.IO) { current.send(frame(id)) }
            } catch (e: IOException) {
                throw CaptureFailed(CaptureFailure.LINK_LOST)
            }
            // Whoever removes the request owns its answer, so a Visit landing as the wait ends is not also deleted.
            return withTimeoutOrNull(timeout) { reply.await() }
                ?: if (pending.remove(id) != null) throw CaptureFailed(CaptureFailure.TIMED_OUT) else reply.await()
        } finally {
            pending.remove(id)
        }
    }

    /** A correction, sent now when connected and kept until the Hub acknowledges it or a later one replaces it. */
    suspend fun edit(edit: Frame.VisitEdit) {
        unacked = edit
        val current = session ?: return
        try {
            withContext(Dispatchers.IO) { current.send(edit) }
        } catch (e: IOException) {
            Log.i(LINK_TAG, "VISIT_EDIT ${edit.visitId} revision ${edit.revision} waits for the hub: $e")
        }
    }

    companion object {
        /**
         * The state is judged once a round, and a round can end up to [PlayerLink.RETRY_MILLIS] and a
         * refused connect later, so 6 s of silence says *Hub not found* within 10 s (`phase-H.md` §2).
         */
        const val NOT_FOUND_MILLIS = 6_000L

        /** R2's failure line: no result within 15 s. */
        const val READ_TIMEOUT_MILLIS = 15_000L
        const val MIN_READ_ALLOWANCE_MILLIS = 5_000L
    }
}
