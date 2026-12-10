package app.dartsscorer.link

import app.dartsscorer.scoring.FoundDart
import app.dartsscorer.scoring.Homography
import app.dartsscorer.scoring.Located
import app.dartsscorer.scoring.Score

/** What a Hub sends of one Photo it read (ADR-0010, decision 3): no calibration points, which only `ml/` reads. */
fun Located.toVisitPhoto(
    camera: String?,
    width: Int,
    height: Int,
    jpeg: ByteArray?,
    number: Int = 0,
): VisitPhoto =
    VisitPhoto(
        camera = camera,
        width = width,
        height = height,
        jpeg = jpeg,
        toBoard = toBoard?.values?.copyOf(),
        darts =
            darts.map { dart ->
                val mm = toBoard!!.project(dart.x, dart.y)
                ReadDart(dart.x, dart.y, mm.x, mm.y, dart.confidence, dart.score.ring, dart.score.number)
            },
        number = number,
    )

/**
 * The reading as the Remote's Visit screen takes it, for the Photo at [width]×[height]: the Hub's
 * pixels scaled when the Remote's copy of the Photo came out another size.
 */
fun VisitPhoto.toLocated(
    width: Int = this.width,
    height: Int = this.height,
): Located {
    val sx = width.toDouble() / this.width
    val sy = height.toDouble() / this.height
    val toBoard =
        toBoard?.let {
            Homography(it) *
                Homography(doubleArrayOf(1 / sx, 0.0, 0.0, 0.0, 1 / sy, 0.0, 0.0, 0.0, 1.0))
        }
    return Located(
        toBoard = toBoard,
        darts = darts.map { FoundDart(it.x * sx, it.y * sy, it.confidence, Score(it.ring, it.segment)) },
    )
}
