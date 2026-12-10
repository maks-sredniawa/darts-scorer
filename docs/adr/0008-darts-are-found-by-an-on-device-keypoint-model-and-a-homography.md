# Darts are found by an on-device keypoint model, and scored through a homography onto the board

## Context

The app reads a darts score from handheld photos of the board: no fixed camera, no photo of the
empty board before the darts are thrown, often an oblique angle, and darts that hide each other. A
player's photos never leave the phone (`CLAUDE.md`), so there is no server to run anything on.

The published work that comes closest is **DeepDarts** (McNally et al., CVPR 2021 Workshops,
[arXiv 2105.09880](https://arxiv.org/abs/2105.09880)). One detector finds four calibration points on
the double wire and the point where each dart enters the board. A homography maps those points onto
the regulation board, and the score is read in polar coordinates. It reports 94.7% of images scored
exactly right on face-on phone photos, but only 84.0% at varied angles. That 84.0% was taken on DSLR
photos and chosen as the best of five runs on the test set, so it is optimistic. The main failure is
a dart hidden by another dart. No later peer-reviewed work on handheld scoring was found as of
2026-11-11.

The licences constrain what can be reused. This repo is all-rights-reserved and source-available,
and the app is on Play with a tip purchase:

| Source | Licence | Usable |
| --- | --- | --- |
| DeepDarts dataset, [IEEE DataPort](https://ieee-dataport.org/open-access/deepdarts-dataset) | CC BY 4.0 | yes, with attribution |
| DeepDarts code, `wmcnally/deep-darts` | none, so all rights reserved | no; the method is reimplemented |
| Ultralytics YOLOv5/v8/11, and models trained with it | AGPL-3.0 | no |
| `bnww/dart-sense` (YOLOv8 on darts) | non-commercial, plus AGPL | no |
| MMPose/RTMPose, MMDetection/RTMDet, YOLOX, RF-DETR N/S/M/L | Apache-2.0 | yes |
| `MultimediaTechLab/YOLO` (YOLOv9) | MIT | yes |
| LiteRT / ONNX Runtime / ncnn | Apache-2.0 / MIT / BSD-3 | yes |
| `maks-sredniawa/darts-render`, the owner's fork of `ahie/darts-model` (added 2026-11-21) | Apache-2.0; its numerals and printed marks from SIL OFL 1.1 fonts, from the commit that lands its PR #1 (`feat: owner-like renders with licence-clean assets`), `6ece137` | yes, its rendered frames from `6ece137` or later; not darts-model's weights, nor Places365 backgrounds |
| *Dart Pose v6* (`dart-pose-v6`) by `jonas-workspace-lm7ia`, [Roboflow Universe](https://universe.roboflow.com/jonas-workspace-lm7ia/dart-pose-v6-ovihb) (page opened 2026-11-20, added 2026-11-21) | CC BY 4.0 | yes, with attribution: on the Credits screen if a model trained on it ships |
| *dartscribe*, recorded and labelled by Ercan Akyürek, [Hugging Face `geforcefan/dartscribe`](https://huggingface.co/datasets/geforcefan/dartscribe) (added 2026-11-24) | CC BY-SA 4.0 | yes, for the whole-dart model: the model file it trains becomes CC BY-SA 4.0 (amendment 2026-12-08). Its YOLO11 model is AGPL-3.0 and not used |
| Roboflow Universe, each set's own photos, exported 2026-11-24: `cosc428-fl0r5/dartdetection-043ip`, `aidartboard-dataset/darts-again-enx2d`, `darts-yolo/dart_einschlagpunkt-gghqm` (its phone photos only), `score-lpfmv/darts-qfrvf`, `mariealexandra/darts-scoring-4uhqz`, `lucass-workspace-i2upe/dart-detection-cropped`, `quentinfonk/darts-vis`, `mitrevs-workspace/dart-counter-auuqi` (its own dated phone photos only) | CC BY 4.0 | yes, with attribution: each workspace on the Credits screen if a model trained on it ships |

## Decision

- **One keypoint detector does both jobs.** In each photo it finds two kinds of point:
  - **Calibration points:** the boundary points between segments on the double and treble wires. That
    is many points rather than DeepDarts' four, so a homography still fits when darts cover some of
    them.
  - **Entry points:** where each dart's shaft enters the board.
- **The board is the regulation steel-tip wire board** of the
  [WDF Playing and Tournament Rules, rev. 20](https://site.dartswdf.com/wp-content/uploads/2020/05/2018-02-28_WDF_Playing_and_Tournament_Rules_rev20.pdf),
  §4.01, checked against that PDF on 2026-11-11. The rules fix the bull and 25 rings by their inside
  diameters (12.7 mm and 31.8 mm), the treble and double wires by their outside edge (107.4 mm and
  170.0 mm from the centre), and both narrow rings as 8.0 mm wide measured inside wire to inside
  wire. A wire may be 1.27–1.85 mm thick, written *w*. Each wire is a band, in mm from the centre:

  | Wire | Inner edge | Outer edge |
  | --- | --- | --- |
  | Bull ring | 6.35 | 6.35 + *w* |
  | 25 ring | 15.9 | 15.9 + *w* |
  | Inner treble wire | 99.4 − 2*w* | 99.4 − *w* |
  | Outer treble wire | 107.4 − *w* | 107.4 |
  | Inner double wire | 162.0 − 2*w* | 162.0 − *w* |
  | Outer double wire | 170.0 − *w* | 170.0 |

  A region runs between the wires around it, and a dart scores on the side of the wire its point
  enters (§3.03). The app takes *w* as 1.5 mm. A real board's wire differs from that by at most
  0.35 mm, so an edge measured across one wire moves by up to 0.35 mm and the inner treble and
  double edges, measured across two, by up to 0.7 mm: both inside the 2 mm wire margin below. Older BDO tables give the treble as 107.0 mm; WDF rev. 20 gives 107.4 mm, and that is used.
  Segments run clockwise from the top starting at 20: 20, 1, 18, 4, 13, 6, 10, 15, 2, 17, 3, 19, 7,
  16, 8, 11, 14, 9, 12, 5.
- **The homography is fitted with RANSAC.** Each entry point is mapped into board millimetres and
  scored there. Only the entry point is mapped: the homography is correct only on the board's plane,
  and a dart's flight sticks out of it.
- **Several photos are merged in board millimetres, one dart to one dart.** Each further photo's
  Entry points are matched to the darts found so far by an assignment on distance, so two Entry
  points from the same photo never land on one dart. A pair further apart than a gate of a few
  millimetres is not a match: those stay separate darts. A matched dart's position is the average of
  its Entry points, weighted by confidence. The app asks for **another angle** only when one of these
  is true:
  - fewer darts were found than were thrown;
  - a dart's confidence is low;
  - the photos disagree on a dart's segment;
  - an entry point sits within about 2 mm of a wire.
- **The model is trained off the phone, with permissively licensed code only** (amended
  2026-11-13, below), in this repo's `ml/` folder.
  `ml/` holds code only: the datasets, the labels and the training weights are git-ignored and never
  published, because the owner's photos show their home. The one thing that leaves `ml/` is the
  exported model file that ships inside the app, so scoring needs no network, and Play services
  does not supply the runtime. Which framework and which runtime is settled in phase M2 by
  measurement, not here (settled 2026-11-19, below).
- **Training data:**
  - the DeepDarts dataset, credited on the app's Credits screen;
  - the owner's own handheld photos from several angles, labelled. No public handheld set exists,
    and these are what the accuracy bar is measured on.
  
  A Roboflow dataset is added only after its page has been opened and both its licence and where its
  images came from are confirmed.

## Alternatives

- **Classical computer vision only:** red and green ring masks, an ellipse fit, and the segment
  boundaries as calibration points (Zgonc & Batagelj, ROSUS 2023). It finds the board well. It finds
  a dart's Entry point only by comparing against a photo taken before the dart from the same fixed
  camera, which a handheld phone does not have. **Kept as a cross-check** on the calibration, not as
  the way darts are found.
- **Fixed-camera systems (Autodarts, Scolia):** these use three cameras mounted around the board and
  compare frames from before and after each dart. The app has neither the mounted cameras nor the
  before frame. What carries over is the idea that more views settle a hidden dart, which is what
  the second angle is for.
- **A cloud vision model** (any hosted multimodal API): the photo would leave the phone, the app
  would need `INTERNET` and someone to pay per request, and nothing published shows such models
  locate a dart to the millimetre a wire needs.
- **Ultralytics YOLO**, the easiest route to train: AGPL-3.0, and its terms make the trained weights
  AGPL too. Using it means releasing the app under AGPL or buying a licence.

## Consequences

- **Most of the work is data.** Hundreds of labelled handheld photos from several angles have to be
  taken and labelled before any accuracy figure means anything. Phase M1 is that work and phase M2
  trains on it; both come before the app shows anything real. (Amended 2026-11-20: phase 1 is
  built alongside M2 with an interim model, and no build reaches a track anyone but the owner sees
  before a model meets phase M1's bar.)
- **A dart on a wire needs 1–2 mm of accuracy.** Lens distortion, a calibration point hidden by a
  dart, or the wrong spot on a dart taken for its Entry point each cost that much. So the app will sometimes be
  unsure, says so, and lets the player correct a dart by tapping the board.
- Steel-tip regulation boards only. A soft-tip board has different geometry and needs its own ADR.
- The app ships the model, which adds roughly 5–20 MB.
- CC BY 4.0 requires attribution. The DeepDarts dataset's credit belongs on the Credits screen from
  the first build that ships a model trained on it.

## Amendment — 2026-11-13: the Calibration points, DeepDarts' labels and the licence rule

Phase M1 ([`phase-M1.md`](../phase-M1.md)) writes the geometry above as code (`ml/src/darts_ml/board.py`)
and settles three things this ADR left open.

- **A Calibration point is the centre of a crossing**: where the centre line of the radial wire
  between two segments meets the centre line of one of the four ring wires. That is 20 × 4 = **80
  points**. Each radial wire lies on a segment boundary, at 9° plus a multiple of 18° clockwise from
  the top, and each ring wire's centre radius follows from the bands above with *w* = 1.5 mm:

  | Ring wire | Name | Centre radius (mm) |
  | --- | --- | --- |
  | Outer double | `do` | 169.25 |
  | Inner double | `di` | 159.75 |
  | Outer treble | `to` | 106.65 |
  | Inner treble | `ti` | 97.15 |

  A point is named `<ring>-<a>-<b>`, with `a` and `b` the segments either side in clockwise order,
  such as `do-20-1` and `ti-5-20`. The centre of a crossing is what the eye finds on a Photo; a wire's
  edge is not.
- **DeepDarts' labels come from IEEE DataPort's `labels_pkl.zip`**, which is CC BY 4.0, and not from
  the `dataset/labels.pkl` in `wmcnally/deep-darts`, which carries that repository's no-licence status.
  DataPort's **`models.zip` is not used**: those weights were trained with the unlicensed code, and M2
  starts from its own permissively licensed initialisation.
- **The licence rule is permissive licences only** (Apache, MIT, BSD and the like) for the code we
  adapt, train with, or ship. Copyleft code (GPL, AGPL) is none of those. The earlier wording, "Apache
  or MIT code only", contradicted this ADR's own table, which counts BSD-3 ncnn as usable.
  - **A runtime library bundled inside a dev tool's wheel** under a runtime exception or the LGPL is
    allowed, and listed in `ml/README.md`'s licence table. Today that is libgfortran (GPL-3.0 with the
    GCC Runtime Library Exception) and libquadmath (LGPL-2.1-or-later), both in NumPy's Linux wheel.
    They are allowed because `ml/` never ships: the app ships only the exported weights.
  - labelme, which is GPL-3.0, runs beside `ml/` through `uvx` to label Photos and never enters the
    lockfile, training or the app.

## Amendment — 2026-11-17: a GPL library inside the training runtime

Phase M2's gate ([`phase-M2.md`](../phase-M2.md) §1) found that PyTorch's ROCm build, the one that
trains on this machine's AMD GPU, bundles SuiteSparse's `libcholmod` with its Supernodal and Modify
modules, which are GPL-2.0-or-later. The rule above allowed only the LGPL or a runtime exception, so
it ruled the GPU out. The owner chose, on the gate's reading (9.7 minutes an epoch on the GPU, 20.9 on
the CPU), to allow this case:

- **A library under the GPL, bundled inside a dev tool's wheel, is allowed when the training never
  calls it and it never ships.** It is listed in `ml/README.md`'s licence table with what it is and
  why it is there. Today that is `libcholmod`, loaded with the ROCm runtime's sparse solvers, which a
  keypoint model does not use.
- **What did not change:** the code we adapt, train with or ship is permissive only, and nothing GPL
  reaches the app. The GPL governs distributing the library; `ml/` is never distributed, and the
  exported weights are the model's, not a work based on a sparse solver.
- A GPL library that the training *does* call, or one that would ship, is still out.

## Amendment — 2026-11-19: the model, the runtime, and MPL-2.0 inside it

Phase M2's checkpoint E ([`phase-M2.md`](../phase-M2.md) §5, R4) settles what this ADR left to M2.
The readings put no runtime behind, so the choice fell to what each brings into the app. The
runtime chosen compiles in MPL-2.0 code, which the rule above did not allow.

- **The model** is a heatmap keypoint network written in `ml/` in PyTorch, on torchvision's
  MobileNetV3-Large, trained from random weights (phase-M2.md D1, D2 and §2).
- **The runtime is LiteRT 1.4.2, bundled in the app, through its Interpreter API:**
  `com.google.ai.edge.litert:litert:1.4.2` from Google's Maven, on the CPU. It depends on nothing
  but its own `litert-api`, carries no Play part, and leaves the merged manifest unchanged. In a
  spike on emulator `urgent-api26` (Android 8) it ran the model in an instrumented test. The model
  file is `best.tflite`, 12.8 MB, which scores every DeepDarts val Visit as PyTorch does; parity and
  latency were read on LiteRT 2.x, which runs the same kernels (`phase-M2.md` R4).
- **ONNX Runtime is set aside for what its AAR merges.** 1.32.0 declares `INTERNET`,
  `ACCESS_NETWORK_STATE` and a provider, `ai.onnxruntime.TelemetryInitializer`, that starts at app
  launch, loads the native library and builds an HTTP client, its library carrying Microsoft's
  OneCollector telemetry endpoint; ADR-0007's removal keeps `INTERNET` out, but the
  provider would still merge, and phase S's opt-in upload would hand it a network.
- **LiteRT 2.x is set aside for its Play dependency.** 2.3.2's `litert-api` depends on
  `com.google.android.play:ai-delivery`, under the Play Core terms, which brings WorkManager and Room
  (against ADR-0003 and the app's no-database rule) and adds `FOREGROUND_SERVICE` and
  `FOREGROUND_SERVICE_DATA_SYNC` to the manifest. **ncnn stays the fallback.**
- **1.x is the older line, and the owner accepted that.** Code written against 1.x's
  `org.tensorflow.lite.Interpreter` also runs on 2.x, which still ships that class in 2.3.2, so a
  later move is a dependency change, not a rewrite.
- **The size is small.** 1.4.2's native library is 4.27 MiB on arm64-v8a, 1.74 MiB deflated,
  against ONNX Runtime's 34.74 MiB. The 5–20 MB under Consequences counted the model alone.
- **MPL-2.0 is allowed for a library bundled unmodified and credited on the app's Credits screen**,
  with a link to its source. Its copyleft covers changes to its own files, and none are made.
  1.4.2's AAR carries one `LICENSE`, TensorFlow's Apache-2.0 with Caffe's BSD-2-Clause notice, and
  nothing else; its native library also compiles in Eigen (MPL-2.0, as `EigenForTFLite`) and, by
  their symbols, XNNPACK, ruy, gemmlowp, FlatBuffers, fft2d and cpuinfo, which that file does not
  list. A modified MPL-2.0 file is still out. MPL-2.0 packages that only run in `ml/`, tqdm in the
  `export` extra and certifi in `litert`, never ship and are listed in `ml/README.md`'s licence
  table like the rest.
- **Phase 1 owes two things from this.** The Credits screen names LiteRT, Eigen and the other
  libraries compiled into LiteRT's native library, each under its own licence, from the first build
  that ships the model, beside DeepDarts; the ones the build's dependency list cannot see go in
  `SupportConfig.BUNDLED_CREDITS`. And inference sets its thread count: LiteRT's default is one
  thread, which read about 93 ms against 29–31 ms at four on the emulator (`benchmark_model` 2.3.1),
  and the count is chosen on the phone's reading.

## Amendment — 2026-11-20: the shipped model is committed, and the Credits are final

Phase 1's D1 ([`phase-1.md`](../phase-1.md) §2) settles where the exported model lives, and its
checkpoint A ships it.

- **Training weights stay out of git; the shipped model is in.** "Weights" in the Decision above
  meant `ml/`'s training weights (`best.pt`, `last.pt`) and the data, and those still never enter
  git. The exported `.tflite` the app ships is a build input like an icon, and anyone can unzip it
  from the public APK: it is committed at `app/src/main/assets/model/darts.tflite`, beside its
  export record `darts.json` (run, weights SHA-256, size, operations). Swapping it is a commit that
  replaces both files.
- **The Credits list is final**, from the first build that carries the model: LiteRT (Apache-2.0,
  in the dependency list), and through `SupportConfig.BUNDLED_CREDITS` Eigen (MPL-2.0, with a link to
  its source), XNNPACK (BSD-3-Clause), ruy, gemmlowp and FlatBuffers (Apache-2.0), cpuinfo and
  pthreadpool (BSD-2-Clause), FP16 and FXdiv (MIT), fft2d (Takuya Ooura's own terms, linked) and the
  DeepDarts dataset (CC BY 4.0). pthreadpool, FP16 and FXdiv leave no symbols in the stripped
  library; they are in it by TensorFlow's build, whose XNNPACK delegate and XNNPACK itself depend on
  them. Each SPDX licence's text, with the copyright lines its notice asks for, is in
  `assets/licences/`.

## Amendment — 2026-11-21: synthetic renders as a training source

Phase M2's escalation list ([`phase-M2.md`](../phase-M2.md) §7) names synthetic renders; they are
taken up now, before the bar's readings.

- **The renderer is the owner's fork,** `maks-sredniawa/darts-render`, of `ahie/darts-model`
  (Apache-2.0, row added to the table above). The fork replaces the original's numeral meshes and
  printed-mark atlas with ones generated from SIL OFL 1.1 fonts and puts its rings on `board.py`'s
  wire centres. Only its rendered frames and their labels are used: not darts-model's trained
  weights, and no frame is composited over Places365 photographs, whose terms limit them to
  non-commercial research. Nothing from the renderer ships in the app.
- **Only from darts-render PR #1 on.** The OFL assets and the wire-centre rings arrive with
  darts-render PR #1, `feat: owner-like renders with licence-clean assets`; the pipeline uses the
  renderer at `6ece137`, where it landed, or later; both render sets imported on 2026-11-21 come from
  `6ece137`. Frames from an earlier commit carry darts-model's
  original assets and must not be used; their rings are off the wires, so `renders import`'s
  residual check refuses them.
- **Renders train, they do not choose.** A run is still chosen on DeepDarts val (and the Validation
  sessions once F has them); a held-out tenth of the rendered frames is read beside it and reported
  apart. Each render set's manifest names the renderer commit and options that made it.
- **The owner's marked Visits are the real test set.** `evaluate-marked` reads a chosen run on them;
  they are never trained or chosen on.
- **2026-11-22: no render mix kept so far.** None beat the shipped run on DeepDarts val; the runs
  and figures are in [`phase-M2.md`](../phase-M2.md) §7.

## Amendment — 2026-11-21: public real photos as a training source

- **`dart-pose-v6` trains beside DeepDarts** (`train --public`, row added to the table above). Its
  photos are one real board seen by fixed webcams at steep side angles, which DeepDarts and the
  renders lack; its tip labels are the dataset's, and its Calibration points come from run
  `2026-11-19-darts-640-s2-ring-ext`, so the ones that run only projected weigh `PROJECTED_WEIGHT`.
  How it was imported, and its credit line, are in `ml/README.md`, *Public sets*.
- **Its page was opened and its origin confirmed**, as *Training data* above requires. The owner
  opened the Roboflow page on 2026-11-20 in their own browser: licence "CC BY 4.0"; the photos are
  the uploader's own rig of fixed USB webcams (640×480 `snapshot_usb_cam1_*` / `snapshot_usb_cam2_*`)
  round one Winmau board on an orange surround, not DeepDarts. A 64-bit pHash of all 1,317 source
  photos (whole frame and centre square, 8 flips and rotations) against DeepDarts' 16,050 crops found
  none within 8 bits; the closest is 10 bits, a plainly different board. The check is in the set's
  `manifest.json`, `deepdarts_duplicates`.
- **It trains, it does not choose.** A run is still chosen on DeepDarts val; the set's last tenth of
  frame numbers per camera series is read beside it as `public_figures`. Those frames share their
  camera's viewpoint with its training frames, so `public_figures` measure the same rig, not new
  angles. Each run's `config.json`
  records the set's licence, mirror, counts and credit.
- **Credited if it ships.** A shipped model trained on it adds its credit to the Credits screen
  (`SupportConfig.BUNDLED_CREDITS`), as DeepDarts' is.
- **2026-11-22: dropped after its runs.** None of them beat the shipped run on DeepDarts val; the
  runs and figures are in [`phase-M2.md`](../phase-M2.md) §7. The rules above stand if it is tried
  again.

## Amendment — 2026-11-22: a Mounted camera, and the fixed-camera alternative reopened in part

ADR-0009 adds a Mounted camera: a spare phone running this app, fixed beside the Board, that takes a
Photo when the Player's phone asks ([`phase-G.md`](../phase-G.md)). Three things above change.

- **The Context's "no fixed camera" now holds for the handheld path only.** A Mounted camera is a
  fixed camera. It still has no frame from before the Visit: it takes one still after the Visit, when
  the player taps, so the model, the homography and the scoring above apply to its Photo unchanged.
- **The Context's "a player's photos never leave the phone" becomes "never leave the player's own
  phones".** A Mounted camera's Photo goes to the Player's phone over the local network, through a
  pinned, encrypted link, and nowhere else (ADR-0009, decisions 3 and 4). Nothing reaches a server.
- **The fixed-camera alternative is reopened in part.** Autodarts and Scolia compare frames from
  before and after each Dart; a Mounted camera could take a before frame. That is not taken up: one
  model serves both paths, and a before frame means the camera watching the Board through a Visit,
  which `PLAN.md` keeps out. Comparing frames stays open as a later cross-check on a Mounted camera's
  Photos, like the classical ring fit above. A homography fitted once and reused across Visits is out
  too, for the reason in `phase-G.md`, *The tempting one*.

The bar is unchanged and is read again from the Mounted camera's own positions: its Board half is
phase G's gate, its Darts half closes the phase (`phase-G.md` §2, R8). A Capture session from a
Mounted camera is one camera at one position (`CONTEXT.md`), and is drawn into the Held-out set or
training like any other.

## Amendment — 2026-11-23: no Dart beyond 1.8 Board radii

An Entry point more than 1.8 Board radii from the bull (the outer double ring's outer edge is 1.0),
in Board mm through the homography, is dropped before the three most confident are kept, so the
next one takes its place (`FARTHEST_RADII` in `decode.py` and `Decode.kt`). Of DeepDarts' 32,027
labelled tips, 0.74% lie beyond 1.5 radii, 0.03% beyond 1.7 and none beyond 2.0 (the farthest at
1.87); a Dart that far out is in the wall and scores a Miss anyway. A Mounted camera sees a wall full
of holes and splinters around the Board, and one of those could otherwise take a Dart's place.

## Amendment — 2026-12-08: a Dart is found whole, from share-alike and Fable-labelled data

The shipped model finds a Dart as one small point, and on the owner's own Board that point lands on
anything shaped like a Dart's point: the number ring's clips, printed logos, wires, holes in the
wall. Of the owner's 17 marked Visits (2026-11-20) none was scored exactly right, though the Board
was found on all 17. The owner decided on 2026-11-23 to stop tuning that point and to find each Dart
as a whole object instead. The plan behind this amendment is in
`DARTS_DATA/plans/2026-11-23-whole-dart-model-loss-review.md`.

- **A second model finds Darts, whole.** Per Dart it gives a box round the whole Dart, its Entry
  point, its Rear point (where the flight meets the shaft, on the Dart's axis: `CONTEXT.md`), a
  visibility per point and a confidence. A clip has no barrel and no flight, so it cannot pass for a
  Dart. The Calibration points, the homography and the scoring above are unchanged: the shipped
  model still finds the Board, and only the Entry point is mapped and scored.
- **It replaces the shipped model's Darts only when it beats it** on the owner's marked Visits, read
  once per candidate, and passes the latency gate on the owner's phone. It takes the place of the
  shipped model's second pass, the framed crop, so it passes when its pass there is no slower than
  the shipped model's own: about 620 ms, half of what phase 1's R2 read for both passes, read with
  `benchmark_model` at the app's thread count. That is not read yet. Until then the app does not
  change.
- **Its candidates are permissively licensed designs, reimplemented in `ml/`:** an RTMDet-tiny or -s
  layout (RTMDet is Apache-2.0; CSPNeXt, MMDetection's names) or a CenterNet-style head (CenterNet
  is MIT) on MobileNetV3-Large, each with a Dart head. All of them export to LiteRT with built-in
  operations only; the phone's reading chooses between them. Ultralytics stays out, as above.
- **Its weights start from the shipped model's backbone (owner, 2026-12-08).** The first run puts
  the CenterNet-style head on the shipped run's MobileNetV3-Large backbone, which was trained from
  random weights on DeepDarts and already knows Boards and Darts. A twin run from random weights
  measures what that start is worth, which phase M2 never measured. ImageNet-pretrained weights stay
  out, as phase M2's D2 decided: the licence question it names is still unanswered. An RTMDet
  layout, which cannot take that backbone, trains from random weights.
- **Training data** (in `DARTS_DATA`, never in git, as above): the owner's Mounted camera Photos,
  dartscribe and the eight Roboflow sets in the table above. No DeepDarts Photo is among them: `d1`
  is face-on and shows no flight to learn from, and `d2` (owner, 2026-12-07) is one board and one
  dart set, mostly near face-on, whose Entry points the owner could not place consistently. The
  first run still starts from the shipped backbone, which DeepDarts trained (above), so a model from
  that start owes DeepDarts' CC BY 4.0 credit all the same. Which Photos train, and at what weight,
  is `DARTS_DATA/labels/TRAINING-RULES.md`. Each Roboflow set's page was
  opened and its photos looked at, and each was hashed against DeepDarts' crops before use (the
  survey, including the sets left out, is `DARTS_DATA/plans/2026-11-24-small-angled-dart-sets.md`). dartscribe's
  1,175 training Photos were hashed the same way on 2026-12-08: the closest three sit at 8 bits and
  show a Winmau Blade 6, not DeepDarts' Eastpoint board, so none is a copy
  (`DARTS_DATA/dartscribe/work/phash-vs-deepdarts.json`).
- **Share-alike is accepted (owner, 2026-11-20).** dartscribe is CC BY-SA 4.0. A model trained on it
  is licensed CC BY-SA 4.0 if it counts as Adapted Material, which is unsettled, so it is treated as
  if it does: the model file is CC BY-SA 4.0, named so on the Credits screen, and never locked
  against copying. The app's code and everything else stay all-rights-reserved. Non-commercial data
  stays out.
- **The labels were placed by Fable** (`claude-fable-5-2`, through Anthropic's API), on the owner's
  instruction: an Entry point, Rear point and box per Dart, on grid images of each Photo. On a batch
  of 21 DeepDarts Darts the owner labelled by hand, Fable's Rear points had a median error of 7.8
  px, against 12.7 px for Opus, 23 px for SAM 2 and 28.5 px for OpenCV. **The owner then reviewed
  2,448 Photos by hand, among them every Photo with Darts that trains**: their points replace
  Fable's, and the Photos they marked too blurry are left out. Only the empty Boards, which hold no
  Dart to place, keep Fable's word unchecked. The owner's Mounted camera Photos were sent to the API
  for this, by the owner's choice; this is labelling on the owner's computer, and the app still
  sends no Photo anywhere.
- **Owed from the first build that ships a model trained on them.** Credits: dartscribe ("Ercan
  Akyürek", CC BY-SA 4.0) and each Roboflow workspace in the table above (CC BY 4.0), beside
  DeepDarts, in `SupportConfig.BUNDLED_CREDITS`, plus the model file's own CC BY-SA 4.0 line.
  DeepDarts' credit stays in any case while the shipped model finds the Board, and a whole-dart
  model started from the shipped backbone owes it too. That build also owes a paragraph in `LICENSE`
  excepting the model file as CC BY-SA 4.0, and the CC BY-SA 4.0 text in `assets/licences/`.
  `LICENSE` is not changed before then: no such model ships yet.

### Read, and shipped — 2026-12-09

Both gates were read on run `2026-12-08-whole-dart-2` at 640 px: its pass 282 ms on the owner's
phone, the same as the shipped pass, and the owner's marked Visits 41/101 exactly right against the
shipped model's 22/101. The app's Kotlin port then matched Python on that phone (`phase-W.md` R1, R2),
and from 0.4.0 the whole-dart model is the app's second pass: the shipped model finds the Board
alone, and the Credits, the `LICENSE` paragraph and the CC BY-SA 4.0 text above ship with it.

## Amendment — 2026-12-09: the owner's marked Visits are fenced into training days and a test set

The 2026-11-21 amendment says the owner's marked Visits "are never trained or chosen on". That no
longer held. On 2026-12-09 all 42 manifest Photos from `phone-captures/2026-11-23` turned out to be
training data for whole-dart runs 1 to 6 (39 train, 3 val), and they are 42 of the 101 marked
Visits `evaluate-marked` read. The 2026-12-08 gate's 41/101 for run `2026-12-08-whole-dart-2`
(*Read, and shipped* above) was therefore read partly on Photos it trained on.

The owner decided on 2026-12-09:

- **Training days are listed.** `$DARTS_DATA/labels/training-batches.toml` names the `phone-captures`
  days whose marked Visits may train; today 2026-11-23 and 2026-12-09.
- **Training refuses the rest.** Every step that reads the training manifest refuses a
  `phone-captures` Photo from a day not on that list.
- **`evaluate-marked` skips both kinds:** the Visits of a listed day, and any Visit whose Photo the
  manifest names, whatever its day.
- **The test set is the marked Visits of unlisted days:** 36 today, 17 of 2026-11-20 and 19 of
  2026-11-22. They are read, never trained or chosen on, as the 2026-11-21 amendment meant.
- **Run 2 is read once on that set** to restate the gate figure; a later change records the result.

### Read — 2026-12-10

On the 36 Visits, all handheld, the shipped keypoint model reads 4 exactly right and 47/108 Darts;
run `2026-12-08-whole-dart-2` reads 0 and 25/108 (27/108 with the Board from the first pass alone),
and run `2026-12-09-whole-dart-7-mount2`, chosen on val before the read, 0 and 25/108 (31/108). The
2026-12-08 gate's 41/101 rested on the 2026-11-23 Mounted camera Visits the model trained on: on
handheld Visits it never saw, the whole-dart second pass the app ships from 0.4.0 reads worse than
the pass it replaced (`phase-W.md` R4). The cause, read outside the test set: the whole-dart model
cannot see a Dart photographed face-on, where its shaft points at the camera, because only 28 of its
1522 training Photos with Darts are face-on; on angled Photos it beats the keypoint pass, on face-on
ones it loses to it (`phase-W.md` R4). What the app does about it is the owner's decision, recorded
when taken.

**Taken 2026-12-10 (owner):** until one model reads both views, the app routes each Photo by how
face-on its first-pass Board is: from an axis ratio of 0.95 (`phase-W.md` §5, chosen outside the
test set in R5) to the keypoint second pass, otherwise to the whole-dart pass. From 0.6.1; on the 36
Visits it reads 4 exactly right and 47/108 Darts (`phase-W.md` R6).

## Amendment — 2026-12-10: Sent Photos, by the player's choice

[ADR-0011](0011-a-player-chooses-each-photo-sent-to-train-the-model-and-can-delete-it.md)
lets a player send a Photo they choose to the developer's store to help train the model
([`phase-S.md`](../phase-S.md)). Three things above change.

- **The Context's "never leave the player's own phones"** (the 2026-11-22 amendment) gains *unless the
  player sends one*.
- ***Training data* gains Sent Photos**, as the source `shared`, each reviewed by the owner before it
  can train (ADR-0011 decision 9).
- **The 2026-12-09 fence gains ADR-0011 decision 9's rules**: a Sent Photo is never in the marked
  Visits' test set nor read by `evaluate-marked`, one within 8 bits of pHash of a `phone-captures`
  Photo is dropped as the owner's own (the near-duplicate rule), one matching a Photo of DeepDarts,
  dartscribe or a Roboflow set is dropped too (the public-set match rule), and one cluster of Sent
  Photos in five is held out.

## Amendment — 2026-12-10: one owner Photo ships as the Sample Photo

The Decision keeps the owner's Photos out of git and unpublished, because they show their home.
Phase 3's D5 (b) ([`phase-3.md`](../phase-3.md)) makes one exception: the Sample Photo,
`app/src/main/assets/sample/sample.jpg`, is committed and ships in the app, beside its record
`sample.json` (its day, its source and the reading `SamplePhotoTest` holds it to).

- **One Photo, from a training day.** It is the 2026-12-09 marked Visit `08780db6`, a day
  `training-batches.toml` lists (2026-12-09 amendment, above). A Photo of a test-set day never ships
  and is never chosen as the Sample.
- **Nothing of the home.** It shows the Board and the bare wall around it, and carries no EXIF, so
  no place or time.
- **Everything else stays in `DARTS_DATA`.** A later Sample replaces this file and its record,
  chosen the same way.
