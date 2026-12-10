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
import app.dartsscorer.data.AppPreferences
import app.dartsscorer.link.CameraLink
import app.dartsscorer.link.CaptureError
import app.dartsscorer.link.CaptureFailed
import app.dartsscorer.link.CaptureFailure
import app.dartsscorer.link.PlayerLinkState
import app.dartsscorer.scoring.Point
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
import kotlinx.coroutines.flow.collectLatest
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
import kotlinx.coroutines.withTimeoutOrNull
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

/** The Mounted camera on the Visit screen, or on a Remote its Hub; absent while neither is paired. */
data class MountedCameraUi(
    val link: PlayerLinkState = PlayerLinkState.LOOKING,
    val capturing: Boolean = false,
    val failure: CameraFailure? = null,
    /** Set on a Remote: the link is to its Hub, and these are the Hub's cameras. */
    val hub: HubView? = null,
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
)

class VisitViewModel(
    private val preferences: AppPreferences,
    private val pairing: PairingStore,
    tipJar: TipJar,
    installedAt: Instant,
    private val photos: VisitPhotos,
    private val saved: SavedStateHandle,
    private val link: CameraLink,
    private val io: CoroutineDispatcher = Dispatchers.IO,
    private val linkPin: Flow<String?> = pairing.cameraPins.map { it.firstOrNull() },
    hub: Flow<HubView?> = flowOf(null),
    private val scoreboard: ScoreboardFeed = ScoreboardFeed(),
    secondScreen: Flow<SecondScreen?> = flowOf(null),
) : ViewModel() {
    private val visit =
        MutableStateFlow(VisitUiState(phase = if (saved.contains(PHOTO)) VisitPhase.Reading else VisitPhase.Empty))

    private val capture = MutableStateFlow(Capture())

    private val dragging = MutableStateFlow(false)

    private val camera =
        combine(linkPin, link.state, capture, hub) { pin, link, capture, hub ->
            if (pin == null) {
                null
            } else {
                MountedCameraUi(
                    link,
                    capture.capturing,
                    capture.failure.takeIf { capture.readFrom in setOf(null, link) },
                    hub,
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
                if (phase is VisitPhase.Shown && !visit.value.sample) {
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

    /** The link is held only while the Visit screen is in front: nothing runs in the background. */
    fun startLink() {
        if (linking?.isActive == true) return
        linking =
            viewModelScope.launch {
                linkPin
                    .distinctUntilChanged()
                    .collectLatest { pin -> if (pin != null) link.run(pin) }
            }
    }

    fun stopLink() {
        linking?.cancel()
        linking = null
    }

    fun takeWithMountedCamera() {
        if (capture.value.capturing) return
        capture.value = Capture(capturing = true)
        viewModelScope.launch {
            var readFrom: PlayerLinkState? = null
            val failure =
                try {
                    val connected = withTimeoutOrNull(CONNECT_WAIT_MILLIS) { link.state.first { it.settled() } }
                    if (connected != PlayerLinkState.CONNECTED) throw CaptureFailed(CaptureFailure.NOT_CONNECTED)
                    val received = link.capture()
                    val target = photos.receive(received.jpeg)
                    arrive(target, cameraTarget = target, linked = true)
                    null
                } catch (e: CaptureFailed) {
                    val seen = link.state.value
                    failureOf(e, seen).also { if (it in FROM_LINK) readFrom = seen }
                } catch (e: IOException) {
                    CameraFailure.NotSaved
                }
            capture.value = Capture(failure = failure, readFrom = readFrom)
        }
    }

    private fun PlayerLinkState.settled() = this != PlayerLinkState.LOOKING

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
        linked: Boolean = false,
        sample: Boolean = false,
    ) {
        arriving?.cancel()
        if (!linked) capture.update { it.copy(failure = null) }
        val before = visit.value.phase.takeUnless { it == VisitPhase.Reading } ?: VisitPhase.Empty
        val ended = marked(before)
        val wasSample = visit.value.sample
        visit.update {
            it.copy(
                phase = VisitPhase.Reading,
                readHere = false,
                checkEach = false,
                howToSheetOpen = false,
                sample = sample,
                notice = null,
                keypad = null,
                removed = null,
                focus = if (linked) VisitFocus.Reading else null,
            )
        }
        arriving =
            viewModelScope.launch {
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
                        it.copy(phase = before, sample = wasSample, notice = VisitNotice.Unreadable, focus = null)
                    }
                    return@launch
                }
                val previous = saved.get<String>(PHOTO)
                saved[PHOTO] = photo
                saved[SAMPLE] = sample
                previous?.let { old ->
                    withContext(io) {
                        ended?.let { (shown, removed) -> photos.keep(shown, removed) }
                        photos.delete(old)
                    }
                }
                show(photo, keepNoBoard = linked)
            }
    }

    /** Called on every stop of the screen, which each close or kill passes through, so the last Visit is kept too. */
    fun keepShown() {
        val (shown, removed) = marked(visit.value.phase) ?: return
        viewModelScope.launch(io) { photos.keep(shown, removed) }
    }

    fun openDart(number: Int) {
        visit.update { state ->
            val shown = state.phase as? VisitPhase.Shown ?: return@update state
            val dart = shown.darts.firstOrNull { it.number == number } ?: return@update state
            state.copy(keypad = Correction.open(dart, (shown as? VisitPhase.Scored)?.toBoard))
        }
    }

    /** *Add a Dart*, and on no Board found *Enter the Score yourself* (D6): the keypad with nothing picked. */
    fun addDart() {
        visit.update { state ->
            val phase = state.phase
            val open = phase is VisitPhase.NoBoard || (phase is VisitPhase.Shown && Correction.canAdd(phase.darts))
            if (open) state.copy(keypad = Keypad(dart = null)) else state
        }
    }

    /** A tap on an empty spot of the Photo, in its pixels: a new Dart with the bed under the finger. */
    fun addDartAt(photo: Point) {
        visit.update { state ->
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
                it.copy(phase = VisitPhase.Empty, notice = VisitNotice.Unreadable, focus = null, sample = false)
            }
            return
        }
        val phase = phaseOf(photos.resolve(photo), reading)
        readDarts = (phase as? VisitPhase.Scored)?.darts.orEmpty()
        val scoredBefore = saved.get<Int>(SCORED_BEFORE) ?: preferences.visitsScored.first()
        visit.update {
            it.copy(
                phase = phase,
                readHere = reading.readHere,
                checkEach = FirstRun.checkLine(scoredBefore, readDarts),
                focus = null,
                sample = sample,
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
        withContext(io) { photos.delete(photo) }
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

        /** `visits_scored` when the Photo on screen started reading, which its own count then moves. */
        internal const val SCORED_BEFORE = "scored_before"

        /** How long a tap waits for the link to come up before saying why it did not (ADR-0009, decision 8). */
        internal const val CONNECT_WAIT_MILLIS = 5_000L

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
                        app.container.visitLinks.link,
                        linkPin = app.container.visitLinks.pin,
                        hub = app.container.visitLinks.hub,
                        scoreboard = app.container.scoreboard,
                        secondScreen = app.container.secondScreens.screen,
                    )
                }
            }
    }
}
