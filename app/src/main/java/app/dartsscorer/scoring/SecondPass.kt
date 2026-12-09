package app.dartsscorer.scoring

/** Which model reads the Darts on the found Board: whole Darts, unless the debug build picks the shipped points (phase-W.md §3). */
enum class SecondPass {
    WholeDarts,
    Points,
}
