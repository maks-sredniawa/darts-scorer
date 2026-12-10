package app.dartsscorer.ui.roles

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import app.dartsscorer.R
import app.dartsscorer.theme.Spacing
import app.dartsscorer.ui.common.DetailScaffold
import app.dartsscorer.ui.common.LinkRow
import app.dartsscorer.ui.common.LinkTarget

/** Settings' *Hub and remote* on a phone with neither role: which of the two this one is (`phase-H.md` §5). */
@Composable
fun HubAndRemoteScreen(
    onBack: () -> Unit,
    onUseAsHub: () -> Unit,
    onUseAsRemote: () -> Unit,
) {
    DetailScaffold(title = stringResource(R.string.settings_hub_remote), onBack = onBack) { modifier ->
        Column(modifier.verticalScroll(rememberScrollState())) {
            Text(
                stringResource(R.string.hub_remote_intro),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = Spacing.base),
            )
            Spacer(Modifier.height(Spacing.section))
            LinkRow(
                title = stringResource(R.string.hub_remote_use_hub),
                subtitle = stringResource(R.string.hub_remote_use_hub_hint),
                target = LinkTarget.Inside,
                onClick = onUseAsHub,
            )
            LinkRow(
                title = stringResource(R.string.hub_remote_use_remote),
                subtitle = stringResource(R.string.hub_remote_use_remote_hint),
                target = LinkTarget.Inside,
                onClick = onUseAsRemote,
            )
        }
    }
}
