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
delete from the phone removes it from the store once the player leaves the screen, and from `DARTS_DATA` at the next pull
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

**Answered 2026-12-10: every recommendation taken.** The last column records each answer;
ADR-0011 is written from them in checkpoint A.

| # | Decision | Options | Recommendation | Owner |
| --- | --- | --- | --- | --- |
| **D1** | **Where a sent Photo goes, and how** | (a) **A Cloudflare Worker and an R2 bucket** on the Cloudflare account that holds the maksforge.com zone: `share.maksforge.com`, one `POST` per Photo, the bucket private and created with the EU jurisdiction; (b) **the share sheet**: the app builds the Photo and a labels file, and the player sends them from their own mail app to `darts-scorer.support@maksforge.com`; (c) a third-party dataset host (a private Hugging Face dataset, Roboflow's upload API); (d) no sharing in 1.0 | **(a)**. It is the only option where consent, deletion and the fence are the app's own: each upload carries its consent version, a per-upload delete token deletes it from the phone, and nothing but the Photo and its labels arrives. (b) looks free of a server but sends the player's name and mail address with every Photo, lands in the owner's Gmail (Google then holds it), caps at 25 MB, cannot be deleted from the app, and is still arguably *collected* in Play's sense, since the app prepares the content for the developer; `play-app-content.md` point 4's reasoning holds for a support mail the player writes, not for a payload the app builds. (c) adds a third party who keeps the Photos under its own terms. (d) is honest but leaves the only lever on the model's main failure, the owner's and players' own boards (`phase-W.md` R4), unpulled. Cost: see §6 | As recommended: (a), a Worker and an R2 bucket at `share.maksforge.com` |
| **D2** | **What the player chooses each time** | (a) per Photo only: *Send* on the Visit on screen; (b) per Photo, plus, on a Remote whose Hub keeps a history (phase H's C), a multi-select of the history's Photos sent in one go; (c) an evening switch: every Visit confirmed in the next six hours is sent without a further tap | **(b)**. Each Photo is still picked by the player, so `index.md`'s *"it will ask before each photo"* stays true, and the evening is covered by the history rather than by a switch. (c) is the automatic sending `PLAN.md`'s *Not in this plan* rules out ("without the player choosing to, photo by photo"). Until phase H's C ships, (b) is (a). **Its real price on a Remote** (§0): `VISIT` gains the Calibration points, the model file hashes and the route, `READ` and the `photo` table gain whether a handheld Photo was taken or picked, so the Remote link moves to version 3 under ADR-0010 decision 6's rule and the Hub's database to schema version 2 with a tested migration under ADR-0001's rules. The `VISIT` half is owed by (a) on a Remote too; the `photo` column is (b)'s alone. The narrower (b), Mounted camera Photos only from the history, would drop the column and the migration but not the version 3 | As recommended: (b), per Photo, plus a Remote's multi-select from the history |
| **D3** | **Which Photos can be sent** | (a) only Photos taken in the app: *Take a Photo* and a Mounted camera; (b) also Photos picked from the phone's gallery | **(a)**. A picked Photo may be anyone's: downloaded from the web, someone else's picture, or a DeepDarts, dartscribe or Roboflow image, which would put a public set's Photo into training under a second licence, or a DeepDarts test Photo into training. A Photo the app took in the last few minutes is the player's own. A Visit entered by hand (no Board found) can still be sent: those are the failures the model most needs | As recommended: (a), only Photos taken in the app |
| **D4** | **The licence the player grants** | (a) **a grant to the developer**: non-exclusive, worldwide, royalty-free, to keep, label and use the Photo and its labels to train and test the app's models, and to distribute models trained with it under any licence, CC BY-SA 4.0 included, commercially included; the Photo itself never published; (b) the Photo under CC BY-SA 4.0 (or CC BY 4.0) to everyone; (c) CC0 | **(a)**. The model file is already CC BY-SA 4.0 (ADR-0008, 2026-12-08), so the grant must allow redistribution of a model under share-alike terms, by anyone, for any purpose, with no attribution owed to each player and no non-commercial clause (an NC term would contradict the model's licence). (b) and (c) would let the developer, or anyone, publish Photos of players' homes, which nobody needs and the consent screen would have to warn about. The grant ends for **future** training when the player deletes (D6); a model already released keeps what it learnt, and the consent says so | As recommended: (a), a grant to the developer |
| **D5** | **How long a sent Photo is kept** | until the player deletes it; a fixed term (2 or 5 years); until the model no longer needs it | **Until the player deletes it, and at most five years from upload**. *Until the player deletes it* means gone from the bucket by the `204`, or, for a Photo whose upload was still in flight, by the end of that upload's request: the Worker orders its writes so that a `DELETE` and an upload racing it always leave nothing (§5, *The race*), and the tombstone sync is only the backstop for a request that died between its steps (§9); a Photo found unrelated in review (§7) is deleted at review. GDPR's storage limitation wants a term a player can read; five years covers several model generations; a term ends what nobody will ever delete by hand | As recommended: until the player deletes it, at most five years |
| **D6** | **How a player has it deleted** | (a) in the app: the *Help train the model* screen's *Photos you sent*, each row with *Delete*, and *Delete all Photos you sent*, through a delete token kept on the phone; and by mail with the Photo's code; (b) by mail only | **(a)**. No account means the phone must hold the proof: a 256-bit token per upload, of which the Worker keeps only the hash. The list lives in DataStore, so Android's backup carries it to the player's next phone (ADR-0005's amendment; the tokens are the player's own, not a Photo). By mail, the code shown on each row is enough to find it; without the code, a Photo cannot be told from another player's, and the policy says so. **One row's *Delete* takes one tap and can be undone; *Delete all* takes one confirmation** (§3). A delete is final once sent (§2: *Send for training* never returns for that Visit), so a mis-tap must be reversible (WCAG 3.3.4): the tap turns the row, or the result's slot (D16), into *Deleted · Undo*, and the `DELETE` is sent only when the player leaves that screen or the next Visit starts, **never on a timer** (2.2.1), so the Undo stays as long as the player is looking at it. *Undo* restores the row as it was. A mistaken *Delete all* would lose a whole list's codes at once, so it is confirmed instead and sent at once | As recommended: (a), in the app and by mail |
| **D7** | **Labelling a sent Photo with Fable through Anthropic's API** | (a) yes, named in the policy as a service that processes the Photo for the developer; (b) never: the owner's own review and tools on the owner's computer only | **(b)** for 1.0. Sent Photos will be few while the testers are about a dozen, and the owner already reviews every training Photo by hand (ADR-0008, 2026-12-08); the corrected Score and Darts are the start, not a blank. (a) adds a second company to the policy for a gain the volume does not need yet; it can be added later, with the policy changed first and the consent version bumped (§3) | As recommended: (b), never, for 1.0 |
| **D8** | **Age** | no check; 16 or over (Poland's age of digital consent under GDPR Art. 8); 18 or over | **18 or over, ticked on the consent screen**, matching *Target audience* (`play-app-content.md`: 18 and over), so the audience answer stays and the Families policy stays out. A tick is not verification; the policy says sent Photos from a minor are deleted when the developer learns of one | As recommended: 18 or over, ticked |
| **D9** | **When sending fails** (no network, the endpoint down) | (a) say so with *Try again* while the Visit is on screen; nothing is queued; (b) an outbox in `noBackupFilesDir` retried at each app start | **(a)**. ADR-0003's amendment: nothing scheduled. On a single phone the Photo is deleted with the next Visit anyway (`phase-1.md` D2); an outbox would be the first Photo kept past it, for a reason the privacy policy would then have to explain. On a Hub the Photo is in the history for 30 days, so it can be sent later from there. One thing is kept before the request rather than after it: the receipt (id and token), so a Photo that arrived while the answer was lost can still be deleted (§3, *The states*) | As recommended: (a), *Try again* while on screen, nothing queued |
| **D10** | **Data safety's answers** | the data types and purposes in §8 | **Photos** and **Other user-generated content** (the corrected Darts and Score), each *collected*, *not shared*, *optional*, *encrypted in transit*, *deletion requestable*, purpose **App functionality**. Purpose is the uncertain one: the Photo improves the scoring the app does, which reads as *App functionality*, but Play's *Analytics* mentions improving features too. Re-read Play's definitions in C and declare both if the text leans that way: over-declaring a purpose is allowed, under-declaring is not | As recommended: Photos and Other user-generated content, App functionality, both purposes if Play's text leans that way |
| **D11** | **Where the Worker's code lives** | (a) `share/` in this repository, deployed by a manually run workflow; (b) a private repository of its own | **(a)**. The repository is public: a player can read exactly what the endpoint keeps, which is the point. Secrets (the Cloudflare token) stay in repository secrets; nothing in `share/` names a key | As recommended: (a), `share/` in this repository |
| **D12** | **The abuse limits** | the numbers in §7; Play Integrity on each upload; none | **§7's limits, no Play Integrity.** Integrity needs a Play services library (closed code, a new Data safety line, and no answer on a phone without Play services, which a spare phone may be), and a determined uploader gets past an app-side key anyway. Unrelated images are stopped by the review before training, not at the door | As recommended: §7's limits, no Play Integrity |
| **D13** | **How a player finds the feature** | (a) a Settings row only, plus the listing and the release note; (b) also a one-time card on the Visit screen, as the tip's | **(a)**, the row in Settings' *Data* section above *Restore default settings*, with no badge (§3). Consent asked for by a card on the main screen is consent nudged; `PLAN.md` rule 4 asks for nothing before the player reaches for the feature. The tempting one: see *What is in* | As recommended: (a), a Settings row only |
| **D14** | **The words** | the domain term: **Sent Photo**, *shared photo*; the UI verb: *Send*, *Share*; the row: *Help train the model*, *Improve the app*; the action on a Visit: *Send for training*, *Send to help train* | **Sent Photo** in `CONTEXT.md` and code, **Send** in the UI, row and consent title **Help train the model**, the action on a Visit **Send for training** (Fable: no *Help* in the per-Visit label, §3). *Share* is Android's share sheet, which reads as sending to a friend, and `CONTEXT.md`'s rule is one word everywhere. Not: upload, donate, contribute, share, *terms of service*, and thank-you words; the screens say *the terms*. Photo, Dart, Score, Board and Visit are capitalised in every new string, as `strings.xml` already does. `PLAN.md`'s paragraph says *shared photo*; it is amended to the term with ADR-0011, and `index.md`'s *share* moves to *send* in C. Polish words go to the translator brief with it | As recommended: *Sent Photo*, *Send*, *Help train the model*, *Send for training* |
| **D15** | **When the paperwork merges** | before D's feature; with it | **C before D, one release ahead**, as phase G's D6 and phase H's D6: testers are live, the privacy policy is served within about 15 minutes of a merge to `main`, and Play cross-checks the policy with Data safety. The policy says what is coming in words true before and after D ships, as phase H's did | As recommended: C before D, one release ahead |
| **D16** | **A *Delete* on the result just sent** | (a) *Sent, with Score {n}* carries a *Delete*, the same `DELETE` as the list's; (b) deleting only from *Photos you sent* | **(a)** (Fable's open point 1). It is the one moment a player sees the Photo they are deleting: on a single phone the list cannot show a picture, since the Photo is gone with the next Visit. After it the slot reads *Deleted · Undo* until the player leaves the Visit or the next one starts (D6), and once the `DELETE` is sent *Send for training* does not come back for that Visit | As recommended: (a), a *Delete* on the result |
| **D17** | **Naming Cloudflare and the IP address on the consent screen** | (a) the consent names Cloudflare as the storage and says the internet address is seen and not kept; (b) both in the policy only | **(a)** (Fable's open point 2). Both are in the policy anyway (§8); leaving them off the screen the player agrees on makes *Only the developer looks at it* read as more than it is | As recommended: (a), both on the consent screen |
| **D18** | **A Visit with no Board found and no Score entered** | (a) cannot be sent; (b) can be sent with no labels but the Photo | **(a)** (Fable's open point 3). *Send for training* appears once a Score is shown, read or entered by hand (D3 keeps the hand-entered ones); a Photo with nothing confirmed teaches nothing a label could check, and is the likeliest to be of something that is not a Board | As recommended: (a), cannot be sent |

The screens of §3 are Fable's design review of 2026-12-10, briefed with this file, `phase-H.md` §5
and the Visit and Settings screens, as phase H's §5 was; D16 to D18 are its open points.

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
  px (ADR-0010 decision 2), so the Photo's bytes are already on the Remote. **Its labels are not.**
  `VISIT` carries the Darts and the Hub's `versionName`, but no Calibration points, no model file
  hashes and no route; `READ` and the `photo` table record *camera or handheld* but not whether a
  handheld Photo was taken or picked, so D3 cannot be enforced on the history; and nothing records
  which Visits were sent. Sending from a Remote therefore needs `VISIT` to gain the Calibration
  points, hashes and route, and `READ` the taken-or-picked flag: the Remote link's version 3, under
  ADR-0010 decision 6's rule (a connection that runs at 2 offers no *Send for training*). The
  history's multi-select (D2 (b)) also needs that flag stored: the `photo` table's new column, schema
  version 2 with a tested migration under ADR-0001's rules (rows from before it read as *picked* and
  cannot be selected). The sent state needs no column: the receipt (§3) records the Visit id, and the
  Remote that sent it marks the Visit sent.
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
*Send for training* action on the Visit on screen, for a Photo the app took, after the player has
looked at the Darts; on a Remote with a history, a multi-select send from the history (D2), up to 10
Photos at a time; a confirmation sheet per send showing the whole Photo that goes; the upload to D1's
endpoint over HTTPS; a *Delete* on the result just sent (D16); one *Help train the model* screen with
the switch and *Photos you sent*, each row's date, Score and code, *Delete* and *Delete all*;
withdrawing consent, which stops sending and offers *Delete all*; the endpoint itself (`share/`);
`darts-ml pull-shared` and the
fence's rules for Sent Photos; and the paperwork: ADR-0011, `CONTEXT.md`, the privacy policy, Data
safety, the listing, `index.md`, `README.md`, `CLAUDE.md`, `aab-permissions.py`'s `INTERNET` reason.

**Not in, and each with a reason rather than a phase:**

- **Anything sent without a tap**: no evening switch (D2), no queue that sends later (D9), no
  automatic send of a Visit the model got wrong. Each would be a Photo leaving the phone the player
  did not pick at the moment it left.
- **Photos picked from the gallery** (D3): ownership and contamination of public sets.
- **An account, a player ID or an installation ID.** Nothing ties two sent Photos together except,
  for a multi-select send, a random batch ID made for that one send; §9's split groups the rest by
  what the Photos show, at pull time. A persistent ID is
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
| **A** | **The ADR and the words**: ADR-0011 from the answers, `CONTEXT.md`'s terms (D14), `PLAN.md`'s paragraph amended | `docs:` | 0, D1 to D18 answered |
| **B** | **The gate**: the endpoint on a staging bucket, the debug build's send behind the debug seam, `darts-ml pull-shared` with the fence's rules; R1, R3, R4, R5 read (§1) | `chore:` (the debug build only); a `docs:` with the verdict | A |
| **C** | **The paperwork**: the privacy policy, `play-app-content.md`'s Data safety and production-access answers, the listing in every language, `index.md`, `README.md`, `CLAUDE.md`, `docs/_config.yml`'s comment, `RELEASING.md`, `aab-permissions.py`'s reason; the policy live | `docs:` | B's verdict |
| **D** | **Sending, released**, built to §3's design review and read against its *Accessibility* brief (R6): the Settings row, the consent screen, *Send for training* and its sheet, the *Help train the model* screen with *Photos you sent*, on a Remote the link's version 3, the history multi-select and schema version 2 if phase H's C has shipped, translated; the production endpoint and bucket; the Console's Data safety submitted with the upload | `feat:` | C live |

**The gate comes before the paperwork** because B's readings can change what C must say: if the
endpoint cannot refuse junk on the free plan, or deleting cannot reach `DARTS_DATA` reliably, the
policy's promises change, and the policy is the part that is served to testers within minutes of a
merge. **C before D** is D15. The Remote half of D is not one screen on a feature already built
(§0): sending the Visit on screen from a Remote needs the link's version 3, and the multi-select
needs schema version 2 and its migration as well. Both wait for phase H's C (the Remote and the
history); D ships the single phone's *Send for training* without them if phase H's C has not landed,
and the Remote half then follows as a `feat:` of its own, under the same readings.

---

## 1. The gate: does a sent Photo arrive whole, refuse junk, and delete everywhere?

### The question, in the form that can be measured

On the owner's phone, from the debug build, over Wi-Fi and over mobile data: **does a Photo sent
through the real path arrive in the staging bucket with no metadata and labels that match the
screen, within 10 s of the tap; does `darts-ml pull-shared` bring it into `DARTS_DATA` byte-identical;
does the endpoint refuse what is not a Photo the app made; and does a delete from the phone remove it
from the bucket at once, by its `204`, and from `DARTS_DATA` at the next pull?**

### The apparatus

- **The endpoint, staging**: the Worker of §5 deployed as `darts-scorer-share-staging` on a
  `workers.dev` address, bound to a staging bucket created with the EU jurisdiction, from `share/`.
- **The debug seam**: `ui/visit/DebugShare.kt` in `app/src/debug/`, a *Send (staging)* button on the
  Visit screen that runs the real `share/` client against the staging URL; `src/release/` holds its
  no-op. No consent screen yet: the debug build is the owner's.
- **`darts-ml pull-shared --staging`**: downloads new objects and the per-id deletion records
  (`deleted/{id}`, §5) through R2's S3 API with a token kept outside the repo (as `DARTS_DATA` is),
  read and write, since the tombstone sync deletes what a Worker request that died between its
  steps left (§9), into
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
| `labels.batch` | a random UUID for a multi-select send, absent otherwise | the split keeps a selection together (§9) |
| `labels.day` | the UTC date of the send | retention and the split |
| `labels.app` | `versionName`, `versionCode`, the two models' file hashes, the route taken (keypoint or whole-dart second pass, `phase-W.md` §5) | which model read it |
| `labels.source` | `camera`, `mounted` | `phase-W.md` R4: face-on handheld and mounted read differently |
| `labels.board` | the scoring pass's inlier Calibration points in Photo pixels, or `none` | the Board the Darts' points belong to |
| `labels.read` | the app's reading per Dart: point, bed, Score, confidence, unsure | what the model got wrong is the useful half |
| `labels.darts` | the Darts as confirmed: point, bed, Score, and how each got there: `kept`, `dragged`, `keypad` (drawn at the bed's centre), `tapped`, `added-keypad`, `removed`, `miss` | `keypad` marks a position that is a bed centre, not a Dart (§0) |
| `labels.total` | the Visit's Score, and whether it was entered by hand | a Visit with no Board found still teaches the Board pass |

*Amended 2026-12-10, the main session deciding a review finding under the owner's overnight delegation:* `board` is the Board the Darts were
scored on: the first pass's on the whole-dart route, which keeps it, and the second pass's on the
keypoint route, which finds the Board again. Training needs the Board that the Darts' coordinates
belong to. A Visit with no Board found is sent as `route: "keypoint"`, because only the keypoint
model ran. Every inlier is sent, up to all 80 Calibration points, and the endpoint accepts 80.

**Not sent**: the phone's model or Android version, the time of day, the language, any identifier
that outlives the send, the player's name or address, and nothing from other Visits. The endpoint
sees the connection's IP address, as any server does; the Worker uses it for the rate limit (§7)
and stores it nowhere, and the policy says so.

**On a Remote**, `board`, the hashes and the route are the Hub's, from `VISIT` at the link's version
3, and `source` comes from the taken-or-picked flag `READ` carries (§0); a Remote never fills them
from its own model.

**A Visit is sent as it stands when *Send* is tapped.** A correction made after sending is not sent;
the slot then reads *Sent, with Score {n}* and *Send for training* does not come back for that
Visit, even after a *Delete*, so one Visit is at most one Sent Photo.

## 3. The consent, and the screens (Fable's design review, 2026-12-10)

The screens below are Fable's design review of 2026-12-10, briefed with this file, `phase-H.md` §5
and the Visit and Settings screens. Its verdict: the structure holds (Settings-only discovery, D13; a
confirmation per Photo, D2; no queue, D9; no reward), with six changes made before D, each folded in
below: the sheet shows the **whole** Photo, since the Visit screen shows a crop
(`VisitPhase.Scored.crop`) and the whole 2048 px Photo is what goes; *Photos you sent* shows each
Visit's Darts in short, since a single phone has no picture left to show, and the result just sent
gets its own *Delete* (D16); the consent names Cloudflare, the IP address and commercial use (D17);
Photo, Dart, Score, Board and Visit are capitalised in every new string; *Not now* becomes *Leave it
off*, since the app never asks later; and the Settings row still reaches the list for a player who
withdrew consent but has Sent Photos. Its three open points are D16 to D18.

**The rule**: nothing is sent unless consent of the current version is stored, the 18+ box was
ticked with it, the Photo was taken in the app (D3), a Score is shown (D18), and the player tapped
*Send* on the sheet for this Photo or this selection. `ShareGate.maySend(...)` is that rule, a pure
function with its test (§10). Consent is stored in DataStore (`share_consent_version`,
`share_consent_date`), so it follows the player to a new phone with Android's backup, as every
preference does. *Restore default settings* touches neither the consent nor the receipts.

### Send on a result

- **When**: consent of the current version stored, the Visit shown (`Shown`: Scored, or Entered by
  hand), and the Photo from *Take a Photo* or a Mounted camera. Not in *NoBoard* before a Score is
  entered (D18).
- **Where**: the last item of `ShownDetails`, after the chip row and *Add a Dart*: a start-aligned
  `TextButton`, at least `TOUCH_TARGET` tall, `Spacing.base` above it. Never in the bottom actions
  block, never filled or icon-led.
- **Label**: **Send for training**. A picked Photo with consent on shows the quiet line *Only Photos
  taken in the app can be sent.*; with consent off, nothing at all.
- **Unsure Darts**: *Send for training* stays enabled; the sheet adds a line when a Dart still reads
  *Check*.
- **One slot, one node, whose content changes**: *Send for training* → *Sending…* with an indicator
  → *Sent, with Score {n}* and **Delete** (D16) → *Deleted · Undo* (D6) → *Deleted* once the
  `DELETE` is sent. A failure reads *Not sent. Check your connection and try again.* with **Try
  again**, which skips the sheet; the endpoint's `503` reads *Sending is paused. Try again later.*
  alone, and its `429` *Too many Photos sent from this network for now. Try again later.* alone
  (§7). The code belongs in *Photos you sent*, not here.

### The send sheet

A `ModalBottomSheet`, as `KeypadSheet` is, with no *don't ask again*:

- title **Send this Photo?**;
- the **whole Photo, uncropped**, fitted, at most about 40 percent of the sheet's height;
- the Visit in short, *Score 81 · T20 · S20 · S1*;
- the line of what goes (the copy below), and *Dart 2 is still marked Check.* only when one is;
- **Cancel** outlined and **Send** filled, the same size; a swipe down or *Back* is *Cancel*.

### The states (D9)

- **Sending**: the indicator and the text; the Visit's own controls stay live, and scoring never
  waits on a send.
- **The receipt is written before the request**, marked **unconfirmed**: the id and the token go
  into DataStore before the upload starts, and the receipt becomes *sent* only on the endpoint's
  `201`. A definite refusal (a `4xx`, or the Worker's own `503`: the kill switch or the global cap,
  §7) removes it **only when it answers the receipt's first attempt**: the Worker refuses before
  anything is written, so a first attempt it refused never arrived. A refusal to a later attempt
  (*Try again*, a batch resent) keeps it unconfirmed, since an earlier attempt with that id could
  still have arrived, and so could one still in flight. The receipt counts its attempts, the count
  written before each request, and the client never retries on its own (§4). A refusal is the
  Worker's only when it carries the Worker's refusal header (§5); any other answer, a timeout, a
  lost connection, or a `4xx` or `5xx` without that header (Cloudflare's own error page, a proxy, a
  captive portal), keeps the receipt unconfirmed, so a Photo that arrived while its answer was lost
  is always deletable; deleting one that never arrived answers `204` all the same (§5). An
  unconfirmed receipt is never shown or counted as sent: not in the slot, not in the row subtitle's
  {n}, and in *Photos you sent* only as *Not confirmed as sent*, with its *Delete*, once its Visit is
  gone. *Try again* reuses the receipt's id and token, so a retry after a lost answer is the same
  upload, not a second one (§5).
- **The next Visit while Sending**: the upload finishes in `AppContainer`'s scope, as the tip's
  purchase does, and writes its result to the receipt; if it fails, the next Visit says once *The
  last Photo was not sent.*, with no retry.
- **Sent**: *Sent, with Score {n}* and *Delete*, the same `DELETE` as the list's; after it,
  *Deleted · Undo* (D6). *Sent*, not *Thank you*, and no celebration.
- **A pending delete** is a flag on the receipt, written at the tap, so it outlives the screen.
  *Undo* clears it. Leaving the screen (navigating away, or the app going to the background) or the
  next Visit starting sends the `DELETE` in `AppContainer`'s scope; there is no timer. The flag
  becomes **sending** before the request goes, and from then on *Undo* is not offered, since the
  `DELETE` may already have landed: the row reads *Deleting…*. On `204` the receipt is removed; on a
  failure it stays, marked *not deleted*, and its row reads *Not deleted. Check your connection and
  try again.* with *Try again*, which sends at once. A refusal for rate or capacity, carrying the
  Worker's `delete-rate` or `delete-full` (§5, met only by an unconfirmed receipt's delete), is not
  the connection's fault, so its row reads *Not deleted yet. Too many deletes right now. Try again
  later.* instead, with the same *Try again*. A `204` that arrives while *Photos you sent* is
  on screen, after *Try again* or after the player came back mid-request, removes the receipt but not
  yet the row: it reads *Deleted* until the player leaves the screen, the same rule as a first
  delete. A `201` that arrives late, for an upload whose receipt a delete has already removed, writes
  nothing: an answer only updates a receipt that exists, so it never brings a deleted one back. **A process that dies** with a receipt pending
  or sending leaves the flag in DataStore, and `AppContainer` sends that `DELETE` at the next app
  start, before any screen asks: the player had left the screen, which is what a pending delete
  waits for. A `DELETE` sent twice is harmless, since the second meets an unknown id and answers
  `204` (§5).

### Turning it on: the Settings row

*Settings → Help train the model*, a `LinkRow` in the *Data* section above *Restore default
settings*, with no badge. Its subtitle says the state in fact: *Off. Nothing is sent.* · *On. You
choose each Photo.* · *Off. {n} Photos sent.* · *The terms changed. Read them to keep sending.*
Never agreed and nothing sent opens the consent screen; anything else opens the *Help train the
model* screen.

### The consent screen

Ordinary scrolling text under five sub-headings, each a heading for TalkBack: *Agreeing sends
nothing* stated first; the whole Photo and what is around the Board in *What is sent*; Cloudflare
named and one honest line on the IP address (D17); the licence in plain words (commercial use by
anyone; the licence's name is in the policy); retention as *deleted after five years*; a link row
to the privacy policy. Then the tick box, **never pre-ticked**, as one row; under it the visible line
*Tick the box to agree.*; then **I agree** (filled, disabled until the box is ticked, kept in the
tree and read as disabled) and **Leave it off** (outlined), the same size, in the scroll after the
tick box, not pinned. *Terms of {date}* at the foot. *I agree* lands on the *Help train the model*
screen; *Leave it off* goes back with nothing stored.

**A new consent version** (the terms change: a new processor under D7 (a), a longer retention) hides
*Send for training* until the player reads and accepts the new screen from the row, which then opens
with one line at the top saying what changed. The app never interrupts a Visit or opens a dialog at
launch to ask. Turning sending on again after withdrawing shows the screen again, the box unticked.

### The *Help train the model* screen

One screen in place of a switch screen and a separate list:

- the switch **Send Photos for training**, with *Send is under the Darts of a Visit, for a Photo
  taken in the app.*; *Read the terms again*;
- **Photos you sent**: one row per Sent Photo, newest first, with the local date and time, *Score 81
  · T20 · S20 · S1* or *Score 26 · entered by hand*, and *Code 3F9A 21C7* (the id's first 8
  characters, grouped), with a *Copy code* action that copies the full id for the mail route; no
  thumbnails;
- each row's **Delete**, a plain `TextButton`, not error-coloured, with no confirmation but an
  undo (D6): the row stays where it is and reads *Deleted · Undo*; *Undo* restores it; the `DELETE`
  goes when the player leaves the screen, and the row leaves the list on the endpoint's `204`, or,
  if that `204` arrives while the screen is shown, once the player leaves it (§3, *The states*);
- **Delete all Photos you sent**, with one confirmation: *Delete all Photos you sent? / They are
  deleted from the developer's storage. A model already released keeps what it learnt from them. /
  Cancel / Delete all* (each Photo is gone by its `204`, or, for a Photo whose upload was still
  in flight, by the end of that upload's request, §5), sent at
  once, pending deletes and unconfirmed receipts included; it reads
  *Deleting…* while it runs; a partial failure reads *{n} Photos were not deleted. Check your connection
  and try again.*;
- the footer *Photos are deleted after five years. Without this phone, write to
  darts-scorer.support@maksforge.com with a Photo's code.* Rows past five years drop off.

**Turning the switch off** withdraws consent at once: no *Send for training* appears. Only if
anything was sent, a dialog follows: *Sending is off / Do you also want the {n} Photos you sent
deleted? / Keep them / Delete all*, neither answer error-coloured or focused first. Withdrawing is as
easy as giving, and nothing argues.

### The history's multi-select, on a Remote (D2 (b))

The history gains *Select*; each Photo shows a visible tick box. The sheet shows **each selected
Photo**, a scrolling strip of whole Photos, each removable, not only a count, and its button reads
**Send {count} Photos for training** (plurals), one batch ID for the selection. A selection is capped
at 10, *Up to 10 Photos at a time.*, half of §7's 20 an hour from one address, so a full selection
leaves room for a second one, or for another player behind the same mobile network's shared address.
A `429` part way stops the batch: the Photos already sent keep their receipts, the refused one
follows §3's rule (removed only on its first attempt, otherwise kept unconfirmed), the ones not yet
tried get none, and the sheet says *Too many Photos sent from this network for now. Try again later.* Photos picked
from the gallery, and rows from before schema version 2, cannot be selected (§0, D3).

**On a Hub's own screen**: nothing. The Hub holds no controls (ADR-0010); the Remote sends what it
shows, using its own connection.

### Kept out, so consent stays the player's

A card on the Visit screen; counts or thanks; anything unlocked; a prompt after a wrong reading; a
dialog at launch for new terms; *Help* in the per-Visit label; a filled or icon-led *Send for
training*, or one in the bottom actions; *Thank you* or a celebration on *Sent*; an arguing dialog
when sending is turned off. *Models already released keep what they learnt* is its own sentence, on
the consent screen and again in *Delete all*.

### Accessibility

The brief D is built and read against (R6):

- **The slot** is one node through every state, so focus is never dropped: the status is a live
  region, polite for *Sending…*, *Sent, with Score {n}*, *Deleted* and *Deleting…*, assertive for *Not sent…*,
  *Not deleted…*, *Sending is paused…* and *Too many Photos sent…*, and never added to the Score
  heading's description. *The last Photo was not sent.*, on the next Visit, is a failure too and
  announced assertively, once. On a failure focus stays and *Try again* is next. After *Delete* the
  slot's *Deleted* is announced politely and focus moves to its *Undo*, a focusable button of at
  least 48 dp, named *Undo delete*; *Undo* returns focus to *Delete*. Closing the sheet, by *Send*, *Cancel* or *Back*,
  returns focus to the slot. The tick icon is decorative; *Not sent* uses `colorScheme.error` and
  says it in words.
- **The sheet** takes focus when it opens, on its title. The Photo's description is *The whole Photo
  that will be sent*, followed by the Score line, spoken with the app's own score strings, never "T
  twenty".
- **The consent screen**: five headings; each paragraph its own node; the tick row one toggleable
  node with `Role.Checkbox`, its label as its name, at least 48 dp; *I agree* disabled in the tree,
  with *Tick the box to agree.* visible under the box and before the buttons in the reading order;
  no time limit.
- **Photos you sent**: each row is spoken whole as one unit (date, time and Score; the code left out
  of it and reached through the *Copy code* custom action); each *Delete* is its own focus stop, at
  least 48 dp, named with its row: *Delete, 9 December, 21:14, 81 points*. After a delete the row
  stays in place, *Deleted* is announced politely, and focus moves to the row's *Undo*, its own
  focus stop, at least 48 dp, named with its row: *Undo delete, 9 December, 21:14, 81 points*;
  *Undo* returns focus to the row's *Delete*. Rows leave only after the player has left the screen,
  so the list never moves under focus. When a row turns *sending*, by *Try again* on a *Not deleted*
  row or on the player's return while its `DELETE` runs, the control that held focus is gone, so
  focus moves to the row's own node, which now reads *Deleting…* and is announced politely; a `204`
  then reads *Deleted* there, politely, with focus kept on the row. *Not confirmed as sent* is part of its row's spoken text.
  *Not deleted…* and *Delete all*'s result are announced through the same live regions as the
  slot's.
- **The multi-select**: each Photo is selectable through its visible tick box, a tap, never a
  long-press alone, and exposes its selected state; the count is announced as it changes (*3 Photos
  selected*), and the cap's line is announced when reached.
- **The dialogs** (*Delete all*, *Sending is off*) take focus when they open and return it to the
  control that opened them.
- **At font scale 2.0 and the largest display size**: *Send for training* wraps to at most two lines
  in the scrolling details; *Sent* and *Delete* sit in a `FlowRow`; the sheet's Photo stays capped at
  about 40 percent, the rest scrolls and the buttons stack full width; the consent screen runs to
  eight or ten screens, which is acceptable because nothing is pinned; the short-window layout
  (`photoBeside`) is checked too.
- **Keyboard and switch access** reach every control above in reading order, the tick box, each
  row's *Delete* and each *Undo* included.
- **No time limit anywhere** (2.2.1): *Undo* lasts until the player leaves the screen, never a
  snackbar that times out.
- Spacing stays on the six steps; no new colour role.

### The copy, in English

The consent screen, title **Help train the model**:

```text
The model that finds your Darts learns from real Photos of real Boards. You can send it yours, one
at a time.

Agreeing sends nothing. A Photo goes only when you tap Send on it and confirm. The app scores your
Darts the same whether you ever send one or not.

What is sent
The whole Photo, with whatever is around the Board. The Darts and the Score as you left them, what
the app read first, and the app's version. The Photo carries no location and nothing else from your
camera.
Do not send a Photo with a person or anything private in it.

What is not sent
Your name, your phone's details, or any other Photo. Sending shows your internet address, as opening
any website does. It is not kept.

Where it goes
To the developer of Darts Scorer, kept in the European Union on storage rented from Cloudflare. Only
the developer looks at it. It is never published.

What you allow
The developer may use what you send to train and test this app's models, and may release those
models to anyone, under any licence, for any use, commercial use included. The Photos stay yours.

Deleting
In Settings, Help train the model, you can delete one Photo or all of them at any time. A deleted
Photo is not used again, but a model already released keeps what it learnt from it. Anything you do
not delete is deleted after five years.

Privacy policy

[ ] I am 18 or over
Tick the box to agree.

[I agree]  [Leave it off]

Terms of {date}
```

The send sheet, title **Send this Photo?**:

```text
Score 81 · T20 · S20 · S1

The whole Photo goes to the developer, with the Darts and Score above. Check that no person and
nothing private is in it. You can delete it later in Settings.

Dart 2 is still marked Check.

[Cancel]  [Send]
```

The rest: *Send for training* · *Sending…* · *Sent, with Score {n}* · *Delete* · *Deleted* · *Undo*
· *Undo delete* (the slot's *Undo*, spoken) and *Undo delete, {date}, {time}, {score}* (a row's) ·
*Not sent. Check your connection and try again.* · *Try again* · *Sending is paused. Try again
later.* (the endpoint's kill switch and global cap, §7) · *Too many Photos sent from this network
for now. Try again later.* (its `429`) · *The last Photo was not sent.* · *Not confirmed as sent* · *Only Photos taken in the app
can be sent.* · *Send Photos for training* · *Send is under the Darts of a Visit, for a Photo taken
in the app.* · *Read the terms again* · *Photos you sent* · *No Photos sent* · *Code {code}* · *Copy
code* · *Deleting…* · *Not deleted. Check your connection and try again.* · *Not deleted yet. Too
many deletes right now. Try again later.* (a delete's `delete-rate` or `delete-full`) · *Delete all Photos you
sent* · the *Delete all* and *Sending is off* dialogs above · *{n} Photos were not deleted. Check
your connection and try again.* · the footer above · the four row subtitles · *Select* · *Send
{count} Photos for training* and *{count} Photos selected* (plurals) · *Up to 10 Photos at a time.*

## 4. The client, and `INTERNET` beyond the local network

- **`share/` package** (app side): `ShareClient` over the platform's `HttpsURLConnection`, no
  library, as the link takes `SSLSocket` (ADR-0009). One constant, `ShareEndpoint.URL`, the only
  URL in the app; the client refuses any other. Multipart `POST /v1/photos`; `DELETE
  /v1/photos/{id}` with the token in a header. The `POST` streams in fixed-length mode, so the
  connection cannot replay it on its own: every attempt is one the receipt counted (§3). Ordinary
  certificate validation against the system's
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
  naming the bucket and the route, no secret, and `keep_vars = true`, so a deploy keeps the kill
  switch (§7) as the dashboard left it rather than resetting the Worker's variables to the file's.
  Deployed by `.github/workflows/share-deploy.yml`, run by hand (`workflow_dispatch`) with a token
  limited to Workers and R2 on that account. Its tests (§10) run in CI when `share/` changes.
- **Objects are keyed by id**, `photos/{id}.jpg` and `labels/{id}.json`, so a delete that carries
  only the id reads one key and lists nothing; the day lives inside the labels (§2), for retention
  and the split.
- **`POST /v1/photos`**, in this order: the size check of §7 (a retry's body is the first
  attempt's, so it passed once already); then **the id, before the kill switch and every other
  limit**: the labels part's id is looked up, and an id already stored with the same `deleteHash`
  answers `201` again without writing, while the same id with another hash, or an id with a
  tombstone, answers `409`. A stored id whose Photo is missing is a first attempt that died between
  its two writes (below): the retry's Photo goes through §7's *Shape* check first, since the
  lookup ran before it and a stored id's `201` skips it (a Photo that fails answers `400` with
  `invalid` and nothing is written), then the retry writes the Photo, takes the second look for a
  tombstone, and answers `201`. So a Photo that arrived always gets its `201` on *Try again*, even with
  the kill switch on, the global cap reached or the IP over its hour, and the lookup (up to three
  Class B reads: the labels, the tombstone and, for a stored id, whether its Photo is there) does
  not count against the per-IP limit. Only a new id goes on to the kill switch, §7's limits and the
  writes, **the labels first**: `labels/{id}.json` (with `deleteHash`), then `photos/{id}.jpg`, so
  the labels' presence marks an upload that may still be writing its Photo and a Photo is never
  written without its labels already there; then a second look for a tombstone, deleting its own Photo and then its labels
  if a `DELETE` wrote one meanwhile; then `201` with the id. A `DELETE` racing this upload re-reads
  the labels after its own tombstone, so between the two one side always sees the other (*The
  race*, below).
  Nothing else is stored: no IP, no user agent, no headers.
  Workers' own logs stay off. A refusal (`4xx`, or the `503` of §7) is always answered before
  anything is written.
- **The refusal header**: every refusal the Worker makes carries `Darts-Share-Refusal` with one
  word, `paused` (the kill switch), `full` (the global cap), `rate` (the per-IP upload limit),
  `delete-rate` and `delete-full` (the unknown-id delete limits below), `conflict`
  (a `409`) or `invalid` (§7's shape and size checks), and the same word as the JSON body
  `{"refusal": "…"}`. The app trusts the header alone: a `503` or `429` without it is not the
  Worker's (Cloudflare's own error page, a proxy, a captive portal), reads the connection line, and
  keeps the receipt unconfirmed (§3).
- **`DELETE /v1/photos/{id}`**: reads `labels/{id}.json`, compares SHA-256 of the presented token
  with its `deleteHash`, writes the tombstone `deleted/{id}`, one object per id holding only the day
  it was deleted, which the pull lists (§9), and then deletes `photos/{id}.jpg` and, last,
  `labels/{id}.json`. R2 has no append, so one object per id is what keeps two deletes in flight at
  once (a *Delete all*, or two players) from losing either. The tombstone holds no Photo and no
  labels. Answers `204`. **Every delete removes the Photo before its labels**, the reverse of the
  upload's order, and a `DELETE` writes the tombstone before either, so a request that dies part
  way leaves a tombstone beside whatever it had not yet removed, never an object nothing points to. **An unknown id writes
  the tombstone too** and answers `204`, so the endpoint does not confirm which ids exist, and an
  unconfirmed receipt deleted before its upload arrived (an attempt still in flight, or one resent
  later) is refused `409` when it does come, rather than landing after its own deletion. **Then it
  reads `labels/{id}.json` again**, after the tombstone is written and before the `204`, and if the
  labels are there now, an upload of that id landed between the two reads, so it deletes the Photo
  and then the labels: the tombstone has already decided that id, whatever the token, as the
  upload's own second look would. That is one Class B read more per unknown-id delete (§6). Since such
  a `DELETE` writes without a token that can be checked, unknown-id deletes have their own per-IP
  limit, 100 an hour, answered `429` with `delete-rate`, and a global one, 5,000 a day, answered
  `503` with `delete-full`, so R10 can tell them from the upload limits. A delete of a stored id
  counts against neither, so a player's own Photos stay deletable whatever a flood does; only an
  unconfirmed receipt's delete can wait a day, and its row says so in its own line, not the
  connection's (§3, *The states*). The Worker keeps no undo state: the
  app holds a row's `DELETE` until the player has left the screen (D6), so every `DELETE` that
  arrives is meant.
- **The race, closed in the Worker.** R2 is strongly consistent: a read that starts after a write
  has finished sees it. The upload writes its labels, then its Photo, and then reads for a
  tombstone; the unknown-id `DELETE` writes its tombstone and then reads for the labels. If the
  `DELETE`'s re-read misses the labels, they landed after it, so the upload's second look comes
  after the tombstone, finds it, and deletes the upload's own Photo and labels before answering. If
  the upload's second look misses the tombstone, the tombstone landed after the upload's Photo
  write, so the `DELETE`'s re-read comes after both the labels and the Photo, and deletes both
  before its `204`. Both may act, which is harmless. So **a deleted Photo is gone from the bucket
  by the `204`, or, for a Photo whose upload was still in flight, by the end of that upload's
  request**, milliseconds later; D5, *Delete all*'s copy and the Data safety answer (§8) say it in
  those words. The only way an object outlives that is a Worker request that dies between its steps
  (an invocation killed at its CPU limit, an outage), and the orders above bound what it can leave:
  an upload that died between its two writes leaves its labels alone, with no Photo; every other
  leftover (an upload that died before its second look while a `DELETE` of its id ran, a delete
  that died after its tombstone) sits beside a tombstone, which keeps it out of every pull and
  training run. The tombstone sync deletes both kinds (§9), which is why the sync stays.
- **A deletion request by mail** (D6) is done by the owner with `darts-ml shared delete --code
  <code>`, which finds the id by listing the prefix `labels/<code>` (the 8 characters a row shows)
  and does the same steps, in the same order, with the owner's write token.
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
  *Alternatives* works with (R10 reads the real average), plus a labels file of a few kB: an upload
  is two Class A writes and three Class B reads, the id's lookup (the labels and the tombstone) and
  the second look for a tombstone after the writes (§5); a delete is one Class A write, its tombstone, since R2 charges nothing for
  deleting an object (B re-reads that line), and one Class B read, two for an unknown id, whose
  re-read after the tombstone (§5) is the price of deleting at once. 10 GB holds about **20,000
  Sent Photos** before a cent is owed; 100 GB would cost about 1.67 USD a month. The pull's
  downloads are Class B and egress is free.
- **The tombstone sync's listings are Class A**: it lists `photos/`, `labels/` and `deleted/` (§9),
  each at up to 1,000 keys a request. 20,000 Sent Photos and as many tombstones cost about 60
  operations a sync, the `photos/` listing a third of them, and even a sync a day about 1,800 a
  month; the deletes it makes are free. Junk tombstones grow `deleted/` by at most 5,000
  a day (the global cap below), five listing requests more each day they are written.
- **What costs money first** is not storage but the CPU limit, if the JPEG check needs more than 10
  ms (B's verdict 2), and R2's need for a payment method on the account to enable it at all, even
  inside the free tier, which B confirms when the bucket is created. Cloudflare has no hard spending
  cap; a billing notification at 1 USD is set in B. The worst case is bounded by the two global
  caps and what they let in: 1,000 uploads a day (two Class A and three Class B each), 5,000
  unknown-id tombstones a day (one Class A and two Class B each, §5), and the deletes of those 1,000
  stored ids, which no limit counts (one Class A and one Class B each), come to about 8,000 writes a
  day, about 250,000 a month with the sync's listings, under the free million; the 14,000 reads a
  day they make, about 420,000 a month, are about 4 percent of the free ten million.
- **The real request ceiling** is Workers Free's 100,000 a day, not the caps: a repeated `POST` of a
  stored id is answered before every limit (§5), so a flood of them is bounded only there. Each
  costs three Class B reads (the labels, the tombstone and the Photo's presence) and no write, so
  even 100,000 a day is about 9 million reads a month: under the free ten million, but not by much,
  so R10 reads the month's Class B count beside the `rate` refusals. Past the ceiling Cloudflare itself refuses every request until the
  day resets, sends and deletes alike, without the Worker's refusal header, so the app reads the
  connection line and keeps the receipt unconfirmed (§3).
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
- **Rate**: per IP, 20 uploads an hour (Workers' rate-limiting binding), past which the endpoint
  answers `429` and the app says *Too many Photos sent from this network for now. Try again later.*,
  not the connection line; globally, 1,000 uploads a day, past which it answers `503` and the app
  says *Sending is paused*. The global cap is also the cost ceiling. The per-IP limit and the
  multi-select's cap of 10 (§3) are set together, the cap at half the limit. A mobile carrier puts
  many phones behind one shared address, so on mobile data the 20 can be shared with strangers;
  that is accepted while Sent Photos are few, the `429` line says *this network* rather than blaming
  the player, and R10 counts `429`s before the limit is raised.
- **Where refusals are counted**: Workers' logs are off and the bucket stores nothing about a
  request, so the Worker writes one data point per refusal to a **Workers Analytics Engine**
  binding: the refusal word of §5 and the UTC day, no IP, no id, no header. Analytics Engine also
  stamps every point with its own write time; a time with a refusal word is still not personal
  data. R10 reads its counts
  with the Analytics Engine SQL API. If B finds the binding is not on the account's plan, a
  Durable Object holding one counter per word and day takes its place; either is a count, not a
  log.
- **Kill switch**: a Worker variable that makes every `POST` of a new id answer `503`, flipped
  from the dashboard without a deploy, and kept by the next deploy through `keep_vars` (§5; R3
  reads it). It touches no `DELETE`: an id already stored still gets its `201` (§5), a delete of a
  stored id always works, and an unknown id's delete follows its own limits (§5), not the switch.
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
- **As B built it** (2026-12-10):
  - **The hourly limits are counted in a Durable Object, in memory only.** Workers' rate-limiting
    binding counts only over 10 or 60 seconds, so the per-IP counts live in one Durable Object,
    `Limits`, in the EU jurisdiction, under an HMAC of the address (an IPv6 sender by its /64) with
    a key made for the clock hour. The key and the counts are held in the object's memory and never
    written to its storage, because ADR-0011 says the IP is seen but not stored: a stored key beside
    stored HMACs would let every IPv4 sender be recovered by hashing all 2^32 addresses, and a SQLite
    Durable Object keeps 30 days of point-in-time recovery, so deleting them at the hour would not
    have unstored them. What is stored is the two daily counts, a number and the day each, so
    nothing stored, the 30-day recovery window included, can be tied to an address. One exception,
    staging only: its first build (2026-12-10) stored the hour key and `ip:` HMACs of the owner's
    own R3 runs; the startup cleanup deleted them, but recovery can restore them until 2027-01-09.
    Production was never deployed with that build. The accepted
    cost: when Cloudflare evicts the object, the hour's per-IP counts start again early; the daily
    caps are stored and still hold, and they are the cost ceiling.
  - **The kill switch fails closed**: `SENDING_PAUSED` set to anything but `false` or `0` (in any
    case, spaces trimmed) pauses, so a typo in an emergency still stops sending; only an empty or
    missing value leaves it off.

## 8. The paperwork (C)

**The privacy policy** (`docs/privacy-policy.md`), re-dated. **Every sentence sending makes false is
replaced, not left to stand beside the new section.** The list below is all of them, from a read of
the whole policy on 2026-12-10; C re-reads the file against it, since the policy can change before
C:

- *The app collects nothing*, the heading, → *What the app sends, and when*.
- *Darts Scorer has no account, no sign-in, and no server.* → *Darts Scorer has no account and no
  sign-in; its one server is the store for Photos you choose to send.*
- ***It never connects to a server***, *and nothing you give it is sent to the developer or to
  anyone else.* → *It connects to a server only when you send a Photo to help train the model, or
  delete one you sent; nothing else you give it is sent to the developer or to anyone else.*
- *The only connections it makes are the ones described under* The mounted camera *and* The hub and
  the remote *below* → *Its other connections are the ones described under …*, the rest as it is.
- *Everything it keeps is stored only in the app's private storage on your own phones* → the same,
  plus *except the Photos you send, which the developer keeps as described below*.
- *What the app keeps*, its first bullet's heading: *On a single phone, nothing past the next
  visit.* → *On a single phone, no photo or visit past the next visit.*
- *What the app keeps*: *The app keeps no history, only its settings, such as the theme and the
  language.* → the same, plus *and, if you send Photos, the list of Photos you sent (the date, the
  Score and each Photo's code), so that you can delete them*.
- *What the app can access*: *The photos are never uploaded to a server or sent to anyone.* → *The
  photos are not uploaded to a server or sent to anyone, unless you choose to send one to help
  train the model (below).*
- *The mounted camera*: *It is never sent to a server, to the developer, or to anyone else.* (a
  Mounted camera's Photo is one D3 lets the player send) → *The mounted camera itself never sends it
  to a server, to the developer, or to anyone else; on your phone or your hub it is a photo like any
  other, which leaves only if you send it to help train the model.*
- *The hub and the remote*: *It is not a server on the internet, and nothing it keeps is sent to the
  developer or to anyone else.* (a Remote can send a Hub's Photos, D2) → *It is not a server on the
  internet, and it sends nothing it keeps to the developer or to anyone else; a Photo from its
  history leaves only if you send it from your remote to help train the model.*
- *The things that happen outside the app*, point 1: *Android backs up the app's settings …* →
  the same, plus *and the list of Photos you sent with their delete codes, so a new phone can still
  delete them* (D6).
- *The hub and the remote*'s last bullet: *a single phone keeps nothing past the next visit, as
  before* → *a single phone keeps no photo or visit past the next visit, as before*.
- *Deleting your data*: *Everything: uninstalling the app removes everything it stored on that
  phone* → the same, plus *It does not delete the Photos you sent: delete them first, or write with
  their codes.*; and *The only other copy is Android's backup …* → *The only other copies are
  Android's backup … and the Photos you sent, if any.*
- *Children* (below).

**Read and still true, so kept**: *no analytics, no crash reporting, no advertising, and no
third-party SDK that phones home* (the endpoint is the developer's own, not an SDK in the app); *The
local network … never to reach the internet* (that bullet is the local network's; the internet gets
its own); the backup's *Your photos are never part of it*; the tip's *never to the app*; and each
*If you never set up …, none of this happens*.

**What the policy gains**:

- A new section, **Photos you send to help train the model**: off unless turned on; each Photo sent
  only by a tap; what is sent and not sent (§2), the IP address seen and not stored; where it goes
  (a store run by the developer on Cloudflare, kept in the EU); who sees it (the developer only; no
  other company under D7 (b)); what it is used for and the licence granted (D4); the lawful basis
  (your consent, which you can withdraw); how long (D5); age (D8); how to delete (D6), by the app or
  by mail with the code; and that already released models are not recalled.
- **Cloudflare as processor, and the transfer** (GDPR Art. 13(1)(e)-(f), Art. 28): the bucket's EU
  jurisdiction covers where the Photo is **stored**, not where the upload is handled. On Workers Free
  the request is processed at the Cloudflare location nearest the player, which may be outside the
  EU, by Cloudflare, a US company. The bullet says Cloudflare processes the request and stores the
  Photo for the developer under its Data Processing Addendum, that the request may be handled outside
  the EU, and the transfer basis it relies on: the EU-US Data Privacy Framework, and the Standard
  Contractual Clauses in that Addendum. B reads the Addendum's current text and the Framework listing
  on the day, and the policy names what it finds. The consent's *kept in the European Union* speaks
  of the storage only, and stays so.
- *What the app can access* gains the internet line: used only to send a photo you chose, to the
  developer's store, and to delete one.
- *Deleting your data* gains *Photos you sent*.
- *Children*'s *The app is not directed at children and collects nothing from anyone.* becomes
  *… and is for players 18 or over; a Sent Photo known to come from a minor is deleted.*
- The developer's name and the support address stay the controller's contact (GDPR Art. 13); the
  policy names Poland's supervisory authority, UODO, as where a complaint can go.

**Data safety** (`play-app-content.md` and the Console), for D10:

- *Does your app collect or share any of the required user data types?* **Yes**.
- *Is all of the user data collected by your app encrypted in transit?* **Yes** (HTTPS, and the
  links' TLS).
- *Do you provide a way for users to request that their data is deleted?* **Yes** (in the app, and by
  mail). A deleted Photo leaves the bucket by the `204`, or, for a Photo whose upload was still in
  flight, by the end of that upload's request (§5, *The race*), as D5 and *Delete all*'s copy say;
  the tombstone sync is the backstop for a request that died between its steps (§9).
- **Photos and videos → Photos**: collected; not shared (Cloudflare is a service provider, which
  Play's definition of *shared* excepts); optional; purpose App functionality (D10).
- **App activity → Other user-generated content**: the corrected Darts and Score, the same answers.
- Points 1 to 6 of the existing reasoning stay for the links, the backup, the support mail and the
  tip; a new point 7 records the sending, and *Would change* gains: a Sent Photo sent without a tap,
  a field outside §2, a second processor (D7 (a)), and any Photo published. Two of their sentences
  become false and are replaced: point 1's *makes no DNS lookup and holds no URL* → *the links make
  no DNS lookup and hold no URL; the app's one URL is the share endpoint's (point 7)*; and point 2's
  heading *Photos and Visits are processed only on the player's own phones* → the same, plus
  *except a Photo the player sends (point 7)*. The headline *No data collected. No data shared.*
  becomes the new answer.
- **The production-access answers** (*Three things the apps built from this template kept
  deliberate*, point 2): *With no analytics and no server there is no telemetry* and its quoted
  answer *"The app has no analytics and no server, so I cannot see how often testers used it."* →
  *With no analytics there is no telemetry, and the one server receives only the Photos players
  choose to send* and *"The app has no analytics, and its only server receives the Photos players
  choose to send, so I cannot see how often testers used it."*
- **The `INTERNET` row** of the permissions table says *never to a server* and *Data safety stays
  No data collected*; both become false. It gains the share endpoint (*and, only when the player
  sends or deletes a Photo, the share endpoint, ADR-0011*), and its Data safety cell points to the
  new answers.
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

**The listing** (`store-listing.md`, every language): the block's heading *FREE, AND YOUR PHOTOS
STAY ON YOUR OWN PHONES* is as false next to sending as its body, and a heading in capitals is the
line Play's misleading-claims review reads first, so both are replaced. The heading becomes *FREE,
AND NO PHOTO LEAVES YOUR PHONES UNLESS YOU SEND IT*. Its *No ads, no account, no server. Your
photos are read on your own phones and never uploaded to a server or sent to anyone.* is rewritten
rather than appended to: *No ads, no account. Your photos are read on your own phones and never
uploaded, unless you choose to send one to help train the model; nothing is sent unless you tap
Send.* Its *On a single phone the app keeps no history of your visits, only its settings, such as
the theme and the language.* becomes *On a single phone the app keeps no history of your visits,
only its settings and, if you send photos, the list of the ones you sent, so that you can delete
them.* The outline's point 3 names the heading and *no server*; both go with it, and its note
*the true claim is about servers* is reworded to the claim as it now stands;
*PERMISSIONS* gains *"The internet, only
when you send a photo to help train the model, or delete one."*; *HOW IT WORKS* gains a bullet. Its
Mounted camera bullet's *The photo goes only between your own phones, encrypted, … never to a
server.* is false for a Mounted camera's Photo the player then sends, and becomes *The mounted
camera sends the photo only to your own phone, encrypted, … never to a server.* The Polish listing
gets the same changes, from the English: its heading *ZA DARMO, A ZDJĘCIA ZOSTAJĄ NA TWOICH
TELEFONACH* becomes *ZA DARMO, A ZDJĘCIE OPUSZCZA TWOJE TELEFONY TYLKO, GDY JE WYŚLESZ*; its *Bez
reklam, bez konta, bez serwera … nigdy nie trafiają na serwer ani do nikogo innego.* and its
Mounted camera bullet's *nigdy na serwer* follow the English, and its *Na jednym telefonie
aplikacja nie zapisuje historii podejść, tylko swoje ustawienia, takie jak motyw i język.* becomes
*Na jednym telefonie aplikacja nie zapisuje historii podejść, tylko swoje ustawienia i, jeśli
wysyłasz zdjęcia, listę wysłanych, żeby można je było usunąć.* The
*Privacy policy URL* row's *an offline app has no server of its own* becomes true of the app's
scoring and is reworded. Character counts are kept.

**`index.md`**: the lead's *The photos never leave your own phones: …, and you can choose to share
one from version 1.0* → *The photos stay on your own phones unless you choose to send one to help
train the model: …*; *What it does*'s Mounted camera bullet takes the listing's rewording (*The
mounted camera sends the photo only to your phone, …, never to a server.*); *Your photos stay on
your phone by default* loses *Today there is no backend to send anything to*, and its *are not
uploaded anywhere, and from version 1.0 one leaves only if you choose to share it (below)* becomes
*are not uploaded anywhere unless you send one to help train the model (below)*, one claim rather
than a *not anywhere* and its exception side by side;
*Coming in version 1.0* becomes the feature as built, with the promises it made kept word for word.
**`README.md`** and **`CLAUDE.md`**'s opening: *The photos never leave the player's own phones … The
one exception is a photo the player chooses to share, from version 1.0* (and `CLAUDE.md`'s *is
planned for 1.0*) becomes the exception as built, with ADR-0011 and the word *send*; `CLAUDE.md`'s
stack table gains the `share/` row (the client and the Worker) and *On-device storage only … No
backend* becomes *no backend except the share endpoint*. **`docs/_config.yml`**'s comment (*the app
has no server by design*) and **`RELEASING.md`**'s *an app with no backend has no server of its
own* become true of scoring only, reworded the same way as the listing's *Privacy policy URL* row.

**`aab-permissions.py`**: the `INTERNET` reason (§4). Nothing new expected or forbidden.

## 9. Bringing Sent Photos into `DARTS_DATA`, inside the fence

- **`darts-ml pull-shared`** downloads new ids that have both objects into
  `$DARTS_DATA/shared/{day}/{id}.jpg` and `.json` (the day read from the labels), leaving labels
  whose Photo has not arrived for a later pull, and before anything else lists `deleted/` and
  applies every tombstone: a deleted id's files are removed from
  `shared/`, from any label or manifest that names it, and its id is added to
  `$DARTS_DATA/shared/deleted.txt`. The same sync then cleans the bucket with the owner's write
  token, as `shared delete` uses, from three listings, `photos/` first, then `labels/`, then
  `deleted/`, so no request is made per id: it deletes any Photo whose id is tombstoned or has no
  labels, and then any labels whose id is tombstoned, or which have had no Photo for more than 31
  days. Each deletion removes the Photo before the labels, as the Worker does (§5). Listing `photos/`
  first is what makes a Photo without labels safe to delete at once: the upload writes its labels
  before its Photo, so any Photo the first listing saw had its labels already, and the later
  `labels/` listing misses them only if they were deleted since. The 31 days' margin, read from
  each labels object's upload time in the listing, keeps the sync off the labels of an upload still
  between its two writes, and off those of a first attempt that died there while a *Try again* may
  still write its Photo (§5): a retry can come for as long as a phone holds the Photo, at most a
  Hub's 30 days of history (§0), and a day more. A race between a `DELETE` and its upload leaves nothing for it (§5, *The
  race*); the sync is the **backstop** for a Worker request that died between its steps. It runs
  with every pull and alone as `darts-ml shared sync`; while sending is on, the owner pulls at least
  once a week. A Sent Photo is a new source, `shared`, beside `phone-captures`,
  `dartscribe`, the Roboflow sets and DeepDarts.
- **Once sending is off** (the kill switch left on, or the feature withdrawn in a release), the
  endpoint stays up for deletes: the kill switch touches no `DELETE` (§7), so a player's *Delete*,
  *Delete all* and a mail request still remove a Photo by the `204`, or, for one whose upload was
  still in flight, by the end of that upload's request, with the same re-read after the tombstone
  (§5). What a dead request left behind is removed by `darts-ml shared sync`, which the
  owner keeps running weekly for as long as the bucket holds a Sent Photo, with `shared expire`;
  if the owner stops, the lifecycle rule (§5, *Retention*) deletes everything at five years and a
  day. A player who turns sending off for themselves (§3) keeps every *Delete* the same way.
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
- **A held-out share of Sent Photos**, grouped at pull time rather than on the phone. Until phase H's
  C ships every send is a single send, so one player's Photos of one Board from one evening arrive
  with nothing tying them together, and a split by id would put near-duplicates on both sides. So
  `pull-shared` clusters Sent Photos first: two join one cluster when their pHashes are within 8 bits
  (ADR-0008's test) or their Calibration points lie within a few pixels of each other's (the same
  Board from the same view), and a batch's Photos are always one cluster. Whole clusters are then
  split by a hash of the cluster's earliest id: one in five is **Sent held-out**, read beside each
  candidate and never trained or chosen on, so the first figure on players' own boards is not read
  on near-duplicates of Photos the model trained on. A cluster never straddles the split, as a
  Capture session never does, and a cluster that grows at a later pull keeps its side: the side is
  recorded for every id the first time it is drawn, and a new Photo that would join clusters on both
  sides is used on neither.
- **Labels**: the sent Darts start the label; `keypad` positions are bed centres and are re-placed by
  hand (§0). The owner's review in `darts-ml review` places each Entry and Rear point, with the sent
  Score as a check that flags a point landing in another bed. D7 decides whether Fable may pre-place
  them; under (b) it may not.
- **Licence in the manifest**: each Sent Photo's `config.json` line records its consent version, so
  a run can say which terms its Photos came under; a consent version the ADR has not allowed for
  training is refused.
- **`ml/README.md`'s licence table** gains *Sent Photos*: the D4 grant, no attribution owed, never
  published.
- **As B built it** (2026-12-11), `ml/src/darts_ml/shared.py`, run as `ml/README.md`'s *Sent Photos*
  says:
  - **The credentials** are R2's S3 key pair derived from the account API token in
    `~/.config/cloudflare/darts-share.env` (the token's id, and the SHA-256 of its value), read from
    the environment only; no token was made for it.
  - **The order** is the three listings, `photos/`, `labels/`, `deleted/`, then the tombstones applied
    locally, then the bucket's clean-up, then the downloads, so a tombstone is applied before anything
    new is imported.
  - **The fence's references** are every image under `phone-captures/` and `phone-captures-excluded/`
    (the owner's), and under `deepdarts/cropped_images/`, `dartscribe/` and `public/` (the public
    sets), hashed once and cached by size and time. A Sent Photo is compared whole and by its centre
    square, each in the 8 flips and rotations, as the public sets were. A dropped id is listed with its
    reason and never downloaded again. The fence runs again over every imported Sent Photo at each pull
    and at training, so an owner's Photo `pull-marked` brings in after its copy was sent is still kept
    out.
  - **A pull that stops part way** loses nothing: each import is recorded as it lands, a tombstone
    removes every file named after its id whether indexed or not, and an id whose Photo does not
    decode or whose object vanished mid-pull is listed as rejected and never fetched again.
  - **The same Board from the same view** is a median distance of at most 4 px over at least 4
    Calibration points both Photos carry.
  - **Training's refusal** is in the whole-dart manifest's reader, beside the 2026-12-09 fence: a
    staging Sent Photo always, and a production one unless reviewed `board` or `no-board`, on the
    training side, untombstoned, sent under consent version 1, and clear of the fence's references
    at that moment. A manifest naming any Sent Photo
    runs the production sync first and refuses to start without the bucket.
  - **Read against staging** with `curl` (not R1 or R4, which are the phone's): three uploads, two
    renders and the Sample Photo, each `201`; the pull imported the two byte-identical and dropped the
    Sample at 0 bits from its `phone-captures` original; one deleted with its token (`204`) left
    `shared-staging/` at the next pull and joined `deleted.txt`; the other two deleted the same way, and
    the bucket held no Photo or labels after. The sync's own deletes did not run live, since each
    `204` had left nothing behind; the fake bucket's tests hold them.

## 10. Tests

`PLAN.md` rule 3's second clause: a pure function that bounds what this phase exists to bound gets
its test here.

| Test | Holds | Fails in the direction of |
| --- | --- | --- |
| `ShareGateTest` | `maySend` is true only with the current consent version, the 18+ tick, a Photo taken in the app, a Score shown and a tap token for this Photo; false for a picked Photo, a *NoBoard* Visit with no Score entered (D18), an older consent, consent withdrawn | a Photo sent without consent, or one the player did not pick |
| `SharePayloadTest` | the labels carry exactly §2's fields, no others (an allowlist, not a denylist); the photo bytes have no APP1 segment, read from a Photo that had GPS EXIF before `MediaFiles` | a field or metadata leaving that the policy does not name |
| `ShareEndpointTest` | the one URL is `https` on ADR-0011's host; the client refuses another | a second destination appearing |
| `ShareReceiptsTest` | *Photos you sent* survives a write and a read of the DataStore key; the receipt is written unconfirmed before the request, becomes sent only on a `201`, stays unconfirmed on a timeout, a lost answer, or any status without the Worker's refusal header (a bare `503` or `429` included), and is removed on a refusal carrying the header only when it answers the first attempt, kept unconfirmed when it answers a later one; an unconfirmed receipt is never counted or shown as sent; *Try again* reuses its id and token; a row's *Delete* only marks the receipt pending, *Undo* clears the mark, and the `DELETE` is sent on leaving the screen or the next Visit, never by a timer; the mark becomes *sending* before the request, after which *Undo* is not offered; a receipt left pending or sending by a dead process has its `DELETE` sent at the next app start; a `204` while the screen is shown keeps the row, reading *Deleted*, until the player leaves; a late `201` for a removed receipt does not restore it; the entry is removed only on the endpoint's `204`; a `DELETE` refused with `delete-rate` or `delete-full` reads the *Too many deletes* line, not the connection line; *Restore default settings* leaves the receipts and the consent alone | a player losing the way to delete, a mis-tap deleting for good, an *Undo* for a Photo already deleted, or an unconfirmed Photo counted as sent |
| `isLocalPeer`'s test (phase G) | unchanged | the link reaching a non-local peer |
| `BackupRulesTest` (phase 0) | unchanged: the receipts are a DataStore key, so already inside the include; no photo directory is | a Sent Photo's copy in the backup |
| `share/` (Worker), `node --test` | §7's refusals: size, a PNG, an APP1 segment, an unknown field, a bad schema; objects keyed by id; the delete's hash check; the tombstone written as its own object, and two deletes in flight at once leaving both tombstones; a repeated `POST` with the same id and hash answering `201` without a second write, and doing so with the kill switch on, the global cap reached and the IP over its hour, without counting against that hour; `409` for another hash or a tombstoned id; a `DELETE` of an unknown id writing a tombstone, so that id's later `POST` answers `409`, and its 101st in an hour from one IP answering `429` with `delete-rate`, and the 5,001st in a day `503` with `delete-full`, while a stored id's `DELETE` is refused by neither; the upload writing its labels before its Photo; every delete (a stored id's, an unknown id's after its re-read, the upload's own after its second look) removing the Photo before the labels, and a `DELETE` writing its tombstone before either; a retry of a stored id whose Photo is missing writing the Photo and answering `201`, and, when that Photo fails the *Shape* check, answering `400` with `invalid` and writing nothing; a stored id's `DELETE` killed after its tombstone, and an upload killed between its two writes, leaving only what §5 lists; the race in both orders leaving no object by the time both requests have answered: a `POST` whose tombstone appears during its writes deleting its own objects, and an unknown-id `DELETE` whose upload's labels appear between its first read and its re-read deleting both objects before its `204`, including when the upload's Photo is written after that re-read, the re-read costing one read and no write when nothing appeared; every refusal carrying `Darts-Share-Refusal` and its JSON body, and writing one Analytics Engine point with its word and day and nothing else; the 21st upload from one IP in an hour answering `429`; the kill switch answering `503` to a new id's `POST` and not to `DELETE`; no object written by any refusal; nothing stored beyond the two objects | junk accepted, a delete by someone without the token, or a deletion lost on its way to `DARTS_DATA` |
| `ml/` `test_shared.py` | a tombstoned id leaves every manifest; a tombstoned id whose `photos/` and `labels/` objects are still in the bucket has both deleted by the sync, run with a pull and alone (`shared sync`), the Photo first, and one already gone costs no request; a Photo alone, tombstoned or with no labels, is deleted; labels alone are deleted when tombstoned or more than 31 days old, and left when younger; the sync lists `photos/` before `labels/`, so labels written between the two listings never get their Photo deleted; the pull imports no id whose Photo has not arrived; an unreviewed Sent Photo is refused by training; a pHash match to `phone-captures` is dropped; near-duplicates (pHash, or the same Calibration points) and a batch form one cluster, and a cluster never straddles the split, including one that grows at a later pull | a deleted Photo trained on, or the fence opened |

## Documents this phase amends

- **ADR-0011** (new, checkpoint A): the endpoint, the consent, what is sent, retention, deletion,
  the licence grant, the two routes' guards, and the Data safety answer.
- **ADR-0008**: *Training data* gains Sent Photos; the 2026-12-09 fence gains §9's rules; the
  Context's *never leave the player's own phones* gains *unless the player sends one*.
- **ADR-0009**: decision 13's *Data safety stays No data collected* and the Context's *there is no
  server* get a dated pointer to ADR-0011; decision 3's *the app makes no DNS lookup and holds no URL*
  becomes true of the link only.
- **ADR-0010**: decision 13, the same pointer; decision 6 gains the Remote link's version 3 (`VISIT`'s
  Calibration points, hashes and route, `READ`'s taken-or-picked flag), and decision 7 the `photo`
  table's column at schema version 2, both only when D's Remote half is built (§0).
- **ADR-0005**: none; its *A cloud sync of our own* alternative still holds, since a Sent Photo is not
  the player's data kept for them.
- **`CONTEXT.md`**: **Sent Photo** and **consent** (D14), with *share*, *upload*, *donate*, *terms of
  service* and thank-you words in the Not column; `docs/translator-brief.md` gains their Polish.
- **`PLAN.md`**: the paragraph's *shared photo* and its `INTERNET` sentence (above), and *Not in this
  plan*'s first bullet, which says *photo by photo*, kept as it is.
- **The privacy policy, `play-app-content.md`, `store-listing.md`, `index.md`, `README.md`,
  `CLAUDE.md`, `docs/_config.yml`'s comment, `RELEASING.md`, `aab-permissions.py`, `ml/README.md`**:
  §8 and §9.
- **`ui/support/`**: nothing; it is android-starter's.

## Known gaps, deliberately

- **A released model is not recalled when a Photo is deleted.** Retraining every model on every
  deletion would cost more than the deletion protects; the consent and policy say it, and the
  Photo is not used again.
- **Cloudflare sees each sender's IP address** in transit, at whichever of its locations is nearest,
  inside the EU or not. The Worker stores none and Workers logs stay off, and the policy says
  Cloudflare processes the request and on what transfer basis (§8); avoiding it would mean the owner
  running a server, which is worse on every other count.
- **A Worker request that dies between its steps can leave objects behind** (§5, *The race*): an
  upload killed between its labels and its Photo leaves the labels alone; an upload killed before
  its second look while a `DELETE` of its id ran, or a delete killed after its tombstone, leaves a
  Photo, its labels or both beside the tombstone, which keeps them out of every pull and training
  run. The next tombstone sync deletes every kind (§9): whatever sits beside a tombstone at once,
  and labels alone with no tombstone once they are 31 days old, past any *Try again*: a weekly sync
  while sending is on, and after it is off for as long as the bucket holds anything. So a deleted
  Photo that a dead request left is gone at the latest a week after its tombstone was written. A
  delete killed after its tombstone never sent a `204`; its row stays *Not deleted* with *Try
  again* (§3), and the bound runs from the tombstone, not from an answer the player never had. A race
  alone leaves nothing; the price is the unknown-id delete's re-read and the upload's second look,
  one Class B read each (§6).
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

The owner's phone needs mobile data on and Wi-Fi off for R1's second half. R2 runs on an emulator,
since a phone cannot capture its own DNS without root, and on an AOSP image without Google APIs
(`system-images;android-36;default;x86_64`), so Play services adds no traffic of its own. Even
there the capture holds the whole device (the connectivity check, NTP), so R2 is read two ways: the
app's own UID, whose bytes must not move with sharing off and no paired phone, and the capture
against a baseline of the same length taken with the app stopped, so that any host appearing only
with the app running is the app's.

| # | Reading | Command | Result |
| --- | --- | --- | --- |
| R1 | A Photo sent from the debug build arrives within 10 s of the tap, on Wi-Fi and on mobile data, its labels matching the screen | the staging send; `darts-ml pull-shared --staging`; compare with the screen | |
| R2 | With sharing never turned on, an evening of 20 Visits makes no DNS query and no connection beyond the local network; with it on and one Photo sent, the only external host is the share endpoint, and only after the tap | the UID from `adb shell cmd package list packages -U <applicationId>`, then `adb shell dumpsys netstats detail` read for that UID before and after; `emulator -avd <aosp-avd> -tcpdump base.pcap` with the app stopped and `-tcpdump s.pcap` with it running, each through `tshark -r <pcap> -Y 'dns or tcp.flags.syn==1' -T fields -e ip.dst -e dns.qry.name`, and the hosts only in `s.pcap` listed | |
| R3 | The endpoint refuses a PNG, a 5 MB JPEG, a JPEG with EXIF, a labels file with an extra field, the 21st upload in an hour from one IP, and every `POST` of a new id with the kill switch on, each with its `Darts-Share-Refusal` word, while a repeat of an already stored id still answers `201`; a deploy from `share-deploy.yml` with the switch on keeps it on | `curl --form-string` cases in `share/README.md`; the switch on in the dashboard, the workflow run, the `POST` case again | |
| R4 | A delete from the phone removes both objects as soon as the player leaves the screen, by its `204`, *Undo* before that leaves them in place, and the next pull removes the local copy and a training run refuses the id | the debug *Delete*, once undone and once followed by leaving the screen; `wrangler r2 object get … --jurisdiction eu`; `darts-ml pull-shared --staging`; `darts-ml train --dry-run` | |
| R5 | The object in the bucket has no metadata, from a Photo taken with location on | `exiftool -a -G1 <object>.jpg` | |
| R6 | Every screen of §3, against its *Accessibility* brief from Fable's design review: *Send for training* through each state, the send sheet, the consent screen, the *Help train the model* screen and *Photos you sent*, a row's *Delete*, *Delete all* and its dialog, the withdraw dialog, and the multi-select if built. With TalkBack: every line read, focus never dropped, each status announced, each *Delete* named by its row, a row turning *Deleting…* (by *Try again* on a *Not deleted* row, and on returning to the screen mid-delete) taking focus on its own node and announced politely, the tick box and *I agree*'s state announced. At font scale 2.0 and the largest display size: every button reachable, no copy clipped. With a keyboard, or switch access: every control reached in order | the release-shaped build, on the owner's phone; the font and display size from Settings; an emulator's hardware keyboard | |
| R7 | The privacy policy is live, re-dated, before D merges | `curl -s https://maksforge.com/darts-scorer/privacy-policy \| grep 'Last updated'` | |
| R8 | The Console's Data safety matches `play-app-content.md`, sent with D's upload | the Console, read back | |
| R9 | The tip still works on the first build carrying the share client: prices and the purchase sheet | the internal-track build | |
| R10 | A month after D: the bucket's size and operations against the free tier, how many Sent Photos arrived, `unrelated` included, and how many refusals of each word, `rate` (the upload `429`s) first, before the per-IP limit is raised, and `delete-rate` and `delete-full` apart from it | the R2 dashboard; `darts-ml shared review --stats`; the Analytics Engine SQL API, refusals grouped by word and day (§7) | |
