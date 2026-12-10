package app.dartsscorer.ui.visit

import android.util.Log
import app.dartsscorer.link.LINK_TAG

/**
 * The timing line's Remote half (`phase-H.md` §1, *The apparatus*): the Photo's arrival, what went to
 * the Hub and came back, and when the result was drawn, each as milliseconds since the arrival.
 */
object VisitTiming {
    @Volatile private var arrivedAt = 0L

    @Volatile private var tappedAt = 0L

    @Volatile var via = "this phone"

    fun tapped() {
        tappedAt = System.nanoTime()
        Log.i(LINK_TAG, "Timing: TAKE sent")
    }

    fun arrived() {
        arrivedAt = System.nanoTime()
        via = "this phone"
        Log.i(LINK_TAG, "Timing: arrived")
    }

    fun log(event: String) {
        val since = if (arrivedAt == 0L) "" else ", +${(System.nanoTime() - arrivedAt) / 1_000_000} ms"
        val fromTap = if (tappedAt == 0L) "" else ", +${(System.nanoTime() - tappedAt) / 1_000_000} ms from the tap"
        Log.i(LINK_TAG, "Timing: $event$since$fromTap")
    }

    fun drawn() {
        if (arrivedAt == 0L && tappedAt == 0L) return
        log("drawn, read on $via")
        arrivedAt = 0L
        tappedAt = 0L
    }
}

fun visitArrived() = VisitTiming.arrived()

fun visitDrawn() = VisitTiming.drawn()
