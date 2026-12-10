package app.dartsscorer.ui.history

import android.content.Context
import android.content.res.Resources
import android.text.format.DateFormat
import app.dartsscorer.R
import app.dartsscorer.link.EditedDart
import app.dartsscorer.scoring.Point
import app.dartsscorer.scoring.Score
import app.dartsscorer.ui.visit.DartRead
import app.dartsscorer.ui.visit.ShownDart
import app.dartsscorer.ui.visit.shortName
import app.dartsscorer.ui.visit.spokenName
import app.dartsscorer.ui.visit.total
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Date

/** A stored Dart as the Visit screen draws it, its pixels scaled by [sx] and [sy] to the Photo shown. */
internal fun EditedDart.shown(
    sx: Double = 1.0,
    sy: Double = 1.0,
): ShownDart =
    ShownDart(
        number = number,
        at = if (x != null && y != null) Point(x * sx, y * sy) else null,
        score = Score(ring, segment),
        unsure = unsure,
        corrected = corrected,
        moved = moved,
        read = read?.let { DartRead(Point(it.x * sx, it.y * sy), Score(it.ring, it.segment), it.unsure) },
        filled = filled,
    )

internal fun List<EditedDart>.shown(
    sx: Double = 1.0,
    sy: Double = 1.0,
): List<ShownDart> = sortedBy { it.number }.map { it.shown(sx, sy) }

internal fun HistoryItem.day(zone: ZoneId = ZoneId.systemDefault()): LocalDate =
    Instant.ofEpochMilli(visit.readAt).atZone(zone).toLocalDate()

/** The time of day in the phone's 12- or 24-hour setting. */
internal fun Context.timeOf(item: HistoryItem): String = DateFormat.getTimeFormat(this).format(Date(item.visit.readAt))

/** *T20 · S20 · S1*, as a row shows a Visit's Darts. */
internal fun Resources.shortDarts(darts: List<ShownDart>): String = darts.joinToString(" · ") { shortName(it.score) }

internal fun HistoryItem.tag(): Int? =
    when {
        waiting -> R.string.history_tag_waiting
        visit.entered -> R.string.visit_entered_by_hand
        visit.corrected -> R.string.history_tag_corrected
        else -> null
    }

/** A row spoken whole: *21:14, 81 points: treble 20, single 20, single 1. Corrected.* */
internal fun Resources.rowDescription(
    item: HistoryItem,
    time: String,
): String {
    val darts = item.visit.darts.shown()
    val total = darts.total
    val points = getQuantityString(R.plurals.visit_points, total, total)
    val spoken =
        if (darts.isEmpty()) {
            getString(R.string.history_row_description_no_darts, time, points)
        } else {
            getString(R.string.history_row_description, time, points, darts.joinToString(", ") { spokenName(it.score) })
        }
    val tag = item.tag()?.let { getString(R.string.history_row_tag, getString(it)) }
    return listOfNotNull(spoken, tag).joinToString(" ")
}
