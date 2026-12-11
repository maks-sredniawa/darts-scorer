# Phase 2 — A Visit photographed from several Angles is scored once, from all its Photos, and the app asks for another Angle only when a Dart is missing, unsure, on a wire, or placed in different beds by two Photos

Sequence lives in [`PLAN.md`](PLAN.md); the live worklist lives in [`DOD.md`](DOD.md). This phase
carries out the merge ADR-0008's Decision has described since 2026-11-11 (*Several photos are merged
in board millimetres*), and amends that bullet with what the readings choose. It also builds on the
ADR's 2026-11-22 amendment (the Mounted camera), its 2026-12-08 amendment (the whole-dart model), and
its 2026-12-10 route (a face-on Board to the keypoint pass). It builds on `phase-W.md` §5, and on
`phase-H.md` D7 and §7: up to three cameras per Visit, collected and not merged, with one camera
scoring. That checkpoint D is in review as PR 122. ADR-0010 is amended for the merged Visit on the
link and in the database. [`CONTEXT.md`](../CONTEXT.md) already has **Angle** (*another angle* is
what the app asks for when it is unsure). It gains no new word, D9 taken or dropped, but two entries
widen in the PR that adds this file: *unsure* (§2's four reasons, low confidence being one) and
*the app's reading* (the merged reading, with several Photos).

**What closing this phase means.** Today a Visit is scored from one Photo. A handheld player takes
one Photo. With several Mounted cameras each takes one, the main camera's reading scores, and the
others show beside it with their totals (PR 122). After this phase every Photo of a Visit with a
Board found is read and merged in Board millimetres into one reading. A Dart one Photo misses is
taken from another, and a Dart two Photos place apart is marked *Check* with its reason. On the
handheld path the app asks for another Angle only when the reading needs one. The difference a
device can be asked about: **on Visits of the owner's Board kept as gate Visits (§1), the merged
reading scores at least 10 percentage points more Visits exactly right than the first Photo alone,
with no fewer Darts right. On the handheld path, the asked-for Angles reach within 5 points of
all three Photos merged, at no more than 2.0 Photos a Visit on average (§1, R2).**

**This file opens the phase.** The PR that adds it also points `PLAN.md`'s phase 2 paragraph here
and adds phase 2's boxes to `DOD.md`. It also corrects three things here, first:

- **`PLAN.md`'s paragraph names the three triggers, but not the fourth.** ADR-0008 asks for another
  Angle also when the Photos disagree on a Dart's bed. That trigger exists only once a second Photo
  does, so it is in here too (§4).
- **ADR-0008 matches each further Photo "to the darts found so far".** That makes the merge depend
  on which Photo came first, so choosing another main camera could change the Score. D2 recommends
  an order-independent match instead.
- **None of the multi-Angle data the plan assumed exists.** `phase-M1.md` §3's three-Angle Capture
  sessions (p1 front, p2 left, p3 right) were never taken, and `DOD.md`'s M1 boxes are open. Every
  marked Visit in `$DARTS_DATA/phone-captures/` is one Photo. So this phase collects its own Visits
  (§1), and that collection is most of its calendar time.

---

## Decisions for the owner

**Answered 2026-12-10: every recommendation taken**, D8's removal included, with the explicit yes
it asked for. D12's recommendation is taken too, and its hardware was named on 2026-12-10: there
is no third phone right now. D1 to D7 set the rule, and they are decided before the development Visits are read, so that a figure cannot argue a rule into being. D8 to D10 shape
what the player sees (the design review in §5 is Fable's, asked on 2026-12-10). D11 to D13 are the
collection and the plumbing.

| # | Decision | Options | Recommendation | Owner |
| --- | --- | --- | --- | --- |
| **D1** | **The agreement radius**: Entry points from two Photos closer than this, in Board mm, are one Dart | a fixed value now; chosen on the development Visits from 4, 6, 8, 10 and 12 mm | **Chosen on the development Visits** (R1), the value with the most Visits exactly right, a tie going to the smaller. It is committed before any gate Visit is read, as the route's 0.95 was (`phase-W.md` R5). The range is the error, not a guess: run 9's mount validation at epoch 18 logs an Entry point error of 1.1 mm median and 6.2 mm p90 (`$DARTS_DATA/runs/2026-12-10-whole-dart-9-faceon.train.log`), so two Photos of one Dart can sit up to about 8 mm apart. Three Darts in one treble can sit closer than that. A value above "a few millimetres" amends ADR-0008's wording | As recommended: chosen on the development Visits (R1) |
| **D2** | **How Entry points are matched across Photos** | (a) ADR-0008's sequential way: each further Photo matched to the Darts so far; (b) one best grouping over all Photos at once | **(b)**. With at most three Photos and three Entry points each, every grouping can be tried: no group holds two points of one Photo, no two members lie further apart than D1, and the total spread is the smallest. The result does not depend on the order, so the main camera, or which handheld Photo came first, never changes the Score. A test holds it (*Tests*) | As recommended: (b), one best grouping over all Photos |
| **D3** | **A merged Dart's position** | (a) the mean weighted by confidence (ADR-0008); (b) the plain mean | **(b), unless R1 shows (a) gaining at least two development Visits.** The two second passes' confidences are not on one scale: a face-on Photo is read by the keypoint pass and an angled one by the whole-dart pass (`phase-W.md` §5). A merge of a handheld front Photo with a Mounted camera's angled one would weigh one model's numbers against the other's | As recommended: (b), the plain mean, unless R1 shows (a) gaining two Visits |
| **D4** | **A Dart found in one Photo of several** | (a) kept, and always *Check*; (b) dropped when two or more other Photos found a Board and no Dart there; (c) kept with its own confidence deciding *Check* | **(a)**, and it ranks below Darts that several Photos found, under the cap of three. A lone find is either a Dart hidden from the other Photos, which is what this phase exists for, or a false find (a wall hole, a clip), which is what *Check* is for. *The tempting one*, below, is (b) | As recommended: (a), kept and always *Check* |
| **D5** | **When the handheld path asks for another Angle** | any of ADR-0008's four triggers: fewer Darts than thrown; a Dart unsure (confidence below 0.5); the Photos disagreeing on a Dart's bed; an Entry point within *m* mm of a wire | **All four, with *m* chosen on the development Visits** (R1), at most 2 mm, as the largest value at which the wire trigger **adds asks on no more than 40% of development Visits** beyond those the other three triggers already ask. The budget is the wire trigger's addition, not the ask's total: *first* was wrong on 78–89% of Visits in phase W (R3, 35 of 45 on the mount; R6, 32 of 36 handheld), so G2's recall of 70% (§1) already means asking on more than half the Visits, and the count trigger alone may pass 40%. A total cap would fail G2 by construction. A fixed 2 mm would be far too much. *m* is measured to a wire's centre line, as `board.wire_distance_mm` measures it, so a point on the 1.5 mm wire is within 0.75 mm. By area, 26% of the Board's face (r < 170 mm) lies within 2 mm of a wire's centre, and 14% within 1 mm, so three Darts spread over the face would be asked on about 59% of Visits at 2 mm and 36% at 1 mm. Real throws cluster, so these figures are only the scale. That is the opposite of *as few Photos as it needs*. If no *m* of at least 0.5 mm meets the budget, the wire trigger fires only when a merged Dart's members lie on both sides of a wire | As recommended: all four triggers, *m* chosen on the development Visits |
| **D6** | **How many Darts a Visit is taken to have**, for D5's first trigger | three; whatever the player entered last time; no count trigger at all | **Three.** A bounced-out Dart, or a checkout on the first or second Dart, then costs one needless ask, which *Next Visit* declines and the demotion in §4 learns from. Without the count trigger, a Dart hidden in the first Photo is never asked for, and that is the case another Angle settles best | As recommended: three |
| **D7** | **Photos per Visit** | up to three handheld Angles; unlimited; up to three Photos of any kind | **Up to three Photos a Visit, of any kind**: three handheld Angles, or the cameras plus handheld Photos up to three. Phase H's frame bound already allows three Photos in a `VISIT`, M1's protocol takes three Angles, and D2's exhaustive grouping stays small. After the third, nothing more is asked; a Dart still unsure stays *Check* | As recommended: up to three Photos a Visit, of any kind |
| **D8** | **How the merged reading meets D's segment row** (§5) | (A1) the merged reading *is* the Visit: the segments only choose which Photo is shown, each draws the same merged Darts, and corrections work on any Photo; (A2) a first segment *All cameras · 81* beside D's per-camera segments with their totals | **(A1)**, Fable's recommendation. **It removes two things PR 122 adds**: the per-camera totals in the segments, and *To correct these Darts, score with this camera first.* A segment reading 60 over a Photo whose markers add up to 81 reads as a bug, and with every Dart counting, the line's cause is gone. The disagreement moves from the totals to the Dart that causes it (D10). The owner's rule is that a feature is removed only when he says so, so this needed his explicit yes, given on 2026-12-10 | As recommended: (A1), and **yes** to removing PR 122's per-camera totals and its *score with this camera first* line |
| **D9** | **Keeping a way to score with one camera** | keep D's *Score with this camera*, renamed **Score with this camera only**; drop it | **Keep it, renamed**, as the escape hatch for a knocked camera whose Photo spoils the merge. It turns the Visit into that camera's own reading, still drawn and correctable on every Photo, with **Scored with Camera 2 only.** under the Score and **Score with all cameras** to undo it. Taken or dropped, `CONTEXT.md` gains no word for it: *Score* and *Mounted camera* cover it | As recommended: kept, renamed *Score with this camera only* |
| **D10** | **The ask, and how it avoids nagging** (§4) | (a) the demotion alone: after three asks in a row answered with *Next Visit*, the ask drops to a text button until used once; (b) (a) plus a preference *Ask for another Angle*: *When needed* / *Never* | **(a)**. A preference asks the player to judge a rule the readings already judged; the demotion handles bounce-outs and checkouts by itself. (b) follows *Adding a preference* if wanted later | As recommended: (a), the demotion alone |
| **D11** | **With Mounted cameras, a Dart still unsure after the merge** | (a) *Check* with its reason only; (b) (a) plus a quiet text button **Add a Photo with this phone**; (c) an ask, as on the handheld path | **(b)**, never (c). The player set up cameras so as not to walk to the Board with a phone. On a Remote the Photo has to reach the Hub and join the Visit: phase H's `READ` frame gains the Visit's id (§6). If that slips, ship (a) and leave the button for later | As recommended: (b), with *Add a Photo with this phone* |
| **D12** | **The phones and the Visits for the gate** (§1) | — | **The Xiaomi 24115RA8EG as the Player's phone for handheld Angles, and the Redmi Note 8 Pro as a Mounted camera.** They are phase H's D2 pair: the Redmi that is the Remote in phase H's gate is the Mounted camera here, and every *Redmi* below means it in that role. With two phones the gate reads two kinds of Visit: three handheld Angles, and the Redmi's Photo plus one handheld Angle. Two or three Mounted cameras merged need more phones (phase H's D2 left them unnamed), so that half is R5, read only with phones enough, as phase H's R8. Whether a third phone exists is still to be named | Recommendation taken: the Xiaomi for handheld Angles, the Redmi as the Mounted camera. **No third phone right now** (owner, 2026-12-10), so R5 waits for one |
| **D13** | **Where the merge runs with a Hub, and how it is stored** | (a) on the Hub only, sent in `VISIT`; (b) on whichever phone shows the result, from the per-Photo readings `VISIT` already carries | **(b)**, one pure function in `scoring/` run by both. `VISIT` already carries each Photo's homography and Darts in Board mm (PR 122's `VisitWire`), so the link gains only the merged choice in `VISIT_EDIT` and a Visit id on `READ`. In the database a Visit gains a `merged` column: phase H's `visit.scoring` holds the position of the Photo that scores, and a sentinel such as −1 in it would be a loose value. If schema version 1 has reached a track by then, it is `MIGRATION_1_2` with `DOD.md`'s five points | As recommended: (b), on whichever phone shows the result |

---

## 0. What this phase inherits

- **Each Photo's Darts are already in Board mm.** `PhotoReader.read` fits the Board from the first
  pass (`Homography`, RANSAC) and maps each kept Entry point through that homography to score it
  (`Board.score`). Only the Entry point is mapped, since the homography holds on the Board's plane
  alone (ADR-0008). `Located` keeps the homography and the Darts in Photo pixels with their
  confidence. The merge needs nothing from the models it does not already get.
- **`ml/` already has a first merge and the ask's triggers**, which phase M1's B2 reads:
  `evaluate.merged_scores`, ADR-0008's sequential match at `prefill.SAME_DART_MM` (2.0 mm), and
  `evaluate.triggers` (fewer Darts than thrown, low confidence, an Entry point within
  `board.WIRE_MARGIN_MM`, 2.0 mm, of a wire by `board.wire_distance_mm`). A's `merge.py` replaces
  both (§1), so there is one merge and one set of triggers, not two.
- **Two second passes, routed by angle** (`Route.faceOn`, cut-off 0.95, `phase-W.md` §5). A face-on
  Photo is read by the keypoint pass, kept at 0.25; an angled one by the whole-dart pass, kept at
  0.3. A merge of a handheld front Photo with an angled one therefore mixes the two passes (D3).
- **The models are young.** On the owner's Board, R3 of phase W read 10 of 45 Mounted camera Visits
  exactly right and 85 of 135 Darts right, and 40 Darts were never found. Missed Darts dominate, and
  a second view finds a Dart the first missed, which is why the merge is worth a gate. **Run 9**
  (`2026-12-10-whole-dart-9-faceon`, whole-dart training with face-on Darts added) is training as
  this is written. The gate is read with whichever pipeline the app ships on the day (§1), and the
  development reading is repeated if the model changes before the constants are committed.
- **The fence.** `$DARTS_DATA/labels/training-batches.toml` lists the `phone-captures` days that
  train (2026-11-23, 2026-12-09). The marked Visits of every other day are the read-once test set
  (ADR-0008, 2026-12-09): 36 handheld Visits of 2026-11-20 and 2026-11-22. A newly pulled day lands
  in that test set by default. **This phase reads none of those days and pulls nothing into
  `phone-captures/`** (§1).
- **Several Photos a Visit already flow** (PR 122, phase H's D): `TAKE` asks every connected camera,
  the main camera's Photo is read and shown first, and the others follow into the same Visit
  (`VisitCameras`, `CameraPhoto`). The choice and fallback are pure functions (`chooseCamera`,
  `mainFirst`, `hubTake`), and phase H's C stores each Photo's reading with its homography
  (`StoredReading`). Phase 2 merges what D collects; it does not collect anew.
- **`dartscribe` has three fixed cameras per throw** (`device-0` to `-2`, about 55° off the Board's
  axis), with each Dart's position in Board units. But 589 of its 650 groups are in the whole-dart
  training manifest, and its positions are its own system's reading, with half within 4 px of the
  Dart (`$DARTS_DATA/dartscribe/SCHEMA.md`). It can exercise the merge's code paths. It cannot
  choose or gate anything.
- **The asymmetry that shapes the phase:** the merge is a pure function, provable by tests and
  parity to the last digit, but whether it helps is a property of the owner's Board, the models and
  where the Photos are taken from, and only new Visits can say. So the gate is data, and data is
  calendar time.

## What is in, and what is deliberately not

**In:** the merge rule in Board mm, in `ml/` and `scoring/`, held to each other; the debug build
keeping a Visit's every Photo with the owner's truth; `merge-captures/` fenced from training and
from the test set; the gate; the merged reading on the Visit screen with D's segments (D8, D9);
corrections on any Photo; the handheld ask for another Angle with its reasons and its demotion
(D5, D10); adding a handheld Photo to a Mounted camera Visit (D11); the link and database changes
(D13); the listing, README and site lines that say merging *comes later*.

**Not in, and each with a reason rather than a phase:**

- **A model that reads several Photos jointly** (a multi-view network). It is a new model with its
  own data and gates. The merge here works with any per-Photo model, the shipped one included.
- **Placing a Dart in 3D from two views.** It would need each phone's lens calibration and
  relative pose. The Entry point lies on the Board's plane, where each Photo's homography already
  maps it exactly, so the plane is all the score needs.
- **Using the Rear point or the box to decide whether a Dart is hidden in a view.** No rule in the
  app reads them (`phase-W.md` §2), and occlusion from one Rear point is a guess. D4's *Check*
  covers the case without one.
- **Asking a Mounted camera for another Photo.** It cannot move, so a second Photo from the same
  place shows the same hidden Dart again (D11).
- **The camera picking the best reading on its own.** Phase H's D7 refused it: a camera that takes a
  wall hole for a Dart wins.
- **Reusing a homography across Visits.** `phase-G.md`, *The tempting one*, for the same reason.
- **Reading the fenced test days.** The 36 are one Photo each, so they cannot measure a merge, and
  every read spends them.

**The tempting one: dropping a Dart that only one Photo found** (D4 (b)). With two or three
Photos it looks like free false-find removal: two cameras saw nothing there, so the third is
wrong. But a Dart hidden behind another in two views and visible in the third looks exactly the
same, and that Dart is the reason a second Angle exists. Dropping it would undo the phase's
purpose on the Visits it is for, and silently, since a dropped Dart leaves nothing on screen to
correct. A lone find stays, marked *Check*, and the player's tap decides.

---

## Checkpoints

| | Checkpoint | Merges | Depends on |
| --- | --- | --- | --- |
| **0** | **This plan**: `PLAN.md`'s paragraph and `DOD.md`'s boxes | `docs:` | — |
| **A** | **The gate**: the merge rule in `ml/` (`merge.py`, `evaluate-merged`) and `merge-captures/` fenced; the debug build keeping every Photo of a Visit and a debug *Add an Angle*; the development Visits and the constants (R1); the gate Visits, read once (R2) | `chore(ml):`, `chore:` (debug build only); a `docs:` with the verdict | 0, D1 to D7 and D12 answered, PR 122 merged |
| **B** | **Mounted cameras merged**: `scoring/Merge.kt` held to `merge.py`; the merged reading counts when two or more Photos found a Board; D8's segments, D9's escape hatch, D10's reasons on *Check*; the link and the schema (D13) | `feat:` | A's verdict 1: G1 on the Redmi-plus-handheld path (if only the handheld path passes, B's handheld base alone) |
| **C** | **The handheld ask**: *Add another Angle* when D5's triggers hold, up to D7's three; the demotion (D10); *Add a Photo with this phone* on a Mounted camera Visit (D11); the listing and site lines | `feat:` | B; A's verdict 2 for the handheld ask (G1 on the handheld three-Angle path and G2, or its text button on G1 alone); A's verdict 1 for D11's button |
| **D** | **Readings on real Visits** with the release-shaped build (R3 to R6) | no commit: readings | C |

**Why A comes first and is debug-only.** It is the only question that can veto the phase: if
merging does not beat the first Photo on the owner's Board, nothing after it is worth building in
this shape. Every `feat:` reaches the testers within a release, so A's app half (keeping every
Photo, the debug *Add an Angle*) lives in `app/src/debug/`, with a no-op in `src/release/`, as
phase W's A did. A failed gate then costs no release.

**Why A waits for PR 122.** The mounted half of the collection needs D's several Photos per Visit.
The handheld half could start without it, but splitting A's apparatus over two bases would build
`KeepMarked`'s multi-Photo record twice.

**Why B before C.** B is the merge over Photos the app already collects. C adds a second camera
round trip, the ask, its copy and its TalkBack path. Those are two costs (`PLAN.md` rule 2), and B
is useful alone to anyone with two Mounted cameras.

---

## 1. The gate: does merging several Photos in Board mm score the owner's Visits better than the first Photo alone, and does asking find the Photos that need it?

### The question, in the form that can be measured

On the gate Visits (below), each with its owner-recorded Scores, `evaluate-merged --gate` computes
three readings from the stored Photos with the app's pipeline in Python (`locate.passes`, the route,
the keep rule):

- **first**: the first Photo alone (the handheld front Angle, or the main camera);
- **merged**: every Photo of the Visit merged with A's committed constants;
- **asked** (handheld Visits): the Photos the app would have asked for, taken in their order (front,
  left, right). After the first, D5's triggers decide whether to merge the second; after the merge,
  again whether to merge the third.

Exactly right is `phase-M1.md` §7's: the multiset of Scores equals the owner's. Darts right is
matched per Score.

1. **The merge (G1)**, on each path separately (handheld three Angles; the Redmi's Photo plus one
   handheld Angle): is *merged* exactly right on **at least 10 percentage points more** Visits than
   *first*, with **no fewer** Darts right?
2. **The ask (G2)**, handheld, a cost and a recall-precision pair: is *asked* exactly right within
   **5 percentage points** of *merged*, at **no more than 2.0 Photos a Visit** on average? Are **at
   least 70%** of the Visits *first* gets wrong asked at least once (recall)? And is a Visit *first*
   gets right asked **less often** than one it gets wrong (precision above the error rate, so the ask
   is not blind; met trivially if *first* gets none right)? No total share of Visits asked is a
   condition: with *first* wrong on most Visits, the 70% alone asks on most of them, and the 2.0
   Photos bound the cost.

**Why these numbers.** 10 points on 30 Visits is 3 Visits, the least a paired comparison of this
size should claim; less than that, and the merge costs code and a second Photo for a change the
sample cannot show. G2's 2.0 Photos is the phase's own promise (*as few Photos as it needs*) put as
a number: asking every time would be 3.0. Precision is put against the error rate, not as a fixed
share, because asking on every Visit would already score a precision equal to that rate, 78–89% in
phase W; the ask has to beat it. 70% follows `phase-M1.md` §7's reading that *a wrong
Visit nothing flags is the costly kind*. 30 Visits a path has a wide interval (21 of 30 is about
52–85%), so the verdicts are floors on what was measured, not claims about the true rate.

### The apparatus

**App, debug build only (`chore:`):**

- `KeepMarked` keeps a Visit's every Photo under one Visit id, each with its camera number, or
  `handheld` with its Angle's order. The owner's corrected Scores, made on the Photo that counts,
  are the truth for the whole Visit. The record is the existing marked-Visit JSON with a `photos`
  list added, and a Visit of two or more Photos is kept in its own folder on the phone,
  `files/marked-merge/`, never `files/marked/`.
- A debug-only **Add an Angle** button on the Visit screen (`app/src/debug/ui/visit/`) takes another
  handheld Photo into the same Visit through `TakePicture`. The release build has none (its seam is a
  no-op), so no string reaches the translation gate before C.
- The Visit screen still scores from the first Photo, as today: the owner corrects that reading to
  the Board in front of them, so the truth comes from the Board, not from a merge A has not built.

**`ml/` (`chore(ml):`):**

- **The fence is in the tooling, not in a flag to remember.** A new command, `pull-merge`, is the
  only one that copies multi-Photo Visits: it reads `files/marked-merge/` alone and writes
  **`$DARTS_DATA/merge-captures/<day>/`** alone. Plain `pull-marked` never reads that folder, and
  refuses the whole pull, writing nothing, if any record it meets carries a `photos` list. So a
  plain pull, the command `CLAUDE.md` gives, cannot put a merge Visit into `phone-captures/`; the
  test set's fence (`training_batches.py`) and `evaluate-marked` are untouched, and no single-Photo
  reading ever counts a gate Visit.
- `$DARTS_DATA/labels/merge-batches.toml` lists `development = [...]` and `gate = [...]` days. It is
  written **before each day is taken**: a day's role is fixed by date, not chosen after its figures
  are seen. A day on neither list is refused by every command.
- Training refuses any `merge-captures/` Photo, as it refuses an unlisted `phone-captures` day. A
  later decision may move development days into training; gate days never are.
- `merge.py`: D2's grouping, D1's radius, D3's position, D4's lone Darts, the cap of three, and
  D5's triggers, reading the wire distance from the existing `board.wire_distance_mm`. It
  **replaces** `evaluate.merged_scores` and `evaluate.triggers` (§0), and `evaluate` calls it, so
  phase M1's B2 reads the same rule as the gate. D1's radius and D5's *m* replace
  `prefill.SAME_DART_MM` and `board.WIRE_MARGIN_MM` for the merge only: `prefill` keeps its own
  constant. The merge's constants live in one place, like `route.FACE_ON_CUTOFF`.
- `evaluate-merged --development` sweeps D1's radii, D3's two weightings and D5's *m*, and prints
  R1's table. `evaluate-merged --gate --day <date>` (the option repeated for several days) prints R2
  with the committed constants. **Each gate day is read once per pipeline and constants**: the
  read-once record is keyed on the pipeline, the constants and the day, and `--gate` refuses a day
  already read with the same pipeline and constants, so R3 and R5 can read their own later days
  while nothing changes. It writes each result beside a hash of the three, and carries
  `marked_reading.NOTE`'s read-once warning.

**The Visits, collected without touching the fenced days:**

| Set | Visits | What | When |
| --- | --- | --- | --- |
| Development | at least 30: 15 handheld with three Angles, 15 the Redmi's Photo plus one handheld Angle | chooses D1, D3, D5's *m* | first; the constants are committed before the first gate day |
| Gate | at least 60: 30 handheld three-Angle, 30 Redmi plus handheld | G1, G2, read once | after the commit, on later days |

Handheld Angles follow `phase-M1.md` §3's order: **front** 1–2 m away at chest height, then **left**
and **right** 30–60° to each side. Each Visit is thrown as in play, and the owner writes the Scores
at the Board, marking `hidden` and `wire` as M1's protocol says, before correcting the reading in the
app. A Visit whose app correction disagrees with the sheet is fixed from the sheet. At about two
minutes a Visit, the 90 Visits are three evenings at the Board.

### The verdicts, decided now rather than argued about later

Each path gates its own checkpoint; a pass on one never ships the other's half.

1. **The Redmi-plus-handheld path's G1** gates **B** (Mounted cameras merged) and, in C, D11's
   **Add a Photo with this phone**. If it fails, Mounted camera Visits keep D's per-camera choice,
   said so in the copy, and D11's button does not ship.
2. **The handheld three-Angle path's G1 and G2** gate **C's ask**. Both hold → the ask, as §4. G1
   holds and G2 fails → C ships without an automatic ask: the handheld path gets **Add another
   Angle** as a text button the player chooses, the triggers go back to new development Visits, and
   a later gate on new days decides whether the ask arrives. G1 fails → handheld Visits stay one
   Photo, and C ships no handheld half. If only this path passes, B still builds the part C stands
   on (`scoring/Merge.kt`, the segments and the schema) but merges no Mounted camera Visit: those
   keep D's per-camera choice, as verdict 1 says.
3. **G1 fails on both paths** → no merge ships. D's per-camera switch stays as it is. The figures go
   to the owner split by cause: a Dart missing in every Photo (the model's work, `phase-W.md`'s
   *Known gaps*), Photos that disagree past D1, or Darts mis-grouped. The phase pauses until a
   model or a rule changes, and then it is read on new gate days.

Loosening the 10 points, or choosing a new radius after reading the gate, is not a verdict.

### The verdict, taken *(date)*

*(Which one, R2's figures per path, and anything neither verdict anticipated.)*

## 2. The merge rule (`ml/merge.py`, `scoring/Merge.kt`)

**Input:** each Photo of the Visit with a Board found, as `Located` gives it: its homography and its
kept Darts, each with an Entry point and a confidence. A Photo with no Board contributes nothing and
still shows in the segments, as D shows it. One Photo with a Board gives **exactly that Photo's
reading**, unchanged, so a single-Photo Visit reads as it does today (a test holds it).

**Steps:**

1. Each Entry point is mapped to Board mm through its own Photo's homography.
2. **Grouping (D2):** of all the ways to group the points, where no group holds two points of one
   Photo and no two members of a group lie further apart than the radius (D1), take the one with the
   fewest groups. Among those, take the smallest sum of distances to each group's centre. With at
   most three Photos and three points each, that is a few thousand candidates at worst, which an
   exhaustive search covers in well under a millisecond. Ties break on the Photos' order in the
   Visit, so the result is deterministic and the same in both languages.
3. **Position (D3):** each group's point is the plain mean of its members (or the weighted mean, if
   R1 chooses it). Its Score is `Board.score` of that point.
4. **Keep:** at most three Darts, ranked by how many Photos found them, then by their mean
   confidence. A group beyond 1.8 Board radii is already gone, since each Photo's keep rule dropped
   it.
5. **Unsure, with one reason each** (in this order of precedence, so a Dart shows one):
   1. **the Photos disagree**: the members' own Scores are in different beds;
   2. **on a wire**: the merged point lies within *m* (D5) of a wire's centre line
      (`Board.wireDistance`, the port of `board.wire_distance_mm`, the radial wires included), or its
      members lie on both sides of one;
   3. **seen in one Photo only**: one member, while another Photo found a Board (D4);
   4. **unsure**: the mean confidence is below 0.5, as `Decoding.CONFIDENT` today.

   A Dart filled in as a Miss by the player keeps today's flag, with the reason *not found* (§5).
6. **The ask** (handheld, §4): D5's triggers over the merged reading, the cap of three Photos (D7),
   and the demotion (D10).

**The Kotlin is held to Python** the way `Route` is held to `route.py`: fixtures written by
`darts-ml` (several Photos' homographies and Darts, and Python's merged result), read by `MergeTest`
on the JVM, with every merged point within 1e-9 mm and every flag equal. The merge is pure
arithmetic on what `PhotoReader` already returns, so phase W's `phone-parity` does not change: its
per-Photo parity carries the merge's inputs.

## 3. Mounted cameras, merged (B)

- When two or more of a Visit's Photos found a Board, the merged reading **counts**. The main camera
  is still read first and shown at once, as D shows it, and the merge updates the result as each
  further Photo arrives. A Dart the update adds or moves is announced as §5 says. With one Photo
  having a Board, that Photo counts, as today.
- **Corrections apply to the Visit, on any Photo.** A drag on Photo *k* maps back to Board mm
  through Photo *k*'s homography; a keypad change sets the bed's centre in Board mm (`Board.bedCentre`)
  and is drawn on every Photo through its own homography. *Back to the app's reading* restores the
  merged reading's point and Score. A Dart dragged on one Photo is drawn where that lands on the
  others, which is the check that a correction made on a steep Angle is right.
- **Score with this camera only** (D9) replaces the merged reading with that camera's own for this
  Visit; a correction made before the switch is not carried over, as switching does today.
- **With a Hub (D13):** both phones run `Merge` over the per-Photo readings `VISIT` carries, so
  the Remote draws the merged reading the Hub stores. `VISIT_EDIT` names the merged reading, or a
  camera, as the one that counts. If the Remote link's version 2 has reached a track before B, that
  is version 3 on the Remote link by phase H's version rule; the camera link stays at 1, byte for
  byte. The database gains `visit.merged` (D13) and each corrected Dart's Board-mm point, as fields
  added to `StoredDart` with defaults, which phase H's rule for its JSON allows without a version.

**Acceptance (B)**, on emulators with three camera AVDs, as phase H's D: a Visit of three Photos
shows the merged reading; one camera stopped mid-capture leaves a merge of two; a camera whose
Photo has no Board drops out of the merge and keeps its segment; *Score with this camera only* and
back; a drag on Camera 2's Photo is drawn on Camera 1's at the same Board mm (read in the debug
timing line's log); the Hub's stored Visit and the Remote's shown one agree after a correction; and
`MIGRATION_1_2`'s five points, if version 1 shipped.

## 4. The handheld ask for another Angle (C)

**Where and when.** The result of the first Photo shows and counts at once, as today. If D5's
triggers hold, the bottom controls change: a line above the buttons, part of the result's spoken
summary and no live region of its own, and the filled button becomes **Add another Angle**, with
*Next Visit* beside it as a tonal button. Declining is tapping *Next Visit*; there is nothing to
dismiss. The word is *Add*, because the existing *Take another Photo* (no Board found) replaces the
Photo.

**When it asks again.** After the second Photo, it asks for a third only if that Photo settled
something and a trigger still holds; otherwise the remaining Darts show *Check* only. A Dart the
player confirmed, corrected or removed never raises an ask, and a later Photo never moves it. After
D7's third Photo, nothing is asked.

**The demotion (D10).** After three asks in a row answered with *Next Visit*, *Next Visit* is filled
again and *Add another Angle* becomes a text button, until the player uses it once. The count is a
preference (`data/AppPreferences.kt`, *Adding a preference*); its reset on use is in `AskRuleTest`.

**After the second Photo.** *Reading the Photo…*, then the merged result with the new Photo shown
and the segments *Photo 1*, *Photo 2*. Focus goes to the Score heading (the existing rule), and the
polite summary says the change: **Visit Score now 100, was 81.** or *Visit Score 81.*, then the
Darts, then **From 2 Photos.** and what moved, such as **Dart 2 is now treble 20.**,
**Dart 3 found: single 5.** or **Nothing changed.** A new Photo with no Board is not added: a banner,
with focus on it, says **No Board found in this Photo. The Visit is scored from the first.**
(plural: *from the others*).

**On a Mounted camera Visit (D11)**, the main buttons never change. While a Dart is unsure for
reason 1, 2, 3 or *not found*, and the Visit holds fewer than three Photos (D7), a text button after
the segments, **Add a Photo with this phone**, takes a handheld Photo into the Visit, where it is
merged with the cameras' Photos as *Your Photo*. With three Mounted cameras the button never shows:
a fourth Photo would pass D7's cap and phase H's `VISIT` bound, which refuses it.
On a Remote it goes to the Hub as `READ` with the Visit's id. On a Player's phone it costs nothing
more.

The ask's lines, in English (C translates them with the translator brief):

- **2 Darts found. Another Angle may show the third.** (*1 Dart found. Another Angle may show the
  others.* · *No Darts found. Another Angle may show them.*, by plural)
- **Dart 2 is unsure. Another Angle may settle it.**
- **Dart 2 is on a wire. Another Angle may settle it.**
- **The Photos disagree on Dart 2. Another Angle may settle it.**
- several reasons: **2 Darts need a check. Another Angle may settle them.**
- the supporting line, for this phone's first three asks only: **Take it from the other side of the
  Board.**

**Acceptance (C)**, on emulators (`pixel-api36`, `urgent-api26`) with the Photo Picker standing in
for the camera: each trigger raises its line; no trigger, no ask; the third Photo asks nothing; three
declines demote and one use restores; TalkBack reads the line once, inside the summary; focus lands
on the Score heading after each Photo; a Photo with no Board is refused with the banner and focus on
it; *Add a Photo with this phone* on a Mounted camera Visit through a Hub, the Photo arriving in the
Hub's stored Visit; and no such button on a Visit that already holds three Photos.

## 5. How a merged reading is shown and corrected: the design review

Fable's recommendation, 2026-12-10, taken into this plan as written except where D8 to D11 leave a
choice. The English copy is final for B and C.

### The segments (D8, A1)

- **The merged reading is the Visit**: one Score, one set of chips, one set of corrections. Every
  Photo draws the same merged Darts.
- The segments choose which Photo is shown, nothing else: *Camera 1*, *Camera 2*, *Your Photo* for a
  handheld one added to a Mounted camera Visit, and *Photo 1* to *Photo 3* for a handheld-only Visit.
  The row appears only with two or more Photos. The selected segment has Material 3's own check, and
  its state description is *shown*. *Camera 2 · no Photo* stays as D has it.
- Choosing a segment is announced politely, without moving focus: *Showing Camera 2. 2 of 3 Darts
  seen here.*
- *The cameras disagree. Check the Photos.* gives way to the per-Dart reason below, which says which
  Dart.
- **Score with this camera only** (D9), a text button after the segments while a camera's Photo is
  shown. Taken, the segment's state description becomes *shown, only this camera counts*, the line
  **Scored with Camera 2 only.** sits under the Score, the button becomes **Score with all
  cameras**, and the change is announced politely: *Scored with Camera 2 only, 60 points.*

### A Dart this Photo does not show

Every merged Dart is drawn on every Photo. One placed from another Photo, not found in this one,
gets a third ring shape: **four separate quarter arcs with wide gaps**, beside the solid ring (found
here) and the dashed one (unsure), with the same white and black keylines and the same badge. It can
be dragged like any other, and the drop is a correction. Markers are not focusable, so TalkBack hears
it in the Photo's summary and in the switch announcement: *Dart 3 is not seen in this Photo.*

### The reasons for *Check*

One reason per unsure Dart, in §2's precedence, where *Check Dart 2* sits under the total today:

| Reason | Under the total | Spoken in the summary |
| --- | --- | --- |
| The Photos disagree | **Check Dart 2: T20 or S20, the Photos disagree** (Mounted cameras: *the cameras disagree*) | *Dart 2 is unsure: the Photos disagree, treble 20 or single 20.* |
| On a wire | **Check Dart 2: on a wire, T20 or S20** | *Dart 2 is unsure: on a wire between treble 20 and single 20.* |
| Seen in one Photo only | **Check Dart 2: seen in one Photo only** | *Dart 2 is unsure: seen in one Photo only.* |
| Unsure | **Check Dart 2** (unchanged) | *Dart 2 is unsure.* (unchanged) |
| A filled Miss | **Check Dart 3: not found** | *Dart 3 was not found.* |

The chip stays outlined with *Check*, its description gaining the reason (*…, check, on a wire*).
Shape and text carry it, never a new colour. For the first two reasons the keypad sheet preselects
the merged bed and offers the other bed as one key above the groups, **Or S20**.

---

## Tests

`PLAN.md` rule 3: each pure function that computes or bounds what the Score becomes, with the
direction it fails in.

- **`MergeTest` (JVM) and `test_merge.py`, on the same fixtures**: Python's merged points within
  1e-9 mm and the same flags.
  - **One Photo merges to itself**, Darts, points and flags unchanged. Fails toward phase 2 changing
    every single-Photo Visit the testers already score.
  - **Order does not matter** (D2): every permutation of the Photos gives the same Darts. Fails
    toward the main camera's choice changing the Score.
  - **Two Entry points of one Photo are never one Dart**, and a pair further apart than the radius
    stays two. Fails toward a Visit of three Darts scored as two.
  - **A lone find among Photos with a Board is unsure**, and ranks below Darts several Photos found
    under the cap of three (D4). Fails toward a wall hole outranking a real Dart.
  - **Members in different beds are unsure with that reason**, whatever their mean. Fails toward a
    disagreement averaged into silence.
  - **A Photo with no Board contributes nothing.**
- **`Board.wireDistance` (`WireDistanceTest`, `test_board.py`)**: zero on each wire's centre line
  and at most 0.75 mm anywhere on the wire, the radial wires included; a bed's centre far from all
  of them; the same value in both languages as `board.wire_distance_mm`.
  Fails toward a Dart on a wire not being flagged, or every Dart flagged.
- **`AskRuleTest`**: each trigger fires alone, and nothing fires on three confident Darts away from
  the wires; nothing is asked after the third Photo, and *Add a Photo with this phone* is not offered
  on a Visit of three Photos (D11); a confirmed, corrected or removed Dart raises nothing; three
  declines demote, one use restores. Fails toward nagging, or toward asking nothing.
- **`test_merge_fence.py`**: training refuses a `merge-captures/` Photo; `evaluate-merged
  --development` refuses a gate day and `--gate` a development day; a day on neither list is
  refused; `--gate` refuses a gate day already read with the same pipeline and constants, and reads
  a new gate day with them; plain `pull-marked` refuses a pull holding any record with a `photos`
  list and writes nothing, and `pull-merge` writes nowhere but `merge-captures/`. Fails toward the gate
  being chosen on.
- **The link**: `VISIT_EDIT` naming the merged reading, round-tripped; a version-2 peer meeting it
  is told to update, by phase H's `linkVersion` (if version 3 is needed). Fails toward a Remote
  correcting a reading the Hub does not store.
- **`MIGRATION_1_2`**, if version 1 has shipped: `DOD.md`'s five points, rows read back, the launch
  gate passed. Fails toward a tester's history lost on update.

## Documents this phase amends

- **ADR-0008**, an amendment after A's verdict: the merge bullet's chosen radius, D2's
  order-independent grouping in place of sequential matching, D3's position, D4's lone Darts, D5's
  triggers with the wire margin read, and the gate's figures.
- **ADR-0010**, in B: `VISIT_EDIT` naming the merged reading, `READ` carrying a Visit id (D11),
  `visit.merged` (D13), and the Remote link's version if it moves.
- **`PLAN.md`**: phase 2's paragraph points here, in the PR that adds this file.
- **`DOD.md`**: phase 2's boxes, in the same PR.
- **`CONTEXT.md`**, in the PR that adds this file: *unsure* widens to §2's four reasons, low
  confidence being one, and *the app's reading* becomes the merged reading when a Visit has several
  Photos. No new word, D9 taken or dropped: *Angle*, *Photo* and *Mounted camera* carry the rest.
  The segment label *Your Photo* is UI copy for a handheld Photo, not a new concept.
- **`docs/store-listing.md`**, both languages, in C: the *WHAT IT CANNOT DO* line *It reads each
  photo on its own… combining their photos comes later.* is replaced by what it does now, and the
  release notes say it. **`README.md`** and **`docs/index.md`**: their *comes later* sentences
  likewise. **`docs/translator-brief.md`**: *Angle* in Polish, if C's copy is the first to show it.
- **`phase-H.md`**: a dated note in B that D's per-camera totals and its *score with this camera
  first* line gave way to D8, as the owner agreed on 2026-12-10.
- The privacy policy and `docs/play-app-content.md`: nothing. A handheld Photo added to a Mounted
  camera Visit travels the Remote link `READ` already uses, between the player's own phones, and no
  permission changes.

## Known gaps, deliberately

- **A Dart hidden in every Photo is still missed.** The merge takes a Dart from where some Photo
  saw it; it cannot invent one. The count trigger asks for another Angle, but three Angles of a
  tight group can all miss the Dart at its back.
- **An Entry point is placed with a bias along the Dart's direction** in an angled view. Merging
  opposite Angles averages it out; two Angles from the same side do not. M1's front, left and right
  order is the protection on the handheld path. Mounted cameras on one side of the Board are not
  protected, and it is not measured here.
- **The two passes' confidences are not on one scale** (D3). A plain mean sidesteps that for the
  position, but D5's *unsure* trigger still reads each pass's own 0.5.
- **Close pairs inside the radius can be mis-grouped.** Three Darts in one bed closer than D1 may
  swap members. Within one bed the Score is the same; across a wire it is not, and the disagreement
  flag is what catches it.
- **The owner's truth is entered with the app's reading on screen.** The sheet written at the Board
  first (§1) is the guard. Phase W's R3 had the same exposure without one.
- **The gate does not cover two or three Mounted cameras** unless more phones exist (D12). That half
  is R5, and it rests on emulator acceptance until then.
- **Each extra Photo costs a read**, about 1.2 s on the owner's phone warm (`phase-W.md` R2). Three
  cameras merged is about 3.6 s to the last update. The first result still shows at the first
  Photo's time.
- **Sample sizes are small** (§1). The verdicts are floors on what was measured.

## Readings

`PLAN.md` rule 3: filled in as the phase runs, with the command that read it. The owner's phones
per D12, charging, battery saver off, the Redmi's `persist.sys.miui_optimization` read `false`
before an install. `merge-batches.toml` names each day's role before the day is taken. No
`phone-captures` day is opened.

| # | Reading | Command | Result |
| --- | --- | --- | --- |
| R1 | The development Visits: D1's radius, D3's weighting, D5's *m* against the wire trigger's 40% budget, the ask's recall and precision beside it, each table row per value | `uv run --directory ml darts-ml evaluate-merged --development` | |
| R2 | **The gate**, once: *first*, *merged* and *asked* per path, Visits exactly right and Darts right, Photos a Visit, the share of *first*'s wrong Visits asked, and the share of its right Visits asked | `uv run --directory ml darts-ml evaluate-merged --gate --day <date>`, for each of A's gate days | |
| R3 | Real Visits with the release-shaped build of C: the owner's marked Visits, merged reading against the truth; how often the ask came and how often it was taken | the debug build of the released commit, `darts-ml pull-merge` into a day listed `gate` before it is taken, then `evaluate-merged --gate --day` for that day | |
| R4 | Time from the tap to the merged result with the Redmi plus one handheld Angle, and from the second Photo's arrival to its merged result | the debug timing line, `adb logcat -s PhotoReader` | |
| R5 | Two and three Mounted cameras merged on real phones, only with phones enough (D12): G1 on at least 20 Visits | as R2, on its own days listed `gate` | |
| R6 | TalkBack on the owner's phone: a merged Visit's segments, a Dart not seen in this Photo, each reason for *Check*, the ask, a refused Photo | by hand, each announcement written down | |
