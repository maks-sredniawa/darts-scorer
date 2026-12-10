package app.dartsscorer.ui.roles

import android.text.format.DateFormat
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.dartsscorer.R
import app.dartsscorer.camera.DimSlot
import app.dartsscorer.link.LastVisit
import app.dartsscorer.link.PlayerLinkState
import app.dartsscorer.theme.DarkAppTheme
import app.dartsscorer.theme.Spacing
import app.dartsscorer.ui.appViewModelExtras
import app.dartsscorer.ui.camera.AssistiveActivity
import app.dartsscorer.ui.camera.DimmedWindow
import app.dartsscorer.ui.camera.KeepScreenOn
import app.dartsscorer.ui.camera.PairingCodeBlock
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.util.Date

private val FOCUS_OUTLINE = 2.dp
private const val DIALOG_SETTLE_MILLIS = 1_500L

/**
 * The Hub's screen (`phase-H.md` §5, *The hub's screen*): the camera role's shell without a preview,
 * full screen on the dark theme. Back leaves the app and keeps the role; only *Stop being a hub* ends it.
 */
@Composable
fun HubScreen(
    onAddCamera: () -> Unit,
    onOpenSettings: () -> Unit,
    onStop: () -> Unit,
    viewModel: HubViewModel = viewModel(factory = HubViewModel.Factory, extras = appViewModelExtras()),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val activity = LocalActivity.current
    val scope = rememberCoroutineScope()
    BackHandler { activity?.finish() }
    LifecycleStartEffect(viewModel) {
        viewModel.start()
        // The dim clock keeps running while Settings is in front, and coming back is a touch.
        viewModel.wake()
        onStopOrDispose { viewModel.stop() }
    }
    KeepScreenOn()
    DimmedWindow(state.dimmed)
    AssistiveActivity(viewModel::touched)

    val focus = remember { HubFocus() }
    val dimmedNow by rememberUpdatedState(state.dimmed)
    var heldFocus by remember { mutableStateOf<HubControl?>(null) }
    val track = { control: HubControl ->
        Modifier
            .focusRequester(focus[control])
            .onFocusChanged {
                if (it.isFocused) {
                    heldFocus = control
                } else if (heldFocus == control && !dimmedNow) {
                    heldFocus = null
                }
            }
    }
    val dimmedFocus = remember { FocusRequester() }
    var wasDimmed by remember { mutableStateOf(false) }
    LaunchedEffect(state.dimmed) {
        if (state.dimmed) {
            wasDimmed = true
            if (heldFocus != null) runCatching { dimmedFocus.requestFocus() }
        } else if (wasDimmed) {
            wasDimmed = false
            val held = heldFocus ?: return@LaunchedEffect
            withFrameNanos {}
            runCatching { focus[focusAfterWake(held, presentControls(state))].requestFocus() }
        }
    }

    val snackbar = remember { SnackbarHostState() }
    DarkAppTheme(dynamicColor = state.materialYou) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
            Box(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .onPreviewKeyEvent {
                            viewModel.touched()
                            false
                        }.pointerInput(Unit) {
                            awaitPointerEventScope {
                                while (true) {
                                    val event = awaitPointerEvent(PointerEventPass.Initial)
                                    if (event.type == PointerEventType.Press) viewModel.touched()
                                }
                            }
                        },
            ) {
                if (state.dimmed) {
                    HubDimmed(state.remoteConnected, state.slot, dimmedFocus, viewModel::wake)
                } else {
                    HubControls(
                        state,
                        viewModel,
                        track,
                        focus,
                        snackbar,
                        onAddCamera,
                        onOpenSettings,
                        onStop = {
                            scope.launch {
                                viewModel.stopBeingHub()
                                onStop()
                            }
                        },
                    )
                }
                SnackbarHost(
                    snackbar,
                    Modifier.align(Alignment.BottomCenter).windowInsetsPadding(WindowInsets.safeDrawing),
                )
            }
        }
    }
}

@Composable
private fun HubControls(
    state: HubUiState,
    viewModel: HubViewModel,
    track: (HubControl) -> Modifier,
    focus: HubFocus,
    snackbar: SnackbarHostState,
    onAddCamera: () -> Unit,
    onOpenSettings: () -> Unit,
    onStop: () -> Unit,
) {
    var focusedSwaps by remember { mutableIntStateOf(state.pairingSwaps) }
    val window = LocalWindowInfo.current
    LaunchedEffect(state.pairingSwaps) {
        if (state.pairingSwaps != focusedSwaps) {
            if (state.remotePaired == false) {
                // Unpairing is confirmed in a dialog, and TalkBack places its own focus about a second
                // after that window closes, overriding any move made before then.
                snapshotFlow { window.isWindowFocused }.first { it }
                delay(DIALOG_SETTLE_MILLIS)
            }
            runCatching { focus[HubControl.RemoteHeading].requestFocus() }
            focusedSwaps = state.pairingSwaps
        }
    }
    var cameraUnpairs by rememberSaveable { mutableIntStateOf(0) }
    var focusedUnpairs by rememberSaveable { mutableIntStateOf(cameraUnpairs) }
    val current by rememberUpdatedState(state)
    LaunchedEffect(cameraUnpairs) {
        if (cameraUnpairs != focusedUnpairs) {
            snapshotFlow { window.isWindowFocused }.first { it }
            delay(DIALOG_SETTLE_MILLIS)
            runCatching { focus[focusAfterWake(HubControl.AddCamera, presentControls(current))].requestFocus() }
            focusedUnpairs = cameraUnpairs
        }
    }
    val side = Modifier.padding(horizontal = Spacing.base)
    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .verticalScroll(rememberScrollState())
                .padding(vertical = Spacing.base),
    ) {
        Text(
            stringResource(R.string.hub_title),
            style = MaterialTheme.typography.headlineMedium,
            modifier = side.then(track(HubControl.Heading)).focusable().semantics { heading() },
        )
        HubStatus(state.remoteConnected, state.remotePaired.takeIf { state.pairingSwaps > 0 }, side)
        Spacer(Modifier.height(Spacing.base))
        when (state.remotePaired) {
            true -> PairedRemote(viewModel, track, side)
            false ->
                RemotePairing(state.code, snackbar, track)
            null -> Unit
        }
        Spacer(Modifier.height(Spacing.section))
        CameraRows(state.cameras, viewModel, track, side, onUnpaired = { cameraUnpairs++ })
        if (state.canAddCamera) {
            OutlinedButton(
                onClick = onAddCamera,
                modifier = side.fillMaxWidth().then(track(HubControl.AddCamera)),
            ) {
                Text(stringResource(R.string.mounted_camera_add))
            }
        }
        state.lastVisit?.let { LastVisitLine(it, side.padding(top = Spacing.base)) }
        Text(
            stringResource(R.string.camera_role_charger),
            style = MaterialTheme.typography.bodyMedium,
            modifier = side.padding(top = Spacing.section),
        )
        OutlinedButton(
            onClick = onStop,
            modifier = side.padding(top = Spacing.base).fillMaxWidth().then(track(HubControl.Stop)),
        ) {
            Text(stringResource(R.string.hub_stop))
        }
        TextButton(
            onClick = onOpenSettings,
            modifier = side.padding(top = Spacing.tight).then(track(HubControl.Settings)),
        ) {
            Text(stringResource(R.string.hub_settings))
        }
    }
}

/** [pairedChange] is set once pairing has changed on this screen, so the live region speaks it. */
@Composable
private fun HubStatus(
    connected: Boolean,
    pairedChange: Boolean?,
    modifier: Modifier,
) {
    val change =
        when (pairedChange) {
            true -> stringResource(R.string.hub_remote_paired)
            false -> stringResource(R.string.hub_remote_unpaired)
            null -> null
        }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.tight),
        modifier =
            modifier.padding(top = Spacing.tight).semantics(mergeDescendants = true) {
                liveRegion = LiveRegionMode.Polite
                if (change != null) stateDescription = change
            },
    ) {
        Icon(
            if (connected) {
                rememberVectorPainter(Icons.Filled.CheckCircle)
            } else {
                painterResource(R.drawable.ic_hourglass_empty)
            },
            contentDescription = null,
        )
        Text(stringResource(statusLabel(connected)), style = MaterialTheme.typography.titleMedium)
    }
}

@StringRes
private fun statusLabel(connected: Boolean): Int =
    if (connected) R.string.hub_remote_connected else R.string.hub_waiting

@Composable
private fun RemotePairing(
    code: String?,
    snackbar: SnackbarHostState,
    track: (HubControl) -> Modifier,
) {
    Text(
        stringResource(R.string.hub_add_remote),
        style = MaterialTheme.typography.titleMedium,
        modifier =
            Modifier
                .padding(horizontal = Spacing.base)
                .then(track(HubControl.RemoteHeading))
                .focusable()
                .semantics { heading() },
    )
    if (code != null) {
        PairingCodeBlock(
            code,
            snackbar,
            listOf(stringResource(R.string.hub_remote_step_1), stringResource(R.string.add_camera_step_2)),
            stringResource(R.string.hub_remote_qr_description),
            Modifier.padding(top = Spacing.tight),
        )
    }
}

@Composable
private fun PairedRemote(
    viewModel: HubViewModel,
    track: (HubControl) -> Modifier,
    modifier: Modifier,
) {
    var confirming by rememberSaveable { mutableStateOf(false) }
    DisposableEffect(confirming) {
        if (confirming) viewModel.dialog(true)
        onDispose { if (confirming) viewModel.dialog(false) }
    }
    Text(
        stringResource(R.string.hub_paired_remote),
        style = MaterialTheme.typography.titleMedium,
        modifier = modifier.then(track(HubControl.RemoteHeading)).focusable().semantics { heading() },
    )
    TextButton(
        onClick = { confirming = true },
        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
        modifier = modifier.then(track(HubControl.UnpairRemote)),
    ) {
        Text(stringResource(R.string.hub_unpair_remote))
    }
    if (confirming) {
        UnpairDialog(
            title = stringResource(R.string.hub_unpair_remote_title),
            body = stringResource(R.string.hub_unpair_remote_body),
            confirm = stringResource(R.string.camera_role_unpair),
            onConfirm = {
                confirming = false
                viewModel.unpairRemote()
            },
            onDismiss = { confirming = false },
        )
    }
}

/** One row per paired camera, a list so checkpoint D's three need no new shape. */
@Composable
private fun CameraRows(
    cameras: List<HubCameraRow>,
    viewModel: HubViewModel,
    track: (HubControl) -> Modifier,
    modifier: Modifier,
    onUnpaired: () -> Unit,
) {
    var confirming by rememberSaveable { mutableStateOf<Int?>(null) }
    DisposableEffect(confirming) {
        val open = confirming != null
        if (open) viewModel.dialog(true)
        onDispose { if (open) viewModel.dialog(false) }
    }
    for (camera in cameras) {
        val name = stringResource(R.string.hub_camera_name, camera.number)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.tight),
            modifier = modifier.fillMaxWidth(),
        ) {
            Text(
                stringResource(R.string.hub_camera_row, name, stringResource(camera.link.cameraWord())),
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.weight(1f),
            )
            val unpair = stringResource(R.string.camera_role_unpair)
            val described = stringResource(R.string.hub_unpair_camera, unpair, name)
            TextButton(
                onClick = { confirming = camera.number },
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                modifier = track(HubControl.UnpairCamera(camera.number)).semantics { contentDescription = described },
            ) {
                Text(unpair)
            }
        }
    }
    confirming?.let { number ->
        UnpairDialog(
            title = stringResource(R.string.camera_role_unpair_title),
            body = stringResource(R.string.mounted_camera_unpair_body),
            confirm = stringResource(R.string.camera_role_unpair),
            onConfirm = {
                confirming = null
                viewModel.unpairCamera(number)
                onUnpaired()
            },
            onDismiss = { confirming = null },
        )
    }
}

@StringRes
private fun PlayerLinkState.cameraWord(): Int =
    when (this) {
        PlayerLinkState.LOOKING -> R.string.hub_camera_looking
        PlayerLinkState.CONNECTED -> R.string.link_connected
        PlayerLinkState.NOT_FOUND -> R.string.hub_camera_not_found
        PlayerLinkState.PAIR_AGAIN -> R.string.link_pair_again
        PlayerLinkState.OUTDATED -> R.string.link_outdated
    }

@Composable
private fun LastVisitLine(
    last: LastVisit,
    modifier: Modifier,
) {
    val context = LocalContext.current
    val time = remember(last.at, context) { DateFormat.getTimeFormat(context).format(Date(last.at)) }
    Text(
        last.score?.let { stringResource(R.string.hub_last_visit, it, time) }
            ?: stringResource(R.string.hub_last_visit_no_board, time),
        style = MaterialTheme.typography.titleMedium,
        modifier = modifier.semantics { liveRegion = LiveRegionMode.Polite },
    )
}

@Composable
private fun UnpairDialog(
    title: String,
    body: String,
    confirm: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(body) },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
            ) {
                Text(confirm)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

/**
 * Only the status line, moving between slots against burn-in; a touch, or TalkBack's *Show the hub*,
 * brings the controls back. It takes focus when a control held it, so focus is never left on a control
 * the dim removed.
 */
@Composable
private fun HubDimmed(
    connected: Boolean,
    slot: DimSlot,
    focusRequester: FocusRequester,
    onWake: () -> Unit,
) {
    val interactions = remember { MutableInteractionSource() }
    val focused by interactions.collectIsFocusedAsState()
    val outline = MaterialTheme.colorScheme.primary
    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.scrim)
                .focusRequester(focusRequester)
                .clickable(
                    interactionSource = interactions,
                    indication = null,
                    onClickLabel = stringResource(R.string.hub_show),
                    role = Role.Button,
                    onClick = onWake,
                ).windowInsetsPadding(WindowInsets.safeDrawing)
                .then(if (focused) Modifier.border(FOCUS_OUTLINE, outline) else Modifier)
                .padding(Spacing.base),
    ) {
        Text(
            stringResource(statusLabel(connected)),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier =
                Modifier
                    .align(BiasAlignment(slot.horizontalBias, slot.verticalBias))
                    .semantics { liveRegion = LiveRegionMode.Polite },
        )
    }
}

private class HubFocus {
    private val requesters = mutableMapOf<HubControl, FocusRequester>()

    operator fun get(control: HubControl): FocusRequester = requesters.getOrPut(control) { FocusRequester() }
}
