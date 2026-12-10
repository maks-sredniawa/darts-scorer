package app.dartsscorer.ui.visit

/** The release half of the timing line's seam: nothing is timed or logged. */
object VisitTiming {
    var via = ""

    fun tapped() = Unit

    @Suppress("UNUSED_PARAMETER")
    fun log(event: String) = Unit
}

fun visitArrived() = Unit

fun visitDrawn() = Unit
