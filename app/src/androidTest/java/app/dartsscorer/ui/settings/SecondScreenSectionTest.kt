package app.dartsscorer.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.dartsscorer.R
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** `phase-T.md` §2, *The phone*: Settings' *Second screen* section in each state. */
@RunWith(AndroidJUnit4::class)
class SecondScreenSectionTest {
    @get:Rule
    val compose = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val help = context.getString(R.string.scoreboard_help)
    private val screenOn = context.getString(R.string.scoreboard_screen_on)
    private val politeRegion = SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite)

    private fun status(text: String) = compose.onNode(politeRegion and hasText(text))

    @Test
    fun offSaysOffAndTheSwitchTurnsItOn() {
        var on by mutableStateOf(false)
        compose.setContent { Column { SecondScreenSection(on, null) { on = it } } }
        status(context.getString(R.string.scoreboard_status_off)).assertExists()
        compose.onNodeWithText(help).assertDoesNotExist()
        compose.onNodeWithText(screenOn).assertDoesNotExist()
        compose.onNode(isToggleable()).assertIsOff().performClick()
        compose.onNode(isToggleable()).assertIsOn()
        status(context.getString(R.string.scoreboard_status_none)).assertExists()
    }

    @Test
    fun onWithNoScreenSaysHowToConnectOne() {
        compose.setContent { Column { SecondScreenSection(true, null) {} } }
        status(context.getString(R.string.scoreboard_status_none)).assertExists()
        compose.onNodeWithText(help).assertExists()
        compose.onNodeWithText(screenOn).assertExists()
    }

    @Test
    fun onWithAScreenNamesIt() {
        compose.setContent { Column { SecondScreenSection(true, "HDMI") {} } }
        status(context.getString(R.string.scoreboard_status_showing, "HDMI")).assertExists()
        compose.onNodeWithText(help).assertDoesNotExist()
        compose.onNodeWithText(screenOn).assertExists()
    }
}
