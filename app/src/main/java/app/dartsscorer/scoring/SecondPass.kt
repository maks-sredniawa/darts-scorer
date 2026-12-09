package app.dartsscorer.scoring

/** Which model reads the Darts on the found Board; the debug build can pick the shipped points (phase-W.md §3). */
enum class SecondPass {
    WholeDarts,
    Points,
}
