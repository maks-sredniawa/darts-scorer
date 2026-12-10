package app.dartsscorer.camera

/** A Hub or Player's phone pairs with at most three Mounted cameras (ADR-0010, decision 4). */
const val MAX_CAMERAS = 3

/**
 * The paired cameras in pairing order, *Camera 1* first, and the main camera as stored. [main] is the
 * stored one, which may be missing: then the first in the list is main, so it moves only when the main
 * camera itself is unpaired.
 */
data class PairedCameras(
    val order: List<String> = emptyList(),
    private val main: String? = null,
) {
    val mainCamera: String? get() = main?.takeIf { it in order } ?: order.firstOrNull()

    /** *Camera 1* to *3*; 0 for a camera not in the list. */
    fun numberOf(camera: String): Int = order.indexOf(camera) + 1

    val full: Boolean get() = order.size >= MAX_CAMERAS
}

/**
 * The list the pairing store keeps beside its unordered pins: the stored order with any camera no
 * longer pinned dropped, then any pin it does not hold yet. A phone updated from phase G has a pin and
 * no list, so its one camera becomes *Camera 1* without a new pairing.
 */
fun cameraOrderOf(
    stored: List<String>?,
    pins: Set<String>,
): List<String> {
    val kept = stored.orEmpty().filter { it in pins }.distinct()
    return kept + (pins - kept.toSet()).sorted()
}

/** What one camera's part of a Visit came to, as far as choosing the one that scores goes. */
enum class ShotOutcome {
    PENDING,
    NO_PHOTO,
    NO_BOARD,
    BOARD,
}

/**
 * Which camera's Photo scores a Visit, by position in the Visit's camera list; null while none has
 * sent a Photo. [settled] is false while a camera that would win if it found a Board has not answered.
 */
data class CameraChoice(
    val counting: Int?,
    val settled: Boolean,
)

/**
 * The main camera scores; when it sent nothing or found no Board, the next camera in the list after
 * it that found one does (ADR-0010, decision 8). With no Board anywhere, the first camera from the
 * main one on that sent a Photo is shown, so its *No Board found* and *Enter the Score yourself* are
 * there. Never the best reading: the order alone decides, so a camera that takes a wall hole for a
 * Dart never wins over the main one.
 */
fun chooseCamera(
    outcomes: List<ShotOutcome>,
    main: Int,
): CameraChoice {
    if (outcomes.isEmpty()) return CameraChoice(null, settled = true)
    val start = main.coerceIn(outcomes.indices)
    val rotation = outcomes.indices.map { (start + it) % outcomes.size }
    var settled = true
    for (i in rotation) {
        when (outcomes[i]) {
            ShotOutcome.BOARD -> if (settled) return CameraChoice(i, settled = true)
            ShotOutcome.PENDING -> settled = false
            ShotOutcome.NO_PHOTO, ShotOutcome.NO_BOARD -> Unit
        }
    }
    val sent =
        rotation.firstOrNull { outcomes[it] == ShotOutcome.BOARD || outcomes[it] == ShotOutcome.NO_BOARD }
    return CameraChoice(sent, settled)
}
