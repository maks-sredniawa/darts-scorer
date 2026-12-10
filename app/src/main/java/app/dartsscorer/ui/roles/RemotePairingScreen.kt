package app.dartsscorer.ui.roles

import android.Manifest
import android.view.Surface
import android.view.View
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.dartsscorer.R
import app.dartsscorer.link.PlayerLinkState
import app.dartsscorer.theme.Spacing
import app.dartsscorer.ui.appViewModelExtras
import app.dartsscorer.ui.common.DetailScaffold
import app.dartsscorer.ui.common.NoticeBanner
import app.dartsscorer.ui.common.OpenAppSettingsButton
import app.dartsscorer.ui.common.hasCameraPermission
import app.dartsscorer.ui.visit.HubChipLine
import app.dartsscorer.ui.visit.focusableInTouchMode
import app.dartsscorer.ui.visit.hubChip
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

private val SCAN_MAX = 280.dp
private const val DIALOG_SETTLE_MILLIS = 1_500L

/** The Remote's pairing screen, and its paired block once paired (`phase-H.md` §5, *Pairing a remote to a hub*). */
@Composable
fun RemotePairingScreen(
    onBack: () -> Unit,
    viewModel: RemotePairingViewModel =
        viewModel(factory = RemotePairingViewModel.Factory, extras = appViewModelExtras()),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LifecycleStartEffect(viewModel) {
        viewModel.start()
        onStopOrDispose {
            viewModel.stop()
            viewModel.stopScanning()
        }
    }
    val headingFocus = remember { FocusRequester() }
    var focusedSwaps by remember { mutableIntStateOf(state.pairingSwaps) }
    val window = LocalWindowInfo.current
    LaunchedEffect(state.pairingSwaps) {
        if (state.pairingSwaps != focusedSwaps) {
            if (state.paired == false) {
                // As on the camera screen: TalkBack places its own focus a second after the dialog closes.
                snapshotFlow { window.isWindowFocused }.first { it }
                delay(DIALOG_SETTLE_MILLIS)
            }
            runCatching { headingFocus.requestFocus() }
            focusedSwaps = state.pairingSwaps
        }
    }

    DetailScaffold(title = stringResource(R.string.settings_hub_remote), onBack = onBack) { modifier ->
        Column(modifier.verticalScroll(rememberScrollState()).padding(horizontal = Spacing.base)) {
            when (state.paired) {
                true -> PairedHub(state, viewModel, headingFocus)
                false -> PairWithHub(state, viewModel, headingFocus)
                null -> Unit
            }
        }
    }
}

@Composable
private fun PairWithHub(
    state: RemotePairingUiState,
    viewModel: RemotePairingViewModel,
    headingFocus: FocusRequester,
) {
    val context = LocalContext.current
    var denied by rememberSaveable { mutableStateOf(false) }
    var asked by remember { mutableStateOf(false) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { if (context.hasCameraPermission()) denied = false }
    val askCamera =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            denied = !granted
            asked = granted
            if (granted) viewModel.startScanning()
        }
    val scanAreaFocus = remember { FocusRequester() }
    val scanButtonFocus = remember { FocusRequester() }
    var wasScanning by remember { mutableStateOf(state.scanning) }
    val window = LocalWindowInfo.current
    LaunchedEffect(state.scanning) {
        if (state.scanning == wasScanning) return@LaunchedEffect
        wasScanning = state.scanning
        snapshotFlow { window.isWindowFocused }.first { it }
        if (asked) {
            // The permission dialog has just closed, and TalkBack places its own focus after it.
            delay(DIALOG_SETTLE_MILLIS)
            asked = false
        } else {
            withFrameNanos {}
        }
        runCatching { (if (state.scanning) scanAreaFocus else scanButtonFocus).requestFocus() }
    }

    Text(
        stringResource(R.string.remote_pair_title),
        style = MaterialTheme.typography.titleLarge,
        modifier = Modifier.focusRequester(headingFocus).focusable().semantics { heading() },
    )
    Text(
        stringResource(R.string.remote_pair_hint),
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = Spacing.tight),
    )
    if (denied) {
        NoticeBanner(
            stringResource(R.string.camera_denied_title),
            stringResource(R.string.remote_camera_denied_body),
            Modifier.padding(top = Spacing.base),
            liveRegion = LiveRegionMode.Assertive,
            action = { OpenAppSettingsButton() },
        )
    }
    if (state.scanning) {
        Scanner(viewModel, scanAreaFocus, Modifier.padding(top = Spacing.base))
        if (state.cameraFailed) {
            Text(
                stringResource(R.string.camera_role_unavailable),
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(top = Spacing.tight).semantics { liveRegion = LiveRegionMode.Assertive },
            )
        }
        TextButton(onClick = viewModel::stopScanning) { Text(stringResource(R.string.action_cancel)) }
    } else {
        Button(
            onClick = {
                if (context.hasCameraPermission()) {
                    viewModel.startScanning()
                } else {
                    asked = true
                    askCamera.launch(Manifest.permission.CAMERA)
                }
            },
            modifier =
                Modifier
                    .padding(top = Spacing.base)
                    .fillMaxWidth()
                    .focusRequester(scanButtonFocus)
                    .focusableInTouchMode(),
        ) {
            Text(stringResource(R.string.remote_scan))
        }
    }
    PasteField(state.attempt, viewModel)
    AttemptLine(state.attempt)
}

@Composable
private fun Scanner(
    viewModel: RemotePairingViewModel,
    focusRequester: FocusRequester,
    modifier: Modifier,
) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val view = LocalView.current
    val description = stringResource(R.string.remote_scan_area)
    val preview =
        remember(context) {
            PreviewView(context).apply {
                scaleType = PreviewView.ScaleType.FILL_CENTER
                implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
            }
        }
    DisposableEffect(owner, preview) {
        viewModel.showPreviewOn(preview.surfaceProvider)
        viewModel.bind(owner, view.display?.rotation ?: Surface.ROTATION_0)
        onDispose {
            viewModel.unbind()
            viewModel.showPreviewOn(null)
        }
    }
    BoxWithConstraints(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        val side = minOf(maxWidth, SCAN_MAX)
        Box(
            Modifier
                .size(side)
                .background(MaterialTheme.colorScheme.scrim, MaterialTheme.shapes.medium)
                .focusRequester(focusRequester)
                .focusable()
                .semantics {
                    contentDescription = description
                    liveRegion = LiveRegionMode.Polite
                },
        ) {
            AndroidView(factory = { preview }, modifier = Modifier.size(side))
        }
    }
}

@Composable
private fun PasteField(
    attempt: PairAttempt?,
    viewModel: RemotePairingViewModel,
) {
    val context = LocalContext.current
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    var code by rememberSaveable { mutableStateOf("") }
    val edit = { text: String ->
        code = text
        viewModel.codeChanged()
    }
    val pair = { if (viewModel.pairWithCode(code)) code = "" }
    val rejection =
        when (attempt) {
            PairAttempt.NotACode -> stringResource(R.string.camera_role_not_a_code)
            PairAttempt.CameraCode -> stringResource(R.string.remote_camera_code)
            else -> null
        }
    Row(
        modifier = Modifier.padding(top = Spacing.base),
        horizontalArrangement = Arrangement.spacedBy(Spacing.tight),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        OutlinedTextField(
            value = code,
            onValueChange = edit,
            modifier = Modifier.weight(1f).semantics { if (rejection != null) error(rejection) },
            singleLine = true,
            label = { Text(stringResource(R.string.camera_role_paste_label)) },
            isError = rejection != null,
            supportingText =
                rejection?.let { { Text(it, Modifier.semantics { liveRegion = LiveRegionMode.Assertive }) } },
            keyboardOptions =
                KeyboardOptions(
                    capitalization = KeyboardCapitalization.Characters,
                    autoCorrectEnabled = false,
                    keyboardType = KeyboardType.Ascii,
                    imeAction = ImeAction.Done,
                ),
            keyboardActions = KeyboardActions(onDone = { pair() }),
            trailingIcon = {
                IconButton(
                    onClick = {
                        scope.launch {
                            val clip = clipboard.getClipEntry()?.clipData
                            val text = clip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)
                            if (text != null) edit(text.toString())
                        }
                    },
                ) {
                    Icon(
                        painterResource(R.drawable.ic_content_paste),
                        contentDescription = stringResource(R.string.camera_role_paste),
                    )
                }
            },
        )
        Button(onClick = pair) { Text(stringResource(R.string.camera_role_pair)) }
    }
}

/** Pairing in progress politely, a failure assertively; the paste field's own rejections are its error. */
@Composable
private fun AttemptLine(attempt: PairAttempt?) {
    val words = attempt?.words() ?: return
    val failed = attempt != PairAttempt.Pairing
    Text(
        stringResource(words),
        style = MaterialTheme.typography.bodyLarge,
        color = if (failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
        modifier =
            Modifier.padding(top = Spacing.base).semantics {
                liveRegion = if (failed) LiveRegionMode.Assertive else LiveRegionMode.Polite
            },
    )
}

@StringRes
private fun PairAttempt.words(): Int? =
    when (this) {
        PairAttempt.Pairing -> R.string.remote_pairing
        PairAttempt.Refused -> R.string.remote_pair_refused
        PairAttempt.NotFound -> R.string.remote_pair_not_found
        PairAttempt.UpdateHub -> R.string.hub_update_hub
        PairAttempt.UpdateRemote -> R.string.hub_update_remote
        PairAttempt.NotACode, PairAttempt.CameraCode -> null
    }

@Composable
private fun PairedHub(
    state: RemotePairingUiState,
    viewModel: RemotePairingViewModel,
    headingFocus: FocusRequester,
) {
    var confirming by rememberSaveable { mutableStateOf(false) }
    Text(
        stringResource(R.string.remote_paired_header),
        style = MaterialTheme.typography.titleLarge,
        modifier = Modifier.focusRequester(headingFocus).focusable().semantics { heading() },
    )
    HubChipLine(hubChip(state.link, state.hub), Modifier.padding(top = Spacing.base))
    if (state.link == PlayerLinkState.PAIR_AGAIN) {
        Button(onClick = { confirming = true }, modifier = Modifier.padding(top = Spacing.base).fillMaxWidth()) {
            Text(stringResource(R.string.link_pair_again))
        }
    } else {
        TextButton(
            onClick = { confirming = true },
            colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
            modifier = Modifier.padding(top = Spacing.tight),
        ) {
            Text(stringResource(R.string.camera_role_unpair))
        }
    }
    if (confirming) {
        AlertDialog(
            onDismissRequest = { confirming = false },
            title = { Text(stringResource(R.string.remote_unpair_title)) },
            text = { Text(stringResource(R.string.remote_unpair_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirming = false
                        viewModel.unpair()
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                ) {
                    Text(stringResource(R.string.camera_role_unpair))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirming = false }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }
}
