# Phase T — Your last Visit, large, on a screen across the room

Sequence lives in [`PLAN.md`](PLAN.md); the live worklist lives in [`DOD.md`](DOD.md). This phase
writes no ADR: the one choice an ADR would hold, Android's `Presentation` over Google Cast, is
settled in `PLAN.md`'s paragraph, and its reasons are restated nowhere else. It relies on ADR-0003
as amended on 2026-11-12 (nothing posted, no foreground service), which it does not reopen (D13),
on ADR-0006 (colours from the theme) and on `phase-1.md` §3 (the unsure marker, reused). It builds
on phase H's roles for checkpoint C. [`CONTEXT.md`](../CONTEXT.md) is owed two words,
**Scoreboard** and **Second screen** (§6), added in checkpoint A.

**T** for the TV the owner has. The letters in use are 0, M1, M2, P, 1, G, W, H, 2, T, S, 3 and N.

**What closing this phase means.** Today the Score of a Visit is on the phone in the player's hand
and nowhere else; a player who wants the room to see it mirrors the whole phone, Photo and controls
included. After this phase a player with a **Second screen** (a TV or a monitor connected to the
phone by an HDMI cable or by the phone's wireless display) can turn on the **Scoreboard**: the last
Visit's Score and its Darts on a drawn Board, readable from across the room, never the Photo, while
the phone keeps the controls and its Visit screen as it is. A player with no Second screen sees one
Settings switch and nothing else. The difference a device can be asked about: **with the switch on
and the owner's TV connected, `adb shell dumpsys display` lists a presentation display, the TV
shows the drawn Board and the Visit Score within a second of the result on the phone, the room
reads the Score from 4 m, and pulling the cable changes nothing on the phone but its chip (R1, R6,
R8).**

**This file opens the phase.** The PR that adds it points `PLAN.md`'s paragraph at it and adds its
boxes to `DOD.md`. It also says here, first, where `PLAN.md`'s paragraph is now wrong or short:

- **"It may land on either side of the door."** The door moved on 2026-12-09: 0.5.0 is on the
  closed track, so phase T reaches testers mid-test, like everything else now. It asks for nothing,
  so that costs nothing in the Console.
- **"No Photo is sent to a wireless Second screen."** True of the app, and the app is all it can
  promise, so it holds only while the Scoreboard shows. While the Scoreboard is not showing, a Second screen shows whatever the system puts there,
  which is usually a mirror of the phone, the Photo on the Visit screen included; and while the system
  camera or the Photo Picker is in front, the Scoreboard may not be showing at all (§1, fact 1). The
  copy says *The Photo is never shown there* of the Scoreboard alone, and the readings say what the
  system does around it.
- **The paragraph knows nothing of the Hub**, which phase H planned the day before. Checkpoint C says
  which phone drives the Second screen when there are several (D10).

---

## Decisions for the owner

**Answered 2026-12-10: every recommendation taken.** D1 to D14 are the questions Fable's design
review (§2, 2026-12-10) put to the owner, each with its answer as the recommendation except D14,
where the plan's review found Fable's button leads to Google Cast on a Pixel; D14 is answered as
this plan recommends. D15 is this plan's own, as phase H's D2 was: the hardware the readings need.
Its recommendation is taken, but the hardware is still to be named, and nothing in A starts before
it is. D1 to D14 shape A and B, and the plan below is written on these answers. **On 2026-12-10 the
owner waived the real-hardware gate for B**, "no matter which tv" (§1): B is built without waiting
for D15's hardware, and R1 to R5 become readings on the released version.

| # | Decision | Options | Recommendation | Owner |
| --- | --- | --- | --- | --- |
| **D1** | **What the Scoreboard shows** | (a) the last Visit only; (b) a running total; (c) a list of recent Visits | **(a)**, Fable's. A running total means nothing without a game, and a Player's phone keeps no Visits to list (phase H's D5 (b)). The first addition, later, is one quiet line *Before: 60 · 45 · 100* | As recommended: (a), the last Visit only |
| **D2** | **The Second screen's theme** | (a) always dark; (b) the phone's theme | **(a) always dark**, Fable's: a lit white field across a dim room glares, and a static bright image burns in. `DarkAppTheme`, the camera role's | As recommended: (a), always dark |
| **D3** | **The drawn Board's colours** | (a) a schematic in the theme's neutrals; (b) a board's red, green, black and cream | **(a)**, Fable's. It reads as a diagram, not a photo, and its colours come from `MaterialTheme` (ADR-0006) rather than four literals | As recommended: (a), a schematic in the theme's neutrals |
| **D4** | **How a Dart is marked** | (a) its Bed filled as well as its Entry point; (b) the Entry point alone | **(a)**, Fable's. From 4 m a dot is lost and a filled Bed is not; the dot and the numbered badge keep it from being colour alone | As recommended: (a), the Bed filled as well as the Entry point |
| **D5** | **Text sizes** | (a) fractions of the Second screen's height, outside the type scale and the phone's font scale; (b) the type scale in sp | **(a)**, Fable's, the phase's one stated exception to the type scale. A TV reports whatever density it likes, and the phone's font scale is for the phone in the hand | As recommended: (a), fractions of the Second screen's height |
| **D6** | **During a reading** | (a) clear the last Visit; (b) dim it | **(a) clear**, Fable's: a dimmed old Score read from 4 m is read as the new one | As recommended: (a), clear |
| **D7** | **Which failures the Scoreboard shows** | (a) *No Board found* shown, camera and link errors not; (b) every failure; (c) none | **(a)**, Fable's. *No Board found* is the Visit's result; a camera or link error is the phone's business, and the room goes on seeing the last Visit | As recommended: (a), *No Board found* only |
| **D8** | **When the Second screen comes back** | (a) the Scoreboard resumes by itself, a polite announcement on the phone, no dialog; (b) a dialog asks | **(a)**, Fable's. The switch is the player's standing answer | As recommended: (a), resumes by itself |
| **D9** | **Offering the Scoreboard** | (a) off by default, and a chip *Show the Scoreboard* while a Second screen is connected and the switch is off; (b) on by default; (c) Settings only | **(a)**, Fable's. A player who mirrors on purpose is not overridden, and a player who did not know is told once per connection, on the screen they are on | As recommended: (a), off by default, with the chip |
| **D10** | **With a Hub** | (a) whichever phone has the Second screen drives it, no coordination; (b) only the Hub | **(a)**, Fable's: the help text recommends the Hub (it stays put, on a charger, and reads first); a Remote may drive one (Miracast, in practice); a Mounted camera may not | As recommended: (a), whichever phone has the Second screen |
| **D11** | **Keeping the phone's screen on** | (a) on while the Scoreboard shows and is awake, released at Sleep; (b) never; (c) always | **(a)**, Fable's, subject to R5's verdict (§1, fact 4): if a sleeping phone freezes the Scoreboard or takes the wireless link with it, the screen stays on and dims instead | As recommended: (a), on while shown and awake, subject to R5 |
| **D12** | **Idle stages** | Rest at 2 min and Sleep at 10 min; other times | **Rest at 2, Sleep at 10**, Fable's, tuned on the owner's TV (R7) | As recommended: Rest at 2, Sleep at 10 |
| **D13** | **If the platform hides the Scoreboard while the system camera is in front** (§1, fact 1; only if R2 finds it does: the app itself keeps the Scoreboard up through a stop, §3) | (a) leave it to the platform, the player told in the help text; (b) a foreground service and its notification to hold a Scoreboard of its own | **(a)**, Fable's. (b) is what ADR-0003's amendment removed: `FOREGROUND_SERVICE`, `POST_NOTIFICATIONS`, a Play declaration with a video. A Mounted camera or a Hub never sends the Player's phone to the system camera | As recommended: (a), left to the platform and the help text |
| **D14** | **How the player is pointed to the system's wireless display** | (a) the help text alone, no button; (b) a *Wireless display settings* button opening `Settings.ACTION_CAST_SETTINGS` | **(a)**, this plan's after review; Fable's was (b). On a Pixel that action opens Google Cast, which only mirrors (*Known gaps*), so the button would lead a player to the Photo on the TV while the app says *No second screen connected*; and no public API says whether a phone's cast screen offers a wireless display that gives a presentation display, so the button cannot be shown only where it works. The help text says where to connect and that a Chromecast mirrors | As recommended: (a), the help text alone, no button |
| **D15** | **The hardware for the readings** | the owner's Xiaomi 24115RA8EG and Redmi Note 8 Pro, the owner's TV, any monitor, a USB-C to HDMI adapter, another phone with video out | **The Xiaomi over Miracast to the owner's TV for every reading, and a cable leg on whichever phone has USB-C video out**. Both of the owner's phones are probably USB 2.0 with no video out; R1 reads it rather than assuming. A cable leg with no phone to take it is read on the emulator alone and named in *Known gaps*. Still to be named: the TV's make, whether it has screen mirroring (Miracast), and whether any phone or monitor at hand takes a cable | Recommendation taken: the Xiaomi over Miracast, and a cable leg where a phone has video out. **The hardware is still to be named**: the TV's make, whether it has Miracast, which phone has USB-C video out. No longer holds B back: waived 2026-12-10 (§1) |

---

## 0. What this phase inherits

- **The Visit screen's state** (`ui/visit/`): `VisitPhase` (`Empty`, `Reading`, `NoBoard`, `Scored`,
  `Entered`), `ShownDart` with its `number`, `at`, `score`, `unsure`, `corrected`, `moved` and
  `filled`, the Visit's `toBoard` homography, and `MountedCameraUi`'s `capturing`. Everything the
  Scoreboard draws is already in that state; it needs no reading of its own. A Mounted camera's
  *Take with the mounted camera* is not `Reading` until the Photo arrives, which is why *Taking the
  Photo…* is a state of its own.
- **The marker's grammar** (`phase-1.md` §3): the dashed ring and the `tertiaryContainer` badge of
  an unsure Dart, the badge alone at a Bed's centre for a keypad correction, the solid ring kept for
  a dragged one, and `badgeBeside` (`ui/visit/MarkerSpot.kt`), which places a badge at 45° clear of
  the others. *Shape and text, never colour alone (phase T reuses this).*
- **The Board's geometry** (`scoring/Board.kt`): the Beds, the wires, `bedCentre`, `point`, the
  segment order. The drawn Board is drawn from it, so it cannot disagree with the Score.
- **`DarkAppTheme`** (`theme/Theme.kt`): the dark scheme whatever the phone's setting, already used
  by the camera role's screen. **`camera/DimTimer.kt`**: the camera role's idle rule and the status
  line that moves each minute, the model for Rest and Sleep.
- **No database on a Player's phone** (phase H's D5 (b)): the last Visit is all there is to show.
- **Testers on 0.5.0** since 2026-12-09: any `feat:` reaches them within a release.
- **The asymmetry that shapes the phase.** Everything drawn can be read on an emulator, whose
  *simulated secondary display* (`overlay_display_devices`) is a real presentation display to
  Android. What a real phone does around the Scoreboard cannot: whether the owner's phones can drive
  a Second screen at all, what the TV shows while the system camera is in front, whether Miracast's
  Wi-Fi Direct slows the local link, what the TV's overscan cuts and what a sleeping phone takes with
  it. Those are the four platform facts of §1, to be read on real hardware before B; the owner
  waived that on 2026-12-10, and R1 to R5 are read on the released version instead (§1).

## What is in, and what is deliberately not

**In:** the Scoreboard, drawn through `Presentation` on the first presentation display, as §2
describes it: the drawn Board, the Visit Score and the Dart rows, every state of §2's table, Rest
and Sleep; the projection from the Visit's state to the Scoreboard's; Settings' *Second screen*
section with its switch, status line and help text; the Visit screen's chip and the live region
for the two announcements; keeping the phone's screen on while it shows; no Scoreboard on a phone
in the Mounted camera role (B); the Hub, the Remote and several cameras (C); the copy in English and Polish; the two `CONTEXT.md` words; the
privacy-policy and listing lines.

**Not in, each with a reason:**

- **Google Cast.** `PLAN.md`'s paragraph says why.
- **A foreground service to keep the Scoreboard up if the platform hides it while the system camera
  is in front** (D13). ADR-0003's amendment removed `FOREGROUND_SERVICE` and notifications; one gap
  on one path, if R2 finds it, does not buy them back.
- **A running total, a game, legs, 501, players** (D1). A total is meaningless without a game, and a
  game is a feature of its own.
- **A list of recent Visits.** A Player's phone keeps none (phase H's D5 (b)), and a Hub's history
  is browsed on the Remote. *Before: 60 · 45 · 100* is the first addition when one is wanted.
- **Controls on the Second screen**, a TV remote's keys or a touch monitor. The phone holds the
  controls; a Presentation is a picture.
- **Sound.** Nothing is told by sound alone, and nothing is told by sound at all: a room with a
  darts match in it has enough.
- **Choosing among several Second screens.** The first presentation display Android lists is used;
  two TVs on one phone is not a case anyone has.
- **A Scoreboard driven by a Mounted camera** (D10). It is fixed by the Board with its screen dimmed
  and its own job; its Settings row says where the Scoreboard is shown from.
- **Coordinating which phone drives the Second screen** (D10). Each phone drives the screen
  connected to it.
- **`FLAG_SECURE` on the Visit screen** to keep the Photo off a mirrored screen. It would also block
  the player's own screenshots and the readings' `screencap`, and mirroring is the player's own
  choice, made in the system.

**The tempting one: show the Photo on the Second screen.** It looks like a free upgrade: the Photo
is right there, the room would love to see the Darts in the Board, and a cable carries no radio. It
is left out because over Miracast the Photo would leave the phone through the system's radio to a
device the app never paired, against the constraint `CLAUDE.md` opens with, and the app cannot tell
a cable from a wireless display reliably enough to promise the difference. The drawn Board says
where every Dart is, at a size the room can read; a Photo at 4 m says less. **The Scoreboard's state
has no field that can hold a Photo** (*Tests*), so adding one is a visible change to a type, not a
line in a composable.

---

## Checkpoints

| | Checkpoint | Merges | Depends on |
| --- | --- | --- | --- |
| **0** | **This plan**: `PLAN.md`'s paragraph pointed here, `DOD.md`'s boxes | `docs:` | — |
| **A** | **The Scoreboard behind the debug seam, and the gate**: R1 read before any code; then the projection, the `Presentation`, the drawn Board, every state of §2, Rest and Sleep, all under `app/src/debug/` with a no-op in `src/release/`; `CONTEXT.md`'s two words; accepted on the emulator's secondary display (§3); then R2 to R5 on D15's hardware, and the verdicts written in §1; that gate, R1 to R5, waived on 2026-12-10 (§1) | `chore:` (the debug build only, `feat:` withheld); a `docs:` with the verdicts | 0, D15's hardware named (waived, §1) |
| **B** | **The Scoreboard, released**: the code moved to `main/`, Settings' *Second screen* section, the chip and its announcements, keeping the screen on, the copy translated into Polish, the privacy-policy and listing lines, and whatever A's verdicts added; R6 to R8, and R1 to R5, as readings on the released version | `feat:` | A (its gate waived, §1); phase H's *Last Visit: %1$d, %2$s* for Sleep, which B adds itself if phase H's B has not landed (whichever lands first owns it) |
| **C** | **With a Hub**: the Hub and the Remote drive a Second screen, the Hub's status line, the Mounted camera's row, the camera that counts | `feat:` | B, phase H's B; its several-camera half phase H's D |

**Why R1 comes before A's code.** It is the only question that can stop the phase, and it costs no
code: cast the Xiaomi to the TV from the system's own Cast tile and read `dumpsys display`. If
neither of the owner's phones can drive a presentation display by any means, everything after it is
built for testers' phones and the owner's emulator only, and that is the owner's call (§1), not a
discovery to make after A is written.

**Why A is debug-only.** Every `feat:` reaches testers within a release, and A's purpose is the four
platform facts: what a real phone does around the Scoreboard. Two of their verdicts (facts 1 and 2)
add copy, and one (fact 4) changes D11's rule; building the released surface before them would
write that surface twice. With the whole Scoreboard under `app/src/debug/`, its English strings in
`src/debug/res/`, no string reaches the translation gate before B, as phase H's A did with its
roles. A failed reading costs no release.

**Why B and C are two.** Two costs, and two dependencies (`PLAN.md` rule 2): B needs nothing of
phase H but one string, which it can carry itself, and works for every tester's Player's phone; C needs phase H's roles released, which are
being built alongside and may land after B. A Scoreboard on a Hub is the better setup, but it is not
a reason to hold the Player's phone's one back.

---

## 1. The gate, and the four platform facts

### The question, in the form that can be measured

**The gate (R1).** With the owner's Xiaomi cast to the owner's TV through the system's own wireless
display (HyperOS's *Cast*), and with a USB-C to HDMI cable on any phone of D15 that takes one, does
`adb shell dumpsys display` list a display other than the built-in one, with `FLAG_PRESENTATION`
among its flags? Read before a line of A is written, on the Redmi too.

**The four platform facts**, read with A's debug build on the same hardware, over Miracast and, where
D15 has one, a cable, each with its verdict decided now:

1. **The handheld path.** A `Presentation` is a window of the Activity, and the app keeps it
   through a stop on a lifecycle of its own (§3): Android cancels one only when its display or the
   app's task goes, and the Scoreboard's frames follow its own lifecycle, not the Activity's, so
   whatever the Second screen shows while the Activity is stopped is the platform's doing. While the
   system camera or the Photo Picker is in front, the app's Activity is stopped: does the Scoreboard
   stay on the Second screen and keep drawing, does the platform hold its last frame, does the screen
   go blank, or does the system fall back to mirroring the phone, so the room sees the viewfinder or
   the Picker's grid of the player's own photos? Newer
   Android may hide a `Presentation` whose app is not in front, so R2 also records, on each phone,
   the Android version and whether the AOSP flag `enable_presentation_for_connected_displays` is on
   (`adb shell aflags list`, Android 15 and later).
2. **Miracast and the link.** Miracast runs over Wi-Fi Direct, which on a phone with one radio
   shares it with the Wi-Fi that NSD and the pinned link use. With Miracast on, is a Mounted
   camera's capture, tap to result, no more than 0.5 s slower than with it off, with no capture lost
   in 20, and does NSD still find the camera?
3. **Size and overscan.** What width, height and density does the TV report, and does its picture
   cut into the 5% safe area?
4. **A sleeping phone.** When the phone's screen turns off (its timeout after Sleep, or the power
   button), does the Scoreboard keep drawing (Sleep's line moving each minute), does the platform
   hold its last frame, does it go blank, or does the Miracast session end?

### The apparatus

- R1 needs no code: `adb shell dumpsys display`, read for its `DisplayDeviceInfo` lines.
- A's debug section in Settings gains *Debug: Scoreboard on a second screen*, the release switch's
  stand-in, *Debug: show the safe area* (the 5% inset drawn as a thin `outline` frame, for fact 3),
  and *Debug: idle in seconds* (Rest at 12 s and Sleep at 60 s instead of minutes, for the emulator
  and for fact 4 without waiting ten minutes). All in `app/src/debug/`, so none reaches the
  translation gate.
- Fact 2's timing comes from the existing debug timing line (`ReadTiming`) and `adb logcat -s` on
  the link's tag, as phase G's R3 and phase H's R1 read it.
- What the TV shows is read by eye and photographed with another phone; `adb shell screencap`
  captures only what the phone draws, not what a TV makes of it.

### The verdicts, decided now rather than argued about later

**The gate (R1):**

1. **A presentation display over Miracast on the Xiaomi** (with or without a cable leg) → A goes
   ahead; facts 1 to 4 are read on it.
2. **None on the Xiaomi, one on the Redmi** → A goes ahead on the Redmi, which is Android 11, the
   older platform: a fine floor, and the readings say so.
3. **Neither phone exposes one** (the ROM's *Cast* mirrors without listing a display, or the TV has
   no Miracast) → stop before A: the finding goes to the owner with what would take the readings
   (a Miracast receiver for the TV, a phone with video out). Building A for the emulator alone is the
   owner's call, not this file's, since no real Second screen would ever have been read.

**Fact 1 (R2):**

1. **The Scoreboard stays and keeps drawing** while the system camera or the Picker is in front →
   nothing; D13 does not arise.
2. **The platform blanks the Second screen, or holds the last frame,** and the Scoreboard returns
   with the app → D13 decides; on its recommendation, named in *Known gaps*. The app's own
   composition runs through the stop (§3), so a held frame is the platform no longer drawing the
   window, not the app pausing it.
3. **The platform mirrors the phone**, viewfinder or Picker included → D13 decides; on its
   recommendation, B's help text gains one line, so the player is told before the room sees their
   gallery: *While you take or choose a Photo with this phone, the second screen shows the phone's
   screen. A mounted camera keeps the Scoreboard on.*

Where the phones differ (the flag on one, off on another), each verdict holds for the phones it was
read on, and the help text's line is shown on every phone, since the app cannot tell in advance.

**Fact 2 (R3):**

1. **Within 0.5 s, nothing lost, NSD finds the camera** → nothing.
2. **Slower or a capture lost** → B's help text gains *A wireless second screen can slow the link to
   your mounted camera or hub. A cable does not.* No code: Wi-Fi Direct is the system's.
3. **NSD cannot find the camera at all with Miracast on** → the same line, and the finding to the
   owner, since the Mounted camera and the Scoreboard then exclude each other on that phone.

**Fact 3 (R4):**

1. **The Board's numbers and the rows clear the TV's edges at 5%** → the inset stays.
2. **Clipped** → the inset becomes the smallest that clears the owner's TV in its default picture
   mode, plus one point, held as one constant. Density needs no verdict: sizes are fractions of the
   height in pixels (D5), whatever the TV reports.

**Fact 4 (R5):**

1. **The Scoreboard keeps drawing, or goes blank, and Miracast holds** → D11 as designed: the
   phone's screen is released at Sleep, and the Scoreboard is back when the phone is.
2. **The platform holds the Scoreboard's last frame and Miracast holds** → Sleep's line stops
   moving, so one image stays on the TV for as long as the phone sleeps. The app's composition does
   not stop with the phone's screen (§3), so the frozen frame is the platform's; D11 changes as in
   verdict 3, which keeps Sleep's line moving.
3. **The Miracast session ends with the phone's screen** → the player would have to cast again by
   hand after every ten idle minutes. So D11 changes: the screen stays on while the Scoreboard
   shows, and at Sleep the phone's window dims to its lowest brightness instead (the camera role's
   way, `DimTimer`'s rule), a touch brings it back; the help text says *Keep this phone on a
   charger.* (the camera screen's string).

### The verdicts, taken (10 December 2026)

**None on real hardware: the owner waived the gate on 2026-12-10**, in their words "no matter which
tv", under that day's standing order to skip real-device gates and build fast. B is built now,
without waiting for D15's hardware (the TV's make, Miracast, a phone with USB-C video out). A's
emulator acceptance (§3) stands, merged in PRs #132 and #136. R1 to R5 become **readings taken on
the released version** rather than a gate, on D15's hardware once it is named. The verdicts above
still say what a miss means, but a miss is now fixed in a later release instead of holding B back,
and a tester may meet it first: each reading's verdict can still add a line to B's help text (R2's,
R3's), move the safe-area inset (R4's) or change D11's keep-screen-on rule (R5's), in a later
`fix:`.

What an emulator's simulated secondary display (`overlay_display_devices`) can show is read there,
and noted as read on the emulator, from A's acceptance (PR #132, `pixel-api37`, 1920x1080/320):

- **R1**, the emulator's half only: `dumpsys display` lists the overlay display with
  `FLAG_PRESENTATION`, and the Scoreboard draws on it. Whether a real phone exposes one over Miracast
  or a cable is not something an emulator can show.
- **R2**, the emulator's half: with the system camera in front and the Activity stopped, the
  Scoreboard stayed and kept drawing (it reached Sleep and drew *Last Visit: 150, 6:50 PM*), which
  is verdict 1 there: nothing added to the help text. A real phone's ROM and Miracast may still
  differ, so R2 stays owed on the Xiaomi.
- **R4**, the emulator's half: at 1280x720, 1920x1080 and 3840x2160 everything stays inside the 5%
  frame. API 37 draws the system's status bar and at times a taskbar over the Presentation, the
  taskbar covering up to the bottom 10%; that is the platform's, and a TV's overscan is not
  something an emulator has, so the inset stays 5% until R4 is read on the TV.
- **R3** and **R5** cannot be read on an emulator: it has no Miracast, and its sleeping screen says
  nothing about a wireless session. They wait for the hardware.

## 2. The Scoreboard: the design review

Fable's design review, 2026-12-10, taken into this plan as written but for D14's button. Its fourteen questions are
D1 to D14 above, answered on 2026-12-10 as recommended, so the English copy (§7) is final for B.
Polish follows the translator brief.

**In one paragraph.** The Scoreboard is a pure projection of the Visit state the phone already
holds: **one Visit, the last one**, on an always-dark screen. Left half: a schematic drawn Board with
the hit Beds filled and a numbered marker per Dart. Right half: *Visit Score* and one giant number,
then one row per Dart (`1  T20  60`). It keeps showing that Visit until the next Photo starts being
read: *Next Visit* on the phone does not blank it. No controls, no sound, no Photo, no state of its
own beyond the last Visit shown and an idle timer. The phone's Visit screen is unchanged, and
TalkBack reads the Score there; the phone only gains a chip.

### What it shows

- The Visit Score; each Dart's number, short Score (`T20`, `D16`, `25`, `Bull`, `Miss`, the
  existing `score_short_*`) and value; the Darts on the drawn Board; *Check Dart 2* when one is
  unsure; *Entered by hand* when the Visit was.
- Not a list of recent Visits, and no running total (D1).
- The Darts are numbered as on the phone (`ShownDart.number`, by position, never throw order).
- A correction appears when it is committed (the keypad's *Done*, a dragged ring dropped), never
  while a ring is being dragged.

### Layout, 16:9, read at 2 to 4 m

Sizes are fractions of the Second screen's height, not sp or the type scale's roles, and ignore the
phone's font scale (D5): a TV reports an arbitrary density. Spacing's six steps keep their ratios:
each step's dp value is taken as pixels on a 540-pixel-high screen and scaled with the height,
`step.value × heightPx / 540` px (16 dp is 32 px at 1080 lines), so `theme/Spacing.kt` stays the only spacing there is.

- A safe area inset 5% on every side, for overscan (R4 may move it).
- The Board: square, the full safe height, on the left.
- The Score's digits 30% of the height, bold, tabular figures. The Dart rows 9%. No text under 4.5%.

```
+--------------------------------------------------------------------------------+
|            20                                                                  |
|        5  .---.  1                    Visit Score                              |
|     12  /  [1]  \  18                                                          |
|    9   /   ###   \   4                 #    ####    ####                       |
|  14   |    ###    |   13              ##   #    #  #    #                      |
|  11   |     o     |   6                #    ####   #    #                      |
|   8   |           |   10               #   #    #  #    #                      |
|    16  \  [3]#   /   15               ###   ####    ####                       |
|      7  \  ##[2]/   2                                                          |
|        19 '---' 17                    1    T20     60                          |
|             3                         2    T20     60                          |
|                                       3    T20     60                          |
+--------------------------------------------------------------------------------+
   ### = the hit Bed, filled        [n] = the Dart's numbered badge beside its point
```

Three looks of that layout: **the result**; **reading** (*Reading the Photo…*: the Board stays, the
markers and rows are cleared, three squares step in turn, and stand still with animations off); and
**an unsure Dart** (a dashed ring and a dashed Bed outline, a `2?` badge, `S16?` in its row, and
*Check Dart 2* under the rows).

### The drawn Board

- **Always the dark scheme** on the Second screen, whatever the phone's theme (D2):
  `DarkAppTheme`. The ground is `surfaceContainerLowest`, text `onSurface`, secondary text
  `onSurfaceVariant`.
- **A schematic, not a picture of a board** (D3), every colour from `MaterialTheme`: the Beds
  alternate `surfaceContainerLow` and `surfaceContainerHigh`; the double and treble rings the
  opposite alternation one step brighter (`surfaceContainer`, `surfaceContainerHighest`); the outer
  bull `surfaceContainerHighest`; the bull `surfaceBright`; the wires `outline`, at least 2 px; the
  segment numbers in `onSurfaceVariant` at about 5% of the diameter, 20 at the top. The geometry is
  `scoring/Board.kt`'s.
- **A Dart is marked three ways, none of them colour alone** (D4): its Bed filled
  `primaryContainer` with a `primary` outline; a dot at its Entry point (`onSurface` with a dark
  keyline), projected into Board millimetres through the Visit's `toBoard`; and a numbered badge
  beside it (`inverseSurface` on `inverseOnSurface`), placed by `badgeBeside`.
- **An unsure Dart**: `phase-1.md` §3, reused: a dashed ring, a dashed Bed outline instead of the
  fill, its badge `2?` in `tertiaryContainer`, its row's Score with `?`, and *Check Dart 2*. The
  badge carries the number alone, where the phone's carries *n · Score?*: the rows beside it carry
  the Score at a size the room can read.
- **A Dart corrected on the keypad**: its badge alone, no dot, as on the phone: at a single's centre,
  and just off a treble, a double or the bull into the wide Bed beside it, so the narrow Bed's fill
  shows. A badge that would land on another badge turns about the Board's centre to the nearest
  clear spot at the same reach (`badgeRects`). A dragged ring keeps its dot.
- **A Miss**: the drawn area runs out to about 225 mm from the centre, past the number ring. A Miss
  that landed in the number ring is drawn where it landed, with no Bed filled; one further out is
  held at the square's edge, on its own direction; a Miss with no place (filled, or added with no
  tap) has its row only.
- **Entered by hand**: every Dart a badge placed as a keypad correction's is, and *Entered by hand*
  under the rows.

### Every state

| On the phone | On the Scoreboard |
| --- | --- |
| No Visit since the app opened | the empty Board; **Ready for a Visit** |
| Taking a Photo with the Mounted camera(s) | *Taking the Photo…* / *Taking the Photos…* |
| Reading | *Reading the Photo…* (above) |
| A result | the result, a short scale-in, no sound |
| An unsure Dart | the unsure look (above) |
| No Darts found | Score 0; *No Darts found* |
| No Board found | **No Board found** / *Take another Photo*; it becomes a result if the Score is entered by hand (D7) |
| A camera or link error, a cancelled Photo | back to the last Visit, silently (D7) |
| *Next Visit* tapped | nothing changes |
| Several cameras (phase H's D) | the camera that counts; switching redraws; no *The cameras disagree* |
| Idle 2 minutes | **Rest**: everything in `onSurfaceVariant`, fills become outlines, and the layout shifts by one spacing step each minute |
| Idle 10 minutes | **Sleep**: only *Last Visit: 81, 21:14* (phase H's string, or B's if B lands first), small, moving each minute, through a sleeping phone's screen too unless the platform stops drawing it (R5), since its frames follow the Scoreboard's own lifecycle (§3); a new reading wakes it |

### When the Second screen drops

Nothing about the Visit changes. The chip goes, and a polite announcement says *Second screen
disconnected. The Scoreboard is off.* The switch stays on; when a Second screen reappears the
Scoreboard comes back by itself (D8): *Second screen connected. The Scoreboard is on.* Both are
spoken by one polite live region that is always composed on the Visit screen, empty until it has
something to say, so they have a node to speak from whether or not the chip shows; Settings' status
line is a polite live region for the same change there. There is no reconnect button. With no Second screen at all: the Settings switch, and no chip, no hint, no nag.

### The phone

- **Settings**, a new section **Second screen** (its own, not under *More phones*), with one switch
  **Scoreboard on a second screen**, subtitled *Shows your last Visit large on a screen connected to
  this phone. The Photo is never shown there.* Its status line: *Off* · *No second screen connected*
  · *Showing on %1$s* (the name Android gives the display). While the switch is on with none
  connected: the help text, with no button to the system's cast screen (D14).
- **The Visit screen's chip**, beside the link chip: *Scoreboard on* (a tap opens Settings'
  section, and its `onClickLabel` says so: *Open second screen settings*, as `CameraRoleScreen` does
  with `camera_role_show_preview`); **Show the Scoreboard** only while a Second screen is connected
  and the switch is off, and a tap turns it on (D9); otherwise no chip. The chip is not the live
  region: the announcements above are.
- The UI says *second screen* and *Scoreboard*, never *TV*, *monitor*, *cast* or *display* for them.
- **The phone's screen is kept on** while the Scoreboard shows and is awake, and released at Sleep
  (D11, subject to R5).
- **A phone in the Mounted camera role never shows the Scoreboard**, from B on, whatever the switch
  says (D10): `MainActivity` reads the role (`PhoneRole.MOUNTED_CAMERA`) before showing it, and
  Settings shows no *Second screen* section there. C replaces that absence with the row below.

### With a Hub (C)

Whichever phone has the Second screen drives it; there is no coordination (D10). The help text
recommends the Hub: it stays put, on a charger, and reads first. A Remote may drive one, by Miracast
in practice. A Mounted camera may not: its Settings row says *The Scoreboard is shown from your
phone or the hub.* The Hub's screen gains one status line, *Scoreboard on*, and its 30 s dim does
not touch the Second screen. In a Remote's fallback, the Hub's Scoreboard stays on its last Visit
and catches up when the Visit arrives (phase H's D4).

### Burn-in

The dark scheme; the Score in `onSurface`, not white; Rest at 2 minutes and Sleep at 10 (D12); on a
handheld phone the screen released at Sleep. Fades become cuts with animations off.

### Left out, from the review

A list of Visits, a total, sound, the Photo, a reconnect button, a hint or nag with no Second screen,
*The cameras disagree* on the Scoreboard, and a Scoreboard on a Mounted camera.

## 3. The Scoreboard behind the debug seam (A)

**Shape.** All of it under `app/src/debug/java/.../ui/scoreboard/` in A, moved to `main/` in B:

- **`ScoreboardState`**, a sealed type: `Ready`, `Taking(cameras)`, `Reading`, `Result(score, darts,
  enteredByHand)`, `NoBoard`, each Dart as `ScoreboardDart(number, score, onBoard: Point?, bedOf:
  Score?, unsure, badgeOnly)` in Board millimetres. **No `File`, no `Bitmap`, no Photo pixels**: the
  Board is drawn, and its points come through `toBoard` before they reach this type.
- **`scoreboardOf(phase, camera, last)`**, the pure projection from `VisitPhase` and
  `MountedCameraUi` to `ScoreboardState`, keeping the last Visit through a cancelled Photo, a camera
  error and *Next Visit* (§2's table).
- **`ScoreboardSizes.of(heightPx)`**, the pure sizing: the inset, the Board's side, the Score's
  digits, the rows, the spacing steps as `step.value × heightPx / 540` px.
- **`missPlacement(mm)`**, the pure rule for a Miss: where it landed inside the number ring, held to
  the square's edge outside it, nothing without a place.
- **`IdleStage`**, the pure rule beside `DimTimer`: `Awake`, then `Rest` at 2 minutes, `Sleep` at
  10, on one monotonic clock; the shift each minute; a new reading resets it to `Awake`.
- **`ScoreboardBoard`**, a Compose `Canvas` drawing the Board from `scoring/Board.kt`, and
  **`ScoreboardScreen`**, the layout.
- **`ScoreboardPresentation`**, a `Presentation` holding a `ComposeView`, on **a lifecycle of its
  own**, not the Activity's. A `Presentation` is a `Dialog`, not a `LifecycleOwner`, and Compose
  pauses a window's frame clock at its `LifecycleOwner`'s `ON_STOP`: on the Activity's owner the
  Scoreboard would freeze whenever the system camera, the Picker or a sleeping phone stops the
  Activity, and R2 and R5 would read the app's freeze as the platform's. So `ScoreboardOwner`, a
  `LifecycleRegistry` and a `SavedStateRegistryController` (`LifecycleOwner` and
  `SavedStateRegistryOwner`), is set on its decor view before the content is, moved to `RESUMED` in
  the Presentation's `onStart` and to `DESTROYED` in its `onStop`, which a `Dialog` gets from
  `show()` and `dismiss()`, never from the Activity. A `DESTROYED` lifecycle never moves again, so
  each show after a `dismiss()` builds a new `ScoreboardPresentation` with a new `ScoreboardOwner`;
  neither is reused. The feed's `collectAsStateWithLifecycle` reads
  that owner too, so it keeps collecting through a stop. No view-model store: the Scoreboard's state
  is the feed below. Its window keeps the Second screen on and
  is `FLAG_NOT_FOCUSABLE` and `FLAG_NOT_TOUCHABLE`: it is a picture (*Not in*), and a
  focusable `Dialog` window could take input focus from the Activity on a phone without per-display
  focus, leaving a keyboard or switch-access user on a window with no controls.
- **`SecondScreens`**, a `DisplayManager.DisplayListener` turned into a `StateFlow` of the first
  display in `DISPLAY_CATEGORY_PRESENTATION`, or none, with its name.
- **The feed.** `VisitViewModel` publishes `scoreboardOf(...)` to a `StateFlow` held by
  `AppContainer`, so the Scoreboard outlives a screen change and a Hub's screen (C) can publish to
  the same place. `MainActivity` shows the `Presentation` while the switch is on and `SecondScreens`
  has a display, and dismisses it when either goes or the Activity is destroyed (a recreated
  Activity shows it again). It is **not** dismissed at `onStop`: Android cancels a `Presentation`
  only when its display or the app's task is removed, so it stays up while the system camera or the
  Picker is in front unless the platform itself hides it. Whether it does is fact 1's reading, not
  this plan's choice, and with its own lifecycle the app keeps drawing it meanwhile.
- **The seam**: one `Scoreboard.kt` per variant, called from `MainActivity` unconditionally; the
  debug one runs the above behind *Debug: Scoreboard on a second screen*, the release one does
  nothing.
- **Accessibility.** TalkBack does not read a Second screen, and the phone's Visit screen is the
  accessible path. The Scoreboard has no live region, so a reader that does reach it never speaks
  the Score twice; the Board is one node with the Visit's existing spoken summary.

**Acceptance (A), on emulators** (`pixel-api36`, `pixel-api37` and `urgent-api26`), each with a
simulated secondary display: `adb shell settings put global overlay_display_devices 1920x1080/320`,
and the same at `1280x720/160` and `3840x2160/640` for the sizing:

- `dumpsys display` lists the overlay display with `FLAG_PRESENTATION`, and the Scoreboard draws on
  it once the debug switch is on.
- Every state of §2's table drawn, read by eye in one `adb exec-out screencap -p` each (the overlay
  is drawn over the phone's own screen, so one capture shows both): a result of three Darts, an
  unsure Dart, a keypad-corrected and a dragged one, a Miss in the number ring, one outside it and
  one with no place, *No Darts found*, *No Board found* then entered by hand, *Next Visit* (nothing
  changes), a cancelled Photo (back to the last Visit).
- The same at all three sizes: no text under 4.5% of the height, nothing outside the safe area.
- *Debug: idle in seconds*: Rest at 12 s, Sleep at 60 s, a new reading wakes it.
- Animations off (`adb shell settings put global animator_duration_scale 0`, with
  `transition_animation_scale` and `window_animation_scale`): the reading's squares stand still, the
  scale-in and the fades are cuts.
- The display removed mid-reading (`overlay_display_devices ""`): no crash, the Visit's result
  arrives on the phone as usual; added again: the Scoreboard is back on the last Visit.
- The system camera, then the Picker, opened from the Visit screen: the Scoreboard is not dismissed
  by the app (`dumpsys window` still lists its window), and what the overlay display shows on each
  emulator's Android is recorded beside R2. With *Debug: idle in seconds* on, the Scoreboard reaches
  Rest at 12 s while the camera is in front: on the overlay display wherever the emulator still shows
  the window, and in the debug build's logged stage change either way, so the app's composition has
  not stopped with the Activity.
- The phone in its light theme: the Scoreboard stays dark.
- TalkBack on (`pixel-api36`): the Visit screen speaks as before, and nothing on the overlay display
  is announced.
- With the emulator's hardware keyboard, Tab moving through the Visit screen's controls: the Visit
  screen keeps keyboard focus when the Scoreboard appears and when it goes (`adb shell dumpsys
  window | grep mCurrentFocus` names the Activity's window each time), and the next Tab lands on
  the next control.

## 4. The Scoreboard, released (B)

The debug switch goes; the code moves to `main/`; the strings move to `main/res/`, translated into
Polish from English per the translator brief, which gains the two words (*tablica wyników* and
*drugi ekran* are the review's candidates; the translator chooses). Settings' section and the chip
arrive as §2 says, with the lines A's verdicts added, and `CLAUDE.md`'s layout gains
`ui/scoreboard/`.

- **The setting** is a boolean preference, `SCOREBOARD`, off by default, added as *Adding a
  preference* in `data/AppPreferences.kt` says. It is in the include-only backup with the other
  preferences: a restored phone comes back with the player's answer.
- **No wireless display button** (D14): the manifest gains no `<queries>` entry, and the help text
  is the whole way to a Second screen.
- **Keeping the screen on** is `FLAG_KEEP_SCREEN_ON` on the Activity's window, set while the
  Scoreboard shows and is awake (or, under R5's verdict 2 or 3, while it shows), as the camera role
  already does. A window flag, not `WAKE_LOCK`.
- **`PLAN.md` rule 4's side effect.** While the Scoreboard shows, the phone's screen timeout goes
  inert, a system control that appears broken, caused by the app. The help text says so: *While the
  Scoreboard is showing, this phone's screen stays on.* (This line is the plan's, not the review's.)

**Built 2026-12-10, as above, with these choices of B's own:**

- **No *Wireless display settings* button**, as D14 was answered: the help text is the whole way to
  a Second screen, and the manifest gains no `<queries>` entry.
- **A Hub shows no Scoreboard until C.** Its screen does not feed the Scoreboard yet, so on a Hub
  it would sit on *Ready for a Visit* through every Visit. `showScoreboard` is true on the Player's
  phone and a Remote (whose Visit screen feeds it), and Settings' *Second screen* section shows on
  those two roles only; C adds the Hub.
- **The Sleep line is phase H's `hub_last_visit`**, which phase H's B landed first.
- **The screen is kept on through the decor view's `keepScreenOn`**, not `FLAG_KEEP_SCREEN_ON` on
  the window as above. The window ORs the view's flag with its own, so turning the Scoreboard's off
  never clears the flag the camera role sets on the same window; still not `WAKE_LOCK`.
- **The chip opens the Settings tab**, where *Second screen* is the section after *Language*; it
  does not scroll to it.
- R2's and R3's help-text lines are not added: R2 read verdict 1 on the emulator and R3 is unread.

**Acceptance (B)**, on emulators with the overlay display; R6 to R8, like R1 to R5, are readings on
the released version on D15's hardware since the waiver (§1):

- A fresh install and an update from 0.5.0: the switch off, no chip, nothing on the overlay display
  beyond the system's mirror.
- The switch off with a display connected: *Show the Scoreboard*; its tap turns the switch on and the
  chip becomes *Scoreboard on*, focus not moved. With TalkBack on, the *Scoreboard on* chip is read
  with *double-tap to Open second screen settings*.
- The display removed and added with the switch on, TalkBack on, focus elsewhere on the Visit screen:
  TalkBack speaks *Second screen disconnected. The Scoreboard is off.* and then *Second screen
  connected. The Scoreboard is on.*, without moving focus; the chip goes and comes back; no dialog.
  The same on Settings' section, where TalkBack speaks the status line's change.
- The switch on with no display: *No second screen connected* and the help text, with its Chromecast
  line.
- Every new string with TalkBack in English and Polish; `translation-gate.py origin/main` passes.
- `adb shell dumpsys window` shows `FLAG_KEEP_SCREEN_ON` while awake and not at Sleep (or as R5's
  verdict says).
- A phone in the Mounted camera role, the switch on and the overlay display connected: nothing on
  it beyond the system's mirror, and no *Second screen* section in Settings.
- `aab-permissions.py` on a `bundleRelease`: nothing new. `edge-to-edge.py`'s Settings scene still
  passes with the new section.

## 5. With a Hub (C)

- The Hub's screen publishes its last Visit to the same feed (§3), so a Hub with a Second screen
  shows the Scoreboard; its status line gains *Scoreboard on*. Its 30 s dim leaves the Second screen
  as it is.
- A Remote drives a Second screen from its own Visit screen, the Hub's Visits arriving as `VISIT`.
- A Remote's fallback Visit (phase H's D4): the Hub's Scoreboard stays on its last Visit and catches
  up when `VISIT_PUSH` lands.
- The Mounted camera's Settings shows *The Scoreboard is shown from your phone or the hub.* in place
  of the switch.
- Several cameras (after phase H's D): the camera that counts is drawn; *Score with this camera*
  redraws it.

**Acceptance (C)**, on emulators with phase H's roles (`pixel-api36` the Hub with an overlay
display, `pixel-api37` the Remote, `urgent-api33` the camera): a capture through the camera shows on
the Hub's Scoreboard; a Remote with its own overlay display shows the same Visit; the Hub stopped,
a fallback Visit on the Remote, the Hub back, its Scoreboard catches up; R9 on D15's hardware.

**Built 2026-12-11, as above, with these choices of C's own:**

- **The Hub's link publishes, the Scoreboard maps.** `HubServer` keeps its last Visit whole
  (`LastVisit`: every camera's Photo without its pixels, the counting one, the Darts as last
  corrected) and what it is doing for its Remote (`HubBusy`: taking, reading or idle);
  `hubScoreboardOf` turns the two into `ScoreboardState`, and the Hub's screen feeds it while in
  front. A later camera's answer and a correction keep the time the Visit was first read; a pushed
  fallback Visit is shown when it is the newest; a deleted Visit leaves the Scoreboard on *Ready*.
- **Darts are drawn in the counting Photo's pixels as the Hub read it**, the frame History already
  draws a stored Visit in.
- **The Hub's *Scoreboard on* is the Visit screen's chip**, under its status line, and Settings
  shows the Hub the same *Second screen* section. The 30 s dim dims the Hub's own window only.
- **A Remote's section adds one hint**, that the hub suits the Scoreboard better (D10's help text).
- **The Mounted camera's line is in Settings, but the camera role has no way there today**: its
  screen has no Settings link and Back leaves the app, as the Hub's does. It is kept for when one
  is added.
- Read on emulators (2026-12-11): `pixel-api36` the Hub with a 1920×1080 overlay display,
  `pixel-api37` the Remote, `urgent-api33` the camera, linked through the debug address fields. A
  handheld Photo read on the Hub drew 29 (S20, S6?, S3) on the Hub's Scoreboard; the Remote's
  correction of Dart 2 to T20 redrew it as 83; a capture through the camera drew *No Board found*;
  the Hub's screen dimmed with the Scoreboard unchanged; with the Hub's screen left for Settings, a
  Visit read on the Remote alone (29) reached the Hub's Scoreboard by `VISIT_PUSH` once the Hub's
  screen was back. R9 is unread.

## 6. The words, for `CONTEXT.md`

Added in checkpoint A, in the domain table:

| Term | Means | Not |
| --- | --- | --- |
| **Scoreboard** | the last Visit's Score and its Darts on a drawn Board, shown large on a Second screen while the phone keeps the controls; never the Photo (`docs/phase-T.md`) | big screen, TV mode, dashboard |
| **Second screen** | a TV or monitor connected to a phone by an HDMI cable or the phone's wireless display, which Android offers the app as a presentation display. The UI says *second screen* | TV, monitor, cast, display, external display |

## 7. The copy, in English

About sixteen new strings, final for B since D1 to D14 are answered: *Second screen* ·
*Scoreboard on a second screen* · *Shows your last Visit large on a screen connected to this phone.
The Photo is never shown there.* · *Off* · *No second screen connected* · *Showing on %1$s* ·
*Connect a screen with an HDMI cable, or with wireless display in the phone's settings. Not every
phone can do either. Screen mirroring works without the Scoreboard. A Chromecast shows the phone's
screen, not the Scoreboard.* · *Scoreboard on* · *Open second screen settings* (the chip's
`onClickLabel`) · *Show the Scoreboard* · *Second screen connected. The Scoreboard is on.* · *Second
screen disconnected. The Scoreboard is off.* · *The Scoreboard is shown from your phone or the hub.*
· *Ready for a Visit* · *%1$s?* (a row's Score) · *%1$d?* (a badge).

The plan's own, beyond the review: *While the Scoreboard is showing, this phone's screen stays on.*
(§4), and only under their verdicts, R2's and R3's lines (§1).

Reused: `visit_score_label`, `visit_reading`, `visit_taking_photo` (and phase H's plural),
`visit_check_dart`, `visit_no_darts`, `visit_no_board_title`, `visit_take_another`,
`visit_entered_by_hand`, `score_short_*`, and phase H's *Last Visit: %1$d, %2$s*, from its B. If
T's B lands before phase H's B, T's B adds that string, under the name and wording phase H gives it,
translated, and phase H's B reuses it.

---

## Tests

`PLAN.md` rule 3: each pure function that bounds a safety value, with the direction it fails in.
Here the safety values are two: the Photo never on the Second screen, and nothing burnt into a
screen left on all evening.

- **The projection, `scoreboardOf`**: every row of §2's table, as a state in and the
  `ScoreboardState` out. *Next Visit*, a cancelled Photo and a camera error keep the last Visit;
  reading clears it; a corrected Dart is a badge with no dot; a filled Miss has no place. Fails
  toward the room reading a stale or wrong Score. Beside it, **`ScoreboardState` has no field that
  can hold a Photo**: a test walks the type's properties, nested ones included, and refuses `File`,
  `Bitmap`, `ImageBitmap`, `Uri` and byte arrays. Fails toward a Photo on a wireless screen.
- **The sizing, `ScoreboardSizes`**: at 480, 720, 1080 and 2160 lines and at 16:9, 16:10 and 4:3,
  no text under 4.5% of the height, the Board, the Score's label, the Score and three rows inside
  the safe area, and the spacing steps in their 1:2:3:4:6:8 ratios. Fails toward a Score clipped by
  a TV.
- **The Miss placement, `missPlacement`**: inside the number ring at its own point, outside it on
  the square's edge in its own direction, never inside a scoring Bed, null with no place. Fails
  toward a Miss drawn on a Bed that would have scored.
- **The idle stages, `IdleStage`**: `Awake` below 2 minutes, `Rest` from 2, `Sleep` from 10, the
  layout's shift changing each minute and staying inside the safe area, a new reading back to
  `Awake`, and the screen kept on only while `Awake` or `Rest` (or as R5's verdict says). Fails
  toward a static image for hours, or a phone held awake all night.
- **The chip, `scoreboardChip(switchOn, connected)`**: *Scoreboard on* only when on and connected,
  *Show the Scoreboard* only when off and connected, none otherwise. Fails toward a nag on a phone
  with no Second screen.
- **Whether to show it, `showScoreboard(switchOn, display, role)`**: true only with the switch on, a
  display, and a role other than `MOUNTED_CAMERA`. Fails toward a Scoreboard driven by a phone fixed
  by the Board.

## Documents this phase amends

- **`CONTEXT.md`**, in A: the two rows of §6.
- **`PLAN.md`**: its paragraph points here (0); its status line when the phase closes.
- **`docs/privacy-policy.md`**, re-dated, in B: one paragraph. *If you turn on the Scoreboard, your
  last Visit's Score and Darts are drawn on a second screen connected to your phone; the Photo is
  never shown there. Over a wireless display, your phone's own system sends that picture to the
  screen; the app sends nothing. While the Scoreboard is off, what a connected screen shows is the
  system's.* The policy adds no data the app sends, so it merges with B rather than a release ahead,
  unlike phase H's E.
- **`docs/play-app-content.md`**, prose only, in B: Data safety's reasoning notes that drawing on a
  screen the player connects is not the app transmitting, and the system's wireless display is the
  system's. The answer stays *No data collected*; nothing is re-submitted.
- **`docs/store-listing.md`**, every language, in B: one line for the Scoreboard; no *PERMISSIONS*
  line.
- **`docs/translator-brief.md`**, in B: *Scoreboard* and *second screen* in Polish.
- **`CLAUDE.md`**, in B: the layout's `ui/scoreboard/`.
- **`phase-H.md`**, in C: a dated note in §5's hub screen, its *Scoreboard on* line. Its *Not in*
  line, *a scoreboard on the Hub's screen*, stays true: the Scoreboard is on the Second screen.
- **ADR-0003**: nothing. The Scoreboard lives with the Activity, through a stop, and needs no
  service (D13).

## Known gaps, deliberately

- **The handheld path** (fact 1): the app keeps the Scoreboard up while the system camera or the
  Picker is in front; if R2 finds the platform hides it there, that is the gap, and closing it costs
  a foreground service and its notification (D13). A Mounted camera or a Hub has no gap.
- **Many phones cannot drive a Second screen.** USB-C video out is rare below flagships, and stock
  Android, Pixels included, has no Miracast. Those players see the switch and *No second screen
  connected*, with the help text saying not every phone can.
- **A Chromecast's *Cast screen*** mirrors the phone through Google Cast and is expected to list no
  presentation display, so the Scoreboard would not show there; until it is read, that is an
  expectation, and the help text says a Chromecast shows the phone's screen. Read if a Chromecast is
  at hand (`dumpsys display`, as R1); not owed.
- **TalkBack does not read the Second screen.** The phone's Visit screen is the accessible path, and
  says everything the Scoreboard does.
- **Miracast's own delay**, the encoding the system does, is in every frame. The Scoreboard draws
  within a frame of the phone; the TV may be a few hundred milliseconds behind.
- **Process death** brings the Scoreboard back on *Ready for a Visit*, as the Visit screen comes back
  empty: there is no stored Visit on a Player's phone.
- **The cable leg** is read only if D15 names a phone with video out; otherwise it rests on the
  emulator's overlay display, which is the same `Presentation` path with no cable in it.

## Readings

`PLAN.md` rule 3: filled in as the phase runs, from the device, with the command that read it.

Device state: the phones of D15 on the home Wi-Fi and charging, battery saver off; the Xiaomi's
`persist.sys.miui_optimization` read `false` before an install (`CLAUDE.md`, *Environment notes*);
`adb shell svc power stayon usb` only for readings not about sleep, and **off for R5**, which is.
The TV in its default picture mode, its *fit to screen* or *just scan* setting recorded, since it
decides the overscan. Emulators under emulator 37.2.13, never an AVD on a non-standard port, which is
another session's.

| # | Reading | Command | Result |
| --- | --- | --- | --- |
| R1 | **The gate** until its waiver (§1), then a reading on the released version: a presentation display over Miracast from the Xiaomi and the Redmi to the owner's TV, and over a cable on any phone of D15 with video out | `adb shell dumpsys display`, its `DisplayDeviceInfo` lines and `FLAG_PRESENTATION` | Read on the emulator only (§1): the overlay display listed with `FLAG_PRESENTATION`. Real phones owed |
| R2 | Fact 1 (a gate until its waiver, §1): what the Second screen shows while the system camera, then the Photo Picker, is in front, the Scoreboard on; over Miracast and a cable; each phone's Android version and the `enable_presentation_for_connected_displays` flag | by eye, a photo of the TV; `dumpsys display`; `adb shell aflags list` where it exists | Read on the emulator only (§1, `pixel-api37`): the Scoreboard stays and keeps drawing behind the system camera. Real phones owed |
| R3 | Fact 2 (a gate until its waiver, §1): 20 Mounted camera captures tap to result with Miracast on, against 20 with it off in the same session; NSD's time to find the camera both ways | the debug timing line, `adb logcat -s` on the link's tag | |
| R4 | Fact 3 (a gate until its waiver, §1): the TV's and a monitor's reported size and density; the Board's numbers and rows against the safe-area frame | `dumpsys display`; *Debug: show the safe area*, a photo of each screen | Read on the emulator only (§1): inside the 5% frame at 720, 1080 and 2160 lines; API 37's own bars drawn over it. The TV owed |
| R5 | Fact 4 (a gate until its waiver, §1): the phone's screen off by its timeout at Sleep, then by the power button: the Scoreboard, and whether the Miracast session holds | by eye; `adb shell dumpsys power`, `dumpsys display` | |
| R6 | Read from across the room: ten Visits on the TV, the owner reading the Score and each row aloud at 2, 3 and 4 m, against the phone | by eye, counted | |
| R7 | Rest and Sleep on the owner's TV over an evening (D12): Rest reads as resting and Sleep as asleep; no image left on the panel after | by eye, a photo at each stage | |
| R8 | The Second screen dropped mid-reading, cable pulled and Miracast stopped: the Visit's result on the phone unchanged, the chip, the announcement with TalkBack on; reconnected, the Scoreboard back on the last Visit | by hand | |
| R9 | With a Hub (C): the Hub's Scoreboard over Miracast through an evening's Visits from the Remote, and the fallback's catch-up | by hand, the timing line | |
