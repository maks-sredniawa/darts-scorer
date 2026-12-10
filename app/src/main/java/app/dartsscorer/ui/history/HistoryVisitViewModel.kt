package app.dartsscorer.ui.history

import android.graphics.BitmapFactory
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.dartsscorer.MainApplication
import app.dartsscorer.link.HistoryPhoto
import app.dartsscorer.link.HistoryVisit
import app.dartsscorer.link.VisitPhoto
import app.dartsscorer.link.toLocated
import app.dartsscorer.ui.visit.CameraPhoto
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

/**
 * A Visit taken with several cameras, as the Visit screen shows it but read-only (`phase-H.md` §5,
 * *History*): each camera's Photo with its total, the [counting] one with its Darts as they stand.
 */
data class HistoryCameras(
    val photos: List<CameraPhoto>,
    val counting: Int,
    val shown: Int = counting,
    val switched: Boolean = false,
)

data class HistoryVisitUiState(
    val item: HistoryItem? = null,
    /** The [HistoryCameras.shown] camera's Photo, or the Visit's only one. */
    val photo: HistoryPhotoState = HistoryPhotoState.Loading,
    val cameras: HistoryCameras? = null,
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
    private var fetching: Job? = null

    init {
        fetching =
            viewModelScope.launch {
                val item = history.find(visitId)
                mutableState.update { it.copy(item = item, cameras = item?.let { historyCameras(it.visit) }) }
                if (item != null) mutableState.update { it.copy(photo = photoOf(item, item.visit.scoring)) }
            }
    }

    /** A segment chosen: that camera's Photo and reading on screen. */
    fun showCamera(number: Int) {
        val state = mutableState.value
        val item = state.item ?: return
        val cameras = state.cameras ?: return
        if (number == cameras.shown) return
        val index = item.visit.photos.indexOfFirst { it.number == number }
        if (index < 0) return
        fetching?.cancel()
        mutableState.update {
            it.copy(photo = HistoryPhotoState.Loading, cameras = cameras.copy(shown = number, switched = true))
        }
        fetching = viewModelScope.launch { mutableState.update { it.copy(photo = photoOf(item, index)) } }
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

    private suspend fun photoOf(
        item: HistoryItem,
        index: Int,
    ): HistoryPhotoState {
        val visit = item.visit
        val photo = visit.photos.getOrNull(index) ?: return HistoryPhotoState.NotKept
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
        if (index != visit.scoring) {
            val read = phaseOf(file, PhotoReading(width, height, photo.located(width, height)))
            return HistoryPhotoState.Shown(
                read as? VisitPhase.Shown ?: VisitPhase.Entered(file, width, height, emptyList()),
            )
        }
        val located = photo.located(width, height, withDarts = false)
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

/** Null for a Visit with fewer than two cameras' Photos, which shows none. */
internal fun historyCameras(visit: HistoryVisit): HistoryCameras? {
    val numbered = visit.photos.filter { it.number > 0 }
    if (numbered.size < 2) return null
    val counting =
        visit.photos
            .getOrNull(visit.scoring)
            ?.number
            ?.takeIf { it > 0 } ?: return null
    val photos =
        numbered.map { photo ->
            val phase =
                if (photo.number == counting) {
                    if (photo.toBoard == null && visit.darts.isEmpty() && !visit.entered) {
                        VisitPhase.NoBoard(File(""), 1, 1)
                    } else {
                        VisitPhase.Entered(File(""), 1, 1, visit.darts.shown())
                    }
                } else {
                    phaseOf(
                        File(""),
                        PhotoReading(photo.width, photo.height, photo.located(photo.width, photo.height)),
                    )
                }
            CameraPhoto(photo.number, phase)
        }
    return HistoryCameras(photos.sortedBy { it.number }, counting)
}

/** The Photo's Board, and with [withDarts] its Darts as the app read them, scaled to [width] by [height]. */
private fun HistoryPhoto.located(
    width: Int,
    height: Int,
    withDarts: Boolean = true,
) = VisitPhoto(
    camera,
    this.width,
    this.height,
    null,
    toBoard,
    if (withDarts) darts else emptyList(),
).toLocated(width, height)

private fun sizeOf(file: File): Pair<Int, Int>? {
    val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.path, options)
    return if (options.outWidth > 0 && options.outHeight > 0) options.outWidth to options.outHeight else null
}
