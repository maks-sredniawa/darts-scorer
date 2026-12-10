package app.dartsscorer.share

import app.dartsscorer.scoring.Board
import app.dartsscorer.scoring.Homography
import app.dartsscorer.scoring.Point
import app.dartsscorer.scoring.ReadRoute
import app.dartsscorer.scoring.Ring
import app.dartsscorer.scoring.Score
import app.dartsscorer.ui.visit.Crop
import app.dartsscorer.ui.visit.DartRead
import app.dartsscorer.ui.visit.PhotoSource
import app.dartsscorer.ui.visit.ShownDart
import app.dartsscorer.ui.visit.VisitOrigin
import app.dartsscorer.ui.visit.VisitPhase
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File
import java.time.LocalDate

/** `phase-S.md` §2 as an allowlist: the labels hold exactly the fields the endpoint's schema 1 names. */
class ShareLabelsTest {
    private val treble = DartRead(Point(400.0, 194.0), Score(Ring.TREBLE, 20), unsure = false, confidence = 0.9)
    private val single = DartRead(Point(420.0, 300.0), Score(Ring.SINGLE, 5), unsure = true, confidence = 0.3)
    private val gone = DartRead(Point(100.0, 100.0), Score(Ring.SINGLE, 1), unsure = true, confidence = 0.2)

    private val darts =
        listOf(
            ShownDart(1, treble.at, treble.score, read = treble),
            ShownDart(2, Point(410.0, 320.0), Score(Ring.DOUBLE, 5), corrected = true, moved = true, read = single),
            ShownDart(3, null, Score.MISS, unsure = true, filled = true),
        )
    private val scored =
        VisitPhase.Scored(
            File("photos/a.jpg"),
            800,
            600,
            Crop(0.0, 0.0, 800.0, 600.0),
            Homography.IDENTITY,
            darts,
        )
    private val origin =
        VisitOrigin(
            PhotoSource.Camera,
            ReadRoute.WholeDart,
            mapOf("top" to Point(1.0, 2.0), "bottom" to Point(3.0, 4.0)),
            listOf(treble, single, gone),
        )
    private val receipt = ShareReceipt("0f8b6c1e-2a3d-4e5f-8a9b-0c1d2e3f4a5b", "00".repeat(32))
    private val app = ShareApp("0.7.0", 412, "a".repeat(64), "b".repeat(64))

    private fun labels(
        visit: VisitPhase.Shown = scored,
        origin: VisitOrigin = this.origin,
        batch: String? = null,
    ) = ShareLabels.of(receipt, ShareConsent(1, adult = true), LocalDate.of(2026, 12, 10), app, visit, origin, batch)

    @Test
    fun `the labels carry exactly the endpoint's fields, and no others`() {
        val labels = labels()
        assertEquals(
            setOf("schema", "id", "deleteHash", "consent", "day", "app", "source", "board", "read", "darts", "total"),
            labels.keys,
        )
        assertEquals(setOf("version", "adult"), labels.obj("consent").keys)
        assertEquals(setOf("versionName", "versionCode", "models", "route"), labels.obj("app").keys)
        assertEquals(setOf("keypoint", "wholeDart"), labels.obj("app").obj("models").keys)
        assertEquals(setOf("score", "byHand"), labels.obj("total").keys)
        labels.array("read").forEach {
            assertEquals(setOf("point", "bed", "score", "confidence", "unsure"), it.jsonObject.keys)
        }
        labels.array("darts").forEach { assertEquals(setOf("point", "bed", "score", "how"), it.jsonObject.keys) }
        assertEquals("batch-id", labels(batch = "batch-id").string("batch"))
    }

    @Test
    fun `the values are the Visit's as it stands`() {
        val labels = labels()
        assertEquals("1", labels.string("schema"))
        assertEquals(receipt.id, labels.string("id"))
        assertEquals("2026-12-10", labels.string("day"))
        assertEquals("whole-dart", labels.obj("app").string("route"))
        assertEquals("camera", labels.string("source"))
        assertEquals(JsonArray(listOf(JsonPrimitive(1.0), JsonPrimitive(2.0))), labels.obj("board")["top"])
        assertEquals(listOf("T20", "S5", "S1"), labels.array("read").map { it.jsonObject.string("bed") })
        assertEquals(
            listOf("kept" to "T20", "dragged" to "D5", "miss" to "miss", "removed" to "S1"),
            labels.array("darts").map { it.jsonObject.string("how") to it.jsonObject.string("bed") },
        )
        assertEquals(JsonNull, labels.array("darts")[2].jsonObject["point"])
        assertEquals("70", labels.obj("total").string("score"))
        assertEquals("false", labels.obj("total").string("byHand"))
        assertEquals("mounted", labels(origin = origin.copy(source = PhotoSource.Mounted)).string("source"))
    }

    @Test
    fun `every one of the 80 Calibration points is sent when all of them are inliers`() {
        val all = Board.CALIBRATION_POINTS.mapIndexed { i, point -> point.name to Point(i.toDouble(), i + 0.5) }.toMap()
        assertEquals(80, all.size)
        val board =
            Json
                .parseToJsonElement(
                    labels(origin = origin.copy(calibration = all)).toString(),
                ).jsonObject
                .obj("board")
        assertEquals(all.keys, board.keys)
        assertEquals(
            JsonArray(listOf(JsonPrimitive(79.0), JsonPrimitive(79.5))),
            board[Board.CALIBRATION_POINTS.last().name],
        )
    }

    @Test
    fun `a Visit entered by hand has no Board, and its Darts came from the keypad`() {
        val entered =
            VisitPhase.Entered(
                File("photos/b.jpg"),
                800,
                600,
                listOf(ShownDart(1, null, Score(Ring.BULL), corrected = true)),
            )
        val labels =
            labels(entered, origin.copy(route = ReadRoute.Keypoint, calibration = emptyMap(), read = emptyList()))
        assertEquals(JsonPrimitive("none"), labels["board"])
        assertEquals(
            "added-keypad",
            labels
                .array("darts")
                .single()
                .jsonObject
                .string("how"),
        )
        assertEquals("true", labels.obj("total").string("byHand"))
    }

    @Test
    fun `how each Dart got there`() {
        val read = treble
        assertEquals("kept", ShareLabels.how(ShownDart(1, read.at, read.score, read = read)))
        assertEquals(
            "keypad",
            ShareLabels.how(ShownDart(1, Point(0.0, 0.0), Score(Ring.SINGLE, 1), corrected = true, read = read)),
        )
        assertEquals(
            "dragged",
            ShareLabels.how(ShownDart(1, Point(0.0, 0.0), read.score, corrected = true, moved = true, read = read)),
        )
        assertEquals(
            "tapped",
            ShareLabels.how(ShownDart(1, Point(0.0, 0.0), read.score, corrected = true, moved = true)),
        )
        assertEquals("added-keypad", ShareLabels.how(ShownDart(1, null, Score.MISS, corrected = true)))
        assertEquals("miss", ShareLabels.how(ShownDart(1, null, Score.MISS, unsure = true, filled = true)))
        assertEquals("miss", ShareLabels.how(ShownDart(1, null, Score.MISS)))
    }

    @Test
    fun `only a Photo the app took, read on this phone, with a Score, can be sent`() {
        assertNull(ShareLabels.unsendable(scored, origin))
        assertNull(ShareLabels.unsendable(scored, origin.copy(source = PhotoSource.Mounted)))
        assertEquals(Unsendable.NotTaken, ShareLabels.unsendable(scored, origin.copy(source = PhotoSource.Picked)))
        assertEquals(Unsendable.NotTaken, ShareLabels.unsendable(scored, origin.copy(source = PhotoSource.Sample)))
        assertEquals(Unsendable.NotTaken, ShareLabels.unsendable(scored, null))
        assertEquals(Unsendable.ReadElsewhere, ShareLabels.unsendable(scored, origin.copy(route = null)))
        assertEquals(
            Unsendable.ReadElsewhere,
            ShareLabels.unsendable(scored, origin.copy(read = listOf(treble.copy(confidence = null)))),
        )
        assertEquals(Unsendable.NoScore, ShareLabels.unsendable(VisitPhase.NoBoard(File("p.jpg"), 8, 8), origin))
        assertEquals(
            Unsendable.NoScore,
            ShareLabels.unsendable(VisitPhase.Entered(File("p.jpg"), 8, 8, emptyList()), origin),
        )
    }

    @Test
    fun `the delete hash is SHA-256 of the token's bytes, and a fresh receipt is random`() {
        assertEquals("66687aadf862bd776c8fc18b8e9f8e20089714856ee233b3902a591d0d5f2925", receipt.deleteHash)
        assertEquals(receipt.deleteHash, labels().string("deleteHash"))
        assertEquals("0f8b6c1e", receipt.code)
        val a = ShareReceipt.fresh()
        val b = ShareReceipt.fresh()
        assertFalse(a.id == b.id || a.token == b.token)
        assertFalse(a.toString().contains(a.token))
    }

    private fun JsonObject.obj(key: String) = getValue(key).jsonObject

    private fun JsonObject.array(key: String) = getValue(key).jsonArray

    private fun JsonObject.string(key: String) = getValue(key).jsonPrimitive.content
}
