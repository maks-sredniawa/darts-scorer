package app.dartsscorer.ui.history

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import app.dartsscorer.History
import app.dartsscorer.HistoryVisitDetail
import app.dartsscorer.MainApplication
import app.dartsscorer.TopLevelDestination
import app.dartsscorer.camera.PhoneRole

/** The tabs this phone shows: History only on a Remote (`phase-H.md` D5 (b)); a Hub and a Player's phone have none. */
@Composable
fun visibleTabs(): List<TopLevelDestination> {
    val context = LocalContext.current
    val pairing = remember(context) { (context.applicationContext as MainApplication).container.pairing }
    val role by pairing.role.collectAsStateWithLifecycle(PhoneRole.PLAYER)
    return TopLevelDestination.entries.filter { it != TopLevelDestination.HistoryTab || role == PhoneRole.REMOTE }
}

/** History's two entries, registered from `MainNavigation`'s entry provider. */
fun EntryProviderScope<NavKey>.historyEntries(backStack: NavBackStack<NavKey>) {
    entry<History> {
        HistoryScreen(onOpenVisit = { backStack.add(HistoryVisitDetail(it)) })
    }
    entry<HistoryVisitDetail> { key ->
        HistoryVisitScreen(visitId = key.visitId, onBack = { backStack.removeLastOrNull() })
    }
}
