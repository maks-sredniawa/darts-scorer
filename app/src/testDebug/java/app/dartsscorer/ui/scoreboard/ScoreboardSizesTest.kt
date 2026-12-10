package app.dartsscorer.ui.scoreboard

import androidx.compose.ui.geometry.Rect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ScoreboardSizesTest {
    private val heights = listOf(480f, 720f, 1080f, 2160f)
    private val aspects = listOf("16:9" to 16f / 9, "16:10" to 16f / 10, "4:3" to 4f / 3)

    private fun each(check: (String, ScoreboardSizes) -> Unit) {
        for (height in heights) {
            for ((name, aspect) in aspects) check("$name at $height lines", ScoreboardSizes.of(height * aspect, height))
        }
    }

    /** Where a box can be drawn: anywhere Rest's shift moves it. */
    private fun Rect.shifted(by: Float) = Rect(left, top, right + by, bottom + by)

    private fun Rect.within(outer: Rect) =
        left >= outer.left - EPSILON &&
            top >= outer.top - EPSILON &&
            right <= outer.right + EPSILON &&
            bottom <= outer.bottom + EPSILON

    @Test
    fun `no text is under 4,5 percent of the height`() =
        each { at, sizes -> sizes.texts.forEach { assertTrue("$it px at $at", it >= 0.045f * sizes.height - EPSILON) } }

    @Test
    fun `the safe area is inset 5 percent on every side`() =
        each { at, sizes ->
            assertEquals(at, 0.05f * sizes.width, sizes.safe.left, EPSILON)
            assertEquals(at, 0.05f * sizes.height, sizes.safe.top, EPSILON)
            assertEquals(at, 0.95f * sizes.width, sizes.safe.right, EPSILON)
            assertEquals(at, 0.95f * sizes.height, sizes.safe.bottom, EPSILON)
        }

    @Test
    fun `the Board, the label, the Score and three rows stay inside the safe area wherever Rest moves them`() =
        each { at, sizes ->
            assertTrue("board at $at", sizes.board.shifted(sizes.shift).within(sizes.safe))
            assertTrue("column at $at", sizes.column.shifted(sizes.shift).within(sizes.safe))
            assertTrue("column clear of the board at $at", sizes.column.left >= sizes.board.right)
            val scoreWidth = sizes.score * ScoreboardSizes.DIGIT_EM * ScoreboardSizes.SCORE_DIGITS
            val rowWidth = sizes.rowNumberWidth + sizes.rowScoreWidth + sizes.rowValueWidth + 2 * sizes.steps.base
            assertTrue("a three-digit Score fits at $at", scoreWidth <= sizes.column.width + EPSILON)
            assertTrue("a row fits at $at", rowWidth <= sizes.column.width + EPSILON)
        }

    @Test
    fun `more than three Darts shrink their rows into three rows' height, never under the smallest text`() =
        each { at, sizes ->
            assertEquals(at, sizes.row, sizes.rowFor(3), EPSILON)
            for (darts in 4..6) {
                val row = sizes.rowFor(darts)
                assertTrue("$darts rows fit at $at", darts * row <= ScoreboardSizes.ROWS * sizes.row + EPSILON)
                assertTrue("$darts rows readable at $at", row >= sizes.smallest - EPSILON)
            }
            assertEquals(at, sizes.smallest, sizes.rowFor(9), EPSILON)
        }

    @Test
    fun `every unsure Dart's check line fits with the rows, which keep their full size beside one`() =
        each { at, sizes ->
            val budget = ScoreboardSizes.ROWS * sizes.row + sizes.note
            for (darts in 1..ScoreboardSizes.ROWS) {
                assertEquals(at, sizes.row, sizes.rowFor(darts, 1), EPSILON)
                for (checks in 0..darts) {
                    val row = sizes.rowFor(darts, checks)
                    val used = darts * row + maxOf(checks, 1) * sizes.note
                    assertTrue("$darts rows, $checks checks fit at $at", used <= budget + EPSILON)
                    assertTrue("$darts rows, $checks checks readable at $at", row >= sizes.smallest - EPSILON)
                }
            }
        }

    @Test
    fun `the Board is square and fills the safe height on a 16 by 9 screen`() {
        val sizes = ScoreboardSizes.of(1920f, 1080f)
        assertEquals(sizes.board.width, sizes.board.height, EPSILON)
        assertEquals(sizes.safe.height - sizes.shift, sizes.board.height, EPSILON)
    }

    @Test
    fun `the Score is 30 percent of the height and a row 9`() {
        val sizes = ScoreboardSizes.of(1920f, 1080f)
        assertEquals(324f, sizes.score, EPSILON)
        assertEquals(97.2f, sizes.row, EPSILON)
    }

    @Test
    fun `the spacing steps keep their 1 2 3 4 6 8 ratios, 16 dp as 32 px at 1080 lines`() =
        each { at, sizes ->
            val steps = sizes.steps.all
            listOf(1f, 2f, 3f, 4f, 6f, 8f).zip(steps).forEach { (ratio, step) ->
                assertEquals(at, ratio, step / steps.first(), 1e-4f)
            }
            if (sizes.height == 1080f) assertEquals(32f, sizes.steps.base, EPSILON)
        }

    private companion object {
        const val EPSILON = 0.01f
    }
}
