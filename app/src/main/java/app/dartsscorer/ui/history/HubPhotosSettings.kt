package app.dartsscorer.ui.history

import android.text.format.Formatter
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.dartsscorer.MainApplication
import app.dartsscorer.R
import app.dartsscorer.camera.PairingStore
import app.dartsscorer.camera.PhoneRole
import app.dartsscorer.data.PHOTO_KEEPING_DAYS
import app.dartsscorer.data.VisitStore
import app.dartsscorer.ui.appViewModelExtras
import app.dartsscorer.ui.common.LinkRow
import app.dartsscorer.ui.common.LinkTarget
import app.dartsscorer.ui.common.SectionHeader
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class HubPhotosViewModel(
    pairing: PairingStore,
    private val visits: VisitStore,
) : ViewModel() {
    /** The bytes the kept Photos take, on a Hub; null on any other phone, which keeps none (`phase-H.md` D5 (b)). */
    val keptBytes: Flow<Long?> =
        pairing.role.flatMapLatest { role -> if (role == PhoneRole.HUB) visits.keptBytes else flowOf(null) }

    fun deleteAll() {
        viewModelScope.launch { visits.forgetAllPhotos() }
    }

    companion object {
        val Factory =
            viewModelFactory {
                initializer {
                    val container = (this[APPLICATION_KEY] as MainApplication).container
                    HubPhotosViewModel(container.pairing, container.visits)
                }
            }
    }
}

/** Settings' *Photos* on the Hub (`phase-H.md` §5, D3): the space they take, how long each is kept, and *Delete all Photos*. */
@Composable
fun HubPhotosSettings(
    viewModel: HubPhotosViewModel = viewModel(factory = HubPhotosViewModel.Factory, extras = appViewModelExtras()),
) {
    val bytes by viewModel.keptBytes.collectAsStateWithLifecycle(null)
    val kept = bytes ?: return
    var confirming by rememberSaveable { mutableStateOf(false) }
    val days = PHOTO_KEEPING_DAYS.toInt()
    SectionHeader(stringResource(R.string.settings_photos))
    LinkRow(
        title = stringResource(R.string.settings_photos_delete),
        subtitle =
            pluralStringResource(
                R.plurals.settings_photos_kept,
                days,
                Formatter.formatShortFileSize(LocalContext.current, kept),
                days,
            ),
        target = LinkTarget.Here,
        onClick = { confirming = true },
    )
    if (confirming) {
        AlertDialog(
            onDismissRequest = { confirming = false },
            title = { Text(stringResource(R.string.settings_photos_delete_confirm_title)) },
            text = { Text(stringResource(R.string.settings_photos_delete_confirm_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirming = false
                        viewModel.deleteAll()
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                ) { Text(stringResource(R.string.settings_photos_delete_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { confirming = false }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }
}
