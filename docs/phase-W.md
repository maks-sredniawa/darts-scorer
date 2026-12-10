# Phase W — The app finds each Dart whole, and scores real Visits on the owner's Board about twice as often right

Sequence lives in [`PLAN.md`](PLAN.md); the live worklist lives in [`DOD.md`](DOD.md). This phase
relies on ADR-0008, above all its 2026-12-08 amendment (a Dart is found whole), and on phase 1's
pipeline and parity gate ([`phase-1.md`](phase-1.md) §1, §2). It closes the obligations that
amendment lists for the first build shipping the whole-dart model. [`CONTEXT.md`](../CONTEXT.md) is
owed nothing: Entry point, Rear point, Board, Dart and Visit already cover it, and nothing the player
sees gets a new name.

**What closing this phase means.** Today the app reads a Photo in two passes of the shipped keypoint
model: the first finds the Board on the whole Photo, the second finds the Board again and the Darts
as points on a crop around it. On the owner's 101 marked Visits that reads 22 Visits exactly right
and 43.6% of Darts right. After this phase the second pass is the whole-dart model (run
`2026-12-08-whole-dart-2`, 640 px), which finds each Dart as a whole object, on a crop framed from
the first pass's Board; the Board and its scoring are otherwise unchanged. In Python that pipeline
reads the same Visits 41 exactly right and 62.0% of Darts right, and its pass costs what the shipped
second pass costs on the owner's phone. The difference a device can be asked about: **on the owner's
phone, `darts-ml phone-parity` shows the app's new pipeline giving the same Darts as Python's on
manifest val Photos written through `MediaFiles` (§1), and the debug timing line reads both passes
within the warm-phone spread of phase 1's R2, no more than 10% over its 1240 ms median (§1, R2).**

**This file opens the phase:** the PR that adds it also adds phase W's paragraph to `PLAN.md` and its
items to `DOD.md`. The whole-dart model was planned and trained under phase M2's ADR amendment, not as a phase of its own, because until both of
its gates were read the app did not change. They were read on 2026-12-09 (below), so the app's part
is a phase now.

---

## Decisions for the owner

1. **The app ships two model files.** The shipped keypoint model stays for the first pass (it finds
   the Board), and the whole-dart model joins it for the second. Each is about 12.8 MB, so the
   download grows by roughly that much: LiteRT files compress poorly. A single model that finds both
   Board and Darts would avoid it, but it is a new model with its own gates, not this phase.
   *Recommendation: accept the size for 1.0; revisit only if the listing's download size becomes a
   complaint.* **Taken as recommended (owner, 2026-12-09).**
2. **The switch is all at once, not behind a setting.** A setting would ask the player to judge two
   detectors; the marked Visits already judged them. The debug build keeps a switch back to the
   shipped second pass (§3) so the owner can compare on the same Photo.
   *Recommendation: as written.* **Taken as recommended (owner, 2026-12-09).**
3. **The model file is CC BY-SA 4.0** (ADR-0008, 2026-12-08, accepted by the owner on 2026-11-20).
   This phase adds the `LICENSE` paragraph excepting it, the licence text, and the Credits lines.
   Nothing is decided here; it is listed so it is not a surprise in review. **Confirmed (owner,
   2026-12-09).**

---

## 0. What this phase inherits

- **Phase 1's pipeline** (`scoring/`): `PhotoReader` runs both passes through `LiteRtModel`, `Warp`
  letterboxes the first pass's input and frames the second pass's crop (`CROP_FILL` 0.8), `Decode` turns heads into Calibration points and Entry points,
  `Homography` fits the Board, and `Decode`'s keep rule keeps at most three Entry points, none beyond
  1.8 Board radii. Its Kotlin is held to Python's `locate()` by phase 1's parity gate
  (`PhoneParityTest`, `darts-ml phone-parity`), and its unit tests read fixtures `darts-ml
  phone-fixtures` writes.
- **The whole-dart model and its reading in Python**: `ml/src/darts_ml/whole_dart_*.py`. A find's
  confidence is its Entry heat; finds come from 3×3 peaks at threshold 0.3, two finds are one Dart
  only when both their Entry points and Rear points lie within 8% of a Dart's length (at least 6 px);
  the crop is framed with the Board's outer double at 0.67 of the 640 px input
  (`whole_dart_data.FILL`), not phase 1's 0.8. `evaluate-marked --whole-dart` reads it on the first
  pass's Board (`locate.passes()`), with the app's keep rule.
- **The two gates, read 2026-12-09** (`DARTS_DATA/plans/2026-11-23-whole-dart-model-loss-review.md`):
  - *Latency:* LiteRT `benchmark_model` at the app's 2 threads on the owner's Xiaomi 24115RA8EG
    (Snapdragon 7s Gen 3): the whole-dart pass at 640 px 282 ms median, the shipped pass 282 ms
    (314 ms re-read warmer). 704 px read 350 ms and 800 px 478 ms, so 640 is the size that passes.
  - *Marked Visits, read once:* 41/101 exactly right and 188/303 Darts right (62.0%) with the Board
    from the first pass alone, against the shipped model's 22/101 and 132/303. 54 of the owner's
    Darts got no find; that is the next model's work, not this phase's.
- **The export and its parity**: `darts-ml export --format litert` writes the whole-dart model with
  outputs `dart` (1×10×320×320) and `rear` (1×1×160×160), and `export-parity` holds the file to
  PyTorch: 170/170 finds on 153 val Photos, the largest Entry distance 0.00001 px for LiteRT and
  0.00000 px for ONNX (the description of [PR #96](https://github.com/maks-sredniawa/darts-scorer/pull/96),
  and QA's 30-Photo re-run there).
- **The asymmetry that shapes the phase:** the model and its decoding in Python are proven on the
  owner's real Visits; the Kotlin port is proven only by parity against Python. So parity is the
  gate, and a parity pass is what lets the Python reading stand for the app's.

## What is in, and what is deliberately not

**In:** the whole-dart model, in `app/src/debug/assets/model/` for A and `app/src/main/assets/model/`
from B; its decoding ported to Kotlin; `PhotoReader`'s
second pass replaced by it, framed at 0.67 from the first pass's Board, which the scoring then uses;
the parity gate extended to it; the debug build's switch back and its timing line; the Credits, the
`LICENSE` paragraph and the licence text the ADR amendment lists.

**Not in, and each with a reason rather than a phase:**

- *The Rear point or the box on screen.* The player corrects Entry points; a drawn flight adds
  clutter on an 8 dp bed and a second thing to correct. The Rear point is the model's evidence that
  a find is a Dart, not something the player needs.
- *The 704 or 800 px model.* They fail the latency gate (350 and 478 ms against 282 ms), for a
  close-pair gain 148 val Photos cannot show is real: at matched precision, 16, 20 and 21 of the 45
  close pairs found at 640, 704 and 800 px (`DARTS_DATA/runs/overnight-2026-12-08/report.txt`).
- *Retraining for the owner's Board.* The 54 unfound Darts call for more of the owner's Mounted
  camera Visits; that is data, and the next candidate is read on the marked Visits as this one was.
  Shipping run 2 now does not wait for it.
- *Re-reading the marked Visits through the app.* They are read once per candidate; parity (§1)
  makes the app's reading Python's, so the Python reading stands for this build.

**The tempting one: keeping the shipped second pass as a fallback** when the whole-dart pass finds
nothing. It would put back exactly the false points on clips and logos the amendment exists to
remove, and it would double the second pass's time on the Visits that are hardest already. A Board
with no Dart found is a Visit of three Misses the player corrects, as today.

---

## Checkpoints

| | Checkpoint | Merges | Depends on |
| --- | --- | --- | --- |
| **A** | **The gate** — the port, in the debug build only, matches Python on the phone (§1) | `chore(ml):` fixtures and parity tooling; the Kotlin behind a debug switch, the model file in `app/src/debug/assets/model/` only, `feat:` withheld | — |
| **B** | The app reads every Photo the new way; the model file moves to `app/src/main/assets/model/` in the same change as the Credits, `LICENSE` paragraph and licence text (§2, §4) | `feat:` | A |
| **C** | The owner's readings on real Visits (R3) | no commit: readings | B |

A comes first because it is the only question that can veto the phase: if the Kotlin cannot be made
to match Python, the Python reading on the marked Visits says nothing about the app. A builds the
port in full, but the release build keeps reading the shipped way until A's verdict and carries no
whole-dart file, so a failed gate costs no release and no release build ever holds the CC BY-SA file
without its attribution. B is small once A holds: the switch, the file's move, the credits.

---

## 1. The gate: does the app's new pipeline match Python's, on the phone, in time?

### The question, in the form that can be measured

On the owner's phone, for manifest val Photos written through `MediaFiles` and read by the app's
debug build with the new second pass: does every Photo give the same number of Darts as Python's
`evaluate-marked`-style reading of the stored file (first-pass Board, the exported whole-dart LiteRT
file at 640, keep rule), with every matched Entry point within 0.05 mm on the Board? And do both
passes, end to end, read within the warm-phone spread of phase 1's R2 (1261, 1240, 1236 ms at 2
threads), no more than 10% over its 1240 ms median?

### The apparatus

None of the whole-dart half exists yet; A builds it, beside phase 1's tooling, which stays as it is.

- `darts-ml phone-fixtures` will take `--whole-dart <run>` and write the whole-dart decoding fixtures
  (the raw `dart` head from that run's exported LiteRT file, and Python's finds, for a few Photos)
  that the Kotlin unit tests read, as phase 1's decoding fixtures are read.
- `darts-ml phone-parity` will take `--whole-dart <run>`. With it, it pushes **manifest val** Photos
  (today it pushes DeepDarts' val), runs `PhoneParityTest` on the phone with the new second pass, and
  compares the phone's Darts with a Python reference that runs the **exported** whole-dart LiteRT
  file, not the PyTorch weights, on the first-pass Board of the same stored files. Its model check
  (`same_model`, today the keypoint run against `darts.tflite` alone) will hold both asset files to
  their runs' exported `best.tflite`: `darts.tflite` to the keypoint run, `darts-whole.tflite` to the
  whole-dart run.
- R1's command is the one these options make runnable.
- The debug timing line (`ReadTiming`, `app/src/debug/`) already reads both passes; it reads the new
  pipeline when the debug switch (§3) selects it.

### The verdicts, decided now

1. **Same Darts on every Photo and within 0.05 mm, and both passes within the warm-phone spread of
   R2 (no more than 10% over its 1240 ms median, so 1364 ms at most)** → B.
2. **Same Darts, but both passes more than 10% over R2's median** → find where the time goes (the 0.67 framing's warp, the decoding's peak search) before B; the model's own
   pass is already measured equal, so the cause is in Kotlin.
3. **A Photo with different Darts** → it is a port bug until shown otherwise: a fixture reproduces
   it in a unit test, and B waits. Loosening 0.05 mm is not a verdict.

## 2. The second pass, ported (`scoring/`)

- **`LiteRtModel`** loads a second file, `model/darts-whole.tflite` (from `app/src/debug/assets/` in
  A, from `main/` from B). It has to be generalised first: today it picks its outputs by the keypoint
  model's channel counts (82, `CALIBRATION_CHANNELS + 2`, and 3), so it cannot load the whole-dart
  file as is. The interpreter half is shared, and `LiteRtDartModel` beside it picks only the `dart`
  head, by its 10 channels; the `rear` head is never read, since nothing the app keeps comes from it.
- **`Warp`** frames the whole-dart crop with fill 0.67 through `framing`'s existing `fill` argument;
  the only new thing is the named constant, `WHOLE_DART_FILL`, beside `CROP_FILL`. The first pass is
  letterboxed (`Warp.letterbox`) and never used `CROP_FILL`; `CROP_FILL` (0.8) frames the shipped
  second pass, which the debug switch keeps.
- **`DartDecode`** (new, beside `Decode`): sigmoid of the Entry heat; 3×3 peaks at 0.3; per peak the
  offsets and the vector to the Rear point (×64 px); the segment suppression (8% of a Dart's length,
  at least 6 px). A find keeps its Entry point, its Rear point and its confidence (the Entry heat),
  which is all the suppression and the keep rule read. The box (softplus ×64 px), Rear-visible and
  the Rear heat at the Rear point are not ported: no rule in the app reads them, so they stay in
  Python's `Found`, for the record. Pure Kotlin on arrays, no Android, so its tests run on the JVM
  against the fixtures.
- **`PhotoReader`** runs pass 1 as today and fits the Board from it (`Homography`, RANSAC), frames
  the whole-dart pass from that Board, decodes, maps each Entry point back to Photo pixels and then
  to Board mm through the first pass's homography, and applies the existing keep rule
  (`Decoding.keptEntries`: at most three, none beyond 1.8 radii) at the whole-dart threshold.
  `keptEntries`' own threshold (`ENTRY_THRESHOLD`, 0.25) sits below the whole-dart cut (0.3), so it
  takes the threshold as an argument and the whole-dart path passes 0.3 explicitly. A Photo whose first pass finds no
  Board shows no Board, as today. The second keypoint pass is not run.
- The Visit screen, the correction keypad and the Score are untouched: they receive Entry points
  in Board mm as before.
- **2026-12-10, from 0.6.1:** `PhotoReader` runs the whole-dart pass only on a Board not seen
  face-on; a face-on Board gets the shipped keypoint second pass, as before 0.4.0 (§5). Only the
  chosen pass runs.

## 3. The debug switch

`app/src/debug/` gets a Settings row, *Second pass: whole Darts / points (shipped)*, defaulting to
points (shipped) in A, where it is the only way the whole-dart pass runs, and to whole Darts from B. The release build has no such row (the seam's release half is a constant), so
no string reaches the translation gate. It exists for the owner to read the same Photo both ways
while the new model is young. From 0.6.1 it has a third choice, *By angle*, its default and the
release build's constant: §5's route. *Whole Darts* and *Points (shipped)* still force either pass.

## 4. What the build that ships it owes (ADR-0008, 2026-12-08)

All of it lands in B's change that moves `darts-whole.tflite` and `darts-whole.json` from
`app/src/debug/assets/model/` to `app/src/main/assets/model/`, so no release build carries the file
without its attribution.

- **Credits** (`ui/support/SupportConfig.kt`, `BUNDLED_CREDITS`): dartscribe ("Ercan Akyürek",
  CC BY-SA 4.0), each Roboflow workspace the amendment's table names (CC BY 4.0), beside DeepDarts,
  and the whole-dart model file's own line: CC BY-SA 4.0. `SupportConfig.kt` is the app's own file
  under the shared-support sync, so this does not touch android-starter.
- **`LICENSE`**: a paragraph excepting `app/src/main/assets/model/darts-whole.tflite` as CC BY-SA 4.0, the first
  data exception in it.
- **`assets/licences/`**: the CC BY-SA 4.0 text, beside the CC BY 4.0 text DeepDarts' credit already uses.
- **The model file's record** (`darts-whole.json`, beside it, as `darts.json` is): run, weights
  sha256, size, operations, as `darts-ml export` writes it.

## 5. The route: a face-on Board goes to the keypoint pass (2026-12-10)

R4 found that the whole-dart model cannot see a Dart photographed face-on, where the keypoint pass
reads well, and that on angled Photos it is the other way round. The owner chose on 2026-12-10 to
route each Photo by how face-on its Board is, until one model reads both views (ADR-0008, *Read —
2026-12-10*).

- **The measure, the axis ratio:** the first pass's homography projects the r = 170 mm ring, 72
  points, into the Photo; the ratio is the minor over the major axis of those points' spread, 1.0
  face-on and about the cosine of the tilt otherwise. `ml/`'s `route.axis_ratio` and
  `scoring/Route.axisRatio`, held to the same value on one matrix by `test_route.py` and `RouteTest`.
- **The route:** a ratio of 0.95 or more (about 18° off square) takes the keypoint second pass, the
  pre-0.4.0 path: the Board found again and Entry points on the 0.8 crop, kept at 0.25. Anything
  less takes the whole-dart pass on the first pass's Board (§2). No first-pass Board, no Board, as
  before. The cut-off was chosen outside the test set (R5).
- **Not the fallback ruled out above:** the pass is chosen from the Board before either runs, never
  from what the whole-dart pass found, and only one runs.
- **Parity:** `phone-parity --whole-dart` reads the routed pipeline, on manifest val Photos and 30
  DeepDarts val Photos (`--face-on`), so both sides of the route are read; the cut-off travels in
  `expected.json` and the phone fails a run whose cut-off is not its own (R7).
- **`evaluate-marked --whole-dart`** prints the routed reading after the other three (R6).

## Tests

- `DartDecodeTest` (JVM): the fixtures' `dart` heads decode to Python's finds exactly (count; Entry
  and Rear within 1e-4 px; confidence within 1e-12); a find under 0.3 is dropped; two finds with both
  ends within 8% of a length merge, and touching Entry points with flights apart stay two. Fails
  towards a port that drifts.
- `WarpTest`: the 0.67 framing's matrix equals Python's `framing(..., 0.67)` for the fixtures' Boards.
- `PhotoReaderTest` (JVM, fakes for `LiteRtModel`): the second keypoint pass is not run; a Photo with
  no first-pass Board yields no Board; at most three Entry points, none beyond 1.8 radii, in Board mm
  through the first pass's homography.
- `PhoneParityTest` (instrumented, §1): skipped without the pushed files, so CI stays green, as today.
- `RouteTest` (JVM) and `test_route.py`: a square-on Board reads 1.0, a camera 40° to the side reads
  the same ratio in both languages to 1e-12, and the cut-off itself is face-on. `PhotoReaderTest`: a
  face-on Board runs the keypoint model twice and the whole-dart model never, an angled one the
  reverse, and the switch forces either.

## Documents this phase amends

- **ADR-0008** (with B): under the 2026-12-08 amendment, the two gates as read (latency 2026-12-09, marked
  Visits 41/101), and the shipped app's second pass replaced.
- **`PLAN.md`**: phase W's paragraph and its line in Status. Done in the PR that adds this file.
- **`DOD.md`**: phase W's open boxes (A's readings, B's credits and licence, C's readings). Done in
  the PR that adds this file.
- **`LICENSE`**, **`assets/licences/`**, **`SupportConfig.kt`**: §4.
- **`docs/store-listing.md`**: the release notes of the version that ships B (player-visible: Darts
  are found more reliably on a real Board).
- `CONTEXT.md`, the privacy policy and the Data safety answers: nothing; no Photo leaves the phone
  and no permission changes.

## Known gaps, deliberately

- **One Dart in three on the owner's Board is still wrong or missed** (188/303 right). This phase
  ships the better model, not a finished one; the next candidate needs more of the owner's Mounted
  camera Visits.
- **Restated 2026-12-10 (R4): on handheld Visits it never trained on, the whole-dart model reads
  worse than the shipped keypoint model** (0/36 exactly right against 4/36; 25/108 Darts against
  47/108). The 188/303 above was read partly on its training data. The fenced test set holds no
  Mounted camera Visit, so the mount figure stands on R3's 10/45 alone. **From 0.6.1 such Photos go
  to the keypoint pass (§5): 4/36 and 47/108 (R6)**, which is the keypoint pass's own figure, not a
  gain over it.
- **The cut-off rests on no owner Photo between axis ratios 0.87 and 0.98** (R5). A handheld Photo
  taken 12° to 18° off square takes the keypoint pass on no evidence from the owner's Board; one
  further off than 18° takes the whole-dart pass, which no face-on Photo in R5 reached.
- **The Board comes from the first pass alone**, which is coarser than today's second pass (a median
  0.14 mm at the bull and 0.15 mm at the outer double between the two, on 25 DeepDarts val Photos
  ([PR #97](https://github.com/maks-sredniawa/darts-scorer/pull/97)'s QA)). On the marked Visits it cost nothing (41 either way); a
  Dart on a wire may still read differently by that much.
- **The download grows by about 12.8 MB** (decision 1).
- **The first pass still computes the shipped model's Entry heads**, which the app no longer reads
  once B ships. The same weights exported without them would find the same Board with less work in
  the first pass and a slightly smaller file, at the cost of an export and a parity check, not a
  training run. Not done here: both passes already read under phase 1's time (R2).

## Readings

The owner's phone, charging, battery saver off, `adb shell svc power stayon usb` during readings and
back off after; the phone's temperature noted beside each timing, since a warm phone read 314 ms for
a pass a cool one read at 282.

| # | Reading | Command | Result |
| --- | --- | --- | --- |
| R1 | The app's new pipeline against Python on manifest val Photos, stored through `MediaFiles` | `uv run --directory ml darts-ml phone-parity --run 2026-11-19-darts-640-s2-ring-ext --whole-dart 2026-12-08-whole-dart-2 --photos 150` | **2026-12-09, PASS**, Xiaomi 24115RA8EG, debug build of `ba49fdb` (no scoring change since), 29.8 °C: 170 Photos (150 manifest val, 20 of them again as Display P3 copies); Board found by both on 165, by neither on 5; the same number of Darts on all 165; matched Entry points worst 0.00039 mm, crossings worst 0.00004 mm. Verdict 1 |
| R2 | Both passes end to end at 2 threads, three Photos, against phase 1's R2 | the debug timing line, read in `adb logcat -s PhotoReader` | **2026-12-09, PASS**, same phone and build, charging, 29.8 °C, one of the owner's Mounted camera Photos (1532×2048, manifest val `mount/chunk-001/14`) picked through the Picker: whole Darts 1555 ms (the first read after the switch, the interpreters' warm-up), then 1209, 1205, 1253; median of the warm three 1209 ms, under the 1364 ms bar. The shipped second pass on the same Photo, same session: 1312, 1291, 1290, 1288 ms. Verdict 1 |
| R3 | Real Visits on the owner's Board with the release-shaped build, Darts right as the owner judges them | the owner's Visits, marked in the debug build and pulled with `darts-ml pull-marked` (not a re-read of the 101) | **2026-12-09**, owner's Xiaomi 24115RA8EG, the debug build of checkpoint B and then of PR 104 (the release build's scoring, same model and pipeline), 45 Mounted camera Visits at the owner's Board, Board found on all 45: **10/45 Visits exactly right (22%), 85/135 Darts right (63%)**, against Python's 41/101 and 62.0% on the earlier marked Visits. Of the 135 Darts the owner accepted 60, dragged 35 (some only nudged), tapped in 39 the app never found, and set one more it never found on the keypad, 40 in all. Missed Darts are the next model's work (*Known gaps*). The 8 Visits kept from R2's timing reads, one manifest val Photo read again and again, were moved to `DARTS_DATA/phone-captures-excluded/` and are not counted, nor is one Visit whose Photo is a byte-for-byte copy of a 2026-11-22 test Photo |
| R4 | The gate restated on the fenced test set (ADR-0008, 2026-12-09 amendment): the marked Visits of days never trained on, read once per run | `uv run --directory ml darts-ml evaluate-marked --run 2026-11-19-darts-640-s2-ring-ext --whole-dart <run>`, on CPU | **2026-12-10, after PR 109.** 36 Visits, all handheld (17 of 2026-11-20, 19 of 2026-11-22), Board found on all 36. The shipped keypoint model, both passes: **4/36 exactly right, 47/108 Darts right**. Whole-dart run `2026-12-08-whole-dart-2` (the model 0.4.0 to 0.6.0 ship): **0/36, 25/108** with the Board from both passes, 27/108 from the first pass alone; of the 57 Darts the owner moved, 55 had no whole-dart Entry point left to match. Run `2026-12-09-whole-dart-7-mount2`, chosen on val before this read: 0/36, 25/108 and 31/108. **The 41/101 that shipped the whole-dart model came from the 2026-11-23 Mounted camera Visits it trained on; on handheld Visits it never saw, it reads worse than the model it replaced.** **The cause, read outside the test set (2026-12-10): the whole-dart model cannot see a Dart photographed face-on.** The test Photos are all face-on (the Board's projected ring at a median axis ratio of 0.996; the mount days 0.79 and 0.48), and on them it keeps about 0.3 Entry points a Photo against the old pass's 2.7, read from pixels alone. With labels, outside the test set: on 2026-11-23's 13 face-on Visits, never trained on, the old pass reads 12/13 exactly right and run 2 1/13; on its 50 angled Visits 6/50 against 40/50; on 2026-12-09's angled Visits, never trained on, 0/45 against 10/45; on DeepDarts' 1070 face-on val Photos 69% against 4%. Only 28 of the manifest's 1522 Photos with Darts are face-on, and the homography augmentation cannot turn a Dart seen from the side into one seen end-on. `evaluate-marked`'s whole-dart path matches `whole-dart predict` within 0.01 px: no fault. The 2026-12-08 gate's 41/101 was 40 angled Visits and 1 face-on Visit of the trained-on day, and none of the 36. Outputs in each run's `marked-visits-fenced-reading.txt` |
| R5 | The route's cut-off, chosen outside the test set: the keypoint second pass, the whole-dart pass on the first-pass Board, and the route between them at candidate cut-offs | a script in the session's scratchpad over `route.axis_ratio`, `locate.passes` and `located_darts`, as `evaluate-marked` reads them; no 2026-11-20 or 2026-11-22 Visit opened | **2026-12-10, cut-off 0.95.** On every set with Darts on the owner's Board or DeepDarts', the route reads the same anywhere from 0.88 to 0.98, because no Photo there has an axis ratio between 0.87 and 0.98: DeepDarts val runs 0.983 to 1.000, 2026-11-23's face-on Visits 0.986 to 0.997 and its angled ones 0.51 to 0.87, 2026-12-09's 0.47 to 0.67. At 0.99, 70 DeepDarts val Photos (`d2`, 0.983 to 0.986) and 11 of 2026-11-23's face-on Visits fall to the whole-dart pass and the route loses 36 and 11 exact. Manifest val alone rises with the cut-off (95/145 exact at 0.95, 101 at 0.98), but its 17 Photos at 0.95 or more are 7 empty Boards, where the keypoint pass finds false points, and 8 cropped shots from a Roboflow set the whole-dart model trains on: manifest val is that model's own kind of Photo, and none of it is the owner's Board. 0.95 keeps 0.033 below every face-on Photo, about 7° of tilt, at a cost of 6 exact on manifest val against 0.98. The table is below |
| R6 | The fenced test set, read once with the route | `darts-ml evaluate-marked --run 2026-11-19-darts-640-s2-ring-ext --whole-dart 2026-12-08-whole-dart-2 --device cpu`, after the cut-off was committed | **2026-12-10.** All 36 Visits have a face-on Board (axis ratio 0.95 or more) and take the keypoint pass: **4/36 exactly right, 47/108 Darts right**, the keypoint pass's figure in R4, against 0/36 and 27/108 for 0.4.0 to 0.6.0's whole-dart pass on the same first-pass Board. Output in `DARTS_DATA/runs/2026-12-08-whole-dart-2/marked-visits-fenced-routed-reading.txt` |
| R7 | The routed pipeline against Python, on manifest val and face-on DeepDarts val Photos stored through `MediaFiles` | `darts-ml phone-parity --run 2026-11-19-darts-640-s2-ring-ext --whole-dart 2026-12-08-whole-dart-2 --photos 150` (`--face-on` 30 by default), with the LiteRT venv | **2026-12-10, PASS**, on the `pixel-api36` emulator (no phone attached), debug build of `9ee79c5`: 200 Photos (150 manifest val, 30 DeepDarts val, 20 Display P3 copies); Board found by both on 195, by neither on 5; Python routed 50 to the keypoint pass and 145 to the whole-dart model at 0.95, the phone's cut-off the same; the same Darts on all 200, matched Entry points worst 0.00039 mm, crossings worst 0.00018 mm. The emulator's 537 ms median says nothing about the phone's time (R2) |

R5's table: Visits (or Photos) exactly right, then Darts right; the route's count to the keypoint
pass in brackets. The 2026-11-23 Visits are 65 in all, 42 of them in the manifest, 39 of which run
2 trained on; the 23 outside it are the fair reading of the whole-dart pass. Manifest val is its
`val` split without `phone-captures` Photos, with three Darts at most and nothing hidden or ignored,
scored against the Board the manifest records.

| Set | Keypoint pass | Whole-dart pass | Route 0.85 | 0.90 | **0.95** | 0.97 | 0.98 | 0.99 |
| --- | --- | --- | --- | --- | --- | --- | --- | --- |
| DeepDarts val, 1070 | 740, 1857/2114 | 40, 205/2114 | 740, 1857 (1070) | 740, 1857 | **740, 1857 (1070)** | 740, 1857 | 740, 1857 | 704, 1758 (1000) |
| 2026-11-23, 65 | 18, 85/195 | 41, 161/195 | 52, 174 (14) | 52, 174 (13) | **52, 174 (13)** | 52, 174 | 52, 174 | 41, 163 (2) |
| 2026-11-23 outside the manifest, 23 | 18, 57/69 | 6, 44/69 | 17, 57 | 17, 57 | **17, 57 (13)** | 17, 57 | 17, 57 | 6, 46 (2) |
| 2026-12-09, 45 | 0, 15/135 | 10, 85/135 | 10, 85 (0) | 10, 85 | **10, 85 (0)** | 10, 85 | 10, 85 | 10, 85 |
| Manifest val, 145 | 31, 219/435 | 105, 378/435 | 89, 346 (40) | 92, 357 (26) | **95, 363 (17)** | 99, 369 (10) | 101, 373 (7) | 102, 374 (5) |
