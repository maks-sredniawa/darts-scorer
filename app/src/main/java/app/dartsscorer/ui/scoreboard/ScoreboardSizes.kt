package app.dartsscorer.ui.scoreboard

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import app.dartsscorer.theme.Spacing

/**
 * Every size on the Scoreboard, in pixels of the Second screen, as fractions of its height
 * (`phase-T.md` D5): a TV reports whatever density it likes, and the phone's font scale is not the
 * room's. Spacing keeps `theme/Spacing.kt`'s steps, each read as pixels on a 540-line screen.
 */
data class ScoreboardSizes(
    val width: Float,
    val height: Float,
    val safe: Rect,
    /** The room kept free at the right and bottom of [safe] for Rest's moves. */
    val shift: Float,
    val board: Rect,
    val column: Rect,
    val label: Float,
    val score: Float,
    val row: Float,
    val note: Float,
    val boardNumber: Float,
    val badge: Float,
    val smallest: Float,
    val dot: Float,
    val ring: Float,
    val steps: Steps,
) {
    val texts: List<Float> get() = listOf(label, score, row, note, boardNumber, badge, smallest)

    val rowNumberWidth: Float get() = row * NUMBER_EM
    val rowScoreWidth: Float get() = row * SCORE_EM
    val rowValueWidth: Float get() = row * VALUE_EM

    /**
     * The rows share three rows' and one note's height with their notes, one per unsure Dart
     * ([checks]), each at [note]; down to the smallest text allowed.
     */
    fun rowFor(
        darts: Int,
        checks: Int = 0,
    ): Float {
        val room = ROWS * row + note - maxOf(checks, 1) * note
        return maxOf(smallest, minOf(row, room / darts.coerceAtLeast(1)))
    }

    /** The column's tallest content: the label, the Score, three rows and one note. */
    val columnContentHeight: Float
        get() =
            label * TEXT_LINE + steps.tight + score * SCORE_LINE + steps.tight + ROWS * row * TEXT_LINE + steps.tight +
                note * TEXT_LINE

    data class Steps(
        val hair: Float,
        val tight: Float,
        val snug: Float,
        val base: Float,
        val section: Float,
        val block: Float,
    ) {
        val all: List<Float> get() = listOf(hair, tight, snug, base, section, block)
    }

    companion object {
        const val SAFE_INSET = 0.05f
        const val LABEL = 0.05f
        const val SCORE = 0.30f
        const val ROW = 0.09f
        const val NOTE = 0.05f
        const val SMALLEST = 0.045f
        const val BOARD_NUMBER_OF_SIDE = 0.05f
        const val DOT = 0.012f
        const val RING = 0.032f
        const val ROWS = 3
        const val TEXT_LINE = 1.2f
        const val SCORE_LINE = 1.2f

        /** Advances in ems, generous for bold tabular figures, so a width estimated here is never short. */
        const val DIGIT_EM = 0.62f
        const val SCORE_DIGITS = 3
        const val NUMBER_EM = 0.8f
        const val SCORE_EM = 3.3f
        const val VALUE_EM = 1.4f

        private const val SPACING_LINES = 540f

        fun of(
            widthPx: Float,
            heightPx: Float,
        ): ScoreboardSizes {
            val steps =
                ScoreboardSizes.Steps(
                    step(Spacing.hair.value, heightPx),
                    step(Spacing.tight.value, heightPx),
                    step(Spacing.snug.value, heightPx),
                    step(Spacing.base.value, heightPx),
                    step(Spacing.section.value, heightPx),
                    step(Spacing.block.value, heightPx),
                )
            val safe =
                Rect(
                    widthPx * SAFE_INSET,
                    heightPx * SAFE_INSET,
                    widthPx * (1 - SAFE_INSET),
                    heightPx * (1 - SAFE_INSET),
                )
            val shift = steps.base
            val content = Rect(safe.left, safe.top, safe.right - shift, safe.bottom - shift)
            val score = heightPx * SCORE
            val row = heightPx * ROW
            val rowWidth = row * (NUMBER_EM + SCORE_EM + VALUE_EM) + 2 * steps.base
            val columnWidth = maxOf(score * DIGIT_EM * SCORE_DIGITS, rowWidth)
            val side = minOf(content.height, content.width - steps.section - columnWidth)
            val board = Rect(Offset(content.left, content.top + (content.height - side) / 2), Size(side, side))
            val sized =
                ScoreboardSizes(
                    width = widthPx,
                    height = heightPx,
                    safe = safe,
                    shift = shift,
                    board = board,
                    column = Rect.Zero,
                    label = heightPx * LABEL,
                    score = score,
                    row = row,
                    note = heightPx * NOTE,
                    boardNumber = maxOf(side * BOARD_NUMBER_OF_SIDE, heightPx * SMALLEST),
                    badge = heightPx * NOTE,
                    smallest = heightPx * SMALLEST,
                    dot = heightPx * DOT,
                    ring = heightPx * RING,
                    steps = steps,
                )
            val columnHeight = sized.columnContentHeight
            val column =
                Rect(
                    Offset(board.right + steps.section, content.top + (content.height - columnHeight) / 2),
                    Size(content.right - board.right - steps.section, columnHeight),
                )
            return sized.copy(column = column)
        }

        private fun step(
            dp: Float,
            heightPx: Float,
        ) = dp * heightPx / SPACING_LINES
    }
}
