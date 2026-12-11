package app.dartsscorer.ui.visit

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.dartsscorer.MainApplication
import app.dartsscorer.camera.PairingStore
import app.dartsscorer.camera.ShotOutcome
import app.dartsscorer.camera.chooseCamera
import app.dartsscorer.data.AppPreferences
import app.dartsscorer.link.CameraShot
import app.dartsscorer.link.CameraTake
import app.dartsscorer.link.CaptureError
import app.dartsscorer.link.CaptureFailed
import app.dartsscorer.link.CaptureFailure
import app.dartsscorer.link.MountedCameras
import app.dartsscorer.link.PlayerLinkState
import app.dartsscorer.scoring.Point
import app.dartsscorer.scoring.ReadRoute
import app.dartsscorer.scoring.Ring
import app.dartsscorer.tip.TipJar
import app.dartsscorer.tip.tipAskDue
import app.dartsscorer.ui.scoreboard.ScoreboardFeed
import app.dartsscorer.ui.scoreboard.ScoreboardUi
import app.dartsscorer.ui.scoreboard.SecondScreen
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.time.Instant

/** Why *Take with the mounted camera* brought no Photo (ADR-0009, decision 8), said until the next try. */
enum class CameraFailure {
    NoReply,
    Lost,
    NotFound,
    PairAgain,
    Outdated,
    Busy,
    NotReady,
    NoPermission,
    Failed,
    NotSaved,
}

/** The Mounted cameras on the Visit screen, or on a Remote its Hub; absent while neither is paired. */
data class MountedCameraUi(
    val link: PlayerLinkState = PlayerLinkState.LOOKING,
    val capturing: Boolean = false,
    val failure: CameraFailure? = null,
    /** Set on a Remote: the link is to its Hub, and these are the Hub's cameras. */
    val hub: HubView? = null,
    /** How many cameras a tap asks, for *Take with the mounted cameras* and *Taking the Photos…*. */
    val count: Int = 1,
)

/** One camera's Photo of a Visit taken with several: [phase] is null when the camera sent no Photo. */
data class CameraPhoto(
    val number: Int,
    val phase: VisitPhase?,
)

/**
 * A Visit taken with several cameras (`phase-H.md` §5): their Photos as they came, by number. The
 * Visit's own `phase` is always the [counting] camera's, so a correction never reaches another; the
 * [shown] camera is the one on screen. [fellBackFrom] is the main camera's number while another scores
 * in its place, and [switched] says the shown camera's line once a segment was chosen.
 */
data class VisitCameras(
    val photos: List<CameraPhoto>,
    val main: Int,
    val counting: Int,
    val shown: Int = counting,
    val fellBackFrom: Int? = null,
    val mainSentNothing: Boolean = false,
    val switched: Boolean = false,
    /** The first Photo's file, so the result's heading takes focus once a Visit, not on every switch. */
    val arrival: File? = null,
)

/**
 * A failure read from the link's state ([readFrom]) lasts only while the link stays there: once the
 * chip moves on it says the newer state, so *Pair again* never lingers under *Camera not found*.
 */
private data class Capture(
    val capturing: Boolean = false,
    val failure: CameraFailure? = null,
    val readFrom: PlayerLinkState? = null,
)

private val FROM_LINK = setOf(CameraFailure.NotFound, CameraFailure.PairAgain, CameraFailure.Outdated)

/** How the Photo on screen reached the app: only one it took may be sent (`phase-S.md` D3). */
enum class PhotoSource { Camera, Mounted, Picked, Sample }

/** What a Sent Photo's labels need besides the Darts on screen (`phase-S.md` §2); [read] is every Dart the model found. */
data class VisitOrigin(
    val source: PhotoSource,
    val route: ReadRoute?,
    val calibration: Map<String, Point>,
    val read: List<DartRead>,
)

/** Something that went wrong outside the Visit's own result, said in a banner until the next Photo. */
enum class VisitNotice { NoCamera, CameraDenied, Unreadable }

data class VisitUiState(
    val phase: VisitPhase = VisitPhase.Empty,
    val notice: VisitNotice? = null,
    /** The line saying why *Take a Photo* needs the camera, before the system asks (`phase-G.md` D5). */
    val cameraRationale: Boolean = false,
    /** False wherever Play will not sell a tip: nothing is asked for that cannot be bought. */
    val showTipAsk: Boolean = false,
    val keypad: Keypad? = null,
    /** The Dart last removed, offered back with *Undo* until the next change or the snackbar's dismissal. */
    val removed: ShownDart? = null,
    /** Where focus goes next, once the sheet has closed; cleared by [VisitViewModel.focusPlaced]. */
    val focus: VisitFocus? = null,
    val camera: MountedCameraUi? = null,
    /** The Visit on screen was read on this Remote because its Hub could not be reached (ADR-0010, decision 9). */
    val readHere: Boolean = false,
    /** Null until the stored count is read, so the empty state never decides on a count it has not seen. */
    val visitsScored: Int? = null,
    /** Whether the result on screen carries the check line: decided when its reading started (phase-3.md §2). */
    val checkEach: Boolean = false,
    val howToSheetOpen: Boolean = false,
    /** The Visit on screen is the Sample Photo: never counted, kept or sent to a Hub (phase-3.md D5). */
    val sample: Boolean = false,
    val scoreboard: ScoreboardUi = ScoreboardUi(),
    val cameras: VisitCameras? = null,
    val origin: VisitOrigin? = null,
)

/** What is on screen: the counting camera's Visit, or the camera chosen to look at. */
val VisitUiState.shownPhase: VisitPhase
    get() {
        val cameras = cameras ?: return phase
        if (cameras.shown == cameras.counting) return phase
        return cameras.photos.firstOrNull { it.number == cameras.shown }?.phase ?: phase
    }

/** Corrections reach only the camera that counts (`phase-H.md` §5). */
val VisitUiState.correctable: Boolean get() = cameras == null || cameras.shown == cameras.counting

/** The counting camera's Photo, which a sent Photo's pending *Delete* waits on whichever camera is shown (`phase-S.md` D6). */
val VisitUiState.shareKey: String? get() = (phase as? VisitPhase.Shown)?.photo?.name

/** Each camera's Photo with the counting camera's as it now stands, corrections included. */
val VisitUiState.cameraPhotos: List<CameraPhoto>
    get() = cameras?.photos?.map { if (it.number == cameras.counting) it.copy(phase = phase) else it }.orEmpty()

/** Two cameras whose Darts add up to different totals. */
val VisitUiState.camerasDisagree: Boolean
    get() = cameraPhotos.mapNotNull { (it.phase as? VisitPhase.Shown)?.darts?.total }.distinct().size > 1

class VisitViewModel(
    private val preferences: AppPreferences,
    private val pairing: PairingStore,
    tipJar: TipJar,
    installedAt: Instant,
    private val photos: VisitPhotos,
    private val saved: SavedStateHandle,
    private val cameras: MountedCameras,
    private val io: CoroutineDispatcher = Dispatchers.IO,
    hub: Flow<HubView?> = flowOf(null),
    private val scoreboard: ScoreboardFeed = ScoreboardFeed(),
    secondScreen: Flow<SecondScreen?> = flowOf(null),
) : ViewModel() {
    private val visit =
        MutableStateFlow(VisitUiState(phase = if (saved.contains(PHOTO)) VisitPhase.Reading else VisitPhase.Empty))

    private val capture = MutableStateFlow(Capture())

    private val dragging = MutableStateFlow(false)

    private val cameraState: StateFlow<PlayerLinkState> =
        cameras.state.stateIn(viewModelScope, SharingStarted.Eagerly, PlayerLinkState.LOOKING)

    private val camera =
        combine(cameras.paired, cameraState, capture, hub) { paired, link, capture, hub ->
            if (paired == 0) {
                null
            } else {
                MountedCameraUi(
                    link,
                    capture.capturing,
                    capture.failure.takeIf { capture.readFrom in setOf(null, link) },
                    hub,
                    paired,
                )
            }
        }

    val state: StateFlow<VisitUiState> =
        combine(visit, preferences.tipAsked, preferences.visitsScored, tipJar.offers) { visit, asked, visits, offers ->
            visit.copy(
                visitsScored = visits,
                showTipAsk =
                    visit.phase == VisitPhase.Empty &&
                        offers.isNotEmpty() &&
                        tipAskDue(asked, visits, installedAt, Instant.now()),
            )
        }.combine(camera) { visit, camera -> visit.copy(camera = camera) }
            .combine(combine(preferences.scoreboard, secondScreen) { on, screen -> ScoreboardUi(on, screen != null) }) {
                visit,
                board,
                ->
                visit.copy(scoreboard = board)
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), visit.value)

    // phase-1.md §4, The start-up sweep. The handle is read here, on the main thread, because
    // cameraReturned may clear CAMERA before the sweep runs.
    private val swept: Job =
        sweep(keep = saved.get<String>(PHOTO), pending = saved.get<String>(CAMERA))

    private var arriving: Job? = null
    private var linking: Job? = null
    private var taking: Job? = null

    /** Each camera's stored Photo of the Visit on screen, and the Darts as read on it. */
    private var cameraFiles: Map<Int, String> = emptyMap()
    private var cameraReads: Map<Int, List<ShownDart>> = emptyMap()
    private var cameraOrigins: Map<Int, VisitOrigin> = emptyMap()

    /** Once the player picks the camera that scores, a camera answering later never takes it back. */
    private var playerChose = false

    /** The Darts as the model read them on the Photo on screen, to tell which the player removed. */
    private var readDarts: List<ShownDart> = emptyList()

    init {
        // Prices are queried only once the ask could be due, saving a product query on every other
        // start. The binding itself happens on every foreground anyway, to settle tips.
        viewModelScope.launch {
            val due =
                tipAskDue(preferences.tipAsked.first(), preferences.visitsScored.first(), installedAt, Instant.now())
            if (due) tipJar.refresh()
        }
        saved.get<String>(PHOTO)?.let { photo -> arriving = viewModelScope.launch { show(photo) } }
        // `phase-T.md` §2: a correction reaches the Scoreboard when it is committed, never mid-drag.
        scoreboard.follow(
            viewModelScope,
            combine(visit, camera, dragging) { visit, camera, dragging -> Triple(visit.phase, camera, dragging) }
                .filter { !it.third }
                .map { it.first to it.second }
                .distinctUntilChanged(),
        )
        viewModelScope.launch {
            visit.map { it.phase }.distinctUntilChanged().collect { phase ->
                if ((phase is VisitPhase.Shown || phase is VisitPhase.NoBoard) && !visit.value.sample) {
                    saved.get<String>(PHOTO)?.let { photos.edited(it, phase) }
                }
            }
        }
    }

    /** The chip's *Show the Scoreboard*: the switch on, as Settings' (`phase-T.md` D9). */
    fun showScoreboard() {
        viewModelScope.launch { preferences.setScoreboard(true) }
    }

    fun answerTipAsk() {
        viewModelScope.launch { preferences.markTipAsked() }
    }

    /** The Uri to hand the camera app, remembered across process death until it comes back. */
    fun cameraTarget(): String = photos.newCameraTarget().also { saved[CAMERA] = it }

    fun cameraUnavailable() {
        saved.remove<String>(CAMERA)
        visit.update { it.copy(notice = VisitNotice.NoCamera) }
    }

    /**
     * *Take a Photo* without `CAMERA`: the rationale while the system would still ask, which is before
     * the first ask or after a denial it will ask again for, and otherwise the banner.
     */
    fun cameraNotAllowed(systemWouldExplain: Boolean) {
        viewModelScope.launch {
            val ask = systemWouldExplain || !pairing.cameraAsked.first()
            visit.update { if (ask) it.copy(cameraRationale = true) else it.copy(notice = VisitNotice.CameraDenied) }
        }
    }

    fun cameraRationaleClosed() = visit.update { it.copy(cameraRationale = false) }

    fun cameraPermissionAnswered(granted: Boolean) {
        viewModelScope.launch { pairing.markCameraAsked() }
        if (!granted) visit.update { it.copy(notice = VisitNotice.CameraDenied) }
    }

    fun cameraAllowed() = visit.update { if (it.notice == VisitNotice.CameraDenied) it.copy(notice = null) else it }

    fun cameraReturned(taken: Boolean) {
        val target = saved.remove<String>(CAMERA) ?: return
        if (taken) {
            arrive(target, cameraTarget = target)
        } else {
            viewModelScope.launch(io) { photos.discardCameraTarget(target) }
        }
    }

    fun photoChosen(source: String?) {
        if (source != null) arrive(source, cameraTarget = null)
    }

    fun trySample() {
        arriving?.cancel()
        // Started only once tracked, so a second tap or a Photo chosen meanwhile cancels it: an
        // immediate dispatcher would otherwise run it into arrive() before it is tracked.
        val sampling =
            viewModelScope.launch(start = CoroutineStart.LAZY) {
                // The sweep deletes every camera target it finds, so the Sample is written after it.
                swept.join()
                val target =
                    try {
                        photos.sample()
                    } catch (e: IOException) {
                        visit.update { it.copy(notice = VisitNotice.Unreadable) }
                        return@launch
                    }
                arrive(target, cameraTarget = target, sample = true)
            }
        arriving = sampling
        sampling.start()
    }

    /** The links are held only while the Visit screen is in front: nothing runs in the background. */
    fun startLink() {
        if (linking?.isActive == true) return
        linking = viewModelScope.launch { cameras.run() }
    }

    fun stopLink() {
        linking?.cancel()
        linking = null
    }

    /**
     * Asks every connected camera at once (ADR-0010, decision 8): the first Photo to come, the main
     * camera's when it sent one, starts the Visit and is read at once, and the others follow into it.
     */
    fun takeWithMountedCamera() {
        if (capture.value.capturing) return
        capture.value = Capture(capturing = true)
        taking?.cancel()
        taking =
            viewModelScope.launch {
                capture.value =
                    try {
                        collect(cameras.take())
                    } catch (e: CaptureFailed) {
                        failed(failureOf(e, cameraState.value), cameraState.value)
                    }
            }
    }

    private fun failed(
        failure: CameraFailure,
        seen: PlayerLinkState,
    ) = Capture(failure = failure, readFrom = seen.takeIf { failure in FROM_LINK })

    /** The take's failure, the main camera's first, when no camera's Photo started a Visit. */
    private suspend fun collect(take: CameraTake): Capture {
        var started = false
        // A first Photo this phone could not store or read already says so in the Visit's notice.
        var tried = false
        var failure: Capture? = null
        val missed = mutableListOf<CameraPhoto>()
        playerChose = false
        take.shots.collect { shot ->
            val target =
                when (shot) {
                    is CameraShot.Missed -> {
                        if (failure == null || shot.number == take.main) {
                            failure = failed(failureOf(shot.failure, shot.seen), shot.seen)
                        }
                        null
                    }
                    is CameraShot.Taken ->
                        try {
                            photos.receive(shot.photo.jpeg)
                        } catch (e: IOException) {
                            if (failure == null) failure = Capture(failure = CameraFailure.NotSaved)
                            null
                        }
                }
            when {
                target == null && started -> addCameraPhoto(CameraPhoto(shot.number, null))
                target == null -> missed += CameraPhoto(shot.number, null)
                started -> addCameraPhoto(shot.number, target)
                else -> {
                    capture.value = Capture()
                    started = startCameraVisit(take, shot.number, target, missed)
                    if (!started) {
                        capture.value = Capture(capturing = true)
                        missed += CameraPhoto(shot.number, null)
                        tried = true
                    }
                }
            }
            if (started) choose(take)
        }
        if (started) return Capture()
        return failure ?: if (tried) Capture() else Capture(failure = CameraFailure.Failed)
    }

    /** False, the Photo counted as missed, when it could not be stored or read: the next camera's starts the Visit. */
    private suspend fun startCameraVisit(
        take: CameraTake,
        number: Int,
        target: String,
        missed: List<CameraPhoto>,
    ): Boolean {
        arriving?.cancel()
        val photo = arriveNow(target, cameraTarget = target, linked = true) ?: return false
        cameraFiles = mapOf(number to photo)
        visit.update {
            it.copy(
                cameras =
                    VisitCameras(
                        (missed + CameraPhoto(number, VisitPhase.Reading)).sortedBy { p -> p.number },
                        take.main,
                        number,
                        arrival = photos.resolve(photo),
                    ),
            )
        }
        show(photo, keepNoBoard = true)
        if (visit.value.cameras == null) {
            cameraFiles = emptyMap()
            return false
        }
        cameraReads = mapOf(number to readDarts)
        cameraOrigins =
            visit.value.origin
                ?.let { mapOf(number to it) }
                .orEmpty()
        visit.update { state -> state.copy(cameras = state.cameras?.copy(photos = state.cameraPhotos)) }
        return true
    }

    private suspend fun addCameraPhoto(
        number: Int,
        target: String,
    ) {
        val photo =
            try {
                photos.persist(target)
            } catch (e: IOException) {
                null
            } catch (e: SecurityException) {
                null
            }
        withContext(io) { photos.discardCameraTarget(target) }
        val reading = photo?.let { readOrNull(it, sample = false) }
        val phase = photo?.let { stored -> reading?.let { phaseOf(photos.resolve(stored), it) } }
        if (photo != null) {
            if (reading == null || phase == null) {
                withContext(io) { photos.delete(photo) }
            } else {
                cameraFiles = cameraFiles + (number to photo)
                val darts = (phase as? VisitPhase.Scored)?.darts.orEmpty()
                cameraReads = cameraReads + (number to darts)
                cameraOrigins = cameraOrigins + (number to originOf(reading, PhotoSource.Mounted, darts))
                if (phase is VisitPhase.NoBoard) withContext(io) { photos.keepNoBoard(phase) }
            }
        }
        addCameraPhoto(CameraPhoto(number, phase))
    }

    private fun addCameraPhoto(photo: CameraPhoto) {
        visit.update { state ->
            val cameras = state.cameras ?: return@update state
            state.copy(cameras = cameras.copy(photos = (cameras.photos + photo).sortedBy { it.number }))
        }
    }

    /**
     * The camera that scores, by [chooseCamera], while the player has not chosen one and the counting
     * camera's Photo has no Board the player could have corrected.
     */
    private suspend fun choose(take: CameraTake) {
        val state = visit.value
        val cameras = state.cameras ?: return
        if (playerChose) return
        val photos = state.cameraPhotos
        val outcomes = take.asked.map { number -> photos.firstOrNull { it.number == number }.outcome() }
        val counting = chooseCamera(outcomes, take.asked.indexOf(take.main)).counting?.let(take.asked::get) ?: return
        if (counting != cameras.counting && state.phase is VisitPhase.NoBoard) switchTo(counting, byPlayer = false)
        val now = visit.value.cameras ?: return
        val mainOutcome = outcomes[take.asked.indexOf(take.main)]
        val fellBack =
            now.counting != take.main &&
                mainOutcome != ShotOutcome.PENDING &&
                outcomes[take.asked.indexOf(now.counting)] == ShotOutcome.BOARD
        visit.update {
            it.copy(
                cameras =
                    now.copy(
                        fellBackFrom = take.main.takeIf { fellBack },
                        mainSentNothing = fellBack && mainOutcome == ShotOutcome.NO_PHOTO,
                    ),
            )
        }
    }

    private fun CameraPhoto?.outcome(): ShotOutcome =
        when (val phase = this?.let { it.phase ?: return ShotOutcome.NO_PHOTO }) {
            null, VisitPhase.Reading, VisitPhase.Empty -> ShotOutcome.PENDING
            is VisitPhase.NoBoard -> ShotOutcome.NO_BOARD
            is VisitPhase.Shown -> ShotOutcome.BOARD
        }

    /** A segment chosen: that camera's Photo and reading on screen, the Visit's Score unchanged. */
    fun showCamera(number: Int) {
        visit.update { state ->
            val cameras = state.cameras ?: return@update state
            if (cameras.photos.none { it.number == number && it.phase != null }) return@update state
            state.copy(cameras = cameras.copy(shown = number, switched = true), keypad = null)
        }
    }

    /** *Score with this camera*: this Visit only; the main camera stays the hub's or this phone's choice. */
    fun scoreWithShown() {
        val cameras = visit.value.cameras ?: return
        if (cameras.shown == cameras.counting) return
        playerChose = true
        viewModelScope.launch { switchTo(cameras.shown, byPlayer = true) }
    }

    private suspend fun switchTo(
        number: Int,
        byPlayer: Boolean,
    ) {
        val state = visit.value
        val cameras = state.cameras ?: return
        val photo = cameraFiles[number] ?: return
        val phase = cameras.photos.firstOrNull { it.number == number }?.phase ?: return
        if (phase !is VisitPhase.NoBoard && phase !is VisitPhase.Shown) return
        saved[PHOTO] = photo
        readDarts = cameraReads[number].orEmpty()
        // A fallback is the first result the player sees, so its check line is decided here (phase-3.md §2).
        val checkEach =
            if (byPlayer) {
                state.checkEach
            } else {
                FirstRun.checkLine(saved.get<Int>(SCORED_BEFORE) ?: preferences.visitsScored.first(), readDarts)
            }
        visit.value =
            state.copy(
                phase = phase,
                checkEach = checkEach,
                origin = cameraOrigins[number],
                keypad = null,
                removed = null,
                cameras =
                    cameras.copy(
                        photos = state.cameraPhotos,
                        counting = number,
                        shown = if (byPlayer || cameras.shown == cameras.counting) number else cameras.shown,
                        fellBackFrom = if (byPlayer) null else cameras.fellBackFrom,
                    ),
            )
        if (!byPlayer && phase is VisitPhase.Scored) preferences.incrementVisitsScored(photo)
    }

    private fun failureOf(
        e: CaptureFailed,
        seen: PlayerLinkState,
    ): CameraFailure =
        when (e.failure) {
            CaptureFailure.TIMED_OUT -> CameraFailure.NoReply
            CaptureFailure.LINK_LOST -> CameraFailure.Lost
            CaptureFailure.NOT_CONNECTED ->
                when (seen) {
                    PlayerLinkState.PAIR_AGAIN -> CameraFailure.PairAgain
                    PlayerLinkState.OUTDATED -> CameraFailure.Outdated
                    PlayerLinkState.CONNECTED -> CameraFailure.Lost
                    else -> CameraFailure.NotFound
                }
            CaptureFailure.CAMERA_ERROR ->
                when (e.code) {
                    CaptureError.BUSY -> CameraFailure.Busy
                    CaptureError.NOT_READY -> CameraFailure.NotReady
                    CaptureError.PERMISSION -> CameraFailure.NoPermission
                    else -> CameraFailure.Failed
                }
        }

    private fun arrive(
        source: String,
        cameraTarget: String?,
        sample: Boolean = false,
    ) {
        arriving?.cancel()
        taking?.cancel()
        capture.update { it.copy(capturing = false, failure = null) }
        arriving =
            viewModelScope.launch {
                val photo = arriveNow(source, cameraTarget, linked = false, sample = sample) ?: return@launch
                show(photo)
            }
    }

    /**
     * The Photo stored as the Visit's, the last Visit's Photos gone; null, the last Visit still on
     * screen, when it could not be stored.
     */
    private suspend fun arriveNow(
        source: String,
        cameraTarget: String?,
        linked: Boolean,
        sample: Boolean = false,
    ): String? {
        val before = visit.value.phase.takeUnless { it == VisitPhase.Reading } ?: VisitPhase.Empty
        val beforeCameras = visit.value.cameras
        val ended = marked(before)
        val wasSample = visit.value.sample
        val wasOrigin = visit.value.origin
        visit.update {
            it.copy(
                phase = VisitPhase.Reading,
                readHere = false,
                checkEach = false,
                howToSheetOpen = false,
                sample = sample,
                origin = null,
                notice = null,
                keypad = null,
                removed = null,
                focus = if (linked) VisitFocus.Reading else null,
                cameras = null,
            )
        }
        saved[SCORED_BEFORE] = preferences.visitsScored.first()
        swept.join()
        val photo =
            try {
                photos.persist(source)
            } catch (e: IOException) {
                null
            } catch (e: SecurityException) {
                null
            }
        withContext(io) { cameraTarget?.let(photos::discardCameraTarget) }
        if (photo == null) {
            visit.update {
                it.copy(
                    phase = before,
                    sample = wasSample,
                    origin = wasOrigin,
                    cameras = beforeCameras,
                    notice = VisitNotice.Unreadable,
                    focus = null,
                )
            }
            return null
        }
        val previous = saved.get<String>(PHOTO)
        val others = cameraFiles.values.filter { it != previous }
        cameraFiles = emptyMap()
        cameraReads = emptyMap()
        cameraOrigins = emptyMap()
        saved[PHOTO] = photo
        saved[SAMPLE] = sample
        saved[SOURCE] = sourceOf(cameraTarget, linked, sample).name
        withContext(io) {
            previous?.let { old ->
                ended?.let { (shown, removed) -> photos.keep(shown, removed) }
                photos.delete(old)
            }
            others.forEach(photos::delete)
        }
        return photo
    }

    /** Called on every stop of the screen, which each close or kill passes through, so the last Visit is kept too. */
    fun keepShown() {
        val (shown, removed) = marked(visit.value.phase) ?: return
        viewModelScope.launch(io) { photos.keep(shown, removed) }
    }

    fun openDart(number: Int) {
        visit.update { state ->
            if (!state.correctable) return@update state
            val shown = state.phase as? VisitPhase.Shown ?: return@update state
            val dart = shown.darts.firstOrNull { it.number == number } ?: return@update state
            state.copy(keypad = Correction.open(dart, (shown as? VisitPhase.Scored)?.toBoard))
        }
    }

    /** *Add a Dart*, and on no Board found *Enter the Score yourself* (D6): the keypad with nothing picked. */
    fun addDart() {
        visit.update { state ->
            if (!state.correctable) return@update state
            val phase = state.phase
            val open = phase is VisitPhase.NoBoard || (phase is VisitPhase.Shown && Correction.canAdd(phase.darts))
            if (open) state.copy(keypad = Keypad(dart = null)) else state
        }
    }

    /** A tap on an empty spot of the Photo, in its pixels: a new Dart with the bed under the finger. */
    fun addDartAt(photo: Point) {
        visit.update { state ->
            if (!state.correctable) return@update state
            val scored = state.phase as? VisitPhase.Scored ?: return@update state
            if (Correction.canPlace(scored.darts)) {
                state.copy(keypad = Correction.openAt(photo, scored.toBoard))
            } else {
                state
            }
        }
    }

    fun pickRing(ring: Ring) = visit.update { state -> state.copy(keypad = state.keypad?.withRing(ring)) }

    fun pickNumber(number: Int) = visit.update { state -> state.copy(keypad = state.keypad?.withNumber(number)) }

    fun pickBullOrMiss(ring: Ring) = visit.update { state -> state.copy(keypad = state.keypad?.withBullOrMiss(ring)) }

    fun dismissKeypad() {
        visit.update { state ->
            val keypad = state.keypad ?: return@update state
            val focus =
                when {
                    keypad.dart != null -> VisitFocus.Chip(keypad.dart)
                    state.phase is VisitPhase.Shown -> Correction.focusAfterDismissing(state.phase.darts)
                    state.phase is VisitPhase.NoBoard -> VisitFocus.EnterScore
                    else -> VisitFocus.AddDart
                }
            state.copy(keypad = null, focus = focus)
        }
    }

    /** *Done*: the keypad's Score onto its Dart. The first Dart entered by hand counts the Visit, once. */
    fun commitKeypad() {
        val before = visit.value
        val keypad = before.keypad ?: return
        if (keypad.score == null) return
        val (shown, darts) =
            when (val phase = before.phase) {
                is VisitPhase.Scored -> phase to Correction.commit(phase.darts, keypad, phase.toBoard)
                is VisitPhase.Entered -> phase to Correction.commit(phase.darts, keypad, null)
                is VisitPhase.NoBoard ->
                    VisitPhase.Entered(phase.photo, phase.width, phase.height, emptyList()).let {
                        it to Correction.commit(it.darts, keypad, null)
                    }
                else -> return
            }
        val committed = keypad.dart ?: darts.firstOrNull { it !in shown.darts }?.number
        visit.value =
            before.copy(
                phase = shown.withDarts(darts),
                keypad = null,
                removed = null,
                focus = committed?.let { VisitFocus.Chip(it) },
            )
        if (shown is VisitPhase.Entered && darts.isNotEmpty() && !before.sample) {
            saved.get<String>(PHOTO)?.let { viewModelScope.launch { preferences.incrementVisitsScored(it) } }
        }
    }

    /** A Dart's ring dragged to [to], in Photo pixels, on every move so the chip and total follow it. */
    fun moveDart(
        number: Int,
        to: Point,
    ) {
        visit.update { state ->
            if (!state.correctable) return@update state
            val scored = state.phase as? VisitPhase.Scored ?: return@update state
            state.copy(
                phase = scored.copy(darts = Correction.move(scored.darts, number, to, scored.toBoard)),
                removed = null,
            )
        }
    }

    fun ringHeld(held: Boolean) {
        dragging.value = held
    }

    /** The sheet's *Back to the app's reading*: the Dart as it was read. */
    fun backToReading(number: Int) {
        visit.update { state ->
            val shown = state.phase as? VisitPhase.Shown ?: return@update state
            val fromSheet = state.keypad?.dart == number
            state.copy(
                phase = shown.withDarts(Correction.backToReading(shown.darts, number)),
                keypad = if (fromSheet) null else state.keypad,
                removed = null,
                focus = if (fromSheet) VisitFocus.Chip(number) else state.focus,
            )
        }
    }

    fun removeDart(number: Int) {
        visit.update { state ->
            val shown = state.phase as? VisitPhase.Shown ?: return@update state
            val dart = shown.darts.firstOrNull { it.number == number } ?: return@update state
            val darts = Correction.remove(shown.darts, number)
            state.copy(
                phase = shown.withDarts(darts),
                keypad = null,
                removed = dart,
                focus = Correction.focusAfterRemoving(darts, number),
            )
        }
    }

    fun undoRemove() {
        visit.update { state ->
            val shown = state.phase as? VisitPhase.Shown ?: return@update state
            val dart = state.removed ?: return@update state
            state.copy(
                phase = shown.withDarts(Correction.restore(shown.darts, dart)),
                removed = null,
                focus = VisitFocus.Chip(dart.number),
            )
        }
    }

    fun removalSettled() = visit.update { it.copy(removed = null) }

    fun focusPlaced() = visit.update { it.copy(focus = null) }

    fun openHowTo() = visit.update { it.copy(howToSheetOpen = true) }

    fun closeHowTo() = visit.update { it.copy(howToSheetOpen = false, focus = VisitFocus.HowTo) }

    /** When [keepNoBoard] applies: `phase-G.md` §5. */
    private suspend fun show(
        photo: String,
        keepNoBoard: Boolean = false,
    ) {
        val sample = saved.get<Boolean>(SAMPLE) == true
        val reading = readOrNull(photo, sample)
        if (reading == null) {
            forget(photo)
            visit.update {
                it.copy(
                    phase = VisitPhase.Empty,
                    notice = VisitNotice.Unreadable,
                    focus = null,
                    sample = false,
                    cameras = null,
                )
            }
            return
        }
        val phase = phaseOf(photos.resolve(photo), reading)
        readDarts = (phase as? VisitPhase.Scored)?.darts.orEmpty()
        val source = saved.get<String>(SOURCE)?.let { name -> PhotoSource.entries.firstOrNull { it.name == name } }
        val origin = originOf(reading, source ?: PhotoSource.Picked, readDarts)
        val scoredBefore = saved.get<Int>(SCORED_BEFORE) ?: preferences.visitsScored.first()
        visit.update {
            it.copy(
                phase = phase,
                readHere = reading.readHere,
                checkEach = FirstRun.checkLine(scoredBefore, readDarts),
                focus = null,
                sample = sample,
                origin = origin,
            )
        }
        if (phase is VisitPhase.NoBoard && keepNoBoard) {
            withContext(io) { photos.keepNoBoard(phase) }
        }
        if (phase is VisitPhase.Scored && !sample) preferences.incrementVisitsScored(photo)
    }

    private fun marked(phase: VisitPhase): Pair<VisitPhase.Shown, List<ShownDart>>? {
        if (visit.value.sample) return null
        val shown = (phase as? VisitPhase.Shown)?.takeIf { it is VisitPhase.Scored || it.darts.isNotEmpty() }
        return shown?.let { it to readDarts.filter { read -> it.darts.none { dart -> dart.read == read.read } } }
    }

    // A model that will not load or run, or a Photo too big for memory, is an unreadable Photo, not a crash.
    private suspend fun readOrNull(
        photo: String,
        sample: Boolean,
    ): PhotoReading? =
        try {
            if (sample) photos.readOnThisPhone(photo) else photos.read(photo)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        } catch (e: OutOfMemoryError) {
            null
        } catch (e: LinkageError) {
            null
        }

    private suspend fun forget(photo: String) {
        saved.remove<String>(PHOTO)
        saved.remove<Boolean>(SAMPLE)
        saved.remove<String>(SOURCE)
        withContext(io) { photos.delete(photo) }
    }

    private fun originOf(
        reading: PhotoReading,
        source: PhotoSource,
        darts: List<ShownDart>,
    ) = VisitOrigin(
        source = source,
        route = reading.located.route,
        calibration = reading.located.calibration,
        read = darts.mapNotNull { it.read },
    )

    private fun sourceOf(
        cameraTarget: String?,
        linked: Boolean,
        sample: Boolean,
    ): PhotoSource =
        when {
            sample -> PhotoSource.Sample
            linked -> PhotoSource.Mounted
            cameraTarget != null -> PhotoSource.Camera
            else -> PhotoSource.Picked
        }

    private fun sweep(
        keep: String?,
        pending: String?,
    ): Job =
        viewModelScope.launch(io) {
            photos.storedPhotos().filter { it != keep }.forEach(photos::delete)
            photos.cameraTargets().filter { it != pending }.forEach(photos::discardCameraTarget)
        }

    companion object {
        internal const val PHOTO = "photo"
        internal const val CAMERA = "camera"

        /** Whether the Photo in [PHOTO] is the Sample Photo, so a restored one is still neither counted nor kept. */
        internal const val SAMPLE = "sample"

        /** A [PhotoSource] by name; a restored Photo without one reads as picked, so it is never sent. */
        internal const val SOURCE = "source"

        /** `visits_scored` when the Photo on screen started reading, which its own count then moves. */
        internal const val SCORED_BEFORE = "scored_before"

        /** How long a tap waits for the link to come up before saying why it did not (ADR-0009, decision 8). */
        internal const val CONNECT_WAIT_MILLIS = app.dartsscorer.link.PlayerCameras.CONNECT_WAIT_MILLIS

        val Factory: ViewModelProvider.Factory =
            viewModelFactory {
                initializer {
                    val app = this[APPLICATION_KEY] as MainApplication
                    VisitViewModel(
                        app.container.preferences,
                        app.container.pairing,
                        app.container.tipJar,
                        app.container.installedAt,
                        app.container.visitLinks.photos,
                        createSavedStateHandle(),
                        app.container.visitLinks.cameras,
                        hub = app.container.visitLinks.hub,
                        scoreboard = app.container.scoreboard,
                        secondScreen = app.container.secondScreens.screen,
                    )
                }
            }
    }
}
