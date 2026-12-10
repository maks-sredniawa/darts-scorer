package app.dartsscorer.ui.visit

import android.content.Context
import android.graphics.BitmapFactory
import android.util.Log
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import app.dartsscorer.BuildConfig
import app.dartsscorer.MainApplication
import app.dartsscorer.R
import app.dartsscorer.camera.PairingStore
import app.dartsscorer.camera.PhoneRole
import app.dartsscorer.link.CameraLink
import app.dartsscorer.link.CaptureFailed
import app.dartsscorer.link.CaptureFailure
import app.dartsscorer.link.EditedDart
import app.dartsscorer.link.EditedRead
import app.dartsscorer.link.Frame
import app.dartsscorer.link.LINK_TAG
import app.dartsscorer.link.LinkDebug
import app.dartsscorer.link.LinkFinder
import app.dartsscorer.link.LinkIdentity
import app.dartsscorer.link.LinkService
import app.dartsscorer.link.LinkVersion
import app.dartsscorer.link.MulticastHold
import app.dartsscorer.link.PlayerLink
import app.dartsscorer.link.PlayerLinkState
import app.dartsscorer.link.ReceivedPhoto
import app.dartsscorer.link.RemoteLink
import app.dartsscorer.link.toLocated
import app.dartsscorer.theme.Spacing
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
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.util.Collections
import java.util.IdentityHashMap
import java.util.concurrent.ConcurrentHashMap

/**
 * The debug build's half of `phase-H.md` §2: a phone made a Remote in Settings' debug section takes
 * with its Hub's camera and reads on its Hub, and reads on itself while the Hub cannot be reached.
 */
fun visitLinks(
    context: Context,
    pairing: PairingStore,
    playerLink: PlayerLink,
    photos: DeviceVisitPhotos,
    identity: suspend () -> LinkIdentity,
    scope: CoroutineScope,
): VisitLinks = RoleVisitLinks(context, pairing, playerLink, photos, identity, scope)

@OptIn(ExperimentalCoroutinesApi::class)
class RoleVisitLinks(
    context: Context,
    val pairing: PairingStore,
    private val playerLink: PlayerLink,
    private val base: DeviceVisitPhotos,
    identity: suspend () -> LinkIdentity,
    private val scope: CoroutineScope,
) : VisitLinks {
    val remote =
        RemoteLink(
            identity,
            LinkFinder(context, MulticastHold(context) { LinkDebug.skipMulticastLock.value }, LinkService.HUB),
            BuildConfig.VERSION_NAME,
            LinkDebug.hubTarget,
            LinkDebug.ACCEPTS_LOOPBACK,
        )

    val role: StateFlow<PhoneRole> = pairing.role.stateIn(scope, SharingStarted.Eagerly, PhoneRole.PLAYER)

    private val isRemote: Boolean get() = role.value == PhoneRole.REMOTE

    override val pin: Flow<String?> =
        role.flatMapLatest { role ->
            if (role == PhoneRole.REMOTE) pairing.hubPin else pairing.cameraPins.map { it.firstOrNull() }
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
                    return base.read(photo)
                }
                val bytes = withContext(Dispatchers.IO) { base.resolve(photo).readBytes() }
                VisitTiming.log("READ sent, ${bytes.size} bytes")
                val visit =
                    try {
                        remote.read(bytes)
                    } catch (e: CaptureFailed) {
                        VisitTiming.log("READ failed, ${e.message}: reading on this phone")
                        return base.read(photo)
                    }
                VisitTiming.log("VISIT received, hub read ${visit.readMillis} ms")
                VisitTiming.via = "the hub"
                return reading(photo, visit)
            }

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
                            Log.i(LINK_TAG, "VISIT_EDIT ${edit.visitId} revision ${edit.revision} sent")
                            remote.edit(edit)
                        }
                }
            }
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

/**
 * The timing line's Remote half (`phase-H.md` §1, *The apparatus*): the Photo's arrival, what went to
 * the Hub and came back, and when the result was drawn, each as milliseconds since the arrival.
 */
object VisitTiming {
    @Volatile private var arrivedAt = 0L

    @Volatile private var tappedAt = 0L

    @Volatile var via = "this phone"

    fun tapped() {
        tappedAt = System.nanoTime()
        Log.i(LINK_TAG, "Timing: TAKE sent")
    }

    fun arrived() {
        arrivedAt = System.nanoTime()
        via = "this phone"
        Log.i(LINK_TAG, "Timing: arrived")
    }

    fun log(event: String) {
        val since = if (arrivedAt == 0L) "" else ", +${(System.nanoTime() - arrivedAt) / 1_000_000} ms"
        val fromTap = if (tappedAt == 0L) "" else ", +${(System.nanoTime() - tappedAt) / 1_000_000} ms from the tap"
        Log.i(LINK_TAG, "Timing: $event$since$fromTap")
    }

    fun drawn() {
        if (arrivedAt == 0L && tappedAt == 0L) return
        log("drawn, read on $via")
        arrivedAt = 0L
        tappedAt = 0L
    }
}

fun visitArrived() = VisitTiming.arrived()

fun visitDrawn() = VisitTiming.drawn()

/** The Remote link's state on the Visit screen, in B's words, until B brings the chip (`phase-H.md` §5). */
@Composable
fun DebugRemoteStatus() {
    val context = LocalContext.current
    val links =
        remember(context) { (context.applicationContext as MainApplication).container.visitLinks as? RoleVisitLinks }
            ?: return
    val role by links.role.collectAsState()
    if (role != PhoneRole.REMOTE) return
    val state by links.remote.state.collectAsState()
    val status by links.remote.status.collectAsState()
    val version by links.remote.version.collectAsState()
    val words =
        when (state) {
            PlayerLinkState.LOOKING -> stringResource(R.string.debug_remote_looking)
            PlayerLinkState.NOT_FOUND -> stringResource(R.string.debug_remote_not_found)
            PlayerLinkState.PAIR_AGAIN -> stringResource(R.string.debug_remote_pair_again)
            PlayerLinkState.OUTDATED ->
                stringResource(
                    if (version ==
                        LinkVersion.UpdateThis
                    ) {
                        R.string.debug_remote_update_remote
                    } else {
                        R.string.debug_remote_update_hub
                    },
                )
            PlayerLinkState.CONNECTED ->
                status?.let {
                    stringResource(R.string.debug_remote_connected, it.camerasConnected, it.camerasPaired) +
                        if (it.reading) stringResource(R.string.debug_remote_reading) else ""
                } ?: stringResource(R.string.debug_remote_connected, 0, 0)
        }
    Text(
        stringResource(R.string.debug_remote_status, words),
        style = MaterialTheme.typography.bodySmall,
        modifier =
            Modifier
                .padding(horizontal = Spacing.base)
                .semantics { liveRegion = LiveRegionMode.Polite },
    )
}
