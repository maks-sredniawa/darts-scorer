package app.dartsscorer.ui.visit

import android.content.res.Resources
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import app.dartsscorer.R
import app.dartsscorer.theme.Spacing

/**
 * Under the Photo of a Visit taken with several cameras (`phase-H.md` §5): a segment per camera with
 * its total, the check only on the one that counts, *Score with this camera* for the one shown, and
 * the lines that say what changed. Nothing while fewer than two cameras have answered.
 */
@Composable
internal fun CameraSegments(
    state: VisitUiState,
    onShow: (Int) -> Unit,
    onScoreWith: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cameras = state.cameras ?: return
    val photos = state.cameraPhotos.filter { it.phase != VisitPhase.Reading }
    val resources = LocalResources.current
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.tight)) {
        cameras.fellBackFrom?.let { main ->
            val line =
                if (cameras.mainSentNothing) {
                    R.string.visit_camera_fell_back_no_photo
                } else {
                    R.string.visit_camera_fell_back_no_board
                }
            Text(
                stringResource(line, main, cameras.counting),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive },
            )
        }
        if (photos.size < 2) return@Column
        CameraSegmentRow(photos, cameras.counting, cameras.shown, onShow)
        // After the segments in focus order; it takes no focus when it appears.
        if (cameras.shown != cameras.counting) {
            OutlinedButton(onClick = onScoreWith, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.visit_camera_score_with))
            }
            Text(
                stringResource(R.string.visit_camera_correct_first),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (cameras.switched) {
            val shown = photos.firstOrNull { it.number == cameras.shown }
            if (shown != null) {
                Text(
                    resources.showing(shown, shown.number == cameras.counting),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
        }
        if (state.camerasDisagree) {
            Text(
                stringResource(R.string.visit_cameras_disagree),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(top = Spacing.hair).semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
    }
}

/** A segment per camera with its total, the check on the one that counts; the History detail's too. */
@Composable
internal fun CameraSegmentRow(
    photos: List<CameraPhoto>,
    counting: Int,
    shown: Int,
    onShow: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val resources = LocalResources.current
    val counts = stringResource(R.string.visit_camera_counts)
    SingleChoiceSegmentedButtonRow(modifier = modifier.fillMaxWidth()) {
        photos.forEachIndexed { i, photo ->
            val isCounting = photo.number == counting
            val named = stringResource(R.string.camera_description, photo.number, resources.result(photo))
            // Added to the name rather than set as the state, which would hide the segment's selected state.
            val description = if (isCounting) "$named, $counts" else named
            SegmentedButton(
                selected = photo.number == shown,
                onClick = { onShow(photo.number) },
                enabled = photo.phase != null,
                shape = SegmentedButtonDefaults.itemShape(i, photos.size),
                icon = { if (isCounting) Icon(Icons.Filled.Check, contentDescription = null) },
                modifier = Modifier.semantics { contentDescription = description },
            ) {
                Text(
                    stringResource(R.string.camera_segment, photo.number, resources.total(photo)),
                    maxLines = 1,
                    modifier = Modifier.clearAndSetSemantics {},
                )
            }
        }
    }
}

/** What the Visit's spoken summary adds when several cameras answered. */
internal fun Resources.cameraSummary(state: VisitUiState): List<String> =
    listOfNotNull(
        getString(R.string.visit_camera_correct_first).takeUnless { state.correctable },
        getString(R.string.visit_cameras_disagree).takeIf { state.camerasDisagree },
    )

private fun Resources.total(photo: CameraPhoto): String =
    when (val phase = photo.phase) {
        is VisitPhase.Shown -> phase.darts.total.toString()
        is VisitPhase.NoBoard -> getString(R.string.visit_camera_no_board)
        else -> getString(R.string.visit_camera_no_photo)
    }

private fun Resources.result(photo: CameraPhoto): String =
    when (val phase = photo.phase) {
        is VisitPhase.Shown -> getQuantityString(R.plurals.visit_points, phase.darts.total, phase.darts.total)
        is VisitPhase.NoBoard -> getString(R.string.visit_camera_no_board)
        else -> getString(R.string.visit_camera_no_photo)
    }

internal fun Resources.showing(
    photo: CameraPhoto,
    counts: Boolean,
): String =
    getString(R.string.visit_camera_showing, photo.number, result(photo)) + " " +
        getString(if (counts) R.string.visit_camera_counts_sentence else R.string.visit_camera_not_counting_sentence)
