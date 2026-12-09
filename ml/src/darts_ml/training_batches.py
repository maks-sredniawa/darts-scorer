"""The fence between training data and the owner's read-once test set: the phone-captures days listed in
labels/training-batches.toml train, every other day's marked Visits are only ever read by evaluate-marked."""

from __future__ import annotations

import json
import tomllib
from pathlib import PurePosixPath

from . import DartsMlError
from .paths import DataDir

KEY = "phone_captures"
TRAINING = "training data: "


def training_days(data: DataDir) -> frozenset[str]:
    path = data.training_batches()
    if not path.exists():
        return frozenset()
    try:
        listing = tomllib.loads(path.read_text(encoding="utf-8"))
    except tomllib.TOMLDecodeError as error:
        raise DartsMlError(f"{path} is not TOML: {error}") from error
    if KEY not in listing:
        raise DartsMlError(f"{path} has no {KEY} key; write {KEY} = [] to list no training days")
    days = listing[KEY]
    if not isinstance(days, list) or not all(_is_day_name(d) for d in days):
        raise DartsMlError(f"{path}: {KEY} must be a list of phone-captures day folder names, such as \"2026-11-23\"")
    missing = [d for d in days if not (data.phone_captures() / d).is_dir()]
    if missing:
        raise DartsMlError(f"{path} lists days with no folder under {data.phone_captures()}: {', '.join(missing)}")
    return frozenset(days)


def _is_day_name(day) -> bool:
    return isinstance(day, str) and day not in ("", ".", "..") and not any(c in day for c in "/\\")


def capture_day(file: str) -> str | None:
    parts = PurePosixPath(file).parts
    return parts[1] if len(parts) > 2 and parts[0] == "phone-captures" else None


def manifest_files(data: DataDir) -> frozenset[str]:
    path = data.whole_dart_manifest()
    if not path.exists():
        return frozenset()
    manifest = json.loads(path.read_text(encoding="utf-8"))
    if not isinstance(manifest, dict) or "photos" not in manifest:
        raise DartsMlError(f"{path} has no photos list, so the Photos it trains on cannot be fenced off")
    return frozenset(record["file"] for record in manifest["photos"])
