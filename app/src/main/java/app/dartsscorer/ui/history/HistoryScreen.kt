package app.dartsscorer.ui.history

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.dartsscorer.R
import app.dartsscorer.link.PlayerLinkState
import app.dartsscorer.theme.Spacing
import app.dartsscorer.ui.appViewModelExtras
import app.dartsscorer.ui.common.DetailScaffold
import app.dartsscorer.ui.visit.TOUCH_TARGET
import app.dartsscorer.ui.visit.total
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** A Remote's History (`phase-H.md` §5): the Hub's Visits by day, newest first, with the ones waiting here. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HistoryScreen(
    onOpenVisit: (String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: HistoryViewModel = viewModel(factory = HistoryViewModel.Factory, extras = appViewModelExtras()),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LifecycleStartEffect(viewModel) {
        viewModel.start()
        onStopOrDispose { viewModel.stop() }
    }
    DetailScaffold(title = stringResource(R.string.tab_history), onBack = null, modifier = modifier) { content ->
        val pages = state.pages
        when {
            state.items.isNotEmpty() -> VisitList(state, onOpenVisit, viewModel::more, viewModel::retry, content)
            pages.loaded && !pages.failed -> Message(stringResource(R.string.history_empty), null, content)
            state.link in NO_HUB ->
                Message(
                    stringResource(R.string.history_hub_not_found),
                    stringResource(R.string.history_hub_hint),
                    content,
                )
            pages.failed ->
                Message(
                    stringResource(R.string.history_load_failed),
                    null,
                    content,
                    onRetry = viewModel::retry,
                )
            else -> Looking(content)
        }
    }
}

private val NO_HUB = setOf(PlayerLinkState.NOT_FOUND, PlayerLinkState.PAIR_AGAIN, PlayerLinkState.OUTDATED)

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun VisitList(
    state: HistoryUiState,
    onOpenVisit: (String) -> Unit,
    onMore: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier,
) {
    val locale = LocalConfiguration.current.locales[0]
    val dayFormat = remember(locale) { DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(locale) }
    val days = remember(state.items) { state.items.groupBy { it.day() } }
    val list = rememberLazyListState()
    val atEnd by remember {
        derivedStateOf {
            list.layoutInfo.visibleItemsInfo
                .lastOrNull()
                ?.index ==
                list.layoutInfo.totalItemsCount - 1
        }
    }
    LaunchedEffect(atEnd, state.items.size) { if (atEnd && state.pages.loaded) onMore() }
    Column(modifier.fillMaxSize()) {
        // Above the list rather than in it, so a list already scrolled cannot hide it.
        if (state.link in NO_HUB) {
            Text(
                stringResource(R.string.history_hub_not_found),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(Spacing.base).semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
        Days(days, dayFormat, list, onOpenVisit, Modifier.weight(1f))
        // Below the list rather than in it, so it is on screen, and announced, wherever the list is scrolled.
        if (state.pages.failed) {
            Row(
                Modifier.padding(horizontal = Spacing.base).semantics { liveRegion = LiveRegionMode.Polite },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(stringResource(R.string.history_load_failed), modifier = Modifier.weight(1f))
                TextButton(onClick = onRetry) { Text(stringResource(R.string.visit_camera_try_again)) }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Days(
    days: Map<LocalDate, List<HistoryItem>>,
    dayFormat: DateTimeFormatter,
    list: LazyListState,
    onOpenVisit: (String) -> Unit,
    modifier: Modifier,
) {
    LazyColumn(state = list, modifier = modifier.fillMaxWidth()) {
        days.forEach { (day, items) ->
            stickyHeader(key = "day-$day") {
                Text(
                    day.format(dayFormat),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surface)
                            .padding(horizontal = Spacing.base, vertical = Spacing.tight)
                            .semantics { heading() },
                )
            }
            items(items, key = { it.visit.visitId }) { item -> VisitRow(item) { onOpenVisit(item.visit.visitId) } }
        }
    }
}

@Composable
private fun VisitRow(
    item: HistoryItem,
    onOpen: () -> Unit,
) {
    val resources = LocalResources.current
    val time = LocalContext.current.timeOf(item)
    val darts = item.visit.darts.shown()
    val description = resources.rowDescription(item, time)
    Row(
        horizontalArrangement = Arrangement.spacedBy(Spacing.base),
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = TOUCH_TARGET)
                .clickable(onClick = onOpen)
                .clearAndSetSemantics {
                    contentDescription = description
                    role = Role.Button
                    onClick { onOpen().let { true } }
                }.padding(horizontal = Spacing.base, vertical = Spacing.tight),
    ) {
        Text(time, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(darts.total.toString(), style = MaterialTheme.typography.titleLarge)
        Column(modifier = Modifier.weight(1f)) {
            if (darts.isNotEmpty()) Text(resources.shortDarts(darts), style = MaterialTheme.typography.bodyLarge)
            item.tag()?.let {
                Text(
                    stringResource(it),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun Message(
    text: String,
    hint: String?,
    modifier: Modifier,
    onRetry: (() -> Unit)? = null,
) {
    Column(
        modifier = modifier.fillMaxSize().padding(Spacing.block),
        verticalArrangement = Arrangement.spacedBy(Spacing.base, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text,
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
        hint?.let {
            Text(
                it,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
        onRetry?.let { TextButton(onClick = it) { Text(stringResource(R.string.visit_camera_try_again)) } }
    }
}

@Composable
private fun Looking(modifier: Modifier) {
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Spacing.base),
        ) {
            CircularProgressIndicator()
            Text(
                stringResource(R.string.history_looking),
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
    }
}
