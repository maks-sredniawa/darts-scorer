package app.dartsscorer.ui.camera

import androidx.camera.core.ExposureState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import app.dartsscorer.R
import app.dartsscorer.theme.Spacing

/** R9's exposure compensation stepper (`phase-G.md` §3), one step of the camera's own size at a time. */
@Composable
fun DebugExposure(
    bound: Boolean,
    exposure: () -> ExposureState?,
    index: Int,
    setIndex: (Int) -> Unit,
) {
    val state = remember(bound) { exposure() }?.takeIf { it.isExposureCompensationSupported } ?: return
    val range = state.exposureCompensationRange
    val step = state.exposureCompensationStep.toFloat()
    val move = { by: Int -> setIndex((index + by).coerceIn(range.lower, range.upper)) }
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = Spacing.tight),
        horizontalArrangement = Arrangement.spacedBy(Spacing.tight),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        OutlinedButton(onClick = { move(-1) }, enabled = index > range.lower) {
            Text(stringResource(R.string.debug_exposure_down))
        }
        Text(
            stringResource(R.string.debug_exposure, "%+.2f".format(index * step)),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
        )
        OutlinedButton(onClick = { move(1) }, enabled = index < range.upper) {
            Text(stringResource(R.string.debug_exposure_up))
        }
    }
}
