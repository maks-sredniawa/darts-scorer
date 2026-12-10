package app.dartsscorer.ui.history

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.dartsscorer.R
import app.dartsscorer.theme.Spacing
import app.dartsscorer.ui.appViewModelExtras
import app.dartsscorer.ui.common.DetailScaffold
import app.dartsscorer.ui.visit.BoardPhoto
import app.dartsscorer.ui.visit.CameraSegmentRow
import app.dartsscorer.ui.visit.VisitPhase
import app.dartsscorer.ui.visit.WholePhoto
import app.dartsscorer.ui.visit.chipText
import app.dartsscorer.ui.visit.showing
import app.dartsscorer.ui.visit.summary
import app.dartsscorer.ui.visit.total
import java.io.File
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** One Visit from History, read-only but for *Delete Visit* (`phase-H.md` §5). */
@Composable
fun HistoryVisitScreen(
    visitId: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: HistoryVisitViewModel =
        viewModel(key = visitId, factory = HistoryVisitViewModel.factory(visitId), extras = appViewModelExtras()),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LifecycleStartEffect(viewModel) {
        viewModel.start()
        onStopOrDispose { viewModel.stop() }
    }
    LaunchedEffect(state.deleted) { if (state.deleted) onBack() }
    val item = state.item
    val title =
        item?.let {
            "${it.day().format(
                DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(LocalConfiguration.current.locales[0]),
            )}, ${LocalContext.current.timeOf(it)}"
        }
            ?: stringResource(R.string.tab_history)
    DetailScaffold(title = title, onBack = onBack, modifier = modifier) { content ->
        if (item == null) return@DetailScaffold
        Column(
            modifier = content.verticalScroll(rememberScrollState()).padding(Spacing.base),
            verticalArrangement = Arrangement.spacedBy(Spacing.base),
        ) {
            val photo = state.photo
            when (photo) {
                HistoryPhotoState.Loading ->
                    Box(Modifier.fillMaxWidth().aspectRatio(4f / 3), contentAlignment = Alignment.Center) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(Spacing.base),
                        ) {
                            CircularProgressIndicator()
                            Text(
                                stringResource(R.string.history_photo_fetching),
                                style = MaterialTheme.typography.bodyLarge,
                                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                            )
                        }
                    }
                HistoryPhotoState.NotKept -> PhotoPlaceholder(stringResource(R.string.history_photo_not_kept))
                HistoryPhotoState.HubNotFound -> PhotoPlaceholder(stringResource(R.string.history_hub_not_found))
                is HistoryPhotoState.Shown ->
                    when (val shown = photo.shown) {
                        is VisitPhase.Scored ->
                            BoardPhoto(shown, onOpenDart = {}, onSpot = {}, onMoveDart = {
                                _,
                                _,
                                ->
                            }, beside = false)
                        is VisitPhase.Entered -> WholePhoto(shown.photo, shown.width, shown.height, beside = false)
                    }
            }
            val cameras = state.cameras
            cameras?.let { HistorySegments(it, viewModel::showCamera) }
            val counts = cameras == null || cameras.shown == cameras.counting
            val shown =
                (photo as? HistoryPhotoState.Shown)?.shown
                    ?: cameras?.takeUnless { counts }?.let { c ->
                        c.photos.firstOrNull { it.number == c.shown }?.phase as? VisitPhase.Shown
                    }
                    ?: VisitPhase.Entered(File(""), 1, 1, if (counts) item.visit.darts.shown() else emptyList())
            Details(item, shown, counts)
            DeleteVisit(deleting = state.deleting, failed = state.deleteFailed, onDelete = viewModel::delete)
        }
    }
}

@Composable
private fun HistorySegments(
    cameras: HistoryCameras,
    onShow: (Int) -> Unit,
) {
    val resources = LocalResources.current
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.tight)) {
        CameraSegmentRow(cameras.photos, cameras.counting, cameras.shown, onShow)
        val shown = cameras.photos.firstOrNull { it.number == cameras.shown }
        if (cameras.switched && shown != null) {
            Text(
                resources.showing(shown, shown.number == cameras.counting),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
    }
}

@Composable
private fun PhotoPlaceholder(text: String) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth().aspectRatio(4f / 3),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(Spacing.base).semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
    }
}

@Composable
private fun Details(
    item: HistoryItem,
    shown: VisitPhase.Shown,
    counts: Boolean,
) {
    val resources = LocalResources.current
    val tag =
        if (counts) {
            item.tag()?.let { stringResource(it) }
        } else {
            stringResource(R.string.visit_camera_not_counting_sentence)
        }
    val spoken =
        listOfNotNull(
            resources.summary(shown),
            tag?.let { if (counts) resources.getString(R.string.history_row_tag, it) else it },
        ).joinToString(" ")
    Column(Modifier.semantics(mergeDescendants = true) { heading() }.semantics { contentDescription = spoken }) {
        Text(
            stringResource(R.string.visit_score_label),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(shown.darts.total.toString(), style = MaterialTheme.typography.displayLarge)
        tag?.let {
            Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(Spacing.tight),
        verticalArrangement = Arrangement.spacedBy(Spacing.tight),
    ) {
        shown.darts.forEach { dart ->
            Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = MaterialTheme.shapes.small) {
                Text(
                    resources.chipText(dart),
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(horizontal = Spacing.snug, vertical = Spacing.tight),
                )
            }
        }
    }
}

@Composable
private fun DeleteVisit(
    deleting: Boolean,
    failed: Boolean,
    onDelete: () -> Unit,
) {
    var confirming by rememberSaveable { mutableStateOf(false) }
    OutlinedButton(
        onClick = { confirming = true },
        enabled = !deleting,
        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
    ) { Text(stringResource(R.string.history_delete_visit)) }
    if (failed) {
        Text(
            stringResource(R.string.history_delete_failed),
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive },
        )
    }
    if (confirming) {
        AlertDialog(
            onDismissRequest = { confirming = false },
            title = { Text(stringResource(R.string.history_delete_confirm_title)) },
            text = { Text(stringResource(R.string.history_delete_confirm_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirming = false
                        onDelete()
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                ) { Text(stringResource(R.string.history_delete_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { confirming = false }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }
}
