package app.dartsscorer.scoring

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Which second pass reads a Photo's Darts: a Board seen face-on goes to the keypoint pass, because the
 * whole-dart model cannot see a Dart photographed end-on (phase-W.md R4, §5). `ml/`'s `route.py`.
 */
object Route {
    const val FACE_ON_CUTOFF = 0.95
    private const val RING_MM = 170.0
    private const val RING_POINTS = 72

    private val ring =
        List(RING_POINTS) { i ->
            val angle = i * (2 * PI / RING_POINTS)
            Point(RING_MM * cos(angle), RING_MM * sin(angle))
        }

    /** The minor over the major axis of the r = 170 mm ring projected into the Photo: 1.0 face-on. */
    fun axisRatio(toBoard: Homography): Double {
        val toPhoto = toBoard.inverse()
        val pixels = ring.map(toPhoto::project)
        val cx = pixels.sumOf { it.x } / pixels.size
        val cy = pixels.sumOf { it.y } / pixels.size
        val xx = pixels.sumOf { (it.x - cx) * (it.x - cx) }
        val yy = pixels.sumOf { (it.y - cy) * (it.y - cy) }
        val xy = pixels.sumOf { (it.x - cx) * (it.y - cy) }
        val spread = hypot(xx - yy, 2 * xy)
        return sqrt(maxOf(xx + yy - spread, 0.0) / (xx + yy + spread))
    }

    fun faceOn(
        toBoard: Homography,
        cutoff: Double = FACE_ON_CUTOFF,
    ): Boolean = axisRatio(toBoard) >= cutoff
}
