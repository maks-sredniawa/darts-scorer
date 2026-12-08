from __future__ import annotations

import math
from dataclasses import dataclass

import numpy as np

from .decode import _neighbourhood_max, sigmoid
from .whole_dart_data import ENTRY_STRIDE, REAR_STRIDE, UNIT_PX
from .whole_dart_model import BOX, HEAT, OFFSETS, REAR, VISIBLE, DartHeads

THRESHOLD = 0.25
SAME_DART = 0.08
REAR_REACH_CELLS = 2
REAR_VISIBLE = 0.5
SAME_DART_FLOOR_PX = 6.0


@dataclass(frozen=True)
class Found:
    """One Dart in input pixels. confidence is the Entry heat times the Rear heat at the predicted Rear point,
    or the Entry heat alone where the model reads the Rear point as not visible (rear_visible under 0.5: a cut
    flight, or out of the frame) or where that point is outside the frame. rear_heat is what the Rear heat reads
    there either way, None outside the frame."""
    entry: tuple[float, float]
    rear: tuple[float, float]
    box: tuple[float, float, float, float]
    confidence: float
    entry_heat: float
    rear_heat: float | None
    rear_visible: float

    @property
    def length(self) -> float:
        return math.dist(self.entry, self.rear)


def box_distances(raw: np.ndarray) -> np.ndarray:
    return np.logaddexp(0, raw)


def decode(heads: DartHeads, threshold: float = THRESHOLD, same_dart: float = SAME_DART) -> tuple[Found, ...]:
    """heads holds one Photo's logits, without the batch axis. No cut to three: that is the app's rule."""
    dart = heads.dart.astype(np.float64)
    entry = sigmoid(dart[HEAT])
    rear = sigmoid(heads.rear[0].astype(np.float64))
    ys, xs = np.nonzero((entry >= threshold) & (entry >= _neighbourhood_max(entry)))
    found = [_found(dart, entry, rear, ix, iy) for iy, ix in zip(ys, xs, strict=True)]
    return suppressed([f for f in found if f.confidence >= threshold], same_dart)


def _found(dart: np.ndarray, entry: np.ndarray, rear: np.ndarray, ix: int, iy: int) -> Found:
    at = dart[:, iy, ix]
    x, y = (ix + at[OFFSETS][0]) * ENTRY_STRIDE, (iy + at[OFFSETS][1]) * ENTRY_STRIDE
    rear_x, rear_y = x + at[REAR][0] * UNIT_PX, y + at[REAR][1] * UNIT_PX
    left, top, right, bottom = box_distances(at[BOX]) * UNIT_PX
    heat = float(entry[iy, ix])
    flight = _rear_heat(rear, rear_x, rear_y)
    visible = float(sigmoid(at[VISIBLE]))
    return Found((float(x), float(y)), (float(rear_x), float(rear_y)),
                 (float(x - left), float(y - top), float(x + right), float(y + bottom)),
                 heat if flight is None or visible < REAR_VISIBLE else heat * flight, heat, flight, visible)


def _rear_heat(rear: np.ndarray, x: float, y: float) -> float | None:
    cells = rear.shape[0]
    ix, iy = math.floor(x / REAR_STRIDE), math.floor(y / REAR_STRIDE)
    if not (0 <= ix < cells and 0 <= iy < cells):
        return None
    reach = REAR_REACH_CELLS
    return float(rear[max(0, iy - reach):iy + reach + 1, max(0, ix - reach):ix + reach + 1].max())


def suppressed(found, same_dart: float = SAME_DART) -> tuple[Found, ...]:
    """Two finds are one Dart only when their Entry points and their Rear points are both within same_dart of
    a Dart's length: Darts whose points touch keep their flights apart (the plan's axis evidence)."""
    kept: list[Found] = []
    for candidate in sorted(found, key=lambda f: -f.confidence):
        if not any(_same(candidate, other, same_dart) for other in kept):
            kept.append(candidate)
    return tuple(kept)


def _same(a: Found, b: Found, same_dart: float) -> bool:
    near = max(same_dart * (a.length + b.length) / 2, SAME_DART_FLOOR_PX)
    return math.dist(a.entry, b.entry) < near and math.dist(a.rear, b.rear) < near
