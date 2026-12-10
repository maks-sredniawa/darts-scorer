package app.dartsscorer.share

import app.dartsscorer.scoring.Point
import app.dartsscorer.scoring.Ring
import app.dartsscorer.ui.visit.PhotoSource
import app.dartsscorer.ui.visit.ShownDart
import app.dartsscorer.ui.visit.VisitOrigin
import app.dartsscorer.ui.visit.VisitPhase
import app.dartsscorer.ui.visit.total
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import java.time.LocalDate

/** The terms a Photo is sent under: the consent version accepted, and the 18+ tick. */
data class ShareConsent(
    val version: Int,
    val adult: Boolean,
)

/** The build that read the Photo: its version and the SHA-256 of each model file it ships. */
data class ShareApp(
    val versionName: String,
    val versionCode: Int,
    val keypointModel: String,
    val wholeDartModel: String,
)

/** Why the Visit on screen cannot be sent. */
enum class Unsendable {
    /** Picked from the gallery, or the Sample (`phase-S.md` D3). */
    NotTaken,

    /** Read by another phone, whose route and confidences this one does not have (§2, *On a Remote*). */
    ReadElsewhere,

    /** No Board found and no Score entered (D18). */
    NoScore,
}

/**
 * A Sent Photo's labels file, `phase-S.md` §2: exactly the fields the endpoint's schema 1 allows,
 * each written here by name, so nothing reaches it that the list does not name.
 */
object ShareLabels {
    const val SCHEMA = 1

    fun unsendable(
        visit: VisitPhase,
        origin: VisitOrigin?,
    ): Unsendable? =
        when {
            visit !is VisitPhase.Shown || (visit is VisitPhase.Entered && visit.darts.isEmpty()) -> Unsendable.NoScore
            origin == null || origin.source !in TAKEN -> Unsendable.NotTaken
            origin.route == null || origin.read.any { it.confidence == null } -> Unsendable.ReadElsewhere
            else -> null
        }

    fun of(
        receipt: ShareReceipt,
        consent: ShareConsent,
        day: LocalDate,
        app: ShareApp,
        visit: VisitPhase.Shown,
        origin: VisitOrigin,
        batch: String? = null,
    ): JsonObject {
        check(unsendable(visit, origin) == null) { "not a Visit that can be sent" }
        val removed = origin.read.filter { read -> visit.darts.none { it.read == read } }
        return buildJsonObject {
            put("schema", SCHEMA)
            put("id", receipt.id)
            put("deleteHash", receipt.deleteHash)
            putJsonObject("consent") {
                put("version", consent.version)
                put("adult", consent.adult)
            }
            batch?.let { put("batch", it) }
            put("day", day.toString())
            putJsonObject("app") {
                put("versionName", app.versionName)
                put("versionCode", app.versionCode)
                putJsonObject("models") {
                    put("keypoint", app.keypointModel)
                    put("wholeDart", app.wholeDartModel)
                }
                put("route", checkNotNull(origin.route).token)
            }
            put("source", if (origin.source == PhotoSource.Mounted) "mounted" else "camera")
            put("board", board(visit, origin))
            put(
                "read",
                JsonArray(
                    origin.read.map { read ->
                        buildJsonObject {
                            put("point", read.at.json())
                            put("bed", read.score.token)
                            put("score", read.score.value)
                            put("confidence", checkNotNull(read.confidence).coerceIn(0.0, 1.0))
                            put("unsure", read.unsure)
                        }
                    },
                ),
            )
            put(
                "darts",
                JsonArray(
                    visit.darts.map { dart ->
                        buildJsonObject {
                            put("point", dart.at?.json() ?: JsonNull)
                            put("bed", dart.score.token)
                            put("score", dart.score.value)
                            put("how", how(dart))
                        }
                    } +
                        removed.map { read ->
                            buildJsonObject {
                                put("point", read.at.json())
                                put("bed", read.score.token)
                                put("score", read.score.value)
                                put("how", "removed")
                            }
                        },
                ),
            )
            putJsonObject("total") {
                put("score", visit.darts.total)
                put("byHand", visit is VisitPhase.Entered)
            }
        }
    }

    /**
     * `keypad` marks a read Dart whose Score the player set, drawn at its bed's centre; `tapped` a new
     * Dart placed where the Photo was tapped; `miss` a Miss standing in for a Dart the model did not find.
     */
    internal fun how(dart: ShownDart): String =
        when {
            dart.filled -> "miss"
            dart.read != null && !dart.corrected -> "kept"
            dart.moved -> if (dart.read != null) "dragged" else "tapped"
            dart.read != null -> "keypad"
            !dart.corrected && dart.score.ring == Ring.MISS -> "miss"
            else -> "added-keypad"
        }

    private fun board(
        visit: VisitPhase.Shown,
        origin: VisitOrigin,
    ) = if (visit !is VisitPhase.Scored || origin.calibration.isEmpty()) {
        JsonPrimitive("none")
    } else {
        JsonObject(origin.calibration.mapValues { (_, point) -> point.json() })
    }

    private fun Point.json() = JsonArray(listOf(JsonPrimitive(x), JsonPrimitive(y)))

    private val TAKEN = setOf(PhotoSource.Camera, PhotoSource.Mounted)
}
