package app.dartsscorer.data

import android.content.Context

/** Whether a background entry point must do nothing: ADR-0001's wipe guard, read from the file header. */
internal fun Context.schemaBlocksBackgroundWork(): Boolean =
    schemaGateDecision(
        readUserVersion(getDatabasePath(APP_DATABASE_FILE)),
        APP_SCHEMA_VERSION,
    ) != SchemaGate.Open
