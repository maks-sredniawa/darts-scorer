package app.dartsscorer.data

import androidx.room.migration.Migration

/**
 * Every migration this build can run, in the order they were written. A migration left out of here
 * never runs on a real upgrade, which is why `scripts/schema-gate.py` checks it. How to write one:
 * `docs/DOD.md`, *The standing schema gate*.
 */
val APP_MIGRATIONS: Array<Migration> = arrayOf()
