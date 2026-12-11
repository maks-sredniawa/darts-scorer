"""The whole-dart model's training data: the owner's label manifest, the crop around the found Board, and
the targets ($DARTS_DATA/labels/TRAINING-RULES.md)."""

from __future__ import annotations

import json
import math
from collections import Counter
from dataclasses import dataclass, replace
from pathlib import Path
from typing import NamedTuple

import numpy as np
import torch
from PIL import Image, ImageDraw, ImageFilter

from . import DartsMlError
from .augment import framing, letterbox, photometric, warp
from .homography import invert, project
from .images import open_srgb
from .paths import DataDir
from .shared import sync_before_training, untrainable
from .training_batches import capture_day, training_days
from .training_data import normalise, splat

ENTRY_STRIDE = 2
REAR_STRIDE = 4
UNIT_PX = 64.0
FILL = 0.67
ENTRY_SIGMA_CELLS = 1.0
REAR_SIGMA_CELLS = 2.0
HIDDEN_RADIUS_PX = 16.0
CLOSE_PAIR = 0.25
MOST_DARTS = 8
MOUNT = "mount"
MOUNT_SHARE = 0.2
EMPTY_SHARE = 0.2
NEGATIVES = "negatives"
NEGATIVES_SHARE = 0.1
NEGATIVES_DRAWS = 3.0
NEGATIVE_WEIGHT = 2.0
CLOSE_PAIR_DRAWS = 3.0
COPY_PASTE = 0.5
PASTE_TRIES = 6
PASTE_TURN_DEG = 12.0
PASTE_SCALE = (0.9, 1.1)
PASTE_NEAR_PX = 6.0
PASTE_NEAR = 0.25
PASTE_COVERS = 8
DONOR_TRIES = 4
FEATHER_PX = 3.0
# The band a Dart covers, as (distance from the Entry point, half-width), both in Dart lengths: the point and
# barrel narrow, the flights a kite widest short of the Rear point, so the donor's board shows as little as it can.
DART_BAND = ((0.0, 0.02), (0.55, 0.035), (0.68, 0.06), (0.86, 0.16), (1.06, 0.07))
LOW_TIER_DRAWS = 0.5
OBJ, ENTRY, BOX, REAR = range(4)


@dataclass(frozen=True)
class Dart:
    entry: tuple[float, float]
    rear: tuple[float, float]
    box: tuple[float, float, float, float]
    weights: tuple[float, float, float, float] = (1.0, 1.0, 1.0, 1.0)
    rear_cut: bool = False

    @property
    def length(self) -> float:
        return math.dist(self.entry, self.rear)

    def moved(self, matrix: np.ndarray) -> Dart:
        x0, y0, x1, y1 = self.box
        entry, rear, *corners = project(matrix, [self.entry, self.rear, (x0, y0), (x1, y0), (x1, y1), (x0, y1)])
        low, high = np.min(corners, axis=0), np.max(corners, axis=0)
        return replace(self, entry=tuple(entry), rear=tuple(rear), box=(*low, *high))


@dataclass(frozen=True)
class Photo:
    id: str
    path: Path
    source: str
    split: str
    darts: tuple[Dart, ...] = ()
    hidden: tuple[tuple[float, float], ...] = ()
    ignored: tuple[tuple[float, float, float, float], ...] = ()
    to_board: np.ndarray | None = None
    tier: str = "normal"
    negatives: tuple[tuple[float, float, float, float], ...] = ()
    judged: bool = False

    @property
    def empty(self) -> bool:
        return not self.darts and not self.hidden and not self.ignored

    @property
    def close_pair(self) -> bool:
        return bool(close_pairs(self.darts))


def close_pairs(darts) -> list[tuple[int, int]]:
    return [(i, j) for i, a in enumerate(darts) for j, b in enumerate(darts[:i])
            if math.dist(a.entry, b.entry) < CLOSE_PAIR * (a.length + b.length) / 2]


def photos(data: DataDir, split: str | None = None) -> list[Photo]:
    manifest = _json(data.whole_dart_manifest(), "labels/build_training_manifest.py writes it")
    if sync_before_training(data, [r["file"] for r in manifest["photos"]]):
        manifest = _json(data.whole_dart_manifest(), "labels/build_training_manifest.py writes it")
    _refuse_test_visits(data, manifest["photos"])
    boards = _json(data.whole_dart_boards(), "the shipped run's Board for each manifest Photo")["photos"]
    return [_photo(data.root, record, boards.get(record["file"])) for record in manifest["photos"]
            if split is None or record["split"] == split]


def _refuse_test_visits(data: DataDir, records) -> None:
    days = training_days(data)
    unlisted = [r["file"] for r in records if capture_day(r["file"]) not in (None, *days)]
    if unlisted:
        raise DartsMlError(
            f"{data.whole_dart_manifest()} trains on {len(unlisted)} marked Visits from phone-captures days not "
            f"listed in {data.training_batches()}, so from the owner's read-once test set:\n" + "\n".join(unlisted))
    refused = untrainable(data, [r["file"] for r in records])
    if refused:
        raise DartsMlError(f"{data.whole_dart_manifest()} names {len(refused)} Sent Photos training must refuse "
                           "(ADR-0011 decision 9):\n" + "\n".join(refused))


def _json(path: Path, what: str):
    if not path.exists():
        raise DartsMlError(f"no {path}: {what}")
    return json.loads(path.read_text(encoding="utf-8"))


def _photo(root: Path, record: dict, to_board) -> Photo:
    darts = tuple(Dart(tuple(d["tip"]), tuple(d["back"]), tuple(d["box"]),
                       tuple(d["w"][key] for key in ("obj", "tip", "box", "back")), bool(d["back_cut"]))
                  for d in record["darts"])
    return Photo(record["id"], root / record["file"], record["source"], record["split"], darts,
                 tuple(tuple(i["hint"]) for i in record["ignore"] if "hint" in i),
                 tuple(tuple(i["box"]) for i in record["ignore"] if "hint" not in i),
                 None if to_board is None else np.array(to_board), record.get("tier", "normal"),
                 tuple(tuple(n["box"]) for n in record.get("negatives", ())), bool(record.get("finds_judged")))


@dataclass(frozen=True)
class Jitter:
    fill: tuple[float, float] = (0.6, 0.75)
    shift: float = 0.04
    roll_deg: float = 10.0
    perspective: float = 0.05
    letterbox_scale: tuple[float, float] = (0.85, 1.0)


JITTER = Jitter()


def frame(photo: Photo, photo_size, size: int, rng: np.random.Generator | None = None,
          jitter: Jitter = JITTER) -> np.ndarray:
    """The Photo-to-input matrix: the found Board at FILL of the frame, as the app's second pass crops it, or
    the whole Photo where no Board was found. rng jitters it for training, never mirroring."""
    if photo.to_board is None:
        base = letterbox(photo_size, size)
        return base if rng is None else _jittered(size, rng, jitter, rng.uniform(*jitter.letterbox_scale)) @ base
    to_photo = invert(photo.to_board)
    if rng is None:
        return framing(to_photo, size, FILL)
    base = framing(to_photo, size, rng.uniform(*jitter.fill), rng.uniform(-jitter.shift, jitter.shift, 2))
    return _jittered(size, rng, jitter) @ base


def _jittered(size: int, rng: np.random.Generator, jitter: Jitter, scale: float = 1.0) -> np.ndarray:
    half = size / 2
    roll = math.radians(rng.uniform(-jitter.roll_deg, jitter.roll_deg))
    c, s = scale * math.cos(roll), scale * math.sin(roll)
    tilt = rng.uniform(-jitter.perspective, jitter.perspective, 2) / half
    centre = np.array([[1, 0, half], [0, 1, half], [0, 0, 1.0]])
    return centre @ np.array([[1, 0, 0], [0, 1, 0], [tilt[0], tilt[1], 1.0]]) @ np.array(
        [[c, -s, 0], [s, c, 0], [0, 0, 1.0]]) @ invert(centre)


class Targets(NamedTuple):
    """The two heatmaps with a weight per cell (0 where nothing is taught), then one row per Dart whose Entry
    point is in the frame: its cell (row, column) at ENTRY_STRIDE and what that cell should say. rear and
    box are in UNIT_PX, from the Entry point. exempt is 1 where the labels may miss a Dart."""
    entry_heat: np.ndarray
    entry_weight: np.ndarray
    rear_heat: np.ndarray
    rear_weight: np.ndarray
    cells: np.ndarray
    offsets: np.ndarray
    rear: np.ndarray
    box: np.ndarray
    visible: np.ndarray
    weights: np.ndarray
    length: np.ndarray
    exempt: np.ndarray


def targets(darts, size: int, hidden=(), ignored=(), exempt: bool = True, negatives=()) -> Targets:
    """darts, hidden, ignored and negatives are in input pixels. A negative is a box the owner judged not to
    be a Dart: its cells are taught background at NEGATIVE_WEIGHT, except where a mask covers them and at a
    Dart's own Entry and Rear cells, which keep that Dart's weights."""
    entry_cells, rear_cells = size // ENTRY_STRIDE, size // REAR_STRIDE
    entry_heat = np.zeros((entry_cells, entry_cells), dtype=np.float32)
    entry_weight = np.ones_like(entry_heat)
    rear_heat = np.zeros((rear_cells, rear_cells), dtype=np.float32)
    rear_weight = np.ones_like(rear_heat)
    cells = np.zeros((MOST_DARTS, 2), dtype=np.int64)
    offsets, rear = np.zeros((MOST_DARTS, 2), dtype=np.float32), np.zeros((MOST_DARTS, 2), dtype=np.float32)
    box = np.zeros((MOST_DARTS, 4), dtype=np.float32)
    visible, length = np.zeros(MOST_DARTS, dtype=np.float32), np.ones(MOST_DARTS, dtype=np.float32)
    weights = np.zeros((MOST_DARTS, 4), dtype=np.float32)
    for region in negatives:
        _fill(entry_weight, region, ENTRY_STRIDE, NEGATIVE_WEIGHT)
        _fill(rear_weight, region, REAR_STRIDE, NEGATIVE_WEIGHT)
    for x, y in hidden:
        reach = HIDDEN_RADIUS_PX
        _clear(entry_weight, (x - reach, y - reach, x + reach, y + reach), ENTRY_STRIDE)
    for region in ignored:
        _clear(entry_weight, region, ENTRY_STRIDE)
        _clear(rear_weight, region, REAR_STRIDE)
    row = 0
    for dart in darts:
        rear_inside = _inside(dart.rear, size)
        if rear_inside and dart.weights[REAR] > 0:
            cx, cy = dart.rear[0] / REAR_STRIDE, dart.rear[1] / REAR_STRIDE
            splat(rear_heat, cx, cy, REAR_SIGMA_CELLS)
            rear_weight[int(cy), int(cx)] = dart.weights[REAR]
        if not _inside(dart.entry, size):
            continue
        if row == MOST_DARTS:
            raise DartsMlError(f"more than {MOST_DARTS} Darts in one frame")
        ex, ey = dart.entry
        cx, cy = ex / ENTRY_STRIDE, ey / ENTRY_STRIDE
        ix, iy = int(cx), int(cy)
        splat(entry_heat, cx, cy, ENTRY_SIGMA_CELLS)
        entry_weight[iy, ix] = dart.weights[OBJ]
        cells[row] = iy, ix
        offsets[row] = cx - ix, cy - iy
        rear[row] = (dart.rear[0] - ex) / UNIT_PX, (dart.rear[1] - ey) / UNIT_PX
        x0, y0, x1, y1 = dart.box
        box[row] = np.maximum([ex - x0, ey - y0, x1 - ex, y1 - ey], 0) / UNIT_PX
        visible[row] = float(rear_inside and not dart.rear_cut)
        weights[row] = dart.weights
        length[row] = max(dart.length, 1.0)
        row += 1
    return Targets(entry_heat, entry_weight, rear_heat, rear_weight, cells, offsets, rear, box, visible, weights,
                   length, np.array(float(exempt), dtype=np.float32))


def _inside(point, size: int) -> bool:
    return 0 <= point[0] < size and 0 <= point[1] < size


def _clear(weight: np.ndarray, region, stride: int) -> None:
    _fill(weight, region, stride, 0.0)


def _fill(weight: np.ndarray, region, stride: int, value: float) -> None:
    x0, y0, x1, y1 = region
    cells = weight.shape[0]
    weight[_span(y0, y1, stride, cells), _span(x0, x1, stride, cells)] = value


def _span(low: float, high: float, stride: int, cells: int) -> slice:
    def clamp(index: int) -> int:
        return min(max(index, 0), cells)
    return slice(clamp(math.floor(low / stride)), clamp(math.ceil(high / stride) + 1))


def masks(photo: Photo, matrix: np.ndarray) -> tuple[list, list]:
    """The Photo's hidden Darts' points and its ignored boxes, in input pixels."""
    hidden = list(project(matrix, photo.hidden)) if photo.hidden else []
    return hidden, _boxes(photo.ignored, matrix)


def _boxes(regions, matrix: np.ndarray) -> list:
    return [Dart((0, 0), (0, 0), region).moved(matrix).box for region in regions]


def framed_targets(photo: Photo, matrix: np.ndarray, size: int, pasted=()) -> Targets:
    """pasted: Darts copied onto the input, already in input pixels."""
    hidden, ignored = masks(photo, matrix)
    return targets([d.moved(matrix) for d in photo.darts] + list(pasted), size, hidden, ignored,
                   exempt=not photo.empty and not photo.judged, negatives=_boxes(photo.negatives, matrix))


def donors(photos: list[Photo]) -> list[tuple[Photo, int]]:
    return [(p, k) for p in photos if p.to_board is not None
            for k, d in enumerate(p.darts) if min(d.weights) == 1.0 and not d.rear_cut]


def dart_band(dart: Dart, size: int) -> Image.Image:
    (ex, ey), length = dart.entry, max(dart.length, 1.0)
    ux, uy = (dart.rear[0] - ex) / length, (dart.rear[1] - ey) / length
    side = [(ex + ux * a * length - uy * (w * length + 2), ey + uy * a * length + ux * (w * length + 2)) for a, w in DART_BAND]
    other = [(ex + ux * a * length + uy * (w * length + 2), ey + uy * a * length - ux * (w * length + 2)) for a, w in DART_BAND]
    band = Image.new("L", (size, size), 0)
    ImageDraw.Draw(band).polygon(side + other[::-1], fill=255)
    return band.filter(ImageFilter.GaussianBlur(FEATHER_PX))


def alone(darts, k: int, size: int) -> bool:
    """Whether Dart k's band leaves every other Dart's Entry point out, so a paste of it carries no unlabelled point."""
    band = dart_band(darts[k], size)
    return not any(band.getpixel((int(d.entry[0]), int(d.entry[1]))) > PASTE_COVERS
                   for j, d in enumerate(darts) if j != k and _inside(d.entry, size))


def paste(framed: Image.Image, darts, donor: Image.Image, donor_dart: Dart, rng: np.random.Generator):
    """Copies donor_dart from the donor input onto framed beside one of darts, turned to point within
    PASTE_TURN_DEG of it, as Darts in one Photo do (the plan's axis evidence): the image and the new Dart, both in
    input pixels, the new Dart's box the donor's labelled one carried across. None when no anchor is in the frame,
    the donor Dart is shorter than a pixel, or no place clears every other Dart's point."""
    size = framed.width
    anchors = [d for d in darts if _inside(d.entry, size)]
    if not anchors or donor_dart.length < 1:
        return None
    for _ in range(PASTE_TRIES):
        anchor = anchors[rng.integers(len(anchors))]
        turn = math.atan2(anchor.rear[1] - anchor.entry[1], anchor.rear[0] - anchor.entry[0]) + \
            math.radians(rng.uniform(-PASTE_TURN_DEG, PASTE_TURN_DEG))
        length = anchor.length * rng.uniform(*PASTE_SCALE)
        reach = rng.uniform(PASTE_NEAR_PX, max(PASTE_NEAR_PX + 1, PASTE_NEAR * anchor.length))
        heading = rng.uniform(0, 2 * math.pi)
        entry = (anchor.entry[0] + reach * math.cos(heading), anchor.entry[1] + reach * math.sin(heading))
        if not _inside(entry, size) or any(math.dist(entry, d.entry) < PASTE_NEAR_PX for d in darts):
            continue
        new = Dart(entry, (entry[0] + length * math.cos(turn), entry[1] + length * math.sin(turn)), (0, 0, 0, 0))
        band = dart_band(new, size)
        if any(band.getpixel((int(d.entry[0]), int(d.entry[1]))) > PASTE_COVERS for d in darts if _inside(d.entry, size)):
            continue
        if band.getbbox() is None:
            continue
        copied = donor.transform((size, size), Image.AFFINE, _onto(donor_dart, new), Image.BILINEAR)
        box = donor_dart.moved(placement(donor_dart, new)).box
        return Image.composite(copied, framed, band), replace(new, box=tuple(float(v) for v in box))
    return None


def placement(source: Dart, target: Dart) -> np.ndarray:
    """The similarity from the source's input to the target's that lays source's Entry and Rear points on target's."""
    s_angle = math.atan2(source.rear[1] - source.entry[1], source.rear[0] - source.entry[0])
    t_angle = math.atan2(target.rear[1] - target.entry[1], target.rear[0] - target.entry[0])
    scale, turn = target.length / source.length, t_angle - s_angle
    c, s = scale * math.cos(turn), scale * math.sin(turn)
    (sx, sy), (tx, ty) = source.entry, target.entry
    return np.array([[c, -s, tx - c * sx + s * sy], [s, c, ty - s * sx - c * sy], [0, 0, 1.0]])


def _onto(source: Dart, target: Dart) -> tuple:
    """PIL's inverse affine: for a pixel of the target input, where it comes from in the source's."""
    return tuple(float(v) for v in invert(placement(source, target))[:2].ravel())


class WholeDartDataset(torch.utils.data.Dataset):
    def __init__(self, photos: list[Photo], size: int, augment: bool = False, donors=(), copy_paste: float = 0.0) -> None:
        self.photos = photos
        self.size = size
        self.augment = augment
        self.donors = list(donors)
        self.copy_paste = copy_paste

    def __len__(self) -> int:
        return len(self.photos)

    def __getitem__(self, index: int) -> tuple[torch.Tensor, Targets]:
        photo = self.photos[index]
        image = open_srgb(photo.path)
        rng = np.random.default_rng(int(torch.randint(0, 2**62, ()))) if self.augment else None
        matrix = frame(photo, image.size, self.size, rng)
        framed = warp(image, matrix, self.size)
        pasted = ()
        if rng is not None and self.donors and photo.darts and rng.random() < self.copy_paste:
            framed, pasted = self._pasted(framed, photo, matrix, rng)
        if rng is not None:
            framed = photometric(framed, rng)
        made = framed_targets(photo, matrix, self.size, pasted)
        return normalise(framed), Targets(*map(torch.from_numpy, made))

    def _pasted(self, framed: Image.Image, photo: Photo, matrix: np.ndarray, rng: np.random.Generator):
        for _ in range(DONOR_TRIES):
            donor, k = self.donors[rng.integers(len(self.donors))]
            donor_image = open_srgb(donor.path)
            donor_matrix = frame(donor, donor_image.size, self.size)
            donor_darts = [d.moved(donor_matrix) for d in donor.darts]
            if not alone(donor_darts, k, self.size):
                continue
            result = paste(framed, [d.moved(matrix) for d in photo.darts], warp(donor_image, donor_matrix, self.size),
                           donor_darts[k], rng)
            return (framed, ()) if result is None else (result[0], (result[1],))
        return framed, ()


def group_of(photo: Photo) -> str:
    if photo.source == MOUNT:
        return MOUNT
    if photo.negatives:
        return NEGATIVES
    return "empty" if photo.empty else photo.source


def sampling_weights(photos: list[Photo]) -> list[float]:
    """Each Photo's chance of a draw: MOUNT_SHARE to the mount; to the others holding a judged negative,
    NEGATIVES_DRAWS times their natural share up to NEGATIVES_SHARE, so a few such Photos are not each drawn
    dozens of times an epoch; EMPTY_SHARE to empty Boards; the rest among
    the other sources by the square root of their size, so a set of four Photos is not drawn as often as one
    of five hundred; within a source, a Photo with a close pair counts twice."""
    draws = [(CLOSE_PAIR_DRAWS if p.close_pair else 1.0) * (LOW_TIER_DRAWS if p.tier == "low" else 1.0) for p in photos]
    sizes = Counter(group_of(p) for p in photos)
    negatives = min(NEGATIVES_SHARE, NEGATIVES_DRAWS * sizes[NEGATIVES] / len(photos))
    fixed = {MOUNT: MOUNT_SHARE, NEGATIVES: negatives, "empty": EMPTY_SHARE}
    rest = {group: math.sqrt(count) for group, count in sizes.items() if group not in fixed}
    left = 1 - sum(share for group, share in fixed.items() if group in sizes)
    shares = {group: left * root / sum(rest.values()) for group, root in rest.items()}
    shares.update({group: share for group, share in fixed.items() if group in sizes})
    totals = Counter()
    for photo, drawn in zip(photos, draws, strict=True):
        totals[group_of(photo)] += drawn
    scale = sum(shares.values())
    return [shares[group_of(p)] * drawn / totals[group_of(p)] / scale for p, drawn in zip(photos, draws, strict=True)]
