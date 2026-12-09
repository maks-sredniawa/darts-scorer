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
        days = tomllib.loads(path.read_text(encoding="utf-8")).get(KEY, [])
    except tomllib.TOMLDecodeError as error:
        raise DartsMlError(f"{path} is not TOML: {error}") from error
    if not isinstance(days, list) or not all(isinstance(d, str) and d and "/" not in d for d in days):
        raise DartsMlError(f"{path}: {KEY} must be a list of phone-captures day folder names, such as \"2026-11-23\"")
    return frozenset(days)


def capture_day(file: str) -> str | None:
    parts = PurePosixPath(file).parts
    return parts[1] if len(parts) > 2 and parts[0] == "phone-captures" else None


def manifest_files(data: DataDir) -> frozenset[str]:
    path = data.whole_dart_manifest()
    if not path.exists():
        return frozenset()
    return frozenset(record["file"] for record in json.loads(path.read_text(encoding="utf-8"))["photos"])
