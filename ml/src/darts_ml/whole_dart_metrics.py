"""The whole-dart model's figures on labelled Photos. Finds with no label are counted but, in run 1, not yet
believed: the owner reviews them first (the plan's 2026-12-08 decisions)."""

from __future__ import annotations

import math
from dataclasses import dataclass, field

import numpy as np

from .homography import invert, project
from .whole_dart_data import HIDDEN_RADIUS_PX, REAR, Photo, close_pairs, masks
from .whole_dart_decode import Found

MATCH_MM = 10.0
SWAP = 0.15


@dataclass(frozen=True)
class Reading:
    """matched pairs a label's index with a find's; the rest of the finds by what they are."""
    labels: tuple
    matched: dict[int, int]
    entry_mm: dict[int, float]
    split: tuple[int, ...] = ()
    swapped: tuple[int, ...] = ()
    extra: tuple[int, ...] = ()
    masked: tuple[int, ...] = ()


def read(photo: Photo, matrix: np.ndarray, found: tuple[Found, ...]) -> Reading | None:
    """None for a Photo with no Board, where a millimetre means nothing."""
    if photo.to_board is None:
        return None
    labels = tuple(d.moved(matrix) for d in photo.darts)
    to_mm = photo.to_board @ invert(matrix)
    label_mm = project(to_mm, [d.entry for d in labels])
    found_mm = project(to_mm, [f.entry for f in found])
    apart = np.linalg.norm(label_mm[:, None] - found_mm[None], axis=2)
    matched: dict[int, int] = {}
    entry_mm: dict[int, float] = {}
    for flat in np.argsort(apart, axis=None):
        i, j = divmod(int(flat), max(len(found), 1))
        if apart[i, j] > MATCH_MM:
            break
        if i not in matched and j not in matched.values():
            matched[i], entry_mm[i] = j, float(apart[i, j])
    hidden, ignored = masks(photo, matrix)
    split, swapped, extra, masked = [], [], [], []
    for j, find in enumerate(found):
        if j in matched.values():
            continue
        if any(math.dist(find.entry, h) < HIDDEN_RADIUS_PX for h in hidden) or any(
                x0 <= find.entry[0] <= x1 and y0 <= find.entry[1] <= y1 for x0, y0, x1, y1 in ignored):
            masked.append(j)
        elif len(labels) and apart[:, j].min() <= MATCH_MM:
            split.append(j)
        elif any(math.dist(find.entry, d.rear) < SWAP * d.length for d in labels):
            swapped.append(j)
        else:
            extra.append(j)
    return Reading(labels, matched, entry_mm, tuple(split), tuple(swapped), tuple(extra), tuple(masked))


@dataclass
class Tally:
    photos: int = 0
    unread: int = 0
    labels: int = 0
    found: int = 0
    matched: int = 0
    split: int = 0
    swapped: int = 0
    extra: int = 0
    exact_count: int = 0
    pairs: int = 0
    pairs_found: int = 0
    empty_photos: int = 0
    empty_finds: int = 0
    entry_mm: list[float] = field(default_factory=list)
    rear_error: list[float] = field(default_factory=list)

    def add(self, photo: Photo, found: tuple[Found, ...], reading: Reading | None) -> None:
        if reading is None:
            self.unread += 1
            return
        counted = len(found) - len(reading.masked)
        self.photos += 1
        self.labels += len(reading.labels)
        self.found += counted
        self.matched += len(reading.matched)
        self.split += len(reading.split)
        self.swapped += len(reading.swapped)
        self.extra += len(reading.extra)
        self.exact_count += counted == len(reading.labels)
        self.entry_mm += reading.entry_mm.values()
        for i, j in reading.matched.items():
            label = reading.labels[i]
            if label.weights[REAR] > 0:
                self.rear_error.append(math.dist(label.rear, found[j].rear) / max(label.length, 1.0))
        for i, j in close_pairs(reading.labels):
            self.pairs += 1
            self.pairs_found += i in reading.matched and j in reading.matched
        if photo.empty:
            self.empty_photos += 1
            self.empty_finds += counted

    @property
    def precision(self) -> float:
        return self.matched / self.found if self.found else 1.0

    @property
    def recall(self) -> float:
        return self.matched / self.labels if self.labels else 1.0

    @property
    def f1(self) -> float:
        total = self.precision + self.recall
        return 2 * self.precision * self.recall / total if total else 0.0

    def key(self) -> tuple[float, float]:
        return self.f1, -_percentile(self.entry_mm, 50, math.inf)

    def as_dict(self) -> dict:
        return {"photos": self.photos, "photos_without_a_board": self.unread, "labels": self.labels,
                "found": self.found, "matched": self.matched, "precision": self.precision, "recall": self.recall,
                "f1": self.f1, "entry_mm_median": _percentile(self.entry_mm, 50), "entry_mm_p90": _percentile(self.entry_mm, 90),
                "rear_error_median": _percentile(self.rear_error, 50), "rear_error_p90": _percentile(self.rear_error, 90),
                "exact_count": self.exact_count, "close_pairs": self.pairs, "close_pairs_found": self.pairs_found,
                "split_in_two": self.split, "swapped": self.swapped, "extra": self.extra,
                "empty_photos": self.empty_photos, "empty_finds": self.empty_finds}

    def lines(self) -> list[str]:
        d = self.as_dict()

        def number(key: str, form: str) -> str:
            return "n/a" if d[key] is None else format(d[key], form)

        return [
            f"{self.photos} Photos, {self.labels} Darts: recall {self.recall:.1%}, precision {self.precision:.1%} "
            f"(Entry point within {MATCH_MM:g} mm); exact count {self.exact_count}/{self.photos}",
            f"Entry point {number('entry_mm_median', '.1f')} mm median, {number('entry_mm_p90', '.1f')} mm p90; Rear "
            f"point off by {number('rear_error_median', '.0%')} of the Dart's length median, "
            f"{number('rear_error_p90', '.0%')} p90",
            f"close pairs found as two {self.pairs_found}/{self.pairs}; split in two {self.split}, swapped "
            f"{self.swapped}, other unlabelled finds {self.extra}; {self.empty_finds} finds on {self.empty_photos} "
            f"empty Boards" + (f"; {self.unread} Photos with no Board not read" if self.unread else ""),
        ]


def _percentile(values: list[float], q: float, none=None):
    return float(np.percentile(values, q)) if values else none
