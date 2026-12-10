package app.dartsscorer.scoring

/** One pass of the model: a size×size normalised input in, both heads out. */
interface KeypointModel {
    val inputSize: Int

    fun run(input: FloatArray): Heads
}

/** The whole-dart model's pass: a size×size normalised input in, its `dart` head out. */
interface DartModel {
    val inputSize: Int

    fun run(input: FloatArray): Tensor3
}

/** The second pass a Photo's Darts were read by, named as a Sent Photo's labels name it (`phase-S.md` §2). */
enum class ReadRoute(
    val token: String,
) {
    Keypoint("keypoint"),
    WholeDart("whole-dart"),
}

/** A Dart's Entry point in Photo pixels, and the Score it lands on through the Board found. */
data class FoundDart(
    val x: Double,
    val y: Double,
    val confidence: Double,
    val score: Score,
) {
    val unsure: Boolean get() = confidence < Decoding.CONFIDENT
}

/**
 * What one Photo gave: [toBoard] maps Photo pixels to Board millimetres, null when no Board was found;
 * [calibration] holds the inlier Calibration points by name, in Photo pixels. [route] is set only by
 * [PhotoReader.read], and stays null where another phone read the Photo.
 */
data class Located(
    val toBoard: Homography?,
    val calibration: Map<String, Point> = emptyMap(),
    val darts: List<FoundDart> = emptyList(),
    val route: ReadRoute? = null,
) {
    val found: Boolean get() = toBoard != null
}

/**
 * `ml/`'s `locate` for one Photo: letterboxed and read once to find the Board, re-framed on it and
 * read again for the Darts (phase-1.md §0). The whole-dart model's second read is framed at
 * [Warp.WHOLE_DART_FILL] and keeps the first read's Board (phase-W.md §2); [pass] picks it, and
 * [SecondPass.Routed] picks it only for a Board not seen face-on (phase-W.md §5). The class the Visit
 * screen calls, and the one the parity test holds to Python.
 */
class PhotoReader(
    private val model: KeypointModel,
    private val darts: DartModel? = null,
    private val pass: SecondPass = if (darts == null) SecondPass.Points else SecondPass.Routed,
) {
    init {
        require(darts != null || pass == SecondPass.Points) { "the $pass pass needs the whole-dart model" }
    }

    fun read(photo: RgbImage): Located {
        val size = model.inputSize
        val first = Warp.letterbox(photo.width, photo.height, size)
        val board = located(first, model.run(Warp.input(photo, first, size)))
        val toBoard = board.toBoard ?: return Located(null, route = ReadRoute.Keypoint)
        if (darts == null || routeOf(toBoard) == ReadRoute.Keypoint) {
            val second = Warp.framing(toBoard.inverse(), size)
            return located(second, model.run(Warp.input(photo, second, size))).copy(route = ReadRoute.Keypoint)
        }
        val framed = Warp.framing(toBoard.inverse(), darts.inputSize, Warp.WHOLE_DART_FILL)
        return withDarts(board, framed, darts.run(Warp.input(photo, framed, darts.inputSize)))
            .copy(route = ReadRoute.WholeDart)
    }

    private fun routeOf(toBoard: Homography): ReadRoute {
        if (darts == null) return ReadRoute.Keypoint
        val wholeDarts =
            when (pass) {
                SecondPass.Routed -> !Route.faceOn(toBoard)
                SecondPass.WholeDarts -> true
                SecondPass.Points -> false
            }
        return if (wholeDarts) ReadRoute.WholeDart else ReadRoute.Keypoint
    }

    companion object {
        /** Python's `_board` then `refiltered`, for heads read through [matrix] (Photo → input pixels). */
        fun located(
            matrix: Homography,
            heads: Heads,
        ): Located {
            val decoded = Decoding.decode(heads)
            val back = matrix.inverse()
            val calibration = decoded.calibration.toSortedMap().mapValues { (_, peak) -> back.project(peak.x, peak.y) }
            val (toBoard, inliers) = Decoding.ransac(calibration) ?: return Located(null)
            val entries = decoded.entries.map { back.project(it.x, it.y) }
            val boardMm = entries.map { toBoard.project(it) }
            val keep = Decoding.keptEntries(boardMm, decoded.entries.map { it.confidence })
            return Located(
                toBoard,
                inliers.associate { Board.CALIBRATION_POINTS[it].name to calibration.getValue(it) },
                keep.map { i ->
                    val at = entries[i]
                    FoundDart(at.x, at.y, decoded.entries[i].confidence, Board.score(boardMm[i]))
                },
            )
        }

        /**
         * Python's `with_darts`: [board]'s Darts replaced by those [dart] holds, read through [matrix]
         * (Photo → input pixels), kept by [Decoding.keptEntries] at the whole-dart [threshold].
         */
        fun withDarts(
            board: Located,
            matrix: Homography,
            dart: Tensor3,
            threshold: Double = DartDecode.THRESHOLD,
        ): Located {
            val toBoard = checkNotNull(board.toBoard) { "no Board to read the Darts on" }
            val finds = DartDecode.decode(dart, threshold)
            val back = matrix.inverse()
            val entries = finds.map { back.project(it.entry) }
            val boardMm = entries.map(toBoard::project)
            val keep = Decoding.keptEntries(boardMm, finds.map { it.confidence }, threshold)
            return board.copy(
                darts =
                    keep.map { i ->
                        FoundDart(entries[i].x, entries[i].y, finds[i].confidence, Board.score(boardMm[i]))
                    },
            )
        }
    }
}
