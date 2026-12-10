# Vocabulary

<The words this app uses, and the ones it does not. Fill this in early — it is cheap now and
expensive later, because a name that is wrong in the model is wrong in the schema, the UI copy, every
translation of it, and the URL scheme.>

**The rule this file exists to enforce: one concept, one word, everywhere.** The entity, the DAO, the
route key, the string resource and the sentence in the UI all use it. When the domain word and the
user-facing word genuinely differ, both are written here with the difference stated.

## The domain

| Term | Means | Not |
| --- | --- | --- |
| **Board** | the regulation steel-tip dartboard (ADR-0008) | target, dartboard in code |
| **Dart** | one dart stuck in the board, as found in the photos | arrow, throw, hit |
| **Visit** | the darts one player throws in a turn, usually three, and their total | turn, round, throw |
| **Photo** | one picture of the board after a Visit; a Visit may need several | image, shot, frame |
| **Sample Photo** | the bundled Photo of the owner's Board a new player can try the app on, offered while no Visit is scored (docs/phase-3.md D5); never counted, kept or sent to a Hub | demo, example, test photo |
| **Angle** | the direction a Photo is taken from. *Another angle* is what the app asks for when it is unsure | view, side |
| **Entry point** | where a Dart's shaft enters the Board; the only point that is scored | tip, hit point |
| **Rear point** | where a Dart's flight meets its shaft, on the Dart's axis: the end opposite its Entry point, which the whole-dart model finds beside it (ADR-0008, 2026-12-08). Label files call it `back` | back, tail, flight end, a flight's corner |
| **Calibration point** | a point on the Board's wires whose position is known, used to map a Photo onto the Board | keypoint, anchor, marker |
| **Capture session** | one phone, one kind of light, one day: the Photos taken together at the Board, and the unit the Held-out set is drawn in (`s01`, `s02`, …). For a Mounted camera, one camera at one position: moving the mount starts a new session (widened 2026-11-22, ADR-0009) | session alone, which a game may want later; rig |
| **Mounted camera** | a spare phone running this app in its camera role, fixed beside the Board, that takes a Photo when its Player's phone or its Hub asks (ADR-0009, ADR-0010) | webcam, IP camera, remote camera, server, slave |
| **Camera n** | one of a Hub's or Player's phone's Mounted cameras, *Camera 1* to *3*, numbered by pairing order and kept when another is unpaired or made main; a Photo is stored at its number less one (`phase-H.md` §5, §7). Polish *Aparat n* | camera index, slot, the first camera for the main one |
| **Main camera** | the Mounted camera whose Photo scores a Visit, chosen on the Hub or Player's phone and kept apart from the numbering; when it sends nothing or finds no Board, the next camera that found one scores in its place, and *Score with this camera* changes one Visit only (ADR-0010 decision 4, `phase-H.md` §5) | primary camera, default camera, the counting camera, which is whichever scores this Visit |
| **Player's phone** | the phone the player holds, which asks a Mounted camera for a Photo and scores it; without a Mounted camera, simply the phone. It is a Hub and a Remote in one, and the default role. The UI says *your phone* | main phone, host, master, client |
| **Pairing** | the one-time step that makes a Mounted camera answer one Player's phone or Hub only, and a Remote talk to one Hub only. A camera scans the QR shown on its phone; a Remote scans the QR shown on its Hub, the reverse way round. Either QR's text, shared and pasted, does the same. *Unpair* undoes it | linking, bonding (Bluetooth's word), connecting, which is what a paired phone does each time |
| **Hub** | a phone left by the Board on a charger, its screen on, that pairs with one Remote and up to three Mounted cameras, reads every Photo and keeps the Visits and, for 30 days, their Photos (ADR-0010). The UI says *hub* | server, base, station, host |
| **Remote** | the phone the player holds when a Hub does the work: it takes the Photos, shows and corrects the result and browses the Hub's history, and reads on its own only while its Hub cannot be reached (ADR-0010). Polish *pilot* | pilot in English (only the Polish UI says *pilot*), controller, client, remote camera (a Mounted camera is never one) |
| **Held-out set** | the Capture sessions never trained or tuned on, against which the bar for phase 1 is read | test set |
| **Validation sessions** | the training Capture sessions set aside to choose between models (`s09` and `s14`, phase-M2.md D5): never trained on, and never the Held-out set, which no choice is made on | validation set, dev set |
| **Hand point** | one of the four Calibration points clicked by hand on a Photo, from which pre-fill projects the rest | anchor, which *Calibration point* already rules out |
| **Score** | a Dart's value (e.g. *treble 20*, 60) or a Visit's total | points, result |
| **Bed** | one scoring area of the Board: a segment's single (each segment has two), double or treble, the outer bull or the bull. A Dart corrected on the keypad is drawn at its bed's centre, one whose ring was dragged where it was dropped; a Miss has no bed, so it stays where it was or was tapped | area, zone, field. The UI never says it: the keypad says *Ring* and *Number* |
| **Miss** | a thrown Dart that scored 0, outside the double ring | removed, which is a Dart that was never there |
| **the app's reading** | the app's own point, Score and unsure flag for a Dart, kept through every correction so *Back to the app's reading* can restore them: the model's, from one Photo, and the merged one when a Visit's Photos are merged (docs/phase-2.md §2, §3); in code `DartRead`, held as `ShownDart.read` | the original, the prediction, in the UI |
| **unsure** | a Dart shown with *Check*, for one reason: below the model's confidence of 0.5 (docs/phase-1.md §3), or, once Photos are merged, the Photos disagreeing on its bed, on a wire, or seen in one Photo only (docs/phase-2.md §2) | low confidence, in the UI |
| **Sent Photo** | a Photo taken in the app that the player chose to send, with its Darts and Score as they left them, to the developer's store to help train the model (ADR-0011); kept until the player deletes it, and at most five years. Its **code** is its id's first 8 characters, the one thing a player quotes to have it deleted by mail. The UI verb is *Send*, the Settings row and the consent's title *Help train the model*, the action on a Visit *Send for training*, the list *Photos you sent*. The route out keeps the name *share* (`share.maksforge.com`, `share/`, `ShareGate`, `darts-ml pull-shared`); the Photo itself is `SentPhoto` in code | shared photo, share (Android's share sheet), upload, donation, contribution, and any thank-you word beside it |
| **consent** | the player's agreement to one version of *Help train the model*'s terms, with the 18+ box ticked (ADR-0011): stored on the phone with its version and date, needed again when the version changes, withdrawn by turning the switch off. The UI says *the terms*; agreeing sends nothing | terms of service, opt-in in the UI, permission, which is Android's |
| **Tip** | a one-off payment to the developer through Google Play that **unlocks nothing** (ADR-0007). The Visit screen mentions it once, and the answer follows the user to a new phone; Help and feedback offers it for good | donation, support the project, premium, supporter |
| **Scoreboard** | the last Visit's Score and its Darts on a drawn Board, shown large on a Second screen while the phone keeps the controls; never the Photo (`docs/phase-T.md`) | big screen, TV mode, dashboard |
| **Second screen** | a TV or monitor connected to a phone by an HDMI cable or the phone's wireless display, which Android offers the app as a presentation display. The UI says *second screen* | TV, monitor, cast, display, external display |

## Words we deliberately avoid

- **"tip"** means the payment (ADR-0007) and nothing else; `tip/` is the billing package. The part of
  a Dart that enters the Board is never its tip: where it enters is the **Entry point**. The board
  types *steel-tip* and *soft-tip* are the only other place the word appears.
- **"share"** in the UI means Android's share sheet, never sending a Photo for training: that is
  *Send*, and the Photo a **Sent Photo**.

## Naming conventions in code

Some names in this codebase are deliberately generic — `AppTheme`, `AppPreferences`,
`AppContainer`, `MainApplication`, `MainActivity`. They stay correct whatever the app is called, so
renaming the app is a package move rather than a repo-wide find-and-replace. Don't rename them to
match the product; name the *domain* types after the domain instead.
