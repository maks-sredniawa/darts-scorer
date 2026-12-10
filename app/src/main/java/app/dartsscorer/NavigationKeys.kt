package app.dartsscorer

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.DateRange
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

/**
 * Every route in the app, as a key.
 *
 * **Decide the navigation structure before the first screen.** Routes that exist from the start —
 * even where the screen behind them is still a stub — are what stop navigation from being reverse
 * engineered out of whatever the screens happened to need.
 *
 * Kotlin note: `data object` is a singleton with a sensible `toString`/`equals` — the right shape
 * for a route with no arguments. A route that carries arguments is a `data class` instead, and
 * `@Serializable` is what lets Nav3 save the whole back stack across process death.
 */
@Serializable data object Visit : NavKey

@Serializable data object Settings : NavKey

/** A Remote's History tab and one of its Visits (`phase-H.md` §5); the tab shows on a Remote only. */
@Serializable data object History : NavKey

@Serializable
data class HistoryVisitDetail(
    val visitId: String,
) : NavKey

/**
 * Help and feedback, and the licences — pushed from Settings' *About* section, and the licences
 * also from Help's *Credits* row, rather than being roots of their own. Somewhere you go once, from
 * the place you already go to look things up.
 */
@Serializable data object Support : NavKey

@Serializable data object Licences : NavKey

/** Settings' *Mounted camera*, its Player's-phone side, and the camera screen (ADR-0009, decision 9). */
@Serializable data object MountedCamera : NavKey

@Serializable data object AddMountedCamera : NavKey

@Serializable data object CameraRole : NavKey

@Serializable data object HubAndRemote : NavKey

@Serializable data object RemotePairing : NavKey

@Serializable data object HubRole : NavKey

@Serializable
data class LicenceText(
    val spdxId: String,
    val title: String,
) : NavKey

/**
 * The tabs, in bar order.
 *
 * An enum rather than a list of tuples so the bar, the back-stack root logic and any test asserting
 * the set all read the same declaration. Adding a tab is one entry here.
 *
 * The label is a `@StringRes` id, not a `String`: a bottom bar is composed once and would otherwise
 * cache the label from whichever locale was current at the time, which is exactly the bug an in-app
 * language switcher creates (ADR-0004).
 */
enum class TopLevelDestination(
    val key: NavKey,
    @param:StringRes val label: Int,
    val selectedIcon: ImageVector,
    val icon: ImageVector,
) {
    VisitTab(Visit, R.string.tab_visit, Icons.Filled.Home, Icons.Outlined.Home),
    HistoryTab(History, R.string.tab_history, Icons.Filled.DateRange, Icons.Outlined.DateRange),
    SettingsTab(Settings, R.string.tab_settings, Icons.Filled.Settings, Icons.Outlined.Settings),
}
