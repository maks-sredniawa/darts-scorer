package app.dartsscorer.ui.scoreboard

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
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

enum class ScoreboardNews { Connected, Disconnected, TurnedOn }

/**
 * What the Visit screen announces: the Second screen coming or going with the switch on (D8), or the
 * switch turned on from the chip, whose tap otherwise changes nothing TalkBack speaks; null otherwise.
 */
fun scoreboardNews(
    before: ScoreboardUi?,
    after: ScoreboardUi,
    shownFromChip: Boolean = false,
): ScoreboardNews? =
    when {
        before == null -> null
        shownFromChip && !before.on && after.on -> ScoreboardNews.TurnedOn
        !before.on || !after.on || before.connected == after.connected -> null
        after.connected -> ScoreboardNews.Connected
        else -> ScoreboardNews.Disconnected
    }

/**
 * The chip, one node whatever it says so focus stays on it, and the polite live region beside it, always
 * composed so the announcements have a node to speak from whether or not the chip shows (`phase-T.md` §2,
 * *When the Second screen drops*). The region is sized and clear of the chip: Compose leaves a node with
 * empty or covered bounds out of the accessibility tree, and TalkBack would never hear it.
 */
@Composable
fun ScoreboardChipLine(
    ui: ScoreboardUi,
    onOpenSettings: () -> Unit,
    onShow: () -> Unit,
) {
    var before by remember { mutableStateOf<ScoreboardUi?>(null) }
    var news by remember { mutableStateOf<ScoreboardNews?>(null) }
    var shownFromChip by remember { mutableStateOf(false) }
    LaunchedEffect(ui) {
        news = scoreboardNews(before, ui, shownFromChip)
        if (ui.on) shownFromChip = false
        before = ui
    }
    val spoken =
        when (news) {
            ScoreboardNews.Connected -> stringResource(R.string.scoreboard_connected)
            ScoreboardNews.Disconnected -> stringResource(R.string.scoreboard_disconnected)
            ScoreboardNews.TurnedOn -> stringResource(R.string.scoreboard_chip_on)
            null -> null
        }
    Row(verticalAlignment = Alignment.CenterVertically) {
        ui.chip?.let { chip ->
            val on = chip == ScoreboardChip.On
            val action: () -> Unit =
                if (on) {
                    onOpenSettings
                } else {
                    {
                        shownFromChip = true
                        onShow()
                    }
                }
            val actionLabel = if (on) stringResource(R.string.scoreboard_chip_open) else null
            AssistChip(
                onClick = action,
                label = {
                    Text(
                        stringResource(if (on) R.string.scoreboard_chip_on else R.string.scoreboard_chip_show),
                    )
                },
                modifier =
                    Modifier.semantics {
                        onClick(label = actionLabel) {
                            action()
                            true
                        }
                    },
            )
        }
        Box(
            Modifier.size(1.dp).semantics {
                liveRegion = LiveRegionMode.Polite
                if (spoken != null) contentDescription = spoken
            },
        )
    }
}
