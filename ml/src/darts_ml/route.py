"""Which second pass reads a Photo's Darts: the whole-dart model cannot see a Dart photographed face-on, the
keypoint pass can (phase-W.md R4), so a Board seen face-on goes to the keypoint pass (phase-W.md §5)."""

from __future__ import annotations

import math

import numpy as np

from .homography import invert, project

RING_MM = 170.0
RING_POINTS = 72
FACE_ON_CUTOFF = 0.95

_ANGLES = np.arange(RING_POINTS) * (2 * math.pi / RING_POINTS)
_RING = RING_MM * np.column_stack([np.cos(_ANGLES), np.sin(_ANGLES)])


def axis_ratio(to_board: np.ndarray) -> float:
    """The minor over the major axis of the r = 170 mm ring projected into the Photo, from the spread of its points:
    1.0 face-on, smaller the more the Board is seen from the side."""
    pixels = project(invert(to_board), _RING)
    centred = pixels - pixels.mean(axis=0)
    xx = float((centred[:, 0] ** 2).sum())
    yy = float((centred[:, 1] ** 2).sum())
    xy = float((centred[:, 0] * centred[:, 1]).sum())
    spread = math.hypot(xx - yy, 2 * xy)
    return math.sqrt(max(xx + yy - spread, 0.0) / (xx + yy + spread))


def face_on(to_board: np.ndarray, cutoff: float = FACE_ON_CUTOFF) -> bool:
    return axis_ratio(to_board) >= cutoff


def routed(first: list, keypoint: list, whole: list, cutoff: float = FACE_ON_CUTOFF) -> list:
    """Per Photo, the keypoint second pass's reading where the first pass's Board is face-on, else the whole-dart
    model's; a Photo with no first-pass Board has none either way."""
    return [keypoint[i] if board.found and face_on(board.to_board, cutoff) else whole[i]
            for i, board in enumerate(first)]
