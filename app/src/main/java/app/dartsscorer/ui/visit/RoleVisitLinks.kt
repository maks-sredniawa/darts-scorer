package app.dartsscorer.ui.visit

import android.graphics.BitmapFactory
import android.util.Log
import app.dartsscorer.BuildConfig
import app.dartsscorer.camera.PairingStore
import app.dartsscorer.camera.PhoneRole
import app.dartsscorer.data.VisitStore
import app.dartsscorer.link.CameraLinks
import app.dartsscorer.link.CameraShot
import app.dartsscorer.link.CameraTake
import app.dartsscorer.link.CaptureFailed
import app.dartsscorer.link.CaptureFailure
import app.dartsscorer.link.EditedDart
import app.dartsscorer.link.EditedRead
import app.dartsscorer.link.Frame
import app.dartsscorer.link.LINK_TAG
import app.dartsscorer.link.LinkVersion
import app.dartsscorer.link.MountedCameras
import app.dartsscorer.link.PlayerCameras
import app.dartsscorer.link.PlayerLinkState
import app.dartsscorer.link.ReceivedPhoto
import app.dartsscorer.link.RemoteLink
import app.dartsscorer.link.VisitPhoto
import app.dartsscorer.link.mainFirst
import app.dartsscorer.link.toLocated
import app.dartsscorer.link.toVisitPhoto
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.ClosedReceiveChannelException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.util.Collections
import java.util.IdentityHashMap
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * The Visit screen's links by the phone's role (`phase-H.md` §2 and §5): the Player's phone takes with
 * its cameras and reads on itself; a Remote takes with its Hub's cameras and reads on its Hub, and
 * reads on itself while the Hub cannot be reached (ADR-0010, decision 9).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class RoleVisitLinks(
    private val pairing: PairingStore,
    cameraLinks: CameraLinks,
    private val base: VisitPhotos,
    private val remote: RemoteLink,
    private val visits: VisitStore,
    private val scope: CoroutineScope,
) : VisitLinks {
    private val role: StateFlow<PhoneRole> = pairing.role.stateIn(scope, SharingStarted.Eagerly, PhoneRole.PLAYER)

    private val isRemote: Boolean get() = role.value == PhoneRole.REMOTE

    private val own = PlayerCameras(pairing.cameras, cameraLinks)

    override val hub: Flow<HubView?> =
        role.flatMapLatest { role ->
            if (role == PhoneRole.REMOTE) {
                combine(remote.status, remote.version) { status, version ->
                    HubView(status?.camerasPaired, status?.camerasConnected ?: 0, version == LinkVersion.UpdateThis)
                }
            } else {
                flowOf(null)
            }
        }

    /** One Photo of a Visit read on the Hub, by the JPEG the Visit screen is handed, until it is stored. */
    private class HubPhoto(
        val visit: Frame.Visit,
        val photo: VisitPhoto,
    )

    private val taken = Collections.synchronizedMap(IdentityHashMap<ByteArray, HubPhoto>())
    private val byTarget = ConcurrentHashMap<String, HubPhoto>()
    private val byPhoto = ConcurrentHashMap<String, HubPhoto>()

    /** The Visit on screen read on the Hub, so each correction, and a switch of camera, goes back as `VISIT_EDIT`. */
    @Volatile private var onHub: HubVisit? = null

    private class HubVisit(
        val visitId: String,
        /** The number of the camera the Hub scored with, until this phone sends another; 0 for handheld. */
        var scoring: Int,
        /** Each Photo's camera number, by the Visit screen's Photo. */
        val numbers: MutableMap<String, Int> = mutableMapOf(),
        /** The Darts last sent of each Photo; the reading itself until the first correction. */
        val sent: MutableMap<String, List<EditedDart>> = mutableMapOf(),
        var revision: Int = 0,
        var sending: Job? = null,
        /** Read on this phone and kept for the Hub, so each correction is kept here too (ADR-0010, decision 9). */
        val waiting: Boolean = false,
    )

    override val cameras: MountedCameras =
        object : MountedCameras {
            override val paired: Flow<Int> =
                role.flatMapLatest { role ->
                    if (role != PhoneRole.REMOTE) {
                        own.paired
                    } else {
                        combine(pairing.hubPin, remote.status) { pin, status ->
                            if (pin == null) 0 else maxOf(1, status?.camerasPaired ?: 1)
                        }
                    }
                }

            override val state: Flow<PlayerLinkState> =
                role.flatMapLatest { if (it == PhoneRole.REMOTE) remote.state else own.state }

            override suspend fun run() =
                role.collectLatest { role ->
                    if (role == PhoneRole.REMOTE) {
                        pairing.hubPin.distinctUntilChanged().collectLatest { pin -> if (pin != null) remote.run(pin) }
                    } else {
                        own.run()
                    }
                }

            override suspend fun take(): CameraTake = if (isRemote) takeOnHub() else own.take()
        }

    /** The Hub's `TAKE` as the Visit screen's take: each camera's Photo as its `VISIT` update brings it. */
    private suspend fun takeOnHub(): CameraTake {
        VisitTiming.tapped()
        val updates = Channel<Frame.Visit>(Channel.UNLIMITED)
        val receiving =
            scope.launch {
                try {
                    remote.take().collect { updates.send(it) }
                    updates.close()
                } catch (e: CaptureFailed) {
                    updates.close(e)
                } catch (e: CancellationException) {
                    updates.close()
                    throw e
                } catch (e: Exception) {
                    Log.w(LINK_TAG, "TAKE failed", e)
                    updates.close(CaptureFailed(CaptureFailure.LINK_LOST))
                }
            }
        val first =
            try {
                updates.receive()
            } catch (e: ClosedReceiveChannelException) {
                throw CaptureFailed(CaptureFailure.LINK_LOST)
            }
        VisitTiming.log(
            "VISIT received with ${first.photos.size} of ${first.asked.size} cameras, hub read ${first.readMillis} ms",
        )
        val seen = mutableSetOf<Int>()
        val shots =
            flow {
                suspend fun shotsOf(visit: Frame.Visit) {
                    for (photo in visit.photos) {
                        if (seen.add(photo.number)) emit(shotOf(visit, photo))
                    }
                }
                shotsOf(first)
                try {
                    for (visit in updates) shotsOf(visit)
                } catch (e: CaptureFailed) {
                    Log.i(LINK_TAG, "The hub's updates ended: ${e.message}")
                }
            }.onCompletion { receiving.cancel() }
        return CameraTake(first.asked, first.main, shots.mainFirst(first.main))
    }

    private fun shotOf(
        visit: Frame.Visit,
        photo: VisitPhoto,
    ): CameraShot {
        val camera = photo.camera.orEmpty()
        val jpeg =
            photo.jpeg
                ?: return CameraShot.Missed(
                    photo.number,
                    camera,
                    CaptureFailed(CaptureFailure.CAMERA_ERROR),
                    PlayerLinkState.CONNECTED,
                )
        taken[jpeg] = HubPhoto(visit, photo)
        return CameraShot.Taken(
            photo.number,
            camera,
            ReceivedPhoto(jpeg, photo.width, photo.height, System.currentTimeMillis()),
        )
    }

    override val photos: VisitPhotos =
        object : VisitPhotos by base {
            override suspend fun receive(jpeg: ByteArray): String =
                base.receive(jpeg).also { target -> taken.remove(jpeg)?.let { byTarget[target] = it } }

            override suspend fun persist(source: String): String =
                base.persist(source).also { photo -> byTarget.remove(source)?.let { byPhoto[photo] = it } }

            override suspend fun read(photo: String): PhotoReading? {
                if (!isRemote) return base.read(photo)
                byPhoto.remove(photo)?.let { hub ->
                    VisitTiming.via = "the hub"
                    return reading(photo, hub)
                }
                val state =
                    withTimeoutOrNull(CONNECT_WAIT_MILLIS) { remote.state.first { it != PlayerLinkState.LOOKING } }
                if (state != PlayerLinkState.CONNECTED) {
                    VisitTiming.log("the hub is ${state ?: PlayerLinkState.LOOKING}: reading on this phone")
                    return readHere(photo)
                }
                val bytes = withContext(Dispatchers.IO) { base.resolve(photo).readBytes() }
                VisitTiming.log("READ sent, ${bytes.size} bytes")
                val visitId = UUID.randomUUID().toString()
                val visit =
                    try {
                        remote.read(visitId, bytes)
                    } catch (e: CaptureFailed) {
                        VisitTiming.log("READ failed, ${e.message}: reading on this phone")
                        return readHere(photo, visitId)
                    }
                VisitTiming.log("VISIT received, hub read ${visit.readMillis} ms")
                VisitTiming.via = "the hub"
                return reading(photo, HubPhoto(visit, visit.photos[visit.scoring]))
            }

            override suspend fun readOnThisPhone(photo: String): PhotoReading? = base.read(photo)

            override fun edited(
                photo: String,
                visit: VisitPhase,
            ) {
                val held = onHub ?: return
                val number = held.numbers[photo] ?: return
                val darts = (visit as? VisitPhase.Shown)?.darts.orEmpty().map { it.toEdited() }
                synchronized(held) {
                    val sent = held.sent[photo]
                    if (sent == null) held.sent[photo] = darts
                    if ((sent == null || darts == sent) && number == held.scoring) return
                    held.sending?.cancel()
                    held.sending =
                        scope.launch {
                            delay(EDIT_SETTLE_MILLIS)
                            val edit =
                                synchronized(held) {
                                    held.sent[photo] = darts
                                    held.scoring = number
                                    held.revision += 1
                                    Frame.VisitEdit(
                                        held.visitId,
                                        held.revision,
                                        visit is VisitPhase.Entered,
                                        darts,
                                        number,
                                    )
                                }
                            if (held.waiting) visits.editWaiting(edit.visitId, edit.revision, edit.entered, darts)
                            Log.i(
                                LINK_TAG,
                                "VISIT_EDIT ${edit.visitId} revision ${edit.revision}, camera $number, sent",
                            )
                            remote.edit(edit)
                        }
                }
            }
        }

    /**
     * Fallback (ADR-0010, decision 9): read here, and kept as a waiting Visit until the Hub has it, under
     * the id of the `READ` that failed, if one did.
     */
    private suspend fun readHere(
        photo: String,
        visitId: String = UUID.randomUUID().toString(),
    ): PhotoReading? {
        onHub = null
        val read = base.read(photo)?.copy(readHere = true) ?: return null
        try {
            visits.keepWaiting(
                photo,
                read.located.toVisitPhoto(null, read.width, read.height, null),
                BuildConfig.VERSION_NAME,
                visitId,
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(LINK_TAG, "The Visit read on this phone was not kept for the hub", e)
            return read
        }
        onHub =
            HubVisit(visitId, scoring = 0, waiting = true).also { held ->
                held.numbers[photo] = 0
                if (read.located.toBoard == null) held.sent[photo] = emptyList()
            }
        scope.launch { remote.pushWaiting() }
        return read
    }

    private suspend fun reading(
        photo: String,
        hub: HubPhoto,
    ): PhotoReading {
        val shown = hub.photo
        val (width, height) =
            withContext(Dispatchers.IO) { sizeOf(base.resolve(photo)) }
                ?: (shown.width to shown.height)
        val held =
            onHub?.takeIf { it.visitId == hub.visit.visitId }
                ?: HubVisit(hub.visit.visitId, hub.visit.photos[hub.visit.scoring].number).also { onHub = it }
        synchronized(held) {
            held.numbers[photo] = shown.number
            if (shown.toBoard == null) held.sent[photo] = emptyList()
        }
        return PhotoReading(width, height, shown.toLocated(width, height))
    }

    private companion object {
        const val CONNECT_WAIT_MILLIS = 5_000L

        /** A drag moves a Dart on every frame; only where it settles is worth a frame. */
        const val EDIT_SETTLE_MILLIS = 300L
    }
}

private fun sizeOf(file: File): Pair<Int, Int>? {
    val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.path, options)
    return if (options.outWidth > 0 && options.outHeight > 0) options.outWidth to options.outHeight else null
}

private fun ShownDart.toEdited(): EditedDart =
    EditedDart(
        number = number,
        x = at?.x,
        y = at?.y,
        ring = score.ring,
        segment = score.number,
        unsure = unsure,
        corrected = corrected,
        moved = moved,
        filled = filled,
        read = read?.let { EditedRead(it.at.x, it.at.y, it.score.ring, it.score.number, it.unsure) },
    )
