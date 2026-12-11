package app.dartsscorer.ui.visit

import androidx.compose.runtime.Composable

/** The release half of the staging send's seam: nothing is offered and nothing is sent. */
@Suppress("UNUSED_PARAMETER")
@Composable
fun DebugShare(
    visit: VisitPhase.Shown,
    origin: VisitOrigin?,
) = Unit

@Suppress("UNUSED_PARAMETER")
@Composable
fun DebugShareLeaving(shareKey: String) = Unit
