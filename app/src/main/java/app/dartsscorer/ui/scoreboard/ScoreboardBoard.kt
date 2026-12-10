package app.dartsscorer.ui.scoreboard

import androidx.compose.foundation.Canvas
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import app.dartsscorer.R
import app.dartsscorer.scoring.Board
import app.dartsscorer.scoring.Point
import app.dartsscorer.scoring.Score
import app.dartsscorer.ui.visit.BadgeObstacles
import app.dartsscorer.ui.visit.badgeBeside
import app.dartsscorer.ui.visit.badgeOn
import app.dartsscorer.ui.visit.badgeOnClear
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/** The drawn Board (`phase-T.md` §2): a schematic from `scoring/Board.kt`, every colour from the theme. */
@Composable
fun ScoreboardBoard(
    darts: List<ScoreboardDart>,
    sizes: ScoreboardSizes,
    resting: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val numberStyle = with(density) { TextStyle(fontSize = sizes.boardNumber.toSp()) }
    val badgeStyle = with(density) { TextStyle(fontSize = sizes.badge.toSp(), fontWeight = FontWeight.Bold) }
    val resources = LocalResources.current
    val badgeText = { dart: ScoreboardDart ->
        if (dart.unsure) resources.getString(R.string.scoreboard_unsure_badge, dart.number) else "${dart.number}"
    }
    Canvas(modifier) {
        val scale = size.minDimension / (2 * DRAWN_HALF_MM).toFloat()
        val at = { p: Point -> Offset(center.x + p.x.toFloat() * scale, center.y - p.y.toFloat() * scale) }
        val wire = maxOf(2f, Board.WIRE_MM.toFloat() * scale)
        drawBeds(colors, scale)
        drawWires(colors, scale, wire)
        drawNumbers(colors, measurer, numberStyle, at)
        drawDarts(darts, colors, measurer, badgeStyle, badgeText, sizes, resting, scale, wire, at)
    }
}

private fun DrawScope.sector(
    shape: BedShape,
    scale: Float,
): Path {
    val outer = shape.outerMm.toFloat() * scale
    val inner = shape.innerMm.toFloat() * scale
    val start = (shape.fromDegrees - 90).toFloat()
    val sweep = shape.sweepDegrees.toFloat()
    return Path().apply {
        if (sweep >= 360f) {
            addOval(Rect(center, outer))
            if (inner > 0f) addOval(Rect(center, inner))
            fillType = PathFillType.EvenOdd
        } else {
            arcTo(Rect(center, outer), start, sweep, forceMoveTo = true)
            arcTo(Rect(center, inner), start + sweep, -sweep, forceMoveTo = false)
            close()
        }
    }
}

private fun DrawScope.drawBeds(
    colors: ColorScheme,
    scale: Float,
) {
    Board.SEGMENTS.forEachIndexed { index, number ->
        val even = index % 2 == 0
        val single = if (even) colors.surfaceContainerLow else colors.surfaceContainerHigh
        val ring = if (even) colors.surfaceContainerHighest else colors.surfaceContainer
        listOf(
            Board.OUTER_BULL_RING to Board.INNER_TREBLE to single,
            Board.INNER_TREBLE to Board.OUTER_TREBLE to ring,
            Board.OUTER_TREBLE to Board.INNER_DOUBLE to single,
            Board.INNER_DOUBLE to Board.OUTER_DOUBLE to ring,
        ).forEach { (wires, fill) ->
            drawPath(sector(segmentBed(number, wires.first.centreMm, wires.second.centreMm), scale), fill)
        }
    }
    drawCircle(colors.surfaceContainerHighest, Board.OUTER_BULL_RING.centreMm.toFloat() * scale)
    drawCircle(colors.surfaceBright, Board.BULL_RING.centreMm.toFloat() * scale)
}

private fun DrawScope.drawWires(
    colors: ColorScheme,
    scale: Float,
    wire: Float,
) {
    listOf(
        Board.BULL_RING,
        Board.OUTER_BULL_RING,
        Board.INNER_TREBLE,
        Board.OUTER_TREBLE,
        Board.INNER_DOUBLE,
        Board.OUTER_DOUBLE,
    ).forEach { drawCircle(colors.outline, it.centreMm.toFloat() * scale, style = Stroke(wire)) }
    Board.SEGMENTS.indices.forEach { index ->
        val degrees = Board.boundaryDegrees(index)
        val from = Board.point(Board.OUTER_BULL_RING.centreMm, degrees)
        val to = Board.point(Board.OUTER_DOUBLE.centreMm, degrees)
        drawLine(
            colors.outline,
            Offset(center.x + from.x.toFloat() * scale, center.y - from.y.toFloat() * scale),
            Offset(center.x + to.x.toFloat() * scale, center.y - to.y.toFloat() * scale),
            wire,
        )
    }
}

private fun DrawScope.drawNumbers(
    colors: ColorScheme,
    measurer: TextMeasurer,
    style: TextStyle,
    at: (Point) -> Offset,
) {
    Board.SEGMENTS.forEachIndexed { index, number ->
        val text = measurer.measure("$number", style)
        val centre = at(Board.point(NUMBER_RADIUS_MM, Board.SEGMENT_DEGREES * index))
        drawText(
            text,
            colors.onSurfaceVariant,
            centre - Offset(text.size.width / 2f, text.size.height / 2f),
        )
    }
}

private fun DrawScope.drawDarts(
    darts: List<ScoreboardDart>,
    colors: ColorScheme,
    measurer: TextMeasurer,
    style: TextStyle,
    badgeText: (ScoreboardDart) -> String,
    sizes: ScoreboardSizes,
    resting: Boolean,
    scale: Float,
    wire: Float,
    at: (Point) -> Offset,
) {
    val ink = if (resting) colors.onSurfaceVariant else colors.onSurface
    darts.forEach { dart ->
        val shape = dart.bedOf?.let { bedShape(it, dart.onBoard) } ?: return@forEach
        val path = sector(shape, scale)
        val outline = if (resting) colors.onSurfaceVariant else colors.primary
        val dashes = if (dart.unsure) PathEffect.dashPathEffect(floatArrayOf(3 * wire, 2 * wire)) else null
        if (!dart.unsure && !resting) drawPath(path, colors.primaryContainer)
        drawPath(path, outline, style = Stroke(width = 2 * wire, pathEffect = dashes))
    }
    val placed = darts.filter { it.onBoard != null }
    val dots = placed.filter { !it.badgeOnly }
    val keyline = sizes.dot / 3
    val ringOuter = sizes.ring + keyline
    dots.forEach { dart ->
        val centre = at(dart.onBoard!!)
        if (dart.unsure) {
            val dashes = wholeDashes(sizes.ring, wire)
            drawCircle(
                colors.surfaceContainerLowest,
                sizes.ring,
                centre,
                style = Stroke(wire + 2 * keyline, pathEffect = dashes),
            )
            drawCircle(ink, sizes.ring, centre, style = Stroke(wire, pathEffect = dashes))
        }
        drawCircle(colors.surfaceContainerLowest, sizes.dot + keyline, centre)
        drawCircle(ink, sizes.dot, centre)
    }
    val badged = placed.sortedWith(compareBy({ !it.badgeOnly }, { it.number }))
    val texts = badged.map { measurer.measure(badgeText(it), style) }
    val outers =
        texts.map { text ->
            val height = text.size.height.toFloat()
            Size(maxOf(height, text.size.width + 2 * sizes.steps.hair) + 2 * keyline, height + 2 * keyline)
        }
    badgeRects(badged, outers, at, scale, size, ringOuter).forEachIndexed { index, rect ->
        drawBadge(rect, texts[index], badged[index].unsure, resting, keyline, colors)
    }
}

/** Each of [darts]' badges, [outers] in size, placed in that order so each clears the badges before it and every dot. */
internal fun badgeRects(
    darts: List<ScoreboardDart>,
    outers: List<Size>,
    at: (Point) -> Offset,
    scale: Float,
    canvas: Size,
    ringOuter: Float,
): List<Rect> {
    val dots = darts.filter { !it.badgeOnly }
    val badges = mutableListOf<Rect>()
    darts.forEachIndexed { index, dart ->
        val badge = outers[index]
        val obstacles = BadgeObstacles(dots.filter { it !== dart }.map { at(it.onBoard!!) }, ringOuter, badges.toList())
        badges +=
            if (dart.badgeOnly) {
                badgeAlone(dart, badge, at, scale, canvas, obstacles)
            } else {
                badgeBeside(at(dart.onBoard!!), badge, ringOuter, canvas, obstacles)
            }
    }
    return badges
}

/**
 * At [badgeSpot], or turned about the Board's centre to the nearest clear spot at the same reach,
 * which still leaves a treble, double or bull showing where a straight move off a badge might not.
 */
private fun badgeAlone(
    dart: ScoreboardDart,
    badge: Size,
    at: (Point) -> Offset,
    scale: Float,
    canvas: Size,
    obstacles: BadgeObstacles,
): Rect {
    val halfWidth = badge.width / 2.0 / scale
    val halfHeight = badge.height / 2.0 / scale
    val from = if (dart.score == Score.BULL) Point(0.0, 1.0) else dart.onBoard!!
    val spotTurned = { degrees: Double -> at(badgeSpot(dart.score, from.turned(degrees), halfWidth, halfHeight)) }
    return TURNS
        .asSequence()
        .map { badgeOn(spotTurned(it), badge, canvas) }
        .firstOrNull { !obstacles.hit(it) }
        ?: badgeOnClear(spotTurned(0.0), badge, canvas, obstacles)
}

private val TURNS = listOf(0.0) + (1..18).flatMap { listOf(it * 10.0, -it * 10.0) }

private fun Point.turned(degrees: Double): Point {
    val radians = Math.toRadians(degrees)
    return Point(x * cos(radians) - y * sin(radians), x * sin(radians) + y * cos(radians))
}

private fun DrawScope.drawBadge(
    outer: Rect,
    text: TextLayoutResult,
    unsure: Boolean,
    resting: Boolean,
    keyline: Float,
    colors: ColorScheme,
) {
    val inner = outer.deflate(keyline)
    val (fill, ink) =
        when {
            resting -> Color.Transparent to colors.onSurfaceVariant
            unsure -> colors.tertiaryContainer to colors.onTertiaryContainer
            else -> colors.inverseSurface to colors.inverseOnSurface
        }
    drawRoundRect(colors.surfaceContainerLowest, outer.topLeft, outer.size, CornerRadius(outer.height / 2))
    if (resting) {
        drawRoundRect(ink, inner.topLeft, inner.size, CornerRadius(inner.height / 2), style = Stroke(keyline))
    } else {
        drawRoundRect(fill, inner.topLeft, inner.size, CornerRadius(inner.height / 2))
    }
    drawText(text, ink, outer.center - Offset(text.size.width / 2f, text.size.height / 2f))
}

/** Stretched to a whole number of dashes, so no short one is left where the circle closes. */
private fun wholeDashes(
    radius: Float,
    wire: Float,
): PathEffect {
    val period = 5 * wire
    val circumference = 2 * PI.toFloat() * radius
    val stretch = circumference / ((circumference / period).roundToInt().coerceAtLeast(1) * period)
    return PathEffect.dashPathEffect(floatArrayOf(3 * wire * stretch, 2 * wire * stretch))
}
