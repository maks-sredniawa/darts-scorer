package app.dartsscorer.ui.camera

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.dartsscorer.MainApplication
import app.dartsscorer.camera.PairingStore
import app.dartsscorer.camera.PhoneRole
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class MountedCameraUiState(
    val cameraPaired: Boolean = false,
    /** On a Remote, cameras are added on its Hub (`phase-H.md` §5, *Choosing the role*). */
    val onRemote: Boolean = false,
)

/**
 * Settings' *Mounted camera*: whether this phone has a camera paired (ADR-0009, decision 9), and the
 * `CAMERA` ask, recorded for the handheld ask to read.
 */
class MountedCameraViewModel(
    private val pairing: PairingStore,
) : ViewModel() {
    val state: StateFlow<MountedCameraUiState> =
        combine(pairing.cameraPins, pairing.role) { pins, role ->
            MountedCameraUiState(cameraPaired = pins.isNotEmpty(), onRemote = role == PhoneRole.REMOTE)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), MountedCameraUiState())

    fun cameraPermissionAnswered() {
        viewModelScope.launch { pairing.markCameraAsked() }
    }

    companion object {
        val Factory: ViewModelProvider.Factory =
            viewModelFactory {
                initializer {
                    val app = this[APPLICATION_KEY] as MainApplication
                    MountedCameraViewModel(app.container.pairing)
                }
            }
    }
}
