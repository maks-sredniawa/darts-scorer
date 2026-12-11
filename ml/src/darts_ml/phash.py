"""The 64-bit DCT pHash ADR-0008 compares public sets with (docs/datasets-survey.md), and a cache of it over the
Photos in DARTS_DATA that a Sent Photo must not repeat (phase-S.md §9)."""

from __future__ import annotations

import io
import json
import os
import sys
from collections.abc import Callable, Iterable
from concurrent.futures import ProcessPoolExecutor
from dataclasses import dataclass
from pathlib import Path

import numpy as np
from PIL import Image, UnidentifiedImageError

NEAR_BITS = 8
_SIDE = 32
_LOW = 8
_EXTENSIONS = {".jpg", ".jpeg", ".png"}
_DCT = np.cos(np.pi * np.outer(np.arange(_SIDE), 2 * np.arange(_SIDE) + 1) / (2 * _SIDE))
_DIHEDRAL = (None, Image.Transpose.FLIP_LEFT_RIGHT, Image.Transpose.ROTATE_90, Image.Transpose.ROTATE_180,
             Image.Transpose.ROTATE_270, Image.Transpose.TRANSPOSE, Image.Transpose.TRANSVERSE,
             Image.Transpose.FLIP_TOP_BOTTOM)


def phash(image: Image.Image) -> int:
    pixels = np.asarray(image.convert("L").resize((_SIDE, _SIDE), Image.Resampling.LANCZOS), dtype=np.float64)
    low = (_DCT @ pixels @ _DCT.T)[:_LOW, :_LOW]
    bits = (low > np.median(low)).flatten()
    return int("".join("1" if b else "0" for b in bits), 2)


def distance(a: int, b: int) -> int:
    return (a ^ b).bit_count()


def _small(image: Image.Image) -> Image.Image:
    image.draft("L", (_SIDE * 8, _SIDE * 8))
    return image.convert("L")


def hash_file(path: Path) -> int:
    with Image.open(path) as image:
        return phash(_small(image))


def variants(data: bytes) -> list[int]:
    """The whole frame and its centre square, each in the 8 flips and rotations Roboflow's augmentations add."""
    with Image.open(io.BytesIO(data)) as image:
        whole = _small(image)
    side = min(whole.size)
    left, top = (whole.width - side) // 2, (whole.height - side) // 2
    square = whole.crop((left, top, left + side, top + side))
    return [phash(frame if turn is None else frame.transpose(turn)) for frame in (whole, square) for turn in _DIHEDRAL]


@dataclass(frozen=True)
class Match:
    kind: str
    file: str
    bits: int


@dataclass(frozen=True)
class Reference:
    kind: str
    folders: tuple[str, ...]


def _hash_or_none(path: Path) -> int | None:
    try:
        return hash_file(path)
    except (OSError, UnidentifiedImageError, ValueError):
        return None


class References:
    """Each kind's Photos hashed once, cached by file size and time in `cache`, so a pull rehashes only what changed."""

    def __init__(self, root: Path, kinds: Iterable[Reference], cache: Path,
                 log: Callable[[str], None] = lambda line: print(line, file=sys.stderr, flush=True)) -> None:
        self.root = root
        self.kinds = tuple(kinds)
        self.cache = cache
        self.log = log
        self._hashes: list[tuple[str, str, int]] | None = None

    def _files(self, reference: Reference) -> list[Path]:
        files = []
        for folder in reference.folders:
            base = self.root / folder
            if not base.is_dir():
                continue
            for top, dirs, names in os.walk(base, followlinks=True):
                dirs[:] = sorted(d for d in dirs if not d.startswith("."))
                files += [Path(top) / n for n in sorted(names) if Path(n).suffix.lower() in _EXTENSIONS]
        return files

    def hashes(self) -> list[tuple[str, str, int]]:
        if self._hashes is not None:
            return self._hashes
        cached = json.loads(self.cache.read_text(encoding="utf-8")) if self.cache.exists() else {}
        known, todo = {}, []
        for reference in self.kinds:
            for path in self._files(reference):
                rel = path.relative_to(self.root).as_posix()
                stat = path.stat()
                stamp = [stat.st_size, stat.st_mtime_ns]
                entry = cached.get(rel)
                if entry is not None and entry[:2] == stamp:
                    known[rel] = (reference.kind, entry)
                else:
                    todo.append((reference.kind, rel, path, stamp))
        if todo:
            self.log(f"hashing {len(todo)} Photos not hashed before (cached in {self.cache})")
            with ProcessPoolExecutor() as pool:
                for done, ((kind, rel, _, stamp), value) in enumerate(
                        zip(todo, pool.map(_hash_or_none, [t[2] for t in todo], chunksize=64)), 1):
                    known[rel] = (kind, [*stamp, None if value is None else f"{value:016x}"])
                    if done % 2000 == 0 or done == len(todo):
                        self.log(f"[{done}/{len(todo)}] hashed")
            self.cache.parent.mkdir(parents=True, exist_ok=True)
            temporary = self.cache.with_suffix(".tmp")
            temporary.write_text(json.dumps({rel: entry for rel, (_, entry) in sorted(known.items())}), encoding="utf-8")
            temporary.replace(self.cache)
        unreadable = sorted(rel for rel, (_, entry) in known.items() if entry[2] is None)
        if unreadable:
            self.log(f"{len(unreadable)} files could not be read as images and are not compared, first {unreadable[0]}")
        self._hashes = [(kind, rel, int(entry[2], 16)) for rel, (kind, entry) in sorted(known.items())
                        if entry[2] is not None]
        return self._hashes

    def nearest(self, candidates: list[int]) -> Match | None:
        hashes = self.hashes()
        if not hashes:
            return None
        values = np.array([value for _, _, value in hashes], dtype=np.uint64)
        bits = np.min(np.bitwise_count(values[:, None] ^ np.array(candidates, dtype=np.uint64)[None, :]), axis=1)
        at = int(np.argmin(bits))
        kind, rel, _ = hashes[at]
        return Match(kind, rel, int(bits[at]))
