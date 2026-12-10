package app.dartsscorer.ui.camera

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import app.dartsscorer.R
import app.dartsscorer.link.PlayerLinkState
import app.dartsscorer.theme.Spacing
import app.dartsscorer.ui.visit.TOUCH_TARGET

/**
 * The paired cameras, one row each: *Camera 1 · Connected*, the *Main camera* radio and its own
 * *Unpair* (`phase-H.md` §5, *The hub's screen*). Each control's accessible name starts with its
 * visible label and adds the camera, so three rows never read as three identical *Unpair*s; a camera
 * that refused this phone's pin offers *Pair again* in its *Unpair*'s place. Hosted by
 * *Add a mounted camera* and by the Hub's screen alike: the Hub passes its own state [word]s, tracks
 * each control by camera number for its dim ([mainModifier], [unpairModifier]) and pauses the dim
 * while a dialog is open ([onDialog]).
 */
@Composable
fun CameraRows(
    cameras: List<PairedCameraUi>,
    onMain: (String) -> Unit,
    onUnpair: (String) -> Unit,
    modifier: Modifier = Modifier,
    onPairAgain: (String) -> Unit = onUnpair,
    word: (PlayerLinkState) -> Int = { it.label() },
    mainModifier: (Int) -> Modifier = { Modifier },
    unpairModifier: (Int) -> Modifier = { Modifier },
    onDialog: (Boolean) -> Unit = {},
) {
    val group = stringResource(R.string.camera_main)
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .selectableGroup()
                .semantics { contentDescription = group },
    ) {
        cameras.forEach { camera ->
            CameraRow(
                camera,
                cameras.size > 1,
                onMain,
                onUnpair,
                onPairAgain,
                word,
                mainModifier(camera.number),
                unpairModifier(camera.number),
                onDialog,
            )
        }
    }
}

@Composable
private fun CameraRow(
    camera: PairedCameraUi,
    choosable: Boolean,
    onMain: (String) -> Unit,
    onUnpair: (String) -> Unit,
    onPairAgain: (String) -> Unit,
    word: (PlayerLinkState) -> Int,
    mainModifier: Modifier,
    unpairModifier: Modifier,
    onDialog: (Boolean) -> Unit,
) {
    var confirming by rememberSaveable(camera.camera) { mutableStateOf(false) }
    DisposableEffect(confirming) {
        val open = confirming
        if (open) onDialog(true)
        onDispose { if (open) onDialog(false) }
    }
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.base, vertical = Spacing.tight),
        verticalArrangement = Arrangement.spacedBy(Spacing.hair),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.base),
        ) {
            Icon(
                painterResource(R.drawable.ic_videocam),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                stringResource(R.string.camera_row, camera.number, stringResource(word(camera.link))),
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.tight),
        ) {
            if (choosable) {
                val mainOf = stringResource(R.string.camera_main_of, camera.number)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier =
                        Modifier
                            .weight(1f)
                            .then(mainModifier)
                            .heightIn(min = TOUCH_TARGET)
                            .selectable(camera.main, role = Role.RadioButton) { onMain(camera.camera) }
                            .semantics(mergeDescendants = true) { contentDescription = mainOf },
                ) {
                    RadioButton(selected = camera.main, onClick = null)
                    Text(
                        stringResource(R.string.camera_main),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(start = Spacing.tight),
                    )
                }
            } else {
                Spacer(Modifier.weight(1f))
            }
            if (camera.link == PlayerLinkState.PAIR_AGAIN) {
                val pairAgainOf = stringResource(R.string.camera_pair_again_of, camera.number)
                Button(
                    onClick = { confirming = true },
                    modifier = unpairModifier.semantics { contentDescription = pairAgainOf },
                ) { Text(stringResource(R.string.link_pair_again)) }
            } else {
                val unpairOf = stringResource(R.string.camera_unpair_of, camera.number)
                TextButton(
                    onClick = { confirming = true },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    modifier = unpairModifier.semantics { contentDescription = unpairOf },
                ) { Text(stringResource(R.string.camera_role_unpair)) }
            }
        }
    }
    if (confirming) {
        AlertDialog(
            onDismissRequest = { confirming = false },
            title = { Text(stringResource(R.string.camera_unpair_title, camera.number)) },
            text = { Text(stringResource(R.string.mounted_camera_unpair_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirming = false
                        if (camera.link ==
                            PlayerLinkState.PAIR_AGAIN
                        ) {
                            onPairAgain(camera.camera)
                        } else {
                            onUnpair(camera.camera)
                        }
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                ) { Text(stringResource(R.string.camera_role_unpair)) }
            },
            dismissButton = {
                TextButton(onClick = { confirming = false }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }
}

@StringRes
internal fun PlayerLinkState.label(): Int =
    when (this) {
        PlayerLinkState.LOOKING -> R.string.link_looking
        PlayerLinkState.CONNECTED -> R.string.link_connected
        PlayerLinkState.NOT_FOUND -> R.string.link_not_found
        PlayerLinkState.PAIR_AGAIN -> R.string.link_pair_again
        PlayerLinkState.OUTDATED -> R.string.link_outdated
    }
