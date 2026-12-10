package app.dartsscorer

import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavEntryDecorator
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import app.dartsscorer.camera.PhoneRole
import app.dartsscorer.ui.camera.AddMountedCameraScreen
import app.dartsscorer.ui.camera.CameraRoleScreen
import app.dartsscorer.ui.camera.MountedCameraScreen
import app.dartsscorer.ui.common.isShortWindow
import app.dartsscorer.ui.history.historyEntries
import app.dartsscorer.ui.history.visibleTabs
import app.dartsscorer.ui.roles.HubAndRemoteScreen
import app.dartsscorer.ui.roles.HubScreen
import app.dartsscorer.ui.roles.RemotePairingScreen
import app.dartsscorer.ui.settings.SettingsScreen
import app.dartsscorer.ui.support.LicenceTextScreen
import app.dartsscorer.ui.support.LicencesScreen
import app.dartsscorer.ui.support.SupportScreen
import app.dartsscorer.ui.support.TipSection
import app.dartsscorer.ui.visit.VisitScreen
import kotlinx.coroutines.flow.first

/**
 * What every back-stack entry is wrapped in — above all, **one `ViewModelStore` per entry**.
 *
 * Nav3 does not do this on its own. The ViewModel decorator ships in a separate artifact
 * (`lifecycle-viewmodel-navigation3`), which `navigation3-ui` does not depend on, so `NavDisplay`'s
 * default list cannot contain it. Without it every `viewModel()` resolves to the **Activity's**
 * store and outlives the screen that created it — an editor comes back with its `saved` flag still
 * set and bounces straight out of the second "Add" of a session, and only killing the process
 * clears it. It is a genuinely confusing bug, because the screen is correct and its state is not.
 *
 * `rememberSaveableStateHolderNavEntryDecorator` is Nav3's own default, restated because passing a list
 * replaces the defaults rather than adding to them.
 *
 * Extracted from [MainNavigation] so a test can assert the scoping directly.
 */
@Composable
internal fun appEntryDecorators(): List<NavEntryDecorator<NavKey>> =
    listOf(
        rememberSaveableStateHolderNavEntryDecorator(),
        rememberViewModelStoreNavEntryDecorator(),
    )

/**
 * The app shell: a bottom bar over a [NavDisplay], or a rail beside it in a short window, where a
 * bar's height would come out of the Photo. [showTopLevel] keeps the stack rooted at [Visit].
 */
@Composable
fun MainNavigation(modifier: Modifier = Modifier) {
    val backStack = rememberNavBackStack(Visit)
    val activity = LocalActivity.current

    val current = backStack.currentTab()
    val showTabs = backStack.showsTabs()
    val rail = isShortWindow()
    val onSelect = { destination: TopLevelDestination -> backStack.showTopLevel(destination) }
    val tabs = visibleTabs()
    val pairing = (LocalContext.current.applicationContext as MainApplication).container.pairing
    // A phone left in the camera or the hub role opens straight into its screen (ADR-0009, decision 9;
    // phase-H.md §5).
    LaunchedEffect(Unit) {
        val screen =
            when (pairing.role.first()) {
                PhoneRole.MOUNTED_CAMERA -> CameraRole
                PhoneRole.HUB -> HubRole
                else -> null
            }
        if (screen != null && screen !in backStack) backStack.add(screen)
    }
    val cameraScreen = backStack.lastOrNull().let { it == CameraRole || it == HubRole }

    Scaffold(
        modifier = modifier,
        bottomBar = { if (showTabs && !rail) AppNavigationBar(tabs, current, onSelect) },
        // The camera and hub screens draw edge to edge and pad their own panes.
        contentWindowInsets = if (cameraScreen) WindowInsets(0) else ScaffoldDefaults.contentWindowInsets,
    ) { insets ->
        // The NavDisplay keeps this one parent, so neither a window resized across 480 dp without a relaunch
        // (split screen, freeform) nor the rail coming or going off a detail screen loses the screens' state.
        Row(Modifier.padding(insets).consumeWindowInsets(insets)) {
            if (showTabs && rail) AppNavigationRail(tabs, current, onSelect)
            NavDisplay(
                backStack = backStack,
                // **The keyboard is an inset like any other, and this Scaffold owns them.**
                //
                // `MainActivity` sets `decorFitsSystemWindows = false` for edge-to-edge, which makes the
                // manifest's `adjustResize` inoperative from API 30 — the window manager downgrades it
                // to a *pan*. With nothing consuming `WindowInsets.ime`, the system then pans the whole
                // window to keep the focused field in view, which slides the top of a long form under
                // the status bar and pushes its top bar — Save included — off the screen entirely.
                //
                // The Row's `consumeWindowInsets` is what stops `imePadding` double-counting: the
                // keyboard's inset is measured from the bottom of the *screen*, so it already contains
                // the navigation-bar height that the Row's `padding(insets)` applied. Consuming says
                // "that part is handled", leaving `imePadding` to add only the rest.
                modifier = Modifier.weight(1f).imePadding(),
                entryDecorators = appEntryDecorators(),
                onBack = {
                    if (backStack.size > 1) backStack.removeLastOrNull() else activity?.finish()
                },
                // Kotlin note: this is a builder DSL, not a map literal — `entry<Visit> { … }` registers
                // the composable that renders that key, and the lambda receives the key itself, which is
                // how a key carrying arguments passes them in.
                entryProvider =
                    entryProvider {
                        entry<Visit> {
                            VisitScreen(
                                onOpenSupport = { backStack.add(Support) },
                                onOpenSettings = { backStack.showTopLevel(TopLevelDestination.SettingsTab) },
                            )
                        }
                        historyEntries(backStack)
                        entry<Settings> {
                            val onHub = HubRole in backStack
                            SettingsScreen(
                                onOpenLicences = { backStack.add(Licences) },
                                onOpenSupport = { backStack.add(Support) },
                                // A Hub adds its cameras and pairs its remote on the hub screen.
                                onOpenMountedCamera = {
                                    if (onHub) backStack.returnTo(HubRole) else backStack.add(MountedCamera)
                                },
                                onOpenHubAndRemote = { paired ->
                                    if (onHub) {
                                        backStack.returnTo(HubRole)
                                    } else {
                                        backStack.add(if (paired) RemotePairing else HubAndRemote)
                                    }
                                },
                                onBack = if (onHub) ({ backStack.removeLastOrNull() }) else null,
                            )
                        }
                        entry<MountedCamera> {
                            MountedCameraScreen(
                                onBack = { backStack.removeLastOrNull() },
                                onAddCamera = { backStack.add(AddMountedCamera) },
                                onUseAsCamera = { backStack.add(CameraRole) },
                            )
                        }
                        entry<HubAndRemote> {
                            HubAndRemoteScreen(
                                onBack = { backStack.removeLastOrNull() },
                                onUseAsHub = {
                                    backStack.removeLastOrNull()
                                    backStack.add(HubRole)
                                },
                                onUseAsRemote = {
                                    backStack.removeLastOrNull()
                                    backStack.add(RemotePairing)
                                },
                            )
                        }
                        entry<RemotePairing> {
                            RemotePairingScreen(onBack = { backStack.removeLastOrNull() })
                        }
                        entry<HubRole> {
                            HubScreen(
                                onAddCamera = { backStack.add(AddMountedCamera) },
                                onOpenSettings = { backStack.add(Settings) },
                                onStop = { backStack.removeLastOrNull() },
                            )
                        }
                        entry<AddMountedCamera> {
                            AddMountedCameraScreen(onBack = { backStack.removeLastOrNull() })
                        }
                        entry<CameraRole> {
                            CameraRoleScreen(onStop = { backStack.removeLastOrNull() })
                        }
                        entry<Support> {
                            SupportScreen(
                                onBack = { backStack.removeLastOrNull() },
                                onOpenCredits = { backStack.add(Licences) },
                                tip = { TipSection() },
                            )
                        }
                        entry<Licences> {
                            LicencesScreen(
                                onBack = { backStack.removeLastOrNull() },
                                onOpenLicenceText = { spdxId, title -> backStack.add(LicenceText(spdxId, title)) },
                            )
                        }
                        entry<LicenceText> { key ->
                            LicenceTextScreen(
                                spdxId = key.spdxId,
                                title = key.title,
                                onBack = { backStack.removeLastOrNull() },
                            )
                        }
                    },
            )
        }
    }
}

@Composable
private fun AppNavigationRail(
    tabs: List<TopLevelDestination>,
    current: TopLevelDestination,
    onSelect: (TopLevelDestination) -> Unit,
) {
    // The Row around it has already padded the Scaffold's insets, the system bars and the cutout alike.
    NavigationRail(windowInsets = WindowInsets(0)) {
        for (destination in tabs) {
            val selected = destination == current
            NavigationRailItem(
                selected = selected,
                onClick = { onSelect(destination) },
                icon = {
                    Icon(if (selected) destination.selectedIcon else destination.icon, contentDescription = null)
                },
                label = { Text(stringResource(destination.label)) },
            )
        }
    }
}

@Composable
private fun AppNavigationBar(
    tabs: List<TopLevelDestination>,
    current: TopLevelDestination,
    onSelect: (TopLevelDestination) -> Unit,
) {
    NavigationBar {
        for (destination in tabs) {
            val label = stringResource(destination.label)
            val selected = destination == current
            NavigationBarItem(
                selected = selected,
                onClick = { onSelect(destination) },
                icon = {
                    Icon(if (selected) destination.selectedIcon else destination.icon, contentDescription = null)
                },
                // `contentDescription = null` on the icon is correct **because** the label is
                // present: a screen reader would otherwise announce the same word twice.
                label = { Text(label) },
            )
        }
    }
}

/**
 * Leaves [Visit] alone, or [Visit] with the tab on it. Not a push: tabs are a switch, not a path, so
 * tapping between them a dozen times never needs a dozen Backs. Visit's entry is trimmed down to,
 * never removed, so its ViewModel is not cleared.
 */
internal fun NavBackStack<NavKey>.showTopLevel(destination: TopLevelDestination) {
    // A stack saved by a build before 2026-11-20 can be rooted at Settings; without this Visit
    // would be unreachable after updating from one.
    if (firstOrNull() != Visit) {
        clear()
        add(Visit)
    }
    while (size > 1) removeAt(lastIndex)
    if (destination.key != Visit) add(destination.key)
}

/**
 * Hidden on a detail screen, which has its own back affordance, where tabs invite a tap that silently
 * discards an unsaved form; and above the hub screen, where a tab would drop the hub screen beneath.
 */
internal fun List<NavKey>.showsTabs(): Boolean = lastOrNull()?.let(::isTopLevel) != false && HubRole !in this

/** Pops down to [key], which must be in the stack. */
internal fun NavBackStack<NavKey>.returnTo(key: NavKey) {
    while (size > 1 && last() != key) removeAt(lastIndex)
}

/** The tab shown as selected: the topmost tab in the stack. */
internal fun List<NavKey>.currentTab(): TopLevelDestination =
    lastOrNull(::isTopLevel)?.let { key -> TopLevelDestination.entries.first { it.key == key } }
        ?: TopLevelDestination.VisitTab

private fun isTopLevel(key: NavKey) = TopLevelDestination.entries.any { it.key == key }
