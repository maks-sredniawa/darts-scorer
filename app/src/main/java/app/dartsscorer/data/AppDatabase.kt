package app.dartsscorer.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import app.dartsscorer.BuildConfig

/**
 * The schema version this build expects. The launch gate reads the file's version out of the SQLite
 * header before Room opens it and compares it with this one, and `scripts/schema-gate.py` refuses a
 * bump that arrives without the five points of `docs/DOD.md` (ADR-0001).
 */
const val APP_SCHEMA_VERSION = 1

const val APP_DATABASE_FILE = "dartsscorer.db"

/**
 * The Hub's Visits and their Photos, and a Remote's Visits waiting for their Hub (ADR-0010, decision
 * 7). Version 1 reached testers, so from here every version carries a tested migration (ADR-0001's
 * 2026-12-10 amendment).
 */
@Database(entities = [VisitEntity::class, PhotoEntity::class], version = APP_SCHEMA_VERSION, exportSchema = true)
abstract class AppDatabase : RoomDatabase() {
    abstract fun visitDao(): VisitDao
}

/**
 * A build takes migrations or the destructive fallback, never both, which is why the launch gate asks
 * this before it asks whether a migration path exists. Only a debug build may wipe, and never silently.
 */
fun destructiveMigrationAllowed(): Boolean = BuildConfig.DEBUG

/**
 * **Nothing may call this before the launch gate has decided** (ADR-0001): `AppContainer` holds the
 * only reference, behind `MainApplication.container`. `TRUNCATE` rather than write-ahead logging, so
 * the static backup rules copy a database with no `-wal` holding its last writes (ADR-0010, decision 12).
 */
fun buildAppDatabase(context: Context): AppDatabase =
    Room
        .databaseBuilder(context, AppDatabase::class.java, APP_DATABASE_FILE)
        .setJournalMode(RoomDatabase.JournalMode.TRUNCATE)
        .apply {
            if (destructiveMigrationAllowed()) {
                fallbackToDestructiveMigration(dropAllTables = true)
            } else {
                addMigrations(*APP_MIGRATIONS)
            }
        }.build()
