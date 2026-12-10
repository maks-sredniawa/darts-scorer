# A player chooses each Photo sent to help train the model, it goes to a store the developer runs, and the phone that sent it can delete it

Written 2026-12-10, before any code of phase S ([`phase-S.md`](../phase-S.md)), from the owner's
answers to its *Decisions for the owner*, D1 to D18, given the same day, every one as recommended.
The screens are Fable's design review of 2026-12-10, folded into `phase-S.md` §3; D16 to D18 are its
open points. This ADR records what was decided and why; the mechanics it points to (the Worker's
order of writes, the screens' states, the copy, the tests) live in `phase-S.md` and are held to it.

## Context

Until this ADR no Photo leaves the player's own phones. ADR-0008's 2026-11-22 amendment, ADR-0009
(its Context, decisions 3 and 13) and ADR-0010 (decision 13) state it, and `CLAUDE.md`, `README.md`,
`docs/index.md` and the privacy policy repeat it, each naming phase S as the one planned exception.

What exists, and what this builds on:

- **`INTERNET` is already declared**, since phase G, for the links between the player's own phones.
  What keeps those links local is code: `isLocalPeer` (private, link-local and unique-local addresses
  only), mutual TLS pinned to Keystore keys, and no URL and no DNS lookup anywhere in the app
  (ADR-0009 decisions 3 and 12). `PLAN.md`'s paragraph expected phase S's ADR to bring `INTERNET` back
  for the whole app; phase G did that first, so this ADR adds only the sending's own part: **the
  first destination that is not a paired phone on the local network.**
- **The billing library's logging has no backend** (ADR-0009 decision 12): `transport-backend-cct`
  is excluded and `aab-permissions.py`'s `backend:` check holds it out. With a real HTTPS route in
  the app, that exclusion becomes the only thing between billing and a way out. Nothing here changes
  it, and ADR-0007 is owed nothing new unless it moves.
- **Data safety is *No data collected***, on Play's end-to-end-encryption exemption for the links
  (ADR-0009 decision 13). That exemption cannot cover a Photo sent to the developer, who is the
  recipient and can read it.
- **The model's main failure is the players' own Boards** (`phase-W.md` R4): decals, lighting and
  angles the public sets do not have. The owner's own Photos are one lever; a player's Photo,
  given by choice, is the only other.
- **There is no server to receive anything.** maksforge.com is a Cloudflare Worker serving static
  assets on the account that holds the zone; the store listing says *an offline app has no server of
  its own*.
- **Public copy already promises the shape**: `docs/index.md` says sharing will be off unless turned
  on, will ask before each Photo, will score the same either way, and that the privacy policy will
  say what is sent, where, and how to delete it before the feature reaches anyone. Each of those is a
  requirement here.
- **Testers are live** on the closed track since 2026-12-09, so whatever reaches a release build here
  reaches strangers mid-test, with a Data safety change.

## Decision

### 1. A Photo is sent only when the player picks it, after agreeing to the terms (D2, D3, D13, D18)

Nothing is sent unless all of these hold: consent of the current version is stored, the 18+ box was
ticked with it, the Photo was **taken in the app** (*Take a Photo* or a Mounted camera, never one
picked from the gallery), a Score is shown (read, or entered by hand), and the player tapped *Send*
on the sheet for this Photo or this selection. `ShareGate.maySend(...)` is that rule, a pure function
with its test (`ShareGateTest`), and the share client is constructed only by `ShareGate` after
`maySend` or `mayDelete` passes, so no code path reaches the network for sending without a tap.

- **Per Photo, plus a Remote's history** (D2 (b)): *Send for training* on the Visit on screen, and on
  a Remote whose Hub keeps a history, a multi-select of up to 10 of its Photos sent in one go, each
  shown on the sheet before it goes. Until phase H's C ships that history, (b) is (a). Nothing is
  ever sent by a switch, a queue or a rule: every Photo that leaves was picked at the moment it left.
- **Only Photos the app took** (D3). A picked Photo may be anyone's, or a public set's (DeepDarts,
  dartscribe, Roboflow), which would bring a second licence into training or a DeepDarts test Photo
  into it. A Visit entered by hand, with no Board found, can still be sent: those are the failures
  the model most needs.
- **Not without a Score** (D18): a *No Board found* Visit with no Score entered cannot be sent. It
  teaches nothing a label could check and is the likeliest to show something that is not a Board.
- **One Visit is at most one Sent Photo.** It is sent as it stands at the tap; a correction made
  afterwards is not sent, and *Send for training* does not come back for that Visit, even after a
  *Delete*.
- **Found only from Settings** (D13): a row *Help train the model* in the *Data* section, above
  *Restore default settings*, off by default, no badge. No card on the Visit screen, no prompt after a
  wrong reading, no dialog at launch: consent asked for on the main screen is consent nudged. The
  listing, the release note and `index.md` are where the request is made.
- **No reward**: no thank-you, no count, nothing unlocked. ADR-0007's rule for the tip holds for
  sending too.

### 2. What one upload carries, and nothing else

One upload is one Photo and one labels file, `phase-S.md` §2's table being the whole list (an
allowlist, held by `SharePayloadTest`):

- **The Photo**: the stored bytes exactly as `MediaFiles` wrote them, the `photos` kind, 2048 px on
  the long edge, q85, rotation baked in, no metadata. Nothing is re-encoded and nothing new strips
  anything; the test holds the sent bytes to having no APP1 segment.
- **The labels**: a random id made on the phone, whose first 8 characters are the Sent Photo's code;
  the SHA-256 of a 256-bit delete token; the consent version and the 18+ tick; a batch id for a
  multi-select send only; the UTC day; `versionName`, `versionCode`, both models' file hashes and the
  route taken; the source (`camera` or `mounted`); the first pass's Calibration points or `none`; the
  app's reading per Dart; the Darts as confirmed, each with how it got there (`kept`, `dragged`,
  `keypad`, `tapped`, `added-keypad`, `removed`, `miss`); and the Visit's Score, with whether it was
  entered by hand.
  *Amended 2026-12-10:* the Calibration points are the scoring pass's, the second pass's on the
  keypoint route, up to all 80, and a Visit with no Board is sent as `keypoint`: `phase-S.md` §2's
  amendment of that day.
- **Not sent**: the phone's model or Android version, the time of day, the location, the app's
  language, the player's name or address, anything from other Visits, and **no identifier that
  outlives the send**: no account, no player ID, no installation ID. A persistent ID would be a
  *Device or other IDs* line in Data safety and a way to profile a player, for no training gain.
- **The IP address** is seen by the endpoint, as by any server. The Worker uses it for the per-IP
  limit (decision 8) and stores it nowhere, and both the consent screen and the policy say so.
- **On a Remote**, the Board, the hashes and the route are the Hub's, carried by the Remote link,
  and the source comes from the Hub's taken-or-picked flag; a Remote never fills them from its own
  model. That costs the Remote link a version 3 (`VISIT` gains the Calibration points, the hashes and
  the route; `READ` the taken-or-picked flag) under ADR-0010 decision 6's rule, and the multi-select
  costs the `photo` table a column at schema version 2 under ADR-0001's rules; rows from before it
  read as *picked* and cannot be selected. Both are built with D's Remote half, after phase H's C,
  and ADR-0010 is amended then.

### 3. Where it goes: a Worker and an R2 bucket at `share.maksforge.com` (D1, D11)

- **The endpoint** is a Cloudflare Worker, `darts-scorer-share`, on the custom domain
  **`share.maksforge.com`** of the existing maksforge.com zone; the static-assets Worker that serves
  maksforge.com is not touched. It speaks `POST /v1/photos` (multipart: the Photo and the labels) and
  `DELETE /v1/photos/{id}` (the token in a header).
- **The store** is an R2 bucket, `darts-scorer-sent`, created with the **EU jurisdiction**, which
  Cloudflare fixes at creation and guarantees for storage. No public access, no `r2.dev` address;
  nothing in it is served anywhere. Objects are keyed by id, `photos/{id}.jpg` and
  `labels/{id}.json`, so a delete reads one key and lists nothing.
- **The Worker stores nothing but the two objects** and, for a deletion, a tombstone. No IP, no user
  agent, no headers; Workers' own logs stay off.
- **Its code is `share/` in this repository** (D11), TypeScript with its own lockfile and a
  `wrangler.toml` that names the bucket and the route and holds no secret, with `keep_vars = true`
  so a deploy keeps the kill switch as the dashboard left it. The repository is public, so a player
  can read exactly what the endpoint keeps. It is deployed by `share-deploy.yml`, run by hand, with a
  token limited to Workers and R2 on that account; its tests run in CI when `share/` changes.
- **The order of the Worker's reads and writes** is `phase-S.md` §5's and is part of this decision: an
  upload passes §7's size check, then checks the id (a repeat of a stored id with the same hash
  answers `201` without writing, before the kill switch and every other limit), then writes the
  labels, then the Photo, then looks again for a tombstone; a delete writes the tombstone first,
  removes the Photo before the labels, and re-reads the labels before its `204`. R2's strong
  consistency makes that order close the race between a `DELETE` and an upload of the same id inside
  the Worker (§5, *The race*), so **a deleted Photo is gone from the bucket by the `204`, or, for one
  whose upload was still in flight, by the end of that upload's request.**
- **Every refusal is the Worker's own and says so**: the header `Darts-Share-Refusal` with one word
  (`paused`, `full`, `rate`, `delete-rate`, `delete-full`, `conflict`, `invalid`) and the same word
  as the JSON body, answered before anything is written. The app trusts the header alone; a `503` or
  `429` without it is Cloudflare's, a proxy's or a captive portal's, and is read as the connection.

### 4. Two routes out, two guards (the client)

- **The link keeps its guard unchanged**: `isLocalPeer` and its test, mutual TLS pinned both ways.
  ADR-0009 decision 3's *the app makes no DNS lookup and holds no URL* becomes true of the link only.
- **The share route gets its own**: one constant, `ShareEndpoint.URL`, `https` on host
  `share.maksforge.com`, the only URL in the app; the client refuses any other.
  `ShareEndpointTest` holds the scheme and this exact host. Its DNS lookup is made only for a send or
  a delete the player asked for.
- **The client** is `ShareClient` over the platform's `HttpsURLConnection`, no library, as the link
  takes `SSLSocket`. The `POST` streams in fixed-length mode, so the connection cannot replay it on
  its own, and the client never retries by itself: every attempt is one the receipt counted
  (decision 7).
- **Ordinary certificate validation against the system trust store, no pinning.** Cloudflare rotates
  its edge certificates, and a pin that breaks silently breaks deletion with it.
- **Cleartext off** for the whole app: a `network_security_config.xml` with
  `cleartextTrafficPermitted="false"` in its base config, since `minSdk` 26 permits cleartext by
  default below API 28. The pinned link uses its own `SSLSocket` and `TrustManager`, which the config
  does not touch.
- **No permission is added.** `aab-permissions.py`'s reason for `INTERNET` becomes *the local links
  between the player's own phones (ADR-0009, ADR-0010), and the share endpoint only when the player
  sends a Photo (ADR-0011)*; its `backend:` check stays exactly as it is.
- **Nothing the app reads from the endpoint unasked**: no feature flag, no *sending paused* fetch.
  The kill switch answers the upload itself.

### 5. The consent (D8, D14, D17)

- **A screen of ordinary text under five headings**, titled *Help train the model*, saying first
  that agreeing sends nothing; that the whole Photo goes, with whatever is around the Board; that it
  is kept in the EU on storage rented from **Cloudflare**, named (D17); that **the internet address is
  seen and not kept** (D17); the licence in plain words, commercial use by anyone included; deletion,
  and that a model already released keeps what it learnt; deletion after five years; and a link to
  the privacy policy. The copy is `phase-S.md` §3's.
- **18 or over, ticked** (D8), never pre-ticked, matching the *Target audience* answer, so the
  Families policy stays out. A tick is not verification; the policy says a Sent Photo known to come
  from a minor is deleted.
- **I agree** and **Leave it off**, the same size, in the scroll after the tick box; *I agree* is
  disabled until the box is ticked. *Leave it off*, not *Not now*: the app never asks later.
- **Versioned and stored on the phone**: `share_consent_version` and `share_consent_date` in
  DataStore, so consent follows the player to a new phone with Android's backup as every preference
  does. *Restore default settings* touches neither the consent nor the receipts.
- **A new consent version** (the terms change: a new processor, a longer retention) hides *Send for
  training* until the player reads and accepts the new screen from the Settings row, which then opens
  with one line saying what changed. The app never interrupts a Visit or opens a dialog to ask.
- **Withdrawing is as easy as agreeing**: turning the switch off stops sending at once; only if
  anything was sent, a dialog offers *Keep them* or *Delete all*, neither error-coloured or focused
  first. Turning it on again shows the screen again, the box unticked.
- **Lawful basis**: the player's consent, which they can withdraw (GDPR Art. 6(1)(a)); it is also
  Play's *prominent disclosure* for this data (in-app, before collection, needing an affirmative tap).

### 6. The licence the player grants (D4)

A **grant to the developer**: non-exclusive, worldwide and royalty-free, to keep, label and use the
Photo and its labels to train and test the app's models, and to distribute models trained with it
under any licence, CC BY-SA 4.0 and commercial use included. The Photos stay the player's and are
**never published**, as a dataset or otherwise. The model file is already CC BY-SA 4.0 (ADR-0008,
2026-12-08), so the grant must allow redistribution under share-alike terms, by anyone, for any
purpose, with no attribution owed to each player and no non-commercial clause. **A deletion ends the
grant for future training**; a model already released keeps what it learnt, and the consent says so.

### 7. Keeping, failing and deleting (D5, D6, D9, D16)

- **Kept until the player deletes it, and at most five years from upload** (D5). `darts-ml shared
  expire` deletes anything older with every pull, and an R2 lifecycle rule at five years and a day
  backs it up in case the owner stops pulling. A Sent Photo found `unrelated` in review is deleted at
  review.
- **Deleting without an account** (D6): each upload has a 256-bit token, kept on the phone; the
  Worker keeps only its SHA-256. The receipts (the id and the token, the Visit's id, when it was
  sent, the Score and Darts in short, its state and its attempts) live under one DataStore key, so
  Android's backup carries them to the player's next phone (ADR-0005's amendment: they are the
  player's own and not a Photo; `BackupRulesTest` already holds no photo directory in the include).
  They are the *Photos you sent* list on the *Help train the model* screen: the date and time, the
  Score and Darts in short and the code (the id's first 8 characters) per row, no thumbnail, each
  with *Delete*, and *Delete all Photos you sent*. Rows past five years drop off. **By mail**, the
  code is enough for the owner to delete it with `darts-ml shared delete --code`; without the code, a
  Photo cannot be told from another player's, and the policy says so.
- **A mis-tap is reversible, without a timer** (D6, D16; WCAG 3.3.4): a row's *Delete*, and the
  *Delete* on the result just sent (D16, the one moment a single phone still shows the Photo), turn
  into *Deleted · Undo*; the `DELETE` goes when the player leaves that screen or the next Visit starts,
  never on a timer (WCAG 2.2.1), as a flag on the receipt that outlives the screen and a dead
  process. *Delete all* is confirmed once instead and sent at once.
- **A failed send says so while the Visit is on screen, and nothing is queued** (D9): *Try again*,
  which reuses the receipt's id and token, so a retry after a lost answer is the same upload. No
  outbox, no retry at the next start: ADR-0003's amendment schedules nothing, and an outbox would be
  the first Photo kept past the next Visit on a single phone. A Hub's history keeps its Photos for 30
  days, so a Remote can send one later from there.
- **The receipt is written before the request**, marked unconfirmed, and becomes *sent* only on the
  Worker's `201`. A Worker refusal removes it only when it answers the receipt's first attempt; any
  other answer, a timeout or a lost connection keeps it unconfirmed, so a Photo that arrived while its
  answer was lost is always deletable. An unconfirmed receipt is never shown or counted as sent.
  `phase-S.md` §3, *The states*, is the full rule and `ShareReceiptsTest` holds it.
- **A delete of an id the Worker does not hold answers `204` and writes its tombstone**, so the
  endpoint never confirms which ids exist, and an upload of that id that arrives later is refused
  `409`. Such deletes carry no token the Worker can check, so they have their own limits (100 an hour
  from one IP, 5,000 a day); a delete of a stored id counts against neither, so a player's own Photos
  stay deletable whatever a flood does.
- **After sending is turned off**, for a player or for everyone, the endpoint stays up for deletes:
  the kill switch touches no `DELETE`.

### 8. Abuse: the endpoint refuses what is not a Photo the app made (D12)

The endpoint is public and its protocol is in a public repository. The Worker's limits, before
anything is written, are `phase-S.md` §7's: a body of at most 3 MB and a photo part of at most
2.5 MB; a JPEG whose first SOF is no larger than 2048 px on either edge, with no APP1 segment; labels
that parse as schema 1 with only §2's fields, each in range; **20 uploads an hour from one IP** (the
multi-select's 10 is half of it, so a mobile network's shared address leaves room for a second
sender); **1,000 uploads a day** in all, which is also the cost ceiling; and a **kill switch**, a
Worker variable flipped from the dashboard without a deploy, that answers `503` to every upload of a
new id. Each refusal writes one Workers Analytics Engine point holding its word and the day, and
nothing else, so refusals can be counted with the logs off.

**No Play Integrity, no CAPTCHA, no key in the app.** Integrity needs a closed Play services library,
a new Data safety line, and fails on a phone without Play services, which a spare phone may be; a key
in an app is public the day the app is. What gets past the door is stopped by the review before
training (decision 9), and nothing in the bucket is ever served, so the endpoint cannot distribute
anything.

### 9. Into `DARTS_DATA`, inside the fence (D7)

- **`darts-ml pull-shared`** brings Sent Photos into `$DARTS_DATA/shared/` as a new source, `shared`,
  beside `phone-captures`, dartscribe, the Roboflow sets and DeepDarts. Every pull first applies the
  tombstones (a deleted id leaves `shared/`, every label and every manifest) and then cleans the
  bucket of whatever a Worker request that died between its steps left, from listings alone
  (`phase-S.md` §9). While sending is on, the owner pulls at least weekly, and keeps the sync running
  for as long as the bucket holds a Sent Photo.
- **Nothing unreviewed trains.** `darts-ml shared review` marks each Sent Photo `board`, `no-board`
  (kept as a hard negative) or `unrelated` (deleted at once, with a tombstone). Training refuses an
  unreviewed, `unrelated` or tombstoned Sent Photo, and every step that reads the training manifest
  runs the tombstone sync first and refuses to start if it cannot reach the bucket, so a deletion
  reaches the next run whatever the owner remembers.
- **The fence of ADR-0008's 2026-12-09 amendment stays shut.** A Sent Photo is never part of the
  marked Visits' test set and never read by `evaluate-marked`. A Sent Photo within 8 bits of pHash of
  a `phone-captures` Photo is dropped as the owner's own, and one matching DeepDarts, dartscribe or a
  Roboflow set is dropped too.
- **Sent held-out**: Sent Photos are clustered at pull time (pHash within 8 bits, or the same
  Calibration points; a batch is always one cluster), and one cluster in five, by a hash of its
  earliest id, is read beside each candidate and never trained or chosen on. A cluster never
  straddles the split and keeps its side when it grows.
- **Labels start from what was sent**: the confirmed Score is trustworthy, a `keypad` Dart's position
  is a bed's centre and is re-placed by hand in `darts-ml review`.
- **The owner labels them, no one else** (D7 (b)): no Fable, no Anthropic API, no other service sees a
  Sent Photo in 1.0. Adding one later means the policy changed first and the consent version bumped.
- **Each manifest line records its consent version**, and a version this ADR has not allowed for
  training is refused. Version 1 is the terms of decisions 5 and 6.

### 10. Play's declarations, and when the paperwork merges (D10, D15)

- **Data safety moves to *collected*** for the first time, for every player, whether or not they
  ever send, since the form describes the app: **Photos** and **Other user-generated content** (the
  corrected Darts and Score), each collected, not shared (Cloudflare is a service provider), optional,
  encrypted in transit, deletion requestable, for **App functionality**; *Analytics* is declared as
  well if Play's definitions, re-read in checkpoint C, lean that way, since over-declaring a purpose
  is allowed and under-declaring is not. The links' end-to-end-encryption reasoning stays for
  everything else (ADR-0009 decision 13, ADR-0010 decision 13).
- **Cloudflare is named as processor** in the policy, under its Data Processing Addendum: the bucket's
  EU jurisdiction covers where a Photo is stored, not where the request is handled, which may be
  outside the EU; the policy names the transfer basis read on the day.
- **Content rating and target audience are unchanged**: a Sent Photo goes to the developer, never to
  another user; the audience stays 18 and over.
- **The paperwork merges one release before the feature** (D15), as phases G and H did: the privacy
  policy is served within about 15 minutes of a merge to `main`, Play cross-checks it with Data
  safety, and testers are live. The policy says what is coming in words true before and after the
  feature ships. The Console's Data safety changes with the upload that carries the feature.

## Alternatives

**Where a Sent Photo goes (D1):**

- **The share sheet, to the support address by mail.** It looks free of a server but sends the
  player's name and mail address with every Photo, lands in the owner's Gmail (so Google holds it),
  caps at 25 MB, cannot be deleted from the app, and is still arguably *collected* in Play's sense,
  since the app builds the payload for the developer. `play-app-content.md`'s reasoning for the
  support mail holds for a mail the player writes, not for one the app prepares.
- **A third-party dataset host** (a private Hugging Face dataset, Roboflow's upload API). A third
  party keeps the Photos under its own terms, and consent, deletion and the fence stop being the
  app's own.
- **A server the owner runs.** A machine to patch and keep up, and the IP address seen all the same.
- **No sending in 1.0.** Honest, but it leaves the only lever on the model's main failure, the
  players' own Boards, unpulled.

**What the player chooses (D2, D3, D18):**

- **An evening switch** that sends every Visit confirmed in the next hours. It is the automatic
  sending `PLAN.md`'s *Not in this plan* rules out, and breaks `index.md`'s published *"it will ask
  before each photo"*.
- **Per Photo only, never from a history.** Every Photo is still picked under (b); the history is how
  an evening is covered without a switch.
- **Photos from the gallery too.** Ownership, and public sets' Photos entering training under a
  second licence or across DeepDarts' test split.
- **A Visit with no Score, the Photo alone.** Nothing confirmed to check a label against, and the
  likeliest to be of something that is not a Board.

**The licence (D4):**

- **The Photo under CC BY-SA 4.0 or CC BY 4.0, or CC0.** Each would let the developer, or anyone,
  publish Photos of players' homes, which nobody needs and the consent would have to warn about.
- **Any non-commercial term.** It would contradict the model's CC BY-SA 4.0.

**Keeping and deleting (D5, D6, D9, D16):**

- **A fixed term alone, or until the model no longer needs it.** A player can neither act on the
  second nor read it as a date; a term with deletion on demand is what GDPR's storage limitation
  wants, and five years covers several model generations.
- **Deletion by mail only.** With no account, a mail cannot prove whose Photo it is; the token on
  the phone is the proof, and the code is the mail route's fallback.
- **A confirmation on each row's *Delete*, or an undo on a timer.** A dialog per row is friction a
  list of many does not need; a snackbar that times out is a time limit (WCAG 2.2.1). The `DELETE` is
  held until the player leaves instead.
- **Deleting only from the list.** On a single phone the list has no picture left to show; the
  result just sent is the one place a player sees what they delete.
- **An outbox retried at each start** (D9). Nothing is scheduled (ADR-0003), and it would be the
  first Photo a single phone keeps past the next Visit, for a reason the policy would have to
  explain.

**The client and the endpoint:**

- **Pinning the endpoint's certificate.** Cloudflare rotates edge certificates; a pin that breaks
  silently breaks deletion.
- **An HTTP library** (OkHttp, Ktor). A dependency for two requests, where `HttpsURLConnection`
  does both and the link already takes the platform's TLS.
- **The Worker's code in a private repository** (D11). The public one lets a player read what the
  endpoint keeps, which is the point; no secret lives in it.
- **Play Integrity on each upload** (D12): decision 8.
- **A remote flag the app fetches** to pause sending. A connection the player did not ask for; the
  kill switch answers the upload itself.

**Labelling and finding the feature (D7, D13, D17):**

- **Fable labelling Sent Photos through Anthropic's API** (D7 (a)). A second company in the policy,
  for a volume a dozen testers do not reach; open later, with the policy changed first and the
  consent version bumped.
- **A one-time card on the Visit screen**, as the tip's. More Photos, but consent nudged from the
  main screen, and the first thing a later session would reach for when the bucket looks empty.
- **Cloudflare and the IP address in the policy only** (D17). Leaving them off the screen the player
  agrees on makes *Only the developer looks at it* read as more than it is.

**The words (D14):** *shared photo* and *Share*, because Android's share sheet reads as sending to a
friend and is already the word for passing a pairing QR's text; *upload*, *donate*, *contribute*,
*Improve the app*; *terms of service*; and any thank-you word.

## Consequences

- **The first server.** The app has, for the first time, a destination that is not one of the
  player's phones, run by the developer on Cloudflare, with an account, a bucket, a deploy workflow
  and a weekly pull to keep. A player who never turns sending on makes no connection beyond their own
  network, as before, and scoring is the same either way.
- **Data safety says *collected* for everyone**, and the promise in `CLAUDE.md`, `README.md`,
  `index.md`, the listing and the privacy policy is rewritten from *never leave* to *leave only when
  you send one*. Every sentence sending makes false is replaced, not left beside the new one
  (`phase-S.md` §8 lists them).
- **The billing exclusion carries more weight.** With an HTTPS route in the app, a dependency bump
  that brings `datatransport`'s backend back would have somewhere to send; `aab-permissions.py`'s
  `backend:` check is what fails that upload.
- **Cloudflare sees each sender's IP address** in transit, at its nearest location, inside the EU or
  not. The Worker stores none, and the policy says so and on what transfer basis.
- **A released model is not recalled** when a Photo is deleted; the consent and policy say it, and
  the Photo is not used again.
- **A lost phone without Android's backup loses its delete tokens**, and a mail without the code
  cannot be matched to a Photo. The five-year limit is the backstop.
- **The 18+ tick and *nothing private in it* are the player's word.** The review is the only check.
- **A Worker request that dies between its steps can leave objects behind**, always beside a
  tombstone or as labels with no Photo; the tombstone sync removes them within a week while it runs
  (`phase-S.md`, *Known gaps*).
- **Every Sent Photo costs the owner a review**, and its `keypad` Darts a hand placement. Volume will
  be small; the owner's own Mounted camera Photos stay the main data.
- **Costs are bounded by the free tiers while volume is small**: about 20,000 Sent Photos fit R2's
  free 10 GB, and the two global caps hold the worst case under its free operations; Workers Free's
  100,000 requests a day is the real ceiling, past which Cloudflare refuses without the Worker's
  header and the app keeps the receipt unconfirmed. Cloudflare has no hard spending cap, so a billing
  alert at 1 USD is set (`phase-S.md` §6).
- **A Remote's sending costs two versions**: the Remote link's 3 and, for the history, the schema's
  2 with a tested migration (decision 2).
- **`CONTEXT.md` gains *Sent Photo* and *consent*.** In the UI the verb is *Send*, the row and the
  consent's title *Help train the model*, and the action on a Visit *Send for training*. The route
  keeps the *share* name the owner's answers gave it (`share.maksforge.com`, `share/`, `ShareGate`,
  `darts-ml pull-shared`): those name the way out, never the Photo, which is a **Sent Photo** in code
  and copy alike.
- **Documents amended with it**, per `phase-S.md`, *Documents this phase amends*: ADR-0008 (the
  promise gains *unless the player sends one*, *Training data* gains Sent Photos, the 2026-12-09 fence
  gains decision 9's rules); ADR-0009 (decision 13's Data safety answer and the Context's *there is no
  server* get a dated pointer here, and decision 3's *no DNS lookup, no URL* is the link's alone);
  ADR-0010 (decision 13's pointer, and decisions 6 and 7 when D's Remote half is built); the privacy
  policy, `play-app-content.md`, `store-listing.md`, `index.md`, `README.md`, `CLAUDE.md`,
  `docs/_config.yml`'s comment, `RELEASING.md`, `aab-permissions.py` and `ml/README.md`'s licence
  table. ADR-0005's *A cloud sync of our own* is not reopened: a Sent Photo is a copy for training,
  not the player's data kept for them. ADR-0007 is owed nothing unless the billing exclusion moves.
