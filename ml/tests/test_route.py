import math
import unittest

import numpy as np

from darts_ml.homography import invert
from darts_ml.locate import Located
from darts_ml.route import FACE_ON_CUTOFF, axis_ratio, face_on, routed
from synthetic import camera

# RouteTest.kt holds the Kotlin port to the same matrix and ratio.
ANGLED_TO_PHOTO = np.array([0.6309997025196203, 0.037044944568945144, 320.00000000000006,
                            -0.21290245249846793, -0.9570240445854993, 240.00000000000003,
                            -0.0004220148143729927, 0.00011576545177795358, 1.0]).reshape(3, 3)
ANGLED_RATIO = 0.7565027663367286


def squashed(ratio: float) -> np.ndarray:
    return invert(np.array([[2.5, 0.0, 900.0], [0.0, 2.5 * ratio, 1200.0], [0.0, 0.0, 1.0]]))


class AxisRatioTest(unittest.TestCase):
    def test_a_board_seen_straight_on_reads_one(self):
        self.assertAlmostEqual(axis_ratio(invert(camera(yaw_deg=0.0, pitch_deg=0.0))), 1.0, places=12)
        self.assertAlmostEqual(axis_ratio(squashed(1.0)), 1.0, places=12)

    def test_an_angled_board_reads_its_squash(self):
        self.assertAlmostEqual(axis_ratio(invert(ANGLED_TO_PHOTO)), ANGLED_RATIO, places=12)
        self.assertLess(axis_ratio(invert(camera(yaw_deg=40.0))), axis_ratio(invert(camera(yaw_deg=20.0))))
        self.assertAlmostEqual(axis_ratio(squashed(0.5)), 0.5, places=12)

    def test_the_cut_off_itself_is_face_on(self):
        self.assertTrue(face_on(squashed(FACE_ON_CUTOFF + 1e-9)))
        self.assertFalse(face_on(squashed(FACE_ON_CUTOFF - 1e-9)))
        board = squashed(FACE_ON_CUTOFF)
        self.assertTrue(face_on(board, axis_ratio(board)))
        self.assertFalse(face_on(board, math.nextafter(axis_ratio(board), 2.0)))


class RoutedTest(unittest.TestCase):
    def test_each_photo_takes_the_pass_its_first_board_picks(self):
        first = [Located(squashed(1.0)), Located(invert(ANGLED_TO_PHOTO)), Located(None)]
        keypoint = ["keypoint 0", "keypoint 1", "keypoint 2"]
        whole = ["whole 0", "whole 1", "whole 2"]
        self.assertEqual(routed(first, keypoint, whole), ["keypoint 0", "whole 1", "whole 2"])
        self.assertEqual(routed(first, keypoint, whole, cutoff=0.5), ["keypoint 0", "keypoint 1", "whole 2"])


if __name__ == "__main__":
    unittest.main()
