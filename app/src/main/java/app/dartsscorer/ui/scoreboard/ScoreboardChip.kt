package app.dartsscorer.ui.scoreboard

import androidx.compose.foundation.layout.Box
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import app.dartsscorer.R

/** The Scoreboard as the Visit screen sees it: the switch and whether a Second screen is connected. */
data class ScoreboardUi(
    val on: Boolean = false,
    val connected: Boolean = false,
) {
    val chip: ScoreboardChip? get() = scoreboardChip(on, connected)
}

enum class ScoreboardChip { On, Show }

/** `phase-T.md` D9: a chip only while a Second screen is connected, so a phone without one is never nagged. */
fun scoreboardChip(
    switchOn: Boolean,
    connected: Boolean,
): ScoreboardChip? =
    when {
        !connected -> null
        switchOn -> ScoreboardChip.On
        else -> ScoreboardChip.Show
    }

enum class ScoreboardNews { Connected, Disconnected }

/** What the Visit screen announces when the Second screen comes or goes with the switch on (D8); null otherwise. */
fun scoreboardNews(
    before: ScoreboardUi?,
    after: ScoreboardUi,
): ScoreboardNews? =
    when {
        before == null || !before.on || !after.on || before.connected == after.connected -> null
        after.connected -> ScoreboardNews.Connected
        else -> ScoreboardNews.Disconnected
    }

/**
 * The chip, and the polite live region that is always composed so the two announcements have a node
 * to speak from whether or not the chip shows (`phase-T.md` §2, *When the Second screen drops*).
 */
@Composable
fun ScoreboardChipLine(
    ui: ScoreboardUi,
    onOpenSettings: () -> Unit,
    onShow: () -> Unit,
) {
    var before by remember { mutableStateOf<ScoreboardUi?>(null) }
    var news by remember { mutableStateOf<ScoreboardNews?>(null) }
    LaunchedEffect(ui) {
        news = scoreboardNews(before, ui)
        before = ui
    }
    val spoken =
        when (news) {
            ScoreboardNews.Connected -> stringResource(R.string.scoreboard_connected)
            ScoreboardNews.Disconnected -> stringResource(R.string.scoreboard_disconnected)
            null -> null
        }
    Box(
        Modifier.semantics {
            liveRegion = LiveRegionMode.Polite
            if (spoken != null) contentDescription = spoken
        },
    )
    when (ui.chip) {
        ScoreboardChip.On -> {
            val openLabel = stringResource(R.string.scoreboard_chip_open)
            AssistChip(
                onClick = onOpenSettings,
                label = { Text(stringResource(R.string.scoreboard_chip_on)) },
                modifier =
                    Modifier.semantics {
                        onClick(label = openLabel) {
                            onOpenSettings()
                            true
                        }
                    },
            )
        }
        ScoreboardChip.Show ->
            AssistChip(
                onClick = onShow,
                label = { Text(stringResource(R.string.scoreboard_chip_show)) },
            )
        null -> Unit
    }
}
