package app.dartsscorer.ui.scoreboard

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.dartsscorer.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** `phase-T.md` §2: the Visit screen's chip and its polite live region (D8, D9). */
@RunWith(AndroidJUnit4::class)
class ScoreboardChipLineTest {
    @get:Rule
    val compose = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val chipOn = context.getString(R.string.scoreboard_chip_on)
    private val chipShow = context.getString(R.string.scoreboard_chip_show)
    private val politeRegion = SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite)

    private fun chip(label: String) = compose.onNode(hasClickAction() and hasText(label))

    @Test
    fun theLiveRegionHasBoundsClearOfTheChip() {
        compose.setContent { ScoreboardChipLine(ScoreboardUi(on = true, connected = true), {}, {}) }
        val region =
            compose
                .onNode(politeRegion)
                .assertWidthIsAtLeast(1.dp)
                .assertHeightIsAtLeast(1.dp)
                .getBoundsInRoot()
        val shown = chip(chipOn).getBoundsInRoot()
        val overlaps =
            region.left < shown.right &&
                shown.left < region.right &&
                region.top < shown.bottom &&
                shown.top < region.bottom
        assertFalse(overlaps)
    }

    @Test
    fun theSecondScreenGoingAndComingIsSpoken() {
        var ui by mutableStateOf(ScoreboardUi(on = true, connected = true))
        compose.setContent { ScoreboardChipLine(ui, {}, {}) }
        compose.runOnIdle { ui = ScoreboardUi(on = true, connected = false) }
        chip(chipOn).assertDoesNotExist()
        compose
            .onNode(politeRegion)
            .assertContentDescriptionEquals(context.getString(R.string.scoreboard_disconnected))
        compose.runOnIdle { ui = ScoreboardUi(on = true, connected = true) }
        compose
            .onNode(politeRegion)
            .assertContentDescriptionEquals(context.getString(R.string.scoreboard_connected))
    }

    @Test
    fun showingFromTheChipKeepsTheChipAndSaysSo() {
        var ui by mutableStateOf(ScoreboardUi(on = false, connected = true))
        compose.setContent { ScoreboardChipLine(ui, {}, onShow = { ui = ui.copy(on = true) }) }
        val before = chip(chipShow).fetchSemanticsNode().id
        chip(chipShow).performClick()
        assertEquals(before, chip(chipOn).fetchSemanticsNode().id)
        compose.onNode(politeRegion).assertContentDescriptionEquals(chipOn)
    }
}
