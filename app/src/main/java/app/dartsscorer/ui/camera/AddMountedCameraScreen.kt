package app.dartsscorer.ui.camera

import android.content.ClipData
import android.content.ClipDescription
import android.content.Intent
import android.os.Build
import android.os.PersistableBundle
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.dartsscorer.R
import app.dartsscorer.link.PlayerLinkState
import app.dartsscorer.theme.Spacing
import app.dartsscorer.ui.appViewModelExtras
import app.dartsscorer.ui.common.DetailScaffold
import app.dartsscorer.ui.common.SectionHeader
import app.dartsscorer.ui.common.startActivitySafely
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.common.BitMatrix
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

private val QR_MAX = 280.dp
private const val DIALOG_SETTLE_MILLIS = 1_500L
private const val FOCUS_TRIES = 30

/** *Add a mounted camera*, on the Player's phone (`phase-G.md` §4 and its 2026-11-23 design). */
@Composable
fun AddMountedCameraScreen(
    onBack: () -> Unit,
    viewModel: AddMountedCameraViewModel =
        viewModel(factory = AddMountedCameraViewModel.Factory, extras = appViewModelExtras()),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    LifecycleStartEffect(viewModel) {
        viewModel.start()
        onStopOrDispose { viewModel.stop() }
    }
    val focus = rememberAddCameraFocus(state)
    DetailScaffold(
        title = stringResource(R.string.mounted_camera_add),
        onBack = onBack,
        snackbarHost = { SnackbarHost(snackbar) },
    ) { modifier ->
        Column(modifier.verticalScroll(rememberScrollState())) {
            if (state.onRemote) {
                Text(
                    stringResource(R.string.mounted_camera_on_hub),
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(horizontal = Spacing.base),
                )
                return@Column
            }
            if (state.paired) {
                SectionHeader(
                    modifier = Modifier.focusRequester(focus.header).focusable(),
                    text =
                        stringResource(
                            if (state.cameras.size >
                                1
                            ) {
                                R.string.add_camera_paired_cameras
                            } else {
                                R.string.add_camera_paired_header
                            },
                        ),
                )
                Text(
                    when (val number = state.justPaired) {
                        null -> ""
                        1 -> stringResource(R.string.add_camera_just_paired)
                        else -> stringResource(R.string.add_camera_just_paired_number, number)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    modifier =
                        Modifier
                            .padding(horizontal = Spacing.base)
                            .semantics { liveRegion = LiveRegionMode.Polite },
                )
                CameraRows(state.cameras, viewModel::setMain, viewModel::unpair, onPairAgain = viewModel::pairAgain)
                if (!state.full && !state.adding) {
                    OutlinedButton(
                        onClick = viewModel::addCamera,
                        modifier =
                            Modifier.fillMaxWidth().padding(horizontal = Spacing.base).focusRequester(focus.add),
                    ) { Text(stringResource(R.string.mounted_camera_add)) }
                }
            }
            if (!state.paired || state.adding) {
                LinkStatus(state, Modifier.focusRequester(focus.status).focusable())
                state.code?.let {
                    PairingCodeBlock(
                        it,
                        snackbar,
                        listOf(stringResource(R.string.add_camera_step_1), stringResource(R.string.add_camera_step_2)),
                        stringResource(R.string.add_camera_qr_description),
                    )
                }
                if (state.adding) {
                    TextButton(
                        onClick = viewModel::cancelAdding,
                        modifier = Modifier.padding(horizontal = Spacing.base),
                    ) { Text(stringResource(R.string.action_cancel)) }
                }
            }
            DebugPlayerLink(viewModel::capture)
        }
    }
}

private class AddCameraFocus {
    val status = FocusRequester()
    val add = FocusRequester()
    val header = FocusRequester()

    fun target(state: AddMountedCameraUiState): FocusRequester =
        when {
            !state.paired || state.adding -> status
            !state.full -> add
            else -> header
        }
}

/**
 * Pairing, *Add a mounted camera*, *Cancel*, *Unpair* and *Pair again* each remove the control that
 * was used, so focus goes to what replaced it rather than back to the top (`phase-H.md` §5).
 */
@Composable
private fun rememberAddCameraFocus(state: AddMountedCameraUiState): AddCameraFocus {
    val focus = remember { AddCameraFocus() }
    val window = LocalWindowInfo.current
    val current by rememberUpdatedState(state)
    var placed by rememberSaveable { mutableIntStateOf(state.focusMove.serial) }
    LaunchedEffect(state.focusMove) {
        val move = state.focusMove
        if (move.serial == placed) return@LaunchedEffect
        placed = move.serial
        if (move.afterDialog) {
            // TalkBack places its own focus about a second after a dialog's window closes.
            snapshotFlow { window.isWindowFocused }.first { it }
            delay(DIALOG_SETTLE_MILLIS)
        }
        // The store's change can reach the screen a few frames after the move that caused it.
        repeat(FOCUS_TRIES) {
            withFrameNanos {}
            if (runCatching { focus.target(current).requestFocus(FocusDirection.Enter) }.getOrDefault(false)) {
                return@LaunchedEffect
            }
        }
    }
    return focus
}

/** While a camera is being paired: waiting, or the old camera that cannot pair. */
@Composable
private fun LinkStatus(
    state: AddMountedCameraUiState,
    modifier: Modifier = Modifier,
) {
    val outdated = state.link == PlayerLinkState.OUTDATED
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.base),
        modifier =
            modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.base, vertical = Spacing.snug)
                .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
    ) {
        Icon(
            if (outdated) {
                rememberVectorPainter(
                    Icons.Filled.Warning,
                )
            } else {
                painterResource(R.drawable.ic_hourglass_empty)
            },
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            stringResource(if (outdated) R.string.link_outdated else R.string.add_camera_waiting),
            style = MaterialTheme.typography.bodyLarge,
        )
    }
}

/** The QR, its text to copy or share, and the caption: a camera's code here, a Remote's on the Hub's screen. */
@Composable
internal fun PairingCodeBlock(
    code: String,
    snackbar: SnackbarHostState,
    steps: List<String>,
    qrDescription: String,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    val copied = stringResource(R.string.add_camera_copied)
    Column(
        modifier = modifier.padding(horizontal = Spacing.base),
        verticalArrangement = Arrangement.spacedBy(Spacing.tight),
    ) {
        steps.forEach { Text(it, style = MaterialTheme.typography.bodyLarge) }
        Qr(code, qrDescription, Modifier.padding(vertical = Spacing.base))
        val label = stringResource(R.string.add_camera_copy)
        OutlinedButton(
            onClick = {
                val clip =
                    ClipData.newPlainText(label, code).apply {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            description.extras =
                                PersistableBundle().apply { putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true) }
                        }
                    }
                scope.launch {
                    clipboard.setClipEntry(ClipEntry(clip))
                    // From Android 13 the system confirms a copy itself.
                    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                        snackbar.currentSnackbarData?.dismiss()
                        snackbar.showSnackbar(copied)
                    }
                }
            },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Icon(painterResource(R.drawable.ic_content_copy), contentDescription = null)
            Text(label, Modifier.padding(start = Spacing.tight))
        }
        OutlinedButton(
            onClick = {
                val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, code)
                context.startActivitySafely(Intent.createChooser(send, null))
            },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Icon(Icons.Filled.Share, contentDescription = null)
            Text(stringResource(R.string.add_camera_share), Modifier.padding(start = Spacing.tight))
        }
        Text(
            stringResource(R.string.add_camera_caption),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = Spacing.tight),
        )
    }
}

/** Dark modules on a light ground in either theme, so every scanner reads it. */
@Composable
private fun Qr(
    code: String,
    description: String,
    modifier: Modifier = Modifier,
) {
    val matrix = remember(code) { qrMatrix(code) }
    val colors = MaterialTheme.colorScheme
    val dark = colors.surface.luminance() < 0.5f
    val ground = if (dark) colors.inverseSurface else colors.surface
    val modules = if (dark) colors.inverseOnSurface else colors.onSurface
    BoxWithConstraints(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        val side = minOf(maxWidth, QR_MAX)
        Surface(shape = MaterialTheme.shapes.medium, color = ground) {
            Box(Modifier.padding(Spacing.base)) {
                Canvas(
                    Modifier.size(side).semantics {
                        contentDescription = description
                        role = Role.Image
                    },
                ) {
                    val cell = size.width / matrix.width
                    for (y in 0 until matrix.height) {
                        for (x in 0 until matrix.width) {
                            if (matrix[x, y]) {
                                drawRect(modules, Offset(x * cell, y * cell), Size(cell + 0.5f, cell + 0.5f))
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun qrMatrix(code: String): BitMatrix =
    QRCodeWriter().encode(
        code,
        BarcodeFormat.QR_CODE,
        0,
        0,
        mapOf(EncodeHintType.MARGIN to 0, EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M),
    )
