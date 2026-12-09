package app.dartsscorer.scoring

/** Which model reads the Darts on the found Board; only the debug build can choose (phase-W.md §3). */
enum class SecondPass {
    WholeDarts,
    Points,
}
