package app.dartsscorer.ui.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.dartsscorer.MainApplication
import app.dartsscorer.link.PlayerLinkState
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class HistoryUiState(
    val items: List<HistoryItem> = emptyList(),
    val pages: HistoryPages = HistoryPages(),
    val link: PlayerLinkState = PlayerLinkState.LOOKING,
)

class HistoryViewModel(
    private val history: RemoteHistory,
) : ViewModel() {
    val state: StateFlow<HistoryUiState> =
        combine(history.items, history.pages, history.link, ::HistoryUiState)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HistoryUiState())

    private var connection: Job? = null

    /** The link is held only while History is in front, and each time it connects the newest page is read again. */
    fun start() {
        if (connection?.isActive == true) return
        connection =
            viewModelScope.launch {
                launch { history.connect() }
                history.link.collect { if (it == PlayerLinkState.CONNECTED) history.refresh() }
            }
    }

    fun stop() {
        connection?.cancel()
        connection = null
    }

    fun more() {
        viewModelScope.launch { history.more() }
    }

    fun retry() {
        viewModelScope.launch { history.refresh() }
    }

    companion object {
        val Factory =
            viewModelFactory {
                initializer { HistoryViewModel((this[APPLICATION_KEY] as MainApplication).container.remoteHistory) }
            }
    }
}
