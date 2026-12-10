package app.dartsscorer.ui.scoreboard

import android.app.Presentation
import android.content.Context
import android.os.Bundle
import android.view.Display
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner

/**
 * The Scoreboard's window on the Second screen (`phase-T.md` §3). Its frames follow [ScoreboardOwner],
 * started by `show()` and destroyed by `dismiss()`, never the Activity's lifecycle, so the Scoreboard
 * keeps drawing while the system camera or the Photo Picker has stopped the Activity. A picture, not a
 * control: it takes neither focus nor touch.
 */
class ScoreboardPresentation(
    context: Context,
    display: Display,
    val screen: SecondScreen,
    private val content: @Composable (keepScreenOn: (Boolean) -> Unit) -> Unit,
) : Presentation(context, display) {
    private val owner = ScoreboardOwner()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val window = window ?: return
        window.addFlags(
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
        )
        window.decorView.setViewTreeLifecycleOwner(owner)
        window.decorView.setViewTreeSavedStateRegistryOwner(owner)
        setContentView(ComposeView(context).apply { setContent { content(::keepScreenOn) } })
    }

    override fun onStart() {
        super.onStart()
        owner.resume()
    }

    override fun onStop() {
        owner.destroy()
        super.onStop()
    }

    private fun keepScreenOn(on: Boolean) {
        val flag = WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
        if (on) window?.addFlags(flag) else window?.clearFlags(flag)
    }
}

/** One per Presentation: a Dialog is not a `LifecycleOwner`, and Compose needs one in the view tree. */
private class ScoreboardOwner :
    LifecycleOwner,
    SavedStateRegistryOwner {
    private val registry = LifecycleRegistry(this)
    private val saved = SavedStateRegistryController.create(this)

    init {
        saved.performAttach()
        saved.performRestore(null)
    }

    override val lifecycle: Lifecycle get() = registry
    override val savedStateRegistry: SavedStateRegistry get() = saved.savedStateRegistry

    fun resume() {
        registry.currentState = Lifecycle.State.RESUMED
    }

    fun destroy() {
        registry.currentState = Lifecycle.State.DESTROYED
    }
}
