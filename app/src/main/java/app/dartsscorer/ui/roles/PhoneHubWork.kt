package app.dartsscorer.ui.roles

import android.content.Context
import android.os.Build
import android.os.PowerManager
import app.dartsscorer.link.CaptureFailed
import app.dartsscorer.link.CaptureFailure
import app.dartsscorer.link.Frame
import app.dartsscorer.link.HubReading
import app.dartsscorer.link.HubVisit
import app.dartsscorer.link.HubWork
import app.dartsscorer.link.PlayerCameras
import app.dartsscorer.link.hubTake
import app.dartsscorer.link.toVisitPhoto
import app.dartsscorer.ui.visit.DeviceVisitPhotos
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.UUID

/**
 * What a Hub does for its Remote: every connected camera's Photo, each read on a JPEG held in
 * `cacheDir/hub/` only while it is read; [app.dartsscorer.link.HubServer] stores the Visit.
 */
class PhoneHubWork(
    private val context: Context,
    val cameras: PlayerCameras,
    private val photos: DeviceVisitPhotos,
) : HubWork {
    @Volatile var camerasPaired = 0

    @Volatile var camerasConnected = 0

    @Volatile private var readMillis = 0

    override fun take(): Flow<HubVisit> =
        hubTake(cameras) { shot -> readJpeg(shot.photo.jpeg, shot.camera, shot.number, display = true) }

    override suspend fun read(jpeg: ByteArray): HubReading = readJpeg(jpeg, null, 0, display = false)

    private suspend fun readJpeg(
        jpeg: ByteArray,
        camera: String?,
        number: Int,
        display: Boolean,
    ): HubReading {
        val file = File(File(context.cacheDir, "hub").apply { mkdirs() }, "${UUID.randomUUID()}.jpg")
        try {
            withContext(Dispatchers.IO) { file.writeBytes(jpeg) }
            val started = System.nanoTime()
            val read = photos.readFile(file) ?: throw CaptureFailed(CaptureFailure.CAMERA_ERROR)
            readMillis = ((System.nanoTime() - started) / 1_000_000).toInt()
            return HubReading(
                read.located.toVisitPhoto(camera, read.width, read.height, if (display) jpeg else null, number),
                readMillis,
            )
        } catch (e: IOException) {
            throw CaptureFailed(CaptureFailure.CAMERA_ERROR)
        } finally {
            withContext(NonCancellable + Dispatchers.IO) { file.delete() }
        }
    }

    override fun status(): Frame.Status =
        Frame.Status(camerasPaired, camerasConnected, reading = false, thermal(), readMillis)

    private fun thermal(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            context.getSystemService(PowerManager::class.java).currentThermalStatus
        } else {
            -1
        }
}
