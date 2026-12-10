package app.dartsscorer.ui.history

import app.dartsscorer.data.VisitStore
import app.dartsscorer.link.HistoryPhoto
import app.dartsscorer.link.HistoryVisit
import app.dartsscorer.link.PlayerLinkState
import app.dartsscorer.link.RemoteLink
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.io.IOException

/** A Visit in the Remote's History: kept on the Hub, or [waiting] here until the Hub has it. */
data class HistoryItem(
    val visit: HistoryVisit,
    val waiting: Boolean,
)

/** How far the Hub's pages have been read. */
data class HistoryPages(
    val visits: List<HistoryVisit> = emptyList(),
    val loaded: Boolean = false,
    val ended: Boolean = false,
    val loading: Boolean = false,
    val failed: Boolean = false,
)

/**
 * The History Photos this phone holds go: at start-up and before the next is fetched, so the Remote
 * keeps only the Photo on its screen (the privacy policy, *What the remote keeps*).
 */
fun sweepHistoryPhotos(cacheDir: File) {
    File(cacheDir, HISTORY_PHOTOS).listFiles()?.forEach { it.delete() }
}

/** A closed detail's own Photos, and no other: the next detail may already be fetching its own. */
fun forgetHistoryPhotos(
    cacheDir: File,
    photoIds: Collection<String>,
) {
    val folder = File(cacheDir, HISTORY_PHOTOS)
    photoIds.forEach { id -> listOf("$id.jpg", "$id.part").forEach { File(folder, it).delete() } }
}

private const val HISTORY_PHOTOS = "history"

/**
 * The Remote's view of its Hub's history (ADR-0010, decision 3): pages asked for with `HISTORY`, and a
 * Photo with `PHOTO_GET` when a Visit is opened, held in `cacheDir/history/` while it is on screen.
 * Shared by the list and the detail, so opening a Visit needs no second ask.
 */
class RemoteHistory(
    private val remote: RemoteLink,
    private val visits: VisitStore,
    private val hubPin: Flow<String?>,
    private val cacheDir: File,
) {
    private val photoDir = File(cacheDir, HISTORY_PHOTOS)
    private val paging = Mutex()
    private val mutablePages = MutableStateFlow(HistoryPages())
    val pages: StateFlow<HistoryPages> = mutablePages

    val link: StateFlow<PlayerLinkState> = remote.state

    val items: Flow<List<HistoryItem>> =
        combine(visits.waiting, mutablePages) { waiting, pages ->
            (waiting.map { HistoryItem(it, true) } + pages.visits.map { HistoryItem(it, false) })
                .sortedByDescending { it.visit.readAt }
        }

    /** The link to the Hub, held while a History screen is in front, as the Visit screen holds it. */
    suspend fun connect() {
        hubPin.collectLatest { pin -> if (pin != null) remote.run(pin) }
    }

    /** The newest page again. */
    suspend fun refresh() = load(Long.MAX_VALUE, replace = true)

    /** The page before the oldest Visit shown. */
    suspend fun more() {
        val pages = mutablePages.value
        if (pages.ended || pages.loading) return
        load(pages.visits.lastOrNull()?.readAt ?: Long.MAX_VALUE, replace = false)
    }

    private suspend fun load(
        before: Long,
        replace: Boolean,
    ) = paging.withLock {
        mutablePages.update { it.copy(loading = true, failed = false) }
        val page = ask { remote.history(before) }
        mutablePages.update { it.with(page, replace) }
    }

    /** Whether the link is up, waiting a few seconds for it as a tap on the Visit screen does. */
    suspend fun connected(): Boolean =
        withTimeoutOrNull(CONNECT_WAIT_MILLIS) { remote.state.first { it == PlayerLinkState.CONNECTED } } != null

    private suspend fun <T> ask(request: suspend () -> T?): T? = askWhileLinked(::connected, request)

    suspend fun find(visitId: String): HistoryItem? =
        mutablePages.value.visits
            .firstOrNull { it.visitId == visitId }
            ?.let { HistoryItem(it, false) }
            ?: visits.waitingVisit(visitId)?.let { HistoryItem(it, true) }

    /** The Photo as a local file, the only one held; null when its files are gone or the Hub cannot be asked. */
    suspend fun photoFile(
        item: HistoryItem,
        photo: HistoryPhoto,
    ): File? {
        if (!photo.kept) return null
        val file = File(photoDir, "${photo.photoId}.jpg")
        val jpeg =
            (if (item.waiting) visits.photo(photo.photoId, false) else ask { remote.photo(photo.photoId, false) })
                ?: return null
        return withContext(Dispatchers.IO) {
            try {
                sweepHistoryPhotos(cacheDir)
                photoDir.mkdirs()
                File(photoDir, "${photo.photoId}.part").apply { writeBytes(jpeg) }.renameTo(file)
                file.takeIf { it.isFile }
            } catch (e: IOException) {
                null
            }
        }
    }

    /** *Delete Visit*: false when the Hub could not be reached, and the Visit is still there. */
    suspend fun delete(item: HistoryItem): Boolean {
        val id = item.visit.visitId
        if (item.waiting) {
            visits.delete(id)
        } else if (!connected() || !remote.deleteVisit(id)) {
            return false
        }
        mutablePages.update { pages -> pages.copy(visits = pages.visits.filterNot { it.visitId == id }) }
        withContext(Dispatchers.IO) { sweepHistoryPhotos(cacheDir) }
        return true
    }

    /** [item]'s detail has closed: its Photo goes. Blocking, one small file. */
    fun closed(item: HistoryItem) = forgetHistoryPhotos(cacheDir, item.visit.photos.map { it.photoId })

    private companion object {
        const val CONNECT_WAIT_MILLIS = 10_000L
    }
}

/** [page] read into these pages: null marks the ask failed, and a Visit already shown is not added twice. */
internal fun HistoryPages.with(
    page: List<HistoryVisit>?,
    replace: Boolean,
): HistoryPages =
    when {
        page == null -> copy(loading = false, failed = true)
        replace -> HistoryPages(page, loaded = true, ended = page.isEmpty())
        else ->
            copy(
                visits = visits + page.filter { new -> visits.none { it.visitId == new.visitId } },
                loading = false,
                ended = page.isEmpty(),
            )
    }

/**
 * A page or a Photo, asked again while the link comes up: opening History or one of its Visits hands
 * the link over from the screen before, and the first ask can meet the old connection closing.
 */
internal suspend fun <T> askWhileLinked(
    connected: suspend () -> Boolean,
    request: suspend () -> T?,
): T? {
    repeat(ASK_TRIES - 1) {
        request()?.let { return it }
        delay(ASK_RETRY_MILLIS)
        if (!connected()) return null
    }
    return request()
}

internal const val ASK_TRIES = 3
internal const val ASK_RETRY_MILLIS = 1_000L
