package app.dartsscorer.ui.scoreboard

import android.content.Context
import android.hardware.display.DisplayManager
import android.os.SystemClock
import android.util.Log
import android.view.WindowManager
import androidx.activity.ComponentActivity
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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import app.dartsscorer.MainApplication
import app.dartsscorer.R
import app.dartsscorer.theme.DarkAppTheme
import app.dartsscorer.ui.common.SwitchRow
import app.dartsscorer.ui.visit.MountedCameraUi
import app.dartsscorer.ui.visit.VisitPhase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * The debug half of the Scoreboard's seam (`phase-T.md` §3, checkpoint A). The feed lives here
 * until B moves it to `AppContainer`, so it outlives the Visit screen as the plan's does.
 */
object Scoreboard {
    private val feed = MutableStateFlow<ScoreboardState>(ScoreboardState.Ready)
    val state: StateFlow<ScoreboardState> = feed

    /** Held here, not in the Presentation, so a recreated Activity's new Presentation keeps Rest or Sleep; any other dismiss forgets it. */
    private var idle: Pair<ScoreboardState, IdleClock>? = null

    /** The Visit screen's state as it changes, into the feed; [visit] holds back a ring while it is dragged. */
    fun follow(
        scope: CoroutineScope,
        visit: Flow<Pair<VisitPhase, MountedCameraUi?>>,
    ) {
        scope.launch {
            visit.collect { (phase, camera) ->
                feed.update { scoreboardOf(phase, camera, it, System.currentTimeMillis()) }
            }
        }
    }

    /** Shows the Scoreboard while the switch is on and a Second screen is there, through the Activity's stops. */
    fun attach(activity: ComponentActivity) {
        var shown: ScoreboardPresentation? = null

        fun dismiss(keepIdle: Boolean) {
            shown?.dismiss()
            shown = null
            if (!keepIdle) idle = null
        }
        activity.lifecycleScope.launch {
            combine(ScoreboardDebug.on(activity), secondScreens(activity)) { on, screen -> screen.takeIf { on } }
                .collect { screen ->
                    val current = shown
                    if (screen == null) {
                        dismiss(keepIdle = false)
                    } else if (current == null || !current.isShowing || current.screen != screen) {
                        dismiss(keepIdle = current == null)
                        shown = show(activity, screen)
                    }
                }
        }
        activity.lifecycle.addObserver(
            LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_DESTROY) dismiss(keepIdle = activity.isChangingConfigurations)
            },
        )
    }

    private fun idleClockFor(
        state: ScoreboardState,
        now: Long,
    ): IdleClock {
        val clock = idle?.let { (before, clock) -> clock.after(before, state, now) } ?: IdleClock(now)
        idle = state to clock
        return clock
    }

    private fun show(
        activity: ComponentActivity,
        screen: SecondScreen,
    ): ScoreboardPresentation? {
        val display =
            activity.getSystemService(DisplayManager::class.java).getDisplay(screen.id)
                ?: return null
        val app = activity.application as MainApplication
        val presentation =
            ScoreboardPresentation(activity, display, screen) { keepScreenOn ->
                val state by feed.collectAsStateWithLifecycle()
                val clock = remember(state) { idleClockFor(state, SystemClock.elapsedRealtime()) }
                val materialYou by app.preferences.materialYou.collectAsStateWithLifecycle(initialValue = false)
                val seconds by remember { ScoreboardDebug.idleSeconds(activity) }
                    .collectAsStateWithLifecycle(initialValue = false)
                val safeArea by remember { ScoreboardDebug.safeArea(activity) }
                    .collectAsStateWithLifecycle(initialValue = false)
                DarkAppTheme(dynamicColor = materialYou) {
                    ScoreboardScreen(
                        state,
                        clock,
                        if (seconds) IdleTiming.Seconds else IdleTiming.Minutes,
                        safeArea,
                        keepScreenOn,
                    )
                }
            }
        return try {
            presentation.show()
            Log.i(SCOREBOARD_TAG, "Shown on ${screen.name} (${screen.width}x${screen.height})")
            presentation
        } catch (e: WindowManager.InvalidDisplayException) {
            Log.w(SCOREBOARD_TAG, "Display ${screen.id} went before the Scoreboard showed", e)
            null
        }
    }
}

/** The debug section's three switches, kept in their own store so they survive the system camera's process death. */
object ScoreboardDebug {
    private val ON = booleanPreferencesKey("scoreboard")
    private val SAFE_AREA = booleanPreferencesKey("safe_area")
    private val IDLE_SECONDS = booleanPreferencesKey("idle_seconds")

    fun on(context: Context): Flow<Boolean> = read(context, ON)

    fun safeArea(context: Context): Flow<Boolean> = read(context, SAFE_AREA)

    fun idleSeconds(context: Context): Flow<Boolean> = read(context, IDLE_SECONDS)

    private fun read(
        context: Context,
        key: Preferences.Key<Boolean>,
    ): Flow<Boolean> =
        context.applicationContext.scoreboardStore.data
            .map { it[key] ?: false }

    suspend fun set(
        context: Context,
        key: Preferences.Key<Boolean>,
        value: Boolean,
    ) {
        context.applicationContext.scoreboardStore.edit { it[key] = value }
    }

    @Composable
    fun Settings() {
        val context = LocalContext.current
        val scope = rememberCoroutineScope()
        val rows =
            remember(context) {
                listOf(
                    Triple(ON, R.string.debug_scoreboard, R.string.debug_scoreboard_hint),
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
                onChange = { scope.launch { set(context, key, it) } },
                horizontalPadding = 0.dp,
            )
        }
    }
}

private val Context.scoreboardStore by preferencesDataStore(name = "debug_scoreboard")
