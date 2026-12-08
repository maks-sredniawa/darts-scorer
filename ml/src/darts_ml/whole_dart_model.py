from __future__ import annotations

from typing import NamedTuple

import torch
from torch import nn

from .model import _ENTRY_WIDTH, _WIDTH, ENTRY_STRIDE, PRIOR_LOGIT, KeypointNet, load_matching

HEAT = 0
OFFSETS = slice(1, 3)
REAR = slice(3, 5)
BOX = slice(5, 9)
VISIBLE = 9
DART_CHANNELS = 10
_BOX_BIAS = 0.5
_VISIBLE_BIAS = 2.0


class DartHeads(NamedTuple):
    """dart, at the Entry stride: the Entry heatmap, its two offsets, the vector to the Rear point, the box as
    distances left, top, right and bottom of the Entry point, and whether the Rear point is in the frame; all
    logits, the box before its softplus. rear: the Rear-point heatmap, at BOARD_STRIDE."""
    dart: torch.Tensor
    rear: torch.Tensor


class WholeDartNet(KeypointNet):
    """KeypointNet's backbone, FPN and Entry path under their own names, so a keypoint run's weights load into
    them, with the whole-dart outputs in place of its two."""

    def __init__(self) -> None:
        super().__init__(ENTRY_STRIDE)
        del self.out, self.entry_out
        self.dart_out = nn.Conv2d(_ENTRY_WIDTH, DART_CHANNELS, 1)
        self.rear_out = nn.Conv2d(_WIDTH, 1, 1)
        with torch.no_grad():
            self.dart_out.bias.zero_()
            self.dart_out.bias[HEAT] = PRIOR_LOGIT
            self.dart_out.bias[BOX] = _BOX_BIAS
            self.dart_out.bias[VISIBLE] = _VISIBLE_BIAS
            self.rear_out.bias.fill_(PRIOR_LOGIT)

    def forward(self, image: torch.Tensor) -> DartHeads:
        features, fine = self.features(image)
        return DartHeads(self.dart_out(self.entry_features(features, fine)), self.rear_out(features))


def from_keypoint_run(state: dict[str, torch.Tensor]) -> tuple[WholeDartNet, list[str]]:
    """The model started from a keypoint run's weights, and the names of the parameters left fresh."""
    model = WholeDartNet()
    return model, load_matching(model, state)
