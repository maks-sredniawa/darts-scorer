package app.dartsscorer.ui.scoreboard

import android.app.Activity
import android.hardware.display.DisplayManager
import android.os.SystemClock
import android.util.Log
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import app.dartsscorer.MainApplication
import app.dartsscorer.camera.PhoneRole
import app.dartsscorer.link.HubBusy
import app.dartsscorer.link.LastVisit
import app.dartsscorer.theme.DarkAppTheme
import app.dartsscorer.ui.visit.MountedCameraUi
import app.dartsscorer.ui.visit.VisitPhase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** The last Visit for the Scoreboard (`phase-T.md` §3), held by `AppContainer` so it outlives the Visit screen. */
class ScoreboardFeed {
    private val feed = MutableStateFlow<ScoreboardState>(ScoreboardState.Ready)
    val state: StateFlow<ScoreboardState> = feed

    /** Kept here, not in the Presentation, so a recreated Activity's new Presentation keeps Rest or Sleep; any other dismiss forgets it. */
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

    /** The Hub's screen, while in front: its Remote's Visits as the Hub reads and keeps them. */
    fun followHub(
        scope: CoroutineScope,
        busy: Flow<HubBusy>,
        last: Flow<LastVisit?>,
    ) {
        scope.launch { combine(busy, last, ::hubScoreboardOf).collect { feed.value = it } }
    }

    internal fun idleClockFor(
        state: ScoreboardState,
        now: Long,
    ): IdleClock {
        val clock = idle?.let { (before, clock) -> clock.after(before, state, now) } ?: IdleClock(now)
        idle = state to clock
        return clock
    }

    internal fun forgetIdle() {
        idle = null
    }
}

/** Whether this phone shows the Scoreboard: the switch on, a Second screen there, and a role that feeds it. A Mounted camera never does (D10). */
fun showScoreboard(
    switchOn: Boolean,
    screen: SecondScreen?,
    role: PhoneRole,
): Boolean = switchOn && screen != null && role.drivesScoreboard

/** Whether Settings offers the *Second screen* section on a phone in this role. */
val PhoneRole.drivesScoreboard: Boolean get() = this != PhoneRole.MOUNTED_CAMERA

/** Shows the Scoreboard while [showScoreboard] says so, through the Activity's stops. */
object Scoreboard {
    fun attach(activity: ComponentActivity) {
        val app = activity.application as MainApplication
        var shown: ScoreboardPresentation? = null

        fun dismiss(keepIdle: Boolean) {
            shown?.dismiss()
            shown = null
            keepActivityAwake(activity, false)
            if (!keepIdle && app.schemaMismatch.value == null) app.container.scoreboard.forgetIdle()
        }
        activity.lifecycleScope.launch {
            app.schemaMismatch.first { it == null }
            val container = app.container
            combine(app.preferences.scoreboard, container.secondScreens.screen, container.pairing.role) {
                on,
                screen,
                role,
                ->
                screen.takeIf { showScoreboard(on, it, role) }
            }.collect { screen ->
                val current = shown
                if (screen == null) {
                    dismiss(keepIdle = false)
                } else if (current == null || !current.isShowing || current.screen != screen) {
                    dismiss(keepIdle = current == null)
                    shown = show(activity, screen, container.scoreboard)
                }
            }
        }
        activity.lifecycle.addObserver(
            LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_DESTROY) dismiss(keepIdle = activity.isChangingConfigurations)
            },
        )
    }

    private fun show(
        activity: ComponentActivity,
        screen: SecondScreen,
        feed: ScoreboardFeed,
    ): ScoreboardPresentation? {
        val display =
            activity.getSystemService(DisplayManager::class.java).getDisplay(screen.id)
                ?: return null
        val app = activity.application as MainApplication
        val presentation =
            ScoreboardPresentation(activity, display, screen) { keepScreenOn ->
                val state by feed.state.collectAsStateWithLifecycle()
                val clock = remember(state) { feed.idleClockFor(state, SystemClock.elapsedRealtime()) }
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
                    ) { on ->
                        keepScreenOn(on)
                        keepActivityAwake(activity, on)
                    }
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

    /**
     * D11: the phone's own screen stays on while the Scoreboard shows and is awake. The decor view's
     * flag, which the window ORs with its own, so the camera role's `FLAG_KEEP_SCREEN_ON` is never cleared here.
     */
    private fun keepActivityAwake(
        activity: Activity,
        on: Boolean,
    ) {
        activity.window.decorView.keepScreenOn = on
    }
}
