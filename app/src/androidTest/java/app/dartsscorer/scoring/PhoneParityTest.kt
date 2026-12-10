package app.dartsscorer.scoring

import android.content.Context
import android.util.Log
import androidx.core.net.toUri
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.dartsscorer.media.MediaFiles
import app.dartsscorer.media.MediaKind
import kotlinx.coroutines.test.runTest
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import kotlin.math.hypot

/**
 * Phase 1's gate (phase-1.md §1), and phase W's when `expected.json` names a whole-dart run
 * (phase-W.md §1): then the app's route (phase-W.md §5) picks the second pass, as Python's did.
 * Driven by `darts-ml phone-parity`, which pushes the Photos and Python's results into the app's
 * external files and runs one method at a time. Without them both methods are skipped, so
 * CI's instrumented legs stay green with no `DARTS_DATA`.
 */
@RunWith(AndroidJUnit4::class)
class PhoneParityTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val folder = File(context.getExternalFilesDir(null), "parity")
    private val sources = File(folder, "source")
    private val written = File(folder, "written")

    @Test
    fun writesEachPhotoThroughMediaFiles() =
        runTest {
            val photos = sources.listFiles { file -> file.extension == "jpg" }?.sorted().orEmpty()
            assumeTrue("no Photos pushed to $sources", photos.isNotEmpty())
            val root = File(context.cacheDir, "parity-media").apply { deleteRecursively() }
            val media = MediaFiles(context, root)
            written.deleteRecursively()
            written.mkdirs()
            photos.forEach { photo ->
                val persisted = media.persist(photo.toUri(), MediaKind.Photo)
                media.resolve(persisted.path).copyTo(File(written, photo.name))
            }
            root.deleteRecursively()
        }

    @Test
    fun matchesPythonOnEachPhoto() {
        val expectedFile = File(folder, "expected.json")
        assumeTrue("no $expectedFile pushed", expectedFile.exists())
        val expected = JSONObject(expectedFile.readText())
        val photos = expected.getJSONArray("photos")
        val wholeDart = expected.has("whole_dart")
        val pythonCutoff = expected.optDouble("face_on_cutoff", Route.FACE_ON_CUTOFF)
        val reader = LiteRtModel(context)
        val darts = if (wholeDart) LiteRtDartModel(context) else null
        val lines = mutableListOf<String>()
        val boardOnOneSide = mutableListOf<String>()
        val crossingsOver = mutableListOf<String>()
        val dartsDiffer = mutableListOf<String>()
        val countsDiffer = mutableListOf<String>()
        val entriesOver = mutableListOf<String>()
        var worstEntryMm = 0.0
        val millis = mutableListOf<Long>()
        var worstMm = 0.0
        var bothFound = 0
        reader.use { model ->
            val pipeline = PhotoReader(model, darts)
            for (i in 0 until photos.length()) {
                val python = photos.getJSONObject(i)
                val name = python.getString("name")
                val image = checkNotNull(decodePhoto(File(written, name))) { "cannot decode $name" }
                val started = System.nanoTime()
                val phone = pipeline.read(image)
                millis += (System.nanoTime() - started) / 1_000_000
                val pythonFound = python.getBoolean("found")
                if (pythonFound != phone.found) {
                    boardOnOneSide += "$name: Board found by ${if (phone.found) "the phone" else "Python"} only " +
                        "(Python kept ${python.getJSONObject(
                            "calibration",
                        ).length()} Calibration points, the phone ${phone.calibration.size})"
                    continue
                }
                val ours = phone.darts.map { it.score.token }.sorted()
                val theirs =
                    python
                        .getJSONArray("darts")
                        .let { d ->
                            (0 until d.length()).map { d.getJSONArray(it).getString(3) }
                        }.sorted()
                if (ours != theirs) dartsDiffer += "$name: the phone $ours, Python $theirs"
                if (!pythonFound) continue
                bothFound++
                val worst = worstCrossingMm(python.getJSONArray("crossings_px"), phone.toBoard!!)
                worstMm = maxOf(worstMm, worst)
                if (worst > PARITY_MM) crossingsOver += "$name: a crossing %.4f mm from Python's".format(worst)
                if (!wholeDart) continue
                val pythonDarts =
                    python.getJSONArray("darts").let { d ->
                        (0 until d.length()).map { d.getJSONArray(it) }
                    }
                if (pythonDarts.size != phone.darts.size) {
                    countsDiffer += "$name: the phone ${phone.darts.size} Darts, Python ${pythonDarts.size}"
                    continue
                }
                val toBoard = Homography(doubles(python.getJSONArray("to_board")))
                val entryMm =
                    worstMatchMm(
                        pythonDarts.map { toBoard.project(it.getDouble(0), it.getDouble(1)) },
                        phone.darts.map { toBoard.project(it.x, it.y) },
                    )
                worstEntryMm = maxOf(worstEntryMm, entryMm)
                if (entryMm > ENTRY_MM) entriesOver += "$name: an Entry point %.4f mm from Python's".format(entryMm)
            }
        }
        darts?.close()
        val count = photos.length()
        val sameDarts = count - dartsDiffer.size
        val pass =
            pythonCutoff == Route.FACE_ON_CUTOFF &&
                boardOnOneSide.isEmpty() &&
                crossingsOver.isEmpty() &&
                if (wholeDart) {
                    countsDiffer.isEmpty() && entriesOver.isEmpty()
                } else {
                    sameDarts >= SAME_DARTS * count
                }
        lines += "${if (pass) "PASS" else "FAIL"}: $count Photos"
        lines +=
            "Board found by both $bothFound, by neither ${count - bothFound - boardOnOneSide.size}, by one only ${boardOnOneSide.size}"
        lines +=
            "crossings: worst %.5f mm; Photos with one over %.1f mm: %d".format(worstMm, PARITY_MM, crossingsOver.size)
        lines +=
            "kept Darts' Scores the same in $sameDarts of $count Photos (%.1f%%; the bar is %.0f%%)"
                .format(100.0 * sameDarts / count, 100 * SAME_DARTS)
        if (wholeDart) {
            lines += "route: face-on from an axis ratio of ${Route.FACE_ON_CUTOFF} here, $pythonCutoff in Python"
            lines += "whole-dart run ${expected.getString("whole_dart")}: the same number of Darts in " +
                "${bothFound - countsDiffer.size} of $bothFound Photos with a Board"
            lines +=
                "matched Entry points: worst %.5f mm on Python's Board; Photos with one over %.2f mm: %d"
                    .format(worstEntryMm, ENTRY_MM, entriesOver.size)
        }
        lines +=
            "both passes per Photo: median ${millis.sorted()[millis.size / 2]} ms, at ${LiteRtModel.DEFAULT_THREADS} threads"
        lines += boardOnOneSide + crossingsOver + countsDiffer + entriesOver + dartsDiffer
        val report = lines.joinToString("\n")
        File(folder, "report.txt").writeText(report + "\n")
        report.lines().forEach { Log.i("PhoneParity", it) }
        assertTrue(report, pass)
    }

    private fun worstCrossingMm(
        crossingsPx: JSONArray,
        toBoard: Homography,
    ): Double =
        Board.CALIBRATION_POINTS.indices.maxOf { i ->
            val pixel = crossingsPx.getJSONArray(i)
            val mm = toBoard.project(pixel.getDouble(0), pixel.getDouble(1))
            val board = Board.CALIBRATION_POINTS[i].mm
            hypot(mm.x - board.x, mm.y - board.y)
        }

    /** Python's `matched_pairs` with no distance cap: the closest free pair first; the largest distance kept. */
    private fun worstMatchMm(
        python: List<Point>,
        phone: List<Point>,
    ): Double {
        val pairs =
            python.indices
                .flatMap { i ->
                    phone.indices.map { j ->
                        Triple(hypot(python[i].x - phone[j].x, python[i].y - phone[j].y), i, j)
                    }
                }.sortedBy { it.first }
        val usedPython = mutableSetOf<Int>()
        val usedPhone = mutableSetOf<Int>()
        var worst = 0.0
        for ((distance, i, j) in pairs) {
            if (i in usedPython || j in usedPhone) continue
            usedPython += i
            usedPhone += j
            worst = maxOf(worst, distance)
        }
        return worst
    }

    private fun doubles(array: JSONArray) = DoubleArray(array.length()) { array.getDouble(it) }

    private companion object {
        const val PARITY_MM = 0.1
        const val SAME_DARTS = 0.99

        /** Phase W's verdict 1: never loosened (phase-W.md §1). */
        const val ENTRY_MM = 0.05
    }
}
