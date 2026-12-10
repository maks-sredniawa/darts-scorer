package app.dartsscorer.ui.visit

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CollectionInfo
import androidx.compose.ui.semantics.CollectionItemInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.collectionInfo
import androidx.compose.ui.semantics.collectionItemInfo
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.dartsscorer.R
import app.dartsscorer.theme.Spacing
import kotlinx.coroutines.launch

/** The Photo advice as the empty state shows it: *Leave the Darts in* is the body's sentence already (D13). */
@Composable
internal fun inlineAdvice(): List<String> =
    listOf(stringResource(R.string.visit_advice_whole_board), stringResource(R.string.visit_advice_light))

@Composable
private fun sheetAdvice(): List<String> = inlineAdvice() + stringResource(R.string.visit_advice_darts_in)

/** A list of n items to TalkBack, each line its own node, the bullet never spoken. */
@Composable
internal fun PhotoAdvice(
    lines: List<String>,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.semantics { collectionInfo = CollectionInfo(rowCount = lines.size, columnCount = 1) },
        verticalArrangement = Arrangement.spacedBy(Spacing.tight),
    ) {
        lines.forEachIndexed { i, line ->
            Row {
                Text(
                    text = BULLET,
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.clearAndSetSemantics {},
                )
                Text(
                    text = line,
                    style = MaterialTheme.typography.bodyLarge,
                    modifier =
                        Modifier.weight(1f).padding(start = Spacing.tight).semantics {
                            collectionItemInfo = CollectionItemInfo(i, 1, 0, 1)
                        },
                )
            }
        }
    }
}

private const val BULLET = "•"

/** *How to take the Photo*: on the empty state from the third Visit, and on *No Board found* for good. */
@Composable
internal fun HowToButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    colors: ButtonColors = ButtonDefaults.textButtonColors(),
) {
    TextButton(onClick = onClick, modifier = modifier.heightIn(min = TOUCH_TARGET), colors = colors) {
        Text(stringResource(R.string.visit_how_to))
    }
}

/** phase-3.md §2, *The sheet*: its title takes focus on opening; [onClose] hands it back to the opener. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun HowToSheet(onClose: () -> Unit) {
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    ModalBottomSheet(
        onDismissRequest = onClose,
        sheetState = sheet,
        sheetMaxWidth = SHEET_MAX_WIDTH,
        dragHandle = { DragHandle() },
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = Spacing.base),
            verticalArrangement = Arrangement.spacedBy(Spacing.base),
        ) {
            Text(
                text = stringResource(R.string.visit_how_to),
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.semantics { heading() }.focusOnArrival(HOW_TO),
            )
            PhotoAdvice(sheetAdvice())
            Text(text = stringResource(R.string.visit_how_to_check), style = MaterialTheme.typography.bodyLarge)
            Text(
                text = stringResource(R.string.visit_how_to_more_phones),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = Spacing.base),
                horizontalArrangement = Arrangement.End,
            ) {
                TextButton(
                    onClick = { scope.launch { sheet.hide() }.invokeOnCompletion { if (!sheet.isVisible) onClose() } },
                    modifier = Modifier.heightIn(min = TOUCH_TARGET),
                ) {
                    Text(stringResource(R.string.action_close))
                }
            }
        }
    }
}

private const val HOW_TO = "how-to"

private val SHEET_MAX_WIDTH = 640.dp
