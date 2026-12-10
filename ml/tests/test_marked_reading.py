import contextlib
import io
import json
import math
import os
import unittest
from collections import Counter
from unittest import mock

import numpy as np
import torch
from PIL import Image

from darts_ml import DartsMlError
from darts_ml.board import Score
from darts_ml.cli import main
from darts_ml.evaluate import PredictedEntry, Share
from darts_ml.homography import invert, project
from darts_ml.images import open_srgb, to_display_p3
from darts_ml import locate as locate_module
from darts_ml.locate import Located
from darts_ml.marked_reading import NOTE, marked_visits, read_marked, three_darts
from darts_ml.route import FACE_ON_CUTOFF, face_on
from darts_ml.training_batches import TRAINING
from darts_ml.model import KeypointNet
from darts_ml import whole_dart_train
from darts_ml.whole_dart_data import ENTRY_STRIDE, REAR_STRIDE, Photo, frame
from darts_ml.whole_dart_model import DART_CHANNELS, HEAT, OFFSETS, REAR, DartHeads
from darts_ml.whole_dart_train import RunConfig, located_darts
from synthetic import TemporaryData, board_image, camera, dart_mm

SIZE = (480, 640)


def dart(token, to_image, read=None, moved=False, corrected=False, at=True):
    x, y = project(to_image, [dart_mm(token)])[0]
    point = {"x": float(x), "y": float(y)}
    seen = None if read is None else {"at": point if not moved else {"x": 1.0, "y": 1.0}, "score": read, "unsure": False}
    return {"number": 1, "read": seen, "at": point if at else None, "score": token, "unsure": False,
            "corrected": corrected, "moved": moved}


class MarkedFixture:
    def __init__(self, td: TemporaryData, day: str = "2026-11-20") -> None:
        self.day = td.data.phone_captures() / day
        self.day.mkdir(parents=True)
        self.to_image = camera(yaw_deg=5.0, pitch_deg=6.0, distance_mm=1100.0, focal_px=1500.0, size=SIZE)

    def visit(self, uuid: str, darts, removed=(), found=True, photo=True, size=SIZE, orientation=None) -> None:
        if photo:
            exif = Image.Exif()
            if orientation is not None:
                exif[0x0112] = orientation
            board_image(self.to_image, size=SIZE).save(self.day / f"{uuid}.jpg", "JPEG", quality=90, exif=exif)
        record = {"versionName": "0.1.0", "versionCode": 179, "photo": f"{uuid}.jpg", "width": size[0],
                  "height": size[1], "boardFound": found, "toBoard": None, "crop": None, "total": 0,
                  "darts": list(darts), "removed": [{"number": 9, "read": {"at": {"x": 0, "y": 0}, "score": s,
                                                                          "unsure": True}} for s in removed]}
        (self.day / f"{uuid}.json").write_text(json.dumps(record), encoding="utf-8")


class MarkedVisitsTest(unittest.TestCase):
    def setUp(self):
        self.td = TemporaryData()
        self.fixture = MarkedFixture(self.td)

    def tearDown(self):
        self.td.cleanup()

    def test_the_owners_darts_are_the_truth_and_only_the_points_the_owner_stands_behind_are_kept(self):
        m = self.fixture.to_image
        self.fixture.visit("a", [dart("T20", m, read="T20"), dart("S5", m, read="S1", moved=True, corrected=True),
                                 dart("25", m, read="S18", corrected=True), dart("miss", m, corrected=True, at=False)],
                           removed=["D12"])
        [visit], skipped = marked_visits(self.td.data)
        self.assertEqual(skipped, [])
        self.assertEqual(sorted(map(str, visit.truth)), ["25", "S5", "T20", "miss"])
        self.assertEqual(sorted(map(str, visit.app_read)), ["D12", "S1", "S18", "T20"])
        self.assertEqual((len(visit.placed), len(visit.accepted)), (1, 1))

    def test_a_record_without_its_photo_or_unreadable_is_skipped_by_name(self):
        self.fixture.visit("gone", [], photo=False)
        (self.fixture.day / "broken.json").write_text("{", encoding="utf-8")
        visits, skipped = marked_visits(self.td.data)
        self.assertEqual(visits, [])
        self.assertEqual(sorted(name for name, _ in skipped), ["broken.json", "gone.json"])

    def test_a_photo_not_in_the_records_pixel_space_is_skipped_with_the_reason(self):
        self.fixture.visit("resized", [], size=(SIZE[0] * 2, SIZE[1] * 2))
        self.fixture.visit("rotated", [], orientation=6)
        self.fixture.visit("garbled", [])
        (self.fixture.day / "garbled.jpg").write_bytes(b"not a jpeg")
        self.fixture.visit("kept", [], orientation=1)
        visits, skipped = marked_visits(self.td.data)
        self.assertEqual([v.name for v in visits], ["kept"])
        reasons = dict(skipped)
        self.assertIn(f"is {SIZE[0]}×{SIZE[1]}, the record says {SIZE[0] * 2}×{SIZE[1] * 2}", reasons["resized.json"])
        self.assertIn("EXIF orientation 6", reasons["rotated.json"])
        self.assertIn("cannot be read", reasons["garbled.json"])


class FenceTest(unittest.TestCase):
    def setUp(self):
        self.td = TemporaryData()
        self.addCleanup(self.td.cleanup)
        self.test = MarkedFixture(self.td, "2026-11-20")
        self.trained = MarkedFixture(self.td, "2026-11-23")
        self.td.data.training_batches().parent.mkdir(parents=True, exist_ok=True)
        self.td.data.training_batches().write_text('phone_captures = ["2026-11-23"]\n', encoding="utf-8")

    def test_a_visit_from_a_listed_day_is_skipped_as_training_data(self):
        self.test.visit("kept", [])
        self.trained.visit("trained", [])
        visits, skipped = marked_visits(self.td.data)
        self.assertEqual([v.name for v in visits], ["kept"])
        self.assertEqual(skipped, [("trained.json", f"{TRAINING}its day 2026-11-23 is listed in "
                                                    "labels/training-batches.toml")])

    def test_a_visit_whose_photo_the_manifest_trains_on_is_skipped_though_its_day_is_not_listed(self):
        self.test.visit("kept", [])
        self.test.visit("leaked", [])
        manifest = {"photos": [{"file": "phone-captures/2026-11-20/leaked.jpg"}, {"file": "deepdarts/kept.jpg"}]}
        self.td.data.whole_dart_manifest().write_text(json.dumps(manifest), encoding="utf-8")
        visits, skipped = marked_visits(self.td.data)
        self.assertEqual([v.name for v in visits], ["kept"])
        self.assertEqual(skipped, [("leaked.json",
                                    f"{TRAINING}its Photo leaked.jpg is in labels/training-manifest.json")])

    def test_a_manifest_with_no_photos_list_is_refused(self):
        self.test.visit("kept", [])
        self.td.data.whole_dart_manifest().write_text(json.dumps({"records": []}), encoding="utf-8")
        with self.assertRaises(DartsMlError):
            marked_visits(self.td.data)

    def test_a_listed_day_with_no_folder_is_refused(self):
        self.test.visit("kept", [])
        self.td.data.training_batches().write_text('phone_captures = ["2026-11-23", "2026-12-9"]\n', encoding="utf-8")
        with self.assertRaises(DartsMlError) as refused:
            marked_visits(self.td.data)
        self.assertIn("2026-12-9", str(refused.exception))

    def test_the_step_counts_the_visits_skipped_as_training_data(self):
        self.test.visit("kept", [dart("S5", self.test.to_image, read="S5")])
        self.trained.visit("trained", [])
        run = self.td.data.runs() / "r"
        run.mkdir(parents=True)
        (run / "config.json").write_text(json.dumps({"size": 64, "batch": 2, "bf16": False, "channels_last": False}))
        out = io.StringIO()
        with mock.patch.dict(os.environ, {"DARTS_DATA": str(self.td.data.root)}), \
             mock.patch("darts_ml.train.load_weights", side_effect=DartsMlError("stop")), \
             contextlib.redirect_stdout(out), contextlib.redirect_stderr(io.StringIO()):
            main(["evaluate-marked", "--run", "r", "--device", "cpu", "--workers", "0"])
        self.assertIn("1 marked Visits to read, 1 skipped, 1 of them training data", out.getvalue())


class ReadMarkedTest(unittest.TestCase):
    def setUp(self):
        self.td = TemporaryData()
        self.fixture = MarkedFixture(self.td)
        m = self.fixture.to_image
        self.fixture.visit("1-right", [dart("T20", m, read="T20"), dart("S5", m, read="S1", moved=True, corrected=True)])
        self.fixture.visit("2-wrong", [dart("D16", m, read="D16"), dart("S3", m, read="S3")])
        self.fixture.visit("3-unfound", [dart("50", m, read="50")], found=False)
        self.visits, _ = marked_visits(self.td.data)

    def tearDown(self):
        self.td.cleanup()

    def test_exactly_right_darts_right_and_the_error_in_board_mm(self):
        to_board = invert(self.fixture.to_image)

        def entries(*mm):
            return tuple(PredictedEntry(float(x), float(y)) for x, y in project(self.fixture.to_image, list(mm)))

        x20, y20 = dart_mm("T20")
        x5, y5 = dart_mm("S5")
        located = [
            Located(to_board, entries=entries((x20, y20 + 0.5), (x5 + 2.0, y5))),
            Located(to_board, entries=entries(dart_mm("D16"))),
            Located(None),
        ]
        reading = read_marked(self.visits, located)
        self.assertEqual(reading.found, Share(2, 3))
        self.assertEqual(reading.exact, Share(1, 3))
        self.assertEqual(reading.darts_right, Share(5, 9))
        self.assertAlmostEqual(reading.placed.median_mm, 2.0, places=3)
        self.assertEqual(reading.placed_unmatched, 0)
        self.assertEqual(reading.accepted.count, 2)
        self.assertEqual(reading.accepted_unmatched, 2)
        self.assertEqual(reading.app_exact, Share(2, 3))
        self.assertEqual(reading.app_found, Share(2, 3))
        self.assertTrue(any("exactly right 1/3" in line for line in reading.lines()))

    def test_a_dart_the_owner_tapped_in_is_kept_apart_from_one_the_owner_dragged(self):
        m = self.fixture.to_image
        self.fixture.visit("4-tapped", [dart("T20", m, read="T19", moved=True, corrected=True),
                                        dart("S5", m, moved=True, corrected=True)])
        visits, _ = marked_visits(self.td.data)
        visit = next(v for v in visits if v.name == "4-tapped")
        self.assertEqual((len(visit.placed), len(visit.accepted), len(visit.tapped)), (1, 0, 1))
        x20, y20 = dart_mm("T20")
        x5, y5 = dart_mm("S5")
        located = Located(invert(m), entries=tuple(
            PredictedEntry(float(x), float(y)) for x, y in project(m, [(x20 + 1.0, y20), (x5, y5 + 3.0)])))
        reading = read_marked([visit], [located])
        self.assertEqual(reading.placed.count, 1)
        self.assertAlmostEqual(reading.placed.median_mm, 1.0, places=3)
        self.assertEqual(reading.tapped.count, 1)
        self.assertAlmostEqual(reading.tapped.median_mm, 3.0, places=3)
        self.assertIsNone(reading.accepted)
        self.assertTrue(any("tapped a Dart the app missed: median 3.00 mm" in line for line in reading.lines()))


class ThreeDartsTest(unittest.TestCase):
    def test_a_visit_is_made_up_to_three_with_misses_so_an_explicit_miss_and_an_unfound_dart_agree(self):
        t20, miss = Score.parse("T20"), Score.parse("miss")
        self.assertEqual(three_darts([t20]), Counter({t20: 1, miss: 2}))
        self.assertEqual(three_darts([t20, miss]), three_darts([t20]))
        self.assertEqual(three_darts([t20] * 3), Counter({t20: 3}))
        self.assertEqual(three_darts([]), Counter({miss: 3}))


class StepTest(unittest.TestCase):
    def test_the_step_reads_a_run_on_the_marked_visits_and_says_it_is_read_once(self):
        td = TemporaryData()
        self.addCleanup(td.cleanup)
        MarkedFixture(td).visit("v", [dart("S5", camera(size=SIZE), read="S5")])
        run = td.data.runs() / "2026-11-21-tiny"
        run.mkdir(parents=True)
        torch.save({"model": KeypointNet().state_dict(), "epoch": 1}, run / "best.pt")
        (run / "config.json").write_text(json.dumps({"size": 64, "batch": 2, "bf16": False, "channels_last": False}))
        out = io.StringIO()
        with mock.patch.dict(os.environ, {"DARTS_DATA": str(td.data.root)}), contextlib.redirect_stdout(out), \
             contextlib.redirect_stderr(io.StringIO()):
            self.assertEqual(main(["evaluate-marked", "--run", run.name, "--device", "cpu", "--workers", "0"]), 0)
        self.assertIn("1 marked Visits", out.getvalue())
        self.assertIn("Board found", out.getvalue())
        self.assertIn(NOTE, out.getvalue())

    def test_a_display_p3_photo_reaches_the_model_as_its_srgb_conversion_as_on_the_phone(self):
        td = TemporaryData()
        self.addCleanup(td.cleanup)
        fixture = MarkedFixture(td)
        fixture.visit("p3", [dart("S5", fixture.to_image, read="S5")])
        photo = fixture.day / "p3.jpg"
        p3 = to_display_p3(board_image(fixture.to_image, size=SIZE))
        p3.save(photo, "JPEG", quality=90, icc_profile=p3.info["icc_profile"])
        run = td.data.runs() / "2026-11-21-tiny"
        run.mkdir(parents=True)
        torch.save({"model": KeypointNet().state_dict(), "epoch": 1}, run / "best.pt")
        (run / "config.json").write_text(json.dumps({"size": 64, "batch": 2, "bf16": False, "channels_last": False}))
        warped, warp = [], locate_module.warp

        def recording(image, *rest):
            warped.append(image.tobytes())
            return warp(image, *rest)

        with mock.patch.dict(os.environ, {"DARTS_DATA": str(td.data.root)}), \
             mock.patch.object(locate_module, "warp", recording), contextlib.redirect_stdout(io.StringIO()), \
             contextlib.redirect_stderr(io.StringIO()):
            self.assertEqual(main(["evaluate-marked", "--run", run.name, "--device", "cpu", "--workers", "0"]), 0)
        with Image.open(photo) as stored:
            raw = stored.convert("RGB").tobytes()
        self.assertTrue(warped)
        self.assertEqual(warped[0], open_srgb(photo).tobytes())
        self.assertNotEqual(warped[0], raw, "the profile was ignored")

    def test_no_marked_visits_is_a_refusal(self):
        td = TemporaryData()
        self.addCleanup(td.cleanup)
        run = td.data.runs() / "r"
        run.mkdir(parents=True)
        (run / "config.json").write_text(json.dumps({"size": 64, "batch": 2}))
        with mock.patch.dict(os.environ, {"DARTS_DATA": str(td.data.root)}), contextlib.redirect_stdout(io.StringIO()), \
             contextlib.redirect_stderr(io.StringIO()):
            self.assertEqual(main(["evaluate-marked", "--run", "r", "--device", "cpu"]), 2)


class _Placed(torch.nn.Module):
    """Whole-dart heads with a find at each (x, y, confidence), in input pixels, on every input."""

    def __init__(self, finds=()) -> None:
        super().__init__()
        self.finds = list(finds)
        self.inputs = 0

    def forward(self, images: torch.Tensor) -> DartHeads:
        n, _, h, w = images.shape
        self.inputs += n
        dart = torch.full((n, DART_CHANNELS, h // ENTRY_STRIDE, w // ENTRY_STRIDE), -30.0)
        dart[:, REAR] = 0.0
        dart[:, REAR.start + 1] = 1.0
        for x, y, confidence in self.finds:
            ix, iy = int(x // ENTRY_STRIDE), int(y // ENTRY_STRIDE)
            dart[:, HEAT, iy, ix] = math.log(confidence / (1 - confidence))
            dart[:, OFFSETS.start, iy, ix] = x / ENTRY_STRIDE - ix
            dart[:, OFFSETS.start + 1, iy, ix] = y / ENTRY_STRIDE - iy
        return DartHeads(dart, torch.zeros((n, 1, h // REAR_STRIDE, w // REAR_STRIDE)))


WHOLE_SIZE = 256
FAR_MM = (230.0, 230.0)


class LocatedDartsTest(unittest.TestCase):
    def setUp(self):
        self.td = TemporaryData()
        self.addCleanup(self.td.cleanup)
        self.fixture = MarkedFixture(self.td)
        m = self.fixture.to_image
        self.fixture.visit("v", [dart("T20", m, read="T20"), dart("S5", m, read="S5"), dart("D16", m, read="D16")])
        self.visits, _ = marked_visits(self.td.data)
        self.board = Located(invert(m), entries=(PredictedEntry(1.0, 1.0),))
        self.config = RunConfig("whole", size=WHOLE_SIZE, batch=2, workers=0)

    def input_points(self, *mm):
        matrix = frame(Photo("0", self.visits[0].photo, "marked", "test", to_board=self.board.to_board), SIZE,
                       WHOLE_SIZE)
        return project(matrix @ self.fixture.to_image, list(mm))

    def test_the_finds_are_mapped_to_photo_pixels_and_kept_by_the_apps_rule(self):
        tokens = ("T20", "S5", "D16", "S3")
        points = self.input_points(*(dart_mm(t) for t in tokens), FAR_MM)
        self.assertTrue(((points >= 0) & (points < WHOLE_SIZE)).all(), "every find is inside the input")
        self.assertGreater(math.hypot(*FAR_MM), 1.8 * 170.0)
        confidences = (0.9, 0.8, 0.45, 0.35, 0.95)
        model = _Placed((x, y, c) for (x, y), c in zip(points, confidences, strict=True))
        [located] = located_darts(model, "cpu", [self.visits[0].photo], [self.board], self.config)
        np.testing.assert_array_equal(located.to_board, self.board.to_board)
        expected = project(self.fixture.to_image, [dart_mm(t) for t in tokens[:3]])
        np.testing.assert_allclose([(e.x, e.y) for e in located.entries], expected, atol=0.01)
        self.assertEqual([e.low_confidence for e in located.entries], [False, False, True])
        np.testing.assert_allclose([e.confidence for e in located.entries], confidences[:3], atol=1e-5)
        self.assertEqual(read_marked(self.visits, [located]).exact, Share(1, 1))

    def test_a_photo_with_no_board_is_not_framed_and_keeps_no_board(self):
        model = _Placed()
        self.assertEqual(located_darts(model, "cpu", [self.visits[0].photo], [Located(None)], self.config),
                         [Located(None)])
        self.assertEqual(model.inputs, 0)


class WholeDartStepTest(unittest.TestCase):
    def setUp(self):
        self.td = TemporaryData()
        self.addCleanup(self.td.cleanup)
        self.fixture = MarkedFixture(self.td)
        m = self.fixture.to_image
        self.fixture.visit("v", [dart("T20", m, read="T20"), dart("S5", m, read="S5")])
        self.visits, _ = marked_visits(self.td.data)
        self.keypoint = self.run_folder("2026-11-21-tiny", {"size": 64, "batch": 2, "bf16": False,
                                                            "channels_last": False})
        torch.save({"model": KeypointNet().state_dict(), "epoch": 1}, self.keypoint / "best.pt")
        self.whole = self.run_folder("2026-12-08-whole", {"name": "whole", "kind": whole_dart_train.KIND,
                                                          "size": WHOLE_SIZE, "batch": 2, "bf16": False,
                                                          "channels_last": False})
        self.first = Located(invert(m))
        self.both = Located(invert(camera(yaw_deg=8.0, pitch_deg=4.0, distance_mm=1050.0, focal_px=1500.0,
                                          size=SIZE)),
                            entries=tuple(PredictedEntry(float(x), float(y))
                                          for x, y in project(m, [dart_mm("T20"), dart_mm("S1")])))

    def run_folder(self, name, config):
        folder = self.td.data.runs() / name
        folder.mkdir(parents=True)
        (folder / "config.json").write_text(json.dumps(config))
        return folder

    def evaluate(self, *extra, run=None):
        out, err = io.StringIO(), io.StringIO()
        with mock.patch.dict(os.environ, {"DARTS_DATA": str(self.td.data.root)}), contextlib.redirect_stdout(out), \
             contextlib.redirect_stderr(err), \
             mock.patch.object(locate_module, "passes", lambda run, photos: ([self.first], [self.both])), \
             mock.patch.object(whole_dart_train, "load_weights", lambda path, device: _Placed()):
            code = main(["evaluate-marked", "--run", run or self.keypoint.name, "--device", "cpu", "--workers", "0",
                         *extra])
        return code, out.getvalue(), err.getvalue()

    def test_without_whole_dart_the_reading_is_the_shipped_models_alone_as_before(self):
        code, out, _ = self.evaluate()
        self.assertEqual(code, 0)
        captures = self.td.data.phone_captures()
        count = "1 marked Visits to read, 0 skipped, 0 of them training data"
        header = f"1 marked Visits from {captures}, 0 skipped (0 training data); run {self.keypoint.name}, best.pt"
        self.assertEqual(out, "\n".join([count, header, *read_marked(self.visits, [self.both]).lines(), NOTE]) + "\n")

    def test_three_readings_and_the_last_frames_the_whole_dart_pass_on_the_first_passs_board(self):
        framed, real = [], whole_dart_train.frame

        def recording(photo, *rest):
            framed.append(photo.to_board)
            return real(photo, *rest)

        with mock.patch.object(whole_dart_train, "frame", recording):
            code, out, _ = self.evaluate("--whole-dart", self.whole.name)
        self.assertEqual(code, 0)
        headings = ["Shipped model, both passes:", "Whole-dart model, Board from both shipped passes:",
                    "Whole-dart model, Board from the shipped first pass only:"]
        self.assertEqual([line for line in out.splitlines() if line in headings], headings)
        shipped = out.split(headings[0])[1].split(headings[1])[0]
        self.assertIn("\n".join(f"  {line}" for line in read_marked(self.visits, [self.both]).lines()), shipped)
        self.assertEqual(len(framed), 2)
        np.testing.assert_array_equal(framed[0], self.both.to_board)
        np.testing.assert_array_equal(framed[1], self.first.to_board)
        self.assertIn(f"whole-dart run {self.whole.name}, best.pt", out)
        faced = int(face_on(self.first.to_board))
        route = (f"The app's route (phase-W.md §5): {faced} face-on Boards (axis ratio >= {FACE_ON_CUTOFF}) to the "
                 f"shipped second pass, {1 - faced} to the whole-dart model:")
        self.assertIn(route, out.splitlines())
        routed = out.split(route)[1].split(NOTE)[0].strip()
        picked = shipped if faced else out.split(headings[2])[1].split(route)[0]
        self.assertEqual(routed, picked.strip())
        self.assertTrue(out.rstrip().endswith(NOTE))

    def test_a_whole_dart_run_as_the_board_finder_is_refused(self):
        code, _, err = self.evaluate(run=self.whole.name)
        self.assertEqual(code, 2)
        self.assertIn("is a whole-dart run", err)

    def test_a_keypoint_run_as_the_whole_dart_run_is_refused(self):
        code, _, err = self.evaluate("--whole-dart", self.keypoint.name)
        self.assertEqual(code, 2)
        self.assertIn("is not a whole-dart run", err)


if __name__ == "__main__":
    unittest.main()
