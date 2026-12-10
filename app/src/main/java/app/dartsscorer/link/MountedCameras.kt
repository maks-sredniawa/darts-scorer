package app.dartsscorer.link

import app.dartsscorer.camera.PairedCameras
import app.dartsscorer.camera.ShotOutcome
import app.dartsscorer.camera.chooseCamera
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.ConcurrentHashMap

/** One camera's answer to a take, by its *Camera 1* to *3* and its fingerprint. */
sealed interface CameraShot {
    val number: Int
    val camera: String

    class Taken(
        override val number: Int,
        override val camera: String,
        val photo: ReceivedPhoto,
    ) : CameraShot

    /** [seen] is the camera's link state when it failed, which names the failure on the Visit screen. */
    class Missed(
        override val number: Int,
        override val camera: String,
        val failure: CaptureFailed,
        val seen: PlayerLinkState,
    ) : CameraShot
}

/**
 * One tap's take: the numbers of the cameras asked, in pairing order, the main one's, and their
 * answers as they come, the main camera's before any other (ADR-0010, decision 8).
 */
class CameraTake(
    val asked: List<Int>,
    val main: Int,
    val shots: Flow<CameraShot>,
)

/** What the Visit screen takes with: a Hub or Player's phone's own cameras, or on a Remote its Hub's. */
interface MountedCameras {
    /** How many cameras there are to take with; 0 while none is paired. */
    val paired: Flow<Int>

    /** The chip's state: connected while any camera is, else the main camera's. */
    val state: Flow<PlayerLinkState>

    /** Holds every link until cancelled: only while a screen is in front. */
    suspend fun run()

    /** Asks every connected camera at once; [CaptureFailed] when there was none to ask. */
    suspend fun take(): CameraTake
}

/** One link per paired camera, kept for the app so every screen shares its connection and state. */
class CameraLinks(
    private val newLink: (camera: String) -> CameraLink,
) {
    private val links = ConcurrentHashMap<String, CameraLink>()

    fun of(camera: String): CameraLink = links.getOrPut(camera) { newLink(camera) }

    /** Each camera's state, in the order given. */
    fun states(order: List<String>): Flow<List<PlayerLinkState>> =
        if (order.isEmpty()) flowOf(emptyList()) else combine(order.map { of(it).state }) { it.toList() }

    /** Holds the link to every camera in [order] until cancelled. */
    suspend fun run(order: List<String>) =
        coroutineScope { order.forEach { camera -> launch { of(camera).run(camera) } } }
}

/** Connected while any camera is, so a working second camera is never hidden behind the main one's state. */
fun chipState(
    states: List<PlayerLinkState>,
    main: Int,
): PlayerLinkState =
    when {
        PlayerLinkState.CONNECTED in states -> PlayerLinkState.CONNECTED
        else -> states.getOrNull(main) ?: PlayerLinkState.LOOKING
    }

/** Holds back every other camera's answer until the main camera's has come, so it is read first. */
fun Flow<CameraShot>.mainFirst(main: Int): Flow<CameraShot> =
    flow {
        val held = mutableListOf<CameraShot>()
        var mainCame = false
        collect { shot ->
            when {
                mainCame -> emit(shot)
                shot.number == main -> {
                    mainCame = true
                    emit(shot)
                    held.forEach { emit(it) }
                    held.clear()
                }
                else -> held += shot
            }
        }
        held.forEach { emit(it) }
    }

/** A Hub or Player's phone's own cameras, from the pairing store's list. */
@OptIn(ExperimentalCoroutinesApi::class)
class PlayerCameras(
    private val cameras: Flow<PairedCameras>,
    private val links: CameraLinks,
) : MountedCameras {
    override val paired: Flow<Int> = cameras.map { it.order.size }.distinctUntilChanged()

    override val state: Flow<PlayerLinkState> =
        cameras.flatMapLatest { paired ->
            val main = paired.order.indexOf(paired.mainCamera)
            links.states(paired.order).map { chipState(it, main) }
        }

    override suspend fun run() = cameras.map { it.order }.distinctUntilChanged().collectLatest { links.run(it) }

    /**
     * Waits up to [CONNECT_WAIT_MILLIS] for the main camera's link to settle, then asks the main
     * camera and every other one connected; the main camera is asked even when it is not, so its
     * failure says why it sent nothing.
     */
    override suspend fun take(): CameraTake {
        val paired = cameras.first()
        val main = paired.mainCamera ?: throw CaptureFailed(CaptureFailure.NOT_CONNECTED)
        withTimeoutOrNull(CONNECT_WAIT_MILLIS) { links.of(main).state.first { it != PlayerLinkState.LOOKING } }
        val connected = paired.order.filter { links.of(it).state.value == PlayerLinkState.CONNECTED }
        if (connected.isEmpty()) throw CaptureFailed(CaptureFailure.NOT_CONNECTED)
        val asked = paired.order.filter { it == main || it in connected }
        val shots =
            channelFlow {
                asked.forEach { camera -> launch { send(shot(paired.numberOf(camera), camera)) } }
            }
        return CameraTake(asked.map(paired::numberOf), paired.numberOf(main), shots.mainFirst(paired.numberOf(main)))
    }

    private suspend fun shot(
        number: Int,
        camera: String,
    ): CameraShot {
        val link = links.of(camera)
        if (link.state.value != PlayerLinkState.CONNECTED) {
            return CameraShot.Missed(number, camera, CaptureFailed(CaptureFailure.NOT_CONNECTED), link.state.value)
        }
        return try {
            CameraShot.Taken(number, camera, link.capture())
        } catch (e: CaptureFailed) {
            CameraShot.Missed(number, camera, e, link.state.value)
        }
    }

    companion object {
        /** How long a tap waits for the main camera's link to come up (ADR-0009, decision 8). */
        const val CONNECT_WAIT_MILLIS = 5_000L
    }
}

fun VisitPhoto.outcome(): ShotOutcome =
    when {
        jpeg == null && camera != null -> ShotOutcome.NO_PHOTO
        toBoard == null -> ShotOutcome.NO_BOARD
        else -> ShotOutcome.BOARD
    }

/** A camera that sent no Photo, as a `VISIT` names it. */
fun missedPhoto(
    number: Int,
    camera: String,
): VisitPhoto = VisitPhoto(camera, 0, 0, null, null, emptyList(), number)

/** One update of a Hub's Visit: the Photos read so far, by number, and which of them scores. */
class HubVisit(
    val asked: List<Int>,
    val main: Int,
    val photos: List<VisitPhoto>,
    val scoring: Int,
    val readMillis: Int,
)

/** Where the camera numbered [number] stands among [answered], for [chooseCamera]. */
fun outcomesOf(
    asked: List<Int>,
    answered: List<VisitPhoto>,
): List<ShotOutcome> =
    asked.map { number ->
        answered.firstOrNull { it.number == number }?.outcome()
            ?: ShotOutcome.PENDING
    }

/**
 * A Hub's `TAKE`: [MountedCameras.take], each Photo [read] as it comes, the main camera's first, and
 * the Visit so far after each, from the first Photo on. A Visit with one Photo is a Visit; with none,
 * the main camera's failure.
 */
fun hubTake(
    cameras: MountedCameras,
    read: suspend (CameraShot.Taken) -> HubReading,
): Flow<HubVisit> =
    flow {
        val take = cameras.take()
        val answered = sortedMapOf<Int, VisitPhoto>()
        var readMillis = 0
        var failure: CaptureFailed? = null
        take.shots.collect { shot ->
            answered[shot.number] =
                when (shot) {
                    is CameraShot.Taken ->
                        try {
                            read(shot).also { readMillis = it.readMillis }.photo
                        } catch (e: CaptureFailed) {
                            if (shot.number == take.main || failure == null) failure = e
                            missedPhoto(shot.number, shot.camera)
                        }
                    is CameraShot.Missed -> {
                        if (shot.number == take.main || failure == null) failure = shot.failure
                        missedPhoto(shot.number, shot.camera)
                    }
                }
            val photos = answered.values.toList()
            val choice = chooseCamera(outcomesOf(take.asked, photos), take.asked.indexOf(take.main))
            val counting = choice.counting ?: return@collect
            val scoring = photos.indexOfFirst { it.number == take.asked[counting] }
            emit(HubVisit(take.asked, take.main, photos, scoring, readMillis))
        }
        if (answered.values.none { it.jpeg != null }) throw failure ?: CaptureFailed(CaptureFailure.CAMERA_ERROR)
    }
