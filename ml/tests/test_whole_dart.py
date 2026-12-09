import json
import math
import tempfile
import unittest
from pathlib import Path

import numpy as np
import torch

from darts_ml import DartsMlError
from darts_ml.model import KeypointNet
from darts_ml.whole_dart_data import (ENTRY_STRIDE, MOUNT, NEGATIVE_WEIGHT, REAR_STRIDE, UNIT_PX, Dart, Photo, Targets,
                                      WholeDartDataset, _onto, alone, close_pairs, donors, frame, framed_targets,
                                      group_of, paste, photos, placement, sampling_weights, targets)
from darts_ml.whole_dart_decode import Found, decode, suppressed
from darts_ml.whole_dart_metrics import Tally, read
from darts_ml.whole_dart_model import BOX, DART_CHANNELS, HEAT, OFFSETS, REAR, VISIBLE, DartHeads, from_keypoint_run
from darts_ml.whole_dart_train import loss_terms, total
from synthetic import TemporaryData, camera

SIZE = 128
CONFIDENT = 12.0


def dart(entry, rear, **more) -> Dart:
    xs, ys = sorted([entry[0], rear[0]]), sorted([entry[1], rear[1]])
    return Dart(tuple(entry), tuple(rear), (xs[0] - 4, ys[0] - 4, xs[1] + 4, ys[1] + 4), **more)


def logits_of(made: Targets) -> DartHeads:
    """The logits a perfect model gives for these targets."""
    def logit(heat):
        clipped = np.clip(heat, 1e-6, 1 - 1e-6)
        return np.log(clipped / (1 - clipped))

    cells = made.entry_heat.shape[0]
    out = np.zeros((DART_CHANNELS, cells, cells), dtype=np.float32)
    out[HEAT] = logit(made.entry_heat)
    for row in np.nonzero(made.weights[:, 0])[0]:
        iy, ix = made.cells[row]
        out[OFFSETS, iy, ix] = made.offsets[row]
        out[REAR, iy, ix] = made.rear[row]
        out[BOX, iy, ix] = np.log(np.expm1(np.maximum(made.box[row], 1e-3)))
        out[VISIBLE, iy, ix] = CONFIDENT if made.visible[row] else -CONFIDENT
    return DartHeads(out, logit(made.rear_heat)[None])


def batched(made: Targets, heads: DartHeads) -> tuple[DartHeads, Targets]:
    return (DartHeads(*(torch.from_numpy(h)[None] for h in heads)),
            Targets(*(torch.from_numpy(np.asarray(t))[None] for t in made)))


class ManifestFenceTest(unittest.TestCase):
    def setUp(self):
        self.td = TemporaryData()
        self.addCleanup(self.td.cleanup)
        self.td.data.whole_dart_manifest().parent.mkdir(parents=True)
        self.td.data.whole_dart_boards().write_text(json.dumps({"photos": {}}), encoding="utf-8")
        (self.td.data.phone_captures() / "2026-11-23").mkdir(parents=True)

    def manifest(self, *files):
        records = [{"id": f, "file": f, "source": MOUNT, "split": "train", "darts": [], "ignore": []} for f in files]
        self.td.data.whole_dart_manifest().write_text(json.dumps({"photos": records}), encoding="utf-8")

    def batches(self, text):
        self.td.data.training_batches().write_text(text, encoding="utf-8")

    def test_a_marked_visit_from_a_listed_day_trains_beside_photos_from_elsewhere(self):
        self.batches('phone_captures = ["2026-11-23"]\n')
        self.manifest("phone-captures/2026-11-23/a.jpg", "deepdarts/x.jpg")
        self.assertEqual([p.id for p in photos(self.td.data)], ["phone-captures/2026-11-23/a.jpg", "deepdarts/x.jpg"])

    def test_a_marked_visit_from_an_unlisted_day_is_refused_by_name(self):
        self.batches('phone_captures = ["2026-11-23"]\n')
        self.manifest("phone-captures/2026-11-23/a.jpg", "phone-captures/2026-11-20/b.jpg",
                      "phone-captures/2026-11-22/c.jpg")
        with self.assertRaises(DartsMlError) as refused:
            photos(self.td.data, "val")
        self.assertIn("2 marked Visits", str(refused.exception))
        self.assertIn("phone-captures/2026-11-20/b.jpg\nphone-captures/2026-11-22/c.jpg", str(refused.exception))
        self.assertNotIn("2026-11-23/a.jpg", str(refused.exception))

    def test_with_no_list_every_marked_visit_is_refused(self):
        self.manifest("phone-captures/2026-11-23/a.jpg")
        with self.assertRaises(DartsMlError):
            photos(self.td.data)

    def test_a_list_that_is_not_day_names_is_refused(self):
        self.manifest("deepdarts/x.jpg")
        for text in ("phone_captures = [", 'phone_captures = "2026-11-23"\n', 'phone_captures = ["../photos"]\n',
                     "", 'phone_capture = ["2026-11-23"]\n', 'phone_captures = ["2026-12-9"]\n',
                     'phone_captures = ["."]\n', 'phone_captures = [".."]\n', 'phone_captures = [""]\n',
                     'phone_captures = ["2026-11-23\\\\x"]\n'):
            self.batches(text)
            with self.subTest(text=text), self.assertRaises(DartsMlError):
                photos(self.td.data)

    def test_an_empty_list_written_out_trains_no_marked_visit(self):
        self.batches("phone_captures = []\n")
        self.manifest("deepdarts/x.jpg")
        self.assertEqual([p.id for p in photos(self.td.data)], ["deepdarts/x.jpg"])


class TargetsTest(unittest.TestCase):
    def test_a_dart_is_one_peak_on_each_map_and_one_row(self):
        made = targets([dart((41.0, 62.6), (90.0, 30.0))], SIZE)
        self.assertEqual(1.0, made.entry_heat[31, 20])
        self.assertEqual(1, int((made.entry_heat == 1).sum()))
        self.assertEqual(1.0, made.rear_heat[7, 22])
        self.assertEqual([31, 20], made.cells[0].tolist())
        np.testing.assert_allclose(made.offsets[0], [0.5, 0.3], atol=1e-5)
        np.testing.assert_allclose(made.rear[0] * UNIT_PX, [49.0, -32.6], atol=1e-4)
        np.testing.assert_allclose(made.box[0] * UNIT_PX, [4.0, 36.6, 53.0, 4.0], atol=1e-4)
        self.assertEqual(1.0, made.visible[0])
        self.assertEqual([1, 1, 1, 1], made.weights[0].tolist())
        self.assertEqual(0, made.weights[1:].sum())

    def test_a_rear_point_outside_the_frame_is_not_visible_and_has_no_peak_but_keeps_its_vector(self):
        made = targets([dart((40.0, 20.0), (60.0, -30.0))], SIZE)
        self.assertEqual(0.0, made.visible[0])
        self.assertEqual(0.0, made.rear_heat.max())
        np.testing.assert_allclose(made.rear[0] * UNIT_PX, [20.0, -50.0], atol=1e-4)

    def test_a_cut_flight_teaches_no_rear_point_and_reads_not_visible(self):
        made = targets([dart((40.0, 60.0), (60.0, 2.0), weights=(1.0, 1.0, 0.0, 0.0), rear_cut=True)], SIZE)
        self.assertEqual(0.0, made.rear_heat.max())
        self.assertEqual(0.0, made.visible[0])
        self.assertEqual([1, 1, 0, 0], made.weights[0].tolist())

    def test_a_dart_whose_entry_point_is_outside_the_frame_keeps_only_its_rear_peak(self):
        made = targets([dart((-10.0, 60.0), (50.0, 40.0))], SIZE)
        self.assertEqual(0.0, made.entry_heat.max())
        self.assertEqual(0.0, made.weights.sum())
        self.assertEqual(1.0, made.rear_heat[10, 12])

    def test_an_unsure_darts_cell_carries_its_weight(self):
        made = targets([dart((40.0, 60.0), (80.0, 40.0), weights=(0.5, 0.0, 0.5, 0.25))], SIZE)
        self.assertEqual(0.5, made.entry_weight[30, 20])
        self.assertEqual(0.25, made.rear_weight[10, 20])

    def test_hidden_darts_and_ignored_boxes_are_taught_nothing(self):
        made = targets([], SIZE, hidden=[(64.0, 64.0)], ignored=[(8.0, 8.0, 24.0, 40.0)])
        self.assertEqual(0.0, made.entry_weight[32, 32])
        self.assertEqual(1.0, made.entry_weight[32, 50])
        self.assertEqual(1.0, made.rear_weight[16, 16])
        self.assertEqual(0.0, made.entry_weight[10, 8])
        self.assertEqual(0.0, made.rear_weight[5, 4])

    def test_a_judged_negative_is_taught_background_harder_but_never_over_a_dart_or_a_mask(self):
        made = targets([dart((40.0, 60.0), (80.0, 40.0))], SIZE, ignored=[(100.0, 100.0, 110.0, 110.0)],
                       negatives=[(30.0, 50.0, 120.0, 120.0)])
        self.assertEqual(NEGATIVE_WEIGHT, made.entry_weight[40, 40])
        self.assertEqual(NEGATIVE_WEIGHT, made.rear_weight[20, 20])
        self.assertEqual(1.0, made.entry_weight[30, 20])
        self.assertEqual(0.0, made.entry_weight[52, 52])
        self.assertEqual(1.0, made.entry_weight[10, 10])

    def test_a_negative_wholly_outside_the_frame_touches_no_cell(self):
        made = targets([], SIZE, negatives=[(-60.0, -40.0, -10.0, -12.0), (200.0, 150.0, 260.0, 190.0)])
        self.assertTrue((made.entry_weight == 1.0).all())
        self.assertTrue((made.rear_weight == 1.0).all())

    def test_a_mask_wholly_outside_the_frame_touches_no_cell(self):
        made = targets([], SIZE, hidden=[(-60.0, -60.0)], ignored=[(-60.0, -40.0, -10.0, -12.0)])
        self.assertTrue((made.entry_weight == 1.0).all())
        self.assertTrue((made.rear_weight == 1.0).all())

    def test_a_negative_across_the_top_left_corner_fills_only_its_cells_inside_the_frame(self):
        made = targets([], SIZE, negatives=[(-30.0, -20.0, 6.0, 10.0)])
        expected_entry = np.ones_like(made.entry_weight)
        expected_entry[:6, :4] = NEGATIVE_WEIGHT
        expected_rear = np.ones_like(made.rear_weight)
        expected_rear[:4, :3] = NEGATIVE_WEIGHT
        np.testing.assert_array_equal(expected_entry, made.entry_weight)
        np.testing.assert_array_equal(expected_rear, made.rear_weight)

    def test_a_photo_whose_finds_the_owner_judged_is_no_longer_exempt(self):
        darts = (dart((40.0, 60.0), (80.0, 40.0)),)
        photo = Photo("p", Path("p.jpg"), "s", "train", darts)
        self.assertEqual(1.0, float(framed_targets(photo, np.eye(3), SIZE).exempt))
        judged = Photo("p", Path("p.jpg"), "s", "train", darts, negatives=((10.0, 10.0, 20.0, 20.0),), judged=True)
        made = framed_targets(judged, np.eye(3), SIZE)
        self.assertEqual(0.0, float(made.exempt))
        self.assertEqual(NEGATIVE_WEIGHT, made.entry_weight[7, 7])

    def test_the_frame_puts_the_board_at_two_thirds_of_the_input_and_jitter_never_mirrors_it(self):
        to_image = camera()
        photo = Photo("p", Path("p.jpg"), "s", "train", to_board=np.linalg.inv(to_image))
        matrix = frame(photo, (1000, 1000), 640)
        from darts_ml.augment import RING
        from darts_ml.homography import project
        ring = project(matrix @ to_image, RING)
        self.assertAlmostEqual(0.67 * 640, float(np.ptp(ring, axis=0).max()), delta=0.5)
        rng = np.random.default_rng(0)
        for _ in range(20):
            jittered = frame(photo, (1000, 1000), 640, rng)
            self.assertGreater(np.linalg.det((jittered @ to_image)[:2, :2]) * np.linalg.det(to_image[:2, :2]), 0)
            centre = project(jittered @ to_image, [(0.0, 0.0)])[0]
            self.assertTrue((np.abs(centre - 320) < 80).all())


class SamplingTest(unittest.TestCase):
    def test_the_mount_and_empty_boards_each_get_a_fifth_and_a_small_set_less_than_a_large_one(self):
        def photos_of(source, count, darts=(dart((10.0, 10.0), (60.0, 10.0)),)):
            return [Photo(f"{source}/{i}", Path("p.jpg"), source, "train", darts) for i in range(count)]

        photos = photos_of(MOUNT, 4) + photos_of("empties", 10, ()) + photos_of("large", 400) + photos_of("small", 4)
        weights = sampling_weights(photos)
        self.assertAlmostEqual(1.0, sum(weights))
        self.assertAlmostEqual(0.2, sum(weights[:4]))
        self.assertAlmostEqual(0.2, sum(weights[4:14]))
        self.assertAlmostEqual(10.0, sum(weights[14:414]) / sum(weights[414:]))

    def test_photos_holding_a_judged_negative_get_a_tenth_and_the_mounts_stay_the_mounts(self):
        def photo(source, negatives=(), darts=(dart((10.0, 10.0), (60.0, 10.0)),)):
            return Photo("p", Path("p.jpg"), source, "train", darts, negatives=negatives)

        box = ((1.0, 1.0, 9.0, 9.0),)
        photos = [photo(MOUNT, box), photo("large", box), photo("empties", box, ()), photo("empties", darts=())] + \
                 [photo("large") for _ in range(50)]
        self.assertEqual([MOUNT, "negatives", "negatives", "empty"], [group_of(p) for p in photos[:4]])
        weights = sampling_weights(photos)
        self.assertAlmostEqual(0.2, weights[0])
        self.assertAlmostEqual(0.1, weights[1] + weights[2])
        self.assertAlmostEqual(0.2, weights[3])

    def test_a_few_photos_holding_a_negative_get_three_times_their_natural_share_not_a_tenth(self):
        box = ((1.0, 1.0, 9.0, 9.0),)
        darts = (dart((10.0, 10.0), (60.0, 10.0)),)
        photos = [Photo("p", Path("p.jpg"), "large", "train", darts, negatives=box) for _ in range(2)] + \
                 [Photo("p", Path("p.jpg"), "large", "train", darts) for _ in range(498)]
        self.assertAlmostEqual(3 * 2 / 500, sum(sampling_weights(photos)[:2]))

    def test_a_photo_with_a_close_pair_is_drawn_three_times_as_often(self):
        pair = (dart((10.0, 10.0), (60.0, 10.0)), dart((14.0, 12.0), (60.0, 40.0)))
        apart = (dart((10.0, 10.0), (60.0, 10.0)), dart((10.0, 90.0), (60.0, 90.0)))
        self.assertEqual([(1, 0)], close_pairs(pair))
        self.assertEqual([], close_pairs(apart))
        weights = sampling_weights([Photo("a", Path("a"), "s", "train", pair), Photo("b", Path("b"), "s", "train", apart)])
        self.assertAlmostEqual(3.0, weights[0] / weights[1])


class CopyPasteTest(unittest.TestCase):
    def setUp(self):
        from PIL import Image, ImageDraw
        self.donor = Image.new("RGB", (SIZE, SIZE), (40, 40, 40))
        ImageDraw.Draw(self.donor).line([(20, 100), (100, 100)], fill=(255, 0, 0), width=5)
        self.donor_dart = dart((20.0, 100.0), (100.0, 100.0))
        self.target = Image.new("RGB", (SIZE, SIZE), (200, 200, 200))
        self.darts = [dart((60.0, 60.0), (60.0, 0.0)), dart((90.0, 70.0), (95.0, 10.0))]

    def test_a_pasted_dart_lies_beside_a_real_one_pointing_its_way_and_covers_no_point(self):
        from darts_ml.whole_dart_data import PASTE_NEAR_PX, PASTE_TURN_DEG
        rng = np.random.default_rng(1)
        placed = 0
        for _ in range(50):
            result = paste(self.target, self.darts, self.donor, self.donor_dart, rng)
            if result is None:
                continue
            image, new = result
            placed += 1
            anchor = min(self.darts, key=lambda d: math.dist(d.entry, new.entry))
            self.assertLessEqual(math.dist(anchor.entry, new.entry), max(PASTE_NEAR_PX + 1, 0.25 * anchor.length) + 1e-6)
            self.assertTrue(all(math.dist(d.entry, new.entry) >= PASTE_NEAR_PX for d in self.darts))
            turn = abs(math.degrees(math.atan2(new.rear[1] - new.entry[1], new.rear[0] - new.entry[0]) -
                                    math.atan2(anchor.rear[1] - anchor.entry[1], anchor.rear[0] - anchor.entry[0])))
            self.assertLessEqual(min(turn, 360 - turn), PASTE_TURN_DEG + 1e-6)
            for d in self.darts:
                self.assertGreaterEqual(min(image.getpixel((int(d.entry[0]), int(d.entry[1])))), 195)
            x0, y0, x1, y1 = new.box
            self.assertTrue(x0 <= new.entry[0] <= x1 and y0 <= new.entry[1] <= y1)
            self.assertGreater(np.asarray(image, dtype=float).std(axis=2).max(), 0)
        self.assertGreater(placed, 25)

    def test_the_donor_dart_lands_on_the_pasted_line(self):
        rng = np.random.default_rng(3)
        image, new = next(r for r in (paste(self.target, self.darts, self.donor, self.donor_dart, rng) for _ in range(20)) if r)
        middle = ((new.entry[0] + new.rear[0]) / 2, (new.entry[1] + new.rear[1]) / 2)
        r, g, b = image.getpixel((round(middle[0]), round(middle[1])))
        self.assertGreater(r, 150)
        self.assertLess(g, 120)

    def test_a_pasted_darts_box_is_the_donors_labelled_box_carried_across(self):
        donor_dart = Dart((20.0, 100.0), (100.0, 100.0), (15.0, 92.0, 104.0, 108.0))
        rng = np.random.default_rng(5)
        checked = 0
        for _ in range(20):
            result = paste(self.target, self.darts, self.donor, donor_dart, rng)
            if result is None:
                continue
            _, new = result
            scale = new.length / donor_dart.length
            ux, uy = (new.rear[0] - new.entry[0]) / new.length, (new.rear[1] - new.entry[1]) / new.length
            corners = [(new.entry[0] + scale * ((x - 20) * ux - (y - 100) * uy),
                        new.entry[1] + scale * ((x - 20) * uy + (y - 100) * ux)) for x in (15, 104) for y in (92, 108)]
            np.testing.assert_allclose(new.box, [*np.min(corners, axis=0), *np.max(corners, axis=0)], atol=1e-6)
            checked += 1
        self.assertGreater(checked, 10)

    def test_a_known_placement_carries_the_box_corners_to_known_places(self):
        source = Dart((20.0, 100.0), (100.0, 100.0), (15.0, 92.0, 104.0, 108.0))
        target = Dart((60.0, 60.0), (60.0, 20.0), (0, 0, 0, 0))
        np.testing.assert_allclose(source.moved(placement(source, target)).box, (56.0, 18.0, 64.0, 62.5), atol=1e-9)

    def test_the_forward_placement_and_pils_inverse_undo_each_other(self):
        source = Dart((20.0, 100.0), (100.0, 70.0), (0, 0, 0, 0))
        target = Dart((61.5, 40.0), (30.0, 5.0), (0, 0, 0, 0))
        a, b, c, d, e, f = _onto(source, target)
        forward = placement(source, target)
        for x, y in [(0.0, 0.0), (20.0, 100.0), (100.0, 70.0), (-13.0, 47.5), (127.0, 3.0)]:
            tx, ty, _ = forward @ (x, y, 1.0)
            np.testing.assert_allclose((a * tx + b * ty + c, d * tx + e * ty + f), (x, y), atol=1e-9)

    def test_a_pasted_dart_adds_its_own_row_to_the_framed_targets(self):
        photo = Photo("a", Path("a"), "s", "train", (dart((40.0, 40.0), (40.0, 4.0)),))
        pasted = Dart((81.0, 61.0), (90.0, 20.0), (74.0, 16.0, 96.0, 66.0))
        alone_made = framed_targets(photo, np.eye(3), SIZE)
        made = framed_targets(photo, np.eye(3), SIZE, (pasted,))
        self.assertEqual(1, int(np.count_nonzero(alone_made.weights.any(axis=1))))
        self.assertEqual(2, int(np.count_nonzero(made.weights.any(axis=1))))
        self.assertEqual(1.0, made.entry_heat[30, 40])
        self.assertEqual([30, 40], made.cells[1].tolist())
        np.testing.assert_allclose(made.box[1] * UNIT_PX, [7.0, 45.0, 15.0, 5.0], atol=1e-4)

    def test_a_donor_dart_whose_band_covers_another_darts_point_is_never_pasted(self):
        from PIL import Image
        shrink = 340 / (0.67 * SIZE)
        covering = dart((-24.0, 40.0), (-24.0, -10.0))
        clear = dart((-18.0, 0.0), (-18.0, -50.0))
        with tempfile.TemporaryDirectory() as folder:
            path = Path(folder) / "donor.png"
            Image.new("RGB", (SIZE, SIZE), (40, 40, 40)).save(path)
            donor = Photo("d", path, "s", "train", (covering, clear), to_board=np.diag([shrink, shrink, 1.0]))
            framed = [d.moved(frame(donor, (SIZE, SIZE), SIZE)) for d in donor.darts]
            np.testing.assert_allclose(framed[0].entry, (40.0, 104.0), atol=1.0)
            self.assertFalse(alone(framed, 0, SIZE))
            self.assertTrue(alone(framed, 1, SIZE))
            target = Photo("t", path, "s", "train", tuple(self.darts))
            rng = np.random.default_rng(2)
            never = WholeDartDataset([target], SIZE, True, [(donor, 0)], 1.0)
            self.assertTrue(all(never._pasted(self.target, target, np.eye(3), rng)[1] == () for _ in range(10)))
            always = WholeDartDataset([target], SIZE, True, [(donor, 1)], 1.0)
            self.assertTrue(any(always._pasted(self.target, target, np.eye(3), rng)[1] for _ in range(10)))

    def test_only_fully_weighted_darts_with_their_flight_are_donors(self):
        good = dart((10.0, 10.0), (60.0, 10.0))
        unsure = dart((10.0, 20.0), (60.0, 20.0), weights=(0.5, 0.0, 0.5, 0.25))
        cut = dart((10.0, 30.0), (60.0, 30.0), weights=(1.0, 1.0, 0.0, 0.0), rear_cut=True)
        board = Photo("a", Path("a"), "s", "train", (good, unsure, cut), to_board=np.eye(3))
        no_board = Photo("b", Path("b"), "s", "train", (good,))
        self.assertEqual([(board, 0)], donors([board, no_board]))


class DecodeTest(unittest.TestCase):
    def test_darts_come_back_from_their_targets(self):
        known = [dart((41.0, 62.6), (90.0, 30.0)), dart((100.3, 100.9), (30.0, 110.0))]
        found = decode(logits_of(targets(known, SIZE)))
        self.assertEqual(2, len(found))
        for want in known:
            got = min(found, key=lambda f: math.dist(f.entry, want.entry))
            np.testing.assert_allclose(got.entry, want.entry, atol=0.05)
            np.testing.assert_allclose(got.rear, want.rear, atol=0.05)
            np.testing.assert_allclose(got.box, want.box, atol=0.05)
            self.assertGreater(got.confidence, 0.99)
            self.assertGreater(got.rear_visible, 0.99)

    def test_a_find_is_scored_on_its_entry_heat_and_the_rear_heat_is_only_recorded(self):
        made = targets([dart((41.0, 62.0), (90.0, 30.0))], SIZE)
        found = decode(logits_of(made._replace(rear_heat=np.zeros_like(made.rear_heat))))
        self.assertEqual(1, len(found))
        self.assertEqual(found[0].entry_heat, found[0].confidence)
        self.assertLess(found[0].rear_heat, 0.01)

    def test_an_entry_peak_under_the_threshold_is_not_a_dart(self):
        made = targets([dart((41.0, 62.0), (90.0, 30.0))], SIZE)
        heads = logits_of(made)
        low = np.clip(made.entry_heat * 0.27, 1e-6, 1 - 1e-6)
        heads.dart[0] = np.log(low / (1 - low))
        self.assertEqual((), decode(heads, threshold=0.3))
        self.assertEqual(1, len(decode(heads, threshold=0.2)))

    def test_a_dart_pointing_out_of_the_frame_has_no_rear_heat(self):
        found = decode(logits_of(targets([dart((40.0, 20.0), (60.0, -30.0))], SIZE)))
        self.assertEqual(1, len(found))
        self.assertIsNone(found[0].rear_heat)
        self.assertLess(found[0].rear_visible, 0.01)

    def test_a_dart_with_a_cut_flight_inside_the_frame_is_still_found(self):
        cut = dart((40.0, 60.0), (60.0, 2.0), weights=(1.0, 1.0, 0.0, 0.0), rear_cut=True)
        found = decode(logits_of(targets([cut], SIZE)))
        self.assertEqual(1, len(found))
        np.testing.assert_allclose(found[0].entry, cut.entry, atol=0.05)
        self.assertGreater(found[0].confidence, 0.99)
        self.assertLess(found[0].rear_heat, 0.01)
        self.assertLess(found[0].rear_visible, 0.01)

    def test_touching_entry_points_with_flights_apart_stay_two_darts(self):
        found = decode(logits_of(targets([dart((40.0, 60.0), (90.0, 30.0)), dart((44.0, 60.0), (90.0, 80.0))], SIZE)))
        self.assertEqual(2, len(found))

    def test_two_finds_with_both_ends_close_are_one_dart_and_the_more_confident_stays(self):
        def found(entry, rear, confidence):
            return Found(entry, rear, (0, 0, 1, 1), confidence, confidence, 1.0, 1.0)

        kept = suppressed([found((40.0, 60.0), (140.0, 60.0), 0.6), found((44.0, 61.0), (143.0, 62.0), 0.9),
                           found((44.0, 61.0), (140.0, 100.0), 0.5)])
        self.assertEqual([0.9, 0.5], [f.confidence for f in kept])


class LossTest(unittest.TestCase):
    def test_a_perfect_model_loses_next_to_nothing_on_the_per_dart_terms(self):
        made = targets([dart((41.0, 62.6), (90.0, 30.0)), dart((100.3, 100.9), (30.0, 110.0))], SIZE)
        terms = loss_terms(*batched(made, logits_of(made)))
        for name in ("offsets", "rear", "visible"):
            self.assertLess(float(terms[name]), 1e-4, name)
        self.assertLess(float(terms["box"]), 1e-3)

    def test_a_confident_unlabelled_find_costs_nothing_where_labels_may_miss_a_dart_and_is_punished_on_an_empty_board(self):
        labelled = targets([dart((41.0, 62.0), (90.0, 30.0))], SIZE)
        clean = logits_of(labelled)
        invented = DartHeads(clean.dart.copy(), clean.rear.copy())
        invented.dart[HEAT, 50, 50] = CONFIDENT
        invented.rear[0, 28, 28] = CONFIDENT
        for name in ("entry_heat", "rear_heat"):
            self.assertAlmostEqual(float(loss_terms(*batched(labelled, clean))[name]),
                                   float(loss_terms(*batched(labelled, invented))[name]), places=6)
        empty = targets([], SIZE, exempt=False)
        quiet = logits_of(empty)
        loud = DartHeads(quiet.dart.copy(), quiet.rear.copy())
        loud.dart[HEAT, 50, 50] = CONFIDENT
        self.assertGreater(float(loss_terms(*batched(empty, loud))["entry_heat"]),
                           float(loss_terms(*batched(empty, quiet))["entry_heat"]) + 1.0)

    def test_a_masked_term_ignores_its_output(self):
        made = targets([dart((40.0, 60.0), (60.0, 2.0), weights=(1.0, 1.0, 0.0, 0.0), rear_cut=True)], SIZE)
        heads = logits_of(made)
        heads.dart[REAR] += 3.0
        heads.dart[BOX] += 3.0
        terms = loss_terms(*batched(made, heads))
        self.assertEqual(0.0, float(terms["rear"]))
        self.assertEqual(0.0, float(terms["box"]))

    def test_a_weight_in_an_ignored_region_is_not_taught_background(self):
        made = targets([], SIZE, ignored=[(90.0, 90.0, 110.0, 110.0)], exempt=False)
        heads = logits_of(made)
        heads.dart[HEAT, 50, 50] = CONFIDENT
        self.assertLess(float(loss_terms(*batched(made, heads))["entry_heat"]), 1e-3)


class ModelTest(unittest.TestCase):
    def test_a_keypoint_runs_weights_fill_everything_but_the_two_output_convs(self):
        torch.manual_seed(0)
        shipped = KeypointNet()
        model, fresh = from_keypoint_run(shipped.state_dict())
        self.assertEqual(["dart_out.bias", "dart_out.weight", "rear_out.bias", "rear_out.weight"], fresh)
        torch.testing.assert_close(model.state_dict()["entry_smooth.0.weight"], shipped.state_dict()["entry_smooth.0.weight"])
        self.assertFalse(any(name.startswith(("out.", "entry_out.")) for name in model.state_dict()))

    def test_the_heads_sit_at_the_entry_and_rear_strides(self):
        from darts_ml.whole_dart_model import WholeDartNet
        model = WholeDartNet().eval()
        with torch.no_grad():
            heads = model(torch.zeros(1, 3, SIZE, SIZE))
        self.assertEqual((1, DART_CHANNELS, SIZE // ENTRY_STRIDE, SIZE // ENTRY_STRIDE), tuple(heads.dart.shape))
        self.assertEqual((1, 1, SIZE // REAR_STRIDE, SIZE // REAR_STRIDE), tuple(heads.rear.shape))

    def test_a_training_step_lowers_the_loss(self):
        from darts_ml.whole_dart_model import WholeDartNet
        torch.manual_seed(0)
        model = WholeDartNet().train()
        made = targets([dart((41.0, 62.6), (90.0, 30.0))], SIZE)
        target = Targets(*(torch.from_numpy(np.asarray(t))[None].repeat(2, *[1] * np.asarray(t).ndim) for t in made))
        image = torch.randn(2, 3, SIZE, SIZE)
        optimiser = torch.optim.AdamW(model.parameters(), lr=1e-3)
        seen = []
        for _ in range(8):
            loss = total(loss_terms(model(image), target))
            optimiser.zero_grad()
            loss.backward()
            optimiser.step()
            seen.append(float(loss.detach()))
        self.assertTrue(all(math.isfinite(v) for v in seen))
        self.assertLess(seen[-1], seen[0])


class MetricsTest(unittest.TestCase):
    def setUp(self):
        self.to_image = camera()
        self.matrix = np.eye(3)

    def photo(self, darts, **more) -> Photo:
        return Photo("p", Path("p.jpg"), "s", "val", tuple(darts), to_board=np.linalg.inv(self.to_image), **more)

    def find(self, entry, rear, confidence=0.9) -> Found:
        return Found(tuple(entry), tuple(rear), (0, 0, 1, 1), confidence, confidence, 1.0, 1.0)

    def test_matched_split_swapped_and_extra_finds_are_told_apart(self):
        from darts_ml.homography import project
        a, b, split, far = project(self.to_image, [(0.0, 0.0), (60.0, 0.0), (0.0, 4.0), (-120.0, 80.0)])
        rear_a, rear_b = a + (0, -150), b + (0, -150)
        photo = self.photo([dart(a, rear_a), dart(b, rear_b)])
        found = (self.find(a + (1, 0), rear_a), self.find(split, rear_a), self.find(rear_b + (2, 2), b),
                 self.find(far, far + (0, -100)))
        reading = read(photo, self.matrix, found)
        self.assertEqual({0: 0}, reading.matched)
        self.assertEqual(((1,), (2,), (3,)), (reading.split, reading.swapped, reading.extra))
        tally = Tally()
        tally.add(photo, found, reading)
        self.assertEqual((2, 4, 1), (tally.labels, tally.found, tally.matched))
        self.assertEqual(0.5, tally.recall)
        self.assertEqual(0.25, tally.precision)
        self.assertEqual(0, tally.exact_count)
        self.assertEqual(1, len(tally.rear_error))

    def test_a_close_pair_counts_as_found_only_when_both_are(self):
        from darts_ml.homography import project
        a, b = project(self.to_image, [(0.0, 0.0), (14.0, 0.0)])
        photo = self.photo([dart(a, a + (0, -150)), dart(b, b + (40, -150))])
        both = (self.find(a, a + (0, -150)), self.find(b, b + (40, -150)))
        tally = Tally()
        tally.add(photo, both, read(photo, self.matrix, both))
        tally.add(photo, both[:1], read(photo, self.matrix, both[:1]))
        self.assertEqual((2, 1, 1), (tally.pairs, tally.pairs_found, tally.exact_count))

    def test_finds_on_an_empty_board_are_counted_and_a_find_on_a_hidden_dart_is_not(self):
        empty = self.photo([])
        found = (self.find((300.0, 300.0), (300.0, 150.0)),)
        tally = Tally()
        tally.add(empty, found, read(empty, self.matrix, found))
        self.assertEqual((1, 1, 0.0), (tally.empty_photos, tally.empty_finds, tally.precision))
        hidden = self.photo([], hidden=((300.0, 300.0),))
        masked = Tally()
        masked.add(hidden, found, read(hidden, self.matrix, found))
        self.assertEqual((0, 0, 1), (masked.found, masked.empty_photos, masked.exact_count))

    def test_a_photo_with_no_board_is_not_read(self):
        photo = Photo("p", Path("p.jpg"), "s", "val")
        tally = Tally()
        tally.add(photo, (), read(photo, self.matrix, ()))
        self.assertEqual((0, 1), (tally.photos, tally.unread))


if __name__ == "__main__":
    unittest.main()
