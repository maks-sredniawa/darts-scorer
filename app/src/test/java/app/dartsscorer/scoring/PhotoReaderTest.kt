package app.dartsscorer.scoring

import kotlinx.serialization.json.double
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import kotlin.math.abs

class PhotoReaderTest {
    @Test
    fun theWholeDartPassMatchesPythonOnTheFirstPassBoard() {
        for (name in Fixtures.WHOLE_DART_CASES) {
            val case = WholeDartCase(name)
            val keypoints = FakeKeypoints(case.first)
            val darts = FakeDarts(case.dart)
            val located =
                PhotoReader(keypoints, darts).read(
                    RgbImage(
                        case.width,
                        case.height,
                        IntArray(
                            case.width * case.height,
                        ),
                    ),
                )

            assertEquals("$name: keypoint passes", 1, keypoints.runs)
            assertEquals("$name: whole-dart passes", 1, darts.runs)
            val toBoard = checkNotNull(located.toBoard) { "$name: no Board" }
            case.toBoard.forEachIndexed { i, python ->
                assertEquals("$name: to_board[$i]", python, toBoard.values[i], 1e-9 * maxOf(1.0, abs(python)))
            }
            assertEquals(
                "$name: Calibration points",
                case.located
                    .getValue("calibration")
                    .jsonObject.keys,
                located.calibration.keys,
            )
            val python =
                case.located
                    .getValue("darts")
                    .jsonArray
                    .map { it.jsonArray }
            assertEquals("$name: Darts kept", python.size, located.darts.size)
            python.zip(located.darts).forEachIndexed { i, (theirs, ours) ->
                assertEquals("$name #$i x", theirs[0].jsonPrimitive.double, ours.x, 1e-6)
                assertEquals("$name #$i y", theirs[1].jsonPrimitive.double, ours.y, 1e-6)
                assertEquals("$name #$i confidence", theirs[2].jsonPrimitive.double, ours.confidence, 1e-12)
                assertEquals("$name #$i Score", theirs[3].jsonPrimitive.content, ours.score.token)
            }
        }
    }

    @Test
    fun thePointsPassReadsTheKeypointModelTwice() {
        val case = WholeDartCase(Fixtures.WHOLE_DART_CASES.first())
        val keypoints = FakeKeypoints(case.first)
        PhotoReader(keypoints).read(RgbImage(case.width, case.height, IntArray(case.width * case.height)))
        assertEquals(2, keypoints.runs)
    }

    @Test
    fun theRouteSendsAFaceOnBoardToTheKeypointPass() {
        val record = Fixtures.json("heads-three-beds.json").jsonObject
        val heads = Heads(Fixtures.tensor(record.getValue("board")), Fixtures.tensor(record.getValue("entry")))
        val photo = RgbImage(SIZE, SIZE, IntArray(SIZE * SIZE))
        val faceOn = FakeKeypoints(heads)
        val darts = FakeDarts(WholeDartCase(Fixtures.WHOLE_DART_CASES.first()).dart)
        PhotoReader(faceOn, darts).read(photo)
        assertEquals(2, faceOn.runs)
        assertEquals(0, darts.runs)

        val forced = FakeKeypoints(heads)
        PhotoReader(forced, darts, SecondPass.WholeDarts).read(photo)
        assertEquals(1, forced.runs)
        assertEquals(1, darts.runs)
    }

    @Test
    fun theRouteSendsAnAngledBoardToTheWholeDartModel() {
        val case = WholeDartCase(Fixtures.WHOLE_DART_CASES.first())
        val photo = RgbImage(case.width, case.height, IntArray(case.width * case.height))
        val keypoints = FakeKeypoints(case.first)
        val darts = FakeDarts(case.dart)
        PhotoReader(keypoints, darts, SecondPass.Routed).read(photo)
        assertEquals(1, keypoints.runs)
        assertEquals(1, darts.runs)

        val forced = FakeKeypoints(case.first)
        PhotoReader(forced, darts, SecondPass.Points).read(photo)
        assertEquals(2, forced.runs)
        assertEquals(1, darts.runs)
    }

    @Test
    fun noBoardRunsNoSecondPass() {
        val record = Fixtures.json("heads-no-board.json").jsonObject
        val keypoints =
            FakeKeypoints(Heads(Fixtures.tensor(record.getValue("board")), Fixtures.tensor(record.getValue("entry"))))
        val darts = FakeDarts(WholeDartCase(Fixtures.WHOLE_DART_CASES.first()).dart)
        val located = PhotoReader(keypoints, darts).read(RgbImage(150, 600, IntArray(150 * 600)))
        assertFalse(located.found)
        assertEquals(1, keypoints.runs)
        assertEquals(0, darts.runs)
    }

    private class FakeKeypoints(
        private val heads: Heads,
    ) : KeypointModel {
        var runs = 0
        override val inputSize = SIZE

        override fun run(input: FloatArray): Heads {
            assertEquals(3 * SIZE * SIZE, input.size)
            runs++
            return heads
        }
    }

    private class FakeDarts(
        private val dart: Tensor3,
    ) : DartModel {
        var runs = 0
        override val inputSize = SIZE

        override fun run(input: FloatArray): Tensor3 {
            assertEquals(3 * SIZE * SIZE, input.size)
            runs++
            return dart
        }
    }

    private companion object {
        const val SIZE = 640
    }
}
