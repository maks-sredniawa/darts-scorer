package app.dartsscorer.ui.history

import app.dartsscorer.link.HistoryVisit
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class RemoteHistoryAskTest {
    @Test
    fun `an answer on the first ask is returned at once`() =
        runTest {
            var asks = 0
            val answer = askWhileLinked({ true }) { "page".also { asks++ } }

            assertEquals("page", answer)
            assertEquals(1, asks)
            assertEquals(0L, currentTime)
        }

    @Test
    fun `a link that is up but never answers is asked a bounded number of times`() =
        runTest {
            var asks = 0
            val answer = askWhileLinked<String>({ true }) { null.also { asks++ } }

            assertNull(answer)
            assertEquals(ASK_TRIES, asks)
            assertEquals((ASK_TRIES - 1) * ASK_RETRY_MILLIS, currentTime)
        }

    @Test
    fun `an answer on a later ask is returned`() =
        runTest {
            var asks = 0
            val answer = askWhileLinked({ true }) { if (++asks == 2) "page" else null }

            assertEquals("page", answer)
            assertEquals(2, asks)
        }

    @Test
    fun `the asking stops as soon as the link does not come back`() =
        runTest {
            var asks = 0
            var checks = 0
            val answer = askWhileLinked<String>({ false.also { checks++ } }) { null.also { asks++ } }

            assertNull(answer)
            assertEquals(1, asks)
            assertEquals(1, checks)
        }

    @Test
    fun `the same page read twice adds its Visits once`() {
        val first = listOf(visit("a", 3), visit("b", 2))
        val pages = HistoryPages().with(first, replace = true).with(first, replace = false)

        assertEquals(listOf("a", "b"), pages.visits.map { it.visitId })
    }

    @Test
    fun `an overlapping page adds only its new Visits, in order`() {
        val pages =
            HistoryPages()
                .with(listOf(visit("a", 3), visit("b", 2)), replace = true)
                .with(listOf(visit("b", 2), visit("c", 1)), replace = false)

        assertEquals(listOf("a", "b", "c"), pages.visits.map { it.visitId })
        assertFalse(pages.ended)
    }

    @Test
    fun `a failed ask keeps the Visits shown and marks the failure`() {
        val shown = HistoryPages().with(listOf(visit("a", 1)), replace = true)
        val pages = shown.copy(loading = true).with(null, replace = false)

        assertEquals(listOf("a"), pages.visits.map { it.visitId })
        assertTrue(pages.failed)
        assertFalse(pages.loading)
    }

    @Test
    fun `an empty page ends the history`() {
        val pages = HistoryPages().with(listOf(visit("a", 1)), replace = true).with(emptyList(), replace = false)

        assertTrue(pages.ended)
    }

    private fun visit(
        id: String,
        readAt: Long,
    ) = HistoryVisit(
        id,
        readAt,
        "phone",
        1,
        entered = false,
        corrected = false,
        scoring = 0,
        darts = emptyList(),
        photos = emptyList(),
    )
}
