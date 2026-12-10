package app.dartsscorer.ui.visit

import android.graphics.BitmapFactory
import android.util.Log
import app.dartsscorer.BuildConfig
import app.dartsscorer.camera.PairingStore
import app.dartsscorer.camera.PhoneRole
import app.dartsscorer.data.VisitStore
import app.dartsscorer.link.CameraLink
import app.dartsscorer.link.CaptureFailed
import app.dartsscorer.link.CaptureFailure
import app.dartsscorer.link.EditedDart
import app.dartsscorer.link.EditedRead
import app.dartsscorer.link.Frame
import app.dartsscorer.link.LINK_TAG
import app.dartsscorer.link.LinkVersion
import app.dartsscorer.link.PlayerLink
import app.dartsscorer.link.PlayerLinkState
import app.dartsscorer.link.ReceivedPhoto
import app.dartsscorer.link.RemoteLink
import app.dartsscorer.link.toLocated
import app.dartsscorer.link.toVisitPhoto
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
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
 * its camera and reads on itself; a Remote takes with its Hub's camera and reads on its Hub, and reads
 * on itself while the Hub cannot be reached (ADR-0010, decision 9).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class RoleVisitLinks(
    private val pairing: PairingStore,
    private val playerLink: PlayerLink,
    private val base: VisitPhotos,
    private val remote: RemoteLink,
    private val visits: VisitStore,
    private val scope: CoroutineScope,
) : VisitLinks {
    private val role: StateFlow<PhoneRole> = pairing.role.stateIn(scope, SharingStarted.Eagerly, PhoneRole.PLAYER)

    private val isRemote: Boolean get() = role.value == PhoneRole.REMOTE

    override val pin: Flow<String?> =
        role.flatMapLatest { role ->
            if (role == PhoneRole.REMOTE) pairing.hubPin else pairing.cameraPins.map { it.firstOrNull() }
        }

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

    /** The Visits a `TAKE` brought, by the JPEG the Visit screen is handed, until it is stored. */
    private val taken = Collections.synchronizedMap(IdentityHashMap<ByteArray, Frame.Visit>())
    private val byTarget = ConcurrentHashMap<String, Frame.Visit>()
    private val byPhoto = ConcurrentHashMap<String, Frame.Visit>()

    /** The Visit on screen read on the Hub, by its Photo, so its corrections go back as `VISIT_EDIT`. */
    private val onHub = ConcurrentHashMap<String, HubVisit>()

    private class HubVisit(
        val visitId: String,
        /** Null until the first Shown phase, which is the reading itself. */
        var lastSent: List<EditedDart>?,
        var revision: Int = 0,
        var sending: Job? = null,
        /** Read on this phone and kept for the Hub, so each correction is kept here too (ADR-0010, decision 9). */
        val waiting: Boolean = false,
    )

    override val link: CameraLink =
        object : CameraLink {
            override val state: StateFlow<PlayerLinkState> =
                combine(role, playerLink.state, remote.state) { role, player, hub ->
                    if (role == PhoneRole.REMOTE) hub else player
                }.stateIn(scope, SharingStarted.Eagerly, PlayerLinkState.LOOKING)

            override suspend fun run(pin: String) = if (isRemote) remote.run(pin) else playerLink.run(pin)

            override suspend fun capture(): ReceivedPhoto {
                if (!isRemote) return playerLink.capture()
                VisitTiming.tapped()
                val visit = remote.take()
                val shown = visit.photos[visit.scoring]
                val jpeg = shown.jpeg ?: throw CaptureFailed(CaptureFailure.LINK_LOST)
                VisitTiming.log(
                    "VISIT received with the camera's Photo, ${jpeg.size} bytes, hub read ${visit.readMillis} ms",
                )
                taken[jpeg] = visit
                return ReceivedPhoto(jpeg, shown.width, shown.height, System.currentTimeMillis())
            }
        }

    override val photos: VisitPhotos =
        object : VisitPhotos by base {
            override suspend fun receive(jpeg: ByteArray): String =
                base.receive(jpeg).also { target -> taken.remove(jpeg)?.let { byTarget[target] = it } }

            override suspend fun persist(source: String): String =
                base.persist(source).also { photo -> byTarget.remove(source)?.let { byPhoto[photo] = it } }

            override suspend fun read(photo: String): PhotoReading? {
                if (!isRemote) return base.read(photo)
                byPhoto.remove(photo)?.let { visit ->
                    VisitTiming.via = "the hub"
                    return reading(photo, visit)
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
                return reading(photo, visit)
            }

            override suspend fun readOnThisPhone(photo: String): PhotoReading? = base.read(photo)

            override fun edited(
                photo: String,
                visit: VisitPhase.Shown,
            ) {
                val held = onHub[photo] ?: return
                val darts = visit.darts.map { it.toEdited() }
                synchronized(held) {
                    val sent = held.lastSent
                    if (sent == null) {
                        held.lastSent = darts
                        return
                    }
                    held.sending?.cancel()
                    if (darts == sent) return
                    held.sending =
                        scope.launch {
                            delay(EDIT_SETTLE_MILLIS)
                            val edit =
                                synchronized(held) {
                                    held.lastSent = darts
                                    held.revision += 1
                                    Frame.VisitEdit(held.visitId, held.revision, visit is VisitPhase.Entered, darts)
                                }
                            if (held.waiting) visits.editWaiting(edit.visitId, edit.revision, edit.entered, darts)
                            Log.i(LINK_TAG, "VISIT_EDIT ${edit.visitId} revision ${edit.revision} sent")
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
        onHub.clear()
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
        onHub[photo] =
            HubVisit(visitId, lastSent = if (read.located.toBoard == null) emptyList() else null, waiting = true)
        scope.launch { remote.pushWaiting() }
        return read
    }

    private suspend fun reading(
        photo: String,
        visit: Frame.Visit,
    ): PhotoReading {
        val shown = visit.photos[visit.scoring]
        val (width, height) =
            withContext(Dispatchers.IO) { sizeOf(base.resolve(photo)) }
                ?: (shown.width to shown.height)
        onHub.clear()
        onHub[photo] = HubVisit(visit.visitId, lastSent = if (shown.toBoard == null) emptyList() else null)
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
