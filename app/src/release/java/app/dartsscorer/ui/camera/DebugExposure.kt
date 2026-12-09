package app.dartsscorer.ui.camera

import androidx.camera.core.ExposureState
import androidx.compose.runtime.Composable

/** The release half of the exposure stepper seam: nothing. */
@Suppress("UNUSED_PARAMETER")
@Composable
fun DebugExposure(
    bound: Boolean,
    exposure: () -> ExposureState?,
    index: Int,
    setIndex: (Int) -> Unit,
) = Unit
