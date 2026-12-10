package app.dartsscorer.ui.visit

/** What the Visit screen teaches a new player, read from `visits_scored` alone (phase-3.md §2). */
internal object FirstRun {
    /** The empty state shows the Photo advice in full below this count, and folds it into a button from it. */
    const val ADVICE_IN_FULL_UNTIL = 3

    /** Results read with fewer Visits scored than this carry the check line, unless they found no Dart. */
    const val CHECK_LINE_UNTIL = 5

    fun adviceInFull(visitsScored: Int): Boolean = visitsScored < ADVICE_IN_FULL_UNTIL

    /** *Try a Sample Photo* is offered only while no Visit is scored (D5). */
    fun sampleOffered(visitsScored: Int): Boolean = visitsScored == 0

    /**
     * [scoredBefore] is the count when the reading started, never the live one, which this Visit moves.
     * [darts] are the ones read: a *No Darts found* result counts toward the five but shows no line.
     */
    fun checkLine(
        scoredBefore: Int,
        darts: List<ShownDart>,
    ): Boolean = scoredBefore < CHECK_LINE_UNTIL && !darts.all { it.filled }
}
