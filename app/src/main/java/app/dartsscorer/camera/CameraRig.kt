package app.dartsscorer.camera

import android.content.Context
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraMetadata
import android.hardware.camera2.CaptureRequest
import android.os.Build
import android.util.Log
import android.view.Surface
import androidx.annotation.OptIn
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.camera2.interop.Camera2Interop
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.Camera
import androidx.camera.core.CameraInfo
import androidx.camera.core.CameraState
import androidx.camera.core.ExposureState
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.SurfaceOrientedMeteringPointFactory
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.Observer
import app.dartsscorer.media.EncodedPhoto
import app.dartsscorer.media.MediaFiles
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.ReaderException
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import kotlinx.coroutines.suspendCancellableCoroutine
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** The Board ring's diameter as a share of the displayed image's shorter side; the ring is centred on it. */
const val BOARD_RING_OF_SHORTER_SIDE = 0.8f

/** No back camera this phone has is one a Mounted camera may use. */
class NoUsableCamera : Exception("No back camera that is not an ultra-wide")

/** What the camera screen needs of the camera, so its rules can be tested without one. */
interface Rig {
    var onQrText: ((String) -> Unit)?

    /** Each time the bound camera opens, a start after a stop included, which resets its focus, metering and exposure. */
    var onOpened: (() -> Unit)?

    suspend fun bind(
        owner: LifecycleOwner,
        displayRotation: Int,
    )

    fun unbind()

    /** True when [displayRotation] differs from the one the camera already follows. */
    fun rotate(displayRotation: Int): Boolean

    /** Focus and exposure on the Board ring (ADR-0009, decision 7's 2026-12-09 amendment); a camera that cannot is left as it is. */
    fun lockOnRing()

    /** Whether the bound camera has a flash; false while unbound. */
    fun hasFlash(): Boolean

    fun setFlash(on: Boolean)

    /** The bound camera's exposure compensation, for the debug build's stepper; null while unbound. */
    fun exposure(): ExposureState?

    fun setExposureIndex(index: Int)

    fun showPreviewOn(surface: Preview.SurfaceProvider?)

    fun previewAspect(): Float?

    suspend fun capture(): EncodedPhoto

    fun close()
}

/**
 * The Mounted camera's CameraX half (ADR-0009, decisions 6 and 7): the main back camera bound with a
 * preview for aiming, an [ImageCapture] taken into memory, and a frame reader for the pairing QR.
 * Bound while the camera screen is in front, preview hidden or not, so a capture never waits for the
 * camera to open.
 */
@OptIn(ExperimentalCamera2Interop::class)
class CameraRig(
    context: Context,
    private val media: MediaFiles,
) : Rig {
    private val appContext = context.applicationContext
    private val frames: ExecutorService = Executors.newSingleThreadExecutor()
    private val preview = Preview.Builder().build()
    private var camera: Camera? = null
    private var capture: ImageCapture? = null
    private var analysis: ImageAnalysis? = null
    private var provider: ProcessCameraProvider? = null
    private var rotation = Surface.ROTATION_0
    private var flash = false

    /** Called on the frame thread with each QR's text while set. */
    @Volatile override var onQrText: ((String) -> Unit)? = null

    override var onOpened: (() -> Unit)? = null

    private val opens = Observer<CameraState> { if (it.type == CameraState.Type.OPEN) onOpened?.invoke() }

    override suspend fun bind(
        owner: LifecycleOwner,
        displayRotation: Int,
    ) {
        rotation = displayRotation
        val provider = cameraProvider().also { provider = it }
        val backs = provider.availableCameraInfos.filter(::isBack)
        val camera = chooseBackCamera(backs.map { it.fieldOfView() })?.let(backs::get) ?: throw NoUsableCamera()
        val corrects = camera.offersHighQualityDistortionCorrection()
        val capture =
            ImageCapture
                .Builder()
                .setTargetRotation(rotation)
                .setFlashMode(flashMode(camera))
                .apply {
                    if (corrects) {
                        Camera2Interop.Extender(this).setCaptureRequestOption(
                            CaptureRequest.DISTORTION_CORRECTION_MODE,
                            CameraMetadata.DISTORTION_CORRECTION_MODE_HIGH_QUALITY,
                        )
                    }
                }.build()
        val analysis =
            ImageAnalysis
                .Builder()
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .setTargetRotation(rotation)
                .build()
                .also { it.setAnalyzer(frames, QrReader { onQrText }) }
        preview.targetRotation = rotation
        stopWatchingOpens()
        provider.unbindAll()
        val bound = provider.bindToLifecycle(owner, camera.cameraSelector, preview, capture, analysis)
        this.camera = bound
        // Observed after bindToLifecycle, so on a start CameraX has re-attached the use cases before OPEN arrives here.
        bound.cameraInfo.cameraState.observe(owner, opens)
        this.capture = capture
        this.analysis = analysis
        Log.i(
            PairingStore.TAG,
            "Bound camera ${Camera2CameraInfo.from(camera).cameraId}, " +
                "field of view ${camera.fieldOfView()?.let { "%.0f°".format(it) } ?: "unknown"}, " +
                "distortion correction ${if (corrects) "high quality" else "not offered"}, " +
                "flash ${if (camera.hasFlashUnit()) "present" else "none"}",
        )
    }

    override fun unbind() {
        stopWatchingOpens()
        provider?.unbindAll()
        camera = null
        capture = null
        analysis = null
    }

    /**
     * Follows the display, which a 180° turn moves without recreating the activity, so a phone
     * mounted the other way up still sends an upright Photo.
     */
    override fun rotate(displayRotation: Int): Boolean {
        if (displayRotation == rotation) return false
        rotation = displayRotation
        preview.targetRotation = displayRotation
        capture?.targetRotation = displayRotation
        analysis?.targetRotation = displayRotation
        return true
    }

    /** The centre is the same in every orientation, so the point needs no rotation. */
    override fun lockOnRing() {
        val camera = camera ?: return
        val ring = SurfaceOrientedMeteringPointFactory(1f, 1f).createPoint(0.5f, 0.5f, BOARD_RING_OF_SHORTER_SIDE)
        val action =
            FocusMeteringAction
                .Builder(ring, FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE)
                .disableAutoCancel()
                .build()
        val result = camera.cameraControl.startFocusAndMetering(action)
        result.addListener(
            {
                try {
                    val focused = result.get().isFocusSuccessful
                    Log.d(PairingStore.TAG, "Locked on the ring, focus ${if (focused) "found" else "not found"}")
                } catch (e: Exception) {
                    Log.i(PairingStore.TAG, "Focus and metering on the ring did not take", e)
                }
            },
            ContextCompat.getMainExecutor(appContext),
        )
    }

    override fun hasFlash(): Boolean = camera?.cameraInfo?.hasFlashUnit() == true

    override fun setFlash(on: Boolean) {
        flash = on
        camera?.let { capture?.flashMode = flashMode(it.cameraInfo) }
    }

    private fun stopWatchingOpens() {
        camera?.cameraInfo?.cameraState?.removeObserver(opens)
    }

    override fun exposure(): ExposureState? = camera?.cameraInfo?.exposureState

    override fun setExposureIndex(index: Int) {
        val camera = camera ?: return
        val range = camera.cameraInfo.exposureState.exposureCompensationRange
        camera.cameraControl.setExposureCompensationIndex(index.coerceIn(range.lower, range.upper))
    }

    private fun flashMode(info: CameraInfo): Int =
        if (flash && info.hasFlashUnit()) ImageCapture.FLASH_MODE_ON else ImageCapture.FLASH_MODE_OFF

    override fun showPreviewOn(surface: Preview.SurfaceProvider?) = preview.setSurfaceProvider(surface)

    /** The displayed preview's width over its height, once the camera has chosen a resolution. */
    override fun previewAspect(): Float? =
        preview.resolutionInfo?.let { info ->
            val width = info.resolution.width.toFloat()
            val height = info.resolution.height.toFloat()
            if (info.rotationDegrees % 180 == 0) width / height else height / width
        }

    /** One Photo, into memory and out as [MediaFiles.encodeForSending]'s JPEG; nothing is written to disk. */
    override suspend fun capture(): EncodedPhoto {
        val capture = capture ?: throw IllegalStateException("The camera is not bound")
        val (jpeg, degrees) =
            suspendCancellableCoroutine { continuation ->
                capture.takePicture(
                    ContextCompat.getMainExecutor(appContext),
                    object : ImageCapture.OnImageCapturedCallback() {
                        override fun onCaptureSuccess(image: ImageProxy) {
                            val taken = image.use { it.jpegBytes() to it.imageInfo.rotationDegrees }
                            continuation.resume(taken)
                        }

                        override fun onError(exception: ImageCaptureException) {
                            continuation.resumeWithException(exception)
                        }
                    },
                )
            }
        return media.encodeForSending(jpeg, degrees)
    }

    override fun close() {
        unbind()
        frames.shutdown()
    }

    private suspend fun cameraProvider(): ProcessCameraProvider =
        suspendCancellableCoroutine { continuation ->
            val future = ProcessCameraProvider.getInstance(appContext)
            future.addListener(
                {
                    try {
                        continuation.resume(future.get())
                    } catch (e: Exception) {
                        continuation.resumeWithException(e)
                    }
                },
                ContextCompat.getMainExecutor(appContext),
            )
        }
}

@OptIn(ExperimentalCamera2Interop::class)
private fun <T> CameraInfo.characteristic(key: CameraCharacteristics.Key<T>): T? =
    Camera2CameraInfo.from(this).getCameraCharacteristic(key)

private fun isBack(info: CameraInfo): Boolean =
    info.characteristic(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK

private fun CameraInfo.fieldOfView(): Double? {
    val focal = characteristic(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)?.firstOrNull()
    val sensor = characteristic(CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE)
    if (focal == null || sensor == null) return null
    return horizontalFieldOfView(focal, maxOf(sensor.width, sensor.height))
}

private fun CameraInfo.offersHighQualityDistortionCorrection(): Boolean =
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.P &&
        characteristic(CameraCharacteristics.DISTORTION_CORRECTION_AVAILABLE_MODES)
            ?.contains(CameraMetadata.DISTORTION_CORRECTION_MODE_HIGH_QUALITY) == true

private fun ImageProxy.jpegBytes(): ByteArray {
    val buffer = planes[0].buffer
    return ByteArray(buffer.remaining()).also { buffer.get(it) }
}

/** Reads a QR from each frame's luminance plane while someone listens; other frames are dropped unread. */
private class QrReader(
    private val listener: () -> ((String) -> Unit)?,
) : ImageAnalysis.Analyzer {
    private val reader = QRCodeReader()
    private val hints = mapOf(DecodeHintType.TRY_HARDER to true)

    override fun analyze(image: ImageProxy) {
        val found = listener()
        if (found == null) {
            image.close()
            return
        }
        val text =
            image.use {
                val plane = it.planes[0]
                val buffer = plane.buffer
                val luminance = ByteArray(buffer.remaining()).also { bytes -> buffer.get(bytes) }
                val source =
                    PlanarYUVLuminanceSource(luminance, plane.rowStride, it.height, 0, 0, it.width, it.height, false)
                try {
                    reader.decode(BinaryBitmap(HybridBinarizer(source)), hints).text
                } catch (e: ReaderException) {
                    null
                } finally {
                    reader.reset()
                }
            }
        text?.let(found)
    }
}
