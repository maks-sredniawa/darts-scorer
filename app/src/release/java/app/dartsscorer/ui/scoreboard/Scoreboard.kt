package app.dartsscorer.ui.scoreboard

import androidx.activity.ComponentActivity
import app.dartsscorer.ui.visit.MountedCameraUi
import app.dartsscorer.ui.visit.VisitPhase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow

/** The release half of the Scoreboard's seam until phase T's B: nothing is shown, and the Visit is never collected. */
object Scoreboard {
    @Suppress("UNUSED_PARAMETER")
    fun follow(
        scope: CoroutineScope,
        visit: Flow<Pair<VisitPhase, MountedCameraUi?>>,
    ) = Unit

    @Suppress("UNUSED_PARAMETER")
    fun attach(activity: ComponentActivity) = Unit
}
