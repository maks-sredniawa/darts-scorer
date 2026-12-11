"""Sent Photos from the share endpoint's R2 bucket into DARTS_DATA, inside the fence (ADR-0011 decision 9,
docs/phase-S.md §9): tombstones first, the bucket cleaned from three listings, nothing imported unreviewed into
training."""

from __future__ import annotations

import datetime as dt
import hashlib
import json
import os
import re
import statistics
import sys
import urllib.error
import urllib.request
from collections.abc import Callable, Mapping
from dataclasses import dataclass, field
from pathlib import Path, PurePosixPath
from typing import Protocol

from PIL import Image

from . import DartsMlError
from .paths import DataDir
from .phash import NEAR_BITS, References, Reference, distance, variants

SCHEMA = 1
TRAINABLE_CONSENT = frozenset({1})
TRAINABLE_REVIEW = frozenset({"board", "no-board"})
UNREVIEWED = "unreviewed"
TRAIN, HELD_OUT, NEITHER = "train", "held-out", "neither"
HELD_OUT_ONE_IN = 5
LABELS_ALONE_DAYS = 31
BOARD_PX = 4.0
BOARD_POINTS = 4
SHARED_FOLDERS = ("shared", "shared-staging")

_UUID = re.compile(r"[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}")
_DAY = re.compile(r"\d{4}-\d{2}-\d{2}")

OWNER = Reference("phone-captures", ("phone-captures", "phone-captures-excluded"))
PUBLIC = Reference("public", ("deepdarts/cropped_images", "dartscribe", "public"))


@dataclass(frozen=True)
class Environment:
    bucket: str
    staging: bool


PRODUCTION = Environment("darts-scorer-sent", False)
STAGING = Environment("darts-scorer-sent-staging", True)


@dataclass(frozen=True)
class Listed:
    key: str
    modified: dt.datetime


class MissingObject(DartsMlError):
    pass


class Bucket(Protocol):
    def list(self, prefix: str) -> list[Listed]: ...

    def get(self, key: str) -> bytes:
        """Raises MissingObject for a key deleted since it was listed."""

    def delete(self, key: str) -> None: ...


class R2Bucket:
    def __init__(self, client, name: str) -> None:
        self.client = client
        self.name = name

    def _call(self, what: str, call):
        from botocore.exceptions import BotoCoreError, ClientError

        try:
            return call()
        except ClientError as error:
            code = error.response.get("Error", {}).get("Code")
            kind = MissingObject if code in ("NoSuchKey", "404") else DartsMlError
            raise kind(f"R2 {what} in {self.name}: {code} "
                       f"{error.response.get('Error', {}).get('Message', '')}".rstrip()) from error
        except BotoCoreError as error:
            raise DartsMlError(f"R2 {what} in {self.name}: {error}") from error

    def list(self, prefix: str) -> list[Listed]:
        def listing():
            pages = self.client.get_paginator("list_objects_v2").paginate(Bucket=self.name, Prefix=prefix)
            return [Listed(o["Key"], o["LastModified"]) for page in pages for o in page.get("Contents", [])]

        return self._call(f"listing {prefix}", listing)

    def get(self, key: str) -> bytes:
        return self._call(f"reading {key}", lambda: self.client.get_object(Bucket=self.name, Key=key)["Body"].read())

    def delete(self, key: str) -> None:
        self._call(f"deleting {key}", lambda: self.client.delete_object(Bucket=self.name, Key=key))


def _token_id(account: str, token: str) -> str:
    request = urllib.request.Request(f"https://api.cloudflare.com/client/v4/accounts/{account}/tokens/verify",
                                     headers={"Authorization": f"Bearer {token}"})
    try:
        with urllib.request.urlopen(request, timeout=30) as answer:
            return json.load(answer)["result"]["id"]
    except (urllib.error.URLError, KeyError, TypeError, ValueError) as error:
        raise DartsMlError(f"Cloudflare did not verify CLOUDFLARE_API_TOKEN for account {account}: {error}") from error


def r2_keys(environ: Mapping[str, str] = os.environ, token_id: Callable[[str, str], str] = _token_id) -> tuple[str, str, str]:
    """The account and the S3 key pair: R2_ACCESS_KEY_ID and R2_SECRET_ACCESS_KEY, or derived from an account API
    token as R2 documents, the token's id and the SHA-256 of its value."""
    account = environ.get("CLOUDFLARE_ACCOUNT_ID")
    if not account:
        raise DartsMlError("CLOUDFLARE_ACCOUNT_ID is not set; ml/README.md, *Sent Photos*, says what to export")
    key, secret = environ.get("R2_ACCESS_KEY_ID"), environ.get("R2_SECRET_ACCESS_KEY")
    if key and secret:
        return account, key, secret
    token = environ.get("CLOUDFLARE_API_TOKEN")
    if not token:
        raise DartsMlError("set R2_ACCESS_KEY_ID and R2_SECRET_ACCESS_KEY, or CLOUDFLARE_API_TOKEN to derive them")
    return account, token_id(account, token), hashlib.sha256(token.encode()).hexdigest()


def r2_bucket(environment: Environment, environ: Mapping[str, str] = os.environ) -> R2Bucket:
    import boto3
    from botocore.config import Config

    account, key, secret = r2_keys(environ)
    client = boto3.client("s3", endpoint_url=f"https://{account}.eu.r2.cloudflarestorage.com", region_name="auto",
                          aws_access_key_id=key, aws_secret_access_key=secret,
                          config=Config(request_checksum_calculation="when_required",
                                        response_checksum_validation="when_required",
                                        retries={"max_attempts": 5, "mode": "standard"}))
    return R2Bucket(client, environment.bucket)


def photo_key(id_: str) -> str:
    return f"photos/{id_}.jpg"


def labels_key(id_: str) -> str:
    return f"labels/{id_}.json"


@dataclass(frozen=True)
class Listing:
    photos: dict[str, dt.datetime]
    labels: dict[str, dt.datetime]
    deleted: frozenset[str]


def _ids(listed: list[Listed], prefix: str, suffix: str) -> dict[str, dt.datetime]:
    ids = {}
    for item in listed:
        id_ = item.key.removeprefix(prefix).removesuffix(suffix) if item.key.endswith(suffix) else ""
        if _UUID.fullmatch(id_):
            ids[id_] = item.modified
    return ids


def list_bucket(bucket: Bucket) -> Listing:
    # photos/ before labels/: an upload writes its labels first, so a Photo this listing sees had its labels already.
    photos = _ids(bucket.list("photos/"), "photos/", ".jpg")
    labels = _ids(bucket.list("labels/"), "labels/", ".json")
    deleted = frozenset(_ids(bucket.list("deleted/"), "deleted/", ""))
    return Listing(photos, labels, deleted)


def clean_bucket(bucket: Bucket, listing: Listing, now: dt.datetime, log: Callable[[str], None]) -> Listing:
    photos, labels = dict(listing.photos), dict(listing.labels)
    for id_ in sorted(listing.photos):
        if id_ in listing.deleted or id_ not in listing.labels:
            bucket.delete(photo_key(id_))
            del photos[id_]
            log(f"bucket: deleted the Photo of {id_}, {'tombstoned' if id_ in listing.deleted else 'with no labels'}")
    for id_, modified in sorted(listing.labels.items()):
        alone = id_ not in listing.photos and now - modified > dt.timedelta(days=LABELS_ALONE_DAYS)
        if id_ in listing.deleted or alone:
            bucket.delete(labels_key(id_))
            del labels[id_]
            log(f"bucket: deleted the labels of {id_}, "
                f"{'tombstoned' if id_ in listing.deleted else f'with no Photo for over {LABELS_ALONE_DAYS} days'}")
    return Listing(photos, labels, listing.deleted)


@dataclass
class Local:
    """`$DARTS_DATA/shared/` (or `shared-staging/`): `{day}/{id}.jpg` and `.json`, `index.json` with each id's
    review, side and hashes, each dropped id's reason and each rejected id's, and `deleted.txt`, every id a tombstone
    removed."""

    data: DataDir
    staging: bool
    photos: dict[str, dict] = field(default_factory=dict)
    dropped: dict[str, str] = field(default_factory=dict)
    rejected: dict[str, str] = field(default_factory=dict)
    deleted: set[str] = field(default_factory=set)

    @property
    def folder(self) -> Path:
        return self.data.shared(self.staging)

    @classmethod
    def load(cls, data: DataDir, staging: bool) -> Local:
        local = cls(data, staging)
        index = local.folder / "index.json"
        if index.exists():
            loaded = json.loads(index.read_text(encoding="utf-8"))
            local.photos, local.dropped = loaded["photos"], loaded["dropped"]
            local.rejected = loaded.get("rejected", {})
        listed = local.folder / "deleted.txt"
        if listed.exists():
            local.deleted = {line.strip() for line in listed.read_text(encoding="utf-8").splitlines() if line.strip()}
        return local

    def save(self) -> None:
        self.folder.mkdir(parents=True, exist_ok=True)
        _write(self.folder / "index.json", json.dumps({"photos": dict(sorted(self.photos.items())),
                                                      "dropped": dict(sorted(self.dropped.items())),
                                                      "rejected": dict(sorted(self.rejected.items()))}, indent=1))
        _write(self.folder / "deleted.txt", "".join(f"{id_}\n" for id_ in sorted(self.deleted)))

    def files(self, id_: str) -> tuple[Path, Path]:
        day = self.photos[id_]["day"]
        return self.folder / day / f"{id_}.jpg", self.folder / day / f"{id_}.json"

    def relative(self, id_: str) -> str:
        return self.files(id_)[0].relative_to(self.data.root).as_posix()

    def board(self, id_: str):
        labels = self.files(id_)[1]
        return json.loads(labels.read_text(encoding="utf-8")).get("board") if labels.exists() else None

    def on_disk(self) -> dict[str, list[Path]]:
        """Every file under a day folder by the id its name starts with, indexed or left by a pull that stopped."""
        found: dict[str, list[Path]] = {}
        for path in sorted(self.folder.glob("*/*")):
            id_ = path.name.split(".")[0]
            if _DAY.fullmatch(path.parent.name) and _UUID.fullmatch(id_):
                found.setdefault(id_, []).append(path)
        return found

    def remove(self, ids, on_disk: dict[str, list[Path]]) -> None:
        """Each id's files, indexed or not, and its records in every manifest; the index entry is the caller's."""
        files = set()
        for id_ in ids:
            paths = list(on_disk.get(id_, []))
            if id_ in self.photos:
                paths += self.files(id_)
            files |= {p.relative_to(self.data.root).as_posix() for p in paths if p.suffix == ".jpg"}
            for path in paths:
                path.unlink(missing_ok=True)
        _scrub_manifests(self.data, files)


def _write(path: Path, text: str) -> None:
    _write_bytes(path, text.encode("utf-8"))


def _write_bytes(path: Path, body: bytes) -> None:
    temporary = path.with_name(path.name + ".tmp")
    temporary.write_bytes(body)
    temporary.replace(path)


def apply_tombstones(local: Local, tombstones: frozenset[str], log: Callable[[str], None]) -> list[str]:
    on_disk = local.on_disk()
    removed = sorted(tombstones & (set(local.photos) | set(local.dropped) | set(local.rejected) | set(on_disk)))
    local.remove(removed, on_disk)
    for id_ in removed:
        if id_ in local.photos:
            del local.photos[id_]
            log(f"tombstone: removed {id_} from {local.folder.name}/ and every manifest")
        elif id_ in local.dropped or id_ in local.rejected:
            local.dropped.pop(id_, None)
            local.rejected.pop(id_, None)
            log(f"tombstone: {id_}, never imported, is no longer listed as dropped or rejected")
        else:
            log(f"tombstone: removed {id_}'s files, left unindexed by a pull that stopped part way")
        local.deleted.add(id_)
    return removed


def _scrub_manifests(data: DataDir, files: set[str]) -> None:
    if not files:
        return
    manifest = data.whole_dart_manifest()
    if manifest.exists():
        loaded = json.loads(manifest.read_text(encoding="utf-8"))
        kept = [r for r in loaded.get("photos", []) if r.get("file") not in files]
        if len(kept) != len(loaded.get("photos", [])):
            loaded["photos"] = kept
            _write(manifest, json.dumps(loaded, indent=1))
    boards = data.whole_dart_boards()
    if boards.exists():
        loaded = json.loads(boards.read_text(encoding="utf-8"))
        named = files & set(loaded.get("photos", {}))
        if named:
            for file in named:
                del loaded["photos"][file]
            _write(boards, json.dumps(loaded))


def _labels(raw: bytes, id_: str) -> dict | str:
    try:
        labels = json.loads(raw)
    except ValueError:
        return "labels are not JSON"
    if not isinstance(labels, dict) or labels.get("schema") != SCHEMA:
        return f"labels are not schema {SCHEMA}"
    if labels.get("id") != id_:
        return "labels name another id"
    if not isinstance(labels.get("day"), str) or not _DAY.fullmatch(labels["day"]):
        return "labels have no day"
    consent = labels.get("consent")
    if not isinstance(consent, dict) or not isinstance(consent.get("version"), int):
        return "labels have no consent version"
    return labels


@dataclass(frozen=True)
class Pulled:
    imported: list[str]
    dropped: dict[str, str]
    removed: list[str]
    refused: dict[str, str]


def sync(bucket: Bucket, local: Local, now: dt.datetime, log: Callable[[str], None]) -> tuple[Listing, list[str]]:
    listing = list_bucket(bucket)
    removed = apply_tombstones(local, listing.deleted, log)
    local.save()
    return clean_bucket(bucket, listing, now, log), removed


def _fenced(references: References, hashes: list[int]) -> str | None:
    match = references.nearest(hashes)
    if match is None or match.bits > NEAR_BITS:
        return None
    return f"{match.bits} bits of pHash from {match.kind} {match.file}"


def _variants(local: Local, id_: str) -> list[int]:
    stored = local.photos[id_].get("variants")
    if stored:
        return [int(h, 16) for h in stored]
    photo = local.files(id_)[0]
    return variants(photo.read_bytes()) if photo.exists() else [int(local.photos[id_]["phash"], 16)]


def refence(local: Local, references: References, log: Callable[[str], None]) -> dict[str, str]:
    """Drops each imported Photo that now matches a reference, such as an owner's Photo pull-marked brought in later."""
    fenced = {}
    for id_ in sorted(local.photos):
        reason = _fenced(references, _variants(local, id_))
        if reason is not None:
            fenced[id_] = reason
    local.remove(fenced, local.on_disk())
    for id_, reason in fenced.items():
        del local.photos[id_]
        local.dropped[id_] = reason
        log(f"fence: dropped {id_}, imported before, now {reason}")
    return fenced


@dataclass(frozen=True)
class Refusal:
    reason: str
    for_good: bool


def _fetch(bucket: Bucket, id_: str) -> tuple[bytes, dict, bytes, list[int]] | Refusal:
    try:
        raw = bucket.get(labels_key(id_))
        labels = _labels(raw, id_)
        if isinstance(labels, str):
            return Refusal(labels, for_good=False)
        photo = bucket.get(photo_key(id_))
    except MissingObject as error:
        return Refusal(f"deleted from the bucket during the pull: {error}", for_good=True)
    try:
        return raw, labels, photo, variants(photo)
    except (OSError, ValueError, Image.DecompressionBombError) as error:
        return Refusal(f"the Photo does not decode: {error}", for_good=True)


def pull(bucket: Bucket, local: Local, references: References, now: dt.datetime,
         log: Callable[[str], None]) -> Pulled:
    listing, removed = sync(bucket, local, now, log)
    dropped = refence(local, references, log)
    local.save()
    known = set(local.photos) | set(local.dropped) | set(local.rejected) | local.deleted
    ready = sorted(set(listing.photos) & set(listing.labels) - known)
    imported, refused = [], {}
    for index, id_ in enumerate(ready, 1):
        log(f"[{index}/{len(ready)}] {id_} ...")
        fetched = _fetch(bucket, id_)
        if isinstance(fetched, Refusal):
            refused[id_] = fetched.reason
            if fetched.for_good:
                local.rejected[id_] = fetched.reason
                local.save()
            log(f"  not imported: {fetched.reason}")
            continue
        raw, labels, photo, hashes = fetched
        reason = _fenced(references, hashes)
        if reason is not None:
            local.dropped[id_] = dropped[id_] = reason
            local.save()
            log(f"  dropped: {reason}")
            continue
        day_folder = local.folder / labels["day"]
        day_folder.mkdir(parents=True, exist_ok=True)
        _write_bytes(day_folder / f"{id_}.json", raw)
        _write_bytes(day_folder / f"{id_}.jpg", photo)
        local.photos[id_] = {"day": labels["day"], "phash": f"{hashes[0]:016x}",
                             "variants": [f"{h:016x}" for h in hashes], "batch": labels.get("batch"),
                             "consent": labels["consent"]["version"], "review": UNREVIEWED, "side": None}
        local.save()
        imported.append(id_)
    assign_sides(local)
    local.save()
    return Pulled(imported, dropped, removed, refused)


def _held_out(id_: str) -> bool:
    return int(hashlib.sha256(id_.encode()).hexdigest(), 16) % HELD_OUT_ONE_IN == 0


def _same_board(a, b) -> bool:
    if not isinstance(a, dict) or not isinstance(b, dict):
        return False
    names = a.keys() & b.keys()
    if len(names) < BOARD_POINTS:
        return False
    return statistics.median(((a[n][0] - b[n][0]) ** 2 + (a[n][1] - b[n][1]) ** 2) ** 0.5 for n in names) <= BOARD_PX


def clusters(local: Local) -> list[list[str]]:
    ids = sorted(local.photos)
    parent = {id_: id_ for id_ in ids}

    def root(id_):
        while parent[id_] != id_:
            parent[id_] = parent[parent[id_]]
            id_ = parent[id_]
        return id_

    boards = {id_: local.board(id_) for id_ in ids}
    for i, a in enumerate(ids):
        for b in ids[:i]:
            pa, pb = local.photos[a], local.photos[b]
            if ((pa["batch"] is not None and pa["batch"] == pb["batch"])
                    or distance(int(pa["phash"], 16), int(pb["phash"], 16)) <= NEAR_BITS
                    or _same_board(boards[a], boards[b])):
                parent[root(a)] = root(b)
    groups: dict[str, list[str]] = {}
    for id_ in ids:
        groups.setdefault(root(id_), []).append(id_)
    return list(groups.values())


def assign_sides(local: Local) -> None:
    """Whole clusters are split one in five held out by a hash of the earliest id; a side, once drawn, is kept, and a
    Photo joining clusters already on both sides is used on neither."""
    for members in clusters(local):
        drawn = {local.photos[m]["side"] for m in members} & {TRAIN, HELD_OUT}
        if len(drawn) == 2:
            side = NEITHER
        elif drawn:
            side = drawn.pop()
        else:
            earliest = min(members, key=lambda m: (local.photos[m]["day"], m))
            side = HELD_OUT if _held_out(earliest) else TRAIN
        for m in members:
            if local.photos[m]["side"] is None:
                local.photos[m]["side"] = side


def references(data: DataDir) -> References:
    return References(data.root, (OWNER, PUBLIC), data.build() / "phash" / "references.json")


def is_shared(file: str) -> bool:
    parts = PurePosixPath(file).parts
    return len(parts) > 1 and parts[0] in SHARED_FOLDERS


def untrainable(data: DataDir, files) -> list[str]:
    """Each Sent Photo in `files` that training must refuse, with why: staging's, an unknown, tombstoned, rejected,
    unreviewed or `unrelated` one, one held out, one sent under a consent version not allowed to train, or one that
    now matches an owner's or a public set's Photo."""
    shared = [f for f in files if is_shared(f)]
    if not shared:
        return []
    local = Local.load(data, staging=False)
    fence = references(data)
    by_file = {local.relative(id_): id_ for id_ in local.photos}
    refused = []
    for file in shared:
        id_ = by_file.get(file)
        entry = local.photos.get(id_) if id_ else None
        stem = PurePosixPath(file).stem
        if PurePosixPath(file).parts[0] == "shared-staging":
            refused.append(f"{file}: a staging Sent Photo")
        elif stem in local.deleted:
            refused.append(f"{file}: tombstoned")
        elif stem in local.rejected:
            refused.append(f"{file}: rejected at pull, {local.rejected[stem]}")
        elif entry is None:
            refused.append(f"{file}: not in {local.folder / 'index.json'}")
        elif entry["review"] not in TRAINABLE_REVIEW:
            refused.append(f"{file}: review {entry['review']}")
        elif entry["side"] != TRAIN:
            refused.append(f"{file}: Sent held-out side {entry['side']}")
        elif entry["consent"] not in TRAINABLE_CONSENT:
            refused.append(f"{file}: consent version {entry['consent']} is not allowed to train")
        elif (reason := _fenced(fence, _variants(local, id_))) is not None:
            refused.append(f"{file}: {reason}")
    return refused


def sync_before_training(data: DataDir, files, bucket_for: Callable[[Environment], Bucket] | None = None,
                         log: Callable[[str], None] = lambda line: print(line, file=sys.stderr, flush=True)) -> bool:
    if not any(is_shared(f) for f in files):
        return False
    local = Local.load(data, staging=False)
    try:
        sync((bucket_for or r2_bucket)(PRODUCTION), local, dt.datetime.now(dt.UTC), log)
    except DartsMlError as error:
        raise DartsMlError(f"the manifest names Sent Photos, so the tombstone sync runs first, and it could not: "
                           f"{error}") from error
    return True
