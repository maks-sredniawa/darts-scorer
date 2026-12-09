package app.dartsscorer.scoring

import android.util.Log

/** The timing line R2 and R4 read from `logcat` (phase-1.md Readings, phase-W.md R2). */
fun logReadTime(
    millis: Long,
    threads: Int,
    pass: SecondPass,
) {
    Log.i("PhotoReader", "both passes: $millis ms at $threads threads, second pass $pass")
}
