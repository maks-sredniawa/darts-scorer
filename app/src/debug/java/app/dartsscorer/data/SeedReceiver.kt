package app.dartsscorer.data

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import app.dartsscorer.MainApplication
import app.dartsscorer.ui.visit.FirstRun
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** The seed variants `scripts/edge-to-edge.py` asks for by name, on top of a wiped install. */
class SeedReceiver : BroadcastReceiver() {
    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        val visits =
            when (intent.getStringExtra(VARIANT)) {
                FOLDED -> FirstRun.ADVICE_IN_FULL_UNTIL
                else -> return
            }
        val preferences = (context.applicationContext as MainApplication).container.preferences
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                repeat(visits) { preferences.incrementVisitsScored("seed/$it") }
                pending.resultCode = Activity.RESULT_OK
            } finally {
                pending.finish()
            }
        }
    }

    private companion object {
        const val VARIANT = "variant"

        /** Enough Visits scored that the empty state shows *How to take the Photo* as a button. */
        const val FOLDED = "folded"
    }
}
