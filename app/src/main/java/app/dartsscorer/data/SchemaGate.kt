package app.dartsscorer.data

/**
 * What a launch does about the database already on the phone (ADR-0001). A version this build has
 * not opened yet is an upgrade, not a refusal.
 */
enum class SchemaGate {
    /** Open the database. Room applies any registered migration on the way in. */
    Open,

    /** Show the consent screen, then wipe — a debug build with no migration to offer (ADR-0001). */
    Consent,

    /** Show the refusal screen and stop. A release build that genuinely cannot read this file. */
    Refuse,
}

/**
 * Whether the registered migrations can walk [from] up to [to], as Room may, skipping versions; never
 * downwards.
 */
fun migrationPathExists(
    from: Int,
    to: Int,
    steps: List<Pair<Int, Int>>,
): Boolean {
    if (from >= to) return false

    val outgoing = steps.groupBy { (start, _) -> start }
    val seen = mutableSetOf(from)
    val queue = ArrayDeque(listOf(from))

    while (queue.isNotEmpty()) {
        val at = queue.removeFirst()
        if (at == to) return true
        for ((_, end) in outgoing[at].orEmpty()) {
            // Never step past the target: a migration ending above this build's version would leave
            // the file at a shape this build does not have.
            if (end <= to && seen.add(end)) queue.addLast(end)
        }
    }
    return false
}

/**
 * The launch decision. `destructiveAllowed` is asked before the migrations: a debug build registers
 * none, and opening first would let Room empty the file with no consent screen (ADR-0001).
 *
 * @param onDiskVersion the `user_version` out of the file header, `0` when there is no file yet.
 */
fun schemaGateDecision(
    onDiskVersion: Int,
    appSchemaVersion: Int = APP_SCHEMA_VERSION,
    steps: List<Pair<Int, Int>> = APP_MIGRATION_STEPS,
    destructiveAllowed: Boolean = destructiveMigrationAllowed(),
): SchemaGate =
    when {
        !schemaMismatchPending(onDiskVersion, appSchemaVersion) -> SchemaGate.Open
        destructiveAllowed -> SchemaGate.Consent
        migrationPathExists(onDiskVersion, appSchemaVersion, steps) -> SchemaGate.Open
        else -> SchemaGate.Refuse
    }

/** [APP_MIGRATIONS] as the integer pairs [schemaGateDecision] reasons over. */
val APP_MIGRATION_STEPS: List<Pair<Int, Int>> =
    APP_MIGRATIONS.map { migration -> migration.startVersion to migration.endVersion }
