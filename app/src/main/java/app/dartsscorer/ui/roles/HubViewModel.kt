package app.dartsscorer.ui.roles

import android.os.SystemClock
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.dartsscorer.MainApplication
import app.dartsscorer.camera.DimSlot
import app.dartsscorer.camera.DimTimer
import app.dartsscorer.camera.MAX_CAMERAS
import app.dartsscorer.camera.PairingKind
import app.dartsscorer.camera.PairingPayload
import app.dartsscorer.camera.PairingStore
import app.dartsscorer.camera.PhoneRole
import app.dartsscorer.data.AppPreferences
import app.dartsscorer.link.CameraLinks
import app.dartsscorer.link.HubServer
import app.dartsscorer.link.LINK_TAG
import app.dartsscorer.link.LastVisit
import app.dartsscorer.link.LinkIdentity
import app.dartsscorer.link.PlayerLinkState
import app.dartsscorer.link.freshToken
import app.dartsscorer.ui.camera.PairedCameraUi
import app.dartsscorer.ui.scoreboard.ScoreboardFeed
import app.dartsscorer.ui.scoreboard.ScoreboardUi
import app.dartsscorer.ui.scoreboard.SecondScreen
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.random.Random

data class HubUiState(
    /** Null until the pairing store has been read, so neither block shows before it is known. */
    val remotePaired: Boolean? = null,
    val remoteConnected: Boolean = false,
    /** The QR's payload for a Remote, while none is paired and this screen is in front. */
    val code: String? = null,
    val cameras: List<PairedCameraUi> = emptyList(),
    val canAddCamera: Boolean = true,
    val lastVisit: LastVisit? = null,
    val dimmed: Boolean = false,
    val slot: DimSlot = DimSlot.Start,
    val materialYou: Boolean = false,
    /** How often [remotePaired] has flipped while this screen was open: each flip is announced and moves focus. */
    val pairingSwaps: Int = 0,
    val scoreboard: ScoreboardUi = ScoreboardUi(),
)

private data class HubLocal(
    val remotePaired: Boolean? = null,
    val code: String? = null,
    val dimmed: Boolean = false,
    val slot: DimSlot = DimSlot.Start,
    val pairingSwaps: Int = 0,
)

/**
 * The Hub's screen (`phase-H.md` §5, *The hub's screen*; ADR-0010, decision 10): it serves its Remote
 * and holds its cameras' links only while in front, shows a Remote's pairing code until one is paired,
 * and dims 30 s after the last touch, except while that code or a dialog is open.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class HubViewModel(
    private val pairing: PairingStore,
    private val preferences: AppPreferences,
    private val links: CameraLinks,
    private val work: PhoneHubWork,
    private val server: HubServer,
    private val identity: suspend () -> LinkIdentity,
    scoreboard: ScoreboardFeed = ScoreboardFeed(),
    secondScreen: Flow<SecondScreen?> = flowOf(null),
    private val clock: () -> Long = SystemClock::elapsedRealtime,
    private val random: Random = Random.Default,
) : ViewModel() {
    private val local = MutableStateFlow(HubLocal())
    private var timer = DimTimer.alwaysArmed(clock())
    private var dialogOpen = false
    private var dimming: Job? = null
    private var serving: Job? = null

    private val cameras =
        pairing.cameras.flatMapLatest { paired ->
            links.states(paired.order).map { states ->
                paired.order.mapIndexed { i, camera ->
                    PairedCameraUi(camera, i + 1, states[i], camera == paired.mainCamera)
                }
            }
        }

    val state: StateFlow<HubUiState> =
        combine(local, preferences.materialYou, server.remoteConnected, cameras, server.lastVisit) {
            local,
            materialYou,
            connected,
            cameras,
            lastVisit,
            ->
            HubUiState(
                remotePaired = local.remotePaired,
                remoteConnected = connected,
                code = local.code,
                cameras = cameras,
                canAddCamera = cameras.size < MAX_CAMERAS,
                lastVisit = lastVisit,
                dimmed = local.dimmed,
                slot = local.slot,
                materialYou = materialYou,
                pairingSwaps = local.pairingSwaps,
            )
        }.combine(combine(preferences.scoreboard, secondScreen) { on, screen -> ScoreboardUi(on, screen != null) }) {
            hub,
            board,
            ->
            hub.copy(scoreboard = board)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HubUiState())

    init {
        viewModelScope.launch { pairing.setRole(PhoneRole.HUB) }
        scoreboard.followHub(viewModelScope, server.busy, server.lastVisit)
        viewModelScope.launch {
            pairing.remotePins.map { it.isNotEmpty() }.distinctUntilChanged().collect { paired ->
                local.update {
                    val flipped = it.remotePaired != null && it.remotePaired != paired
                    it.copy(remotePaired = paired, pairingSwaps = it.pairingSwaps + if (flipped) 1 else 0)
                }
                pause()
            }
        }
        scheduleDim()
    }

    fun start() {
        if (serving?.isActive == true) return
        serving =
            viewModelScope.launch {
                coroutineScope {
                    launch { server.serve() }
                    launch { work.cameras.run() }
                    launch {
                        cameras.collect { rows ->
                            work.camerasPaired = rows.size
                            work.camerasConnected = rows.count { it.link == PlayerLinkState.CONNECTED }
                            server.statusChanged()
                        }
                    }
                    launch { pairing.remotePins.collectLatest { pins -> offerCode(pins.isEmpty()) } }
                }
            }
    }

    fun stop() {
        serving?.cancel()
        serving = null
        server.forgetToken()
        local.update { it.copy(code = null) }
    }

    /** A fresh token each time the code appears, used once and forgotten with the screen (ADR-0010, decision 5). */
    private suspend fun offerCode(unpaired: Boolean) {
        if (!unpaired) {
            local.update { it.copy(code = null) }
            return
        }
        val token = freshToken()
        server.expectRemote(token)
        val code = PairingPayload(PairingPayload.VERSION, identity().fingerprint, token, PairingKind.REMOTE).encode()
        local.update { it.copy(code = code) }
    }

    fun unpairRemote() {
        viewModelScope.launch {
            pairing.unpairRemotes()
            server.dropRemotes()
            Log.i(LINK_TAG, "Unpaired the remote")
        }
    }

    fun unpairCamera(camera: String) {
        viewModelScope.launch {
            pairing.unpairCamera(camera)
            Log.i(LINK_TAG, "Unpaired the Mounted camera ${camera.take(8)}")
        }
    }

    /** *Main camera* (ADR-0010, decision 4): leaves the numbers alone. */
    fun setMainCamera(camera: String) {
        viewModelScope.launch { pairing.setMainCamera(camera) }
    }

    /** The chip's *Show the Scoreboard*: the switch on, as Settings' (`phase-T.md` D9). */
    fun showScoreboard() {
        viewModelScope.launch { preferences.setScoreboard(true) }
    }

    /** Suspends until the role is written, so the screen leaving cannot cancel it. Pins stay, as the camera's do. */
    suspend fun stopBeingHub() = pairing.setRole(PhoneRole.PLAYER)

    fun dialog(open: Boolean) {
        dialogOpen = open
        pause()
    }

    fun touched() {
        if (local.value.dimmed) return
        timer = timer.touched(clock())
        scheduleDim()
    }

    fun wake() {
        local.update { it.copy(dimmed = false) }
        timer = timer.touched(clock())
        scheduleDim()
    }

    private fun pause() {
        timer = timer.input(dialogOpen || local.value.remotePaired == false, clock())
        scheduleDim()
    }

    private fun scheduleDim() {
        dimming?.cancel()
        val at = timer.dimsAt() ?: return
        dimming =
            viewModelScope.launch {
                delay((at - clock()).coerceAtLeast(0))
                local.update { it.copy(dimmed = true) }
                while (true) {
                    delay(DimTimer.MOVE_MILLIS)
                    local.update { it.copy(slot = it.slot.next(random)) }
                }
            }
    }

    companion object {
        val Factory: ViewModelProvider.Factory =
            viewModelFactory {
                initializer {
                    val container = (this[APPLICATION_KEY] as MainApplication).container
                    val work = container.hubWork()
                    HubViewModel(
                        container.pairing,
                        container.preferences,
                        container.cameraLinks,
                        work,
                        container.hubServer(work),
                        container::linkIdentity,
                        container.scoreboard,
                        container.secondScreens.screen,
                    )
                }
            }
    }
}
