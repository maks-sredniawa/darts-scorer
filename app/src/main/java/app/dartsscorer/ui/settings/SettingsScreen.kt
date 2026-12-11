package app.dartsscorer.ui.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.dartsscorer.R
import app.dartsscorer.camera.PhoneRole
import app.dartsscorer.data.ThemeMode
import app.dartsscorer.theme.Spacing
import app.dartsscorer.ui.appViewModelExtras
import app.dartsscorer.ui.common.DetailScaffold
import app.dartsscorer.ui.common.LinkRow
import app.dartsscorer.ui.common.LinkTarget
import app.dartsscorer.ui.common.SectionHeader
import app.dartsscorer.ui.common.SwitchRow
import app.dartsscorer.ui.history.HubPhotosSettings
import app.dartsscorer.ui.scoreboard.drivesScoreboard
import app.dartsscorer.ui.support.AboutSection
import app.dartsscorer.ui.support.LanguageReportRow

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onOpenLicences: () -> Unit,
    onOpenSupport: () -> Unit,
    onOpenMountedCamera: () -> Unit,
    onOpenHubAndRemote: (remote: Boolean) -> Unit,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    viewModel: SettingsViewModel =
        viewModel(factory = SettingsViewModel.Factory, extras = appViewModelExtras()),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    DetailScaffold(title = stringResource(R.string.tab_settings), onBack = onBack, modifier = modifier) { padded ->
        Column(modifier = padded.verticalScroll(rememberScrollState())) {
            SectionHeader(stringResource(R.string.settings_appearance))

            Row(modifier = Modifier.padding(horizontal = Spacing.base)) {
                for (mode in ThemeMode.entries) {
                    FilterChip(
                        selected = state.themeMode == mode,
                        onClick = { viewModel.setThemeMode(mode) },
                        label = { Text(stringResource(mode.labelRes())) },
                        modifier = Modifier.padding(end = Spacing.tight),
                    )
                }
            }

            SwitchRow(
                title = stringResource(R.string.settings_material_you),
                subtitle = stringResource(R.string.settings_material_you_hint),
                checked = state.materialYou,
                onChange = viewModel::setMaterialYou,
            )

            SectionHeader(stringResource(R.string.settings_language))
            LanguageRow()
            LanguageReportRow()

            if (state.role.drivesScoreboard) {
                SecondScreenSection(
                    state.scoreboard,
                    state.secondScreen,
                    hubHint = state.role == PhoneRole.REMOTE,
                    onChange = viewModel::setScoreboard,
                )
            } else {
                SectionHeader(stringResource(R.string.scoreboard_section))
                Text(
                    stringResource(R.string.scoreboard_from_elsewhere),
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(horizontal = Spacing.base, vertical = Spacing.tight),
                )
            }

            SectionHeader(stringResource(R.string.settings_more_phones))
            LinkRow(
                title = stringResource(R.string.settings_mounted_camera),
                subtitle =
                    stringResource(
                        when {
                            state.cameraRole -> R.string.settings_mounted_camera_role
                            state.cameraPaired -> R.string.settings_mounted_camera_paired
                            else -> R.string.settings_mounted_camera_off
                        },
                    ),
                target = LinkTarget.Inside,
                onClick = onOpenMountedCamera,
            )
            LinkRow(
                title = stringResource(R.string.settings_hub_remote),
                subtitle = stringResource(hubAndRemoteSubtitle(state.role)),
                target = LinkTarget.Inside,
                onClick = { onOpenHubAndRemote(state.role == PhoneRole.REMOTE) },
            )

            HubPhotosSettings()

            SectionHeader(stringResource(R.string.settings_data))
            RestoreDefaultsRow(onRestore = viewModel::restoreDefaults)

            AboutSection(onOpenSupport = onOpenSupport, onOpenLicences = onOpenLicences)

            // The developer-only section. In a release build this composable is a no-op that
            // renders nothing — see `src/release/…/DebugSettings.kt`. It is a source-set seam
            // rather than an `if (BuildConfig.DEBUG)` because with `isMinifyEnabled = false` a
            // statically-false branch is still compiled into the AAB, and its strings are still
            // inside the translation gate. A hide is not a strip.
            DebugSettings()
        }
    }
}

/** `phase-T.md` §2, *The phone*: the switch, its status line as a polite live region, and the help text. */
@Composable
internal fun SecondScreenSection(
    on: Boolean,
    screen: String?,
    hubHint: Boolean = false,
    onChange: (Boolean) -> Unit,
) {
    SectionHeader(stringResource(R.string.scoreboard_section))
    SwitchRow(
        title = stringResource(R.string.scoreboard_switch),
        subtitle = stringResource(R.string.scoreboard_switch_hint),
        checked = on,
        onChange = onChange,
    )
    Column(
        modifier = Modifier.padding(horizontal = Spacing.base, vertical = Spacing.tight),
        verticalArrangement = Arrangement.spacedBy(Spacing.tight),
    ) {
        Text(
            when {
                !on -> stringResource(R.string.scoreboard_status_off)
                screen == null -> stringResource(R.string.scoreboard_status_none)
                else -> stringResource(R.string.scoreboard_status_showing, screen)
            },
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
        if (on && screen == null) Hint(R.string.scoreboard_help)
        if (hubHint) Hint(R.string.scoreboard_hub_hint)
        if (on) Hint(R.string.scoreboard_screen_on)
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

@Composable
private fun LanguageRow() {
    // Read on every composition rather than held in state: `setAppLanguage` recreates the Activity,
    // so this composable is rebuilt from scratch and the fresh read is always correct.
    val current = currentAppLanguage()
    Row(modifier = Modifier.padding(horizontal = Spacing.base)) {
        FilterChip(
            selected = current == null,
            onClick = { setAppLanguage(null) },
            label = { Text(stringResource(R.string.settings_language_system)) },
            modifier = Modifier.padding(end = Spacing.tight),
        )
        for (language in AppLanguage.entries) {
            FilterChip(
                selected = current == language,
                onClick = { setAppLanguage(language) },
                label = { Text(stringResource(language.labelRes)) },
                modifier = Modifier.padding(end = Spacing.tight),
            )
        }
    }
}

/**
 * *Restore to default*, behind a confirmation because nothing brings the old values back. What it
 * resets and what it keeps is `AppPreferences.Keys.SETTINGS` and `KEPT`.
 */
@Composable
private fun RestoreDefaultsRow(onRestore: () -> Unit) {
    var confirming by rememberSaveable { mutableStateOf(false) }

    LinkRow(
        title = stringResource(R.string.settings_restore),
        subtitle = stringResource(R.string.settings_restore_hint),
        target = LinkTarget.Here,
        onClick = { confirming = true },
    )

    if (confirming) {
        AlertDialog(
            onDismissRequest = { confirming = false },
            title = { Text(stringResource(R.string.settings_restore_confirm_title)) },
            text = { Text(stringResource(R.string.settings_restore_confirm_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirming = false
                        onRestore()
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                ) {
                    Text(stringResource(R.string.settings_restore_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirming = false }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }
}

/** The *Hub and remote* row's subtitle: a remote is a remote once paired (`phase-H.md` §5, *Choosing the role*). */
@StringRes
internal fun hubAndRemoteSubtitle(role: PhoneRole): Int =
    when (role) {
        PhoneRole.HUB -> R.string.settings_hub_remote_hub
        PhoneRole.REMOTE -> R.string.settings_hub_remote_remote
        PhoneRole.PLAYER, PhoneRole.MOUNTED_CAMERA -> R.string.settings_hub_remote_off
    }

private fun ThemeMode.labelRes(): Int =
    when (this) {
        ThemeMode.SYSTEM -> R.string.settings_theme_system
        ThemeMode.LIGHT -> R.string.settings_theme_light
        ThemeMode.DARK -> R.string.settings_theme_dark
    }
