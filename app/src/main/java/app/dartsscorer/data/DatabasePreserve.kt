package app.dartsscorer.data

import java.io.File
import java.io.RandomAccessFile
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/** Where preserved copies land, relative to `filesDir` — alongside the media directories. */
const val PRESERVED_DIRECTORY = "preserved"

private const val PRESERVED_PREFIX = "db-"
private const val PRESERVED_SUFFIX = ".db"

/**
 * A rollback journal left by a kill mid-write is what rolls the file back on its next open, so it
 * travels with the copy (`JournalMode.TRUNCATE`, ADR-0010 decision 12).
 */
private val PRESERVED_SIDECAR_SUFFIXES = listOf("-journal")

/**
 * SQLite writes `user_version` as a big-endian 32-bit integer at byte 60 of the 100-byte file
 * header, and Room uses that field as its schema version. Reading it is therefore a four-byte read
 * that needs neither Room nor SQLite — which is the whole point: it has to happen *before* Room
 * opens the file and wipes it.
 */
private const val USER_VERSION_OFFSET = 60L
private const val SQLITE_HEADER_BYTES = 100

/** Filesystem-safe and sorts chronologically. Colons in a filename are a portability trap. */
private val PRESERVED_TIMESTAMP_FORMAT: DateTimeFormatter =
    DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'").withZone(ZoneOffset.UTC)

/**
 * Reads the schema version recorded in [databaseFile]'s header.
 *
 * Returns 0 for a file that does not exist, is empty, or is too short to hold a header — all of
 * which mean "there is nothing here to lose", which is exactly how a fresh install looks.
 */
fun readUserVersion(databaseFile: File): Int {
    if (!databaseFile.isFile || databaseFile.length() < SQLITE_HEADER_BYTES) return 0
    return RandomAccessFile(databaseFile, "r").use { file ->
        file.seek(USER_VERSION_OFFSET)
        file.readInt() // RandomAccessFile.readInt is big-endian, which matches the header
    }
}

/**
 * Whether the file on disk is at a version this build cannot simply open — the one rule behind both
 * things that have to know it, stated once.
 *
 * `0` is "there is nothing here": no file, an empty one, or one too short to hold a header, which is
 * exactly how a fresh install looks. A **newer** on-disk version counts as pending too, because Room
 * destroys a downgrade just as thoroughly as it destroys an upgrade.
 *
 * [preserveBeforeWipe] asks it to decide whether there is anything worth copying aside.
 */
fun schemaMismatchPending(
    onDiskVersion: Int,
    appSchemaVersion: Int = APP_SCHEMA_VERSION,
): Boolean = onDiskVersion != 0 && onDiskVersion != appSchemaVersion

/**
 * Copies the database aside if opening it with this build would destroy it, and returns the copy.
 * Returns null when there is nothing to preserve — no file yet, or a file already at this version.
 *
 * ADR-0001: a destructive wipe never loses the file. Its **consent** half — the blocking screen in
 * front of this — is wired up by `MainApplication`, which is where this runs: before Room exists,
 * let alone opens anything.
 *
 * The copy is named from the database file's own [File.lastModified] rather than the moment of
 * panic, so a hesitating user who relaunches repeatedly **overwrites one copy instead of minting a
 * new one each time** — nothing has written to the file in between, so its modification time has not
 * moved. The name therefore dates the *data*, not the launch. [timestamp] stays a parameter only so
 * tests can pin it.
 *
 * The preserved file is a **recovery artifact, not a restore**: reading old data into a new schema
 * *is* a migration, so it cannot be re-imported automatically.
 */
fun preserveBeforeWipe(
    databaseFile: File,
    preservedDir: File,
    appSchemaVersion: Int = APP_SCHEMA_VERSION,
    timestamp: Instant = Instant.ofEpochMilli(databaseFile.lastModified()),
): File? {
    if (!schemaMismatchPending(readUserVersion(databaseFile), appSchemaVersion)) return null

    preservedDir.mkdirs()
    val preserved =
        File(preservedDir, "$PRESERVED_PREFIX${PRESERVED_TIMESTAMP_FORMAT.format(timestamp)}$PRESERVED_SUFFIX")
    databaseFile.copyTo(preserved, overwrite = true)

    for (suffix in PRESERVED_SIDECAR_SUFFIXES) {
        val sidecar = File(databaseFile.path + suffix)
        if (sidecar.isFile) sidecar.copyTo(File(preserved.path + suffix), overwrite = true)
    }
    return preserved
}
