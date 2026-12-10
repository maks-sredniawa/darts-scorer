package app.dartsscorer.ui.visit

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.dartsscorer.media.MediaFiles
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * phase-3.md *Tests*: the bundled Sample read as the app reads it, against `sample.json`. A model swap that
 * fails this re-chooses the Sample rather than loosening the test.
 */
@RunWith(AndroidJUnit4::class)
class SamplePhotoTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val root = File(context.cacheDir, "sample-media")

    @After
    fun cleanUp() {
        root.deleteRecursively()
    }

    @Test
    fun readsAsItsRecordSays() =
        runBlocking {
            val photos = DeviceVisitPhotos(context, MediaFiles(context, root))
            val target = photos.sample()
            val photo = photos.persist(target)
            photos.discardCameraTarget(target)
            val reading = checkNotNull(photos.read(photo)) { "the Sample did not decode" }
            val phase = phaseOf(photos.resolve(photo), reading)
            check(phase is VisitPhase.Scored) { "no Board found on the Sample" }
            assertEquals(expected(), phase.darts.map { Triple(it.number, it.score.token, it.unsure) })
        }

    private fun expected(): List<Triple<Int, String, Boolean>> {
        val record =
            JSONObject(
                context.assets
                    .open(SAMPLE_RECORD)
                    .bufferedReader()
                    .use { it.readText() },
            )
        val darts = record.getJSONArray("darts")
        return (0 until darts.length()).map { i ->
            darts.getJSONObject(i).let { Triple(it.getInt("number"), it.getString("score"), it.getBoolean("unsure")) }
        }
    }

    private companion object {
        const val SAMPLE_RECORD = "sample/sample.json"
    }
}
