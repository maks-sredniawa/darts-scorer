package app.dartsscorer.ui.visit

import android.Manifest
import android.content.ActivityNotFoundException
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.dartsscorer.R
import app.dartsscorer.theme.Spacing
import app.dartsscorer.ui.appViewModelExtras
import app.dartsscorer.ui.common.NoticeBanner
import app.dartsscorer.ui.common.OpenAppSettingsButton
import app.dartsscorer.ui.common.hasCameraPermission
import app.dartsscorer.ui.common.isShortWindow
import app.dartsscorer.ui.scoreboard.ScoreboardChipLine

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VisitScreen(
    onOpenSupport: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: VisitViewModel =
        viewModel(factory = VisitViewModel.Factory, extras = appViewModelExtras()),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { viewModel.keepShown() }
    LifecycleStartEffect(viewModel) {
        viewModel.startLink()
        onStopOrDispose { viewModel.stopLink() }
    }

    val camera =
        rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { taken ->
            if (taken) visitArrived()
            viewModel.cameraReturned(taken)
        }
    val picker =
        rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
            if (uri != null) visitArrived()
            viewModel.photoChosen(uri?.toString())
        }
    val openCamera = {
        try {
            camera.launch(viewModel.cameraTarget().toUri())
        } catch (e: ActivityNotFoundException) {
            viewModel.cameraUnavailable()
        }
    }
    // Declaring CAMERA for the Mounted camera makes the system camera intent need it too (phase-G.md D5).
    val askCamera =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            viewModel.cameraPermissionAnswered(granted)
            if (granted) openCamera()
        }
    val context = LocalContext.current
    val activity = LocalActivity.current
    val takePhoto = {
        if (context.hasCameraPermission()) {
            openCamera()
        } else {
            val explain =
                activity?.let {
                    ActivityCompat.shouldShowRequestPermissionRationale(it, Manifest.permission.CAMERA)
                } ?: false
            viewModel.cameraNotAllowed(explain)
        }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { if (context.hasCameraPermission()) viewModel.cameraAllowed() }
    if (state.cameraRationale) {
        CameraRationale(
            onContinue = {
                viewModel.cameraRationaleClosed()
                askCamera.launch(Manifest.permission.CAMERA)
            },
            onDismiss = viewModel::cameraRationaleClosed,
        )
    }
    val choosePhoto = {
        try {
            picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        } catch (e: ActivityNotFoundException) {
            viewModel.photoChosen(null)
        }
    }

    val snackbar = remember { SnackbarHostState() }
    val density = LocalDensity.current
    var snackbarHeight by remember { mutableStateOf(0.dp) }
    val resources = LocalResources.current
    val removedMessage =
        state.removed?.let {
            stringResource(R.string.visit_removed, it.number, resources.spokenName(it.score))
        }
    val undo = stringResource(R.string.visit_undo)
    // No timer to adjust (WCAG 2.2.1): the snackbar stays until Undo, its dismiss action or the
    // Visit's next change, which clears `removed` and so cancels this effect.
    LaunchedEffect(state.removed) {
        if (removedMessage == null) return@LaunchedEffect
        val result =
            snackbar.showSnackbar(
                removedMessage,
                actionLabel = undo,
                withDismissAction = true,
                duration = SnackbarDuration.Indefinite,
            )
        if (result == SnackbarResult.ActionPerformed) viewModel.undoRemove() else viewModel.removalSettled()
    }

    val phase = state.phase
    LaunchedEffect(phase) {
        if (phase is VisitPhase.Shown || phase is VisitPhase.NoBoard) {
            withFrameNanos {}
            visitDrawn()
        }
    }
    // With several cameras, the one on screen may not be the one that counts (phase-H.md §5).
    val shown = state.shownPhase
    val photo: (@Composable (beside: Boolean) -> Unit)? =
        when (shown) {
            is VisitPhase.Scored -> { beside ->
                BoardPhoto(
                    shown,
                    viewModel::openDart,
                    viewModel::addDartAt,
                    viewModel::moveDart,
                    beside,
                    onRingHeld = viewModel::ringHeld,
                )
            }
            is VisitPhase.NoBoard -> { beside -> WholePhoto(shown.photo, shown.width, shown.height, beside) }
            is VisitPhase.Entered -> { beside -> WholePhoto(shown.photo, shown.width, shown.height, beside) }
            else -> null
        }
    // Beside the Photo in a short window the title would only take height from it; the rail's
    // selected tab already says where the player is.
    val photoBeside = photo != null && isShortWindow()
    val emptyBeside = phase == VisitPhase.Empty && isShortWindow()
    // Latched while the empty state is shown, so the advice never folds under the player's eyes (phase-3.md §2).
    val emptyVisits = remember(phase == VisitPhase.Empty, state.visitsScored != null) { state.visitsScored }
    val adviceInFull = emptyVisits?.let(FirstRun::adviceInFull)
    val sampleOffered = emptyVisits?.let(FirstRun::sampleOffered) == true
    val howToFocus = state.focus == VisitFocus.HowTo
    Scaffold(
        modifier = modifier,
        topBar = { if (!photoBeside) TopAppBar(title = { Text(stringResource(R.string.tab_visit)) }) },
        // The snackbar has no timer, so the screen makes room for it rather than hide the buttons under it.
        snackbarHost = {
            SnackbarHost(snackbar, Modifier.onSizeChanged { snackbarHeight = with(density) { it.height.toDp() } })
        },
    ) { insets ->
        val notice: @Composable () -> Unit = { Notice(state.notice) }
        val noBoard: @Composable (VisitPhase.NoBoard) -> Unit = {
            NoBoardBanner(it, viewModel::openHowTo, howToFocus, viewModel::focusPlaced)
        }
        val segments: @Composable () -> Unit = {
            CameraSegments(
                state,
                viewModel::showCamera,
                viewModel::scoreWithShown,
                Modifier.padding(top = Spacing.base),
            )
        }
        val details: @Composable ColumnScope.() -> Unit = {
            when (shown) {
                VisitPhase.Empty ->
                    EmptyVisit(
                        state.showTipAsk,
                        viewModel::answerTipAsk,
                        onOpenSupport,
                        adviceInFull == true,
                    )
                VisitPhase.Reading -> ReadingPhoto(state.focus == VisitFocus.Reading, viewModel::focusPlaced)
                is VisitPhase.NoBoard -> noBoard(shown)
                is VisitPhase.Shown -> {
                    ShownDetails(
                        shown,
                        state.readHere,
                        state.checkEach,
                        state.sample,
                        state.focus,
                        onOpenDart = viewModel::openDart,
                        onRemoveDart = viewModel::removeDart,
                        onAddDart = viewModel::addDart,
                        onFocusPlaced = viewModel::focusPlaced,
                        correctable = state.correctable,
                        extraSummary = resources.cameraSummary(state),
                        arrival = state.cameras?.arrival ?: shown.photo,
                    )
                    if (state.correctable) DebugShare(shown, state.origin)
                }
            }
        }
        val mounted = state.camera?.let { MountedAction(it, viewModel::takeWithMountedCamera) }
        val scoreboard: @Composable () -> Unit = {
            Box(Modifier.padding(horizontal = Spacing.base)) {
                ScoreboardChipLine(state.scoreboard, onOpenSettings, viewModel::showScoreboard)
            }
        }
        val actions: @Composable () -> Unit = {
            when (phase) {
                VisitPhase.Empty ->
                    Actions(
                        stringResource(R.string.visit_take_photo),
                        takePhoto,
                        choosePhoto,
                        mounted,
                        howTo =
                            if (adviceInFull ==
                                false
                            ) {
                                HowToAction(viewModel::openHowTo, howToFocus, viewModel::focusPlaced)
                            } else {
                                null
                            },
                        onTrySample = if (sampleOffered) viewModel::trySample else null,
                    )
                VisitPhase.Reading -> Unit
                is VisitPhase.NoBoard ->
                    Actions(
                        stringResource(R.string.visit_take_another),
                        takePhoto,
                        choosePhoto,
                        mounted,
                        EnterScoreAction(
                            viewModel::addDart,
                            state.focus == VisitFocus.EnterScore,
                            viewModel::focusPlaced,
                        ).takeIf { state.correctable },
                    )
                // With a Mounted camera paired, Next Visit would be a guess at which camera: the
                // player taps the one they want (phase-G.md §5). After the Sample no Visit was scored.
                is VisitPhase.Shown ->
                    Actions(
                        stringResource(
                            if (mounted?.takes == true ||
                                state.sample
                            ) {
                                R.string.visit_take_photo
                            } else {
                                R.string.visit_next
                            },
                        ),
                        takePhoto,
                        choosePhoto,
                        mounted,
                    )
            }
        }
        if (photo != null && photoBeside) {
            Row(modifier = Modifier.fillMaxSize().padding(insets)) {
                Box(modifier = Modifier.fillMaxHeight().padding(Spacing.base), contentAlignment = Alignment.Center) {
                    photo(true)
                }
                Column(modifier = Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState())) {
                    notice()
                    Column(modifier = Modifier.fillMaxWidth().padding(Spacing.base)) {
                        segments()
                        details()
                    }
                    Spacer(Modifier.weight(1f))
                    scoreboard()
                    actions()
                    Spacer(Modifier.height(snackbarHeight))
                }
            }
        } else if (emptyBeside) {
            // phase-3.md D14: one column would put the advice and the buttons below the fold.
            Row(modifier = Modifier.fillMaxSize().padding(insets)) {
                Column(modifier = Modifier.weight(2f).fillMaxHeight().verticalScroll(rememberScrollState())) {
                    notice()
                    Column(modifier = Modifier.fillMaxWidth().padding(Spacing.base), content = details)
                }
                Column(modifier = Modifier.weight(3f).fillMaxHeight().verticalScroll(rememberScrollState())) {
                    Spacer(Modifier.weight(1f))
                    scoreboard()
                    actions()
                    Spacer(Modifier.height(snackbarHeight))
                }
            }
        } else {
            // fillMaxSize's minimum height reaches the scrolled Column, so the Spacer's weight keeps the
            // buttons at the bottom whenever everything fits, and everything scrolls when it does not.
            Column(modifier = Modifier.fillMaxSize().padding(insets).verticalScroll(rememberScrollState())) {
                notice()
                Column(modifier = Modifier.fillMaxWidth().padding(Spacing.base)) {
                    if (shown is VisitPhase.NoBoard) noBoard(shown)
                    if (photo != null) {
                        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { photo(false) }
                    }
                    segments()
                    if (shown !is VisitPhase.NoBoard) {
                        Column(
                            modifier = if (photo != null) Modifier.padding(top = Spacing.base) else Modifier,
                            content = details,
                        )
                    }
                }
                Spacer(Modifier.weight(1f))
                scoreboard()
                actions()
                Spacer(Modifier.height(snackbarHeight))
            }
        }
    }

    if (state.howToSheetOpen) HowToSheet(onClose = viewModel::closeHowTo)

    state.shareKey?.let { DebugShareLeaving(it) }

    state.keypad?.let { keypad ->
        KeypadSheet(
            keypad,
            onRing = viewModel::pickRing,
            onNumber = viewModel::pickNumber,
            onBullOrMiss = viewModel::pickBullOrMiss,
            onDone = viewModel::commitKeypad,
            onRemove = viewModel::removeDart,
            onBackToReading = viewModel::backToReading,
            onDismiss = viewModel::dismissKeypad,
        )
    }
}

@Composable
private fun Notice(notice: VisitNotice?) {
    val spacing = Modifier.padding(start = Spacing.base, end = Spacing.base, top = Spacing.base)
    when (notice) {
        VisitNotice.NoCamera ->
            NoticeBanner(
                stringResource(R.string.visit_no_camera_title),
                stringResource(R.string.visit_no_camera_body),
                spacing,
            )
        VisitNotice.CameraDenied ->
            NoticeBanner(
                stringResource(R.string.camera_denied_title),
                stringResource(R.string.visit_camera_denied_body),
                spacing,
                action = { OpenAppSettingsButton() },
            )
        VisitNotice.Unreadable ->
            NoticeBanner(
                stringResource(R.string.visit_unreadable_title),
                stringResource(R.string.visit_unreadable_body),
                spacing,
            )
        null -> Unit
    }
}

@Composable
private fun CameraRationale(
    onContinue: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        text = { Text(stringResource(R.string.visit_camera_rationale)) },
        confirmButton = { TextButton(onClick = onContinue) { Text(stringResource(R.string.visit_camera_continue)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.visit_camera_not_now)) } },
    )
}

@Composable
private fun EmptyVisit(
    showTipAsk: Boolean,
    answerTipAsk: () -> Unit,
    onOpenSupport: () -> Unit,
    adviceInFull: Boolean,
) {
    if (showTipAsk) {
        TipAskCard(
            onTip = {
                answerTipAsk()
                onOpenSupport()
            },
            onDecline = answerTipAsk,
        )
    }
    Text(
        text = stringResource(R.string.visit_empty_title),
        style = MaterialTheme.typography.headlineSmall,
        modifier = Modifier.padding(top = Spacing.section).semantics { heading() },
    )
    Text(
        text = stringResource(R.string.visit_empty_body),
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = Spacing.tight),
    )
    if (adviceInFull) {
        Text(
            text = stringResource(R.string.visit_how_to),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(top = Spacing.section).semantics { heading() },
        )
        PhotoAdvice(inlineAdvice(), Modifier.padding(top = Spacing.tight))
    }
}

@Composable
internal fun ReadingPhoto(
    focusRequested: Boolean,
    onFocusPlaced: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(top = Spacing.block),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.base),
    ) {
        CircularProgressIndicator()
        Text(
            text = stringResource(R.string.visit_reading),
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
            modifier =
                Modifier
                    .semantics { liveRegion = LiveRegionMode.Polite }
                    .takesFocusWhen(focusRequested, onFocusPlaced)
                    .focusableWithRing(),
        )
    }
}

@Composable
private fun Actions(
    takeLabel: String,
    onTake: () -> Unit,
    onChoose: () -> Unit,
    mounted: MountedAction?,
    enterScore: EnterScoreAction? = null,
    howTo: HowToAction? = null,
    onTrySample: (() -> Unit)? = null,
) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.base, vertical = Spacing.tight),
        verticalArrangement = Arrangement.spacedBy(Spacing.tight),
    ) {
        val mountedTakes = mounted?.takes == true
        val takesNow by rememberUpdatedState(mountedTakes)
        var mountedHeldFocus by remember { mutableStateOf(false) }
        val takeFocus = remember { FocusRequester() }
        LaunchedEffect(mountedTakes) {
            if (!mountedTakes && mountedHeldFocus) {
                mountedHeldFocus = false
                withFrameNanos {}
                runCatching { takeFocus.requestFocus() }
            }
        }
        if (mounted != null) {
            MountedCameraActions(
                mounted.camera,
                mounted.onTake,
                // A focus loss from the button going is ignored, so the effect above still sees it held.
                Modifier.onFocusChanged { if (takesNow) mountedHeldFocus = it.isFocused },
            )
        }
        // One node whose emphasis changes in place, so focus on it survives the swap (phase-H.md §5).
        Button(
            onClick = onTake,
            modifier = Modifier.fillMaxWidth().focusRequester(takeFocus).focusableInTouchMode(),
            colors = if (mountedTakes) ButtonDefaults.outlinedButtonColors() else ButtonDefaults.buttonColors(),
            elevation = if (mountedTakes) null else ButtonDefaults.buttonElevation(),
            border = if (mountedTakes) ButtonDefaults.outlinedButtonBorder() else null,
        ) {
            Text(takeLabel)
        }
        OutlinedButton(onClick = onChoose, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.visit_choose_photo))
        }
        enterScore?.let {
            OutlinedButton(
                onClick = it.onClick,
                modifier =
                    Modifier.fillMaxWidth().takesFocusWhen(it.focusRequested, it.onFocusPlaced).focusableInTouchMode(),
            ) {
                Text(stringResource(R.string.visit_enter_score))
            }
        }
        howTo?.let { FoldedHowTo(it) }
        onTrySample?.let {
            TextButton(onClick = it, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.visit_try_sample))
            }
        }
    }
}

/** The empty state's third slot once the Photo advice has folded (phase-3.md D2). */
@Composable
internal fun FoldedHowTo(action: HowToAction) {
    HowToButton(
        action.onClick,
        Modifier.fillMaxWidth().takesFocusWhen(action.focusRequested, action.onFocusPlaced).focusableInTouchMode(),
    )
}

private class MountedAction(
    val camera: MountedCameraUi,
    val onTake: () -> Unit,
) {
    /** Whether *Take with the mounted camera* is the main button, so *Take a Photo* is not. */
    val takes: Boolean get() = takesWithCamera(camera.link, camera.hub)
}

private class EnterScoreAction(
    val onClick: () -> Unit,
    val focusRequested: Boolean,
    val onFocusPlaced: () -> Unit,
)

internal class HowToAction(
    val onClick: () -> Unit,
    val focusRequested: Boolean,
    val onFocusPlaced: () -> Unit,
)
