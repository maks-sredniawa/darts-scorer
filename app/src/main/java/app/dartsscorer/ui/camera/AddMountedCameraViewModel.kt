package app.dartsscorer.ui.camera

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.dartsscorer.MainApplication
import app.dartsscorer.camera.MAX_CAMERAS
import app.dartsscorer.camera.PairingPayload
import app.dartsscorer.camera.PairingStore
import app.dartsscorer.camera.PhoneRole
import app.dartsscorer.link.CameraLinks
import app.dartsscorer.link.CaptureFailed
import app.dartsscorer.link.CaptureFailure
import app.dartsscorer.link.LINK_TAG
import app.dartsscorer.link.LinkIdentity
import app.dartsscorer.link.PlayerLink
import app.dartsscorer.link.PlayerLinkState
import app.dartsscorer.link.ReceivedPhoto
import app.dartsscorer.link.freshToken
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** One paired camera's row: its number by pairing order, its link and whether it is the main one. */
data class PairedCameraUi(
    val camera: String,
    val number: Int,
    val link: PlayerLinkState,
    val main: Boolean,
)

data class AddMountedCameraUiState(
    /** The QR's payload, one line; null while this phone's key is being made or no camera is being added. */
    val code: String? = null,
    val cameras: List<PairedCameraUi> = emptyList(),
    /** The pairing link's state, which says *Update Darts Scorer on both phones* for an old camera. */
    val link: PlayerLinkState = PlayerLinkState.LOOKING,
    /** The number of the camera paired while this screen was open, said until the next one. */
    val justPaired: Int? = null,
    /** *Add a mounted camera* tapped with a camera already paired: the code is on screen. */
    val adding: Boolean = false,
    /** On a Remote nothing pairs here: cameras are added on its Hub (`phase-H.md` §5). */
    val onRemote: Boolean = false,
) {
    val paired: Boolean get() = cameras.isNotEmpty()
    val full: Boolean get() = cameras.size >= MAX_CAMERAS
}

/**
 * *Add a mounted camera* on a Hub or Player's phone (`phase-G.md` §4, `phase-H.md` §7): the QR and
 * its text while no camera is paired or another is being added, and the paired cameras with *Main
 * camera* and *Unpair*. The token lives here, in memory only: it survives the share sheet and a trip
 * to another app, but not process death (ADR-0009, decision 4).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class AddMountedCameraViewModel(
    private val pairing: PairingStore,
    private val pairLink: PlayerLink,
    private val links: CameraLinks,
    private val identity: suspend () -> LinkIdentity,
) : ViewModel() {
    private var token: String? = null
    private val code = MutableStateFlow<String?>(null)
    private val justPaired = MutableStateFlow<Int?>(null)
    private val adding = MutableStateFlow(false)
    private var running: Job? = null

    private val rows =
        pairing.cameras.flatMapLatest { cameras ->
            links.states(cameras.order).map { states ->
                cameras.order.mapIndexed { i, camera ->
                    PairedCameraUi(camera, i + 1, states[i], camera == cameras.mainCamera)
                }
            }
        }

    val state: StateFlow<AddMountedCameraUiState> =
        combine(code, rows, pairLink.state, justPaired, adding) { code, rows, link, justPaired, adding ->
            AddMountedCameraUiState(code.takeIf { rows.isEmpty() || adding }, rows, link, justPaired, adding)
        }.combine(pairing.role) { state, role -> state.copy(onRemote = role == PhoneRole.REMOTE) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AddMountedCameraUiState())

    /** Pairs or holds the links only while the screen is in front: nothing runs in the background. */
    fun start() {
        if (running?.isActive == true) return
        running =
            viewModelScope.launch {
                if (pairing.role.first() == PhoneRole.REMOTE) return@launch
                launch {
                    pairing.cameras
                        .map { it.order }
                        .distinctUntilChanged()
                        .collectLatest { links.run(it) }
                }
                combine(pairing.cameras, adding) { cameras, adding ->
                    (cameras.order.isEmpty() || adding) &&
                        !cameras.full
                }.distinctUntilChanged()
                    .collectLatest { pairs -> if (pairs) pairOnce() }
            }
    }

    fun stop() {
        running?.cancel()
        running = null
    }

    private suspend fun pairOnce() {
        val me = identity()
        val current = token ?: freshToken().also { token = it }
        code.value = PairingPayload(PairingPayload.VERSION, me.fingerprint, current).encode()
        val camera = pairLink.pair(current, pairing.cameraPins.first())
        token = null
        code.value = null
        if (pairing.pinCamera(camera)) justPaired.value = pairing.cameras.first().numberOf(camera)
        adding.value = false
    }

    /** *Add a mounted camera* below the rows: the code comes back, with a new token. */
    fun addCamera() {
        justPaired.value = null
        adding.value = true
    }

    fun cancelAdding() {
        adding.value = false
    }

    fun setMain(camera: String) {
        viewModelScope.launch { pairing.setMainCamera(camera) }
    }

    /** Also *Pair again*: that camera's pin goes, and with no camera left the QR comes back with a new token. */
    fun unpair(camera: String) {
        justPaired.value = null
        viewModelScope.launch {
            pairing.unpairCamera(camera)
            Log.i(LINK_TAG, "Unpaired the Mounted camera $camera")
        }
    }

    /** The debug build's capture button: the main camera's link. */
    suspend fun capture(): ReceivedPhoto {
        val main = pairing.cameras.first().mainCamera ?: throw CaptureFailed(CaptureFailure.NOT_CONNECTED)
        return links.of(main).capture()
    }

    companion object {
        val Factory: ViewModelProvider.Factory =
            viewModelFactory {
                initializer {
                    val container = (this[APPLICATION_KEY] as MainApplication).container
                    AddMountedCameraViewModel(
                        container.pairing,
                        container.playerLink,
                        container.cameraLinks,
                        container::linkIdentity,
                    )
                }
            }
    }
}
