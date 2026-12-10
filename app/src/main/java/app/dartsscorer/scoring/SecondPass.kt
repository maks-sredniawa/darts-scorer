package app.dartsscorer.scoring

/**
 * Which model reads the Darts on the found Board: [Routed] by how face-on the Board is (phase-W.md §5); the
 * debug build can force either (phase-W.md §3).
 */
enum class SecondPass {
    Routed,
    WholeDarts,
    Points,
}
