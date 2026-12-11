package app.dartsscorer.ui.scoreboard

import app.dartsscorer.data.readingDarts
import app.dartsscorer.link.HubBusy
import app.dartsscorer.link.LastVisit
import app.dartsscorer.scoring.Board
import app.dartsscorer.scoring.Homography
import app.dartsscorer.scoring.Point
import app.dartsscorer.scoring.Ring
import app.dartsscorer.scoring.Score
import app.dartsscorer.ui.history.shown
import app.dartsscorer.ui.visit.Correction
import app.dartsscorer.ui.visit.MountedCameraUi
import app.dartsscorer.ui.visit.ShownDart
import app.dartsscorer.ui.visit.VisitPhase
import app.dartsscorer.ui.visit.total
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max

/**
 * What the Scoreboard draws (`phase-T.md` §3). No field of it can hold a Photo, a file or pixels:
 * the Board is drawn, and each Dart reaches here already in Board millimetres.
 */
sealed interface ScoreboardState {
    data object Ready : ScoreboardState

    /** [behind] is the Visit a failed capture returns to: a Result, NoBoard or Ready. */
    data class Taking(
        val cameras: Int,
        val behind: ScoreboardState,
    ) : ScoreboardState

    data object Reading : ScoreboardState

    /** [readAt] is wall-clock millis from when the Visit first reached the feed; a correction keeps it. */
    data class Result(
        val score: Int,
        val darts: List<ScoreboardDart>,
        val enteredByHand: Boolean,
        val readAt: Long,
        val noDartsFound: Boolean = false,
    ) : ScoreboardState

    data object NoBoard : ScoreboardState
}

/**
 * [onBoard] is where the Dart is drawn, in Board millimetres: its Entry point, its Bed's centre when
 * [badgeOnly], or null for a Miss with no place, which has its row only. [bedOf] is the Bed filled,
 * null for a Miss.
 */
data class ScoreboardDart(
    val number: Int,
    val score: Score,
    val onBoard: Point?,
    val bedOf: Score?,
    val unsure: Boolean,
    val badgeOnly: Boolean,
)

/** The Visit's state seen by the Scoreboard at [now], keeping [last] through everything that is not a new Visit. */
fun scoreboardOf(
    phase: VisitPhase,
    camera: MountedCameraUi?,
    last: ScoreboardState,
    now: Long,
): ScoreboardState {
    val shown = last.visit
    val readAt = (shown as? ScoreboardState.Result)?.readAt ?: now
    return when {
        phase == VisitPhase.Reading -> ScoreboardState.Reading
        camera?.capturing == true ->
            ScoreboardState.Taking(camera.hub?.camerasConnected?.coerceAtLeast(1) ?: camera.count, shown)
        phase is VisitPhase.NoBoard -> ScoreboardState.NoBoard
        phase is VisitPhase.Scored -> resultOf(phase.darts, phase.toBoard, readAt)
        phase is VisitPhase.Entered -> resultOf(phase.darts, null, readAt)
        else -> shown
    }
}

/**
 * A Hub's Scoreboard (`phase-T.md` §5): what it is doing for its Remote, else its last Visit, the
 * Darts in the counting Photo's pixels as the Hub read it, which is where History draws them too.
 */
fun hubScoreboardOf(
    busy: HubBusy,
    last: LastVisit?,
): ScoreboardState {
    val shown = last?.let(::hubVisitOf) ?: ScoreboardState.Ready
    return when (busy) {
        HubBusy.Idle -> shown
        HubBusy.Reading -> ScoreboardState.Reading
        is HubBusy.Taking -> ScoreboardState.Taking(busy.cameras.coerceAtLeast(1), shown)
    }
}

private fun hubVisitOf(last: LastVisit): ScoreboardState {
    if (last.score == null) return ScoreboardState.NoBoard
    val photo = last.photo
    val darts = last.darts?.shown() ?: photo?.let { Correction.withMisses(readingDarts(it).shown()) }.orEmpty()
    val toBoard = photo?.toBoard?.takeUnless { last.entered }?.let(::Homography)
    return resultOf(darts, toBoard, last.at)
}

private val ScoreboardState.visit: ScoreboardState
    get() =
        when (this) {
            is ScoreboardState.Taking -> behind
            is ScoreboardState.Result, ScoreboardState.NoBoard -> this
            ScoreboardState.Ready, ScoreboardState.Reading -> ScoreboardState.Ready
        }

private fun resultOf(
    darts: List<ShownDart>,
    toBoard: Homography?,
    readAt: Long,
): ScoreboardState.Result =
    ScoreboardState.Result(
        score = darts.total,
        darts = darts.map { it.onScoreboard(toBoard) },
        enteredByHand = toBoard == null,
        readAt = readAt,
        noDartsFound = darts.isNotEmpty() && darts.all { it.filled },
    )

private fun ShownDart.onScoreboard(toBoard: Homography?): ScoreboardDart {
    val mm = toBoard?.let { at?.let(it::project) }
    val badgeOnly = toBoard == null || (corrected && !moved)
    val miss = score.ring == Ring.MISS
    val onBoard =
        when {
            miss -> mm?.let(::missPlacement)
            badgeOnly -> Board.bedCentre(score, mm)
            else -> mm
        }
    return ScoreboardDart(number, score, onBoard, score.takeUnless { miss }, unsure && !corrected, badgeOnly)
}

/** Half the drawn square's side: the Board, its number ring and room for a Miss beyond it. */
const val DRAWN_HALF_MM = 225.0

const val NUMBER_RADIUS_MM = 196.0

/** The number ring's outer edge: a Miss inside it is drawn where it landed. */
const val NUMBER_RING_OUTER_MM = 212.0

/** A Miss's dot is held this far inside the square, so it is drawn whole. */
private const val EDGE_MARGIN_MM = 10.0

/** A Miss called on the keypad inside a Bed is drawn just outside the double ring, never on a Bed. */
private const val CLEAR_OF_BEDS_MM = 4.0

/**
 * Where a Miss is drawn: inside the number ring at its own point (pushed off the Beds if it was
 * called a Miss inside them), beyond it on the square's edge in its own direction.
 */
fun missPlacement(mm: Point): Point {
    val radius = hypot(mm.x, mm.y)
    if (radius == 0.0) return Point(0.0, Board.OUTER_DOUBLE.outerMm + CLEAR_OF_BEDS_MM)
    val least = Board.OUTER_DOUBLE.outerMm + CLEAR_OF_BEDS_MM
    if (radius < least) return Point(mm.x * least / radius, mm.y * least / radius)
    if (radius <= NUMBER_RING_OUTER_MM) return mm
    val edge = (DRAWN_HALF_MM - EDGE_MARGIN_MM) / max(abs(mm.x), abs(mm.y))
    return Point(mm.x * edge, mm.y * edge)
}

/** One Bed as an annular sector: radii in millimetres, angles clockwise from the 20, a full ring for the bulls. */
data class BedShape(
    val innerMm: Double,
    val outerMm: Double,
    val fromDegrees: Double,
    val sweepDegrees: Double,
)

/** The Bed [score] names, the single nearer [at] where there are two; null for a Miss. */
fun bedShape(
    score: Score,
    at: Point?,
): BedShape? {
    val sector = { inner: Double, outer: Double -> segmentBed(score.number, inner, outer) }
    return when (score.ring) {
        Ring.MISS -> null
        Ring.BULL -> BedShape(0.0, Board.BULL_RING.centreMm, 0.0, 360.0)
        Ring.OUTER_BULL -> BedShape(Board.BULL_RING.centreMm, Board.OUTER_BULL_RING.centreMm, 0.0, 360.0)
        Ring.TREBLE -> sector(Board.INNER_TREBLE.centreMm, Board.OUTER_TREBLE.centreMm)
        Ring.DOUBLE -> sector(Board.INNER_DOUBLE.centreMm, Board.OUTER_DOUBLE.centreMm)
        Ring.SINGLE -> {
            val inner = at?.let { hypot(it.x, it.y) < Board.INNER_TREBLE.centreMm } ?: false
            if (inner) {
                sector(Board.OUTER_BULL_RING.centreMm, Board.INNER_TREBLE.centreMm)
            } else {
                sector(Board.OUTER_TREBLE.centreMm, Board.INNER_DOUBLE.centreMm)
            }
        }
    }
}

/**
 * Where a badge drawn alone sits so its Bed's fill shows: off a treble, a double or the bull, which
 * a badge at the centre would cover whole, into the wide single beside it; elsewhere [bedCentre].
 * The badge is [halfWidthMm] by [halfHeightMm] about its centre.
 */
fun badgeSpot(
    score: Score,
    bedCentre: Point,
    halfWidthMm: Double,
    halfHeightMm: Double,
): Point {
    val radius = hypot(bedCentre.x, bedCentre.y)
    val (x, y) = if (radius == 0.0) 0.0 to 1.0 else bedCentre.x / radius to bedCentre.y / radius
    val reach = abs(x) * halfWidthMm + abs(y) * halfHeightMm + BADGE_CLEARANCE_MM
    val at =
        when (score.ring) {
            Ring.TREBLE -> Board.OUTER_TREBLE.outerMm + reach
            Ring.DOUBLE -> Board.INNER_DOUBLE.innerMm - reach
            Ring.BULL -> Board.BULL_RING.outerMm + reach
            else -> return bedCentre
        }
    return Point(x * at, y * at)
}

private const val BADGE_CLEARANCE_MM = 2.0

fun segmentBed(
    number: Int,
    innerMm: Double,
    outerMm: Double,
): BedShape {
    val centre = Board.SEGMENT_DEGREES * Board.SEGMENTS.indexOf(number)
    return BedShape(innerMm, outerMm, centre - Board.SEGMENT_DEGREES / 2, Board.SEGMENT_DEGREES)
}
