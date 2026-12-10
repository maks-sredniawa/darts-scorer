# Phase H — A stronger phone by the Board reads every Photo and keeps every Visit, while the phone in the player's hand only holds the controls

Sequence lives in [`PLAN.md`](PLAN.md); the live worklist lives in [`DOD.md`](DOD.md). This phase
rests on [ADR-0010](adr/0010-a-server-phone-reads-and-keeps-the-visits-and-a-pilot-phone-holds-the-controls.md),
written for it, and builds on ADR-0009's link (`phase-G.md`). It brings back ADR-0001 (the first
table, Room and its launch gate) and amends ADR-0005 (the database joins the include-only backup),
ADR-0009 (the promise, the camera link frozen at version 1) and `phase-1.md` D2 (a Photo is kept).
[`CONTEXT.md`](../CONTEXT.md) gained D1's two role words, **Hub** and **Remote**, with the owner's
answers on 2026-12-09, and the **Player's phone**, **Mounted camera** and **Pairing** entries changed
with them.

**H** for the hub the owner's phones gather round. The letters in use are 0, M1, M2, P, 1, G, W, 2,
T, S, 3 and N; *S2* was avoided because phase S is photo sharing.

**What closing this phase means.** Today one phone, the Player's phone, takes or receives the Photo,
reads it, shows the Darts and keeps nothing once the next Visit arrives; a Mounted camera answers that
one phone. After this phase a player may give the work to a second phone: the **Hub** stays by the
Board on a charger, pairs with up to three Mounted cameras, reads every Photo and keeps every Visit
and its Photos; the **Remote** in the player's hand takes the Photos, shows the result, takes the
corrections and browses the history, and reads on its own only when the Hub cannot be reached.
A player who never opens the row keeps today's one phone, which keeps nothing once the next Visit
arrives, as today (D5 (b)). The difference a device can be asked about: **on the owner's
Wi-Fi, a Remote paired to a Hub shows a handheld Photo's result no more than 0.5 s later than the
same Photo read on the Remote itself, loses at most one Visit in 60 to the link over an hour, and a
Hub left serving for three hours on a charger reads its last Photo as fast as its first (R1, R2,
R5).**

**This file opens the phase.** The PR that adds it adds ADR-0010, phase H's paragraph and status line
in `PLAN.md`, its row in *Asks*, and its boxes in `DOD.md`. It also says here, first, where earlier
documents are now wrong:

- **`phase-G.md` says a second camera waits for phase 2's merge, and three are not planned.** With a
  history, a second Photo has somewhere to go: it is kept, viewable, and can be chosen to score the
  Visit, without a merge (ADR-0010, decision 8). Up to three cameras arrive in checkpoint D, before
  phase 2, which still owns merging them.
- **`PLAN.md`'s phase 0 and `phase-1.md` D2 say the app keeps no history.** Checkpoint C brings the
  first table; that was always to come "with its own ADR", and ADR-0010 is it.
- **ADR-0009 says "there is no server, and there will be none".** It meant a machine on the
  internet, and still does: a Hub here is one of the owner's own phones on the same Wi-Fi.

---

## Decisions for the owner

**Answered by the owner on 2026-12-09, every one as recommended, and D5 as (b)**: the last column.
Nothing in this file waits on a decision any more. The plan as merged gave D5 no recommendation; (b)
was recommended to the owner in conversation when they asked, for `PLAN.md` rule 2's reason in the
row. The words of D1 replace the owner's working words *Server* and *Pilot* everywhere below. The
design review below (§5) is Fable's, asked on 2026-12-09 with the camera role's screens, Settings,
ADR-0009's screen decisions and `phase-G.md`'s screen sections as its brief.

| # | Decision | Options | Recommendation | Owner, 2026-12-09 |
| --- | --- | --- | --- | --- |
| **D1** | **The role words**, in the UI and in `CONTEXT.md` | (a) **Server** and **Pilot**, the owner's words; (b) **Hub** and **Remote**; (c) *Base* and *Controller* | **(b) Hub and Remote**, from the design review. The privacy policy says the app *has no server* and *never connects to a server*, and a Play reviewer reads that beside a screen saying *Use this phone as the server*. *Remote* is *pilot* in Polish, so the owner's word survives in his language. Server+Pilot gets no role word: it stays *your phone*. *Controller* reads as a gamepad; *Base* is vague next to *Board* | (b) **Hub** and **Remote** |
| **D2** | **The phones for the readings** | the owner's Xiaomi 24115RA8EG (Snapdragon 7s Gen 3), the Redmi Note 8 Pro (Android 11, the Mounted camera since phase G), any other phone or tablet | **The Xiaomi as the Hub and the Redmi as the Remote for the gate (R1, R2)**, with handheld Photos taken on the Remote, so the gate needs no third phone. The gate has no camera leg: a Mounted camera on real phones needs a third phone, and its baseline, phase G's R3, is unread and was planned with the Redmi as the camera. A capture through a camera is checked in A on emulators only, and read on real phones in D (R8), against its own baseline taken in the same session. R8 needs at least one phone besides these two, and three cameras need three: **tell me which phones you have**. An emulator on a laptop cannot be a Hub for real phones (ADR-0010, *Alternatives*) | As recommended: the Xiaomi the Hub, the Redmi the Remote. Phones for R8 not named yet |
| **D3** | **How long the Hub keeps a Photo** | until the next Visit (today); 7 days; 30 days; until deleted by hand | **30 days on a Hub, then the Photo's files go and the Visit stays**, with Settings showing the space Photos take and a *Delete all Photos* row. 100 Visits with three cameras is about 150 MB; 30 days of evenings stays well under a few GB, and the owner's Board Photos are the data the next model needs (`phase-W.md`, *Known gaps*) | 30 days |
| **D4** | **A Visit read on the Remote while the Hub was away** | (a) sent to the Hub when it is back (`VISIT_PUSH`); (b) shown with *Read on this phone. Not kept in the hub's history.* and gone with the next Visit | **(a)**, in checkpoint C. The owner asked for the Hub to store all the data, and a lost Wi-Fi should not punch holes in the history. One frame, an `ACK` by Visit id, and a test. The design review recommended (b) for this phase, to build no sync; it is the smaller choice if (a) looks like too much | (a) |
| **D5** | **History on a single phone too** (today's Player's phone, the default every tester is on) | (a) **History on every phone**: whichever phone reads keeps its Visits, a single phone included. From C's first release every tester gets the database and kept Photos (D3's time) without turning anything on; the privacy policy, Data safety reasoning and listing change for everyone, not only for a player who sets up a Hub, and the single phone's Photo retention default is a decision of its own. (b) **History only on a Hub**: a single phone stays as today, keeping nothing once the next Visit arrives, and a tester who never opens the row sees nothing change; the database, kept Photos and the new paperwork apply only to a phone made a Hub. History reaches a single phone later, in its own phase, with its own retention default and paperwork | **(b)**, recommended in conversation once the owner asked. (a) gives a player with one phone history from the same code; (b) keeps this phase to the Hub and Remote. `PLAN.md` rule 2 (two costs, two phases) argues that History on every phone is a second cost beside the Hub, a default change for every tester with its own paperwork, so under (a) History could be its own phase rather than part of C. | **(b)**, history only on a Hub |
| **D6** | **When the paperwork merges** | before B; with B | **E right after A's gate, before B**, as phase G's D6: testers are live and every internal release reaches them, so the privacy policy runs one release ahead of the first build that shows a role. A is debug-only, so it owes no paperwork | As recommended |
| **D7** | **Several cameras** | (a) collect: one Photo each, a main camera scores, the player can switch; (b) the Hub picks the best reading; (c) merge Angles now | **(a)**. (b) is a merge without its rules, where a camera that takes a wall hole for a Dart wins; (c) is phase 2's work and gate | (a): the player chooses the main camera; the app never picks the best reading |
| **D8** | **Keeping the Hub alive** | (a) its screen in front, kept on and dimmed, no service; (b) a foreground service with a notification, so it serves with the screen off | **(a)**, as the camera role. (b) needs a permission, a notification against ADR-0003, a Play declaration with a video and `POST_NOTIFICATIONS`; a charger and a dimmed screen cost nothing | (a) |
| **D9** | **Remotes per Hub** | one; several | **One**, stored as a list so a second needs no migration. A second Remote means two editors of one Visit, which is a game with players, not this phase | One |
| **D10** | **Visits in Android's backup** | (a) the database backed up, Photos never; (b) nothing new backed up | **(a)**. A new phone gets the history back, with placeholders for the Photos. It stays *No data collected* on `play-app-content.md`'s point 3, and the records are a few hundred bytes a Visit, read in R7 against the 25 MB quota | (a) |

---

## 0. What this phase inherits

- **Phase G's link, whole** (`link/`, `camera/`): NSD, the Keystore identity, pinned mutual TLS, the
  frames at `LINK_VERSION` 1, `NOT_PAIRED`, the pairing proof and payload, the pairing store in
  `noBackupFilesDir`, the dimming of `camera/DimTimer.kt`. The Hub is built from the Player's half
  of it, and the Remote link is a second copy of the camera link's shape with the roles turned.
- **Phase 1 and W's reading** (`scoring/`): `PhotoReader`, two passes, about 1.2 s a Photo on the
  owner's phone warm (`phase-W.md` R2), held to Python by the parity gate. It runs on whichever phone
  reads, unchanged.
- **No database**, and the parked schema gate (`DOD.md`): the gate, the launch gate's code at
  `f280ce5` and ADR-0005's agent at `e6409d8` are where C starts.
- **Testers on 0.5.0** since 2026-12-09, on the closed track that every internal release feeds. Any
  `feat:` reaches them within a release; their Mounted cameras speak version 1 and will for days
  after their Player's phone updates.
- **Phase G is still open** on its readings (its gate A, R8). Phase H does not wait for them: it
  reads none of the model's accuracy, only where the reading runs and what is kept.
- **The asymmetry that shapes the phase.** The link, the pairing, the frames, the fallback and the
  database can be read on emulators, which share one virtual Wi-Fi from API 33 up (`phase-G.md` §4's
  verdict); whether a Hub is faster than the phone in the hand, whether the owner's Wi-Fi holds a
  link for an hour, and what three hours on a shelf do to a phone, only on real phones. So the gate
  was to be read on the owner's two phones before any of it reached a tester; the owner waived that
  on 2026-12-10, and R1 to R4 are read on the released build instead (§1).

## What is in, and what is deliberately not

**In:** the Hub and Remote roles; the Remote link (NSD service, pairing by QR or text, the frames,
`LINK_VERSION` 2 and the version rule); reading on the Hub and the result on the Remote; the
fallback to reading on the Remote; the Hub's screen; the role screens from the design review; the
app's first database with Room, its launch gate and the schema gate, on the Hub; the history on the
Remote; Photo retention; the database in the include-only backup; up to three Mounted cameras per Hub
or Player's phone, one Photo each, a main camera and switching; the privacy policy, the
Data safety reasoning and the listing brought in line.

**Not in, each with a reason:**

- **Merging several Angles.** Phase 2's, with its own gate. This phase collects the Photos it will
  merge.
- **More than one Remote** (D9), players, legs, 501 or any game. A Visit has one editor here; games
  are a feature of their own.
- **History on a Player's phone** (D5 (b)). It changes every tester's default, with its own
  retention default and paperwork: a phase of its own, later. A single phone keeps nothing once the
  next Visit arrives, as today.
- **A Hub with its screen off** (D8). A foreground service and its declarations.
- **A Hub program on a laptop or desktop**, or an emulator as a Hub for real phones (ADR-0010,
  *Alternatives*).
- **History statistics, search, export, or editing an old Visit's Darts.** The detail is read-only
  but for *Delete Visit*; export brings back ADR-0005's archive and its restore, which a backup of a
  few hundred bytes a Visit does not need yet.
- **Renaming cameras.** *Camera 1* to *3* by pairing order is enough for three.
- **A scoreboard on the Hub's screen.** Phase T's Scoreboard is the room-sized view, on a Second
  screen; the Hub shows its own status and the last Score only.
- **A *hub is hot* warning**, unless R5's verdict asks for it (ADR-0010, decision 11).
- **Syncing settings between the phones.** Theme and language stay per phone.
- **Training from the Hub's Photos.** The debug build's marked Visits and `darts-ml pull-marked`
  stay the route into `ml/`; reading them from the database instead is a `chore(ml):` for later.

**The tempting one: let the Remote reach the cameras itself when the Hub is away.** It looks like a
free upgrade to the fallback: the cameras are right there on the same Wi-Fi. It is left out because a
camera answers one pinned phone (ADR-0009), so the camera would need a second pin, and then two phones
could ask it for a Photo at once; and a Visit captured that way would be read on the Remote, out of the
Hub's history until D4's push carried it there, with the Photos of three cameras to carry. A Remote
without its Hub is a Player's phone without its cameras: the handheld *Take a Photo* and the Picker
always work, and that is enough for an evening when the Hub's battery died.

---

## Checkpoints

| | Checkpoint | Merges | Depends on |
| --- | --- | --- | --- |
| **0** | **The ADR and this plan**: ADR-0010, `PLAN.md`'s paragraph and *Asks* row, `DOD.md`'s boxes | `docs:` | — |
| **A** | **The gate**: the Remote link, pairing, reading on the Hub for one camera (on emulators) and for handheld Photos, the fallback, all behind the debug seam; its gate, R1 to R4 on D2's two phones, waived on 2026-12-10 (§1) | `chore:` (the debug build only, `feat:` withheld); a `docs:` with the verdict | 0, D1 and D2 (answered) |
| **E** | **The paperwork**: the privacy policy, `play-app-content.md`'s Data safety reasoning, the store listing in every language, for the app as it will be once B to D ship | `docs:` | A (its gate waived, §1), D3 to D10 (answered) |
| **B** | **The roles, released**: the role screens of §5 in `main/`, translated; the Hub's screen; the Remote's Visit screen and its fallback; the debug seam removed | `feat:` | E |
| **C** | **The first database**: Room at schema version 1, the launch gate, the schema gate live, the history on the Remote, Photo retention (D3), the backup rules (D10), the fallback push (D4) | `feat:` | B |
| **D** | **Several cameras**: up to three per Hub or Player's phone, one Photo each, the main camera, switching which one scores; its gate, R8's one-camera half on real phones, waived on 2026-12-10 (§7) | `feat:` | C |

**Why A is debug-only.** The gate is the only question that can stop the phase: if a Hub is
slower than the phone in the hand, or the owner's Wi-Fi cannot hold the Remote link for an evening,
nothing after A is worth building in this shape. Every `feat:` reaches testers within a release, so A
builds the link in full but behind `app/src/debug/`, with a no-op in `src/release/`, as phase W's A
did with its model. A failed gate costs no release, and no tester sees a role before the paperwork.

**Why E sits between A and B** (D6). The privacy policy has to be live before a release build that
can make a phone a Hub reaches any track, and this repo merges release PRs on green CI. A is
debug-only, so it owes nothing; B is the first build that does.

**Why C comes before D.** A second camera's Photo needs somewhere to go other than the screen, and the
switch between cameras is read off stored Photos. D on top of C is small; C under D would be the whole
phase at once.

**Why B is not folded into A.** Two costs (`PLAN.md` rule 2): A is protocol and readings on two
phones; B is screens, copy in two languages and TalkBack checks on four roles' worth of states.

---

## 1. The gate: is a Hub worth a second phone on the owner's Wi-Fi?

### The question, in the form that can be measured

On the owner's home Wi-Fi, with the Hub and the Remote of D2, both debug builds of checkpoint A:

1. **Latency.** For 30 handheld Photos of the owner's Board taken on the Remote, is the median from
   the Photo's arrival on the Remote (the system camera returning, or the Picker) to its result drawn
   on the Remote, read on the Hub, **no more than 0.5 s above** the median for the same 30 Photos
   read on the Remote itself, picked again through the Picker with the Hub unpaired?
2. **Reliability.** Over one hour with a handheld Visit on the Remote about every minute, 60 Visits,
   does **at most one** fail on the link: no result within 15 s, a lost connection, or *Hub not
   found* while both screens are open?

**No camera leg.** A capture through a Mounted camera on real phones needs a third phone beside D2's
two, and its baseline, phase G's R3, is unread and was planned with the Redmi as the camera. So the
gate reads handheld Photos only; a capture through a camera is checked in A on emulators (§2), and
its latency on real phones is R8, in D, against a baseline read in the same session.

### The apparatus

- The debug timing line (`ReadTiming`, `app/src/debug/`) gains the Remote's half: arrival, sent,
  `VISIT` received, drawn, and the Hub's reading time from `VISIT`, logged under the link's tag.
- A debug-only Settings section takes the roles in A: *Debug: this phone is a hub* / *a remote* /
  *as release*, beside the existing debug section, so no string reaches the translation gate before
  B. The address field and the `MulticastLock` switch from phase G serve the Remote link too.
- `adb logcat -s` the link's tag on both phones, counted by a one-off script under the scratchpad,
  not committed.

### The verdicts, decided now rather than argued about later

1. **Both hold** → E, then B.
2. **Latency misses by more than 0.5 s, reliability holds** → find where the time goes before B,
   from the timing line's halves: the Photo's upload, the reading, the `VISIT`. The display copy a
   camera's Photo sends back (0.5 MB, read in R8) is the first lever for D: 1280 px instead of 2048;
   the reading itself is phase W's and does not move here. If it still misses, the finding goes to
   the owner with the figures: the Hub may still be worth it for storage and cameras alone, and
   that is the owner's call, not this file's.
3. **More than one failure in 60** → the Remote link's reconnect, ping and timeouts are fixed before
   B, and R2 is read again. If R3 (the hotspot) passes where the Wi-Fi fails, the router is the cause
   (client isolation, power saving), the copy names the hotspot as for the camera, and B goes ahead.

### The verdict, taken (10 December 2026)

**None: the owner waived the gate on 2026-12-10, for speed**, and asked for E, B, C and D to be
built at once rather than waiting on two phones and an evening of readings. A's emulator acceptance
(§2) stands, merged in PR #115. R1 to R4 become **readings taken on the released version** rather
than a gate: read on D2's two phones once B ships, against the same figures, on a debug build of the
released commit (the same code plus the timing line, which a release build does not carry). The
verdicts above still say what a miss means, but a miss is now fixed in a later release instead of
holding B back, and a tester may meet it first.

## 2. The Remote link and the reading on the Hub (A)

**Shape.** ADR-0010, decisions 2 to 6 and 9:

- `PhoneRole` gains `HUB` and `REMOTE`; `PLAYER` stays the Player's phone, hub and remote in one,
  and the default.
- The Hub registers `_dartshub._tcp`, listens with the same `SSLServerSocket` setup as the
  camera (`CameraServer`), and holds the camera links as `PlayerLink` does today: the Player's half,
  reused, not copied.
- The Remote discovers, resolves, connects through the Wi-Fi `Network` with the same unbound retry
  (`phase-G.md` §4's verdicts), and holds the link while its Visit screen is open, pinging every 5 s.
- Pairing: the Hub's *Add a remote* QR and text, `DARTSREMOTE:1:<fingerprint>:<token>`; the Remote
  scans in the app (CameraX and ZXing, the camera role's scanner) or pastes; the mirrored proof with
  the label `"remote"`; `REMOTE_PINS` and `HUB_PIN` in the pairing store.
- Frames: `TAKE`, `READ`, `STATUS`, `VISIT`, `VISIT_EDIT`, `ACK`, with `HELLO` at version 2 and the
  version rule (`linkVersion`). `HISTORY`, `PHOTO_GET` and `VISIT_PUSH` wait for C.
- The camera link at version 1, byte for byte, in both directions, as ADR-0010 decisions 4 and 6
  say: every phone from version 2 writes 1 in every camera-link `HELLO`, the Hub or Player's
  phone greeting its camera and an updated camera answering its phone alike, and reads 1 from either
  end. The highest-version rule is the Remote link's only.
- The Remote's Visit screen is today's, fed by `VISIT` instead of `PhotoReader`, with corrections sent
  as `VISIT_EDIT`; with the Hub unreachable it reads on itself (decision 9).
- One camera in A: the Hub's existing camera pin.

**Acceptance (A), on emulators** (`pixel-api36` as Hub, `pixel-api37` as Remote, `urgent-api33` as
the Mounted camera, all on the shared Wi-Fi; `urgent-api26` through the debug address field and
`adb forward`, as in phase G):

- A Remote pairs to the Hub by the pasted text; the Hub is found by NSD on the new service
  type; a 0.5.0 Player's phone (0.5.0's APK, installed from its tag) browsing
  `_dartsscorer._tcp` does not see the Hub.
- A handheld Photo on the Remote is read on the Hub; a capture through the camera is read on the
  Hub; both show their Darts on the Remote; a correction on the Remote shows in the Hub's log as
  a `VISIT_EDIT` at the next revision.
- Mixed versions in both roles, a capture each way, with 0.5.0's APK installed from its tag: a
  0.5.0 camera answers an updated Player's phone and an updated Hub; an updated camera answers a
  0.5.0 Player's phone, which reads its reply as version 1 and never shows *Update Darts Scorer on
  both phones*.
- An unpaired fourth emulator is answered `NOT_PAIRED` by the Hub and cannot `TAKE`.
- The Hub's app stopped: the Remote says *Hub not found* within 10 s, and *Take a Photo* reads
  on the Remote. The camera link's 10 s silence plus its 2 s retry lands at 10 to 12 s, so the
  Remote link declares its Hub lost after 6 s of silence (read at 7.4 s on emulators, 2026-12-10).
- A packet capture of the Hub emulator shows TLS records and no `FF D8 FF`. The capture is
  netsim's (`emulator -netsim-args "--pcap"`): `-tcpdump` sees only the emulator's internet
  interface, not the Wi-Fi the emulators share, so it shows none of the link.

## 3. The paperwork (E)

Merged before B (D6), written for the app as it will be once B to D ship. It was to follow A's
verdict 1; the owner waived the gate on 2026-12-10 (§1), so it follows A's emulator acceptance.

- **`docs/privacy-policy.md`**, re-dated: a section for the two roles (D1's words), saying that the
  phone you choose to keep your Visits on is one of your own phones on your own network, not a server
  on the internet; what it keeps (Visits for good, Photos for D3's time) and how to delete them; the
  three kinds of hop, each between two phones you paired, encrypted, and the Visit records the hub
  and the remote exchange over the same link; Visits in Android's backup and
  Photos never (D10); *Deleting your data* gaining *Delete all Photos* and *Delete Visit*.
- **`docs/play-app-content.md`**, prose only: Data safety's point 1 rewritten for what the app now
  transmits, Photos over the three hops and Visit records (Scores, Darts, dates, cameras) over the
  Remote link in `VISIT`, `VISIT_EDIT`, `VISIT_PUSH` and `HISTORY_PAGE`, both under the same
  end-to-end-encryption exemption; point 2 for Photos kept on the reading phone; point 3 naming the
  database in the backup; *Would change* gaining *a Photo in the backup*, *a pairing to anything but
  the owner's phone* and *a Visit record sent in the clear or to anything but a paired phone*. The
  answer stays *No data collected*, so nothing is re-submitted in the Console.
- **`docs/store-listing.md`**, every language: a line for the history and the second phone; no new
  *PERMISSIONS* line, and the local-network line drops *two*. Translated from English per the
  translator brief, in the same PR.

**Acceptance (E):** read against ADR-0010 decisions 12 to 14; `translation-gate.py origin/main`
passes; the policy live at `https://maksforge.com/darts-scorer/privacy-policy` before B merges.

## 4. The roles, released (B)

The debug section's role switch goes; the role screens of §5 arrive in `main/`, translated into
Polish; `CLAUDE.md`'s layout and stack rows name the roles; `CONTEXT.md`'s entries are already in from
A. The Hub's screen reuses the camera role's shell and `DimTimer`, without a preview.

**Acceptance (B)**, on emulators. Since the gate's waiver (§1) the owner's two phones are not part
of it: R1 to R4 on them are readings taken after B ships (*Readings*, below).

- Every role screen and state of §5 with TalkBack on: each state announced politely without moving
  focus, each failure assertively, focus moved to the new block's heading on *Paired* and
  *Unpaired*, never left on a control that just went.
- The Remote's *Scan the code* asks for `CAMERA` at the tap; denied, the paste field stays and pairs.
- A fresh install, and an update from 0.5.0 with a paired camera, both open as the Player's phone
  with nothing changed but the Settings section's new row.
- The Hub's screen dims after 30 s, the status line moves each minute, a touch brings it back
  (`adb shell dumpsys window`).
- `aab-permissions.py` on a `bundleRelease`: nothing new.

## 5. The screens: the design review

Fable's recommendation, 2026-12-09, taken into this plan as written except where noted. The English
copy is final for B, with D1's words; Polish follows the translator brief, which gains *Remote* =
*pilot* and leaves the Hub's word to the translator (*baza* is the review's suggestion, and E took
it, with its reason in `translator-brief.md` §5).

### The words (D1)

**Hub** and **Remote**, in the UI and in `CONTEXT.md` alike, one concept and one word. *Hub*: the
phone that stays by the Board, reads the Photos and keeps the Visits. *Remote*: the phone you hold,
which only controls the hub. The phone that is both has no role word: it stays the Player's phone, *your
phone*, and a player who never opens the row never meets a role word. `CONTEXT.md` keeps *server* in
the Not column, on the Hub's row too, and *remote camera* is already banned for the Mounted camera,
so *remote* means one thing. The owner took these words on 2026-12-09, and this whole file uses
them.

### Choosing the role

- Settings' section header *Camera* becomes **More phones**. The *Mounted camera* row stays as it
  is. Below it, a second row: **Hub and remote**, subtitled *Not set up* / *This phone is the hub* /
  *Remote for a hub*.
- It opens a screen shaped like today's *Mounted camera* screen, an intro and two choices:
  - *A stronger phone by the Board can do the reading and keep your Visits. The phone you hold
    becomes its remote. Both need the same Wi-Fi.*
  - **Use this phone as the hub**, *It stays by the Board, on a charger*
  - **Use this phone as the remote**, *This is the phone you hold*
- A hub opens straight into the hub screen, as a camera does into its own. **Stop being a hub**
  leaves the role with no confirmation, keeping its pins and its Visits (the camera's precedent).
- A remote is a remote once paired: the row reads *Paired with a hub* and opens the paired block.
  **Unpair** is the only way out; there is no separate *stop being a remote*.
- On a remote, *Add a mounted camera* keeps its row, subtitled *Cameras are added on the hub*, and
  opening it shows that line as the screen's body instead of a QR. A row is never silently disabled.

### Pairing a remote to a hub

On the **hub**, a block on its screen until a remote is paired, reusing *Add a mounted camera*'s QR,
*Copy the code*, *Share the code* and caption:

- *1. On the phone you hold, open Settings, Hub and remote, Use this phone as the remote.*
- *2. Point it at this code.*
- The QR's description: *Pairing code for your remote. Copy or share it as text if you cannot scan it*
- *Waiting for the remote*, then *Remote paired*, announced, with focus to the new block's heading.
- Paired: **Unpair the remote**, confirmed by *Unpair the remote?* / *It will stop controlling this
  hub. To use it again, pair again.*

On the **remote**, an ordinary screen with the app bar, not full screen:

- Title *Pair with the hub*; hint *On the hub: the code is on its screen.*
- **Scan the code** (asks for `CAMERA` at this tap; denied, the existing *Camera not allowed* banner,
  and the field stays). The paste field, *Paste* and *Pair* are there from the start, reusing the
  camera screen's strings, *That is not a pairing code* included.
- Paired: header *Paired hub*, the link chip, **Unpair**, confirmed by *Unpair the hub?* / *This
  phone will read Photos itself again. Visits kept on the hub stay there.*

### The remote's Visit screen

- **The chip**, a polite live region like today's: *Looking for the hub* · *Hub connected, %1$d of
  %2$d cameras* (a plural) · *Hub connected, no camera* · *Hub not found* · *Pair again* · *Update
  Darts Scorer on the hub* / *on the remote* (ADR-0010 decision 6; the review's *on both phones*
  stays only for a version-1 peer). A bare *Connected* no longer says enough once there are two kinds
  of link.
- **The main button**: *Take with the mounted camera*, *Take with the mounted cameras* with more than
  one; *Taking the Photo…* / *Taking the Photos…*; then *Reading the Photo…* as today. Phase G §5's
  focus rules carry over.
- **Fallback is decided per Visit, at the tap**, never mid-Visit. The *Hub not found* hint: *Is the
  hub on the same Wi-Fi, with its screen open? You can still take a Photo with this phone.* The filled
  main button becomes *Take a Photo*, the Picker stays; when the chip returns to connected, the
  mounted button is main again, announced by the chip alone.
- Under the Score of a Visit read in fallback, where *Entered by hand* sits: **Read on this phone. It
  goes to the hub when it is back.** (D4 (a)). It is part of the result's spoken summary, not a live
  region of its own, so TalkBack says it once, with the Score.
- *Pair again*'s hint gets a remote's variant: *Pair again in Settings, Hub and remote.*

### Several cameras on the remote (D)

- Cameras are *Camera 1* to *3*, by pairing order, as the pairing store's `CAMERA_ORDER` list keeps
  it (ADR-0010 decision 4). The main camera is kept apart, in `MAIN_CAMERA`, so choosing it never
  renumbers a camera. The segments list the cameras in pairing order and the check marks only the
  one that counts for this Visit; the remote does not mark the main camera, chosen on the hub.
- Under the Photo, a single-choice segmented row, one segment per camera, each with its total:
  *Camera 1 · 81*, *Camera 2 · 60*. The totals are the point: a disagreement shows without opening
  anything.
- Choosing a segment **shows** that Photo and its reading. The one that scores has a check and the
  state description *counts*. Viewing another shows **Score with this camera**; the corrections
  (drag, keypad) work only on the one that counts, so a Visit has one set of corrections.
- **A switch is announced, never silent.** Choosing a segment says, in a polite live region and
  without moving focus, the shown camera's total and whether it counts: *Showing Camera 2, 60 points.
  Does not count.* / *Showing Camera 1, 81 points. Counts.* *Score with this camera* comes right
  after the segments in focus order and takes no focus when it appears.
- **Corrections on a camera that does not count say why.** The Darts stay focusable and readable,
  but dragging does nothing and the keypad does not open; in their place, under the Photo, a line
  *To correct these Darts, score with this camera first.*, which is also in the shown camera's spoken
  summary, so a TalkBack user hears why the corrections are not there rather than meeting a control
  that does nothing.
- The main camera is chosen on the hub's camera list (*Main camera*, a radio). *Score with this
  camera* changes this Visit only.
- Totals that differ: a polite *The cameras disagree. Check the Photos.*, also in the spoken summary.
- The main camera sent nothing but another did: assertive *Camera 1 sent no Photo. Scored with
  Camera 2.* Another camera missing: its segment reads *Camera 2 · no Photo*, with nothing announced
  beyond the summary.
- Semantics: a `selectableGroup`, each segment described as *Camera 1, 81 points, counts*.

### The hub's screen

Full screen, the camera role's shell without a preview, on the theme's dark surface:

- Heading *Hub*; a polite status line, *Waiting for your remote* / *Remote connected*.
- Camera rows, *Camera 1 · Connected* / *Camera 2 · Not found*, each with the *Main camera* radio and
  its own *Unpair*; **Add a mounted camera** below while fewer than three.
- **Each camera row's controls name their camera.** The accessible names start with the visible
  label and add the camera: *Unpair Camera 2*, *Main camera, Camera 2*, so three rows never read as
  three identical *Unpair*s and a voice-control user can still say the label they see. The *Main
  camera* radios are one single-choice group (a `selectableGroup`) named *Main camera*, each radio's
  state *selected* or *not selected*.
- *Last Visit: 81, 21:14*: the only proof on that phone that it is working.
- *Keep this phone on a charger.* (the camera screen's string) and **Stop being a hub**.
- A *Settings* text button, the way to Settings' *Photos* row on a Hub; Back returns to the hub screen, undimmed.
- It dims after 30 s without a touch to the window's lowest brightness, leaving the status line,
  which shifts each minute; the camera role's code, without its *after the first capture* exception,
  since there is nothing to aim, and paused while a pairing QR or a dialog is open. On the dimmed
  screen, a TalkBack action *Show the hub*.
- **Dimming never strands focus.** When the screen dims, a focused control that the dim hides (a
  *Main camera* radio, an *Unpair*, *Stop being a hub*) hands focus to the status line first; the
  hidden controls then leave the accessibility tree, so neither TalkBack nor a switch or keyboard
  user can land on an invisible control. *Show the hub*, or a touch, brings the controls back and
  returns focus to the control that held it before the dim, if it is still there, else to the
  heading.
- Leaving the screen stops serving; the remote then says *Hub not found*.

### The camera's words

The Mounted camera says *your phone* throughout. The review proposed a pairing payload that names the
role that issued it, so a camera paired to a hub could say *Waiting for the hub*. **Not taken:** it
changes the camera link's payload for wording, and a 0.5.0 camera could not read it (ADR-0010,
decision 4). Taken: the scan hint gains *With a hub: the code is on the hub, Add a mounted camera.*

### History (C)

- A **History** destination beside the Visit tab, on a remote only (D5 (b)); a hub has none of its
  own, and a Player's phone none at all.
- The list, grouped by day: the time, the Score, the Darts in short (*T20 · S20 · S1*), and a tag
  where it applies (*Entered by hand*, *Corrected*, *Read on this phone* while it waits for the hub).
- **Each row is spoken whole**, one content description built from the strings the app already
  speaks a Score with (`score_single`, `score_double`, `score_treble`, `score_bull`, … and
  `visit_points`, as the Visit's summary and the keypad do): *21:14, 81 points: treble 20, single
  20, single 1. Corrected.*, so TalkBack never reads *T twenty, S twenty*.
- The detail: the result view, read-only, with the camera segments; one action, **Delete Visit**
  (*Delete this Visit?* / *Its Photos are deleted too. This cannot be undone.*). A Photo past D3's
  time, or missing after a restore, is a placeholder: *Photo no longer kept*.
- On a remote with no hub: *Your Visits are kept on the hub. Hub not found.*, with §4's hint. Empty:
  *No Visits yet*.
- Settings, on the phone that keeps them: *Photos* with the space they take and D3's time, and
  **Delete all Photos** (*Delete all Photos?* / *Your Visits and their Scores stay.*).

### Left out, from the review

Renaming cameras, a big scoreboard on the hub, scoring by hand on the hub, a heat warning (unless R5
asks), more than one remote, history statistics, search, export or editing, and merging Angles.

## 6. The first database (C)

- **Room at schema version 1**, from `f280ce5`'s `data/`, `ui/wipe/` and `app/schemas/`: the two
  tables of ADR-0010 decision 7, `JournalMode.TRUNCATE`, the launch gate with `container` behind it,
  `schemaBlocksBackgroundWork()` (nothing runs in the background today, so it guards the future),
  `scripts/schema-gate.py` gating again because `HAS_DATABASE` reads true. `DOD.md`'s five points
  apply from this checkpoint's first release: version 1 reaching a track is permanent. The database
  is created only on a phone made a hub, or a remote with a Visit waiting (D4), never on a Player's
  phone (D5 (b)).
- **Writes**: a Visit row when its reading arrives, the Photo file first and its row second through
  `MediaFiles` (with a thumbnail), the corrected Darts on each `VISIT_EDIT` or local correction, at
  the higher revision only.
- **Retention** (D3): at start-up on the reading phone, Photos past the window have their files
  deleted and their paths cleared; the rows stay.
- **The fallback push** (D4): a Visit read on a remote is written to the remote's own database
  marked waiting; on reconnect, `VISIT_PUSH` with its Photo, deleted on the `ACK` with its id.
- **History frames**: `HISTORY`/`HISTORY_PAGE` and `PHOTO_GET`/`PHOTO`, at most 50 rows a page.
- **Backup** (D10): both rule files gain the database and its journal, still include-only;
  `BackupRulesTest` holds each set to exactly the preferences, the locale record and those two.

**Acceptance (C):**

- `DOD.md`'s schema points 1 to 3 on CI; point 4 as `VisitDaoTest` reading rows back; point 5 when a
  version 2 ever comes, not here (version 1 has nothing to upgrade from: R9 reads a 0.5.0 install
  updated to C's build opening as the Player's phone it was, with its pins intact and no database
  created).
- On emulators: 20 Visits through the hub, the remote's history lists them, a Photo opens; the hub
  stopped mid-evening, three Visits read on the remote, the hub back, the three arrive once (killing
  the remote between push and `ACK` included).
- Retention with the clock moved forward (`adb shell date`, on an emulator): the old Photos' files
  gone, their rows and placeholders there.
- R7 on a real phone.

## 7. Several cameras (D)

- Up to three camera pins per hub or Player's phone; *Add a mounted camera* lists them with *Main
  camera* and per-row *Unpair*, hidden at three. Their order lives in `CAMERA_ORDER`, a JSON
  list beside the unordered `CAMERA_PINS` set, built from the set at start-up when missing, and the
  main camera in `MAIN_CAMERA` (ADR-0010 decision 4).
- `TAKE` asks every connected camera at once; the main camera's Photo is read first and sent at once,
  the others follow as updates of the same `VISIT`; a Visit with one Photo is a Visit.
- The segments, the main camera, *Score with this camera* and the fallback to the next camera, as §5.
- Every Photo stored with its Visit, in schema 1's columns: a camera's Photo at `photo.position`
  *Camera n* less one, so each keeps its place however late it arrives, and `visit.scoring` the
  position of the one that scores, moved by a later camera only while the Visit is uncorrected and by
  a `VISIT_EDIT` that names a camera.
- `VISIT`'s camera fields (the main camera, the cameras asked, each Photo's number) and `VISIT_EDIT`'s
  scoring camera follow everything 0.7.0 writes, which a 0.7.0 phone reads and ignores the rest of, so
  `LINK_VERSION` stays 2: a 0.7.0 Hub's `VISIT` reads as its one camera, *Camera 1*, and a 0.7.0
  Remote's edit names no camera.

**Acceptance (D):** three camera emulators and a hub and a remote (`urgent-api33`, `pixel-api36`,
`pixel-api37`, and two more API 33+ images); one camera stopped mid-capture leaves a Visit of two;
the main camera stopped, the next scores and the assertive line is announced. R8's one-camera half,
read on real phones, was to be read before D's `feat:` merged; **the owner waived that on 2026-12-10,
for speed**, as with A's gate (§1), so D merges on these emulator checks and R8 becomes a reading taken
on the released version, a miss against its verdict fixed in a later release. R8's three-camera half
is read only with phones enough for it, and otherwise rests on these emulator checks.

---

## Tests

`PLAN.md` rule 3: each pure function that bounds a safety value, with the direction it fails in.

- **`linkVersion(own, peer, floor)`**: equal versions run; the lower runs when both are at or above
  the floor; below the floor names the phone to update; a version-1 camera on the camera link runs at
  1; a version-1 peer on the Remote link is *update the other*. Beside it, every camera-link `HELLO`
  an updated build writes, a phone's greeting and a camera's reply alike, carries version 1. Fails
  toward testers' cameras going dead on an update.
- **The Remote's pairing proof**: under the wrong token, over swapped fingerprints, over a fingerprint
  other than the session's, with a replayed nonce, or with the camera's label `"pair"`, it is refused.
  Fails toward a stranger's phone controlling a hub or receiving its Photos.
- **The pairing payloads**: a camera code refused by the remote's parser and a remote code by the
  camera's, each named; the shared rules of `phase-G.md`'s payload test hold for both. Fails toward
  pairing the wrong role.
- **The frame bounds** for the new frames: `VISIT` over 16 MiB, `HISTORY_PAGE` over 256 KiB, more
  than three Photos in a `VISIT`, an unknown frame: refused before allocating, the connection closed.
  Fails toward a peer exhausting the hub's memory.
- **The revision order**: a `VISIT_EDIT` at or below the stored revision never overwrites it. Fails
  toward a late frame undoing a correction.
- **The push**: a waiting Visit is deleted only on an `ACK` naming its id; a repeated push is stored
  once. Fails toward losing a Visit, or counting it twice.
- **Retention**: a Photo inside the window is never deleted, a `visit` row never is, and the window
  is read in whole days from the Visit's date, not the file's. Fails toward deleting what the player
  kept.
- **`BackupRulesTest`**: exactly the preferences, the locale record, the database and its journal;
  never `photos/` or `thumbnails/`. Fails toward a Photo leaving the phones.
- **`PairingStoreTest`**: still under `noBackupFilesDir`, with the new keys. Fails toward a restored
  phone coming back as a hub or remote with stale pins. And `CAMERA_ORDER` with `MAIN_CAMERA`:
  unpairing a camera that is not main leaves the main camera where it was, choosing a main camera
  renumbers none, and unpairing the main camera then pairing the same phone again leaves it last and
  not main. Fails toward the main camera changing silently.
- **The local-peer check**, unchanged, now guarding both links.
- **`SchemaGateTest`**, back with the gate, as ADR-0001 asks.

## Documents this phase amends

- **ADR-0001**: an amendment in C, the first table at version 1 and "from 1.0" starting there.
- **ADR-0005**: an amendment in C, the database in the include-only rules with `TRUNCATE` (or the
  agent, under R7's other verdict).
- **ADR-0009**: an amendment in A, the promise widened, the camera link frozen at version 1, up to
  three cameras from D.
- **ADR-0008's 2026-11-22 amendment**: *the player's own phones* now three kinds of hop, in A.
- **`CONTEXT.md`**, with the owner's answers (2026-12-09): D1's two words added, and three entries
  changed. The **Player's phone**: hub and remote in one. The **Mounted camera**: takes a Photo when
  its Hub or Player's phone asks, not only its Player's phone. **Pairing**: a Mounted camera answers
  one Hub or Player's phone, and a Remote pairs to one Hub by a QR shown on the Hub, or its text,
  the reverse of a camera.
- **`phase-1.md` D2**: a dated note in C, the Photo kept for D3's time.
- **`phase-G.md`**: a dated note in D, the second and third camera arriving before phase 2 without a
  merge.
- **The privacy policy, `play-app-content.md` and `store-listing.md`**: E.
- **`CLAUDE.md`**: the opening paragraph's *paired Player's phone*, the stack table's *No database*,
  and the layout's `data/` and `ui/` lines, in B and C; **`README.md`**'s privacy line, in B.
- **`docs/translator-brief.md`**: the two role words in Polish, in E, so B's strings start from them.

## Known gaps, deliberately

- **A hub that is locked or left stops serving.** The remote falls back; D8 chose the screen over a
  service.
- **The reading is the hub's model.** A remote updated to a better model still sees the hub's reading
  until the hub updates too; each Visit records the `versionName` that read it.
- **No cameras in fallback.** A remote without its hub has the handheld path only (*The tempting one*).
- **Client-isolated Wi-Fi** breaks the Remote link as it breaks the camera's; the hotspot answers it.
- **An emulator on a laptop is not a hub** for real phones: it sits behind the host's NAT.
- **History is on one phone.** A lost hub loses its Photos; its Visits come back from Android's
  backup on its next phone (D10).
- **Target SDK 37** owes `ACCESS_LOCAL_NETWORK`'s ask on every role, at pairing (ADR-0009).

## Readings

`PLAN.md` rule 3: filled in as the phase runs, from the device, with the command that read it.

Device state: the phones of D2 on the home Wi-Fi, charging unless the reading is about the battery,
battery saver off; the Redmi's `persist.sys.miui_optimization` read `false` before an install
(`CLAUDE.md`, *Environment notes*); `adb shell svc power stayon usb` only for readings that are not
about the battery or heat, and back off after. Emulators under emulator 37.2.13, never an AVD on a
non-standard port, which is another session's.

| # | Reading | Command | Result |
| --- | --- | --- | --- |
| R1 | Latency (the gate until its waiver, §1), on a debug build of the released version: 30 handheld Photos read on the hub against the same 30 on the remote (the camera leg is R8) | the debug timing line, `adb logcat -s` the link's tag on both phones | |
| R2 | Reliability (the gate until its waiver), on a debug build of the released version: 60 Visits over an hour, failures counted | the same, counted | |
| R3 | The Remote link over the remote's own hotspot, no router: 20 Visits | the same | |
| R4 | Pairing on the real phones: the QR scanned on the remote at arm's length in room light, in how many tries; once by the pasted text with TalkBack on both | by hand, counted | |
| R5 | A hub serving three hours on a charger, a Visit every two minutes: start and end temperature and battery, `PSS` at start and end, the first and last ten readings' median time, the thermal status. **Verdict now:** under 42 °C, `PSS` growth under 50 MB and the last median within 30% of the first → as designed; a slower last median or `SEVERE` → the *hub is hot* line (ADR-0010, decision 11); `PSS` growth over 50 MB → a leak, fixed before D | `adb shell dumpsys battery`, `dumpsys meminfo <id>`, `dumpsys thermalservice`, the timing line | |
| R6 | A hub unplugged for one hour, dimmed, idle but for the Remote's pings. **Verdict now:** under 10% → *Keep this phone on a charger.* stays a recommendation; over → the copy says a charger is needed | `adb shell dumpsys battery` at both ends | |
| R7 | Backup and restore of a hub with 100 Visits: the database opens with every row, the Photos are placeholders; the bytes per Visit, against the 25 MB quota. **Verdict now:** rows intact and five years of 100 Visits three evenings a week under 20 MB → `TRUNCATE` and the static rules; a restore that does not open or loses rows → ADR-0005's agent from `e6409d8`; over 20 MB → the agent with a budget | `adb shell bmgr backupnow <id>`, uninstall, install, `bmgr restore`; the database file's size | |
| R8 | The camera leg moved out of the gate, on a third phone as the Mounted camera: 20 Visits tap to result through the hub, against the same 20 with the remote as a Player's phone, read in the same session; then, with D2's further phones, three cameras on one hub: tap to the main camera's result, and to all three. **Verdict now:** the hub no more than 0.5 s above the Player's phone → as designed; more → the display copy at 1280 px, then the figures to the owner, as the gate's verdict 2 | the timing line | |
| R9 | A 0.5.0 install with a paired camera updated to C's build: role, pins and the camera unchanged, the camera still answering, and no database created (D5 (b)) | by hand, the 0.5.0 APK from its tag first | |
| R10 | Mixed versions on real phones: a 0.5.0 camera with an updated hub, and an updated camera with a 0.5.0 Player's phone | by hand, a capture each way | |
