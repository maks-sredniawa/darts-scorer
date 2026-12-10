package app.dartsscorer.ui.visit

import app.dartsscorer.link.MountedCameras
import app.dartsscorer.scoring.Located
import app.dartsscorer.scoring.ReadRoute
import kotlinx.coroutines.flow.Flow
import java.io.File

/**
 * What one stored Photo gave: its size in pixels and what [app.dartsscorer.scoring.PhotoReader] found on
 * it. [readHere] marks a Remote's Photo read on itself because its Hub could not be reached.
 */
data class PhotoReading(
    val width: Int,
    val height: Int,
    val located: Located,
    val readHere: Boolean = false,
    /** Null where another phone read it: a Remote's Hub says nothing of its route. */
    val route: ReadRoute? = null,
)

/**
 * The files a Visit touches, behind an interface so [VisitViewModel] is tested on the JVM. A source and
 * a camera target are Uri strings, a Photo is `MediaFiles`' relative path.
 */
interface VisitPhotos {
    /** A content Uri in `cacheDir/camera/` for the camera app to write into; no file exists until it does. */
    fun newCameraTarget(): String

    fun cameraTargets(): List<String>

    fun discardCameraTarget(target: String)

    /**
     * A Mounted camera's JPEG, written as a new camera target so it takes the handheld Photo's path
     * from here, and so the start-up sweep removes it if the process dies before it is persisted.
     */
    suspend fun receive(jpeg: ByteArray): String

    /** Through `MediaFiles` as the `photos` kind; the relative path it wrote. */
    suspend fun persist(source: String): String

    fun storedPhotos(): List<String>

    fun delete(photo: String)

    fun resolve(photo: String): File

    /** Null when the file is missing or does not decode. */
    suspend fun read(photo: String): PhotoReading?

    /** [read], but on this phone even on a Remote, so the Sample Photo never reaches a Hub (phase-3.md D5). */
    suspend fun readOnThisPhone(photo: String): PhotoReading?

    /** The bundled Sample Photo, written as a new camera target so it takes a chosen Photo's path from here. */
    suspend fun sample(): String

    /** An ended [visit] and the Darts read on it that the player [removed], before its Photo is deleted. */
    fun keep(
        visit: VisitPhase.Shown,
        removed: List<ShownDart>,
    )

    /** A Mounted camera's Photo on which no Board was found: the Photos gate A most needs (`phase-G.md` §2). */
    fun keepNoBoard(visit: VisitPhase.NoBoard)

    /**
     * The Visit on [photo] as it now stands, after each correction or switch of camera, a camera with
     * no Board included: a Remote sends it to its Hub.
     */
    fun edited(
        photo: String,
        visit: VisitPhase,
    ) = Unit
}

internal const val SAMPLE_PHOTO = "sample/sample.jpg"

/** What the Visit screen reads through and takes with, by the phone's role (`phase-H.md` §2). */
interface VisitLinks {
    val cameras: MountedCameras

    val photos: VisitPhotos

    /** On a Remote, what its Hub said beyond the link's state; null on the Player's phone. */
    val hub: Flow<HubView?>
}
