import dataclasses
import tempfile
import unittest
from pathlib import Path
from unittest import mock

import numpy as np
import torch
from PIL import Image

from darts_ml.augment import letterbox
from darts_ml.board import CALIBRATION_POINTS
from darts_ml.cli import TUNE_THRESHOLDS, tune_floor
from darts_ml.evaluate import Share
from darts_ml.homography import invert, project
from darts_ml.decode import EntryRule
from darts_ml.evaluate import PredictedEntry
from darts_ml.model import BOARD_STRIDE, ENTRY_STRIDE, Heads
from darts_ml.images import open_srgb, to_display_p3
from darts_ml import locate as locate_module
from darts_ml.locate import (Inference, Located, _Framed, _logit, _logits, figures, located_from_targets, locate,
                             passes, refiltered)
from darts_ml.training_data import Sample, framed_targets
from synthetic import board_image, camera, dart_mm

SIZE = 512
APART_DARTS = (dart_mm("T20"), dart_mm("S5"), dart_mm("D3"))
CLOSE_DARTS = (dart_mm("T20"), dart_mm("T20", nudge_deg=3.5), dart_mm("S11"))


def sample_of(darts_mm, session="s01_day") -> Sample:
    to_photo = camera(yaw_deg=25.0, pitch_deg=10.0)
    pixels = project(to_photo, [p.mm for p in CALIBRATION_POINTS])
    return Sample(
        Path("unread.jpg"),
        tuple((c, float(x), float(y), 1.0) for c, (x, y) in enumerate(pixels)),
        tuple(map(tuple, project(to_photo, list(darts_mm)))),
        session,
    )


class _Recording(torch.nn.Module):
    def __init__(self) -> None:
        super().__init__()
        self.batches: list[int] = []

    def forward(self, images: torch.Tensor) -> Heads:
        self.batches.append(len(images))
        return Heads(images[:, :1], images[:, 1:2, ::2, ::2])


class LocateTest(unittest.TestCase):
    def test_refiltering_measures_apart_in_board_millimetres(self):
        to_board = np.diag([0.5, 0.5, 1.0])
        entries = (PredictedEntry(100, 100, confidence=0.9), PredictedEntry(110, 100, confidence=0.4),
                   PredictedEntry(300, 100, confidence=0.6))
        kept = refiltered(Located(to_board, entries=entries), EntryRule(threshold=0.0, apart_mm=6.0, most=None))
        self.assertEqual(kept.entries, (entries[0], entries[2]))
        self.assertEqual(refiltered(Located(None, entries=entries), EntryRule(most=1)).entries, entries)

    def test_tune_reads_every_peak_so_an_uncapped_row_can_differ_from_a_capped_one(self):
        to_board = np.diag([0.5, 0.5, 1.0])
        entries = tuple(PredictedEntry(100 + 100 * i, 100, confidence=0.9 - 0.1 * i) for i in range(4))
        raw = refiltered(Located(to_board, entries=entries), tune_floor())
        self.assertEqual(raw.entries, entries)
        uncapped = refiltered(raw, EntryRule(min(TUNE_THRESHOLDS), 0.0, None))
        capped = refiltered(raw, EntryRule(min(TUNE_THRESHOLDS), 0.0, 3))
        self.assertEqual((len(uncapped.entries), len(capped.entries)), (4, 3))

    def test_a_short_last_batch_runs_at_full_size_and_yields_only_its_own_photos(self):
        with tempfile.TemporaryDirectory() as folder:
            items = []
            for shade in (10, 60, 110, 160, 210):
                path = Path(folder) / f"{shade}.png"
                Image.new("RGB", (8, 8), (shade, shade, shade)).save(path)
                items.append((path, letterbox((8, 8), 8)))
            model = _Recording()
            outputs = list(_logits(Inference(model, "cpu", 8, batch=2, workers=0), items))
        self.assertEqual(model.batches, [2, 2, 2])
        self.assertEqual(len(outputs), 5)
        means = [float(o.board.mean()) for o in outputs]
        self.assertEqual([o.entry.shape for o in outputs], [(1, 4, 4)] * 5)
        self.assertEqual(means, sorted(means))
        self.assertEqual(len(set(means)), 5)

    def test_targets_decode_back_to_the_photo_pixels_they_came_from(self):
        sample = sample_of(APART_DARTS)
        located = located_from_targets(sample, SIZE)
        self.assertTrue(located.found)
        self.assertEqual(set(located.calibration), {p.name for p in CALIBRATION_POINTS})
        for channel, x, y, _ in sample.calibration:
            np.testing.assert_allclose(located.calibration[CALIBRATION_POINTS[channel].name], (x, y), atol=0.05)
        guessed = sorted((e.x, e.y) for e in located.entries)
        np.testing.assert_allclose(guessed, sorted(sample.entries), atol=0.05)

    def test_targets_read_perfect_on_every_figure(self):
        sample = sample_of(APART_DARTS)
        reading = figures([sample], [located_from_targets(sample, SIZE)])
        self.assertEqual(reading.found, Share(1, 1))
        self.assertEqual(reading.exact, Share(1, 1))
        self.assertEqual(reading.darts_right, Share(3, 3))
        self.assertEqual(reading.grouped, Share(0, 0))
        self.assertEqual(reading.exact_by_folder, {"s01": Share(1, 1)})
        self.assertEqual(reading.total_by_folder, {"s01": Share(1, 1)})
        self.assertLess(reading.treble.median_mm, 0.05)
        self.assertLess(reading.double.p95_mm, 0.05)

    def test_a_visit_total_can_be_right_when_its_darts_are_not(self):
        sample = sample_of((dart_mm("S20"), dart_mm("S10")))
        located = located_from_targets(sample, SIZE)
        other = project(sample.board_to_photo(), [dart_mm("S15"), dart_mm("S15", nudge_deg=3.5)])
        swapped = dataclasses.replace(located, entries=tuple(PredictedEntry(float(x), float(y)) for x, y in other))
        reading = figures([sample], [swapped])
        self.assertEqual(reading.exact, Share(0, 1))
        self.assertEqual(reading.total_by_folder, {"s01": Share(1, 1)})

    def test_only_a_pair_closer_than_a_stride_four_cell_needs_stride_two_targets(self):
        def found_as_two(apart_mm: float, stride: int) -> int:
            return sum(len(located_from_targets(sample_of([(x, 40.0), (x + apart_mm, 40.0)]), SIZE, stride).entries) == 2
                       for x in np.linspace(20.0, 23.0, 7))

        self.assertEqual(found_as_two(2.0, ENTRY_STRIDE), 7)
        self.assertLess(found_as_two(2.0, BOARD_STRIDE), 7)
        self.assertEqual(found_as_two(6.0, ENTRY_STRIDE), 7)
        self.assertEqual(found_as_two(6.0, BOARD_STRIDE), 7)

    def test_a_close_pair_counts_as_grouped_only_when_both_darts_are_matched(self):
        sample = sample_of(CLOSE_DARTS)
        located = located_from_targets(sample, SIZE)
        self.assertEqual(len(located.entries), 3)
        both = figures([sample], [located])
        self.assertEqual(both.grouped, Share(1, 1))
        self.assertEqual(both.exact, Share(1, 1))

        merged = [e for e in located.entries
                  if np.hypot(e.x - sample.entries[1][0], e.y - sample.entries[1][1]) > 0.5]
        one = figures([sample], [dataclasses.replace(located, entries=tuple(merged))])
        self.assertEqual(one.grouped, Share(0, 1))
        self.assertEqual(one.exact, Share(0, 1))
        self.assertEqual(one.darts_right, Share(2, 3))


def untag(image: Image.Image) -> Image.Image:
    return Image.frombytes("RGB", image.size, image.tobytes())


class ColourProfiledPhotoTest(unittest.TestCase):
    def test_a_display_p3_photo_reaches_the_model_as_its_srgb_conversion(self):
        with tempfile.TemporaryDirectory() as folder:
            p3, converted, untagged = Path(folder, "p3.jpg"), Path(folder, "srgb.png"), Path(folder, "untagged.png")
            photo = to_display_p3(board_image(camera(yaw_deg=20.0)))
            photo.save(p3, quality=95, icc_profile=photo.info["icc_profile"])
            untag(open_srgb(p3)).save(converted)
            with Image.open(p3) as image:
                untag(image.convert("RGB")).save(untagged)
            matrix = letterbox(photo.size, SIZE)
            read = _Framed([(p3, matrix), (converted, matrix), (untagged, matrix)], SIZE)
            self.assertTrue(torch.equal(read[0], read[1]))
            self.assertFalse(torch.equal(read[0], read[2]), "the profile was ignored")


class PassesTest(unittest.TestCase):
    def test_the_first_pass_board_is_the_letterboxed_reads_and_the_second_is_what_locate_returns(self):
        first_camera, second_camera = camera(yaw_deg=25.0, pitch_deg=10.0), camera(yaw_deg=20.0, pitch_deg=7.0)
        reads = iter([sample_on(first_camera), sample_on(second_camera)] * 2)

        def heads(run, items):
            sample = next(reads)
            for _, matrix in items:
                made = framed_targets(sample, matrix, run.size)
                yield Heads(np.concatenate([_logit(made.board_heat), made.board_offsets]),
                            np.concatenate([_logit(made.entry_heat[None]), made.entry_offsets]))

        with tempfile.TemporaryDirectory() as folder, mock.patch.object(locate_module, "_logits", heads):
            photo = Path(folder, "p.jpg")
            board_image(first_camera).save(photo)
            run = Inference(torch.nn.Identity(), "cpu", SIZE, workers=0)
            [first], [second] = passes(run, [photo])
            [located] = locate(run, [photo])
        np.testing.assert_allclose(project(invert(first.to_board), [(0.0, 0.0), (100.0, 0.0)]),
                                   project(first_camera, [(0.0, 0.0), (100.0, 0.0)]), atol=0.05)
        np.testing.assert_allclose(project(invert(second.to_board), [(0.0, 0.0), (100.0, 0.0)]),
                                   project(second_camera, [(0.0, 0.0), (100.0, 0.0)]), atol=0.05)
        np.testing.assert_array_equal(located.to_board, second.to_board)


def sample_on(to_photo) -> Sample:
    pixels = project(to_photo, [p.mm for p in CALIBRATION_POINTS])
    return Sample(Path("unread.jpg"), tuple((c, float(x), float(y), 1.0) for c, (x, y) in enumerate(pixels)), ())


if __name__ == "__main__":
    unittest.main()
