package app.dartsscorer.ui.visit

import app.dartsscorer.scoring.Board
import app.dartsscorer.scoring.Homography
import app.dartsscorer.scoring.Point
import app.dartsscorer.scoring.Score
import app.dartsscorer.scoring.Warp
import java.io.File

/** A rectangle of the Photo, in its pixels. */
data class Crop(
    val left: Double,
    val top: Double,
    val right: Double,
    val bottom: Double,
) {
    val width: Double get() = right - left
    val height: Double get() = bottom - top
}

/**
 * Where the model put a Dart, its Score and whether it was unsure, before any correction; [confidence]
 * is null on a stored Visit, which does not keep it.
 */
data class DartRead(
    val at: Point,
    val score: Score,
    val unsure: Boolean,
    val confidence: Double? = null,
)

/**
 * A Dart as the screen shows it. [number] counts from the top of the Photo, never throw order, and
 * stays with the Dart through every correction but Remove Dart (phase-1.md §4). [at] is its marker in
 * Photo pixels, null where the Dart has no place: a Miss added with no tap or [filled], or a Visit entered by hand. A [corrected] Dart's
 * Score is the player's, so it is drawn as a badge alone: at its bed's centre, or for a Miss where it
 * was or was tapped. A [moved] one was dragged onto its Entry point, so it keeps a ring at [at] and
 * its Score is read from there; a keypad commit after the drag clears it, and only [moved] tells a
 * dragged point from a bed's centre.
 *
 * [read] is the model's reading, set once when the result arrives and never written by a correction;
 * null for a Dart added by hand or [filled].
 */
data class ShownDart(
    val number: Int,
    val at: Point?,
    val score: Score,
    val unsure: Boolean = false,
    val corrected: Boolean = false,
    val moved: Boolean = false,
    val read: DartRead? = null,
    /** A Miss standing in for a Dart the model did not find, until the player checks it. */
    val filled: Boolean = false,
) {
    /** The Dart as the model read it, or itself when it has no reading. */
    val asRead: ShownDart
        get() =
            read?.let { copy(at = it.at, score = it.score, unsure = it.unsure, corrected = false, moved = false) }
                ?: this

    val differsFromRead: Boolean get() = read != null && asRead != this
}

val List<ShownDart>.total: Int get() = sumOf { it.score.value }

/** Where the Visit tab is in a Visit's life (phase-1.md §4). */
sealed interface VisitPhase {
    data object Empty : VisitPhase

    data object Reading : VisitPhase

    data class NoBoard(
        val photo: File,
        val width: Int,
        val height: Int,
    ) : VisitPhase

    /** A Visit with Darts to show and correct: read from the Photo, or entered by hand. */
    sealed interface Shown : VisitPhase {
        val photo: File
        val width: Int
        val height: Int
        val darts: List<ShownDart>
    }

    /** [toBoard] maps the Photo's pixels to Board millimetres. */
    data class Scored(
        override val photo: File,
        override val width: Int,
        override val height: Int,
        val crop: Crop,
        val toBoard: Homography,
        override val darts: List<ShownDart>,
    ) : Shown

    /** No Board was found and the Score was entered on the keypad (D6): the whole Photo, no markers. */
    data class Entered(
        override val photo: File,
        override val width: Int,
        override val height: Int,
        override val darts: List<ShownDart>,
    ) : Shown
}

fun VisitPhase.Shown.withDarts(darts: List<ShownDart>): VisitPhase.Shown =
    when (this) {
        is VisitPhase.Scored -> copy(darts = darts)
        is VisitPhase.Entered -> copy(darts = darts)
    }

internal val BOARD_RIM = (0 until 72).map { Board.point(Board.OUTER_DOUBLE.outerMm, it * 5.0) }

fun phaseOf(
    photo: File,
    reading: PhotoReading,
): VisitPhase {
    val toBoard = reading.located.toBoard ?: return VisitPhase.NoBoard(photo, reading.width, reading.height)
    // The window the second pass read the Darts in, so the crop shows what the model saw.
    val toPhoto = toBoard.inverse()
    val rim = BOARD_RIM.map(toPhoto::project)
    val centreX = (rim.minOf { it.x } + rim.maxOf { it.x }) / 2
    val centreY = (rim.minOf { it.y } + rim.maxOf { it.y }) / 2
    val half =
        maxOf(rim.maxOf { it.x } - rim.minOf { it.x }, rim.maxOf { it.y } - rim.minOf { it.y }) / Warp.CROP_FILL / 2
    val crop =
        Crop(
            left = (centreX - half).coerceAtLeast(0.0),
            top = (centreY - half).coerceAtLeast(0.0),
            right = (centreX + half).coerceAtMost(reading.width.toDouble()),
            bottom = (centreY + half).coerceAtMost(reading.height.toDouble()),
        )
    val darts =
        reading.located.darts
            .sortedWith(compareBy({ it.y }, { it.x }))
            .mapIndexed { i, dart ->
                val at = Point(dart.x, dart.y)
                ShownDart(
                    i + 1,
                    at,
                    dart.score,
                    dart.unsure,
                    read = DartRead(at, dart.score, dart.unsure, dart.confidence),
                )
            }
    return VisitPhase.Scored(photo, reading.width, reading.height, crop, toBoard, Correction.withMisses(darts))
}
