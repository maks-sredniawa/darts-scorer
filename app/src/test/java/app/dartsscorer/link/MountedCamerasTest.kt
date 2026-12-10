package app.dartsscorer.link

import app.dartsscorer.camera.ShotOutcome
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

/** The order a take is read in, the chip, and what a Hub sends of a take (`phase-H.md` §7). */
class MountedCamerasTest {
    private fun taken(number: Int) =
        CameraShot.Taken(number, "C$number", ReceivedPhoto(byteArrayOf(number.toByte()), 10, 10, 0))

    private fun missed(number: Int) =
        CameraShot.Missed(number, "C$number", CaptureFailed(CaptureFailure.TIMED_OUT), PlayerLinkState.CONNECTED)

    @Test
    fun `the main camera's answer is read before any other, and nothing is lost waiting for it`() =
        runBlocking {
            val order = flowOf(taken(3), taken(1), taken(2)).mainFirst(2).toList().map { it.number }
            assertEquals(listOf(2, 3, 1), order)
            assertEquals(listOf(3, 1), flowOf(taken(3), taken(1)).mainFirst(2).toList().map { it.number })
        }

    @Test
    fun `the chip says connected while any camera is, else the main camera's state`() {
        val states = listOf(PlayerLinkState.NOT_FOUND, PlayerLinkState.CONNECTED)
        assertEquals(PlayerLinkState.CONNECTED, chipState(states, main = 0))
        assertEquals(
            PlayerLinkState.PAIR_AGAIN,
            chipState(listOf(PlayerLinkState.NOT_FOUND, PlayerLinkState.PAIR_AGAIN), main = 1),
        )
    }

    private class Fixed(
        private val take: CameraTake,
    ) : MountedCameras {
        override val paired: Flow<Int> = flowOf(take.asked.size)
        override val state: Flow<PlayerLinkState> = flowOf(PlayerLinkState.CONNECTED)

        override suspend fun run() = Unit

        override suspend fun take() = take
    }

    private fun read(board: Set<Int>): suspend (CameraShot.Taken) -> HubReading =
        { shot ->
            val toBoard = if (shot.number in board) DoubleArray(9) else null
            HubReading(VisitPhoto(shot.camera, 10, 10, shot.photo.jpeg, toBoard, emptyList(), shot.number), 5)
        }

    @Test
    fun `a Hub sends the Visit once the main camera's Photo is read, then again with each camera`() =
        runBlocking {
            val take = CameraTake(listOf(1, 2, 3), 1, flowOf(taken(1), missed(3), taken(2)))
            val visits = hubTake(Fixed(take), read(board = setOf(1, 2))).toList()
            assertEquals(
                listOf(listOf(1), listOf(1, 3), listOf(1, 2, 3)),
                visits.map { v ->
                    v.photos.map { it.number }
                },
            )
            assertEquals(listOf(0, 0, 0), visits.map { it.scoring })
            assertEquals(ShotOutcome.NO_PHOTO, visits.last().photos[2].outcome())
        }

    @Test
    fun `a Hub whose main camera sent nothing scores with the next and sends nothing until a Photo came`() =
        runBlocking {
            val take = CameraTake(listOf(1, 2), 1, flowOf(missed(1), taken(2)))
            val visits = hubTake(Fixed(take), read(board = setOf(2))).toList()
            assertEquals(1, visits.size)
            assertEquals(2, visits.single().photos[visits.single().scoring].number)
        }

    @Test
    fun `a Hub with no Photo from any camera fails with the main camera's reason`() {
        val take = CameraTake(listOf(1, 2), 1, flowOf(missed(1), missed(2)))
        val failed =
            assertThrows(CaptureFailed::class.java) { runBlocking { hubTake(Fixed(take), read(emptySet())).toList() } }
        assertEquals(CaptureFailure.TIMED_OUT, failed.failure)
    }
}
