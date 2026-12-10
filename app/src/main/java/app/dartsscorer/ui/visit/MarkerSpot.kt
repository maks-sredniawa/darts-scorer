package app.dartsscorer.ui.visit

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import kotlin.math.sqrt

/** A Dart's marker on the screen: [at] is the Dart, [badge] its number and Score's badge, keyline included. */
internal data class MarkerSpot(
    val at: Offset,
    val badge: Rect,
)

/** What a badge must not cover: the other Darts' rings, each [ringRadius] about its centre, and the badges already placed. */
internal data class BadgeObstacles(
    val rings: List<Offset> = emptyList(),
    val ringRadius: Float = 0f,
    val badges: List<Rect> = emptyList(),
) {
    fun hit(rect: Rect): Boolean = badges.any { it.overlaps(rect) } || rings.any { rect.touchesCircle(it, ringRadius) }
}

/** Placed as `docs/phase-1.md` §3 describes a badge. */
internal fun badgeBeside(
    at: Offset,
    badge: Size,
    ringOuter: Float,
    canvas: Size,
    obstacles: BadgeObstacles = BadgeObstacles(),
): Rect {
    val halfWidth = badge.width / 2
    val halfHeight = badge.height / 2
    val reach = (ringOuter + halfHeight) / sqrt(2f)
    val toCentre = reach + halfWidth - halfHeight
    val bounds = Rect(Offset.Zero, canvas)

    fun corner(
        right: Boolean,
        up: Boolean,
    ) = Rect(
        Offset(if (right) at.x + toCentre else at.x - toCentre, if (up) at.y - reach else at.y + reach) -
            Offset(halfWidth, halfHeight),
        badge,
    )
    CORNERS
        .map { (right, up) -> corner(right, up) }
        .firstOrNull { bounds.containsRect(it) && !obstacles.hit(it) }
        ?.let { return it }
    val right = at.x + toCentre + halfWidth <= canvas.width
    val up = at.y - reach - halfHeight >= 0
    return badgeOn(corner(right, up).center, badge, canvas)
}

private val CORNERS = listOf(true to true, true to false, false to true, false to false)

private fun Rect.containsRect(other: Rect): Boolean =
    other.left >= left && other.top >= top && other.right <= right && other.bottom <= bottom

private fun Rect.touchesCircle(
    centre: Offset,
    radius: Float,
): Boolean {
    val nearest = Offset(centre.x.coerceIn(left, right), centre.y.coerceIn(top, bottom))
    return (nearest - centre).getDistance() < radius
}

/**
 * A badge drawn alone, centred on [centre] but moved the shortest straight distance clear of the
 * [obstacles] it would cover, so a keypad correction into a bed that holds a measured Dart does not
 * hide that Dart's tip, and two badges alone in one bed do not stack.
 */
internal fun badgeOnClear(
    centre: Offset,
    badge: Size,
    canvas: Size,
    obstacles: BadgeObstacles,
): Rect {
    val placed = badgeOn(centre, badge, canvas)
    if (!obstacles.hit(placed)) return placed
    val moved =
        obstacles
            .shiftsOff(placed)
            .sortedBy { it.getDistance() }
            .map { badgeOn(placed.center + it, badge, canvas) }
    return moved.firstOrNull { !obstacles.hit(it) } ?: moved.first()
}

private fun BadgeObstacles.shiftsOff(rect: Rect): List<Offset> {
    val offRings =
        rings.filter { rect.touchesCircle(it, ringRadius) }.flatMap {
            listOf(
                Offset(it.x + ringRadius - rect.left, 0f),
                Offset(it.x - ringRadius - rect.right, 0f),
                Offset(0f, it.y + ringRadius - rect.top),
                Offset(0f, it.y - ringRadius - rect.bottom),
            )
        }
    val offBadges =
        badges.filter { it.overlaps(rect) }.flatMap {
            listOf(
                Offset(it.right - rect.left, 0f),
                Offset(it.left - rect.right, 0f),
                Offset(0f, it.bottom - rect.top),
                Offset(0f, it.top - rect.bottom),
            )
        }
    return offRings + offBadges
}

internal fun badgeOn(
    centre: Offset,
    badge: Size,
    canvas: Size,
): Rect {
    val halfWidth = badge.width / 2
    val halfHeight = badge.height / 2
    val inside =
        Offset(
            centre.x.coerceAtMost(canvas.width - halfWidth).coerceAtLeast(halfWidth),
            centre.y.coerceAtMost(canvas.height - halfHeight).coerceAtLeast(halfHeight),
        )
    return Rect(inside - Offset(halfWidth, halfHeight), badge)
}

/** The index of the marker a [tap] opens: one whose badge it is inside or within [reach] of its Dart, the nearest winning. */
internal fun List<MarkerSpot>.hitBy(
    tap: Offset,
    reach: Float,
): Int? =
    withIndex()
        .mapNotNull { (index, spot) ->
            val distance = if (spot.badge.contains(tap)) 0f else (spot.at - tap).getDistance()
            (index to distance).takeIf { distance <= reach }
        }.minByOrNull { it.second }
        ?.first
