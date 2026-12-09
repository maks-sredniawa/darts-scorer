package app.dartsscorer.scoring

import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.math.ln

class DartDecodeTest {
    @Test
    fun eachFixtureDecodesToPythonsFinds() {
        for (name in Fixtures.WHOLE_DART_CASES) {
            val case = WholeDartCase(name)
            val found = DartDecode.decode(case.dart)
            assertEquals("$name: finds", case.finds.size, found.size)
            case.finds.zip(found).forEachIndexed { i, (python, phone) ->
                assertEquals("$name #$i Entry x", python[0], phone.entry.x, 1e-4)
                assertEquals("$name #$i Entry y", python[1], phone.entry.y, 1e-4)
                assertEquals("$name #$i Rear x", python[2], phone.rear.x, 1e-4)
                assertEquals("$name #$i Rear y", python[3], phone.rear.y, 1e-4)
                assertEquals("$name #$i confidence", python[4], phone.confidence, 1e-12)
            }
        }
    }

    @Test
    fun aFindUnderTheThresholdIsDropped() {
        val head = head(Peak(5, 5, heat = 0.29, rear = 0.0 to 1.0), Peak(12, 12, heat = 0.31, rear = 0.0 to 1.0))
        assertEquals(listOf(0.31), DartDecode.decode(head).map { "%.2f".format(it.confidence).toDouble() })
    }

    @Test
    fun twoFindsWithBothEndsCloseAreOneDart() {
        val head = head(Peak(5, 5, heat = 0.8, rear = 0.0 to 1.0), Peak(7, 5, heat = 0.9, rear = 0.0 to 1.0))
        val found = DartDecode.decode(head)
        assertEquals(1, found.size)
        assertEquals(14.0, found.single().entry.x, 1e-9)
    }

    @Test
    fun touchingEntryPointsWithFlightsApartStayTwo() {
        val head = head(Peak(5, 5, heat = 0.8, rear = 0.0 to 1.0), Peak(7, 5, heat = 0.9, rear = 1.0 to 0.0))
        assertEquals(2, DartDecode.decode(head).size)
    }

    private class Peak(
        val x: Int,
        val y: Int,
        val heat: Double,
        val rear: Pair<Double, Double>,
    )

    /** A 20×20 `dart` head, every Entry heat far below the threshold but [peaks], no offsets. */
    private fun head(vararg peaks: Peak): Tensor3 {
        val side = 20
        val plane = side * side
        val data = FloatArray(DartDecode.CHANNELS * plane)
        data.fill(-30f, 0, plane)
        for (peak in peaks) {
            val at = peak.y * side + peak.x
            data[at] = ln(peak.heat / (1 - peak.heat)).toFloat()
            data[3 * plane + at] = peak.rear.first.toFloat()
            data[4 * plane + at] = peak.rear.second.toFloat()
        }
        return Tensor3(DartDecode.CHANNELS, side, side, data)
    }
}
