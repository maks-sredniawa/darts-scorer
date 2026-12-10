package app.dartsscorer.ui.scoreboard

/** How long the Scoreboard has gone unchanged (`phase-T.md` D12), against burn-in on a screen left on all evening. */
enum class IdleStage {
    Awake,
    Rest,
    Sleep,
    ;

    /** The phone's screen is released at Sleep (D11, until R5's verdict). */
    val keepsScreenOn: Boolean get() = this != Sleep
}

/** [Seconds] is the debug build's switch: Rest at 12 s and Sleep at 60 s, for the emulator and R5. */
enum class IdleTiming(
    val restMillis: Long,
    val sleepMillis: Long,
    val moveMillis: Long,
) {
    Minutes(120_000, 600_000, 60_000),
    Seconds(12_000, 60_000, 6_000),
}

/** Times are milliseconds on one monotonic clock; [since] is the last change shown. */
data class IdleClock(
    val since: Long,
) {
    fun stage(
        now: Long,
        timing: IdleTiming,
    ): IdleStage {
        val idle = now - since
        return when {
            idle >= timing.sleepMillis -> IdleStage.Sleep
            idle >= timing.restMillis -> IdleStage.Rest
            else -> IdleStage.Awake
        }
    }

    /** Which move the resting layout or the sleeping line is on: one more each [IdleTiming.moveMillis]. */
    fun move(
        now: Long,
        timing: IdleTiming,
    ): Long = (now - since).coerceAtLeast(0) / timing.moveMillis

    fun untilNextChange(
        now: Long,
        timing: IdleTiming,
    ): Long {
        val idle = (now - since).coerceAtLeast(0)
        return timing.moveMillis - idle % timing.moveMillis
    }

    /** A new reading, a result or a correction. */
    fun woken(now: Long): IdleClock = IdleClock(now)

    /** Woken only when what the Scoreboard shows changes, so the same Visit shown again stays at Rest or Sleep. */
    fun after(
        before: ScoreboardState,
        after: ScoreboardState,
        now: Long,
    ): IdleClock = if (after != before) woken(now) else this
}

/** The resting layout's offset for [move], one spacing [step] around a square, so nothing stays on one pixel. */
fun restShift(
    move: Long,
    step: Float,
): Pair<Float, Float> {
    val corner = SHIFTS[(move % SHIFTS.size).toInt()]
    return corner.first * step to corner.second * step
}

private val SHIFTS = listOf(0f to 0f, 1f to 0f, 1f to 1f, 0f to 1f)

/** Where the sleeping line sits for [move], as biases from -1 to 1: always another row. */
fun sleepSpot(move: Long): Pair<Float, Float> {
    val row = (move % SLEEP_ROWS).toInt()
    val column = ((move * 2) % SLEEP_COLUMNS).toInt()
    return (column - (SLEEP_COLUMNS - 1) / 2f) to (row * 2f / (SLEEP_ROWS - 1) - 1f)
}

private const val SLEEP_ROWS = 5
private const val SLEEP_COLUMNS = 3
