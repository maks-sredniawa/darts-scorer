package app.dartsscorer.ui.visit

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.performClick
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.dartsscorer.R
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** phase-3.md §2, *The sheet*: focus to its title on opening, back to the button that opened it on closing. */
@RunWith(AndroidJUnit4::class)
class HowToSheetFocusTest {
    @get:Rule
    val compose = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val howTo = context.getString(R.string.visit_how_to)
    private val close = context.getString(R.string.action_close)

    private enum class Opener { EmptyState, NoBoardFound }

    @Test
    fun fromTheEmptyStateByClose() = openAndClose(Opener.EmptyState, byBack = false)

    @Test
    fun fromTheEmptyStateByBack() = openAndClose(Opener.EmptyState, byBack = true)

    @Test
    fun fromNoBoardFoundByClose() = openAndClose(Opener.NoBoardFound, byBack = false)

    @Test
    fun fromNoBoardFoundByBack() = openAndClose(Opener.NoBoardFound, byBack = true)

    private fun openAndClose(
        opener: Opener,
        byBack: Boolean,
    ) {
        var open by mutableStateOf(false)
        var focusBack by mutableStateOf(false)
        val placed = { focusBack = false }
        compose.setContent {
            Column {
                when (opener) {
                    Opener.EmptyState -> FoldedHowTo(HowToAction({ open = true }, focusBack, placed))
                    Opener.NoBoardFound ->
                        NoBoardBanner(
                            VisitPhase.NoBoard(File("missing.jpg"), 800, 600),
                            { open = true },
                            focusBack,
                            placed,
                        )
                }
            }
            if (open) {
                HowToSheet(
                    onClose = {
                        open = false
                        focusBack = true
                    },
                )
            }
        }
        compose.onNode(hasText(howTo) and hasClickAction()).performClick()
        awaitFocus(hasText(howTo) and isHeading())

        if (byBack) Espresso.pressBack() else compose.onNode(hasText(close) and hasClickAction()).performClick()
        awaitFocus(hasText(howTo) and hasClickAction())
    }

    // Window focus moves between the sheet and the screen in real time, so a fixed advance of the
    // test clock can end before the focus request has even started waiting.
    private fun awaitFocus(matcher: SemanticsMatcher) {
        compose.waitUntil(
            FOCUS_TIMEOUT_MS,
        ) { compose.onAllNodes(isFocused() and matcher).fetchSemanticsNodes().isNotEmpty() }
    }

    private companion object {
        const val FOCUS_TIMEOUT_MS = 5_000L
    }
}
