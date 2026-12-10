import json
import math
import tempfile
import unittest
from pathlib import Path
from types import SimpleNamespace

import numpy as np
from PIL import Image

from darts_ml import DartsMlError
from darts_ml.board import CALIBRATION_POINTS, SEGMENTS, score
from darts_ml.evaluate import PredictedEntry
from darts_ml.homography import project
from darts_ml.images import as_srgb, display_p3, to_display_p3
from darts_ml.locate import Located
from darts_ml.model import ENTRY_POINT, Heads
from darts_ml.route import FACE_ON_CUTOFF
from darts_ml.phone import (DEVICE_DIR, DISPLAY_P3_SOURCE, EXPECTED, FIXTURES, PHOTOS_LONG_EDGE, REPORT,
                            WHOLE_DART_CASES, as_stored, as_stored_samples, device_name, display_p3_copies,
                            expected_record, from_sparse, heads_case, heads_from_record, located_record,
                            manifest_name, picked, rng_choices, run_parity, same_model, scoring_table, warp_cases,
                            write_display_p3_source, write_fixtures)
from darts_ml.training_data import Sample, targets
from synthetic import board_image, camera

SIZE = 512


def logits_of(points) -> Heads:
    made = targets(points, SIZE)

    def logit(heat):
        clipped = np.clip(heat, 1e-6, 1 - 1e-6)
        return np.log(clipped / (1 - clipped)).astype(np.float32)

    return Heads(np.concatenate([logit(made.board_heat), made.board_offsets]).astype(np.float32),
                 np.concatenate([logit(made.entry_heat[None]), made.entry_offsets]).astype(np.float32))


class ScoringTableTest(unittest.TestCase):
    def test_every_bed_both_bulls_and_a_miss(self):
        tokens = {t for _, _, t in scoring_table()}
        beds = {f"{ring}{n}" for ring in "SDT" for n in SEGMENTS}
        self.assertLessEqual(beds | {"25", "50", "miss"}, tokens)

    def test_each_row_is_pythons_score(self):
        for x, y, token in scoring_table():
            self.assertEqual(score(x, y).token, token)

    def test_both_sides_of_a_wire_differ(self):
        rows = scoring_table()
        pairs = sum(1 for a, b in zip(rows, rows[1:]) if np.hypot(a[0] - b[0], a[1] - b[1]) < 0.21 and a[2] != b[2])
        self.assertGreater(pairs, 200)


class FixturesTest(unittest.TestCase):
    def test_rng_draws_are_numpys_from_seed_zero(self):
        draws = rng_choices()
        rng = np.random.default_rng(0)
        for population, picked_ in draws:
            self.assertEqual(picked_, [int(i) for i in rng.choice(population, 4, replace=False)])

    def test_warp_cases_cover_reducing_and_enlarging(self):
        cases = warp_cases()
        self.assertEqual(len(cases["pixels"]), cases["width"] * cases["height"])
        for case in cases["cases"]:
            self.assertEqual(len(case["expected"]), case["size"] ** 2 * 3)

    def test_sparse_heads_decode_and_locate_as_the_full_ones(self):
        to_image = camera(size=(SIZE, SIZE))
        board = project(to_image, [p.mm for p in CALIBRATION_POINTS])
        darts = project(to_image, [(0.0, 102.0), (30.0, 140.0)])
        heads = logits_of([(c, x, y, 1.0) for c, (x, y) in enumerate(board)] +
                          [(ENTRY_POINT, x, y, 1.0) for x, y in darts])
        case = heads_case("synthetic", np.eye(3), heads)
        self.assertTrue(case["located"]["found"])
        self.assertEqual(sorted(d[3] for d in case["located"]["darts"]), ["S1", "T20"])
        self.assertEqual(len(case["calibration"]), 80)
        self.assertLess(len(case["board"]["cells"]), heads.board.size // 50)

    def test_write_fixtures_writes_the_table_draws_warp_and_heads(self):
        with tempfile.TemporaryDirectory() as folder:
            written = write_fixtures(Path(folder), [{"name": "x", "board": {}}])
            self.assertEqual([p.name for p in written], ["scores.tsv", "rng.json", "warp.json", "heads-x.json"])
            header = written[0].read_text(encoding="utf-8").splitlines()[0]
            self.assertEqual(header, "x_mm\ty_mm\tscore")


class CommittedFixturesTest(unittest.TestCase):
    """The Kotlin tests read these files; a change to board.py, decode.py, homography.py or augment.py that is not
    carried into them by `darts-ml phone-fixtures` fails here instead of leaving the port held to stale answers."""

    def test_table_draws_and_warp_are_what_phone_fixtures_writes(self):
        with tempfile.TemporaryDirectory() as folder:
            for written in write_fixtures(Path(folder)):
                with self.subTest(written.name):
                    self.assertEqual(written.read_bytes(), (FIXTURES / written.name).read_bytes())

    def test_the_display_p3_source_is_what_phone_fixtures_writes(self):
        with tempfile.TemporaryDirectory() as folder:
            written = write_display_p3_source(Path(folder, DISPLAY_P3_SOURCE.name))
            self.assertEqual(written.read_bytes(), DISPLAY_P3_SOURCE.read_bytes())
        with Image.open(DISPLAY_P3_SOURCE) as image:
            self.assertEqual(image.info["icc_profile"], display_p3())
            self.assertEqual(as_srgb(image).getpixel((80, 60)), (255, 0, 0))

    def test_each_heads_fixture_still_decodes_and_locates_as_recorded(self):
        committed = sorted(FIXTURES.glob("heads-*.json"))
        self.assertEqual(len(committed), 3)
        for path in committed:
            with self.subTest(path.name):
                stored = json.loads(path.read_text(encoding="utf-8"))
                matrix, heads = heads_from_record(stored)
                again = json.loads(json.dumps(heads_case(stored["name"], matrix, heads)))
                self.assert_same_record(again, stored)

    def test_each_whole_dart_fixture_still_decodes_and_keeps_as_recorded(self):
        from darts_ml.augment import letterbox
        from darts_ml.locate import _board
        from darts_ml.whole_dart_decode import decode as decode_darts
        from darts_ml.whole_dart_model import DartHeads
        from darts_ml.whole_dart_train import with_darts

        committed = sorted(FIXTURES.glob("whole-*.json"))
        self.assertEqual([p.stem for p in committed], sorted(WHOLE_DART_CASES))
        for path in committed:
            with self.subTest(path.name):
                stored = json.loads(path.read_text(encoding="utf-8"))
                first = Heads(from_sparse(stored["first"]["board"]), from_sparse(stored["first"]["entry"]))
                board = _board(letterbox((stored["width"], stored["height"]), 640), first)
                dart = from_sparse(stored["dart"])
                cells = dart.shape[1] // 2
                found = decode_darts(DartHeads(dart, np.full((1, cells, cells), -30.0, dtype=np.float32)))
                self.assert_same_record(json.loads(json.dumps([[*f.entry, *f.rear, f.confidence] for f in found])),
                                        stored["finds"], "finds")
                matrix = np.array(stored["framing"]).reshape(3, 3)
                again = json.loads(json.dumps(located_record(with_darts(board, matrix, found))))
                self.assert_same_record(again, stored["located"], "located")

    def assert_same_record(self, actual, expected, where="record"):
        # OpenBLAS picks its kernels by CPU, so a refit's small perspective terms move by up to ~1e-11 between
        # runners. Floats get DecodingTest.kt's 1e-9 bound; everything discrete must match exactly.
        if isinstance(expected, float) or isinstance(actual, float):
            self.assertTrue(math.isclose(actual, expected, rel_tol=1e-9, abs_tol=1e-9), f"{where}: {actual} != {expected}")
        elif isinstance(expected, dict):
            self.assertEqual(sorted(actual), sorted(expected), where)
            for key in expected:
                self.assert_same_record(actual[key], expected[key], f"{where}.{key}")
        elif isinstance(expected, list):
            self.assertEqual(len(actual), len(expected), where)
            for index, (a, e) in enumerate(zip(actual, expected, strict=True)):
                self.assert_same_record(a, e, f"{where}[{index}]")
        else:
            self.assertEqual(actual, expected, where)


class AsStoredTest(unittest.TestCase):
    def test_a_large_photo_is_capped_on_its_long_edge_without_metadata(self):
        with tempfile.TemporaryDirectory() as folder:
            source, target = Path(folder, "in.jpg"), Path(folder, "out.jpg")
            exif = Image.Exif()
            exif[0x010F] = "camera"
            Image.new("RGB", (5000, 2500), (120, 80, 40)).save(source, exif=exif)
            sx, sy = as_stored(source, target)
            with Image.open(target) as written:
                self.assertEqual(written.size, (PHOTOS_LONG_EDGE, PHOTOS_LONG_EDGE // 2))
                self.assertEqual(len(written.getexif()), 0)
            self.assertAlmostEqual(sx, PHOTOS_LONG_EDGE / 5000)
            self.assertAlmostEqual(sy, (PHOTOS_LONG_EDGE // 2) / 2500)

    def test_a_small_photo_keeps_its_size(self):
        with tempfile.TemporaryDirectory() as folder:
            source, target = Path(folder, "in.jpg"), Path(folder, "out.jpg")
            Image.new("RGB", (800, 800), (10, 200, 30)).save(source)
            self.assertEqual(as_stored(source, target), (1.0, 1.0))
            with Image.open(target) as written:
                self.assertEqual(written.size, (800, 800))

    def test_a_display_p3_photo_is_stored_as_srgb_without_its_profile(self):
        with tempfile.TemporaryDirectory() as folder:
            scene = board_image(camera())
            source, target = Path(folder, "p3.jpg"), Path(folder, "out.jpg")
            p3 = to_display_p3(scene)
            p3.save(source, quality=95, icc_profile=p3.info["icc_profile"])
            as_stored(source, target)
            with Image.open(target) as written:
                self.assertNotIn("icc_profile", written.info)
                self.assertLess(np.abs(np.asarray(written, int) - np.asarray(scene, int)).mean(), 3.0)

    def test_a_rotated_photo_is_refused(self):
        with tempfile.TemporaryDirectory() as folder:
            source = Path(folder, "in.jpg")
            exif = Image.Exif()
            exif[0x0112] = 6
            Image.new("RGB", (40, 20)).save(source, exif=exif)
            with self.assertRaises(DartsMlError):
                as_stored(source, Path(folder, "out.jpg"))

    def test_labels_scale_with_the_photo(self):
        with tempfile.TemporaryDirectory() as folder:
            source = Path(folder, "in.jpg")
            Image.new("RGB", (4096, 3072)).save(source)
            sample = Sample(source, ((0, 100.0, 200.0, 1.0),), ((400.0, 40.0),), "d1_x")
            [stored] = as_stored_samples([sample], Path(folder, "stored"))
            self.assertEqual(stored.calibration, ((0, 50.0, 100.0, 1.0),))
            self.assertEqual(stored.entries, ((200.0, 20.0),))
            self.assertEqual(stored.capture_session, "d1_x")
            self.assertTrue(stored.photo.exists())


class ParityTest(unittest.TestCase):
    def test_picked_is_spread_and_repeatable(self):
        samples = list(range(1070))
        chosen = picked(samples, 150)
        self.assertEqual(chosen, picked(samples, 150))
        self.assertEqual(len(set(chosen)), 150)
        self.assertEqual(chosen[0], 0)
        self.assertGreater(chosen[-1], 1060)
        with self.assertRaises(DartsMlError):
            picked(samples, 0)
        with self.assertRaises(DartsMlError):
            picked(samples, 1071)

    def test_device_name_is_unique_across_capture_sessions(self):
        a = SimpleNamespace(capture_session="d1_02_06_2020", photo=Path("x/IMG_1.JPG"))
        b = SimpleNamespace(capture_session="d2_02_03_2021", photo=Path("y/IMG_1.JPG"))
        self.assertNotEqual(device_name(a), device_name(b))
        self.assertTrue(device_name(a).endswith(".jpg"))

    def test_expected_crossings_map_back_onto_the_board(self):
        to_board = np.linalg.inv(camera(size=(800, 800)))
        record = expected_record("p.jpg", Located(to_board, {}, (PredictedEntry(400.0, 300.0, False, 0.9),)))
        back = project(to_board, record["crossings_px"])
        np.testing.assert_allclose(back, [p.mm for p in CALIBRATION_POINTS], atol=1e-9)
        self.assertEqual(len(record["darts"]), 1)
        nothing = expected_record("q.jpg", Located(None))
        self.assertEqual((nothing["found"], nothing["crossings_px"], nothing["darts"]), (False, [], []))

    def test_same_model_refuses_a_different_file(self):
        with tempfile.TemporaryDirectory() as folder:
            run, app = Path(folder, "best.tflite"), Path(folder, "darts.tflite")
            run.write_bytes(b"one")
            app.write_bytes(b"two")
            with self.assertRaises(DartsMlError):
                same_model(run, app)
            app.write_bytes(b"one")
            same_model(run, app)

    def test_run_parity_drives_the_phone_and_returns_its_report(self):
        with tempfile.TemporaryDirectory() as root:
            root = Path(root)
            photos = []
            for name in ("b.jpg", "a.jpg"):
                photos.append((name, root / f"in-{name}"))
                photos[-1][1].write_bytes(b"jpeg")
            device = FakePhone()
            located = []
            report = run_parity(device, photos, root / "out", "run", lambda paths: located.extend(paths) or
                                [Located(None) for _ in paths], lambda _: None)
            self.assertTrue(report.startswith("PASS"))
            self.assertEqual([p.name for p in located], ["a.jpg", "b.jpg"])
            expected = json.loads((root / "out" / EXPECTED).read_text(encoding="utf-8"))
            self.assertEqual([p["name"] for p in expected["photos"]], ["a.jpg", "b.jpg"])
            self.assertEqual(device.methods, ["writesEachPhotoThroughMediaFiles", "matchesPythonOnEachPhoto"])

    def test_run_parity_names_the_whole_dart_run_for_the_phone(self):
        with tempfile.TemporaryDirectory() as root:
            root = Path(root)
            (root / "in.jpg").write_bytes(b"jpeg")
            run_parity(FakePhone(), [("a.jpg", root / "in.jpg")], root / "out", "run",
                       lambda paths: [Located(None) for _ in paths], lambda _: None, "whole")
            expected = json.loads((root / "out" / EXPECTED).read_text(encoding="utf-8"))
            self.assertEqual(expected["whole_dart"], "whole")
            self.assertEqual(expected["face_on_cutoff"], FACE_ON_CUTOFF)
            run_parity(FakePhone(), [("a.jpg", root / "in.jpg")], root / "out", "run",
                       lambda paths: [Located(None) for _ in paths], lambda _: None)
            keypoint_only = json.loads((root / "out" / EXPECTED).read_text(encoding="utf-8"))
            self.assertNotIn("whole_dart", keypoint_only)
            self.assertNotIn("face_on_cutoff", keypoint_only)

    def test_manifest_name_is_a_flat_jpg_name(self):
        self.assertEqual(manifest_name(SimpleNamespace(id="mount/chunk-001/12")), "mount__chunk-001__12.jpg")

    def test_display_p3_copies_hold_the_same_scene_tagged_display_p3(self):
        with tempfile.TemporaryDirectory() as root:
            root = Path(root)
            sources = []
            for i in range(4):
                sources.append((f"s{i}.jpg", root / f"s{i}.jpg"))
                board_image(camera(yaw_deg=5.0 * i)).save(sources[-1][1], quality=95)
            copies = display_p3_copies(sources, root / "p3", 2)
            self.assertEqual([name for name, _ in copies], ["p3__s0.jpg", "p3__s2.jpg"])
            for (_, photo), (_, copy) in zip(picked(sources, 2), copies, strict=True):
                with Image.open(copy) as tagged, Image.open(photo) as plain:
                    self.assertEqual(tagged.info["icc_profile"], display_p3())
                    self.assertGreater(np.abs(np.asarray(tagged, int) - np.asarray(plain, int)).max(), 10)
                    back = np.abs(np.asarray(as_srgb(tagged), int) - np.asarray(plain, int))
                self.assertLess(back.mean(), 2.0)
            self.assertEqual(len(display_p3_copies(sources, root / "p3", 9)), 4)

    def test_run_parity_stops_when_the_phone_wrote_fewer(self):
        with tempfile.TemporaryDirectory() as root:
            root = Path(root)
            (root / "in.jpg").write_bytes(b"jpeg")
            with self.assertRaises(DartsMlError):
                run_parity(FakePhone(write=False), [("a.jpg", root / "in.jpg")], root / "out", "run",
                           lambda paths: [], lambda _: None)


class FakePhone:
    def __init__(self, write: bool = True) -> None:
        self.write = write
        self.pushed: list[str] = []
        self.methods: list[str] = []

    def shell(self, command: str) -> str:
        if command.startswith("am instrument"):
            self.methods.append(command.split("#")[1].split()[0])
            return "OK (1 test)"
        return ""

    def push(self, source: Path, target: str) -> None:
        self.pushed.append(target)

    def adb(self, *args: str) -> str:
        if args[0] == "push":
            self.pushed += [Path(a).name for a in args[1:-1]]
        if args[0] == "pull" and args[1].endswith("/written"):
            folder = Path(args[2]) / "written"
            folder.mkdir(parents=True, exist_ok=True)
            for name in self.pushed if self.write else []:
                if name.endswith(".jpg"):
                    (folder / name).write_bytes(b"written")
        if args[0] == "pull" and args[1] == f"{DEVICE_DIR}/{REPORT}":
            Path(args[2]).write_text("PASS: 2 Photos\n", encoding="utf-8")
        return ""


if __name__ == "__main__":
    unittest.main()
