package app.dartsscorer.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.dartsscorer.MainApplication
import app.dartsscorer.camera.PairingStore
import app.dartsscorer.camera.PhoneRole
import app.dartsscorer.data.AppPreferences
import app.dartsscorer.data.ThemeMode
import app.dartsscorer.theme.applyThemeMode
import app.dartsscorer.ui.scoreboard.SecondScreen
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class SettingsUiState(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val materialYou: Boolean = false,
    val cameraRole: Boolean = false,
    val cameraPaired: Boolean = false,
    val role: PhoneRole = PhoneRole.PLAYER,
    val scoreboard: Boolean = false,
    /** The name Android gives the connected Second screen, or null with none. */
    val secondScreen: String? = null,
)

class SettingsViewModel(
    private val preferences: AppPreferences,
    pairing: PairingStore,
    secondScreen: Flow<SecondScreen?> = flowOf(null),
) : ViewModel() {
    val state: StateFlow<SettingsUiState> =
        combine(
            preferences.themeMode,
            preferences.materialYou,
            pairing.role,
            pairing.cameraPins,
        ) { theme, materialYou, role, cameras ->
            SettingsUiState(theme, materialYou, role == PhoneRole.MOUNTED_CAMERA, cameras.isNotEmpty(), role)
        }.combine(combine(preferences.scoreboard, secondScreen, ::Pair)) { state, (on, screen) ->
            state.copy(scoreboard = on, secondScreen = screen?.name)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SettingsUiState())

    /**
     * **Both halves, and in this order.**
     *
     * [applyThemeMode] moves the *window* — the background painted before Compose composes, and the
     * system-bar scrim — which Compose cannot reach. Writing the preference alone repaints the app
     * and leaves the window following the phone. Applying it alone repaints the window and forgets
     * the choice on the next cold start. See `theme/NightMode.kt`.
     */
    fun setThemeMode(mode: ThemeMode) {
        applyThemeMode(mode)
        viewModelScope.launch { preferences.setThemeMode(mode) }
    }

    fun setScoreboard(on: Boolean) {
        viewModelScope.launch { preferences.setScoreboard(on) }
    }

    fun setMaterialYou(enabled: Boolean) {
        viewModelScope.launch { preferences.setMaterialYou(enabled) }
    }

    /**
     * Every setting back to how the app came, then the two halves the store does not hold: the
     * theme's window half, as in [setThemeMode], and the language, which the platform keeps
     * ([setAppLanguage]). Language last, because it recreates the Activity.
     */
    fun restoreDefaults() {
        viewModelScope.launch {
            preferences.restoreDefaults()
            applyThemeMode(preferences.themeModeNow())
            setAppLanguage(null)
        }
    }

    companion object {
        val Factory: ViewModelProvider.Factory =
            viewModelFactory {
                initializer {
                    val app = this[APPLICATION_KEY] as MainApplication
                    SettingsViewModel(app.preferences, app.container.pairing, app.container.secondScreens.screen)
                }
            }
    }
}
