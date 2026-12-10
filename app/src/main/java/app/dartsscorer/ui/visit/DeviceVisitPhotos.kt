package app.dartsscorer.ui.visit

import android.content.Context
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import app.dartsscorer.media.MediaFiles
import app.dartsscorer.media.MediaKind
import app.dartsscorer.scoring.LiteRtDartModel
import app.dartsscorer.scoring.LiteRtModel
import app.dartsscorer.scoring.PhotoReader
import app.dartsscorer.scoring.SecondPass
import app.dartsscorer.scoring.decodePhoto
import app.dartsscorer.scoring.logReadTime
import app.dartsscorer.scoring.readThreads
import app.dartsscorer.scoring.secondPass
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.UUID

/** [kept] are the Photos the history holds, which the Visit screen's sweep never deletes. */
class DeviceVisitPhotos(
    context: Context,
    private val media: MediaFiles,
    private val kept: () -> Set<String> = { emptySet() },
) : VisitPhotos {
    private val appContext = context.applicationContext
    private val cameraDir = File(appContext.cacheDir, CAMERA_DIR)
    private val photosDir = media.resolve(MediaKind.Photo.directory)
    private val authority = "${appContext.packageName}.fileprovider"

    // LiteRtModel holds one interpreter and its buffers: one Photo at a time.
    private val reading = Mutex()
    private var loaded: Loaded? = null

    override fun newCameraTarget(): String {
        cameraDir.mkdirs()
        return uriOf(File(cameraDir, "${UUID.randomUUID()}.jpg"))
    }

    override suspend fun receive(jpeg: ByteArray): String =
        withContext(Dispatchers.IO) {
            cameraDir.mkdirs()
            val file = File(cameraDir, "${UUID.randomUUID()}.jpg")
            try {
                file.writeBytes(jpeg)
            } catch (e: IOException) {
                file.delete()
                throw e
            }
            uriOf(file)
        }

    override suspend fun sample(): String =
        receive(withContext(Dispatchers.IO) { appContext.assets.open(SAMPLE_PHOTO).use { it.readBytes() } })

    override fun cameraTargets(): List<String> = cameraDir.listFiles()?.map(::uriOf).orEmpty()

    override fun discardCameraTarget(target: String) {
        target.toUri().lastPathSegment?.let { File(cameraDir, it).delete() }
    }

    override suspend fun persist(source: String): String = media.persist(source.toUri(), MediaKind.Photo).path

    override fun storedPhotos(): List<String> {
        val stored = photosDir.listFiles()?.map { "${MediaKind.Photo.directory}/${it.name}" }.orEmpty()
        if (stored.isEmpty()) return stored
        val kept = kept()
        return stored.filterNot { it in kept }
    }

    override fun delete(photo: String) {
        media.delete(photo)
    }

    override fun resolve(photo: String): File = media.resolve(photo)

    override suspend fun read(photo: String): PhotoReading? = readFile(media.resolve(photo))

    override suspend fun readOnThisPhone(photo: String): PhotoReading? = read(photo)

    /** Any JPEG on this phone, read as a stored Photo is: a Hub reads its Remote's this way. */
    suspend fun readFile(file: File): PhotoReading? =
        withContext(Dispatchers.Default) {
            reading.withLock {
                val image = decodePhoto(file) ?: return@withLock null
                val threads = readThreads(appContext).first()
                val pass = secondPass(appContext).first()
                val reader = readerAt(threads, pass)
                val started = System.nanoTime()
                val located = reader.read(image)
                logReadTime((System.nanoTime() - started) / 1_000_000, threads, pass)
                PhotoReading(image.width, image.height, located, route = reader.routeOf(located.toBoard))
            }
        }

    override fun keep(
        visit: VisitPhase.Shown,
        removed: List<ShownDart>,
    ) = keepMarked(appContext, visit, removed)

    override fun keepNoBoard(visit: VisitPhase.NoBoard) = keepMarkedNoBoard(appContext, visit)

    /** New interpreters only when the count or the pass changed, which only the debug build's Settings can do. */
    private fun readerAt(
        threads: Int,
        pass: SecondPass,
    ): PhotoReader {
        loaded?.takeIf { it.threads == threads && it.pass == pass }?.let { return it.reader }
        loaded?.close()
        loaded = null
        return Loaded(appContext, threads, pass).also { loaded = it }.reader
    }

    private class Loaded(
        context: Context,
        val threads: Int,
        val pass: SecondPass,
    ) {
        private val model = LiteRtModel(context, threads)
        private val darts =
            if (pass != SecondPass.Points) {
                try {
                    LiteRtDartModel(context, threads)
                } catch (e: Throwable) {
                    model.close()
                    throw e
                }
            } else {
                null
            }
        val reader = PhotoReader(model, darts, pass)

        fun close() {
            model.close()
            darts?.close()
        }
    }

    private fun uriOf(file: File): String = FileProvider.getUriForFile(appContext, authority, file).toString()

    private companion object {
        /** The `cache-path` that `res/xml/file_paths.xml` shares with the camera app. */
        const val CAMERA_DIR = "camera"
    }
}
