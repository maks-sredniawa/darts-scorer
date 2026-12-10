package app.dartsscorer.share

import android.graphics.Bitmap
import androidx.core.net.toUri
import androidx.exifinterface.media.ExifInterface
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.dartsscorer.media.MediaFiles
import app.dartsscorer.media.MediaKind
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** `phase-S.md` §10's photo half: the bytes a Sent Photo carries are `MediaFiles`' own, with no APP1 left. */
@RunWith(AndroidJUnit4::class)
class SharePhotoTest {
    @Test
    fun aPhotoTakenWithLocationIsStoredWithNoMetadataToSend() =
        runTest {
            val context = ApplicationProvider.getApplicationContext<android.content.Context>()
            val root = File(context.cacheDir, "share-test-${System.nanoTime()}").apply { mkdirs() }
            val source = File(root, "camera.jpg")
            Bitmap.createBitmap(1200, 900, Bitmap.Config.ARGB_8888).let { bitmap ->
                source.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it) }
                bitmap.recycle()
            }
            ExifInterface(source).apply {
                setLatLong(50.06, 19.94)
                setAttribute(ExifInterface.TAG_MAKE, "Phone")
                saveAttributes()
            }
            assertFalse("the source carries EXIF", ShareJpeg.isClean(source.readBytes()))

            val media = MediaFiles(context, root)
            val stored = media.resolve(media.persist(source.toUri(), MediaKind.Photo).path)

            assertTrue("no APP1 in what would be sent", ShareJpeg.isClean(stored.readBytes()))
            root.deleteRecursively()
        }
}
