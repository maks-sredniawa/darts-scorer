package app.dartsscorer.ui.roles

import android.util.Log
import androidx.camera.core.Preview
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.dartsscorer.MainApplication
import app.dartsscorer.camera.PairingCode
import app.dartsscorer.camera.PairingKind
import app.dartsscorer.camera.PairingPayload
import app.dartsscorer.camera.PairingStore
import app.dartsscorer.camera.PhoneRole
import app.dartsscorer.camera.Rig
import app.dartsscorer.link.LINK_TAG
import app.dartsscorer.link.LinkVersion
import app.dartsscorer.link.PlayerLinkState
import app.dartsscorer.link.RemoteLink
import app.dartsscorer.link.RemotePairing
import app.dartsscorer.ui.visit.HubView
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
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
import kotlinx.coroutines.withTimeoutOrNull

/** What the Remote's pairing screen needs of [RemoteLink], so its rules are tested without a Hub. */
interface HubLink {
    val state: StateFlow<PlayerLinkState>
    val hub: Flow<HubView>

    suspend fun pair(payload: PairingPayload): RemotePairing

    suspend fun run(pin: String)

    /** After an *Outdated* answer: whether this phone, not the Hub, is the one to update. */
    fun updateHere(): Boolean
}

/** How the last *Pair* or scan went, said until the next one. */
enum class PairAttempt {
    Pairing,
    NotACode,
    CameraCode,
    Refused,
    NotFound,
    UpdateHub,
    UpdateRemote,
}

data class RemotePairingUiState(
    /** Null until the pairing store has been read, so neither block shows before it is known. */
    val paired: Boolean? = null,
    val link: PlayerLinkState = PlayerLinkState.LOOKING,
    val hub: HubView = HubView(),
    val attempt: PairAttempt? = null,
    val scanning: Boolean = false,
    val cameraFailed: Boolean = false,
    /** How often [paired] has flipped while this screen was open: each flip moves focus to the new block. */
    val pairingSwaps: Int = 0,
)

private data class RemoteLocal(
    val paired: Boolean? = null,
    val attempt: PairAttempt? = null,
    val scanning: Boolean = false,
    val cameraFailed: Boolean = false,
    val pairingSwaps: Int = 0,
)

/**
 * The Remote's side of pairing (`phase-H.md` §5, *Pairing a remote to a hub*; ADR-0010, decision 5):
 * the Hub's code scanned with the camera role's scanner or pasted, proven to the Hub, then pinned. A
 * phone becomes a Remote once paired, and stops being one only by *Unpair*.
 */
class RemotePairingViewModel(
    private val pairing: PairingStore,
    private val link: HubLink,
    private val rig: Rig,
    private val log: (String) -> Unit = { Log.i(LINK_TAG, it) },
) : ViewModel() {
    private val local = MutableStateFlow(RemoteLocal())
    private var running: Job? = null
    private var binding: Job? = null

    val state: StateFlow<RemotePairingUiState> =
        combine(local, link.state, link.hub) { local, state, hub ->
            RemotePairingUiState(
                paired = local.paired,
                link = state,
                hub = hub,
                attempt = local.attempt,
                scanning = local.scanning,
                cameraFailed = local.cameraFailed,
                pairingSwaps = local.pairingSwaps,
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), RemotePairingUiState())

    init {
        viewModelScope.launch {
            pairing.hubPin.map { it != null }.distinctUntilChanged().collect { paired ->
                local.update {
                    val flipped = it.paired != null && it.paired != paired
                    it.copy(paired = paired, pairingSwaps = it.pairingSwaps + if (flipped) 1 else 0)
                }
            }
        }
    }

    /** Holds the link to a paired Hub only while the screen is in front, for the chip. */
    fun start() {
        if (running?.isActive == true) return
        running =
            viewModelScope.launch {
                pairing.hubPin.distinctUntilChanged().collectLatest { pin -> if (pin != null) link.run(pin) }
            }
    }

    fun stop() {
        running?.cancel()
        running = null
    }

    fun codeChanged() {
        local.update { if (it.attempt == PairAttempt.Pairing) it else it.copy(attempt = null) }
    }

    /** The paste field's *Pair*: true when [text] is a Hub's code, which is then tried. */
    fun pairWithCode(text: String): Boolean = submit(text, scanned = false)

    /**
     * A frame's QR, on the camera's frame thread. Any QR that is not a pairing code is ignored, since
     * the camera sees whatever it is pointed at; a camera's code is said, since it is a likely mix-up.
     */
    fun scanned(text: String) {
        submit(text, scanned = true)
    }

    private fun submit(
        text: String,
        scanned: Boolean,
    ): Boolean {
        val payload =
            when (val code = PairingPayload.read(text, PairingKind.REMOTE)) {
                PairingCode.Invalid -> {
                    if (!scanned) say(PairAttempt.NotACode)
                    return false
                }
                is PairingCode.OtherKind -> {
                    say(PairAttempt.CameraCode)
                    return false
                }
                is PairingCode.Valid -> code.payload
            }
        var starts = false
        local.update {
            starts = it.attempt != PairAttempt.Pairing
            if (starts) it.copy(attempt = PairAttempt.Pairing, scanning = false) else it
        }
        if (!starts) return true
        rig.onQrText = null
        viewModelScope.launch {
            val outcome = withTimeoutOrNull(PAIRING_MILLIS) { link.pair(payload) } ?: RemotePairing.UNREACHABLE
            val attempt =
                when (outcome) {
                    RemotePairing.PAIRED -> {
                        pairing.pinHub(payload.fingerprint)
                        pairing.setRole(PhoneRole.REMOTE)
                        log("Paired with the hub ${payload.fingerprint}")
                        null
                    }
                    RemotePairing.REFUSED -> PairAttempt.Refused
                    RemotePairing.OUTDATED -> if (link.updateHere()) PairAttempt.UpdateRemote else PairAttempt.UpdateHub
                    RemotePairing.UNREACHABLE -> PairAttempt.NotFound
                }
            local.update { it.copy(attempt = attempt) }
        }
        return true
    }

    private fun say(attempt: PairAttempt) {
        local.update { if (it.attempt == PairAttempt.Pairing) it else it.copy(attempt = attempt) }
    }

    fun unpair() {
        viewModelScope.launch {
            pairing.unpairHub()
            pairing.setRole(PhoneRole.PLAYER)
            local.update { it.copy(attempt = null) }
            log("Unpaired the hub")
        }
    }

    fun startScanning() {
        local.update { it.copy(scanning = true, cameraFailed = false, attempt = it.attempt.takeIfPairing()) }
    }

    fun stopScanning() {
        local.update { it.copy(scanning = false) }
    }

    private fun PairAttempt?.takeIfPairing(): PairAttempt? = takeIf { it == PairAttempt.Pairing }

    fun bind(
        owner: LifecycleOwner,
        displayRotation: Int,
    ) {
        binding?.cancel()
        rig.onQrText = ::scanned
        binding =
            viewModelScope.launch {
                try {
                    rig.bind(owner, displayRotation)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(LINK_TAG, "The camera could not be bound for scanning", e)
                    local.update { it.copy(cameraFailed = true) }
                }
            }
    }

    fun unbind() {
        binding?.cancel()
        rig.onQrText = null
        rig.unbind()
    }

    fun showPreviewOn(surface: Preview.SurfaceProvider?) = rig.showPreviewOn(surface)

    override fun onCleared() {
        rig.close()
    }

    companion object {
        const val PAIRING_MILLIS = 60_000L

        val Factory: ViewModelProvider.Factory =
            viewModelFactory {
                initializer {
                    val container = (this[APPLICATION_KEY] as MainApplication).container
                    RemotePairingViewModel(container.pairing, container.remoteLink.asHubLink(), container.cameraRig())
                }
            }
    }
}

private fun RemoteLink.asHubLink(): HubLink {
    val remote = this
    return object : HubLink {
        override val state: StateFlow<PlayerLinkState> = remote.state
        override val hub: Flow<HubView> =
            combine(remote.status, remote.version) { status, version ->
                HubView(status?.camerasPaired, status?.camerasConnected ?: 0, version == LinkVersion.UpdateThis)
            }

        override suspend fun pair(payload: PairingPayload): RemotePairing = remote.pair(payload)

        override suspend fun run(pin: String) = remote.run(pin)

        override fun updateHere(): Boolean = remote.version.value == LinkVersion.UpdateThis
    }
}
