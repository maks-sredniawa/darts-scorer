# Darts Scorer

An Android app for darts players: photograph the board after a throw, from one angle or a few, and
it reads where each dart landed and adds up the score, asking for another photo only when a dart is
hidden or unclear. The constraint that shapes everything: **the photos never leave the player's own
phones; the board and the darts are found by a model that runs on the device, offline.** A Mounted
camera sends its photo only to the paired Player's phone, over a pinned TLS link on the local
network (ADR-0009). The one exception is planned for 1.0: a player may choose to send a photo to
help train the model (`docs/PLAN.md`, phase S).

- **Vocabulary:** [`CONTEXT.md`](CONTEXT.md) — use these terms in code and UI.
- **Decisions and why:** [`docs/adr/`](docs/adr/) — read before changing anything they cover.
- **What's still open:** [`docs/DOD.md`](docs/DOD.md) — the live checklist. **Read this one first.**
- **The arc, in phases:** [`docs/PLAN.md`](docs/PLAN.md) — sequence only; a phase being built gets
  its own `docs/phase-N.md`. Read the phase you're in, not the file.
- **How to work here:** invoke the `lean-loop` skill at the start of every session and keep it
  active. This repo is written before it is built — plans, ADRs and phase documents are long on
  purpose — so the waste is re-reading what is already in the transcript and testing code whose
  shape has not settled.
- **Commits & releasing:** [`docs/RELEASING.md`](docs/RELEASING.md). Commit subjects **must** be
  [Conventional Commits](https://www.conventionalcommits.org) (`feat:`, `fix:`, `feat!:`, `docs:`, …)
  — a `commit-msg` hook rejects anything else, and release-please derives the version and
  `CHANGELOG.md` from them. `versionName` and `versionCode` are automated; never hand-edit either.

Don't restate ADR reasoning here; link to it. This file is loaded every session and must stay short.

## Working with the person who owns this repo

<Their background, and what to explain rather than assume. For example: "Fluent in
JavaScript/TypeScript, new to Kotlin. Comment code where a Kotlin/Compose idiom has no direct JS
analogue — `Flow` vs promises/observables, `suspend` vs `async`, `remember`/`derivedStateOf` vs
`useMemo`, data class `copy()` vs object spread, sealed classes vs discriminated unions. Explain the
*why*, don't restate the line. Prefer explicit and readable over clever.

The Android **platform** is the other half of the gap and has no JS analogue at all: the manifest as
a declaration the OS reads before any code runs, permission models that differ per API level, process
death, and vendor ROMs overriding documented behaviour. Say when a constraint comes from the platform
rather than from this codebase — that is the difference between "we chose this" and "Android will not
let us do otherwise".">

## Stack

| Choice | Note |
| --- | --- |
| Kotlin, Jetpack Compose, Material 3 | Android only, `minSdk` 26 |
| **Navigation 3** (`androidx.navigation3`) | Replaces Navigation Compose 2.x — don't reintroduce the old one |
| Room, on a Hub, and on a Remote only while a fallback Visit waits | Schema version 1, `JournalMode.TRUNCATE`, behind the launch gate; a Player's phone never creates the database — ADR-0010 decisions 7 and 9, ADR-0001's 2026-12-10 amendment |
| Manual DI via `AppContainer`, **not Hilt** | Constructor injection is clearer at this size and easy to migrate later |
| Nothing scheduled, nothing posted | No WorkManager, alarms or notifications — ADR-0003's 2026-11-12 amendment |
| Photo Picker + `TakePicture` for the handheld path; **CameraX for the Mounted camera** only | `CAMERA` is declared, so the handheld path asks for it first — ADR-0009, `phase-G.md` D5 |
| Coil 3 images | Compose-native, local files only |
| Play Billing (`tip/`), for the tip only | Unlocks nothing; adds `BILLING`. `INTERNET` is kept for the link, and billing's logging backend (`transport-backend-cct`) is excluded — ADR-0007, ADR-0009 decision 12 |
| The link (`link/`): NSD, then mutual TLS pinned both ways | Platform `SSLSocket` and a Keystore EC key, no library; local peers only; the pins in the no-backup pairing store — ADR-0009 decisions 2 to 4 |
| Four roles: the Player's phone (the default), Mounted camera, Hub and Remote | A Hub reads and keeps the Visits while its screen is in front; a Remote holds the controls and reads on itself only while its Hub cannot be reached; the Remote link is the camera link's shape — ADR-0010 |
| On-device storage only | No backend. Auto Backup, include-only: the preferences and the database, never a photo — ADR-0005 |
| `ml/`: uv, Python 3.12, code only | The data tools, off the phone; Photos, labels and training weights live in `DARTS_DATA`, never in git. The exported model the app ships is committed, in `assets/model/`, and so is one owner Photo from a training day, the Sample in `assets/sample/` — ADR-0008 (2026-11-20, and 2026-12-10 on the Sample Photo), `docs/phase-1.md` D1 |
| LiteRT 1.4.2 (`scoring/`), on the CPU | The model on the phone; its Kotlin pipeline is held to `ml/`'s `locate()` by phase 1's gate — ADR-0008 (2026-11-19) |

## House rules

- **An update never loses a user's data.** From schema version 1, which reaches testers, every
  schema change owes `docs/DOD.md`'s five points, and `scripts/schema-gate.py` checks three of them (ADR-0001's
  2026-12-10 amendment).
- **A branch merges with every shipped language complete.** Adding an English string does *not*
  redden your build — completeness is a merge gate (`scripts/translation-gate.py`), not a test, so
  copy is translated **once** rather than against draft wording and again after review. Everything
  else about a translation — format arguments, plural categories per CLDR, orphans,
  `translatable="false"` — is `TranslationTest` and holds continuously. Translate from **English
  only**, per [`docs/translator-brief.md`](docs/translator-brief.md).
- **Media paths are stored relative** and split by kind — `thumbnails/<uuid>.jpg`,
  `photos/<uuid>.jpg`, `documents/<uuid>.jpg` — resolved against `filesDir` at read time. The
  `photo` table's `path` and `thumbnail` keep them that way (`data/VisitEntities.kt`).
- **All image writes go through `media/MediaFiles.kt`** — it downsamples and re-encodes per kind,
  bakes in EXIF rotation, strips metadata (GPS included), and writes the file before the row.
  Bypassing it puts full-resolution bitmaps in memory and blows up any image grid.
- **Missing media renders as a placeholder, never a crash.** A restore may legitimately lack files.
- **Stored state is read as a `Flow`**, screens collect it. Don't hand-roll refresh calls.
- **Enums, not loose strings**, for closed vocabularies. Store enums by **name, never ordinal**, so
  adding a value can't rewrite history.
- **A new preference follows *Adding a preference* in `data/AppPreferences.kt`.** A list the user
  makes is JSON under one key, not a table — [`docs/optional-modules.md`](docs/optional-modules.md),
  *How to decide*.
- One `ViewModel` per screen, UI state as a single immutable data class.
- **Developer-only surface lives in `app/src/debug/`, never in `main/` behind `BuildConfig.DEBUG`.**
  With `isMinifyEnabled = false` a statically-false branch is still compiled into the release AAB —
  a hide, not a strip — and its strings are still inside the translation gate. Each seam is one
  file per variant with a no-op in `src/release/`: `ui/settings/DebugSettings.kt`.
- **Colours come from `MaterialTheme`, never literals.** The palette is generated from four seeds by
  `scripts/gen_scheme.py`; edit the seeds and regenerate, never a single role.
- **Spacing comes from `theme/Spacing.kt`.** Six steps on a 4dp grid; no screen invents a seventh.

## Commands

```bash
./gradlew assembleDebug          # build
./gradlew installDebug           # build + install on the connected phone
./gradlew test                   # JVM unit tests
./gradlew connectedAndroidTest   # instrumented tests (app/src/androidTest) — needs a device
./gradlew lint
./gradlew spotlessApply          # format (the CI gate is spotlessCheck)
./gradlew assembleDebug -PreleaseShapedDebug   # debug id, R8 on — find minification bugs early

python3 scripts/project.py                      # what the toolchain thinks this app is called
python3 scripts/translation-gate.py --report    # what translations does this branch still owe?
python3 scripts/translation-gate.py origin/main # the gate itself — would this merge?
python3 scripts/schema-gate.py origin/main      # gates schema changes from version 1 (ADR-0001)
python3 scripts/notes-gate.py
adb devices                                     # confirm the phone is attached

uv run --directory ml darts-ml paths            # where DARTS_DATA is; refuses one inside the repo
uv run --directory ml darts-ml <step> s01       # ingest, label, prefill, review, check, overlay, repeatability
uv run --directory ml darts-ml train --name <name>   # a training run into $DARTS_DATA/runs/<date>-<name>/
uv run --directory ml darts-ml predict --run <run>    # the predictions file `evaluate` reads, on the Held-out set
uv run --directory ml darts-ml pull-marked --serial <serial>   # the debug build's marked Visits into $DARTS_DATA/phone-captures/
uv run --directory ml darts-ml mounted-session s20 --day <date> --height-cm <h> --distance-cm <d> --angle-deg <a> --light day --phone <phone>   # one mount position's session, one Photo per Visit
uv run --directory ml darts-ml evaluate --predictions <file> --session s20   # a gate session, outside the Held-out set (predict takes --session too)
uv run --directory ml darts-ml evaluate-marked --run <run>      # a chosen run on those Visits, the real test set: never to choose a run
uv run --directory ml darts-ml renders import <folder> --set <name> --renderer <clone> --look owner   # darts-render frames into $DARTS_DATA/renders/<name>/
uv run --directory ml darts-ml train --name <name> --renders <set>[,<set>] --render-weight 0.5   # DeepDarts plus renders
uv run --directory ml darts-ml train --name <name> --public <set>[,<set>] --public-weight 0.3    # DeepDarts plus public real photos
uv run --directory ml darts-ml whole-dart train --name <name>   # the whole-dart model, on labels/training-manifest.json; predict --run <run> reads it
uv run --directory ml python -m unittest discover -s tests   # ml/'s tests (need jpegtran and a synced PyTorch extra)
```

## Layout

```
app/src/main/java/<namespace>/
  MainActivity.kt, MainApplication.kt, AppContainer.kt, Navigation.kt, NavigationKeys.kt
               the app shell and Nav3 wiring stay at the package root, not under ui/ — they describe
               how the app hangs together rather than any one screen
  data/        preferences (DataStore); Room behind the launch gate, and VisitStore, the Hub's Visits
               and a Remote's waiting ones
  media/       MediaFiles.kt — the single path for persisting images, kind-aware
  theme/       generated palette, type scale, spacing, the night-mode window half
  scoring/     a Photo in, the Board and its Darts out: the port of ml/'s locate(), on LiteRT
  camera/      the Mounted camera (ADR-0009): CameraX, the pairing payload, the no-backup pairing
               store with the role, and the dim rules; its screens are in ui/camera/
  link/        the Mounted camera's link (ADR-0009) and the Remote link (ADR-0010): the Keystore key, NSD,
               the frames, the pinned TLS, the pairing proof and the local-peer check
  share/       the share route (ADR-0011): ShareEndpoint, its own host guard, ShareClient over
               HttpsURLConnection, the receipt and the labels; only the debug build calls it yet
  tip/         the tip through Play Billing, held by AppContainer so a purchase finishes after its
               screen is gone, and the rule for its one ask on the home screen (ADR-0007)
  ui/          Compose screens + ViewModels, one package per area; ui/visit/ is the home tab,
               ui/roles/ holds the Hub's screen, the Remote's pairing and the choice between them,
               ui/history/ a Remote's History and the Hub's Photos row in Settings, and
               ui/scoreboard/ the Scoreboard on a Second screen (`docs/phase-T.md`)
  ui/support/  Help and feedback, Credits and Settings' About rows — shared by every app. Only
               SupportConfig.kt is this app's; the rest, and each strings.xml's shared:support block,
               arrive from android-starter's scripts/sync-support.py, so change them there

app/src/debug/    the developer-only build: Settings' debug section (R2's thread count, the marked
                  Visits kept), the timing line, each marked Visit kept for `darts-ml pull-marked`,
                  the camera screen's capture button, the link's address field, its capture
                  button and R2's MulticastLock switch, the seed receiver that sets `visits_scored`
                  for `edge-to-edge.py`'s scenes, the Scoreboard's safe-area frame and idle in
                  seconds, the Visit screen's *Send (staging)* with the staging Worker's host, and
                  the debug app name
app/src/release/  only the no-op half of each seam, so main/ can call it unconditionally
scripts/          the Python toolchain. project.py is the one place the app's identity lives
ml/               the data tools for ADR-0008's model, a uv project with its own lockfile; code
                  only, the data stays in DARTS_DATA. ml/README.md says how to run each step
art/             mark.py is the identity; both generators derive from it
```

## Versions

Pinned in `gradle/libs.versions.toml`: **AGP 9.0.1, Kotlin 2.3.20, Gradle 9.1.0, Compose BOM
2026.03.01**. `compileSdk`/`targetSdk` 36, `minSdk` 26, JDK 21 toolchain.

`compileSdk` stays at **36**: it is the combination AGP 9.0.1 validates against. Bump deliberately,
with a build to prove it.

## Environment notes

<Fill this in for the machine and phone you actually develop on — it is the section that saves the
most time, and none of it is discoverable from the code. What belongs here:>

- Whether there is an Android Studio, or everything is CLI against a physical phone over USB.
- **More than one device attached: name one.** Gradle and adb both reach every attached device;
  set `ANDROID_SERIAL` (both honour it) or pass `adb -s <serial>`. List each phone here with its
  serial, API level, and whether it is a test phone to drive at will or someone's phone in use.
- **A screenshot of a sleeping phone is its lock screen.** `adb shell svc power stayon usb` keeps it
  awake on USB, and `adb shell wm dismiss-keyguard` gets past a swipe lock.
- **On Xiaomi/HyperOS, MIUI optimisation decides whether adb installs work.** Off, they are
  tap-free; the toggle is at the bottom of Developer options, revealed by tapping "Reset to default
  values" a few times, and an OS update can turn it back on, so check
  `adb shell getprop persist.sys.miui_optimization` reads `false`. On, installs fail
  `INSTALL_FAILED_USER_RESTRICTED`: a split-APK install (`connectedAndroidTest`) prompts on the phone
  and a missed prompt fails the run, and the first install of a brand-new `applicationId` is refused
  outright with no dialog. "Install via USB" lifts that but wants a Mi account and a SIM. With
  neither, install both APKs plain and run the instrumentation directly:
  ```bash
  adb install -r -t app/build/outputs/apk/debug/app-debug.apk
  adb install -r -t app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
  adb shell am instrument -w <applicationId>.debug.test/androidx.test.runner.AndroidJUnitRunner
  ```
  and for a brand-new `applicationId`, `adb push` the APK to `/sdcard/Download/` and tap it in the
  file manager.
