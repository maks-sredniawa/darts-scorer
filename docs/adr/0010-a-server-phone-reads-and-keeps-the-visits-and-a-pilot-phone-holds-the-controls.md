# A Server phone reads and keeps the Visits, a Pilot phone holds the controls, and both are paired like a Mounted camera

Written 2026-12-09, before any code of phase H ([`phase-H.md`](../phase-H.md)), from the owner's
request of the same day. Nothing below is decided by the owner yet: the points `phase-H.md` lists
under *Decisions for the owner* wait for their answer, and every other point is recommended here and
is decided as written when the pull request that carries this ADR merges.

## Context

The owner asked on 2026-12-09, in their words: *"Two new app modes: Server, Pilot, and Server+Pilot,
similar to the Camera role. An extra device with more computing power (e.g. a stronger phone) works
as the server: it runs the work and stores all the data. Another phone is only the controls of the
app (the pilot). A second/third phone works as cameras."* An emulator on a work laptop was named
only as an example of a stronger device.

What exists today, from phase G (ADR-0009) and phase W:

- **Two roles.** The **Player's phone** takes or receives a Photo, reads it with the two passes on
  LiteRT (about 1.2 s a Photo on the owner's phone, `phase-W.md` R2), shows and corrects the Darts,
  and keeps nothing: the Photo is deleted when the next Visit's arrives (`phase-1.md` D2). A
  **Mounted camera** takes a Photo when its one paired Player's phone asks, and keeps nothing either.
- **One link.** NSD finds the camera (`_dartsscorer._tcp`); the Player's phone connects over TLS
  pinned both ways to each phone's Keystore key, after a one-time pairing by a QR or its pasted text
  with an HMAC proof (ADR-0009, decisions 2 to 4). Its frames are versioned from the first one:
  `LINK_VERSION` 1, and a `HELLO` of another version is read as foreign and answered with *Update
  Darts Scorer on both phones* (`link/Frames.kt`). A version-1 phone reads only version 1.
- **No database.** ADR-0001's 2026-11-12 amendment parked Room, its launch gate and `DOD.md`'s five
  points until the first table; ADR-0005's amendment left platform Auto Backup carrying the
  preferences alone, include-only, and never a Photo.
- **The promise.** A Photo goes from a Mounted camera to its paired Player's phone, and nowhere else
  (ADR-0009, ADR-0008's 2026-11-22 amendment). The privacy policy says the app *has no server* and
  *never connects to a server*, meaning a machine on the internet, and Data safety stays *No data
  collected* on Play's end-to-end-encryption exemption (`play-app-content.md`).
- **Testers are live.** 0.5.0 has been on the closed track since 2026-12-09, and every version that
  reaches internal testing goes to them too (`RELEASING.md`). Whatever reaches a release build here
  reaches strangers, and a 0.5.0 Mounted camera may be paired to a phone that has updated.

Three constraints shape the answer:

- **"Server" here is one of the owner's own phones on the same Wi-Fi**, never a machine on the
  internet. Everything ADR-0009 built for the camera (NSD, the local-peer check, pinned mutual TLS,
  no URL, no DNS lookup) carries over; nothing reaches a server in the privacy policy's sense.
- **The Server is the app, not a second program.** An Android phone or tablet running this same app
  in a role, so one codebase, one model file and one parity gate serve every role.
- **One phone that reads and holds the controls stays the default.** Whether a player who never
  opens the row sees anything change depends on `phase-H.md` D5, the owner's: under D5 (b), nothing
  changes for them; under D5 (a), their phone keeps its Visits and, for D3's time, its Photos from
  checkpoint C, without turning anything on. Until D5 is answered, every claim below about a single
  phone's history is conditional on it.

## Decision

### 1. Four roles, and today's Player's phone is the default one

| Role | Holds | Runs the reading | Stores Visits and Photos | Pairs with |
| --- | --- | --- | --- | --- |
| **Mounted camera** | a stand beside the Board | no | no | one Server (or Player's phone), as today |
| **Server** | a shelf or a charger, screen on | yes, for every Photo | yes: the app's first database (decision 7) | one Pilot and one to three Mounted cameras |
| **Pilot** | the player's hand | only when its Server cannot be reached (decision 9) | no, except Visits read while the Server was away, until they reach it | one Server |
| **Server+Pilot** | the player's hand | yes | under D5 (a) only; under D5 (b), nothing, as today | one to three Mounted cameras |

- **Server+Pilot is today's Player's phone**, and stays the default on every install, fresh or
  updated. In `CONTEXT.md` the **Player's phone** keeps its meaning (the one phone that reads and
  holds the controls), and **Server** and **Pilot** are added beside it for the split.
- **`PhoneRole` gains `SERVER` and `PILOT`**; `PLAYER` keeps meaning Server+Pilot. The role is stored
  by enum name in the pairing store outside Auto Backup, as today (ADR-0009, decision 4), so an
  updated phone keeps its role and its camera pins with no migration.
- **A Server is a Player's phone without the controls.** Towards its cameras it is exactly what a
  Player's phone is today (decision 4); what it adds is the Pilot link (decision 3) and the screen of
  decision 10.
- **Changing role keeps every pin**, as *Stop being a camera* does: a Player's phone turned Server
  keeps its cameras, and turning back needs no new pairing. Pins a role does not use lie unused.
- **The words the UI shows for the roles** are the owner's decision (`phase-H.md` D1), because the
  privacy policy's *no server* uses the same word for something else. The design review recommends
  **Hub** and **Remote**, in the UI and in `CONTEXT.md` alike, with Server+Pilot keeping no role word
  at all. This ADR and `phase-H.md` say Server and Pilot, the owner's words, until D1 is answered;
  the code and `CONTEXT.md` take whatever D1 settles, from checkpoint A.

### 2. What runs where

| Work | Server | Pilot | Mounted camera |
| --- | --- | --- | --- |
| Taking the Photo after a Visit | asks its cameras (`CAPTURE`) | taps the button, sent to the Server | takes and sends it, keeps nothing |
| A handheld Photo (*Take a Photo*, the Picker) | receives it from the Pilot | takes or picks it, sends it on | — |
| The two passes on LiteRT | every Photo | only in fallback (decision 9) | — |
| The Visit's Darts, corrections and Score | stores the corrected Visit | shows them and takes every correction | — |
| Visits and Photos, over time | the database and `photos/`, `thumbnails/` | a display copy in `cacheDir`, for the Visit on screen | — |

- **The Pilot edits, the Server keeps.** The Pilot runs today's Visit screen: the Darts, the keypad,
  *Back to the app's reading*, *Enter the Score yourself*, all computed on the Pilot as they are on
  the Player's phone now, since none of it is heavy. Each change sends the whole corrected Visit to
  the Server with a revision number (`VISIT_EDIT`, decision 3), and the Server stores the highest
  revision it has seen. One Pilot means one editor, so there is no merge of edits, only an order.
- **The Pilot shows the Photo.** Correcting by a tap on the Photo needs it, so the Server sends a
  display copy with each reading from a camera: the stored `photos` kind, 2048 px on the long edge,
  re-sent as it is. A handheld Photo is not sent back, since the Pilot already holds it. The Pilot writes it to `cacheDir/server/`, deletes it when the next Visit's arrives, and the
  start-up sweep removes a stray one, as phase 1 does for a Photo on screen.
- **The reading is the Server's.** Its model file, its thread count (2, `phase-1.md` R2) and its
  version. A Pilot on a newer version with a newer model still sees the Server's reading; the Visit
  records which `versionName` read it.

### 3. The Pilot link: the Server listens, the Pilot connects

The shape of ADR-0009's camera link, with the Server in the camera's place:

- **The Server registers `_dartsserver._tcp`** with `NsdManager`, a service type of its own, so a
  0.5.0 Player's phone browsing `_dartsscorer._tcp` for cameras never finds a Server and never tells
  its player to update for a role it does not have. The service name is random, and the TXT record
  carries only the link version and the first 16 hex digits of the Server's certificate
  fingerprint, as a camera's does. The Server still browses `_dartsscorer._tcp` for its cameras.
- **The Pilot connects and pulls; the Server stays put and listens**, for ADR-0009 decision 3's
  reason: the phone that leaves the app and comes back is the one that reconnects.
- **The local-peer check, the frame bound, the greeting deadline and a fresh TLS context per
  connection** all apply unchanged; the Server serves at most four connections still greeting,
  across both links.
- **The frames**, beside ADR-0009's (`HELLO`, `PING`/`PONG`, `ERROR`, `NOT_PAIRED` keep their
  meaning):

| Frame | From | Carries |
| --- | --- | --- |
| `TAKE` | Pilot | a request id: take this Visit's Photos with every connected camera |
| `READ` | Pilot | a request id and a handheld Photo's JPEG, encoded by `MediaFiles` at quality 90 as a camera's is |
| `STATUS` | Server, on change and with every `PONG` | cameras paired and connected, reading or idle, the thermal state (decision 11) |
| `VISIT` | Server | a Visit id; per Photo, the camera it came from (or *handheld*), the display JPEG, whether a Board was found, and the app's reading of each Dart in Photo pixels and Board mm with its confidence; which Photo scores (decision 8) |
| `VISIT_EDIT` | Pilot | that Visit id, a revision, and the corrected Visit whole |
| `VISIT_PUSH` | Pilot | a Visit read on the Pilot in fallback, with its Photo, to be stored (decision 9) |
| `ACK` | Server | the id and revision it stored, for `VISIT_EDIT` and `VISIT_PUSH` |
| `HISTORY` / `HISTORY_PAGE` | Pilot / Server | a page request (before a date, at most 50) and its answer: date, Score, Darts, cameras, no Photo |
| `PHOTO_GET` / `PHOTO` | Pilot / Server | a stored Photo or its thumbnail, asked for when a history row is opened |

- **The 16 MiB frame bound stays**, and a `VISIT` carries at most three display Photos of about
  0.5 MB each. A `HISTORY_PAGE` over 256 KiB is refused like any oversized frame.
- **The capture times stay ADR-0009's**: the Pilot waits at most 10 s for the Photos and then the
  time the reading takes, which the Server announces in `STATUS`, so a slow Server is not mistaken for
  a lost one.

### 4. The camera link does not change

A Server talks to its Mounted cameras with ADR-0009's frames, byte for byte: it sends the `HELLO` a
Player's phone sends, role `PLAYER`, at version 1. From the camera's side nothing tells a Server
from a Player's phone, and nothing needs to, so the camera role stays as it is, but for one line of
copy (below).

- **Pairing a camera to a Server** is today's *Add a mounted camera*, shown on the Server: its QR,
  its text, the same proof. A camera stays paired to one phone.
- **The camera's own words change, its protocol does not.** Its screen says *your phone* (*Waiting
  for your phone*, *Scan the QR on your phone*), which a camera paired to a Server cannot tell is
  wrong, since a version-1 `HELLO` carries no such thing. Its scan hint gains one line naming where a
  Server shows its code, and *your phone* stays: the alternative, a pairing payload that names the
  issuing role, would change the camera link for wording, and a 0.5.0 camera could not read it.
- **Up to three cameras** per Server or Player's phone. Today's `PairingStore.cameraPins` holds
  them as a `Set<String>` under a `stringSetPreferencesKey`, which keeps no order, so it cannot say
  which camera was paired first or which is main. D adds a key beside it, `CAMERA_ORDER`: a JSON
  list of fingerprints in pairing order, main first, in the same no-backup pairing store. Pairing
  appends; *Unpair* removes that fingerprint and leaves the rest in order, so the main camera moves
  only when the main one itself is unpaired, and then to the next in the list; *Main camera* moves
  the chosen fingerprint to the front. A phone updated to D builds the list from the set at
  start-up when the key is missing (today's set holds the one camera phase G pairs), so that camera
  needs no new pairing; the set stays the pins the link checks, and the list only orders them.
  *Camera 1* to *3* are the list's positions. Every connected camera is asked at once on `TAKE`; a
  Visit with at least one Photo is a Visit.

### 5. Pairing a Pilot: the Server shows the QR, the Pilot scans it or pastes it

The Server is the phone everything joins, so it shows the code, as the Player's phone does for a
camera today. The scheme is ADR-0009 decision 4's, mirrored because the phone that shows the code is
now the one that listens:

- **The Server's *Add a Pilot* screen shows a QR and offers its text** (*Copy the code*, *Share the
  code*), with a content description: a payload of its own kind, `DARTSPILOT:1:<fingerprint>:<token>`,
  the Server's certificate fingerprint (64 hex digits) and a fresh 128-bit token (32), uppercase so
  the QR stays in ZXing's alphanumeric mode. A distinct prefix, so a camera's paste field refuses a
  Pilot's code (*That is not a pairing code*, on a 0.5.0 camera too) and the Pilot's refuses a
  camera's, each with its own line on a current build. The token lives in the screen's `ViewModel`
  only, is used once and is forgotten when the screen closes.
- **The Pilot scans it in the app or takes its text in a paste field.** The scanner is the camera
  role's (CameraX and ZXing, already in the app), so it asks for `CAMERA` at the tap on *Scan*;
  denied, the paste field stays and is enough.
- **The proof.** The Pilot pins the fingerprint from the code and connects in pairing mode with its
  own certificate; the TLS handshake must present that fingerprint, or it stops. The Server, holding
  the token, accepts any client certificate for this one connection and sends a fresh nonce in its
  `HELLO`; the Pilot answers with `HMAC-SHA256(token, "pilot" ‖ nonce ‖ server fingerprint ‖ pilot
  fingerprint)`, the Pilot fingerprint being the one this session presented. The Server pins that
  fingerprint only if the MAC checks out, then forgets the token. A different label from the
  camera's `"pair"`, so a proof made for one kind of pairing is never valid for the other.
- **From then on, mutual TLS pinned both ways**, `NOT_PAIRED` and *Pair again* exactly as ADR-0009's
  2026-11-23 amendments say: only `NOT_PAIRED` over a completed handshake pinned to the Server gives
  *Pair again*; a reset or a TLS failure is *Server not found*.
- **One Pilot per Server.** Pairing a second replaces the first after a confirmation; the replaced
  Pilot is answered `NOT_PAIRED`. The stored Pilot is a one-element list (one key, JSON), so a second
  Pilot later needs no migration.
- **The pins live in the pairing store in `noBackupFilesDir`**, beside the camera pins:
  `PILOT_PINS` on the Server, `SERVER_PIN` on the Pilot. A restored phone starts unpaired, as a
  restored camera does.
- **Each phone keeps its one Keystore identity** (`LinkIdentity`, EC P-256 with `DIGEST_NONE` and
  `DIGEST_SHA256`, `phase-G.md` §4's verdict). A Server presents the same certificate to its cameras
  and to its Pilot.

### 6. `LINK_VERSION` 2, and the rule for phones on different versions

Play updates each phone on its own schedule, and testers' cameras are on 0.5.0 today.

- **`LINK_VERSION` becomes 2.** It is the version the Pilot link speaks; both of its ends exist only
  from version 2, so the Pilot link never meets a version-1 phone.
- **The camera link stays at version 1, byte for byte, in both directions** (decision 4). Every
  phone from version 2 writes 1 in every camera-link `HELLO` it sends, whichever end it is: a Player's
  phone or Server greeting its camera, and an updated Mounted camera answering its phone, reply
  included. It accepts 1 from either end. So a 0.5.0 Mounted camera keeps working with an updated
  Player's phone or Server, and an updated camera with a 0.5.0 Player's phone, whose `readHello`
  reads only 1 and would answer anything else with *Update Darts Scorer on both phones*. The camera
  link moves to a new version only the day its own frames change.
- **On the Pilot link only, `HELLO`'s version is the highest the phone speaks**, and a connection
  runs at the lower of the two ends' versions, as long as that is at least the Pilot link's floor of
  2. Below the floor, the message names the phone to update: *Update Darts Scorer on the Pilot* or
  *on the Server*, rather than *on both phones*, which stays only for a version-1 peer that cannot
  say which. Version 1 had no negotiation (it reads its own version only), which is why the camera
  link is pinned at 1 rather than negotiated, and why no camera-link `HELLO` ever carries the
  highest version.
- **Checkpoint A proves it on emulators in both roles**: a 0.5.0 build (installed from its tag) as
  the Mounted camera with an updated build as the Player's phone and as the Server, and an updated
  build as the Mounted camera with a 0.5.0 build as the Player's phone, a capture each way
  (`phase-H.md` §2, *Acceptance (A)*).
- **The rule is a pure function** (`linkVersion(own, peer, floor)`: run at a version, or update this
  phone, or update the other) with its test (`phase-H.md`, *Tests*).

### 7. The app's first database: Visits on the reading phone, by ADR-0001's rules

- **The Server keeps the Visits.** Whether a Server+Pilot keeps them too is `phase-H.md` D5, the
  owner's: under (a), whichever phone reads keeps them, so a player with one phone gets history,
  and every tester gets the database and kept Photos from C without turning anything on; under (b),
  only a Server does, a single phone stays as it is today, and its history waits for a phase of its
  own. Until D5 is answered, read *the reading phone* below as *the Server, and a Server+Pilot under
  D5 (a)*. A table, not JSON under a key: Visits are many, found by date and written one at a time
  (`optional-modules.md`, *How to decide*).
- **Room returns at schema version 1**, from the code at `f280ce5` (`data/`, `ui/wipe/`,
  `app/schemas/`), with ADR-0001's launch gate, `MainApplication.container` behind it, the parked
  schema gate back in CI, and `DOD.md`'s five points live again. **The testers are on release
  builds, so ADR-0001's "from 1.0" starts at the first table**: every schema version that reaches a
  track carries a tested migration, and the release build never has the destructive fallback.
- **Two tables**: `visit` (id, when, which phone read it and its `versionName`, the scoring Photo,
  the Score, the corrected Darts as JSON, the revision, whether it was entered by hand) and `photo`
  (id, Visit id, camera or handheld, relative path, thumbnail path, whether a Board was found, the
  app's reading as JSON). The app's reading is kept beside the correction, so *Back to the app's
  reading* still works on an old Visit.
- **Photos are stored relative and through `MediaFiles`**, `photos/<uuid>.jpg` and
  `thumbnails/<uuid>.jpg`, file first and row second (ADR-0002). A missing file shows as a
  placeholder, never a crash: a restored phone has the rows and none of the Photos (decision 12).
- **Photos are kept for a time, Visits for good.** How long is the owner's decision (`phase-H.md`
  D3); the deletion runs at start-up on the reading phone, removes a Photo's files and then its
  path, never a `visit` row, and is a pure function over dates with its test.
- **`phase-1.md` D2 changes** from *the Photo is deleted when the next Visit's arrives* to *the Photo
  is kept with its Visit for the time D3 sets*, on the reading phone; the Pilot's display copy is
  still deleted when the next arrives.

### 8. Several cameras: one Photo each, kept; the Score from one of them

Phase 2 merges Angles in Board millimetres (ADR-0008). Until it exists, several Photos of one Visit
cannot be combined honestly, so this phase **collects** them and does not merge them:

- **Every connected camera takes its Photo on `TAKE`.** Each is read on the Server, the main camera's
  first and sent at once, the others after it in the same `VISIT`'s updates.
- **One camera is the main one**, chosen by the player on the Server's camera list (the first paired
  is main until changed). Its reading scores the Visit. If its Photo fails or shows no Board, the next
  camera in the list that found one scores instead, and the Pilot says which.
- **The player can switch** which camera's reading scores a Visit, on the Pilot. Switching is a
  choice, not a merge: the Darts and corrections are that Photo's.
- **Every Photo is stored** with its Visit (decision 7), so phase 2 starts with real multi-Angle
  Visits of the owner's Board, and the debug build's marked Visits can draw on them.

### 9. When the Pilot cannot reach its Server

- **The Pilot says so** with a state chip like the camera's (*Looking for the Server*, *Connected*,
  *Server not found*, *Pair again*), and looks again when the Visit screen opens and at each tap.
- **It falls back to reading on itself**, as a Server+Pilot would: *Take a Photo* and the Picker
  still work, and the Photo is read on the Pilot with the same model. The cameras are paired to the
  Server, so they are out of reach in fallback, and the screen says so.
- **A Visit read in fallback reaches the Server later**, if the owner takes `phase-H.md` D4 as
  recommended. Before the database (checkpoint C), it lives as every Visit lives today, until the
  next. From C, the Pilot keeps it in its own database, marked as waiting, and sends it with
  `VISIT_PUSH` when the link is back; it deletes its copy only after the Server's `ACK` for that
  Visit id. A Server that already has the id keeps its own copy and acknowledges, so a push repeated
  after a lost `ACK` stores nothing twice. Under the review's alternative, the fallback Visit is
  shown as *Read on this phone. Not kept in the hub's history.* and `VISIT_PUSH` is not built.
- **A Server that drops mid-Visit** leaves the Visit on screen as it was; corrections made meanwhile
  stay on the Pilot and go as the next `VISIT_EDIT` once the link is back. A `TAKE` in flight fails
  as a capture fails today (10 s, *Try again*), with *Take a Photo* beside it.

### 10. The Server's screen, and a phone left serving for hours

- **The Server serves while its screen is in front**, kept on by `FLAG_KEEP_SCREEN_ON`, as the camera
  role does: no foreground service, no `WAKE_LOCK`, no notification (ADR-0003's *nothing posted*).
  Locking it or leaving the app stops serving; the Pilot then says *Server not found* and falls back.
- **It dims after 30 s without a touch** to the window's lowest brightness, with its status line
  moving now and then against burn-in (ADR-0009, decision 10's rules, reused).
- **What it shows** is the role's status (the Pilot, the cameras, the last Visit) in the layout
  `phase-H.md` §5's design review gives, readable across a room and announced politely to TalkBack.
- **Hours on a shelf.** A Server does nothing between Visits but keep sockets and answer pings; it
  reads only when asked, one to three Photos at a time, about a second each on a phone like the
  owner's. The copy asks for a charger. Heat, battery, memory and a reading's time are read over a
  long session (`phase-H.md` R5, R6), with their verdicts written before the reading. Nothing
  schedules work, so nothing runs while the screen is off.

### 11. Heat

- **Nothing about heat is shown at first.** The Server logs `PowerManager.getCurrentThermalStatus()`
  (API 29 and later) with each reading's time, and `STATUS` carries it for the debug build's timing
  line. A reading short of a second, one to three times a Visit, is not expected to heat a phone on a
  shelf; R5 reads whether it does. **Verdict written now:** a reading that grows more than 30% slower
  over the session, or a status of `THERMAL_STATUS_SEVERE` or above → the Server's screen and the
  Pilot's chip gain a *The Server is hot* line (the design review's *Left out* list, `phase-H.md` §5),
  and readings carry on, since a slow answer serves the player better than none. The model's threads
  stay at 2 whatever the state.

### 12. Backup: the Visits go with Android's backup, the Photos never do

- **The `visit` and `photo` tables are backed up; the Photo files are not.** The rule files stay
  include-only and gain the database's files; `photos/` and `thumbnails/` stay out, so a restored
  phone has its history and placeholders where the Photos were.
- **Room uses `JournalMode.TRUNCATE`, not write-ahead logging**, so the static rules can carry the
  database: there is no `-wal` holding committed writes, and Auto Backup shuts the app down before it
  copies the files (the platform's `backupInForeground` defaults to false), so the database file and
  its rollback journal are copied at rest. The rules name both, since a journal left by a kill
  mid-write is what rolls the file back on the next open. ADR-0005's custom agent, from `e6409d8`,
  returns instead if the backup reading in `phase-H.md` (R7) finds a restored database that does not
  open with its rows.
- **The quota is about 25 MB, and Android drops an over-quota set whole**, preferences included
  (ADR-0005). A `visit` row with a `photo` row per camera is a few hundred bytes; R7 reads the bytes
  per Visit, and if that puts five years of the owner's evenings over 20 MB, the agent with a budget
  returns rather than the static rule.
- **The pairing store stays in `noBackupFilesDir`.** A Pilot's waiting Visits are in the same
  database as everything else, so they are backed up like any Visit.

### 13. Privacy and Play's declarations

- **The promise widens from "only to the paired Player's phone" to "only between the owner's own
  paired phones"**: from a Mounted camera to its Server or Player's phone, from a Pilot to its Server
  (a handheld Photo, a fallback Visit), and from a Server to its Pilot (a display copy, a stored
  Photo opened from the history). Every hop is decision 5's pinned TLS between two phones the owner
  paired; nothing goes to a server on the internet, the developer or anyone else.
- **Data safety stays *No data collected***, on the same exemption as ADR-0009 decision 13. The
  Pilot link carries more than Photos: `VISIT`, `VISIT_EDIT`, `VISIT_PUSH` and `HISTORY_PAGE` send
  Visit records (Scores, Darts, dates, which camera) between the Server and its Pilot. Each Photo
  and each Visit record is readable only by the two phones holding the keys of its hop. The Visits
  stored on a phone are *processed locally*, and their backup is Android's to the user's own Drive,
  point 3 of `play-app-content.md`'s reasoning. The answer does not change, so nothing is
  re-submitted in the Console; checkpoint E rewrites the reasoning in `play-app-content.md`: point 1
  names Photos and Visit records as what the app transmits, over three kinds of hop, under the same
  end-to-end-encryption exemption, and *Would change* gains *a Visit record sent in the clear or to
  anything but a paired phone* beside the Photo.
- **The privacy policy changes before any release build carries a role** (`phase-H.md` D6): what the
  Server keeps and for how long (and, under D5 (a), what every single phone keeps), that Visits
  (never Photos) are in Android's backup, the Pilot link and the Visit records it carries, and *Deleting your data* gaining *Delete all Photos* and the history. Its *no server* wording is
  kept true by the role's UI word (`phase-H.md` D1) and a sentence saying that the phone you choose to
  keep your Visits on is one of your own phones, not a server on the internet.
- **The testers are live**, so the policy is live before the build that first shows the roles to a
  release user, internal track included, as phase G's paperwork was.
- **Content rating and target audience are unchanged**: one player's own phones, no users
  interacting, nothing shared between people.

### 14. Permissions: none new

| Permission | Status | Used by this ADR |
| --- | --- | --- |
| `INTERNET` | declared since phase G | the Pilot link, local peers only |
| `CHANGE_WIFI_MULTICAST_STATE` | declared since phase G | the lock below T extensions 7, now also on a Server browsing and advertising and a Pilot browsing |
| `CAMERA` | declared since phase G | the Pilot's scanner, asked at *Scan*; denied, the paste field |
| `ACCESS_LOCAL_NETWORK` | not declared until target SDK 37 | the bump owes its ask on every role, at pairing |
| `FOREGROUND_SERVICE*`, `WAKE_LOCK`, `POST_NOTIFICATIONS` | not declared | none: decision 10 |

`aab-permissions.py` needs no change, and its forbidden list holds the service, location, Bluetooth
and nearby-devices permissions out as before.

## Alternatives

**Where the work runs:**

- **The Pilot as a thin remote** that sends each tap to the Server and draws what comes back. Every
  correction would wait on a round trip and fail with the Wi-Fi; editing on the Pilot and sending the
  whole Visit keeps the keypad instant and makes the Server's copy one write per change.
- **The Pilot shows a drawn Board, never the Photo** (as phase T's Scoreboard does). It saves
  0.5 MB per Visit over the LAN, but correcting by a tap on the Photo is the app's main correction, and
  the player needs the Photo to judge a Dart on a wire.
- **The cameras paired to the Pilot, which relays to the Server.** The Pilot is the phone that
  leaves; the cameras and the Server stay put. Pairing the stay-put phones to each other keeps every
  Photo's path short and survives the Pilot's absence.
- **A program on a laptop as the Server** (the owner's emulator example). A second codebase in
  another language, or an emulator behind the laptop's NAT that phones on the Wi-Fi cannot reach
  without forwarding the host's ports; and the model's parity gate would need a second home. The
  owner named it as an example only; any Android phone or tablet will do.
- **A server on the internet.** The privacy promise, `INTERNET` beyond the LAN, an account and a
  bill. Rejected by ADR-0008 and ADR-0009 already.

**The link:**

- **One service type for cameras and Servers, told apart by a TXT field.** A 0.5.0 Player's phone
  ignores TXT roles and would try a Server as a camera, then tell its player to update for a reason
  it cannot name. A service type of its own costs one constant.
- **The Server connecting to the Pilot.** It would put the reconnecting on the phone that never
  leaves its screen, the reason ADR-0009 gives for the camera.
- **`LINK_VERSION` 2 on the camera link too.** Every 0.5.0 camera would stop working the day its
  Player's phone updated, on testers' phones, for frames that did not change.
- **The Pilot showing the QR, the Server scanning it.** A Server may be a tablet on a shelf with its
  camera facing the wall; the Pilot is in the player's hand. And the Server then shows one kind of
  screen for everything that joins it.

**Storage:**

- **History on the Pilot, synced from the Server.** Two copies and a sync; the owner asked for the
  Server to store all the data.
- **JSON under a DataStore key.** Fine for a list the user makes, not for thousands of Visits written
  one at a time (`optional-modules.md`).
- **History on a single phone, or only on a Server.** Not settled here: it is `phase-H.md` D5, the
  owner's. Only on a Server leaves a player with one phone without history for no reason but the
  role; on every phone changes the default for every tester, a second cost beside the Server, which
  `PLAN.md` rule 2 would make a phase of its own.
- **Photos in the backup.** ADR-0005 refuses it twice: the quota rejects the whole set, and a
  backed-up Photo is a Photo that left the phones.
- **WAL and ADR-0005's custom agent.** The original answer, kept as the fallback: it is a backup
  agent, a checkpoint and a restore path to own, where a journal mode and two include lines do the
  same job for a database this small.

**Several cameras:**

- **The Server picks the reading with the most Darts or the highest confidence.** It is a merge
  without its rules: a camera that takes a wall hole for a Dart would win. Phase 2 owns combining
  Angles.
- **Merging in this phase.** Phase 2's work, with its own gate on the merge; folding it in hides which
  half is blocking (`PLAN.md` rule 2).

**Keeping the Server alive:**

- **A foreground service** (type `connectedDevice` or `dataSync`), so the Server serves with its
  screen off. It needs its permission, a notification against ADR-0003, a Play declaration with a
  video, and `POST_NOTIFICATIONS` on Android 13. A charger and a dimmed screen cost none of it.

## Consequences

- **The app gets its first database**, and with it ADR-0001's gate, the five points in `DOD.md` on
  every schema change, and a backup that carries records for the first time. A schema version
  reaching testers is permanent.
- **A Photo is kept for the first time**, on the Server (and, under D5 (a), on every single phone),
  for the time D3 sets. Storage grows
  with use: about 0.5 MB a Photo, so an evening of 100 Visits with three cameras is about 150 MB.
- **Three hops instead of one** carry Photos, and the Pilot link carries Visit records too, each
  hop pinned and each a pair the owner made. The
  local-peer check and the pinned TLS stay what stands where the forbidden `INTERNET` once stood.
- **Two link versions live side by side.** The camera link at 1 and the Pilot link at 2, and the
  negotiation rule from 2 on; the camera link's frames are frozen until a change earns them a version.
- **A Pilot without its Server is a Player's phone without its cameras.** Fallback keeps every Visit
  scoreable, not every camera reachable.
- **A Server is a phone with its screen on.** It needs a charger for an evening and cannot be used for
  anything else while serving.
- **`CONTEXT.md` gains Server and Pilot**, and three entries change: the **Player's phone** says it
  is Server+Pilot in one; the **Mounted camera** takes a Photo when its Server or Player's phone
  asks, not only its Player's phone; **Pairing** covers a Mounted camera answering one Server or
  Player's phone, and a Pilot paired to one Server by the Server's QR or its text. The UI words
  follow D1.
- **Documents amended with it**: ADR-0001 (the first table, here), ADR-0005 (the database in the
  include-only rules), ADR-0009 (the promise and the camera link frozen at version 1), ADR-0008's
  2026-11-22 amendment (*the player's own phones* now three kinds of hop), `phase-1.md` D2, the
  privacy policy, `play-app-content.md`'s Data safety reasoning, `CLAUDE.md`'s opening paragraph,
  its stack table (*No database*) and layout, and `README.md`.
