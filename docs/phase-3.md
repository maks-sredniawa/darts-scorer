# Phase 3 — Someone who has never seen the app scores a Visit with it, and knows to check each Dart

Sequence lives in [`PLAN.md`](PLAN.md); the live worklist lives in [`DOD.md`](DOD.md). This phase
reopens no ADR; it amends ADR-0008 only to record the Sample Photo (C). It leans on ADR-0008 (the model, and its limit to steel-tip Boards), on `phase-1.md`
§3 (the result, *Check* and the keypad), `phase-G.md` D5 (the handheld `CAMERA` ask) and §5, and
`phase-H.md` §5 (Settings' *More phones* section). [`CONTEXT.md`](../CONTEXT.md) is owed one term,
**Sample Photo**, since D5 (b) is taken. The rest of the copy uses Board, Dart, Visit, Photo,
*Check* and Score as they stand.

**What closing this phase means.** Today a fresh install opens on *Score a Visit*, one sentence
(*After a Visit, take a Photo of the Board with its Darts still in it.*) and two buttons. Nothing says
how to take a Photo the model reads well, nothing says that a Dart not marked *Check* can be wrong
too, and nothing says how to correct one; the listing says all three, the app says none. After this
phase (D1 (a)), the Visit screen itself teaches the first Visits, inline, with no
onboarding screen: the Photo advice on the empty state, a line under the first results saying to
check each Dart and how to change one, the advice again where a Photo failed, and the steel-tip
limit where it bites. The difference a device can be asked about: **on a fresh install, in English
and Polish on `pixel-api36` and in English on `urgent-api26`, at font scale 1.0 and 2.0 and with
TalkBack on, every state a first Visit can reach (§2's table) says on screen what to do next, the
Photo advice sits above the fold at 1.0, and the position it recommends is the one R1 read best.**

**Who it is for now.** The door moved to 0.5.0 on 2026-12-09, so this phase reaches testers
mid-test rather than from their first install. It is for the production-access reviewer, the first
production users, and whoever the owner hands his phone to at the Board; D10 ships it
before the production-access application for that reason.

**The word.** The plan calls it the *Photo advice*, never *tips*: `CONTEXT.md` keeps *tip* for the
payment alone, and the app already has `tip/` and its tip ask on the same empty state.

---

## Decisions for the owner

**Answered 2026-12-10: every recommendation taken**, D13 and D14 included; the last column
records each. The rows marked **visual** are layout
choices, and Fable's design review (2026-12-10, *Design review* below), briefed with this file, the
Visit screen's code and `phase-1.md` §3, agreed with each of D2 to D6 and changed how they are laid
out; their recommendations here already carry its changes, as `phase-H.md` §5 did. D13 and D14 are
the two points it left to the owner.

| # | Decision | Options | Recommendation | Owner |
| --- | --- | --- | --- | --- |
| **D1** | **An onboarding screen, or inline hints** | (a) **inline only**: the empty Visit state carries the Photo advice, the first results carry the check line, the failure states carry the advice again; (b) a one-time pager of three or four pages before the Visit tab; (c) both | **(a).** A pager is read before there is a Board in front of the player, so its advice is forgotten by the time it matters, and it is skipped by exactly the people it is for. Inline, each line sits where it applies: the Photo advice beside *Take a Photo*, *check each Dart* beside the Score. It also follows `PLAN.md` rule 4's spirit (nothing before the moment that needs it), costs no new destination for TalkBack, and adds no screen to translate whole | As recommended: (a), inline only |
| **D2** | **visual — When the Photo advice shows in full** | (a) always; (b) **in full until 3 Visits are scored, then folded into a *How to take the Photo* button** that opens it in a sheet; (c) only behind the button, from the first launch | **(b)**, keyed on the existing `visits_scored` count, so a restored or updated install that has scored Visits does not see it again and no new key is stored (D12). The decision is latched per screen: taken when the empty state is composed and held while it is shown, so the list never folds under the player's eyes. Folded rather than gone: the button takes the third slot of the action stack under *Take a Photo* and *Choose a Photo* (the Sample's slot at 0 Visits, empty at 1 and 2, *How to take the Photo* from 3) and stays there and on *No Board found* for good, so the advice is never lost. 3 is below the tip ask's 10 (`TIP_ASK_AFTER_VISITS`), so the advice and the tip ask never share the empty state | As recommended: (b), in full until 3 Visits, then folded |
| **D3** | **visual — How the Photo advice is laid out** | (a) **a short bulleted list of two or three imperative lines** under *Score a Visit*, text only; (b) a card with a drawn figure of the Board and the phone showing distance and Angle; (c) one sentence, as today | **(a)**, bullets rather than numbers (numbers already mean Darts on this screen, and the lines are conditions, not steps), each line an imperative (the app's precedent, and easier Polish). One name, **How to take the Photo**, for the inline heading, the folded button and the sheet's title, so after 3 Visits the heading simply becomes the button. The inline list leaves out *Leave the Darts in* (the body already says it, and it saves about 48 dp on a small phone; D13); the sheet keeps it. The sheet is a modal bottom sheet like the keypad, with the advice, §2's two paragraphs and a *Close* button, since its drag handle has no semantics. No figure in B: it is a new drawn asset in two themes and its content waits for R1; D reopens it as a figure drawn in code like `art/mark.py`, decorative to TalkBack, only if R1's verdict names a distance and an Angle | As recommended: (a), a short bulleted list |
| **D4** | **visual — The *check each Dart* line** | (a) **under the Score for the first 5 scored Visits**; (b) under every result, for good; (c) until the player's first correction | **(a)**, as `bodyMedium` in `onSurface` (not `onSurfaceVariant`: it is an instruction, not an aside) directly under the Score and the *Check Dart n* lines, above the chips; not a banner (it reports no fault) and not a live region (the spoken summary already says the Score; this line is in focus order right after it). Not on *No Darts found*, which has its own banner and three Misses marked *Check*. The count is the one before the Visit, held while the result is shown (§2, *Build traps*), so the line shows on the first five scored results, a *No Darts found* among them showing none. 5 because a stranger has met at least one wrong Dart by then at today's accuracy (R3 of `phase-W.md`: 10 of 45 Visits exactly right). (c) needs a new stored count; (b) is what R1's verdict 3 switches to | As recommended: (a), the first 5 scored Visits |
| **D5** | **visual — A Sample Photo** to try the app with, no Board needed | (a) none; (b) **a *Try a Sample Photo* text button, third in the empty state's action stack, while no Visit is scored**: one of the owner's Board Photos bundled in the app, read through the real pipeline, *Sample Photo* inside the Score heading, never counted toward the tip, never kept, never sent to a Hub | **(b).** A stranger handed the phone away from a Board, and the production-access reviewer, otherwise see nothing but an empty state. It also gives `edge-to-edge.py` and `screenshots.py` the scored-Visit scene `phase-1.md` §4 says the driver cannot seed, so the store's missing result shot (`DOD.md`, *Capture the screenshots*) can be taken. On a Sample result the main button reads *Take a Photo* rather than *Next Visit*, since no Visit was scored. Cost: about 0.5 MB, two strings, a CONTEXT term, and an instrumented test that fails when a model swap changes the Sample's reading (*Tests*). The Photo is one the shipped model reads with every Dart right but one marked *Check*, so the Sample teaches the correction too; chosen from a day outside the fenced test set | As recommended: (b), *Try a Sample Photo* |
| **D6** | **visual — How a one-phone player learns of the Mounted camera and the Hub** | (a) Settings' *More phones* only, as today; (b) **(a), plus one line at the end of the *How to take the Photo* sheet** pointing at Settings' *More phones*; (c) a card on the empty state after some Visits | **(b)**, worded as "in Settings, X" (*Set one up in Settings, More phones.*), in `bodyMedium` and `onSurfaceVariant`, as an aside. A one-phone player never meets a role word on the Visit screen, and the empty state already holds the Photo advice and, later, the tip ask. The sheet is opened by someone asking how to get better Photos, which is the one moment a spare phone on a stand is an answer. No card: the Mounted camera reads no better than a handheld Photo on any evidence yet (`phase-G.md` R8 is unread), so the app has no claim to push it with | As recommended: (b), one line at the end of the sheet |
| **D7** | **The soft-tip limit** | (a) one line in *No Board found*'s hint; (b) **(a), and in the Photo advice too if R2 finds a Board on a soft-tip Photo**; (c) nothing, the listing says it | **(b), decided by R2's verdict.** If a soft-tip Board is never found, the player who has one meets *No Board found* and the line there explains it; if one is sometimes found and scored, the score is wrong with nothing on screen to say so, and the limit must be said before the first Photo. A detector for soft-tip Boards is out (*What is not in*) | As recommended: (b), decided by R2's verdict |
| **D8** | **Which position the Photo advice recommends** | (a) **read four handheld positions on a new Capture session and let R1's verdict write the line**; (b) generic advice only (whole Board, light), no position; (c) choose from the owner's marked Visits | **(a).** The route (`phase-W.md` §5) sends a face-on Photo and an angled one to different passes, so which a player should stand at is a measured question, not a style one. (c) is refused: the 2026-11-20 and 2026-11-22 Visits are the fenced test set, read once per run and never to choose on. B ships (b)'s generic lines meanwhile, so nothing waits on the owner's evenings | As recommended: (a), R1's verdict writes the line |
| **D9** | **What "safe to hand to a stranger" is measured by** | (a) **the cold-start walkthrough as the bar** (R3, R4: every first-Visit state has a next step on screen, in both languages, at both font scales, with TalkBack), plus **the hand-over (R6) when someone new is at the Board anyway, recorded and never gating**; (b) N people unfamiliar with the app score a Visit unaided, as the gate; (c) the walkthrough alone | **(a).** (b) means recruiting, which the owner has ruled out, and a planned survey of testers is what `PLAN.md` rule 1 warns closes unanswered. The walkthrough is a checklist a device answers; the hand-over is the one reading that sees what the walkthrough cannot (where a person actually hesitates), so it is written down when it happens and the phase never waits for it | As recommended: (a), the walkthrough, plus the hand-over when it happens |
| **D10** | **When it ships** | (a) **B, and C if D5 (b), in a release before the production-access application**; (b) whenever it is ready, 1.0.0 at the latest | **(a).** The reviewer and the first production users are the first strangers the app meets without the owner beside them. A and D can land after: B's generic Photo advice stands without R1 | As recommended: (a), B and C before the production-access application |
| **D11** | **The translator brief's §1 and §2**, empty placeholders today | (a) **written in B**, with the rules this phase's copy makes; (b) left for later | **(a).** This phase adds the first strings that make a promise a translator could soften: *the app still gets some wrong* must not become *may occasionally*, and *check each Dart* must stay an instruction to the player, not a claim the app checked. §2 is where that rule lives (§6 below) | As recommended: (a), written in B |
| **D12** | **The template's unused `onboarding_done` key** | (a) **deleted in B**; (b) reused as a *Got it* flag for the Photo advice; (c) left | **(a).** No build has ever written it, so no phone holds a value and deleting it is free. A second flag beside `visits_scored` could disagree with it (a restore brings one back and not the other), and D2 needs only the count. It is listed so its removal is not a surprise in review | As recommended: (a), deleted in B |
| **D13** | **visual — Whether the inline advice repeats *Leave the Darts in*** (Fable's open point 1) | (a) **left out inline**: the empty state's body already says *with its Darts still in it*, and the sheet keeps the line; (b) the inline list matches the sheet line for line | **(a).** The body sentence above it says the same thing, and the line costs about 48 dp, which on a small phone at 1.0 is the difference between the advice and *Take a Photo* both above the fold or not. (b) is simpler to describe (one list, shown two ways) and is the choice if the owner wants the two lists identical | As recommended: (a), left out inline |
| **D14** | **visual — The empty state in a short window** (Fable's open point 2) | (a) **a two-column empty state in B** when the window is shorter than 480 dp: the text on the left, the actions on the right, weights 2:3, like the keypad's short layout; (b) one scrolling column in landscape, accepted and recorded in R3 | **(a).** In landscape on a phone, one column puts the advice and the buttons below the fold, so the first launch opens on text with no visible next step, which is the state this phase exists to remove. It is the one new layout the review asks for. (b) costs nothing to build and is the choice if landscape on a phone is judged rare enough at the Board | As recommended: (a), two columns under 480 dp |

## Design review

*Fable's design review, 2026-12-10*, of D2 to D6, briefed with this file, the Visit screen's code
and `phase-1.md` §3. It agreed with each recommendation and changed how it is laid out; D2 to D6
above and §2 carry the changes. Its two open points are D13 and D14; its build trap is the second in §2,
*Build traps*, and the first there is the maks review's. Its ids said `visit_tip_*`, renamed `visit_advice_*` here (*The word*).

| # | Verdict | What changes |
| --- | --- | --- |
| D2 | Agree: in full under 3 Visits, then folded | The folded button moves to the bottom action stack. The decision is latched per screen |
| D3 | Agree: text only, modal sheet, no illustration; change the list | Bullets, not numbers; imperative wording; one name, *How to take the Photo*, for the inline heading, the button and the sheet's title; *Leave the Darts in* not repeated inline; the sheet gets a *Close* button |
| D4 | Agree: under the Score, first 5, not a banner, not a live region | `bodyMedium` in `onSurface`, not `onSurfaceVariant`; not shown on *No Darts found* |
| D5 placement | Agree: third in the action stack, a `TextButton` | The *Sample Photo* label inside the Score heading; the main button on a Sample result reads *Take a Photo* |
| D6 | Agree: Settings plus one line at the end of the sheet, no card | The wording follows "in Settings, X" |

Its reasons:

1. Numbers already mean Darts on this screen, and the advice is conditions, not steps.
2. One name, so after 3 Visits the heading becomes the button; it drops a separate title string.
3. Imperatives, as the app's other copy is, and easier to put into Polish.
4. The inline list leaves out *Leave the Darts in*: the body already says it, and it saves about
   48 dp on a small phone. The sheet keeps it.
5. The folded button sits in the action stack's third slot: the Sample at 0 Visits, nothing at 1
   and 2, *How to take the Photo* from 3.
6. On *No Board found* the button sits in the banner's action slot, like *Open settings*, in
   `onErrorContainer`.
7. The sheet needs a *Close* (a new `action_close`): the drag handle has no semantics.
8. The check line in `onSurface`: it is an instruction, not an aside.
9. No check line on *No Darts found*.
10. *its ring* becomes *its marker on the Photo*: *Ring* is the keypad's word.
11. No illustration in B; D reopens it as a figure drawn in code, decorative to TalkBack, if R1
    names a distance and an Angle.

The mockups, portrait, font scale 1.0:

```
Empty state, first launch (0 Visits)
│ Score a Visit                        │ headlineSmall, heading
│ After a Visit, take a Photo of the   │ bodyLarge, onSurfaceVariant
│ Board with its Darts still in it.    │
│ How to take the Photo                │ titleMedium, heading
│ •  Fit the whole Board in the frame, │ bodyLarge, hanging indent
│    as large as it will go.           │
│ •  Use plenty of even light, with no │
│    glare on the Board.               │
│ [ Take a Photo ] [ Choose a Photo ]  │ Button / OutlinedButton
│         Try a Sample Photo           │ TextButton, 0 Visits only

After 3 Visits: the same without the heading and the advice; the third slot is the TextButton
"How to take the Photo", for good.

Sheet: handle (no semantics) · "How to take the Photo" (headlineSmall, heading, takes focus) ·
3 bullets (whole Board; light; Darts in) · check paragraph · aside (bodyMedium, onSurfaceVariant)
"A spare phone on a stand can take the Photo for you. Set one up in Settings, More phones." ·
Close (TextButton, end). ModalBottomSheet, skipPartiallyExpanded, verticalScroll,
sheetMaxWidth 640dp.

First result: Photo · "Visit Score" · 81 · "Check Dart 2" · check line (bodyMedium, onSurface,
results 1 to 5 only) · chips · Next Visit · Choose a Photo.

No Board found banner: title · hint (+ "Only steel-tip Boards are read." under D7) ·
TextButton "How to take the Photo" in the banner.
```

**Accessibility.** TalkBack's order is the layout's. The advice is a column with `collectionInfo`
(a list of n items), the bullet never spoken, the items not merged into one node. The heading and
the button that share a name are never on screen together. The sheet moves focus to its title on
opening and back to its opener on closing (`HowToSheetFocusTest`, from both openers). The check
line is plain text, no live region. The check copy names the Dart's chip first, the route
TalkBack, switch and keyboard users have, and the Photo's tap and drag after it (§2, *The sheet*;
this reconciles the review's copy with aria's review of the same lines).

**Font scale 2.0.** One scrolling column, no `maxLines`, each bullet a `Row` with a weighted `Text`,
the buttons not pinned, the *How to take the Photo* button free to wrap.

**Landscape.** In a short window (under 480 dp) the empty state is a `Row`, the text on the left and
the actions on the right, weights 2:3, like the keypad's short layout: the one new layout the
review asks for, and D14's question.

---

## 0. What this phase inherits

- **The Visit screen as a stranger meets it today** (`ui/visit/VisitScreen.kt`): *Score a Visit*,
  its one-line body, *Take a Photo* and *Choose a Photo*; with a camera paired, *Take with the
  mounted camera* as the main button. The tip ask card appears on the empty state only after 10
  Visits and 30 days (`tip/TipAsk.kt`). The tab is the home screen and the empty state is what every
  cold start shows, since nothing is kept between launches on a Player's phone.
- **The asks and their denials, already built** (`phase-G.md` D5): the first *Take a Photo* shows
  *Allow the camera so Take a Photo can open it. The Photo stays on this phone.* (*Continue* / *Not
  now*), then the system dialog; a denial shows *Camera not allowed* with *Open settings*, and
  *Choose a Photo* stays. A permanent denial goes straight to that banner. No camera app and an
  unreadable Photo have banners of their own. This phase changes none of them; R3 and R4 read them
  with a stranger's eyes.
- **The result and its corrections** (`phase-1.md` §3): the Score as a heading and a polite live
  region, a chip per Dart, *Check* on an unsure Dart (a dashed ring, an outlined chip, *Check Dart
  n* under the total), the keypad from a chip or marker, the long-press drag of a ring, *Add a Dart*,
  *Remove Dart* with *Undo*, *Enter the Score yourself* on *No Board found*, and three filled Misses
  on a Board with no Darts. The correction tools are complete; what is missing is the sentence that
  tells a stranger they exist.
- **The model is still wrong often, and *Check* does not catch it.** `phase-W.md` R3: 10 of 45
  Mounted camera Visits exactly right; R6: 4 of 36 handheld Visits. Most wrong Darts are not marked
  unsure: an unfound Dart becomes a filled Miss marked *Check*, but a misread one carries a plain
  chip. So *check the Darts marked Check* is not enough; the copy has to say *check each Dart*.
- **The route** (`phase-W.md` §5): a Photo with its Board's axis ratio at 0.95 or more (about 18° off
  square) takes the keypoint pass, anything more angled the whole-dart model. Which side of it a
  stranger's handheld Photo lands on depends on where they stand, and that is what R1 reads.
- **The Mounted camera has its own aiming line** (*Fit the whole Board inside the ring*), and its
  recommended position is `phase-G.md`'s gate A to write (its verdict 1). This phase does not
  duplicate it; the Hub and the camera are set up deliberately, from Settings, by someone who chose
  them.
- **Settings' *More phones* section** (`phase-H.md` §5): *Mounted camera* and *Hub and remote*, each
  with a subtitle saying its state. It arrives with phase H's B; D6's line names it, so that one
  string waits for it (Checkpoints).
- **The listing already says what the app does not** (`store-listing.md`, *WHAT IT CANNOT DO*):
  decorated Boards and hidden Darts read worst, *check each dart before you trust the total*,
  steel-tip only. This phase brings those sentences into the app, where a stranger reads them.
- **The asymmetry that shapes the phase:** every screen state can be reached and read on an
  emulator, in both languages, at any font scale, with TalkBack; whether a stranger's Photo is read
  well, and where a person hesitates, only at a real Board. So the copy's one measured claim (the
  position) is read on the owner's phone (R1), and the rest is a walkthrough an emulator answers.

## What is in, and what is deliberately not

**In:** the Photo advice on the empty state, folded after 3 Visits into *How to take the Photo* and
its sheet (D2, D3); the same button on *No Board found*; the *check each Dart* line under the first
5 results (D4); the steel-tip line on *No Board found*, and in the Photo advice if R2 asks (D7);
the Sample Photo (D5); the sheet's line about more phones (D6); the position line from R1 (D8); the
translator brief's §1, §2 and its vocabulary rows (D11); the unused key deleted (D12); the
short-window empty state (D14); the scenes and tests that
hold all of it.

**Not in, and each with a reason rather than a phase:**

- **An onboarding pager or a tutorial video** (D1). Read before the Board, skipped by those it is
  for.
- **Detecting a soft-tip Board.** It needs training data the app has none of and a class the model
  does not have; ADR-0008 keeps soft-tip Boards out until an ADR of their own. The line tells the
  player; R2 says where it must sit.
- **Coaching on the Photo itself** (*move closer*, *too dark*) from the first pass's Board size or
  the Photo's brightness. A cut-off for each would be a guess until readings set it, and a wrong
  coach line on a Photo that read well is worse than none. *No Board found*'s hint already covers
  the case the app can know.
- **A per-player first-run state on a Remote and a Hub.** A Remote's Visit screen is the same
  screen and shows the same Photo advice by the same count; the Hub's and the camera's screens are
  reached only by someone setting them up and carry their own lines.
- **Asking anything earlier.** The camera is still asked at the first *Take a Photo* (`PLAN.md`
  *Asks*); the Photo advice explains the Photo, never the permission.

**The tempting one: an in-app camera on the handheld path with the Mounted camera's ring drawn
over the preview**, so a stranger frames the Board as the camera role does. It looks free, since
CameraX is already in the app for the Mounted camera. It is left out because `phase-G.md` D5 chose
the system camera for the handheld path on purpose: the phone's own camera app has the player's
zoom, focus, HDR and flash habits, works on every phone the Picker works on, and owes no preview
screen, no lifecycle, no rotation handling and no second capture path to test. A framing ring on an
in-app preview would be a camera app of our own, built to deliver one line the Photo advice
already gives in words. If R1 finds framing is what separates good Photos from bad, that is the
reading that reopens D5, not this phase.

---

## Checkpoints

Each checkpoint leaves the app working and ships its copy complete in English and Polish
(`scripts/translation-gate.py`).

| | Checkpoint | Merges | Depends on |
| --- | --- | --- | --- |
| **A** | **The gate on the copy** — which handheld position reads best (R1, D8) | no commit: the verdict, in a `docs:` | the owner at a Board |
| **B** | **The first-run path**: the Photo advice and its fold, *How to take the Photo* and its sheet, the check line, *No Board found*'s steel-tip line, the brief's §1, §2 and §5 rows, `onboarding_done` deleted, the scenes, and the short-window layout (D14 (a)) | `feat:` | D1 to D14, answered 2026-12-10; phase H's B for D6's one line only |
| **C** | **The Sample Photo** (D5 (b)), with its CONTEXT term and its test | `feat:` | B |
| **D** | **A's verdict in the copy**: the position line, or none, and D4 switched to (b) under verdict 3 | `feat:` | A, B |
| **E** | **The readings**: the cold start (R3), TalkBack (R4), an update (R5), soft-tip (R2), and the hand-over when it happens (R6) | no commit: readings, and a `fix:` for each miss | B (C and D when they land) |

**A is first, and B does not wait for it.** A is the only reading that changes what the copy claims,
so it is taken before D writes that claim; but it needs the owner's evenings at a Board, and B's
generic advice (whole Board, Darts still in, light) is true whatever A says. Splitting the position
line into D keeps B shippable before the production-access application (D10), and costs one
string's change later. **C is its own checkpoint** (`PLAN.md` rule 2): a bundled asset, a path
through the pipeline that must not count or keep, and a test that guards a model swap, against B's
copy and layout. **B's sheet line naming *Settings, More phones*** waits for phase H's B, which
renames the section; if B is ready first, it ships without that line and adds it once the section
exists, so no string ever names a header that is not there.

---

## 1. The gate: which handheld Photo does the app read best?

### The question, in the form that can be measured

For 15 Visits on the owner's Board, each photographed by hand from four positions before the Darts
are pulled, on the owner's phone with the release build's reading: at which position are the most
Visits read exactly right, and the most Darts?

- **(a)** square on, about 1 m from the Board, the phone at the bull's height;
- **(b)** square on, from the oche (2.37 m), the phone at eye height;
- **(c)** about 30° to the side, about 1 m out;
- **(d)** about 50° to the side, about 1 m out.

(a) and (b) land on the keypoint side of the route, (c) and (d) on the whole-dart side (`phase-W.md`
§5): the reading is also the first handheld reading of the route's angled side.

### The apparatus

- The debug build of the released commit keeps each Photo as a marked Visit (`KeepMarked`), in the
  order taken, four per Visit. The owner corrects only position (a)'s Photo of each Visit to the
  truth and leaves the other three as read, so the truth costs 15 corrections, not 60.
- `darts-ml pull-marked --serial <serial>` copies them into `$DARTS_DATA/phone-captures/<date>/`; a
  new Capture session (the next free `sNN`), one phone, one light, one day, outside the Held-out set
  and the fenced test set.
- The comparison is a script in the session's scratchpad over the pulled JSON, as `phase-W.md`'s R5
  was: each Photo's three read Scores against its Visit's truth, as a multiset of Scores, so a Dart
  read in the right bed counts whatever its point. Nothing is trained or tuned on it.

### The verdicts, decided now rather than argued about later

1. **One position reads at least 3 more of the 15 Visits exactly right than each other position,
   and no fewer Darts right** → D's line names it, in the player's words (*Square on, about a metre
   from the Board*, or as read).
2. **The best two or more are within 2 Visits of each other** → D names what they share (*square
   on*, if (a) and (b); *about a metre away*, if (a) and (c)), or no position line when they share
   nothing.
3. **Every position reads fewer than 3 of the 15 exactly right** → no position line, and D4 changes
   to (b): the check line stays under every result, since no way of standing makes the total
   trustworthy. The phase still closes; the gap is written in *Known gaps*.

15 Visits make the 3-Visit margin a coarse filter, not a significance test: it keeps the copy from
naming a position on a one- or two-Visit edge.

### The verdict, taken *(date)*

*(Which one, the reading behind it.)*

## 2. The first-run path (B)

### On the empty state

While `visits_scored` is under 3 (D2), under *Score a Visit* and its existing body:

- a heading, **How to take the Photo** (`titleMedium`, a heading to TalkBack), then the Photo
  advice as a bulleted list, each line its own item with a hanging indent (D3):
  - *Fit the whole Board in the frame, as large as it will go.*
  - *(D's position line, from R1's verdict; an imperative; absent until then.)*
  - *Use plenty of even light, with no glare on the Board.*
  - *(D7: Use a regulation steel-tip Board. Soft-tip Boards are not read. Only under R2's verdict
    2.)*

*Leave the Darts in the Board* is not repeated here, since the body above already says it (D13);
the sheet keeps it. Then the action stack: *Take a Photo* and *Choose a Photo* as today, and in the
third slot *Try a Sample Photo* while no Visit is scored (D5).

From 3 Visits on, the heading and the list fold into **How to take the Photo**, a `TextButton` in
that third slot, which opens the sheet; at 1 and 2 Visits the slot is empty. The heading and the
button share a name and are never on screen together. Whether the list shows is decided when the
empty state is composed and held while it is shown (*Build traps*). The tip ask, from 10 Visits,
sits above the title as today; the two never meet.

In a window shorter than 480 dp (a phone in landscape), under D14 (a), the empty state is two
columns, weights 2:3 as in the keypad's short layout: the title, the body and the advice on the
left, the action stack on the right.

### The sheet

A `ModalBottomSheet`, `skipPartiallyExpanded`, its content in a `verticalScroll`, `sheetMaxWidth`
640 dp, opened from *How to take the Photo* on the empty state and on *No Board found* (D3). Its
drag handle has no semantics. Title **How to take the Photo** (`headlineSmall`, a heading), the
advice's bullets in full (the whole Board, the position line under D, the light, *Leave the Darts in
the Board, as they landed.*, the steel-tip line under D7), then two paragraphs:

- *After the Photo, check each Dart against it. The app still gets some wrong, and not only the ones
  marked Check. Tap a Dart's chip under the Score, or the Dart on the Photo, to change its Score. On
  the Photo you can also hold a Dart's marker and drag it onto the Dart.*
- *(D6, as an aside in `bodyMedium` and `onSurfaceVariant`:) A spare phone on a stand can take the
  Photo for you. Set one up in Settings, More phones.*

and a **Close** `TextButton` at the end. Focus goes to the title on opening and back to the button
that opened it on closing, as the keypad's does. The sheet scrolls at 200%; *Close* is its only
action.

The check paragraph names the chips first because they are the route that works for everyone: the
Photo is one TalkBack node with unfocusable markers and no drag action (`phase-1.md` §3), so a
TalkBack, switch or keyboard user reaches a Dart only through its chip. Tapping or dragging on the
Photo is the extra, in its own sentence.

### Under the first results

Among the first five scored results, on each one that found a Board and at least one Dart (a *No
Darts found* result counts toward the five but shows no line), under the Score and its *Check Dart n*
lines and above the chips, as `bodyMedium` in `onSurface`:

- *Check each Dart against the Photo: the app still gets some wrong. Tap a Dart's chip below, or the
  Dart on the Photo, to change it.*

The count it is keyed on is taken once, when the reading starts, and held until the result leaves
(*Build traps*): a result read with `visits_scored` at 0 to 4 shows the line, so the first five
scored results do, except a *No Darts found* among them: it counts toward the five, as a scored
Visit, but shows no line, having its own banner and three Misses marked
*Check*. It is in focus order right after the Score heading and is not a live region, so the spoken
summary (*Visit Score 81. Three Darts: …*) is unchanged. A Visit entered by hand does not show it:
there is nothing the app read. Under R1's verdict 3 the count goes and the line stays.

### On *No Board found*

The banner's hint keeps its sentence and, under D7, gains a second: *Only steel-tip Boards are
read.* *How to take the Photo* sits in the banner's action slot as a `TextButton` in
`onErrorContainer`, as *Open settings* does on *Camera not allowed*, beside *Take another Photo*,
*Choose a Photo* and *Enter the Score yourself*, since a failed Photo is when the advice matters
most.

### The Sample Photo (C, D5 (b))

While `visits_scored` is 0, a `TextButton` **Try a Sample Photo** in the action stack's third slot,
under *Choose a Photo*. It reads `assets/sample/sample.jpg` through `MediaFiles` and the pipeline as
a chosen Photo is read; the result says **Sample Photo** inside the Score heading (so it is in the
spoken summary), all corrections work, and the main button reads *Take a Photo* rather than *Next
Visit*, since no Visit was scored. It never calls `incrementVisitsScored`, the debug build never
keeps it as a marked Visit, and a Remote reads it itself rather than sending it to its Hub, so it is
in no history. The file is one of the owner's Board Photos from a day outside the fenced test set,
read by the shipped model with every Dart right but one marked *Check*, its record (`sample.json`:
the day, the expected Scores) beside it. `CONTEXT.md` gains **Sample Photo**: *the bundled Photo of
the owner's Board a new player can try the app on; never counted, kept or sent*; not *demo*,
*example*.

### Build traps

Two things the build gets wrong unless it is told: the first found by the maks review, the second
by Fable's design review.

1. **The check line's count is the one before the Visit, held until the result leaves.**
   `VisitViewModel.read` counts a Visit as soon as it is read (`incrementVisitsScored`,
   `VisitViewModel.kt:475`) and `visitsScored` is collected live, so a line keyed on the live count
   shows on results 1 to 4 only, and on the fifth appears and then vanishes. The rule reads the
   count taken when the reading starts, and the screen holds that decision while the result is
   shown; `FirstRunTest` pins it to the first five scored results, never a sixth and never *No Darts
   found*. The empty state's fold (D2) is latched the
   same way, per screen.
2. **The full Photo advice may be seen on one launch only.** *Next Visit* opens the camera directly,
   so a player who scores three Visits in a row never returns to the empty state between them and
   meets the folded button next time. That is accepted: the moment the advice matters is a failed
   Photo, and *No Board found* carries *How to take the Photo* for good.

### Everything a first Visit can reach

| Moment | What the stranger sees | The next step on screen | New here |
| --- | --- | --- | --- |
| First launch | *Score a Visit*, its body, *How to take the Photo* and the Photo advice | *Take a Photo*, *Choose a Photo*, *Try a Sample Photo* (D5) | the advice, the Sample |
| First *Take a Photo* | the rationale dialog | *Continue* / *Not now* | — |
| Camera denied, or denied for good | *Camera not allowed* | *Open settings*; *Choose a Photo* stays | — |
| No camera app | *No camera app* | *Choose a Photo* | — |
| Photo cannot be opened | *The Photo could not be opened* | *Try taking or choosing another Photo* | — |
| Reading | *Reading the Photo…* | — (about 1.2 s on the owner's phone, `phase-W.md` R2) | — |
| No Board found | the whole Photo, the banner and its hint | *Take another Photo*, *Choose a Photo*, *Enter the Score yourself*, *How to take the Photo* | the steel-tip line, the button |
| Board, no Darts | three filled Misses marked *Check*, *No Darts found* | the chips, *Add a Dart*, a tap on the Photo | — |
| Board and Darts | the Score, the chips, *Check Dart n* where unsure | the chips, *Next Visit* | the check line |
| A Dart opened | the keypad | *Done*, *Remove Dart*, *Back to the app's reading* | — |
| Sample Photo | *Sample Photo* in the Score heading, its result | the same as *Board and Darts*, with *Take a Photo* as the main button | the whole row |

### The copy, in English

| Id (proposed) | English |
| --- | --- |
| `visit_how_to` | How to take the Photo *(the inline heading, the folded button and the sheet's title)* |
| `visit_advice_whole_board` | Fit the whole Board in the frame, as large as it will go. |
| `visit_advice_light` | Use plenty of even light, with no glare on the Board. |
| `visit_advice_darts_in` | Leave the Darts in the Board, as they landed. *(the sheet only, under D13 (a))* |
| `visit_advice_position` | *(D, from R1; an imperative)* |
| `visit_advice_steel_tip` | Use a regulation steel-tip Board. Soft-tip Boards are not read. *(R2's verdict 2 only)* |
| `visit_how_to_check` | After the Photo, check each Dart against it. The app still gets some wrong, and not only the ones marked Check. Tap a Dart's chip under the Score, or the Dart on the Photo, to change its Score. On the Photo you can also hold a Dart's marker and drag it onto the Dart. |
| `visit_how_to_more_phones` | A spare phone on a stand can take the Photo for you. Set one up in Settings, More phones. |
| `visit_check_each` | Check each Dart against the Photo: the app still gets some wrong. Tap a Dart's chip below, or the Dart on the Photo, to change it. |
| `visit_no_board_steel_tip` | Only steel-tip Boards are read. |
| `visit_try_sample` | Try a Sample Photo *(C)* |
| `visit_sample_label` | Sample Photo *(C)* |
| `action_close` | Close *(new; the sheet's button)* |

No id says *tip*: the Photo advice is `visit_advice_*`, so nothing sits beside `tip/` and
`TIP_ASK_AFTER_VISITS` under the payment's word. The marker on the Photo is *marker*, never *ring*,
which is the keypad's word (*Ring* and *Number*). Polish is written in B and C from this English,
per the brief, D1 to D14 being answered (2026-12-10): translated once, not against a draft.
`visit_how_to_check` names *Check* (`visit_chip_check`) and `visit_how_to_more_phones` names the
section header and Settings; both pairs go into `TranslationTest`'s `quotedPairs` (brief §8), so
the Polish names the words the screens really show (*Sprawdź*, the Polish of *More phones*).

## 3. The translator brief (D11)

B writes §1 and §2, which have been the template's placeholders since phase 0:

- **§1, the app in a paragraph:** a darts player at the Board, between throws, one hand free; the app
  reads a Photo, and the player is the judge of the Score.
- **§2, the rules that outrank fluency**, the first three:
  1. *The app never says a Score is right.* It reads and marks; the player checks. *The app still
     gets some wrong* stays as plain as that: not *may occasionally*, not *rarely*.
  2. *Check* is an instruction to the player and a mark on a Dart, never a claim that the app
     checked anything.
  3. *Steel-tip* and *soft-tip* are the board types' names (CONTEXT, *Words we deliberately avoid*):
     never *tip* alone, which is the payment. The Photo advice is advice, never the payment's word
     either.
- **§5, rows for the words this phase leans on:** Board *tarcza*, Dart *rzutka*, Visit *podejście*,
  Photo *zdjęcie*, *Check* *Sprawdź*, as the shipped Polish already uses them, so the new lines do not
  vary them.

## 4. Settings and the key (D12)

`AppPreferences.Keys.ONBOARDING_DONE`, its entry in `Keys.KEPT`, its `Flow`, its setter and its line
in `AppPreferencesTest` go. Nothing else in Settings changes: D6 adds no row, and *More phones* is
phase H's.

---

## Tests

`PLAN.md` rule 3 asks a test only of a pure function that bounds a safety value; this phase has
none. Three are written anyway, because each guards something a stranger would meet silently:

- **`FirstRunTest`** (JVM), on the pure rule that reads `visits_scored`: the Photo advice in full
  at 0 to 2 and folded from 3; the check line decided from the count taken when the reading starts,
  so it shows on the first five scored results (read at 0 to 4), not on a *No Darts found* among
  them, and not on the sixth, and is not undone when
  the count moves while a result is shown (*Build traps*), or always under R1's verdict 3; the
  Sample's button at 0 only. Fails toward a hint that never goes, or never comes.
- **`SamplePhotoTest`** (instrumented), the bundled Sample read through the release pipeline: a
  Board found, and the Scores and the one unsure Dart that `sample.json` records. Fails toward a
  model swap that silently turns the Sample into a wrong or empty result; that swap then re-chooses
  the Sample. Not skipped without pushed files, since the file is in the APK.
- **`HowToSheetFocusTest`** (instrumented, beside `ReadingFocusTest`): focus to the sheet's title on
  opening, back to *How to take the Photo* on closing, by *Close* and by back, from the empty state
  and from *No Board found*.
- **`TranslationTest`**'s `quotedPairs`: §2's two pairs.
- **`edge-to-edge.py`**: `visit-first-run` already wipes and shows the empty state; B adds
  `visit-how-to` (the sheet), and C `visit-sample` (a scored result), which is also the store set's
  missing result shot.

## Documents this phase amends

- **`PLAN.md`**: phase 3's paragraph points here (the PR that adds this file), stating the
  recommendations as recommendations, then the owner's answers (2026-12-10, each as recommended). No row in *Asks*:
  this phase asks for nothing.
- **`DOD.md`**: phase 3's boxes (the PR that adds this file).
- **`docs/translator-brief.md`**: §1, §2 and §5's rows (B).
- **`CONTEXT.md`**: *Sample Photo*, under D5 (b) (C).
- **`docs/store-listing.md`**: the release notes of the version that ships B, in both languages
  (*New players get advice on taking the Photo and a reminder to check each dart*), and of C (*Try
  the app on a sample photo*); *HOW IT WORKS* gains the Sample under C. Screenshots: C's scene gives
  the scored Visit the interim set lacks.
- **`scripts/edge-to-edge.py`** and `screenshots.py`: the scenes above.
- **ADR-0008**: the 2026-12-10 amendment on the Sample Photo, the one owner Photo committed and
  shipped, and `CLAUDE.md`'s `ml/` row with it (C).
- **Not amended:** the privacy policy and the Data safety answers (nothing leaves the phone, nothing
  new is stored; a deleted key stores less), `aab-permissions.py` (no permission).

## Known gaps, deliberately

- **The Photo advice is read on one Board, one phone, one room** (R1). A stranger's Board, phone and
  light differ; the generic lines hold everywhere, the position line is the owner's Board's answer.
- **Decorated Boards read worst** (the listing's *WHAT IT CANNOT DO*), and the Photo advice
  cannot fix that: no way of standing removes a printed number ring. The listing says so; the app's
  check line is the in-app answer.
- **Testers already past 3 or 5 Visits see the folded advice and no check line.** They have met the
  corrections already; the button keeps the advice reachable.
- **The full advice may be seen on one launch only** (*Build traps*, 2). *No Board found*'s button
  covers the moment it matters.
- **A soft-tip Board that the model takes for a steel-tip one** is scored wrong with nothing on
  screen to say so, unless R2's verdict 2 puts the line in the advice before the first Photo.
  Detecting one is out.
- **The hand-over (R6) may never be taken.** The phase closes on R3 and R4 without it; what it would
  have found arrives, if at all, through Help and feedback's mail.

## Readings

`PLAN.md` rule 3: filled in as the phase runs, from the device, with the command that read it.

R1 needs the owner's phone charging, battery saver off, and `adb shell svc power stayon usb` while
pulling; the room's light noted. R3 and R4 start from `adb shell pm clear <applicationId>` (a fresh
install's state), and R3's font scale is set with `adb shell settings put system font_scale 2.0` and
put back to 1.0 after; API 26 caps the Settings slider at 1.3 but takes 2.0 from adb. TalkBack is
`adb shell settings put secure enabled_accessibility_services
com.google.android.marvin.talkback/.TalkBackService` on an image that ships it, and off again after.

| # | Reading | Command | Result |
| --- | --- | --- | --- |
| R1 | **The gate**: 15 Visits from positions (a) to (d), exactly right and Darts right per position (§1) | the debug build of the released commit; `uv run --directory ml darts-ml pull-marked --serial <serial>`; the scratchpad script over the pulled JSON | *(date)* |
| R2 | Soft-tip: at least 10 Photos of soft-tip Boards, read by the release-shaped build. Verdict 1: *No Board found* on all → the banner line only. Verdict 2: a Board found on any → the steel-tip line in the Photo advice too (D7) | the owner's Photos if a soft-tip Board is at hand, else public Photos read locally, never committed or trained on; `./gradlew assembleDebug -PreleaseShapedDebug`, pushed with `adb push` and picked in the Picker | *(date)* |
| R3 | The cold start: every row of §2's table reached and its next step visible, at font scale 1.0 and 2.0, in English on both images and in Polish on `pixel-api36`; the Photo advice and *Take a Photo* above the fold at 1.0 in portrait, *Take a Photo* reachable by scrolling at 2.0, nothing clipped; in landscape, the two-column empty state (D14 (a)) or the scrolling recorded (D14 (b)) | `pixel-api36` (API 36) for English and Polish, Polish with `--locale pl`, since per-app languages need API 33 and `edge-to-edge.py --locale` exits below it; `urgent-api26` in English only, the minimum-SDK pass; `scripts/edge-to-edge.py --scene visit-first-run,visit-how-to,visit-sample` and `scripts/screenshots.py --scene …` in each language and scale; the denial rows by `adb shell pm revoke` and by tapping *Not now* | *(date)* |
| R4 | TalkBack through a first Visit: *How to take the Photo* spoken as a heading, then the Photo advice as a list of n items, line by line, the bullet never spoken; the rationale, the denial banner and *Open settings*; *Reading the Photo…*; the result's summary, then the check line, then the chips; the check line and the sheet's check paragraph spoken with the chip named first, before the Photo; the keypad in and out; the sheet in and out, focus on its title and back on its opener, *Close* reachable; *No Board found* and its four buttons | `pixel-api36`, TalkBack on, the `emulator-test` skill's walkthrough, the spoken order written down | *(date)* |
| R5 | An update, not a fresh install: a phone on the released version with `visits_scored` at 0, at 4 and at 12 shows the full Photo advice and the check line, the folded advice and the check line, and neither, on the empty state and on the next Visit's result, as `FirstRunTest` says | the released version from the closed track, Visits scored to each count (the Sample does not count), then the new build installed over it; the screen is the reading | *(date)* |
| R6 | **The hand-over**, only when someone who has not used the app is at the Board anyway, never arranged: the phone handed over on a fresh install with *score your throw with this*, and no help. Written down: reached a result unaided, the total right after their own checks, where they paused, what they asked. Never a gate (D9) | the owner's phone, a fresh install (`adb shell pm clear`) | *(date, if taken)* |
