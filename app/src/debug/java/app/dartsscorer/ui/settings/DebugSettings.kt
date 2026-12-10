package app.dartsscorer.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import app.dartsscorer.R
import app.dartsscorer.link.LinkDebug
import app.dartsscorer.scoring.LiteRtModel
import app.dartsscorer.scoring.READ_THREAD_CHOICES
import app.dartsscorer.scoring.SecondPass
import app.dartsscorer.scoring.readThreads
import app.dartsscorer.scoring.secondPass
import app.dartsscorer.scoring.setReadThreads
import app.dartsscorer.scoring.setSecondPass
import app.dartsscorer.theme.Spacing
import app.dartsscorer.ui.camera.parseLinkTarget
import app.dartsscorer.ui.common.SectionHeader
import app.dartsscorer.ui.scoreboard.ScoreboardDebug
import app.dartsscorer.ui.visit.markedVisits
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The developer-only section of Settings. **This file exists only in the debug source set** — see
 * the release half for why that is a source set and not a `BuildConfig.DEBUG` branch.
 */
@Composable
fun DebugSettings() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val threadsFlow = remember(context) { readThreads(context) }
    val threads by threadsFlow.collectAsState(initial = LiteRtModel.DEFAULT_THREADS)
    val passFlow = remember(context) { secondPass(context) }
    val pass by passFlow.collectAsState(initial = SecondPass.Routed)
    val marked by produceState(0, context) { value = withContext(Dispatchers.IO) { markedVisits(context) } }
    SectionHeader(stringResource(R.string.debug_settings))
    Column(
        modifier = Modifier.padding(horizontal = Spacing.base).semantics { isTraversalGroup = true },
    ) {
        Text(
            stringResource(R.string.debug_read_threads),
            modifier = Modifier.semantics { heading() },
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(Spacing.tight),
            modifier = Modifier.selectableGroup(),
        ) {
            for (choice in READ_THREAD_CHOICES) {
                val description = pluralStringResource(R.plurals.debug_read_threads_choice, choice, choice)
                FilterChip(
                    selected = threads == choice,
                    onClick = { scope.launch { setReadThreads(context, choice) } },
                    label = { Text("$choice") },
                    modifier = Modifier.semantics { contentDescription = description },
                )
            }
        }
        Text(
            stringResource(R.string.debug_second_pass),
            modifier = Modifier.padding(top = Spacing.base).semantics { heading() },
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(Spacing.tight),
            modifier = Modifier.selectableGroup(),
        ) {
            for (choice in SecondPass.entries) {
                FilterChip(
                    selected = pass == choice,
                    onClick = { scope.launch { setSecondPass(context, choice) } },
                    label = {
                        Text(
                            stringResource(
                                when (choice) {
                                    SecondPass.Routed -> R.string.debug_second_pass_routed
                                    SecondPass.WholeDarts -> R.string.debug_second_pass_whole_darts
                                    SecondPass.Points -> R.string.debug_second_pass_points
                                },
                            ),
                        )
                    },
                )
            }
        }
        Text(
            pluralStringResource(R.plurals.debug_marked_visits, marked, marked),
            modifier = Modifier.padding(top = Spacing.base),
        )
        DebugHubAddress()
        ScoreboardDebug.Settings()
    }
}

/** A Remote's Hub at an address instead of NSD, for emulators a multicast cannot reach (`phase-H.md` §2). */
@Composable
private fun DebugHubAddress() {
    val scope = rememberCoroutineScope()
    val target by LinkDebug.hubTarget.collectAsState()
    var address by rememberSaveable { mutableStateOf(target?.let { "${it.hostString}:${it.port}" } ?: "") }
    Row(
        modifier = Modifier.padding(top = Spacing.base),
        horizontalArrangement = Arrangement.spacedBy(Spacing.tight),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        OutlinedTextField(
            value = address,
            onValueChange = { address = it },
            label = { Text(stringResource(R.string.debug_hub_address)) },
            singleLine = true,
            modifier = Modifier.weight(1f),
        )
        OutlinedButton(
            onClick = {
                scope.launch {
                    LinkDebug.hubTarget.value =
                        withContext(Dispatchers.IO) { parseLinkTarget(address) }
                }
            },
        ) { Text(stringResource(R.string.debug_link_address_use)) }
    }
}
