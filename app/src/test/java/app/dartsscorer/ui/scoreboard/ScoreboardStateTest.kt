package app.dartsscorer.ui.scoreboard

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import app.dartsscorer.scoring.Board
import app.dartsscorer.scoring.Homography
import app.dartsscorer.scoring.Point
import app.dartsscorer.scoring.Ring
import app.dartsscorer.scoring.Score
import app.dartsscorer.ui.visit.Crop
import app.dartsscorer.ui.visit.HubView
import app.dartsscorer.ui.visit.MountedCameraUi
import app.dartsscorer.ui.visit.ShownDart
import app.dartsscorer.ui.visit.VisitPhase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.lang.reflect.ParameterizedType
import java.lang.reflect.Type
import java.lang.reflect.WildcardType
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max

class ScoreboardStateTest {
    private val photo = File("photos/0b7c4e1a.jpg")

    /** Photo pixels are Board millimetres, so a Dart's point is its place on the Board. */
    private val identity = Homography(doubleArrayOf(1.0, 0.0, 0.0, 0.0, 1.0, 0.0, 0.0, 0.0, 1.0))

    private val t20 = Score(Ring.TREBLE, 20)
    private val t20At = Board.bedCentre(t20)!!

    private fun boardOf(
        phase: VisitPhase,
        camera: MountedCameraUi?,
        last: ScoreboardState,
        now: Long = READ_AT,
    ) = scoreboardOf(phase, camera, last, now)

    private fun scored(vararg darts: ShownDart) =
        VisitPhase.Scored(photo, 400, 400, Crop(0.0, 0.0, 400.0, 400.0), identity, darts.toList())

    private val result = scored(ShownDart(1, t20At, t20), ShownDart(2, t20At, t20), ShownDart(3, t20At, t20))
    private val resultState = boardOf(result, null, ScoreboardState.Ready)

    @Test
    fun `no Visit since the app opened is Ready`() {
        assertEquals(ScoreboardState.Ready, boardOf(VisitPhase.Empty, null, ScoreboardState.Ready))
    }

    @Test
    fun `a result is its Score and its Darts on the Board`() {
        val state = resultState as ScoreboardState.Result
        assertEquals(180, state.score)
        assertFalse(state.enteredByHand)
        assertEquals(listOf(1, 2, 3), state.darts.map { it.number })
        state.darts.forEach {
            assertEquals(t20At, it.onBoard)
            assertEquals(t20, it.bedOf)
            assertFalse(it.badgeOnly)
        }
    }

    @Test
    fun `reading clears the last Visit`() {
        assertEquals(ScoreboardState.Reading, boardOf(VisitPhase.Reading, null, resultState))
    }

    @Test
    fun `taking with the Mounted camera is its own state, and reading wins over it`() {
        val camera = MountedCameraUi(capturing = true)
        assertEquals(ScoreboardState.Taking(1, resultState), boardOf(result, camera, resultState))
        assertEquals(ScoreboardState.Reading, boardOf(VisitPhase.Reading, camera, resultState))
        val hub = camera.copy(hub = HubView(camerasPaired = 3, camerasConnected = 2))
        assertEquals(ScoreboardState.Taking(2, resultState), boardOf(result, hub, resultState))
        val several = camera.copy(count = 3)
        assertEquals(ScoreboardState.Taking(3, resultState), boardOf(result, several, resultState))
    }

    @Test
    fun `a camera error, a cancelled Photo and Next Visit keep the last Visit`() {
        val failed = MountedCameraUi(capturing = false)
        assertEquals(resultState, boardOf(result, failed, ScoreboardState.Taking(1, resultState)))
        assertEquals(resultState, boardOf(result, null, resultState))
        assertEquals(resultState, boardOf(VisitPhase.Empty, null, resultState))
        val noBoard = boardOf(VisitPhase.NoBoard(photo, 400, 400), null, resultState)
        assertEquals(noBoard, boardOf(VisitPhase.Empty, null, noBoard))
    }

    @Test
    fun `a camera error after the app reopened on an Empty Visit goes back to the last Visit, not Ready`() {
        val capturing = MountedCameraUi(capturing = true)
        val taking = boardOf(VisitPhase.Empty, capturing, resultState)
        assertEquals(ScoreboardState.Taking(1, resultState), taking)
        assertEquals(resultState, boardOf(VisitPhase.Empty, MountedCameraUi(capturing = false), taking))
        val noBoard = boardOf(VisitPhase.NoBoard(photo, 400, 400), null, resultState)
        assertEquals(noBoard, boardOf(VisitPhase.Empty, null, boardOf(VisitPhase.Empty, capturing, noBoard)))
        val fromReady = boardOf(VisitPhase.Empty, capturing, ScoreboardState.Reading)
        assertEquals(ScoreboardState.Ready, boardOf(VisitPhase.Empty, null, fromReady))
    }

    @Test
    fun `a Visit keeps the time it was read through corrections, a capture and a later show`() {
        val later = READ_AT + 60_000
        assertEquals(READ_AT, (resultState as ScoreboardState.Result).readAt)
        val corrected = boardOf(scored(ShownDart(1, t20At, t20, corrected = true)), null, resultState, later)
        assertEquals(READ_AT, (corrected as ScoreboardState.Result).readAt)
        val taking = boardOf(result, MountedCameraUi(capturing = true), resultState, later)
        assertEquals(resultState, boardOf(result, null, taking, later))
        assertEquals(resultState, boardOf(VisitPhase.Empty, null, resultState, later))
        val next = boardOf(result, null, boardOf(VisitPhase.Reading, null, resultState, later), later)
        assertEquals(later, (next as ScoreboardState.Result).readAt)
    }

    @Test
    fun `an Empty Visit after a reading is Ready, not the Visit before it`() {
        assertEquals(ScoreboardState.Ready, boardOf(VisitPhase.Empty, null, ScoreboardState.Reading))
    }

    @Test
    fun `no Board found, then entered by hand`() {
        assertEquals(ScoreboardState.NoBoard, boardOf(VisitPhase.NoBoard(photo, 400, 400), null, resultState))
        val entered =
            VisitPhase.Entered(
                photo,
                400,
                400,
                listOf(ShownDart(1, null, t20, corrected = true), ShownDart(2, null, Score.MISS)),
            )
        val state = boardOf(entered, null, ScoreboardState.NoBoard) as ScoreboardState.Result
        assertTrue(state.enteredByHand)
        assertEquals(60, state.score)
        assertEquals(Board.bedCentre(t20), state.darts[0].onBoard)
        assertTrue(state.darts[0].badgeOnly)
        assertNull(state.darts[1].onBoard)
        assertNull(state.darts[1].bedOf)
    }

    @Test
    fun `no Darts found is Score 0 and says so`() {
        val filled = (1..3).map { ShownDart(it, null, Score.MISS, unsure = true, filled = true) }
        val state = boardOf(scored(*filled.toTypedArray()), null, ScoreboardState.Ready) as ScoreboardState.Result
        assertEquals(0, state.score)
        assertTrue(state.noDartsFound)
        state.darts.forEach { assertNull("a filled Miss has no place", it.onBoard) }
    }

    @Test
    fun `an unsure Dart stays unsure until it is corrected`() {
        val unsure = ShownDart(2, t20At, t20, unsure = true)
        val state = boardOf(scored(unsure), null, ScoreboardState.Ready) as ScoreboardState.Result
        assertTrue(state.darts.single().unsure)
        val corrected = boardOf(scored(unsure.copy(corrected = true)), null, state) as ScoreboardState.Result
        assertFalse(corrected.darts.single().unsure)
    }

    @Test
    fun `a keypad correction is a badge at its Bed's centre with no dot, a dragged one keeps its dot`() {
        val near = Point(0.0, 140.0)
        val keypad = ShownDart(1, near, Score(Ring.SINGLE, 5), corrected = true)
        val dragged = ShownDart(2, near, Board.score(near), corrected = true, moved = true)
        val state = boardOf(scored(keypad, dragged), null, ScoreboardState.Ready) as ScoreboardState.Result
        assertTrue(state.darts[0].badgeOnly)
        assertEquals(Board.bedCentre(Score(Ring.SINGLE, 5), near), state.darts[0].onBoard)
        assertFalse(state.darts[1].badgeOnly)
        assertEquals(near, state.darts[1].onBoard)
    }

    @Test
    fun `a Miss is drawn where it landed in the number ring, with no Bed`() {
        val landed = Point(0.0, 190.0)
        val state =
            boardOf(
                scored(ShownDart(1, landed, Score.MISS)),
                null,
                ScoreboardState.Ready,
            ) as ScoreboardState.Result
        assertEquals(landed, state.darts.single().onBoard)
        assertNull(state.darts.single().bedOf)
    }

    @Test
    fun `the Miss placement is its own point in the number ring, on the square's edge beyond it`() {
        assertEquals(Point(0.0, 190.0), missPlacement(Point(0.0, 190.0)))
        listOf(Point(0.0, 300.0), Point(260.0, 240.0), Point(-500.0, -20.0), Point(1000.0, 1000.0)).forEach { far ->
            val placed = missPlacement(far)
            val edge = max(abs(placed.x), abs(placed.y))
            assertTrue("$far held inside the square", edge < DRAWN_HALF_MM && edge > NUMBER_RING_OUTER_MM)
            assertEquals("$far keeps its direction", Math.atan2(far.x, far.y), Math.atan2(placed.x, placed.y), 1e-9)
        }
    }

    @Test
    fun `a Miss is never drawn inside a scoring Bed`() {
        val angles = 0 until 360 step 7
        val radii = listOf(0.0, 1.0, 50.0, 110.0, 165.0, 169.9, 171.0, 180.0, 211.0, 240.0, 400.0)
        for (degrees in angles) {
            for (radius in radii) {
                val placed = missPlacement(Board.point(radius, degrees.toDouble()))
                assertEquals("$radius mm at $degrees°", Score.MISS, Board.score(placed))
                assertTrue(hypot(placed.x, placed.y) > Board.OUTER_DOUBLE.outerMm)
            }
        }
    }

    @Test
    fun `a badge drawn alone leaves its treble, double or bull showing, and sits at a wide Bed's centre`() {
        val badges = listOf(17.0 to 17.0, 22.0 to 17.0, 30.0 to 20.0)
        val narrow =
            Board.SEGMENTS.flatMap { listOf(Score(Ring.TREBLE, it), Score(Ring.DOUBLE, it)) } + Score.BULL
        for (score in narrow) {
            val centre = Board.bedCentre(score)!!
            for ((halfWidth, halfHeight) in badges) {
                val spot = badgeSpot(score, centre, halfWidth, halfHeight)
                for (i in 0..10) {
                    for (j in 0..10) {
                        val x = spot.x - halfWidth + 2 * halfWidth * i / 10
                        val y = spot.y - halfHeight + 2 * halfHeight * j / 10
                        assertNotEquals(
                            "$score's badge $halfWidth by $halfHeight at ($x, $y)",
                            score,
                            Board.score(x, y),
                        )
                    }
                }
                assertTrue("$score's badge stays on the Board", hypot(spot.x, spot.y) < Board.OUTER_DOUBLE.outerMm)
            }
        }
        val single = Score(Ring.SINGLE, 20)
        val singleCentre = Board.bedCentre(single)!!
        assertEquals(singleCentre, badgeSpot(single, singleCentre, 17.0, 17.0))
    }

    @Test
    fun `badges entered by hand never cover one another, nor a treble, double or bull they mark`() {
        val canvas = Size(1080f, 1080f)
        val scale = canvas.width / (2 * DRAWN_HALF_MM).toFloat()
        val at = { p: Point ->
            Offset(
                canvas.width / 2 + p.x.toFloat() * scale,
                canvas.height / 2 - p.y.toFloat() * scale,
            )
        }
        val tall = 34f * scale
        val twenties = listOf(Score(Ring.SINGLE, 20), t20, Score(Ring.DOUBLE, 20))
        val bulls = listOf(Score.BULL, Score.OUTER_BULL)
        val visits =
            listOf(twenties, bulls).flatMap { kinds ->
                kinds.flatMap { a -> kinds.flatMap { b -> kinds.map { c -> listOf(a, b, c) } } }
            }
        for (scores in visits) {
            for (wide in listOf(tall, 1.4f * tall)) {
                val darts =
                    scores.mapIndexed { index, score ->
                        ScoreboardDart(
                            index + 1,
                            score,
                            Board.bedCentre(score),
                            score,
                            unsure = false,
                            badgeOnly = true,
                        )
                    }
                val rects = badgeRects(darts, darts.map { Size(wide, tall) }, at, scale, canvas, ringOuter = 20f)
                for (i in rects.indices) {
                    for (j in i + 1 until rects.size) {
                        assertFalse("$scores, $wide wide: ${i + 1} on ${j + 1}", rects[i].overlaps(rects[j]))
                    }
                    val score = scores[i]
                    if (score.ring == Ring.SINGLE || score.ring == Ring.OUTER_BULL) continue
                    for (u in 0..10) {
                        for (v in 0..10) {
                            val x = (rects[i].left + rects[i].width * u / 10 - canvas.width / 2) / scale
                            val y = (canvas.height / 2 - rects[i].top - rects[i].height * v / 10) / scale
                            assertNotEquals(
                                "$scores: ${i + 1} covers its Bed",
                                score,
                                Board.score(x.toDouble(), y.toDouble()),
                            )
                        }
                    }
                }
            }
        }
    }

    @Test
    fun `the single filled is the one nearer the Dart`() {
        val five = Score(Ring.SINGLE, 5)
        assertEquals(
            Board.INNER_TREBLE.centreMm,
            bedShape(five, Board.bedCentre(five, Point(0.0, 50.0)))!!.outerMm,
            1e-9,
        )
        assertEquals(Board.INNER_DOUBLE.centreMm, bedShape(five, Board.bedCentre(five))!!.outerMm, 1e-9)
        assertNull(bedShape(Score.MISS, null))
        assertNotEquals(bedShape(Score.BULL, null), bedShape(Score.OUTER_BULL, null))
    }

    @Test
    fun `no field of the Scoreboard's state can hold a Photo`() {
        val refused =
            listOf(File::class.java, ByteArray::class.java)
        val refusedNames =
            setOf("android.graphics.Bitmap", "androidx.compose.ui.graphics.ImageBitmap", "android.net.Uri")
        val seen = mutableSetOf<Type>()

        fun walk(
            type: Type,
            path: String,
        ) {
            if (!seen.add(type)) return
            when (type) {
                is ParameterizedType -> {
                    walk(type.rawType, path)
                    type.actualTypeArguments.forEach { walk(it, "$path<>") }
                }
                is WildcardType -> type.upperBounds.forEach { walk(it, path) }
                is Class<*> -> {
                    assertFalse("$path is a ${type.name}", refused.any { it.isAssignableFrom(type) } || type.isArray)
                    var ancestor: Class<*>? = type
                    while (ancestor != null) {
                        assertFalse("$path is a ${ancestor.name}", ancestor.name in refusedNames)
                        ancestor = ancestor.superclass
                    }
                    if (type.name.startsWith("app.dartsscorer.")) {
                        type.declaredFields
                            .filter {
                                !java.lang.reflect.Modifier
                                    .isStatic(it.modifiers)
                            }.forEach { walk(it.genericType, "$path.${it.name}") }
                    }
                }
            }
        }
        val states =
            ScoreboardState::class.java.declaredClasses.filter {
                ScoreboardState::class.java.isAssignableFrom(
                    it,
                )
            }
        assertEquals(5, states.size)
        states.forEach { walk(it, it.simpleName) }
        assertTrue("the walk reached the Darts", ScoreboardDart::class.java in seen)
    }

    private companion object {
        const val READ_AT = 1_765_000_000_000L
    }
}
