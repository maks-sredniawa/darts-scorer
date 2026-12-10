package app.dartsscorer.ui.roles

import android.content.Context
import android.os.Build
import android.os.PowerManager
import app.dartsscorer.link.CaptureFailed
import app.dartsscorer.link.CaptureFailure
import app.dartsscorer.link.Frame
import app.dartsscorer.link.HubReading
import app.dartsscorer.link.HubWork
import app.dartsscorer.link.PlayerLink
import app.dartsscorer.link.PlayerLinkState
import app.dartsscorer.link.toVisitPhoto
import app.dartsscorer.ui.visit.DeviceVisitPhotos
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.UUID

/**
 * What a Hub does for its Remote: the Player's phone's camera link and its reading, on a JPEG held in
 * `cacheDir/hub/` only while it is read. Storing the Visit is checkpoint C's.
 */
class PhoneHubWork(
    private val context: Context,
    private val playerLink: PlayerLink,
    private val photos: DeviceVisitPhotos,
) : HubWork {
    @Volatile var camerasPaired = 0

    /** The fingerprint of the camera a `TAKE` uses. */
    @Volatile var camera: String? = null

    @Volatile private var readMillis = 0

    override suspend fun take(): HubReading {
        val received = playerLink.capture()
        return readJpeg(received.jpeg, camera, display = true)
    }

    override suspend fun read(jpeg: ByteArray): HubReading = readJpeg(jpeg, null, display = false)

    private suspend fun readJpeg(
        jpeg: ByteArray,
        camera: String?,
        display: Boolean,
    ): HubReading {
        val file = File(File(context.cacheDir, "hub").apply { mkdirs() }, "${UUID.randomUUID()}.jpg")
        try {
            withContext(Dispatchers.IO) { file.writeBytes(jpeg) }
            val started = System.nanoTime()
            val read = photos.readFile(file) ?: throw CaptureFailed(CaptureFailure.CAMERA_ERROR)
            readMillis = ((System.nanoTime() - started) / 1_000_000).toInt()
            return HubReading(
                read.located.toVisitPhoto(camera, read.width, read.height, if (display) jpeg else null),
                readMillis,
            )
        } catch (e: IOException) {
            throw CaptureFailed(CaptureFailure.CAMERA_ERROR)
        } finally {
            withContext(NonCancellable + Dispatchers.IO) { file.delete() }
        }
    }

    override fun status(): Frame.Status =
        Frame.Status(
            camerasPaired,
            if (playerLink.state.value == PlayerLinkState.CONNECTED) 1 else 0,
            reading = false,
            thermal(),
            readMillis,
        )

    private fun thermal(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            context.getSystemService(PowerManager::class.java).currentThermalStatus
        } else {
            -1
        }
}
