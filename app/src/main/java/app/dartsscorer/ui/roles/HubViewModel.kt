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
import app.dartsscorer.camera.PairingKind
import app.dartsscorer.camera.PairingPayload
import app.dartsscorer.camera.PairingStore
import app.dartsscorer.camera.PhoneRole
import app.dartsscorer.data.AppPreferences
import app.dartsscorer.link.HubServer
import app.dartsscorer.link.LINK_TAG
import app.dartsscorer.link.LastVisit
import app.dartsscorer.link.LinkIdentity
import app.dartsscorer.link.PlayerLink
import app.dartsscorer.link.PlayerLinkState
import app.dartsscorer.link.freshToken
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.random.Random

/** One paired camera on the Hub's screen, numbered by pairing order; checkpoint D adds the main camera's radio. */
data class HubCameraRow(
    val number: Int,
    val link: PlayerLinkState,
)

data class HubUiState(
    /** Null until the pairing store has been read, so neither block shows before it is known. */
    val remotePaired: Boolean? = null,
    val remoteConnected: Boolean = false,
    /** The QR's payload for a Remote, while none is paired and this screen is in front. */
    val code: String? = null,
    val cameras: List<HubCameraRow> = emptyList(),
    val canAddCamera: Boolean = true,
    val lastVisit: LastVisit? = null,
    val dimmed: Boolean = false,
    val slot: DimSlot = DimSlot.Start,
    val materialYou: Boolean = false,
    /** How often [remotePaired] has flipped while this screen was open: each flip is announced and moves focus. */
    val pairingSwaps: Int = 0,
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
 * and holds its camera's link only while in front, shows a Remote's pairing code until one is paired,
 * and dims 30 s after the last touch, except while that code or a dialog is open.
 */
class HubViewModel(
    private val pairing: PairingStore,
    preferences: AppPreferences,
    private val cameraLink: PlayerLink,
    private val work: PhoneHubWork,
    private val server: HubServer,
    private val identity: suspend () -> LinkIdentity,
    private val clock: () -> Long = SystemClock::elapsedRealtime,
    private val random: Random = Random.Default,
) : ViewModel() {
    private val local = MutableStateFlow(HubLocal())
    private var timer = DimTimer.alwaysArmed(clock())
    private var dialogOpen = false
    private var dimming: Job? = null
    private var serving: Job? = null

    private val cameras =
        combine(pairing.cameraPins, cameraLink.state) { pins, link ->
            pins.toList().mapIndexed { index, _ -> HubCameraRow(index + 1, link) }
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
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HubUiState())

    init {
        viewModelScope.launch { pairing.setRole(PhoneRole.HUB) }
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

    /** Serves only while the screen is in front: nothing runs in the background (ADR-0010, decision 10). */
    fun start() {
        if (serving?.isActive == true) return
        serving =
            viewModelScope.launch {
                coroutineScope {
                    launch { server.serve() }
                    launch {
                        pairing.cameraPins
                            .map { it.firstOrNull() }
                            .distinctUntilChanged()
                            .collectLatest { pin -> if (pin != null) cameraLink.run(pin) }
                    }
                    launch {
                        pairing.cameraPins.collect {
                            work.camerasPaired = it.size
                            work.camera = it.firstOrNull()
                            server.statusChanged()
                        }
                    }
                    launch { cameraLink.state.collect { server.statusChanged() } }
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

    /** One camera until checkpoint D, so unpairing one unpairs it. */
    @Suppress("UNUSED_PARAMETER")
    fun unpairCamera(number: Int) {
        viewModelScope.launch {
            pairing.unpairCameras()
            Log.i(LINK_TAG, "Unpaired the Mounted camera")
        }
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
        /** ADR-0010, decision 1. Pairing more than one is checkpoint D's. */
        const val MAX_CAMERAS = 1

        val Factory: ViewModelProvider.Factory =
            viewModelFactory {
                initializer {
                    val container = (this[APPLICATION_KEY] as MainApplication).container
                    val work = container.hubWork()
                    HubViewModel(
                        container.pairing,
                        container.preferences,
                        container.playerLink,
                        work,
                        container.hubServer(work),
                        container::linkIdentity,
                    )
                }
            }
    }
}
