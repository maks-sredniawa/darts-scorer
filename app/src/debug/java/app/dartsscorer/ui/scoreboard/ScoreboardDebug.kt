package app.dartsscorer.ui.scoreboard

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import app.dartsscorer.R
import app.dartsscorer.ui.common.SwitchRow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** The debug section's two Scoreboard switches for the readings (`phase-T.md` §1, R4 and R5), in their own store. */
object ScoreboardDebug {
    private val SAFE_AREA = booleanPreferencesKey("safe_area")
    private val IDLE_SECONDS = booleanPreferencesKey("idle_seconds")

    fun safeArea(context: Context): Flow<Boolean> = read(context, SAFE_AREA)

    fun idleSeconds(context: Context): Flow<Boolean> = read(context, IDLE_SECONDS)

    private fun read(
        context: Context,
        key: Preferences.Key<Boolean>,
    ): Flow<Boolean> =
        context.applicationContext.scoreboardStore.data
            .map { it[key] ?: false }

    @Composable
    fun Settings() {
        val context = LocalContext.current
        val scope = rememberCoroutineScope()
        val rows =
            remember(context) {
                listOf(
                    Triple(SAFE_AREA, R.string.debug_scoreboard_safe_area, R.string.debug_scoreboard_safe_area_hint),
                    Triple(
                        IDLE_SECONDS,
                        R.string.debug_scoreboard_idle_seconds,
                        R.string.debug_scoreboard_idle_seconds_hint,
                    ),
                )
            }
        rows.forEach { (key, title, hint) ->
            val flow = remember(context, key) { read(context, key) }
            val checked by flow.collectAsState(initial = false)
            SwitchRow(
                title = stringResource(title),
                subtitle = stringResource(hint),
                checked = checked,
                onChange = { on -> scope.launch { context.applicationContext.scoreboardStore.edit { it[key] = on } } },
                horizontalPadding = 0.dp,
            )
        }
    }
}

private val Context.scoreboardStore by preferencesDataStore(name = "debug_scoreboard")
