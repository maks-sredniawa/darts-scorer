package app.dartsscorer.data

import app.dartsscorer.link.EditedDart
import app.dartsscorer.link.EditedRead
import app.dartsscorer.link.ReadDart
import app.dartsscorer.link.VisitPhoto
import app.dartsscorer.scoring.Decoding
import app.dartsscorer.scoring.Ring
import app.dartsscorer.scoring.Score
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.time.Instant
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/**
 * The JSON in the `visit` and `photo` rows: part of schema version 1, so a field is only ever added
 * with a default, and the link's own classes can change without rewriting what is stored.
 */
@Serializable
data class StoredDart(
    val number: Int,
    val x: Double? = null,
    val y: Double? = null,
    val ring: Ring,
    val segment: Int,
    val unsure: Boolean = false,
    val corrected: Boolean = false,
    val moved: Boolean = false,
    val filled: Boolean = false,
    val read: StoredRead? = null,
)

@Serializable
data class StoredRead(
    val x: Double,
    val y: Double,
    val ring: Ring,
    val segment: Int,
    val unsure: Boolean,
)

@Serializable
data class StoredReading(
    val toBoard: List<Double>? = null,
    val darts: List<StoredReadDart> = emptyList(),
)

@Serializable
data class StoredReadDart(
    val x: Double,
    val y: Double,
    val mmX: Double,
    val mmY: Double,
    val confidence: Double,
    val ring: Ring,
    val segment: Int,
)

private val json = Json { ignoreUnknownKeys = true }

internal fun encodeDarts(darts: List<EditedDart>): String = json.encodeToString(darts.map { it.stored() })

internal fun decodeDarts(text: String): List<EditedDart> =
    json.decodeFromString<List<StoredDart>>(text).map {
        it.edited()
    }

internal fun encodeReading(photo: VisitPhoto): String =
    json.encodeToString(
        StoredReading(
            photo.toBoard?.toList(),
            photo.darts.map { StoredReadDart(it.x, it.y, it.mmX, it.mmY, it.confidence, it.ring, it.segment) },
        ),
    )

internal fun decodeReading(text: String): StoredReading = json.decodeFromString(text)

internal fun StoredReading.readDarts(): List<ReadDart> =
    darts.map { ReadDart(it.x, it.y, it.mmX, it.mmY, it.confidence, it.ring, it.segment) }

private fun EditedDart.stored() =
    StoredDart(
        number,
        x,
        y,
        ring,
        segment,
        unsure,
        corrected,
        moved,
        filled,
        read?.let { StoredRead(it.x, it.y, it.ring, it.segment, it.unsure) },
    )

private fun StoredDart.edited() =
    EditedDart(
        number,
        x,
        y,
        ring,
        segment,
        unsure,
        corrected,
        moved,
        filled,
        read?.let { EditedRead(it.x, it.y, it.ring, it.segment, it.unsure) },
    )

/** A Photo's reading as revision 0 of its Visit: numbered from the top of the Photo, as the Visit screen numbers them. */
fun readingDarts(photo: VisitPhoto): List<EditedDart> =
    photo.darts
        .sortedWith(compareBy({ it.y }, { it.x }))
        .mapIndexed { i, dart ->
            val unsure = dart.confidence < Decoding.CONFIDENT
            EditedDart(
                number = i + 1,
                x = dart.x,
                y = dart.y,
                ring = dart.ring,
                segment = dart.segment,
                unsure = unsure,
                corrected = false,
                moved = false,
                filled = false,
                read = EditedRead(dart.x, dart.y, dart.ring, dart.segment, unsure),
            )
        }

fun List<EditedDart>.total(): Int = sumOf { Score(it.ring, it.segment).value }

/**
 * Whether the player changed anything the app read: a Dart corrected, moved or added, or one of the
 * [readCount] Darts read removed. *Back to the app's reading* undoes it.
 */
fun corrected(
    darts: List<EditedDart>,
    readCount: Int,
): Boolean =
    darts.any { it.corrected || it.moved || (it.read == null && !it.filled) } ||
        darts.count { it.read != null } < readCount

/** How long a Hub keeps a Photo's files (`phase-H.md` D3); the Visit stays for good. */
const val PHOTO_KEEPING_DAYS = 30L

/**
 * Whether a Photo of a Visit read at [readAt] is past keeping on [now]: read in whole days from the
 * Visit's date in [zone], never the file's, so a Photo is kept all of its 30th day after the Visit's.
 */
fun photoPastKeeping(
    readAt: Instant,
    now: Instant,
    zone: ZoneId,
): Boolean =
    ChronoUnit.DAYS.between(readAt.atZone(zone).toLocalDate(), now.atZone(zone).toLocalDate()) > PHOTO_KEEPING_DAYS
