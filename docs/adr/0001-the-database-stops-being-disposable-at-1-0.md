# The database stops being disposable at 1.0, and a launch gate stands in front of Room

## Context

While a data model is still moving, carrying a hand-written migration for every field added to a
shape that will change again next week is pure cost. Room's `fallbackToDestructiveMigration` exists
for exactly that phase: bump the version, lose the data, move on.

The moment the app is installed from a store, that becomes unacceptable. Somebody's records are on
their phone and there is no other copy. Worse, the failure is *silent* — Room empties the database
and the app opens looking perfectly healthy, on a blank slate.

There is a second, less obvious hazard. The OS can start the process with no UI and nobody looking:
a `BOOT_COMPLETED` broadcast, a WorkManager job, a backup agent. Any of those touching a repository
forces the database open — so a destructive fallback can fire in the background, on a phone in
someone's pocket.

## Decision

**Before 1.0**, the debug build keeps the destructive fallback, and it is never silent: the file is
copied aside into `filesDir/preserved/` first, and a consent screen stands in front of the wipe.

**From 1.0**, every schema version that reaches a device carries a tested forward migration, and the
fallback is gone from the release build entirely.

**A launch gate reads the schema version before Room exists.** SQLite writes `user_version` as a
big-endian 32-bit integer at byte 60 of the 100-byte file header, so the version is a four-byte read
that needs neither Room nor SQLite. `schemaGateDecision` turns that into one of three answers:

| | meaning |
| --- | --- |
| `Open` | this build can open the file — no mismatch, or one a registered migration can walk |
| `Consent` | a debug build with no migration to offer: show the screen, then wipe |
| `Refuse` | a release build that genuinely cannot read this file: a dead end offering the copy |

**The guard is structural, not procedural.** `MainApplication.container` sits behind a `lazy` that is
forced only after the gate passes. No Room object exists, so no collection of one can exist. Every
background entry point asks the same question first, through `schemaBlocksBackgroundWork()`.

## Alternatives

**Keep the container constructed and merely stop it from *collecting*.** Works today, and is one
eager `stateIn` away from silently breaking. A guard by absence-of-subscription is unwritten and
unenforceable, and it would be load-bearing for the only copy of data a user cannot retype.

**Ask "do the versions differ?" instead of asking the gate's question.** This is the shape the guard
took first, and it was wrong in a way that took a real release to find: it cannot tell *a version
this build must not open* from *a version this build has not opened yet*, and an ordinary upgrade is
the second one. Every user updating across a schema bump met the refusal screen, and the migration
that had been tested against real archives never ran.

**Trust the migration tests.** They open the database *directly* and so walk straight past the gate.
A completely green migration suite says nothing about whether a real upgrade is let through.

## Consequences

- A schema bump owes five things, listed in `docs/DOD.md`. Three are enforced mechanically by
  `scripts/schema-gate.py`; the other two are yours.
- The consent screen and the refusal screen are the same composable with a flag, and the flag decides
  whether the destructive button shows. Rendering one button that is sometimes destructive is how a
  release build ends up wiping someone's data. The button itself is `ui/wipe/SchemaMismatchContinue.kt`,
  one file per variant, so a release binary carries neither it nor its string; the flag is still
  needed because `-PreleaseShapedDebug` compiles the debug half without the destructive fallback.
- `preserved/` is never pruned. It is small and it is the last copy.

## Amendment — 2026-11-12: no database in the first version

Darts Scorer's first version stores no Visit history ([`PLAN.md`](../PLAN.md)), so it has no
database ([`phase-0.md`](../phase-0.md) § 3). Room went with the template's placeholder Items: the
entities, DAO, migrations and `app/schemas/`, the launch gate (`SchemaGate.kt`,
`DatabasePreserve.kt`, `BackgroundSchemaGuard.kt`), the schema-mismatch screen and its continue
button, `preserved/` with its `FileProvider` path, and `SchemaGateTest`, `ItemDaoTest` and
`MigrationTest`. Nothing had shipped, so no install held a database to lose.

The schema gate is parked, not deleted. `docs/DOD.md` keeps its five points verbatim, and
`scripts/schema-gate.py` stays in CI, where it passes with "no database, nothing to gate" because
`scripts/project.py` reads `HAS_DATABASE` off `data/AppDatabase.kt`. The decision above and the gate
return with the first table, which starts at version 1 with its own ADR and from the code at
`f280ce5` (`data/`, `ui/wipe/`, `app/schemas/`), rather than as a migration from a placeholder.

## Amendment — 2026-12-10: the first table, at version 1

Phase H's checkpoint C brings the first database ([ADR-0010](0010-a-server-phone-reads-and-keeps-the-visits-and-a-pilot-phone-holds-the-controls.md),
decision 7): `visit` and `photo` at `APP_SCHEMA_VERSION` 1, created only on a Hub or on a Remote
holding a Visit for its Hub. The launch gate, `MainApplication.container` behind it, the schema
screen and `schemaBlocksBackgroundWork()` are back from `f280ce5`, and `scripts/schema-gate.py`
gates again, a new database included: its exported shape and `SchemaGateTest`'s assertion are owed
before the first release that carries it.

Testers are on release builds, so "from 1.0" starts here: version 1 reaching a track is permanent,
every later version carries a tested migration, and the release build never has the destructive
fallback. Version 1 has nothing to migrate from, so `DOD.md`'s point 4 is `VisitDaoTest` reading
rows back. The copy taken before a wipe carries the rollback journal rather than `-wal` and `-shm`,
since Room runs with `JournalMode.TRUNCATE` (ADR-0005's 2026-12-10 amendment).
