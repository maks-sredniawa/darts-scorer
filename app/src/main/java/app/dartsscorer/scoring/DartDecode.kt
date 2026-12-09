package app.dartsscorer.scoring

import kotlin.math.hypot

/** One Dart the whole-dart model found, in input pixels; [confidence] is its Entry heat. */
data class DartFind(
    val entry: Point,
    val rear: Point,
    val confidence: Double,
) {
    val length: Double get() = hypot(entry.x - rear.x, entry.y - rear.y)
}

/**
 * A port of `ml/`'s `whole_dart_decode.decode`, its constants included, for what the app keeps of a
 * find: the box, Rear-visible and the Rear heat are only Python's record (phase-W.md §2).
 */
object DartDecode {
    const val CHANNELS = 10
    const val THRESHOLD = 0.3
    const val SAME_DART = 0.08
    const val SAME_DART_FLOOR_PX = 6.0
    const val ENTRY_STRIDE = 2
    const val UNIT_PX = 64.0
    private const val OFFSET = 1
    private const val REAR = 3

    /** [dart] is the model's `dart` head: the Entry heat, its two offsets, the vector to the Rear point, then the rest. */
    fun decode(
        dart: Tensor3,
        threshold: Double = THRESHOLD,
    ): List<DartFind> {
        require(dart.channels == CHANNELS) { "a dart head has $CHANNELS channels, not ${dart.channels}" }
        val found =
            Decoding.heatPeaks(dart, threshold).map { (ix, iy, heat) ->
                val x = (ix + dart[OFFSET, iy, ix].toDouble()) * ENTRY_STRIDE
                val y = (iy + dart[OFFSET + 1, iy, ix].toDouble()) * ENTRY_STRIDE
                DartFind(
                    Point(x, y),
                    Point(x + dart[REAR, iy, ix].toDouble() * UNIT_PX, y + dart[REAR + 1, iy, ix].toDouble() * UNIT_PX),
                    heat,
                )
            }
        return suppressed(found)
    }

    /**
     * Two finds are one Dart only when both their Entry points and their Rear points lie within
     * [SAME_DART] of a Dart's length: Darts whose points touch keep their flights apart.
     */
    internal fun suppressed(found: List<DartFind>): List<DartFind> {
        val kept = mutableListOf<DartFind>()
        for (candidate in found.sortedByDescending { it.confidence }) {
            if (kept.none { sameDart(candidate, it) }) kept += candidate
        }
        return kept
    }

    private fun sameDart(
        a: DartFind,
        b: DartFind,
    ): Boolean {
        val near = maxOf(SAME_DART * (a.length + b.length) / 2, SAME_DART_FLOOR_PX)
        return hypot(a.entry.x - b.entry.x, a.entry.y - b.entry.y) < near &&
            hypot(a.rear.x - b.rear.x, a.rear.y - b.rear.y) < near
    }
}
