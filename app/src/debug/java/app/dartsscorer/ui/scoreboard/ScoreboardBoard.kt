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
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import app.dartsscorer.scoring.Board
import app.dartsscorer.scoring.Point
import app.dartsscorer.ui.visit.BadgeObstacles
import app.dartsscorer.ui.visit.badgeBeside
import app.dartsscorer.ui.visit.badgeOnClear
import kotlin.math.PI
import kotlin.math.roundToInt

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
    Canvas(modifier) {
        val scale = size.minDimension / (2 * DRAWN_HALF_MM).toFloat()
        val at = { p: Point -> Offset(center.x + p.x.toFloat() * scale, center.y - p.y.toFloat() * scale) }
        val wire = maxOf(2f, Board.WIRE_MM.toFloat() * scale)
        drawBeds(colors, scale)
        drawWires(colors, scale, wire)
        drawNumbers(colors, measurer, numberStyle, at)
        drawDarts(darts, colors, measurer, badgeStyle, sizes, resting, scale, wire, at)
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
    val canvas = size
    val badges = mutableListOf<Rect>()
    placed
        .sortedWith(compareBy({ !it.badgeOnly }, { it.number }))
        .forEach { dart ->
            val centre = at(dart.onBoard!!)
            val text = measurer.measure(if (dart.unsure) "${dart.number}?" else "${dart.number}", style)
            val height = text.size.height.toFloat()
            val badge = Size(maxOf(height, text.size.width + 2 * sizes.steps.hair) + 2 * keyline, height + 2 * keyline)
            val others = dots.filter { it !== dart }.map { at(it.onBoard!!) }
            val rect =
                if (dart.badgeOnly) {
                    val spot =
                        badgeSpot(
                            dart.score,
                            dart.onBoard!!,
                            badge.width / 2.0 / scale,
                            badge.height / 2.0 / scale,
                        )
                    badgeOnClear(at(spot), badge, canvas, others, ringOuter)
                } else {
                    badgeBeside(centre, badge, ringOuter, canvas, BadgeObstacles(others, ringOuter, badges))
                }
            badges += rect
            drawBadge(rect, text, dart.unsure, resting, keyline, colors)
        }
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
