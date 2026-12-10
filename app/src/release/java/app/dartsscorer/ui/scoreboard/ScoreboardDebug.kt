package app.dartsscorer.ui.scoreboard

import android.content.Context
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

/** The release half of the Scoreboard's debug seam: no safe-area frame, idle in minutes. */
object ScoreboardDebug {
    @Suppress("UNUSED_PARAMETER")
    fun safeArea(context: Context): Flow<Boolean> = flowOf(false)

    @Suppress("UNUSED_PARAMETER")
    fun idleSeconds(context: Context): Flow<Boolean> = flowOf(false)
}
