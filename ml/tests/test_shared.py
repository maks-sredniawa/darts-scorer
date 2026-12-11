from __future__ import annotations

import datetime as dt
import hashlib
import io
import json
import tempfile
import unittest
import uuid
from pathlib import Path
from unittest import mock

import boto3
import numpy as np
from botocore.stub import Stubber
from PIL import Image

from darts_ml import DartsMlError
from darts_ml.paths import DataDir
from darts_ml.phash import References
from darts_ml import shared
from darts_ml.shared import (HELD_OUT, NEITHER, OWNER, PUBLIC, TRAIN, Listed, Local, MissingObject, R2Bucket, _held_out,
                             assign_sides, pull, r2_keys, sync, sync_before_training, untrainable)
from darts_ml.whole_dart_data import _refuse_test_visits, photos

NOW = dt.datetime(2026, 12, 11, 12, tzinfo=dt.UTC)
DAY = "2026-12-11"


def jpeg(seed: int, quality: int = 85, size=(256, 192)) -> bytes:
    pixels = np.random.default_rng(seed).integers(0, 256, (size[1] // 16, size[0] // 16, 3), dtype=np.uint8)
    out = io.BytesIO()
    Image.fromarray(pixels).resize(size, Image.Resampling.BICUBIC).save(out, "JPEG", quality=quality)
    return out.getvalue()


def labels(id_: str, day: str = DAY, board="none", batch=None, consent: int = 1) -> bytes:
    body = {"schema": 1, "id": id_, "deleteHash": "0" * 64, "consent": {"version": consent, "adult": True}, "day": day,
            "source": "camera", "board": board, "read": [], "darts": [], "total": {"score": 0, "byHand": True}}
    if batch:
        body["batch"] = batch
    return json.dumps(body).encode()


class FakeBucket:
    """An R2 bucket as key -> (bytes, last modified), logging every request the way pull-shared's costs are counted."""

    def __init__(self) -> None:
        self.objects: dict[str, tuple[bytes, dt.datetime]] = {}
        self.calls: list[tuple[str, str]] = []
        self.after_list: dict[str, callable] = {}
        self.unreachable = False
        self.broken: set[str] = set()

    def put(self, key: str, body: bytes = b"x", modified: dt.datetime = NOW) -> None:
        self.objects[key] = (body, modified)

    def send(self, id_: str, photo: bytes, **kwargs) -> None:
        self.put(f"labels/{id_}.json", labels(id_, **kwargs))
        self.put(f"photos/{id_}.jpg", photo)

    def tombstone(self, id_: str) -> None:
        self.put(f"deleted/{id_}", DAY.encode())

    def list(self, prefix: str) -> list[Listed]:
        if self.unreachable:
            raise DartsMlError("R2 listing: unreachable")
        self.calls.append(("list", prefix))
        listed = [Listed(k, m) for k, (_, m) in sorted(self.objects.items()) if k.startswith(prefix)]
        if prefix in self.after_list:
            self.after_list.pop(prefix)()
        return listed

    def get(self, key: str) -> bytes:
        self.calls.append(("get", key))
        if key in self.broken:
            raise DartsMlError(f"R2 reading {key}: connection reset")
        if key not in self.objects:
            raise MissingObject(f"R2 reading {key}: NoSuchKey")
        return self.objects[key][0]

    def delete(self, key: str) -> None:
        self.calls.append(("delete", key))
        self.objects.pop(key, None)

    def deletes(self) -> list[str]:
        return [key for call, key in self.calls if call == "delete"]


class SharedTest(unittest.TestCase):
    def setUp(self) -> None:
        self._directory = tempfile.TemporaryDirectory()
        self.root = Path(self._directory.name).resolve()
        self.data = DataDir(self.root, frozenset())
        self.bucket = FakeBucket()
        self.lines: list[str] = []

    def tearDown(self) -> None:
        self._directory.cleanup()

    def references(self) -> References:
        return References(self.root, (OWNER, PUBLIC), self.root / "build" / "phash.json", self.lines.append)

    def pull(self, staging: bool = False, now: dt.datetime = NOW):
        local = Local.load(self.data, staging)
        return local, pull(self.bucket, local, self.references(), now, self.lines.append)

    def sync(self, now: dt.datetime = NOW):
        local = Local.load(self.data, False)
        return local, sync(self.bucket, local, now, self.lines.append)[1]

    def place(self, folder: str, name: str, body: bytes) -> None:
        path = self.root / folder / name
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_bytes(body)


class PullTest(SharedTest):
    def test_imports_both_objects_byte_identical_and_unreviewed(self):
        id_, photo = str(uuid.uuid4()), jpeg(1)
        self.bucket.send(id_, photo)
        local, pulled = self.pull()
        self.assertEqual(pulled.imported, [id_])
        folder = self.root / "shared" / DAY
        self.assertEqual((folder / f"{id_}.jpg").read_bytes(), photo)
        self.assertEqual((folder / f"{id_}.json").read_bytes(), self.bucket.objects[f"labels/{id_}.json"][0])
        self.assertEqual(Local.load(self.data, False).photos[id_]["review"], "unreviewed")

    def test_staging_goes_to_its_own_folder(self):
        id_ = str(uuid.uuid4())
        self.bucket.send(id_, jpeg(2))
        self.pull(staging=True)
        self.assertTrue((self.root / "shared-staging" / DAY / f"{id_}.jpg").exists())
        self.assertFalse((self.root / "shared").exists())

    def test_imports_no_id_whose_photo_has_not_arrived(self):
        id_ = str(uuid.uuid4())
        self.bucket.put(f"labels/{id_}.json", labels(id_))
        _, pulled = self.pull()
        self.assertEqual(pulled.imported, [])
        self.assertIn(f"labels/{id_}.json", self.bucket.objects)
        self.bucket.put(f"photos/{id_}.jpg", jpeg(3))
        _, pulled = self.pull()
        self.assertEqual(pulled.imported, [id_])

    def test_a_second_pull_downloads_nothing_again(self):
        self.bucket.send(str(uuid.uuid4()), jpeg(4))
        self.pull()
        self.bucket.calls.clear()
        _, pulled = self.pull()
        self.assertEqual(pulled.imported, [])
        self.assertEqual([c for c, _ in self.bucket.calls], ["list", "list", "list"])

    def test_an_undecodable_photo_is_rejected_for_good_and_the_pulls_after_it_go_on(self):
        bad, good = sorted(str(uuid.uuid4()) for _ in range(2))
        self.bucket.send(bad, jpeg(30)[:400])
        self.bucket.send(good, jpeg(31))
        local, pulled = self.pull()
        self.assertEqual(pulled.imported, [good])
        self.assertIn("does not decode", local.rejected[bad])
        self.assertEqual(Local.load(self.data, False).rejected, local.rejected)
        self.assertFalse(any(path.name.startswith(bad) for path in self.root.glob("shared/*/*")))
        self.bucket.calls.clear()
        _, pulled = self.pull()
        self.assertEqual((pulled.imported, pulled.refused), ([], {}))
        self.assertNotIn(("get", f"photos/{bad}.jpg"), self.bucket.calls)
        self.assertIn("rejected", untrainable(self.data, [f"shared/{DAY}/{bad}.jpg"])[0])

    def test_an_object_deleted_mid_pull_is_rejected_and_the_pulls_after_it_go_on(self):
        gone, kept = sorted(str(uuid.uuid4()) for _ in range(2))
        self.bucket.send(gone, jpeg(32))
        self.bucket.send(kept, jpeg(33))
        self.bucket.after_list["deleted/"] = lambda: self.bucket.objects.pop(f"photos/{gone}.jpg")
        local, pulled = self.pull()
        self.assertEqual(pulled.imported, [kept])
        self.assertIn("NoSuchKey", local.rejected[gone])
        self.bucket.calls.clear()
        _, pulled = self.pull()
        self.assertEqual((pulled.imported, pulled.refused), ([], {}))
        self.assertFalse(any(call == "get" for call, _ in self.bucket.calls))

    def test_refuses_an_unknown_schema(self):
        id_ = str(uuid.uuid4())
        self.bucket.put(f"labels/{id_}.json", json.dumps({"schema": 2, "id": id_}).encode())
        self.bucket.put(f"photos/{id_}.jpg", jpeg(5))
        _, pulled = self.pull()
        self.assertEqual(list(pulled.refused), [id_])
        self.assertFalse((self.root / "shared" / DAY).exists())


class TombstoneTest(SharedTest):
    def test_a_tombstoned_id_leaves_shared_and_every_manifest_and_is_never_pulled_again(self):
        id_ = str(uuid.uuid4())
        self.bucket.send(id_, jpeg(6))
        self.pull()
        file = f"shared/{DAY}/{id_}.jpg"
        manifest = self.root / "labels" / "training-manifest.json"
        manifest.parent.mkdir(parents=True)
        manifest.write_text(json.dumps({"photos": [{"file": file}, {"file": "deepdarts/a.jpg"}]}))
        boards = self.root / "labels" / "boards-shipped.json"
        boards.write_text(json.dumps({"photos": {file: None, "deepdarts/a.jpg": None}}))
        self.bucket.tombstone(id_)
        local, pulled = self.pull()
        self.assertEqual(pulled.removed, [id_])
        self.assertFalse((self.root / file).exists())
        self.assertFalse((self.root / "shared" / DAY / f"{id_}.json").exists())
        self.assertEqual(json.loads(manifest.read_text())["photos"], [{"file": "deepdarts/a.jpg"}])
        self.assertEqual(json.loads(boards.read_text())["photos"], {"deepdarts/a.jpg": None})
        self.assertIn(id_, (self.root / "shared" / "deleted.txt").read_text().split())
        self.assertNotIn(id_, local.photos)
        self.bucket.objects.pop(f"deleted/{id_}")
        self.bucket.send(id_, jpeg(6))
        _, pulled = self.pull()
        self.assertEqual(pulled.imported, [])

    def test_a_pull_that_stops_part_way_leaves_nothing_a_tombstone_misses(self):
        first, second = sorted(str(uuid.uuid4()) for _ in range(2))
        self.bucket.send(first, jpeg(34))
        self.bucket.send(second, jpeg(35))
        self.bucket.broken.add(f"photos/{second}.jpg")
        with self.assertRaisesRegex(DartsMlError, "connection reset"):
            self.pull()
        self.bucket.broken.clear()
        self.bucket.tombstone(first)
        _, pulled = self.pull()
        self.assertIn(first, pulled.removed)
        self.assertFalse(list(self.root.glob(f"shared/*/{first}.*")))
        self.assertIn(first, (self.root / "shared" / "deleted.txt").read_text().split())

    def test_a_tombstone_removes_files_no_index_names(self):
        id_ = str(uuid.uuid4())
        self.place(f"shared/{DAY}", f"{id_}.jpg", jpeg(36))
        self.place(f"shared/{DAY}", f"{id_}.json.tmp", labels(id_))
        manifest = self.root / "labels" / "training-manifest.json"
        manifest.parent.mkdir(parents=True)
        manifest.write_text(json.dumps({"photos": [{"file": f"shared/{DAY}/{id_}.jpg"}]}))
        self.bucket.tombstone(id_)
        local, removed = self.sync()
        self.assertEqual(removed, [id_])
        self.assertEqual(list((self.root / "shared" / DAY).iterdir()), [])
        self.assertEqual(json.loads(manifest.read_text())["photos"], [])
        self.assertIn(id_, local.deleted)

    def test_the_sync_deletes_a_tombstoned_ids_objects_photo_first_with_a_pull_and_alone(self):
        for run in (self.pull, self.sync):
            with self.subTest(run=run.__name__):
                id_ = str(uuid.uuid4())
                self.bucket.send(id_, jpeg(7))
                self.bucket.tombstone(id_)
                self.bucket.calls.clear()
                run()
                self.assertEqual(self.bucket.deletes(), [f"photos/{id_}.jpg", f"labels/{id_}.json"])
                self.assertEqual(set(self.bucket.objects), {f"deleted/{id_}"})
                self.bucket.objects.clear()

    def test_a_tombstone_whose_objects_are_gone_costs_no_request(self):
        self.bucket.tombstone(str(uuid.uuid4()))
        self.sync()
        self.assertEqual(self.bucket.calls, [("list", "photos/"), ("list", "labels/"), ("list", "deleted/")])

    def test_a_photo_alone_is_deleted_tombstoned_or_not(self):
        alone, tombstoned = str(uuid.uuid4()), str(uuid.uuid4())
        self.bucket.put(f"photos/{alone}.jpg")
        self.bucket.put(f"photos/{tombstoned}.jpg")
        self.bucket.tombstone(tombstoned)
        self.sync()
        self.assertEqual(sorted(self.bucket.deletes()), sorted([f"photos/{alone}.jpg", f"photos/{tombstoned}.jpg"]))

    def test_labels_alone_are_deleted_when_tombstoned_or_over_31_days_and_kept_when_younger(self):
        tombstoned, old, young = (str(uuid.uuid4()) for _ in range(3))
        self.bucket.put(f"labels/{tombstoned}.json", modified=NOW)
        self.bucket.tombstone(tombstoned)
        self.bucket.put(f"labels/{old}.json", modified=NOW - dt.timedelta(days=31, minutes=1))
        self.bucket.put(f"labels/{young}.json", modified=NOW - dt.timedelta(days=30, hours=23))
        self.sync()
        self.assertEqual(sorted(self.bucket.deletes()), sorted([f"labels/{tombstoned}.json", f"labels/{old}.json"]))
        self.assertIn(f"labels/{young}.json", self.bucket.objects)

    def test_labels_written_between_the_listings_never_get_their_photo_deleted(self):
        id_ = str(uuid.uuid4())
        self.bucket.after_list["photos/"] = lambda: self.bucket.send(id_, jpeg(8))
        self.sync()
        self.assertEqual(self.bucket.calls[:3], [("list", "photos/"), ("list", "labels/"), ("list", "deleted/")])
        self.assertEqual(self.bucket.deletes(), [])
        self.assertIn(f"photos/{id_}.jpg", self.bucket.objects)


class FenceTest(SharedTest):
    def test_a_photo_within_8_bits_of_a_phone_capture_is_dropped_as_the_owners(self):
        self.place("phone-captures/2026-11-20", "a.jpg", jpeg(9, quality=95))
        id_ = str(uuid.uuid4())
        self.bucket.send(id_, jpeg(9, quality=70))
        local, pulled = self.pull()
        self.assertEqual(list(pulled.dropped), [id_])
        self.assertIn("phone-captures", pulled.dropped[id_])
        self.assertNotIn(id_, local.photos)
        self.assertFalse((self.root / "shared" / DAY).exists())
        self.bucket.calls.clear()
        self.pull()
        self.assertNotIn(("get", f"photos/{id_}.jpg"), self.bucket.calls)

    def test_a_public_sets_photo_is_dropped_flipped_too(self):
        flipped = Image.open(io.BytesIO(jpeg(10))).transpose(Image.Transpose.FLIP_LEFT_RIGHT)
        out = io.BytesIO()
        flipped.save(out, "PNG")
        self.place("public/some-set/photos", "f.png", out.getvalue())
        id_ = str(uuid.uuid4())
        self.bucket.send(id_, jpeg(10))
        _, pulled = self.pull()
        self.assertIn("public", pulled.dropped[id_])

    def test_an_unrelated_photo_is_imported(self):
        self.place("deepdarts/cropped_images/800", "d.jpg", jpeg(11))
        self.bucket.send(str(uuid.uuid4()), jpeg(12))
        _, pulled = self.pull()
        self.assertEqual(len(pulled.imported), 1)

    def test_a_photo_imported_before_its_original_arrived_is_refused_by_training_and_dropped_at_the_next_pull(self):
        id_ = held_out_id(False)
        self.bucket.send(id_, jpeg(37, quality=70))
        local, pulled = self.pull()
        self.assertEqual(pulled.imported, [id_])
        local.photos[id_]["review"] = "board"
        local.save()
        file = f"shared/{DAY}/{id_}.jpg"
        self.assertEqual(untrainable(self.data, [file]), [])
        self.place("phone-captures/2026-11-23", "a.jpg", jpeg(37, quality=95))
        refused = untrainable(self.data, [file])
        self.assertEqual(len(refused), 1)
        self.assertIn("phone-captures", refused[0])
        local, pulled = self.pull()
        self.assertIn("phone-captures", pulled.dropped[id_])
        self.assertNotIn(id_, local.photos)
        self.assertFalse((self.root / file).exists())
        self.assertTrue(untrainable(self.data, [file]))

    def test_the_reference_hashes_are_cached(self):
        self.place("deepdarts/cropped_images/800", "d.jpg", jpeg(13))
        self.references().hashes()
        self.lines.clear()
        self.assertEqual(len(self.references().hashes()), 1)
        self.assertFalse(any("hashing" in line for line in self.lines))


def held_out_id(want: bool) -> str:
    while True:
        id_ = str(uuid.uuid4())
        if _held_out(id_) == want:
            return id_


class SplitTest(SharedTest):
    def test_near_duplicates_a_batch_and_the_same_board_each_form_one_cluster_on_one_side(self):
        board = {f"c{i}": [100.0 + i * 10, 200.0] for i in range(8)}
        moved = {k: [x + 1.5, y - 1.0] for k, (x, y) in board.items()}
        batch = str(uuid.uuid4())
        pairs = {"phash": ({"photo": jpeg(14)}, {"photo": jpeg(14, quality=60)}),
                 "board": ({"photo": jpeg(15), "board": board}, {"photo": jpeg(16), "board": moved}),
                 "batch": ({"photo": jpeg(17), "batch": batch}, {"photo": jpeg(18), "batch": batch})}
        later = {}
        for link, (first, second) in pairs.items():
            self.bucket.send(held_out_id(True), first.pop("photo"), day="2026-12-10", **first)
            later[link] = held_out_id(False)
            self.bucket.send(later[link], second.pop("photo"), **second)
        alone = held_out_id(False)
        self.bucket.send(alone, jpeg(19))
        local, _ = self.pull()
        for link, id_ in later.items():
            with self.subTest(link=link):
                self.assertEqual(local.photos[id_]["side"], HELD_OUT)
        self.assertEqual(local.photos[alone]["side"], TRAIN)
        self.assertEqual(sum(e["side"] == HELD_OUT for e in local.photos.values()), 6)

    def test_a_cluster_keeps_its_side_when_it_grows_at_a_later_pull(self):
        first = held_out_id(True)
        self.bucket.send(first, jpeg(21))
        self.pull()
        later = held_out_id(False)
        self.bucket.send(later, jpeg(21, quality=60))
        local, _ = self.pull()
        self.assertEqual(local.photos[later]["side"], HELD_OUT)

    def test_a_photo_joining_both_sides_is_used_on_neither(self):
        local = Local(self.data, False)
        local.photos = {"a": {"day": DAY, "phash": "0" * 16, "batch": "x", "side": TRAIN},
                        "b": {"day": DAY, "phash": "f" * 16, "batch": "y", "side": HELD_OUT},
                        "c": {"day": DAY, "phash": "0" * 15 + "1", "batch": "y", "side": None}}
        assign_sides(local)
        self.assertEqual([local.photos[k]["side"] for k in "abc"], [TRAIN, HELD_OUT, NEITHER])


class TrainingTest(SharedTest):
    def setUp(self) -> None:
        super().setUp()
        self.id = held_out_id(False)
        self.bucket.send(self.id, jpeg(20))
        self.pull()
        self.file = f"shared/{DAY}/{self.id}.jpg"

    def review(self, value: str) -> None:
        local = Local.load(self.data, False)
        local.photos[self.id]["review"] = value
        local.save()

    def test_training_refuses_an_unreviewed_or_unrelated_sent_photo(self):
        for review in ("unreviewed", "unrelated"):
            with self.subTest(review=review):
                self.review(review)
                self.assertEqual(len(untrainable(self.data, [self.file])), 1)
                with self.assertRaisesRegex(DartsMlError, "Sent Photos training must refuse"):
                    _refuse_test_visits(self.data, [{"file": self.file}])

    def test_a_reviewed_one_on_the_training_side_may_train(self):
        self.review("board")
        self.assertEqual(untrainable(self.data, [self.file, "deepdarts/a.jpg"]), [])

    def test_training_refuses_staging_held_out_and_tombstoned_ones(self):
        self.review("board")
        local = Local.load(self.data, False)
        local.photos[self.id]["side"] = HELD_OUT
        local.save()
        self.assertIn("held-out", untrainable(self.data, [self.file])[0])
        self.assertIn("staging", untrainable(self.data, [f"shared-staging/{DAY}/{self.id}.jpg"])[0])
        self.bucket.tombstone(self.id)
        self.sync()
        self.assertTrue(untrainable(self.data, [self.file]))

    def test_training_refuses_a_consent_version_not_allowed_to_train(self):
        id_ = held_out_id(False)
        self.bucket.send(id_, jpeg(38), consent=2)
        local, _ = self.pull()
        local.photos[id_]["review"] = "board"
        local.save()
        refused = untrainable(self.data, [f"shared/{DAY}/{id_}.jpg"])
        self.assertEqual(len(refused), 1)
        self.assertIn("consent version 2", refused[0])

    def test_whole_dart_training_drops_a_sent_photo_tombstoned_since_the_manifest_was_built(self):
        self.review("board")
        manifest = self.root / "labels" / "training-manifest.json"
        manifest.parent.mkdir(parents=True)
        manifest.write_text(json.dumps({"photos": [{"file": self.file, "split": "train"}]}))
        (self.root / "labels" / "boards-shipped.json").write_text(json.dumps({"photos": {self.file: None}}))
        self.bucket.tombstone(self.id)
        with mock.patch.object(shared, "r2_bucket", lambda environment: self.bucket):
            self.assertEqual(photos(self.data), [])
        self.assertEqual(json.loads(manifest.read_text())["photos"], [])

    def test_the_tombstone_sync_runs_before_training_and_refuses_without_the_bucket(self):
        self.assertFalse(sync_before_training(self.data, ["deepdarts/a.jpg"], lambda env: self.bucket))
        self.assertTrue(sync_before_training(self.data, [self.file], lambda env: self.bucket, self.lines.append))
        self.bucket.unreachable = True
        with self.assertRaisesRegex(DartsMlError, "tombstone sync runs first"):
            sync_before_training(self.data, [self.file], lambda env: self.bucket, self.lines.append)


class R2Test(unittest.TestCase):
    def test_keys_are_derived_from_an_account_token(self):
        token = "not-a-real-token"
        account, key, secret = r2_keys({"CLOUDFLARE_ACCOUNT_ID": "acc", "CLOUDFLARE_API_TOKEN": token},
                                       lambda account, t: f"id-of-{account}")
        self.assertEqual((account, key, secret), ("acc", "id-of-acc", hashlib.sha256(token.encode()).hexdigest()))

    def test_explicit_keys_win_and_an_account_is_required(self):
        environ = {"CLOUDFLARE_ACCOUNT_ID": "acc", "R2_ACCESS_KEY_ID": "k", "R2_SECRET_ACCESS_KEY": "s",
                   "CLOUDFLARE_API_TOKEN": "t"}
        self.assertEqual(r2_keys(environ, lambda *_: self.fail("verified")), ("acc", "k", "s"))
        with self.assertRaisesRegex(DartsMlError, "CLOUDFLARE_ACCOUNT_ID"):
            r2_keys({"CLOUDFLARE_API_TOKEN": "t"})

    def test_the_s3_calls_list_every_page_read_and_delete(self):
        client = boto3.client("s3", endpoint_url="https://acc.eu.r2.cloudflarestorage.com", region_name="auto",
                              aws_access_key_id="k", aws_secret_access_key="s")
        bucket = R2Bucket(client, "darts-scorer-sent-staging")
        with Stubber(client) as stub:
            stub.add_response("list_objects_v2", {"Contents": [{"Key": "photos/a.jpg", "LastModified": NOW}],
                                                  "IsTruncated": True, "NextContinuationToken": "n"},
                              {"Bucket": "darts-scorer-sent-staging", "Prefix": "photos/"})
            stub.add_response("list_objects_v2", {"Contents": [{"Key": "photos/b.jpg", "LastModified": NOW}],
                                                  "IsTruncated": False},
                              {"Bucket": "darts-scorer-sent-staging", "Prefix": "photos/", "ContinuationToken": "n"})
            stub.add_response("delete_object", {}, {"Bucket": "darts-scorer-sent-staging", "Key": "photos/a.jpg"})
            stub.add_client_error("get_object", "NoSuchKey", "gone")
            self.assertEqual([item.key for item in bucket.list("photos/")], ["photos/a.jpg", "photos/b.jpg"])
            bucket.delete("photos/a.jpg")
            with self.assertRaisesRegex(DartsMlError, "NoSuchKey"):
                bucket.get("photos/b.jpg")


if __name__ == "__main__":
    unittest.main()
