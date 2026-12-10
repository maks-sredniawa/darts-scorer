package app.dartsscorer.ui.scoreboard

import android.content.Context
import android.hardware.display.DisplayManager
import android.os.Handler
import android.os.Looper
import android.view.Display
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged

/** A presentation display Android offers the app; [width] and [height] so a resized one is shown anew. */
data class SecondScreen(
    val id: Int,
    val name: String,
    val width: Int,
    val height: Int,
)

/** The first display in `DISPLAY_CATEGORY_PRESENTATION`, or none, as it comes and goes. */
fun secondScreens(context: Context): Flow<SecondScreen?> =
    callbackFlow {
        val displays = context.getSystemService(DisplayManager::class.java)

        fun first(): SecondScreen? =
            displays.getDisplays(DisplayManager.DISPLAY_CATEGORY_PRESENTATION).firstOrNull()?.let(::screenOf)

        val listener =
            object : DisplayManager.DisplayListener {
                override fun onDisplayAdded(displayId: Int) {
                    trySend(first())
                }

                override fun onDisplayRemoved(displayId: Int) {
                    trySend(first())
                }

                override fun onDisplayChanged(displayId: Int) {
                    trySend(first())
                }
            }
        displays.registerDisplayListener(listener, Handler(Looper.getMainLooper()))
        trySend(first())
        awaitClose { displays.unregisterDisplayListener(listener) }
    }.distinctUntilChanged()

@Suppress("DEPRECATION")
private fun screenOf(display: Display): SecondScreen =
    SecondScreen(display.displayId, display.name, display.width, display.height)
