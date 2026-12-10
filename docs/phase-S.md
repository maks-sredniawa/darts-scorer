# Phase S — A player can choose to send a Photo, with the Darts as they corrected them, to help train the model, and can have it deleted again

Sequence lives in [`PLAN.md`](PLAN.md); the live worklist lives in [`DOD.md`](DOD.md). This phase
needs an ADR of its own, ADR-0011, written in checkpoint A from the owner's answers below, before any
code. It reopens the promise as ADR-0008's 2026-11-22 amendment, ADR-0009 (Context, decisions 3 and
13) and ADR-0010 (decision 13) state it: *the photos never leave the player's own phones*, which
`CLAUDE.md`, `README.md`, `docs/index.md` and the privacy policy repeat. It leans on ADR-0009
decision 12 (the billing library's logging still has no way out) and changes nothing in it. It amends
ADR-0008's *Training data* list and its fence (the 2026-12-09 amendment), and ADR-0005's *A cloud sync
of our own* is not reopened: what is sent is a copy for training, not the player's data kept for them.
[`CONTEXT.md`](../CONTEXT.md) is owed D14's term for a Photo the player sent, and the consent.

**What closing this phase means.** Today no Photo leaves the player's own phones: the only
connections the app makes are the pinned TLS links between phones the player paired, to private
addresses only (ADR-0009 decision 3, `isLocalPeer`). After this phase a player who turns on *Help
train the model* in Settings and accepts its terms can send a Photo taken in the app, with the Darts
and Score as they corrected them, to a store the developer runs; can see what they sent; and can have
any of it deleted from the phone they hold. A player who never turns it on makes no connection beyond
their own network, as today, and scoring is the same either way. The difference a device can be asked
about: **with sharing never turned on, an evening of Visits makes no DNS lookup and no connection to
anything outside the local network; with it on, the only one is to the share endpoint, and only after
a tap on *Send* (R2); a sent Photo arrives with no metadata and its labels intact (R1, R5), and a
delete from the phone removes it from the store at once and from `DARTS_DATA` at the next pull
(R4).**

**This file opens the phase.** The PR that adds it adds the pointer in `PLAN.md`'s paragraph and the
boxes in `DOD.md`. It also says here, first, where `PLAN.md`'s paragraph is already wrong or loose:

- **"Its ADR comes first and settles that `INTERNET` returns for the whole app, including what the
  billing library's usage logging could then send."** Phase G was built first, so that is settled:
  `INTERNET` is declared since phase G's checkpoint C, and billing's only `datatransport` backend is
  excluded (ADR-0009 decision 12, gated by `aab-permissions.py`). Phase S adds only the sharing's own
  part, as the paragraph's own last clause foresaw: the first destination that is **not** a paired
  phone on the local network. ADR-0007 is owed nothing new unless the exclusion moves.
- **"Asked per photo"** stays the rule (D2), and the public site already promises it: `docs/index.md`
  says *"it will ask before each photo"*. A per-evening switch that sends without a tap per Photo is
  therefore not just a design choice but a published promise broken; D2 offers the evening's Photos
  as a list the player picks from instead.
- **"Its ADR … plus a place to receive photos, consent and deletion"**: there is no such place today.
  maksforge.com is a Cloudflare Worker serving static assets (`store-listing.md`, *Privacy policy
  URL*: "an offline app has no server of its own"; `index.md`: "Today there is no backend to send
  anything to"). D1 chooses the place.
- **"The door moved"**: the closed test started 2026-12-09 on 0.5.0, so sharing, its Data safety
  change and its policy change reach testers mid-test, as the paragraph says. Nothing here waits on
  testers' answers (`PLAN.md` rule 1).

**S** for sharing; the letter was reserved in `PLAN.md` from the start.

---

## Decisions for the owner

Nothing below is built until these are answered. Each has a recommendation; the last column is
filled in with the owner's answer and date.

| # | Decision | Options | Recommendation | Owner |
| --- | --- | --- | --- | --- |
| **D1** | **Where a sent Photo goes, and how** | (a) **A Cloudflare Worker and an R2 bucket** on the Cloudflare account that holds the maksforge.com zone: `share.maksforge.com`, one `POST` per Photo, the bucket private and created with the EU jurisdiction; (b) **the share sheet**: the app builds the Photo and a labels file, and the player sends them from their own mail app to `darts-scorer.support@maksforge.com`; (c) a third-party dataset host (a private Hugging Face dataset, Roboflow's upload API); (d) no sharing in 1.0 | **(a)**. It is the only option where consent, deletion and the fence are the app's own: each upload carries its consent version, a per-upload delete token deletes it from the phone, and nothing but the Photo and its labels arrives. (b) looks free of a server but sends the player's name and mail address with every Photo, lands in the owner's Gmail (Google then holds it), caps at 25 MB, cannot be deleted from the app, and is still arguably *collected* in Play's sense, since the app prepares the content for the developer; `play-app-content.md` point 4's reasoning holds for a support mail the player writes, not for a payload the app builds. (c) adds a third party who keeps the Photos under its own terms. (d) is honest but leaves the only lever on the model's main failure, the owner's and players' own boards (`phase-W.md` R4), unpulled. Cost: see §6 | |
| **D2** | **What the player chooses each time** | (a) per Photo only: *Send* on the Visit on screen; (b) per Photo, plus, on a Remote whose Hub keeps a history (phase H's C), a multi-select of the history's Photos sent in one go; (c) an evening switch: every Visit confirmed in the next six hours is sent without a further tap | **(b)**. Each Photo is still picked by the player, so `index.md`'s *"it will ask before each photo"* stays true, and the evening is covered by the history rather than by a switch. (c) is the automatic sending `PLAN.md`'s *Not in this plan* rules out ("without the player choosing to, photo by photo"). Until phase H's C ships, (b) is (a) | |
| **D3** | **Which Photos can be sent** | (a) only Photos taken in the app: *Take a Photo* and a Mounted camera; (b) also Photos picked from the phone's gallery | **(a)**. A picked Photo may be anyone's: downloaded from the web, someone else's picture, or a DeepDarts, dartscribe or Roboflow image, which would put a public set's Photo into training under a second licence, or a DeepDarts test Photo into training. A Photo the app took in the last few minutes is the player's own. A Visit entered by hand (no Board found) can still be sent: those are the failures the model most needs | |
| **D4** | **The licence the player grants** | (a) **a grant to the developer**: non-exclusive, worldwide, royalty-free, to keep, label and use the Photo and its labels to train and test the app's models, and to distribute models trained with it under any licence, CC BY-SA 4.0 included, commercially included; the Photo itself never published; (b) the Photo under CC BY-SA 4.0 (or CC BY 4.0) to everyone; (c) CC0 | **(a)**. The model file is already CC BY-SA 4.0 (ADR-0008, 2026-12-08), so the grant must allow redistribution of a model under share-alike terms, by anyone, for any purpose, with no attribution owed to each player and no non-commercial clause (an NC term would contradict the model's licence). (b) and (c) would let the developer, or anyone, publish Photos of players' homes, which nobody needs and the consent screen would have to warn about. The grant ends for **future** training when the player deletes (D6); a model already released keeps what it learnt, and the consent says so | |
| **D5** | **How long a sent Photo is kept** | until the player deletes it; a fixed term (2 or 5 years); until the model no longer needs it | **Until the player deletes it, and at most five years from upload**; a Photo found unrelated in review (§7) is deleted at review. GDPR's storage limitation wants a term a player can read; five years covers several model generations; a term ends what nobody will ever delete by hand | |
| **D6** | **How a player has it deleted** | (a) in the app: *Photos you sent* in Settings, each with *Delete*, and *Delete all*, through a delete token kept on the phone; and by mail with the Photo's code; (b) by mail only | **(a)**. No account means the phone must hold the proof: a 256-bit token per upload, of which the Worker keeps only the hash. The list lives in DataStore, so Android's backup carries it to the player's next phone (ADR-0005's amendment; the tokens are the player's own, not a Photo). By mail, the code shown beside each Photo is enough to find it; without the code, a Photo cannot be told from another player's, and the policy says so | |
| **D7** | **Labelling a sent Photo with Fable through Anthropic's API** | (a) yes, named in the policy as a service that processes the Photo for the developer; (b) never: the owner's own review and tools on the owner's computer only | **(b)** for 1.0. Sent Photos will be few while the testers are about a dozen, and the owner already reviews every training Photo by hand (ADR-0008, 2026-12-08); the corrected Score and Darts are the start, not a blank. (a) adds a second company to the policy for a gain the volume does not need yet; it can be added later, with the policy changed first and the consent version bumped (§3) | |
| **D8** | **Age** | no check; 16 or over (Poland's age of digital consent under GDPR Art. 8); 18 or over | **18 or over, ticked on the consent screen**, matching *Target audience* (`play-app-content.md`: 18 and over), so the audience answer stays and the Families policy stays out. A tick is not verification; the policy says sent Photos from a minor are deleted when the developer learns of one | |
| **D9** | **When sending fails** (no network, the endpoint down) | (a) say so with *Try again* while the Visit is on screen; nothing is queued; (b) an outbox in `noBackupFilesDir` retried at each app start | **(a)**. ADR-0003's amendment: nothing scheduled. On a single phone the Photo is deleted with the next Visit anyway (`phase-1.md` D2); an outbox would be the first Photo kept past it, for a reason the privacy policy would then have to explain. On a Hub the Photo is in the history for 30 days, so it can be sent later from there | |
| **D10** | **Data safety's answers** | the data types and purposes in §8 | **Photos** and **Other user-generated content** (the corrected Darts and Score), each *collected*, *not shared*, *optional*, *encrypted in transit*, *deletion requestable*, purpose **App functionality**. Purpose is the uncertain one: the Photo improves the scoring the app does, which reads as *App functionality*, but Play's *Analytics* mentions improving features too. Re-read Play's definitions in C and declare both if the text leans that way: over-declaring a purpose is allowed, under-declaring is not | |
| **D11** | **Where the Worker's code lives** | (a) `share/` in this repository, deployed by a manually run workflow; (b) a private repository of its own | **(a)**. The repository is public: a player can read exactly what the endpoint keeps, which is the point. Secrets (the Cloudflare token) stay in repository secrets; nothing in `share/` names a key | |
| **D12** | **The abuse limits** | the numbers in §7; Play Integrity on each upload; none | **§7's limits, no Play Integrity.** Integrity needs a Play services library (closed code, a new Data safety line, and no answer on a phone without Play services, which a spare phone may be), and a determined uploader gets past an app-side key anyway. Unrelated images are stopped by the review before training, not at the door | |
| **D13** | **How a player finds the feature** | (a) a Settings row only, plus the listing and the release note; (b) also a one-time card on the Visit screen, as the tip's | **(a)**. Consent asked for by a card on the main screen is consent nudged; `PLAN.md` rule 4 asks for nothing before the player reaches for the feature. The tempting one: see *What is in* | |
| **D14** | **The words** | the domain term: **Sent Photo**, *shared photo*; the UI verb: *Send*, *Share*; the row: *Help train the model*, *Improve the app* | **Sent Photo** in `CONTEXT.md` and code, **Send** in the UI, row **Help train the model**. *Share* is Android's share sheet, which reads as sending to a friend, and `CONTEXT.md`'s rule is one word everywhere. Not: upload, donate, contribute, share. `PLAN.md`'s paragraph says *shared photo*; it is amended to the term with ADR-0011. Polish words go to the translator brief with it | |
| **D15** | **When the paperwork merges** | before D's feature; with it | **C before D, one release ahead**, as phase G's D6 and phase H's D6: testers are live, the privacy policy is served within about 15 minutes of a merge to `main`, and Play cross-checks the policy with Data safety. The policy says what is coming in words true before and after D ships, as phase H's did | |

The screens of §3 go to a Fable design review before D, with this file, `phase-H.md` §5 and the Visit
and Settings screens as its brief, as phase H's §5 did.

---

## 0. What this phase inherits

- **`INTERNET` is already declared**, for the links between the player's own phones, and what keeps
  them there is code, not the permission's absence: `isLocalPeer` (private, link-local and
  unique-local addresses only, with its test), mutual TLS pinned to Keystore keys, and no URL or DNS
  lookup anywhere in the app (ADR-0009 decisions 3 and 12; `play-app-content.md` Data safety point
  1). Phase S breaks the last of those on purpose: one URL, looked up only when the player taps
  *Send*. So the guard becomes two guards, one per route, each with its own test (§4).
- **Data safety is *No data collected***, resting on Play's end-to-end-encryption exemption for the
  links (`play-app-content.md`). That exemption cannot cover a sent Photo: the developer is the
  recipient and can read it. So the answer moves to *collected* for the first time (§8), for every
  player, whether or not they ever send one, because the form describes the app, not the user.
- **The billing library's logging has no backend** (ADR-0009 decision 12). With a real HTTPS
  connection in the app, the backend exclusion becomes the only thing between billing and a route
  out; `aab-permissions.py`'s `backend:` check stays exactly as it is.
- **`MediaFiles` already strips every Photo** (EXIF, GPS included) and re-encodes it to the `photos`
  kind, 2048 px on the long edge at q85, before it is stored; a Mounted camera's Photo is encoded the
  same way in memory (ADR-0009 decision 6). The bytes the app holds are the bytes it would send, so
  nothing new strips anything: the test in §10 holds the sent bytes to having no APP1 segment.
- **A single phone keeps nothing past the next Visit** (`phase-1.md` D2; phase H's D5 (b)), so on a
  single phone *Send* exists only while the Visit is on screen. **A Hub keeps Photos for 30 days**
  (ADR-0010 decision 7, phase H's D3), and a Remote's display copy is the stored `photos` kind, 2048
  px (ADR-0010 decision 2), so a Remote can send what it shows without a new link frame and without
  `LINK_VERSION` 3.
- **The fence on training data** (ADR-0008, 2026-12-09): `training-batches.toml` lists the
  `phone-captures` days that may train; every other marked Visit is the test set, read and never
  trained or chosen on. Sent Photos are a new source, and they must not open a hole in it (§9).
- **A corrected Dart is not always where the Dart is.** A Dart set on the keypad is drawn at its
  bed's centre; only a dragged or tapped Dart sits where the player put it (`CONTEXT.md`, *Bed*). So a
  sent Photo's Darts are a trustworthy **Score** and an approximate **position**, and they are labels
  to start from, not labels to train on unread (§9).
- **Promises already in public copy**: `index.md` says sharing will be off unless turned on, ask
  before each Photo, score the same either way, and that the policy will say what is sent, where, and
  how to delete it before the feature reaches anyone. `README.md` and `CLAUDE.md` name phase S as the
  one exception. Each of those is a requirement here, not a description.

## What is in, and what is deliberately not

**In:** a Settings row *Help train the model*, off by default, that opens the consent screen; a
*Send* action on the Visit on screen, for a Photo the app took, after the player has looked at the
Darts; on a Remote with a history, a multi-select send from the history (D2); a confirmation sheet
per send showing what goes; the upload to D1's endpoint over HTTPS; *Photos you sent* in Settings,
with each one's code, date and Score, *Delete* and *Delete all*; withdrawing consent, which stops
sending and offers *Delete all*; the endpoint itself (`share/`); `darts-ml pull-shared` and the
fence's rules for Sent Photos; and the paperwork: ADR-0011, `CONTEXT.md`, the privacy policy, Data
safety, the listing, `index.md`, `README.md`, `CLAUDE.md`, `aab-permissions.py`'s `INTERNET` reason.

**Not in, and each with a reason rather than a phase:**

- **Anything sent without a tap**: no evening switch (D2), no queue that sends later (D9), no
  automatic send of a Visit the model got wrong. Each would be a Photo leaving the phone the player
  did not pick at the moment it left.
- **Photos picked from the gallery** (D3): ownership and contamination of public sets.
- **An account, a player ID or an installation ID.** Nothing ties two sent Photos together except,
  for a multi-select send, a random batch ID made for that one send (§9's split). A persistent ID is
  a *Device or other IDs* line in Data safety and a way to profile a player, for no training gain.
- **The phone model, the time of day, the location, the app's language.** None helps training enough
  to be worth a line in the policy. The date (UTC day) is kept, for the split and for retention.
- **Showing a player anything back**: no thank-you count, no leaderboard, nothing unlocked. ADR-0007's
  rule for the tip holds for sending too: a reward makes consent a trade.
- **Publishing the Sent Photos as a dataset** (D4): they show players' homes.
- **Play Integrity or any attestation** (D12).
- **A remote switch the app reads** (feature flags, a "sharing paused" fetch): it would be a
  connection the player did not ask for. The endpoint's kill switch answers the upload itself (§7).

**The tempting one: a card that asks every player to turn sending on.** The tip has one, the model
needs the Photos, and a card would bring more of them than a Settings row ever will. It stays out
(D13). A request from the developer on the main screen, repeated or not, makes the yes something
the player was steered into, Play's *prominent disclosure* rule wants the disclosure to be the
player's own path into the feature, and a later session will reach for it the first time the bucket
looks empty. The listing, the release note and `index.md` are where the request is made.

---

## Checkpoints

| | Checkpoint | Merges | Depends on |
| --- | --- | --- | --- |
| **0** | **This plan**: `phase-S.md`, `PLAN.md`'s pointer, `DOD.md`'s boxes | `docs:` | — |
| **A** | **The ADR and the words**: ADR-0011 from the answers, `CONTEXT.md`'s terms (D14), `PLAN.md`'s paragraph amended | `docs:` | 0, D1 to D15 answered |
| **B** | **The gate**: the endpoint on a staging bucket, the debug build's send behind the debug seam, `darts-ml pull-shared` with the fence's rules; R1, R3, R4, R5 read (§1) | `chore:` (the debug build only); a `docs:` with the verdict | A |
| **C** | **The paperwork**: the privacy policy, `play-app-content.md`'s Data safety, the listing in every language, `index.md`, `README.md`, `CLAUDE.md`, `aab-permissions.py`'s reason; the policy live | `docs:` | B's verdict |
| **D** | **Sending, released**: the Settings row, the consent screen, *Send* and its sheet, *Photos you sent*, the history multi-select if phase H's C has shipped, translated; the production endpoint and bucket; the Console's Data safety submitted with the upload | `feat:` | C live |

**The gate comes before the paperwork** because B's readings can change what C must say: if the
endpoint cannot refuse junk on the free plan, or deleting cannot reach `DARTS_DATA` reliably, the
policy's promises change, and the policy is the part that is served to testers within minutes of a
merge. **C before D** is D15. The multi-select half of D waits for phase H's C (the history); it is
not a checkpoint of its own because it is one screen on a feature already built, and D ships without
it if phase H's C has not landed.

---

## 1. The gate: does a sent Photo arrive whole, refuse junk, and delete everywhere?

### The question, in the form that can be measured

On the owner's phone, from the debug build, over Wi-Fi and over mobile data: **does a Photo sent
through the real path arrive in the staging bucket with no metadata and labels that match the
screen, within 10 s of the tap; does `darts-ml pull-shared` bring it into `DARTS_DATA` byte-identical;
does the endpoint refuse what is not a Photo the app made; and does a delete from the phone remove it
from the bucket at once and from `DARTS_DATA` at the next pull?**

### The apparatus

- **The endpoint, staging**: the Worker of §5 deployed as `darts-scorer-share-staging` on a
  `workers.dev` address, bound to a staging bucket created with the EU jurisdiction, from `share/`.
- **The debug seam**: `ui/visit/DebugShare.kt` in `app/src/debug/`, a *Send (staging)* button on the
  Visit screen that runs the real `share/` client against the staging URL; `src/release/` holds its
  no-op. No consent screen yet: the debug build is the owner's.
- **`darts-ml pull-shared --staging`**: downloads new objects and the deletions list through R2's S3
  API with a read-only token kept outside the repo (as `DARTS_DATA` is), into
  `$DARTS_DATA/shared-staging/`.
- **`curl`** for the refusals, and `exiftool` for the metadata.

### The verdicts, decided now rather than argued about later

1. **All four hold** (R1, R3, R4, R5) → C and D as planned.
2. **The free plan cannot hold a limit §7 needs** (the rate-limit binding unavailable, or CPU over 10
   ms per upload on the JPEG check) → the check moves to what fits (header-only JPEG check, a size cap
   alone) and the review before training carries the rest; the owner is told the paid plan's price,
   read that day, before anything is bought.
3. **A delete does not reach `DARTS_DATA`** (a pull leaves a deleted Photo in place, or training reads
   it) → D waits: the policy cannot promise deletion until it is true, so `pull-shared` and `train`
   are fixed first.
4. **Mobile data fails where Wi-Fi works** (a carrier or ROM blocking the request, a timeout) → the
   sheet says *Send on Wi-Fi*, and D9's *Try again* covers it; not a veto.

### The verdict, taken *(date)*

*(Filled in when B's readings are taken.)*

## 2. What is sent

One upload is one Photo and one labels file, nothing else.

| Part | What | Why |
| --- | --- | --- |
| `photo` | the stored Photo's bytes as `MediaFiles` wrote them: JPEG, `photos` kind, 2048 px long edge, q85, rotation baked in, no metadata | the training input; nothing re-encoded, so it is exactly what the app read |
| `labels.schema` | `1` | the pull refuses an unknown schema |
| `labels.id` | a random UUID made on the phone | the Sent Photo's code, shown in *Photos you sent* |
| `labels.deleteHash` | SHA-256 of a 256-bit random token kept on the phone | delete without an account; the endpoint never holds the token |
| `labels.consent` | the consent version accepted, and that the 18+ box was ticked | which terms this Photo was sent under (§3) |
| `labels.batch` | a random UUID for a multi-select send, absent otherwise | the split groups an evening's Photos (§9) |
| `labels.day` | the UTC date of the send | retention and the split |
| `labels.app` | `versionName`, `versionCode`, the two models' file hashes, the route taken (keypoint or whole-dart second pass, `phase-W.md` §5) | which model read it |
| `labels.source` | `camera`, `mounted` | `phase-W.md` R4: face-on handheld and mounted read differently |
| `labels.board` | the first pass's Calibration points in Photo pixels, or `none` | the Board as the app saw it |
| `labels.read` | the app's reading per Dart: point, bed, Score, confidence, unsure | what the model got wrong is the useful half |
| `labels.darts` | the Darts as confirmed: point, bed, Score, and how each got there: `kept`, `dragged`, `keypad` (drawn at the bed's centre), `tapped`, `added-keypad`, `removed`, `miss` | `keypad` marks a position that is a bed centre, not a Dart (§0) |
| `labels.total` | the Visit's Score, and whether it was entered by hand | a Visit with no Board found still teaches the Board pass |

**Not sent**: the phone's model or Android version, the time of day, the language, any identifier
that outlives the send, the player's name or address, and nothing from other Visits. The endpoint
sees the connection's IP address, as any server does; the Worker uses it for the rate limit (§7)
and stores it nowhere, and the policy says so.

**A Visit is sent as it stands when *Send* is tapped.** A correction made after sending is not sent;
*Send* then reads *Sent* and is disabled for that Visit, so one Visit is one Sent Photo.

## 3. The consent, and the screens

**The rule**: nothing is sent unless consent of the current version is stored, the 18+ box was
ticked with it, the Photo was taken in the app (D3), and the player tapped *Send* on the sheet for
this Photo or this selection. `ShareGate.maySend(...)` is that rule, a pure function with its test
(§10). Consent is stored in DataStore (`share_consent_version`, `share_consent_date`), so it follows
the player to a new phone with Android's backup, as every preference does.

**Turning it on** is *Settings → Help train the model*. The row reads *Off* until consent is given.
Tapping it opens the consent screen; *I agree* turns it on, *Not now* leaves it off. With it on, the
row opens a screen with the switch, *Photos you sent* and *Read the terms again*. Turning the switch
off withdraws consent: no *Send* appears, and a dialog offers *Delete all Photos you sent* (D6).

**A new consent version** (the terms change: a new processor under D7 (a), a longer retention) hides
*Send* until the player reads and accepts the new screen from the row; the app never interrupts a
Visit to ask.

**Sending**: with consent given, the Visit screen shows *Send to help train* below the Score once the
Photo is read, for a Photo taken in the app. Tapping it opens a sheet with the Photo and the line of
what goes and what does not; *Send* uploads, with progress, then *Sent* with the code; a failure says
*Not sent. Check your connection and try again.* with *Try again* (D9). The Visit's own controls are
unchanged and scoring never waits on a send.

**On a Remote with a history** (phase H's C), the history gains *Select*, then *Send N Photos to
help train*, the same sheet listing the count, one batch ID for the selection. Photos picked from the
gallery cannot be selected (D3).

**On a Hub's own screen**: nothing. The Hub holds no controls (ADR-0010); the Remote sends what it
shows, using its own connection.

**Accessibility**: the consent screen is ordinary scrolling text with the tick box and two buttons,
read with TalkBack in D (R6); the box is its own focusable control with its label, and *I agree* is
disabled until it is ticked, with the reason announced.

### The copy, in English

The consent screen, title **Help train the model**:

```text
The model that finds your darts learns from real photos of real boards. You can help it by sending
photos the app took, with the darts as you corrected them.

Off unless you turn it on. Nothing is sent until you tap Send for a photo, and the app scores your
darts the same whether you send or not.

What is sent: the photo, the darts and score as you left them, what the app first read, and the
app's version. The photo has no location or other details from your camera.

What is not sent: your name, your phone's details, where you are, or any of your other photos.

Where it goes: to a store run by the developer of Darts Scorer, in the European Union. Only the
developer sees it. It is used to train and test the models in this app, and is never published.

What you allow: you let the developer use the photos you send to train and test the app's models,
and to release those models under any licence, including CC BY-SA 4.0. You keep the rights to
your photos.

Deleting: Settings, Help train the model, Photos you sent. Delete one or all of them at any time.
Models already released keep what they learnt; deleted photos are not used again. Photos are kept
until you delete them, and for at most five years.

Only the board, please: send a photo only if no person, and nothing private, is in it.

[ ] I am 18 or over.

[Not now]  [I agree]
```

The send sheet, title **Send this photo?**:

```text
The photo, the darts and score as you left them, and the app's version go to the developer to help
train the model. Nothing else is sent. You can delete it later in Settings.

[Cancel]  [Send]
```

The rest: *Send to help train* · *Sending…* · *Sent. Code: {code}* · *Not sent. Check your
connection and try again.* · *Try again* · *Photos you sent* · *Delete* · *Delete all Photos you
sent* · *Deleted* · *Not deleted. Check your connection and try again.* · *Sending is paused. Try
again later.* (the endpoint's kill switch, §7) · *Send {count} photos to help train* (plurals) ·
*Only photos the app took can be sent.*

## 4. The client, and `INTERNET` beyond the local network

- **`share/` package** (app side): `ShareClient` over the platform's `HttpsURLConnection`, no
  library, as the link takes `SSLSocket` (ADR-0009). One constant, `ShareEndpoint.URL`, the only
  URL in the app; the client refuses any other. Multipart `POST /v1/photos`; `DELETE
  /v1/photos/{id}` with the token in a header. Ordinary certificate validation against the system's
  trust store, **no pinning**: Cloudflare rotates its edge certificates, and a pin that breaks
  silently breaks deletion with it.
- **Cleartext off**: a `network_security_config.xml` with `cleartextTrafficPermitted="false"` in its
  base config. `minSdk` 26 permits cleartext by default below API 28. The pinned link uses its own
  `SSLSocket` and `TrustManager`, which the config does not touch; B reads pairing still working on
  API 26 and 36 to prove it.
- **Two routes, two guards.** The link keeps `isLocalPeer` and its test unchanged. The share route
  gets `ShareEndpointTest`: the URL is `https`, its host is exactly the one in ADR-0011, and the
  client throws on any other. The share client is constructed only by `ShareGate` after
  `maySend`/`mayDelete` passes, so no code path reaches the network for sharing without a tap.
- **Permissions**: none new. `INTERNET` and `ACCESS_NETWORK_STATE` are declared already;
  `aab-permissions.py`'s reason for `INTERNET` becomes *"the local links between the player's own
  phones (ADR-0009, ADR-0010), and the share endpoint only when the player sends a Photo
  (ADR-0011)"*. Play's install page already lists full network access since phase G; nothing new
  shows there.
- **The billing logging** stays unable to leave, unchanged; `aab-permissions.py`'s `backend:` check
  is what holds it, and it becomes more important, not less, now that a real HTTPS route exists.

## 5. The endpoint (D1 (a), D11 (a))

- **A Worker, `darts-scorer-share`**, on `share.maksforge.com` (a custom domain on the existing
  zone; maksforge.com's static-assets Worker is not touched), and **an R2 bucket,
  `darts-scorer-sent`**, created with the **EU jurisdiction**, which Cloudflare fixes at creation and
  guarantees for storage (R2 *Data location*, read 2026-12-10). The bucket has no public access and
  no `r2.dev` address.
- **Code in `share/`** of this repository, TypeScript, with its own lockfile and `wrangler.toml`
  naming the bucket and the route, no secret. Deployed by `.github/workflows/share-deploy.yml`, run by
  hand (`workflow_dispatch`) with a token limited to Workers and R2 on that account. Its tests (§10)
  run in CI when `share/` changes.
- **`POST /v1/photos`**: checks §7's limits, writes `photos/{day}/{id}.jpg` and
  `labels/{day}/{id}.json` (the labels with `deleteHash`), answers `201` with the id. Nothing else is
  stored: no IP, no user agent, no headers. Workers' own logs stay off.
- **`DELETE /v1/photos/{id}`**: compares SHA-256 of the presented token with the stored hash, deletes
  both objects, and appends `{id, day deleted}` to `deleted/{month}.json`, the tombstones the pull
  reads (§9). The tombstone holds no Photo and no labels. Answers `204`; an unknown id answers `204`
  too, so the endpoint does not confirm which ids exist.
- **A deletion request by mail** (D6) is done by the owner with `darts-ml shared delete --id <code>`,
  which does the same three steps with the owner's write token.
- **Retention** (D5): `darts-ml shared expire` deletes everything older than five years, with
  tombstones, run with every pull; an R2 lifecycle rule on the bucket at five years and a day backs
  it up in case the owner stops pulling.

## 6. Costs

Cloudflare's prices as listed on 2026-12-10 (R2 and Workers pricing pages; re-read in B):

- **R2 free tier, per month**: 10 GB-month of storage, 1 million Class A operations (writes, lists),
  10 million Class B (reads); egress free. Beyond: 0.0185 USD per GB-month for new subscriptions,
  4.50 USD per million Class A.
- **Workers Free**: 100,000 requests a day, 10 ms CPU per invocation.
- **A Sent Photo** is a 2048 px q85 JPEG, about 0.5 MB, the size ADR-0009's
  *Alternatives* works with (R10 reads the real average), plus a labels file of a few kB: two Class A
  writes on upload, three on a delete. 10 GB holds about **20,000 Sent Photos** before a cent is
  owed; 100 GB would cost about 1.67 USD a month. The pull's reads are Class B and egress is free.
- **What costs money first** is not storage but the CPU limit, if the JPEG check needs more than 10
  ms (B's verdict 2), and R2's need for a payment method on the account to enable it at all, even
  inside the free tier, which B confirms when the bucket is created. Cloudflare has no hard spending
  cap; a billing notification at 1 USD is set in B, and §7's global cap bounds the worst case.
- **The owner's time** is the real cost: reviewing and labelling Sent Photos (§9). That is the reason
  D7 is (b) only while volumes are small.

## 7. Abuse: someone sending what is not a Board

The app only offers *Send* for Photos it took, but the endpoint is public and its protocol is in a
public repository, so anything can be posted to it. The limits, in the Worker, before anything is
written:

- **Size**: the body at most 3 MB, the photo part at most 2.5 MB; anything larger is refused before
  it is read in full.
- **Shape**: the photo starts with a JPEG SOI and its first SOF gives a long edge of exactly 2048 or
  less with the other edge at most 2048, as `MediaFiles` writes; it carries no APP1 (EXIF/XMP)
  segment; the labels parse as schema 1 with only the fields of §2, each in range.
- **Rate**: per IP, 20 uploads an hour (Workers' rate-limiting binding); globally, 1,000 uploads a
  day, past which the endpoint answers `503` and the app says *Sending is paused*. The global cap is
  also the cost ceiling.
- **Kill switch**: a Worker variable that makes every `POST` answer `503`, flipped from the dashboard
  without a deploy. Deletes always work.
- **Quarantine by default**: nothing in the bucket is served anywhere. A Sent Photo is seen only by
  the owner, on the owner's computer, after `pull-shared`.
- **Review before training**: `darts-ml shared review` shows each new Sent Photo beside its labels;
  the owner marks it `board`, `no-board` (a real Board too dark or cut off, kept as a hard negative)
  or `unrelated`. `unrelated` deletes it from the bucket and `DARTS_DATA` at once, with a tombstone.
  Nothing unreviewed reaches a training manifest (§9).
- **Illegal content**: an image that is illegal to hold is deleted from both places and reported as
  the law requires; the policy's *Contact* is where a complaint is sent. The bucket being private and
  never served keeps the endpoint from being a way to distribute anything.
- **Not done**: Play Integrity (D12), CAPTCHAs, app-embedded keys. A key in an app is public the day
  the app is.

## 8. The paperwork (C)

**The privacy policy** (`docs/privacy-policy.md`), re-dated:

- *The app collects nothing* becomes *What the app sends, and when*: the app never connects to a
  server **unless you send a photo to help train the model**; the rest of that section stands.
- A new section, **Photos you send to help train the model**: off unless turned on; each Photo sent
  only by a tap; what is sent and not sent (§2), the IP address seen and not stored; where it goes
  (a store run by the developer on Cloudflare, in the EU; Cloudflare processes it for the developer);
  who sees it (the developer only; no other company under D7 (b)); what it is used for and the
  licence granted (D4); the lawful basis (your consent, which you can withdraw); how long (D5); age
  (D8); how to delete (D6), by the app or by mail with the code; and that already released models
  are not recalled.
- *What the app can access* gains the internet line: used only to send a photo you chose, to the
  developer's store, and to delete one.
- *Deleting your data* gains *Photos you sent*.
- *Children* stays, and says that a Sent Photo known to come from a minor is deleted.
- The developer's name and the support address stay the controller's contact (GDPR Art. 13); the
  policy names Poland's supervisory authority, UODO, as where a complaint can go.

**Data safety** (`play-app-content.md` and the Console), for D10:

- *Does your app collect or share any of the required user data types?* **Yes**.
- *Is all of the user data collected by your app encrypted in transit?* **Yes** (HTTPS, and the
  links' TLS).
- *Do you provide a way for users to request that their data is deleted?* **Yes** (in the app, and by
  mail).
- **Photos and videos → Photos**: collected; not shared (Cloudflare is a service provider, which
  Play's definition of *shared* excepts); optional; purpose App functionality (D10).
- **App activity → Other user-generated content**: the corrected Darts and Score, the same answers.
- Points 1 to 6 of the existing reasoning stay for the links, the backup, the support mail and the
  tip; a new point 7 records the sending, and *Would change* gains: a Sent Photo sent without a tap,
  a field outside §2, a second processor (D7 (a)), and any Photo published.
- The form changes for every player the day D's upload is sent for review, with the upload, in
  *Publishing overview*; the Console's answer and this file move in the same commit as the policy
  (`play-app-content.md`'s first rule).
- Play's **prominent disclosure** for user data the user might not expect: the consent screen of §3
  is it (in-app, before collection, describing the data and its use, needing an affirmative tap); it
  is recorded in `play-app-content.md` with the copy.

**Content rating**: unchanged; re-read, not re-answered. A Sent Photo goes to the developer, not to
another user, so *users interact or exchange content* stays No (`play-app-content.md`, *Content
rating*, *Would change*), and nothing a player sends is shown to anyone.

**Target audience**: stays **18 and over** (D8), and the consent's tick says so. Lowering it would
now also bring a minor's consent under GDPR Art. 8.

**The listing** (`store-listing.md`, every language): the *FREE, AND YOUR PHOTOS STAY ON YOUR OWN
PHONES* block keeps its heading and gains one sentence (*"If you choose, you can send a photo to help
train the model; nothing is sent unless you tap Send."*); *PERMISSIONS* gains *"The internet, only
when you send a photo to help train the model, or delete one."*; *HOW IT WORKS* gains a bullet. The
*Privacy policy URL* row's *an offline app has no server of its own* becomes true of the app's
scoring and is reworded. Character counts are kept.

**`index.md`**: *Coming in version 1.0* becomes the feature as built, with the promises it made kept
word for word; *Your photos stay on your phone by default* loses *Today there is no backend*.
**`README.md`** and **`CLAUDE.md`**'s opening: *the one exception is planned for 1.0* becomes the
exception as built, with ADR-0011; `CLAUDE.md`'s stack table gains the `share/` row (the client and
the Worker) and *On-device storage only … No backend* becomes *no backend except the share endpoint*.

**`aab-permissions.py`**: the `INTERNET` reason (§4). Nothing new expected or forbidden.

## 9. Bringing Sent Photos into `DARTS_DATA`, inside the fence

- **`darts-ml pull-shared`** downloads new objects into `$DARTS_DATA/shared/{day}/{id}.jpg` and
  `.json`, and before anything else applies every tombstone: a deleted id's files are removed from
  `shared/`, from any label or manifest that names it, and its id is added to
  `$DARTS_DATA/shared/deleted.txt`. A Sent Photo is a new source, `shared`, beside `phone-captures`,
  `dartscribe`, the Roboflow sets and DeepDarts.
- **Training refuses a Sent Photo that is unreviewed, `unrelated`, or tombstoned**, and every step
  that reads the training manifest runs the tombstone sync first, refusing to start if it cannot
  reach the bucket. A deletion therefore reaches the next training run whatever the owner remembers.
- **The fence stays shut.** The marked Visits' test set is the owner's `phone-captures` days not in
  `training-batches.toml` (ADR-0008, 2026-12-09). A Sent Photo is never part of it and is never read
  by `evaluate-marked`. **The owner's own Sent Photos** would be a back door into it: any Sent Photo
  within 8 bits of pHash of a `phone-captures` Photo, the same test ADR-0008 uses against DeepDarts,
  is dropped as the owner's and not imported. Each Sent Photo is also hashed against DeepDarts',
  dartscribe's and the Roboflow sets' Photos, as each public set was (ADR-0008), and a match is
  dropped.
- **A held-out share of Sent Photos**: batches (a multi-select send) and single sends are split by a
  hash of their batch or id: one in five is **Sent held-out**, read beside each candidate and never
  trained or chosen on, so the first figure on players' own boards is not read on Photos the model
  trained on. A batch never straddles the split, as a Capture session never does.
- **Labels**: the sent Darts start the label; `keypad` positions are bed centres and are re-placed by
  hand (§0). The owner's review in `darts-ml review` places each Entry and Rear point, with the sent
  Score as a check that flags a point landing in another bed. D7 decides whether Fable may pre-place
  them; under (b) it may not.
- **Licence in the manifest**: each Sent Photo's `config.json` line records its consent version, so
  a run can say which terms its Photos came under; a consent version the ADR has not allowed for
  training is refused.
- **`ml/README.md`'s licence table** gains *Sent Photos*: the D4 grant, no attribution owed, never
  published.

## 10. Tests

`PLAN.md` rule 3's second clause: a pure function that bounds what this phase exists to bound gets
its test here.

| Test | Holds | Fails in the direction of |
| --- | --- | --- |
| `ShareGateTest` | `maySend` is true only with the current consent version, the 18+ tick, a Photo taken in the app and a tap token for this Photo; false for a picked Photo, an older consent, consent withdrawn | a Photo sent without consent, or one the player did not pick |
| `SharePayloadTest` | the labels carry exactly §2's fields, no others (an allowlist, not a denylist); the photo bytes have no APP1 segment, read from a Photo that had GPS EXIF before `MediaFiles` | a field or metadata leaving that the policy does not name |
| `ShareEndpointTest` | the one URL is `https` on ADR-0011's host; the client refuses another | a second destination appearing |
| `ShareReceiptsTest` | *Photos you sent* survives a write and a read of the DataStore key, and a delete removes its entry only on the endpoint's `204` | a player losing the way to delete |
| `isLocalPeer`'s test (phase G) | unchanged | the link reaching a non-local peer |
| `BackupRulesTest` (phase 0) | unchanged: the receipts are a DataStore key, so already inside the include; no photo directory is | a Sent Photo's copy in the backup |
| `share/` (Worker), `node --test` | §7's refusals: size, a PNG, an APP1 segment, an unknown field, a bad schema; the delete's hash check; the tombstone written; nothing stored beyond the two objects | junk accepted, or a delete by someone without the token |
| `ml/` `test_shared.py` | a tombstoned id leaves every manifest; an unreviewed Sent Photo is refused by training; a pHash match to `phone-captures` is dropped; a batch never straddles the split | a deleted Photo trained on, or the fence opened |

## Documents this phase amends

- **ADR-0011** (new, checkpoint A): the endpoint, the consent, what is sent, retention, deletion,
  the licence grant, the two routes' guards, and the Data safety answer.
- **ADR-0008**: *Training data* gains Sent Photos; the 2026-12-09 fence gains §9's rules; the
  Context's *never leave the player's own phones* gains *unless the player sends one*.
- **ADR-0009**: decision 13's *Data safety stays No data collected* and the Context's *there is no
  server* get a dated pointer to ADR-0011; decision 3's *the app makes no DNS lookup and holds no URL*
  becomes true of the link only.
- **ADR-0010**: decision 13, the same pointer.
- **ADR-0005**: none; its *A cloud sync of our own* alternative still holds, since a Sent Photo is not
  the player's data kept for them.
- **`CONTEXT.md`**: **Sent Photo** and **consent** (D14), with *share*, *upload*, *donate* in the Not
  column; `docs/translator-brief.md` gains their Polish.
- **`PLAN.md`**: the paragraph's *shared photo* and its `INTERNET` sentence (above), and *Not in this
  plan*'s first bullet, which says *photo by photo*, kept as it is.
- **The privacy policy, `play-app-content.md`, `store-listing.md`, `index.md`, `README.md`,
  `CLAUDE.md`, `aab-permissions.py`, `ml/README.md`**: §8 and §9.
- **`ui/support/`**: nothing; it is android-starter's.

## Known gaps, deliberately

- **A released model is not recalled when a Photo is deleted.** Retraining every model on every
  deletion would cost more than the deletion protects; the consent and policy say it, and the
  Photo is not used again.
- **Cloudflare sees each sender's IP address** in transit. The Worker stores none and Workers logs
  stay off, but the policy says Cloudflare processes the request; avoiding it would mean the owner
  running a server, which is worse on every other count.
- **A lost phone without Android's backup loses its delete tokens**, and a mail without the code
  cannot be matched to a Photo. The five-year limit (D5) is the backstop.
- **The 18+ tick and *only the board* are the player's word.** The review (§7) is the check that
  exists; there is no verification of age or of the room.
- **Sent labels are approximate where the keypad was used**, and every Sent Photo costs the owner a
  review. Volume will be small, and the owner's own Mounted camera Photos remain the main data
  (`phase-W.md`).
- **No way to send on a phone that only picks Photos** (D3): a player whose camera app is missing
  cannot contribute. Accepted against the contamination risk.

## Readings

`PLAN.md` rule 3: filled in as the phase runs, from the device, with the command that read it.

The owner's phone needs mobile data on and Wi-Fi off for R1's second half; R2 runs on an emulator
started with `-tcpdump`, since a phone cannot capture its own DNS without root.

| # | Reading | Command | Result |
| --- | --- | --- | --- |
| R1 | A Photo sent from the debug build arrives within 10 s of the tap, on Wi-Fi and on mobile data, its labels matching the screen | the staging send; `darts-ml pull-shared --staging`; compare with the screen | |
| R2 | With sharing never turned on, an evening of 20 Visits makes no DNS query and no connection beyond the local network; with it on and one Photo sent, the only external host is the share endpoint, and only after the tap | `emulator -avd <avd> -tcpdump s.pcap`, then `tshark -r s.pcap -Y 'dns or tcp.flags.syn==1' -T fields -e ip.dst -e dns.qry.name` | |
| R3 | The endpoint refuses a PNG, a 5 MB JPEG, a JPEG with EXIF, a labels file with an extra field, the 21st upload in an hour from one IP, and every `POST` with the kill switch on | `curl --form-string` cases in `share/README.md` | |
| R4 | A delete from the phone removes both objects at once, and the next pull removes the local copy and a training run refuses the id | the debug *Delete*; `wrangler r2 object get … --jurisdiction eu`; `darts-ml pull-shared --staging`; `darts-ml train --dry-run` | |
| R5 | The object in the bucket has no metadata, from a Photo taken with location on | `exiftool -a -G1 <object>.jpg` | |
| R6 | The consent screen and the send sheet with TalkBack on: every line read, the tick box announced, *I agree* disabled until ticked | the release-shaped build, on the owner's phone | |
| R7 | The privacy policy is live, re-dated, before D merges | `curl -s https://maksforge.com/darts-scorer/privacy-policy \| grep 'Last updated'` | |
| R8 | The Console's Data safety matches `play-app-content.md`, sent with D's upload | the Console, read back | |
| R9 | The tip still works on the first build carrying the share client: prices and the purchase sheet | the internal-track build | |
| R10 | A month after D: the bucket's size and operations against the free tier, and how many Sent Photos arrived, `unrelated` included | the R2 dashboard; `darts-ml shared review --stats` | |
