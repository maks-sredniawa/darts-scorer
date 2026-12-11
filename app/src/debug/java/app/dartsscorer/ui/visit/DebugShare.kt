package app.dartsscorer.ui.visit

import android.content.Context
import android.util.Log
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.dartsscorer.R
import app.dartsscorer.share.STAGING_SHARE_URL
import app.dartsscorer.share.ShareAnswer
import app.dartsscorer.share.ShareApp
import app.dartsscorer.share.ShareClient
import app.dartsscorer.share.ShareConsent
import app.dartsscorer.share.ShareEndpoint
import app.dartsscorer.share.ShareLabels
import app.dartsscorer.share.ShareReceipt
import app.dartsscorer.share.Unsendable
import app.dartsscorer.share.shareApp
import app.dartsscorer.theme.Spacing
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.io.IOException
import java.time.LocalDate
import java.time.ZoneOffset

/**
 * Checkpoint B's *Send (staging)* (`phase-S.md` §1): the real share client against the staging Worker,
 * with no consent screen, since the debug build is the owner's. A row's *Delete* waits, undoable, until
 * the Visit screen is left or the next Visit starts (D6).
 */
@Composable
fun DebugShare(
    visit: VisitPhase.Shown,
    origin: VisitOrigin?,
) {
    val share = StagingShare.get(LocalContext.current)
    val slots by share.slots.collectAsState()
    val key = visit.photo.name
    val why = remember(visit, origin) { ShareLabels.unsendable(visit, origin) }
    var refocus by remember(key) { mutableStateOf(false) }

    fun tapped(action: () -> Unit): () -> Unit =
        {
            refocus = true
            action()
        }

    @Composable
    fun Buttons(vararg buttons: Pair<Int, () -> Unit>) = SlotButtons(refocus, { refocus = false }, *buttons)
    Column(
        verticalArrangement = Arrangement.spacedBy(Spacing.hair),
        modifier = Modifier.semantics(mergeDescendants = false) { liveRegion = LiveRegionMode.Polite },
    ) {
        when (val slot = slots[key] ?: Slot.Idle) {
            Slot.Idle ->
                if (why == null) {
                    TextButton(onClick = tapped { share.send(visit, checkNotNull(origin)) }) {
                        Text(stringResource(R.string.debug_share_send))
                    }
                } else {
                    Line(stringResource(unsendableText(why)))
                }
            Slot.Sending -> Line(stringResource(R.string.debug_share_sending))
            is Slot.Sent -> {
                Line(stringResource(R.string.debug_share_sent, slot.score, slot.receipt.code))
                Buttons(R.string.debug_share_delete to tapped { share.delete(key) })
            }
            is Slot.NotSent -> {
                Line(stringResource(R.string.debug_share_not_sent, slot.why))
                if (slot.receipt == null) {
                    if (why ==
                        null
                    ) {
                        Buttons(R.string.debug_share_send to tapped { share.send(visit, checkNotNull(origin)) })
                    }
                } else {
                    Line(stringResource(R.string.debug_share_unconfirmed, slot.receipt.code))
                    Buttons(
                        R.string.debug_share_try_again to tapped { share.send(visit, checkNotNull(origin)) },
                        R.string.debug_share_delete to tapped { share.delete(key) },
                    )
                }
            }
            is Slot.DeletePending -> {
                Line(stringResource(R.string.debug_share_delete_pending))
                Buttons(R.string.debug_share_undo to tapped { share.undo(key) })
            }
            is Slot.Deleting -> Line(stringResource(R.string.debug_share_deleting, slot.receipt.code))
            is Slot.Deleted -> Line(stringResource(R.string.debug_share_deleted, slot.code))
            is Slot.NotDeleted -> {
                Line(stringResource(R.string.debug_share_not_deleted, slot.receipt.code, slot.why))
                Buttons(R.string.debug_share_try_again to tapped { share.deleteNow(key) })
            }
        }
    }
}

/**
 * Sends every pending *Delete* once the Visit screen is left or [shareKey] stops being the counting
 * camera's Photo (D6). Kept apart from [DebugShare], which another camera's segment takes off screen.
 */
@Composable
fun DebugShareLeaving(shareKey: String) {
    val share = StagingShare.get(LocalContext.current)
    val activity = LocalActivity.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val leaving = { if (activity?.isChangingConfigurations != true) share.flush() }
    DisposableEffect(shareKey, lifecycle) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_STOP) leaving() }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            leaving()
        }
    }
}

@Composable
private fun Line(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

// A tapped button leaves composition; without this, focus falls back to the top of the screen.
@Composable
private fun SlotButtons(
    refocus: Boolean,
    refocused: () -> Unit,
    vararg buttons: Pair<Int, () -> Unit>,
) {
    val first = remember { FocusRequester() }
    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.tight)) {
        buttons.forEachIndexed { i, (label, onClick) ->
            TextButton(
                onClick = onClick,
                modifier = if (i == 0) Modifier.focusRequester(first) else Modifier,
            ) { Text(stringResource(label)) }
        }
    }
    if (refocus) {
        LaunchedEffect(Unit) {
            first.requestFocus()
            refocused()
        }
    }
}

private fun unsendableText(why: Unsendable): Int =
    when (why) {
        Unsendable.NotTaken -> R.string.debug_share_not_taken
        Unsendable.ReadElsewhere -> R.string.debug_share_read_elsewhere
        Unsendable.NoScore -> R.string.debug_share_no_score
    }

private sealed interface Slot {
    data object Idle : Slot

    data object Sending : Slot

    data class Sent(
        val receipt: ShareReceipt,
        val score: Int,
    ) : Slot

    /** [receipt] is kept, unconfirmed, unless the Worker refused its first attempt: nothing of it arrived. */
    data class NotSent(
        val receipt: ShareReceipt?,
        val why: String,
    ) : Slot

    /** *Deleted · Undo*: nothing is sent until the screen is left; [before] is what *Undo* restores. */
    data class DeletePending(
        val receipt: ShareReceipt,
        val before: Slot,
    ) : Slot

    data class Deleting(
        val receipt: ShareReceipt,
    ) : Slot

    data class Deleted(
        val code: String,
    ) : Slot

    data class NotDeleted(
        val receipt: ShareReceipt,
        val why: String,
    ) : Slot
}

/** One Visit's upload: built at the first tap and resent unchanged by *Try again*. */
private class Upload(
    val receipt: ShareReceipt,
    val labels: String,
    val photo: File,
    val score: Int,
    var attempts: Int = 0,
)

/**
 * The staging sends of this process, keyed by the Photo's file name; state is touched on the main
 * thread only. Each receipt is written to [StagingReceipts] before its request, so a code can still be
 * deleted by hand when its answer was lost.
 */
private class StagingShare(
    private val context: Context,
    private val client: ShareClient,
    private val receipts: StagingReceipts,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val state = MutableStateFlow<Map<String, Slot>>(emptyMap())
    val slots: StateFlow<Map<String, Slot>> = state
    private val uploads = mutableMapOf<String, Upload>()
    private var app: ShareApp? = null

    fun send(
        visit: VisitPhase.Shown,
        origin: VisitOrigin,
    ) {
        val key = visit.photo.name
        if (state.value[key] == Slot.Sending) return
        set(key, Slot.Sending)
        scope.launch {
            val upload =
                try {
                    uploads[key] ?: newUpload(visit, origin).also { uploads[key] = it }
                } catch (e: Exception) {
                    Log.w(TAG, "the labels were not built", e)
                    set(key, Slot.NotSent(null, e.toString()))
                    return@launch
                }
            upload.attempts += 1
            receipts.put(upload.receipt, StagingReceipts.UNCONFIRMED)
            val answer =
                try {
                    client.upload(withContext(Dispatchers.IO) { upload.photo.readBytes() }, upload.labels)
                } catch (e: IOException) {
                    ShareAnswer.NoAnswer(null)
                } catch (e: IllegalArgumentException) {
                    ShareAnswer.NoAnswer(null).also { Log.w(TAG, "the Photo was refused here", e) }
                }
            Log.i(TAG, "POST ${upload.receipt.code}, attempt ${upload.attempts}: $answer")
            when (answer) {
                ShareAnswer.Done -> {
                    uploads.remove(key)
                    receipts.put(upload.receipt, StagingReceipts.SENT)
                    set(key, Slot.Sent(upload.receipt, upload.score))
                }
                is ShareAnswer.Refused ->
                    if (upload.attempts == 1) {
                        uploads.remove(key)
                        receipts.remove(upload.receipt)
                        set(key, Slot.NotSent(null, answer.describe()))
                    } else {
                        set(key, Slot.NotSent(upload.receipt, answer.describe()))
                    }
                is ShareAnswer.NoAnswer -> set(key, Slot.NotSent(upload.receipt, answer.describe()))
            }
        }
    }

    fun delete(key: String) {
        val slot = state.value[key] ?: return
        val receipt =
            when (slot) {
                is Slot.Sent -> slot.receipt
                is Slot.NotSent -> slot.receipt
                else -> null
            } ?: return
        set(key, Slot.DeletePending(receipt, slot))
    }

    fun undo(key: String) {
        val pending = state.value[key] as? Slot.DeletePending ?: return
        set(key, pending.before)
    }

    /** Leaving the screen or starting the next Visit sends every pending `DELETE`; nothing waits on a timer. */
    fun flush() {
        state.value.forEach { (key, slot) -> if (slot is Slot.DeletePending) sendDelete(key, slot.receipt) }
    }

    fun deleteNow(key: String) {
        val slot = state.value[key] as? Slot.NotDeleted ?: return
        sendDelete(key, slot.receipt)
    }

    private fun sendDelete(
        key: String,
        receipt: ShareReceipt,
    ) {
        set(key, Slot.Deleting(receipt))
        scope.launch {
            val answer = client.delete(receipt)
            Log.i(TAG, "DELETE ${receipt.code}: $answer")
            if (answer == ShareAnswer.Done) {
                uploads.remove(key)
                receipts.remove(receipt)
                set(key, Slot.Deleted(receipt.code))
            } else {
                set(key, Slot.NotDeleted(receipt, answer.describe()))
            }
        }
    }

    private suspend fun newUpload(
        visit: VisitPhase.Shown,
        origin: VisitOrigin,
    ): Upload {
        val app = app ?: shareApp(context).also { app = it }
        val receipt = ShareReceipt.fresh()
        val labels = ShareLabels.of(receipt, OWNER, LocalDate.now(ZoneOffset.UTC), app, visit, origin)
        return Upload(receipt, labels.toString(), visit.photo, visit.darts.total)
    }

    private fun set(
        key: String,
        slot: Slot,
    ) = state.update { it + (key to slot) }

    companion object {
        private const val TAG = "DebugShare"

        /** The debug build is the owner's: no consent screen yet (`phase-S.md` §1, *The debug seam*). */
        private val OWNER = ShareConsent(version = 1, adult = true)

        @Volatile private var instance: StagingShare? = null

        fun get(context: Context): StagingShare =
            instance ?: synchronized(this) {
                instance ?: StagingShare(
                    context.applicationContext,
                    ShareClient(ShareEndpoint.of(STAGING_SHARE_URL)),
                    StagingReceipts(File(context.applicationContext.noBackupFilesDir, "share-staging.json")),
                ).also { instance = it }
            }
    }
}

private fun ShareAnswer.describe(): String =
    when (this) {
        ShareAnswer.Done -> "done"
        is ShareAnswer.Refused -> "refused, ${refusal.word} (HTTP $status)"
        is ShareAnswer.NoAnswer -> status?.let { "HTTP $it without the Worker's refusal header" } ?: "no answer"
    }

/** Every staging receipt not yet deleted, by id, with its token: `curl` can still delete one the app lost track of. */
private class StagingReceipts(
    private val file: File,
) {
    private val json = Json { prettyPrint = true }
    private val lock = Mutex()

    suspend fun put(
        receipt: ShareReceipt,
        state: String,
    ) = edit { it + (receipt.id to Kept(receipt.token, state)) }

    suspend fun remove(receipt: ShareReceipt) = edit { it - receipt.id }

    private suspend fun edit(change: (Map<String, Kept>) -> Map<String, Kept>) =
        lock.withLock {
            withContext(Dispatchers.IO) { write(change) }
        }

    private fun write(change: (Map<String, Kept>) -> Map<String, Kept>) =
        run {
            try {
                val kept = if (file.exists()) json.decodeFromString<Map<String, Kept>>(file.readText()) else emptyMap()
                val part = File(file.parentFile, "${file.name}.part")
                part.writeText(json.encodeToString(change(kept)))
                if (!part.renameTo(file)) throw IOException("could not rename ${part.name}")
            } catch (e: Exception) {
                Log.w(TAG, "the staging receipts were not written", e)
            }
        }

    @Serializable
    data class Kept(
        val token: String,
        val state: String,
    )

    companion object {
        private const val TAG = "DebugShare"
        const val UNCONFIRMED = "unconfirmed"
        const val SENT = "sent"
    }
}
