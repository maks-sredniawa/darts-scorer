package app.dartsscorer.ui.history

import android.graphics.BitmapFactory
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.dartsscorer.MainApplication
import app.dartsscorer.link.VisitPhoto
import app.dartsscorer.link.toLocated
import app.dartsscorer.ui.visit.PhotoReading
import app.dartsscorer.ui.visit.VisitPhase
import app.dartsscorer.ui.visit.phaseOf
import app.dartsscorer.ui.visit.withDarts
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** The Photo of a Visit opened from History: being fetched, shown, or a placeholder. */
sealed interface HistoryPhotoState {
    data object Loading : HistoryPhotoState

    data object NotKept : HistoryPhotoState

    /** The Photo is on the Hub, which cannot be reached now. */
    data object HubNotFound : HistoryPhotoState

    /** [shown] carries the Photo and its Darts as the Visit screen draws them, read-only. */
    data class Shown(
        val shown: VisitPhase.Shown,
    ) : HistoryPhotoState
}

data class HistoryVisitUiState(
    val item: HistoryItem? = null,
    val photo: HistoryPhotoState = HistoryPhotoState.Loading,
    val deleting: Boolean = false,
    val deleteFailed: Boolean = false,
    val deleted: Boolean = false,
)

class HistoryVisitViewModel(
    private val visitId: String,
    private val history: RemoteHistory,
) : ViewModel() {
    private val mutableState = MutableStateFlow(HistoryVisitUiState())
    val state: StateFlow<HistoryVisitUiState> = mutableState.asStateFlow()

    private var connection: Job? = null

    init {
        viewModelScope.launch {
            val item = history.find(visitId)
            mutableState.update { it.copy(item = item) }
            if (item != null) mutableState.update { it.copy(photo = photoOf(item)) }
        }
    }

    /** The link is held while the Visit is in front: its Photo and *Delete Visit* both ask the Hub. */
    fun start() {
        if (connection?.isActive == true) return
        connection = viewModelScope.launch { history.connect() }
    }

    fun stop() {
        connection?.cancel()
        connection = null
    }

    private suspend fun photoOf(item: HistoryItem): HistoryPhotoState {
        val visit = item.visit
        val photo = visit.photos.getOrNull(visit.scoring) ?: return HistoryPhotoState.NotKept
        if (!photo.kept) return HistoryPhotoState.NotKept
        if (!item.waiting && !history.connected()) return HistoryPhotoState.HubNotFound
        val file =
            history.photoFile(item, photo)
                ?: return if (!item.waiting &&
                    !history.connected()
                ) {
                    HistoryPhotoState.HubNotFound
                } else {
                    HistoryPhotoState.NotKept
                }
        val (width, height) = withContext(Dispatchers.IO) { sizeOf(file) } ?: return HistoryPhotoState.NotKept
        val sx = width.toDouble() / photo.width
        val sy = height.toDouble() / photo.height
        val located =
            VisitPhoto(
                photo.camera,
                photo.width,
                photo.height,
                null,
                photo.toBoard,
                emptyList(),
            ).toLocated(width, height)
        val darts = visit.darts.shown(sx, sy)
        val shown =
            when (val phase = phaseOf(file, PhotoReading(width, height, located))) {
                is VisitPhase.Scored ->
                    if (visit.entered) {
                        VisitPhase.Entered(
                            file,
                            width,
                            height,
                            darts,
                        )
                    } else {
                        phase.withDarts(darts)
                    }
                else -> VisitPhase.Entered(file, width, height, darts)
            }
        return HistoryPhotoState.Shown(shown)
    }

    fun delete() {
        val item = mutableState.value.item ?: return
        mutableState.update { it.copy(deleting = true, deleteFailed = false) }
        viewModelScope.launch {
            val deleted = history.delete(item)
            mutableState.update { it.copy(deleting = false, deleteFailed = !deleted, deleted = deleted) }
        }
    }

    override fun onCleared() {
        mutableState.value.item?.let(history::closed)
    }

    companion object {
        fun factory(visitId: String) =
            viewModelFactory {
                initializer {
                    HistoryVisitViewModel(visitId, (this[APPLICATION_KEY] as MainApplication).container.remoteHistory)
                }
            }
    }
}

private fun sizeOf(file: File): Pair<Int, Int>? {
    val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.path, options)
    return if (options.outWidth > 0 && options.outHeight > 0) options.outWidth to options.outHeight else null
}
