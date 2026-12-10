package app.dartsscorer.ui.visit

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import app.dartsscorer.R
import app.dartsscorer.link.PlayerLinkState
import app.dartsscorer.theme.Spacing

/**
 * The chip, its hint, the last failure and *Take with the mounted camera*: the Player's phone's camera,
 * or on a Remote its Hub's, whose button waits for the Hub to say it has a camera.
 */
@Composable
fun MountedCameraActions(
    camera: MountedCameraUi,
    onTake: () -> Unit,
    buttonModifier: Modifier = Modifier,
) {
    val hub = camera.hub
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.tight)) {
        if (hub == null) LinkChip(camera.link) else HubChipLine(hubChip(camera.link, hub))
        when (camera.link) {
            PlayerLinkState.NOT_FOUND ->
                Hint(if (hub == null) R.string.visit_camera_not_found_hint else R.string.visit_hub_not_found_hint)
            PlayerLinkState.PAIR_AGAIN ->
                Hint(if (hub == null) R.string.visit_camera_pair_again_hint else R.string.visit_hub_pair_again_hint)
            else -> Unit
        }
        camera.failure?.takeUnless { it.saidBy(camera.link) }?.let { failure ->
            Text(
                stringResource(if (hub == null) failure.message() else failure.hubMessage()),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive },
            )
        }
        if (!takesWithCamera(camera.link, hub)) return@Column
        val several = camera.count > 1
        val taking = stringResource(if (several) R.string.visit_taking_photos else R.string.visit_taking_photo)
        // Left enabled while capturing, so TalkBack's focus never sits on a control just disabled.
        Button(
            onClick = onTake,
            modifier =
                buttonModifier.fillMaxWidth().semantics {
                    if (camera.capturing) stateDescription = taking
                },
        ) {
            Text(
                stringResource(
                    if (camera.failure !=
                        null
                    ) {
                        R.string.visit_camera_try_again
                    } else if (several) {
                        R.string.visit_take_mounted_several
                    } else {
                        R.string.visit_take_mounted
                    },
                ),
            )
        }
        if (camera.capturing) {
            Text(
                taking,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
    }
}

@Composable
private fun LinkChip(link: PlayerLinkState) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.tight),
        modifier = Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
    ) {
        val icon =
            when (link) {
                PlayerLinkState.CONNECTED -> rememberVectorPainter(Icons.Filled.CheckCircle)
                PlayerLinkState.LOOKING -> painterResource(R.drawable.ic_hourglass_empty)
                else -> rememberVectorPainter(Icons.Filled.Warning)
            }
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(stringResource(link.label()), style = MaterialTheme.typography.bodyLarge)
    }
}

/** A Remote's chip: its Hub's state, and the Hub's cameras once connected (`phase-H.md` §5). */
@Composable
fun HubChipLine(
    chip: HubChip,
    modifier: Modifier = Modifier,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.tight),
        modifier = modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
    ) {
        val icon =
            when (chip) {
                is HubChip.Cameras, HubChip.NoCamera -> rememberVectorPainter(Icons.Filled.CheckCircle)
                HubChip.Looking -> painterResource(R.drawable.ic_hourglass_empty)
                else -> rememberVectorPainter(Icons.Filled.Warning)
            }
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        val words =
            when (chip) {
                HubChip.Looking -> stringResource(R.string.hub_looking)
                is HubChip.Cameras ->
                    pluralStringResource(R.plurals.hub_connected_cameras, chip.paired, chip.connected, chip.paired)
                HubChip.NoCamera -> stringResource(R.string.hub_connected_no_camera)
                HubChip.NotFound -> stringResource(R.string.hub_not_found)
                HubChip.PairAgain -> stringResource(R.string.link_pair_again)
                HubChip.UpdateHub -> stringResource(R.string.hub_update_hub)
                HubChip.UpdateRemote -> stringResource(R.string.hub_update_remote)
            }
        Text(words, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun Hint(
    @StringRes text: Int,
) {
    Text(
        stringResource(text),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@StringRes
private fun PlayerLinkState.label(): Int =
    when (this) {
        PlayerLinkState.LOOKING -> R.string.link_looking
        PlayerLinkState.CONNECTED -> R.string.link_connected
        PlayerLinkState.NOT_FOUND -> R.string.link_not_found
        PlayerLinkState.PAIR_AGAIN -> R.string.link_pair_again
        PlayerLinkState.OUTDATED -> R.string.link_outdated
    }

private fun CameraFailure.saidBy(link: PlayerLinkState): Boolean =
    when (this) {
        CameraFailure.NotFound -> link == PlayerLinkState.NOT_FOUND
        CameraFailure.PairAgain -> link == PlayerLinkState.PAIR_AGAIN
        CameraFailure.Outdated -> link == PlayerLinkState.OUTDATED
        else -> false
    }

@StringRes
private fun CameraFailure.hubMessage(): Int =
    when (this) {
        CameraFailure.NoReply -> R.string.visit_hub_no_reply
        CameraFailure.Lost -> R.string.visit_hub_lost
        CameraFailure.NotFound -> R.string.hub_not_found
        CameraFailure.PairAgain -> R.string.visit_hub_pair_again_hint
        else -> message()
    }

@StringRes
private fun CameraFailure.message(): Int =
    when (this) {
        CameraFailure.NoReply -> R.string.visit_camera_no_reply
        CameraFailure.Lost -> R.string.visit_camera_lost
        CameraFailure.NotFound -> R.string.link_not_found
        CameraFailure.PairAgain -> R.string.visit_camera_pair_again_hint
        CameraFailure.Outdated -> R.string.link_outdated
        CameraFailure.Busy -> R.string.visit_camera_busy
        CameraFailure.NotReady -> R.string.visit_camera_not_ready
        CameraFailure.NoPermission -> R.string.visit_camera_no_permission
        CameraFailure.Failed -> R.string.visit_camera_failed
        CameraFailure.NotSaved -> R.string.visit_camera_not_saved
    }
