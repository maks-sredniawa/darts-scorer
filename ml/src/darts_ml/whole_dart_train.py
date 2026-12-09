"""Run 1 of the whole-dart model ($DARTS_DATA/plans/2026-11-23-whole-dart-model-loss-review.md, Run-1 design)."""

from __future__ import annotations

import dataclasses
import datetime as dt
import json
import sys
import time
from dataclasses import asdict, dataclass
from pathlib import Path

import numpy as np
import torch
from torch.nn import functional as F
from torchvision.ops import generalized_box_iou_loss

from . import DartsMlError
from .augment import warp
from .decode import CONFIDENT, EntryRule
from .evaluate import PredictedEntry
from .homography import invert, project
from .images import open_srgb
from .locate import Located, Speed, refiltered
from .paths import DataDir, run_config
from .train import _focal, _rate, _save_weights, _state, commit, resolve_device, run_folder, use_tuned_kernels
from .training_data import normalise
from .whole_dart_data import (BOX as BOX_WEIGHT, ENTRY as ENTRY_WEIGHT, MOUNT, OBJ as OBJ_WEIGHT, REAR as REAR_WEIGHT,
                              COPY_PASTE, UNIT_PX, Photo, Targets, WholeDartDataset, donors, frame, group_of, photos,
                              sampling_weights)
from .whole_dart_decode import THRESHOLD, Found, decode
from .whole_dart_metrics import Tally, read
from .whole_dart_model import BOX, HEAT, OFFSETS, REAR, VISIBLE, DartHeads, WholeDartNet, from_keypoint_run

SHIPPED_RUN = "2026-11-19-darts-640-s2-ring-ext"
RANDOM = "none"
KIND = "whole-dart"
LOSS_WEIGHTS = {"entry_heat": 1.0, "offsets": 2.0, "box": 1.0, "rear": 0.5, "visible": 0.25, "rear_heat": 0.5}
EXEMPT_ABOVE = 0.5
REAR_BETA = 0.1


def loss_terms(heads: DartHeads, target: Targets) -> dict[str, torch.Tensor]:
    dart = heads.dart.float()
    exempt = target.exempt.bool()[:, None, None]
    terms = {"entry_heat": _heat_loss(dart[:, HEAT], target.entry_heat, target.entry_weight, exempt),
             "rear_heat": _heat_loss(heads.rear.float()[:, 0], target.rear_heat, target.rear_weight, exempt)}
    batch = torch.arange(dart.shape[0], device=dart.device)[:, None]
    at = dart[batch, :, target.cells[..., 0], target.cells[..., 1]]
    weights = target.weights
    terms["offsets"] = _weighted(F.l1_loss(at[..., OFFSETS], target.offsets, reduction="none").sum(-1),
                                 weights[..., ENTRY_WEIGHT])
    per_length = (UNIT_PX / target.length)[..., None]
    terms["rear"] = _weighted(F.smooth_l1_loss(at[..., REAR] * per_length, target.rear * per_length, beta=REAR_BETA,
                                               reduction="none").sum(-1), weights[..., REAR_WEIGHT])
    terms["box"] = _weighted(generalized_box_iou_loss(_corners(F.softplus(at[..., BOX])), _corners(target.box)),
                             weights[..., BOX_WEIGHT])
    terms["visible"] = _weighted(F.binary_cross_entropy_with_logits(at[..., VISIBLE], target.visible, reduction="none"),
                                 weights[..., OBJ_WEIGHT])
    return terms


def total(terms: dict[str, torch.Tensor]) -> torch.Tensor:
    return sum(LOSS_WEIGHTS[name] * term for name, term in terms.items())


def _heat_loss(logits: torch.Tensor, heat: torch.Tensor, weight: torch.Tensor, exempt: torch.Tensor) -> torch.Tensor:
    # Run 1 leaves a confident find with no label near it alone on a Photo whose labels may miss a Dart: the
    # owner reviews those finds before any is taught as background (the plan, 2026-12-08).
    unlabelled = (torch.sigmoid(logits.detach()) > EXEMPT_ABOVE) & heat.eq(0) & exempt
    positive, negative, counted = _focal(logits, heat, weight * ~unlabelled)
    return -(positive + negative) / counted.clamp(min=1)


def _weighted(error: torch.Tensor, weight: torch.Tensor) -> torch.Tensor:
    return (error * weight).sum() / weight.sum().clamp(min=1e-6)


def _corners(distances: torch.Tensor) -> torch.Tensor:
    left, top, right, bottom = distances.unbind(-1)
    return torch.stack([-left, -top, right, bottom], -1)


@dataclass(frozen=True)
class RunConfig:
    name: str
    device: str = "auto"
    epochs: int = 60
    size: int = 640
    batch: int = 16
    lr: float = 1e-3
    weight_decay: float = 1e-4
    warmup_steps: int = 300
    workers: int = 8
    seed: int = 0
    augment: bool = True
    copy_paste: float = COPY_PASTE
    bf16: bool = False
    channels_last: bool = False
    init: str = SHIPPED_RUN

    @property
    def speed(self) -> Speed:
        return Speed(self.bf16, self.channels_last)


def initial_model(data: DataDir, init: str, log) -> WholeDartNet:
    if init == RANDOM:
        print("--init none: every parameter starts fresh", file=log, flush=True)
        return WholeDartNet()
    model, fresh = from_keypoint_run(_state(data.runs() / init / "best.pt"))
    print(f"--init {init}: every parameter loaded but {len(fresh)}, which start fresh"
          + "".join(f"\n  {name}" for name in fresh), file=log, flush=True)
    return model


def load_weights(path: Path, device: str) -> WholeDartNet:
    model = WholeDartNet()
    model.load_state_dict(_state(path))
    return model.to(device)


class _Frames(torch.utils.data.Dataset):
    def __init__(self, photos: list[Photo], size: int) -> None:
        self.photos = photos
        self.size = size

    def __len__(self) -> int:
        return len(self.photos)

    def __getitem__(self, index: int) -> tuple[torch.Tensor, np.ndarray]:
        photo = self.photos[index]
        image = open_srgb(photo.path)
        matrix = frame(photo, image.size, self.size)
        return normalise(warp(image, matrix, self.size)), matrix


def found_in(model: torch.nn.Module, device: str, photos: list[Photo], config: RunConfig,
             threshold: float = THRESHOLD):
    """Each Photo with its Photo-to-input matrix and the Darts found in the input."""
    loader = torch.utils.data.DataLoader(_Frames(photos, config.size), batch_size=config.batch,
                                         num_workers=config.workers)
    was_training = model.training
    model.eval()
    index = 0
    try:
        with torch.no_grad():
            for images, matrices in loader:
                count = len(images)
                # A short last batch is a new shape, and MIOpen's fresh kernel search for one can fail (ml/README.md).
                images = torch.cat([images, images[-1:].expand(config.batch - count, *images.shape[1:])])
                with config.speed.autocast(device):
                    heads = model(images.to(device).contiguous(memory_format=config.speed.memory))
                dart, rear = (h[:count].float().cpu().numpy() for h in heads)
                for d, r, matrix in zip(dart, rear, matrices.numpy(), strict=True):
                    yield photos[index], matrix, decode(DartHeads(d, r), threshold)
                    index += 1
    finally:
        model.train(was_training)


def located_darts(model: torch.nn.Module, device: str, photos: list[Path], boards: list[Located], config: RunConfig,
                  threshold: float = THRESHOLD) -> list[Located]:
    """Each found Board with its Entry points from this model, framed on that Board as in training and kept by the
    app's rule; a Photo with no Board keeps none."""
    framed = [Photo(str(i), path, "marked", "test", to_board=board.to_board)
              for i, (path, board) in enumerate(zip(photos, boards, strict=True)) if board.found]
    located = list(boards)
    for photo, matrix, found in found_in(model, device, framed, config, threshold):
        i = int(photo.id)
        located[i] = with_darts(boards[i], matrix, found, threshold)
    return located


def with_darts(board: Located, matrix: np.ndarray, found, threshold: float = THRESHOLD) -> Located:
    """board with its Entry points replaced by found's, read through matrix (Photo to input), kept by the app's rule."""
    points = project(invert(matrix), [f.entry for f in found]) if found else []
    entries = tuple(PredictedEntry(float(x), float(y), f.confidence < CONFIDENT, f.confidence)
                    for f, (x, y) in zip(found, points, strict=True))
    return refiltered(dataclasses.replace(board, entries=entries), EntryRule(threshold=threshold))


def tallies(model: torch.nn.Module, device: str, photos: list[Photo], config: RunConfig) -> dict[str, Tally]:
    """The figures over every Photo, and over the mount's alone."""
    groups = {"all": Tally(), MOUNT: Tally()}
    for photo, matrix, found in found_in(model, device, photos, config):
        reading = read(photo, matrix, found)
        groups["all"].add(photo, found, reading)
        if photo.source == MOUNT:
            groups[MOUNT].add(photo, found, reading)
    return groups


def training_loader(training: list[Photo], config: RunConfig) -> torch.utils.data.DataLoader:
    generator = torch.Generator().manual_seed(config.seed)
    sampler = torch.utils.data.WeightedRandomSampler(sampling_weights(training), len(training), generator=generator)
    dataset = WholeDartDataset(training, config.size, config.augment, donors(training), config.copy_paste)
    return torch.utils.data.DataLoader(dataset, batch_size=config.batch,
                                       sampler=sampler, num_workers=config.workers, drop_last=True,
                                       persistent_workers=config.workers > 0)


def train(data: DataDir, config: RunConfig, today: dt.date | None = None, log=None) -> Path:
    log = log or sys.stderr
    folder = run_folder(data, config.name, today or dt.date.today())
    if folder.exists():
        raise DartsMlError(f"{folder} exists; a run is never overwritten, so give this one another --name")
    use_tuned_kernels(data)
    device, hardware = resolve_device(config.device)
    config.speed.check(device)
    torch.manual_seed(config.seed)
    training, validation = photos(data, "train"), photos(data, "val")
    loader = training_loader(training, config)
    if not len(loader):
        raise DartsMlError(f"{len(training)} training Photos make no batch of {config.batch}")
    model = initial_model(data, config.init, log).to(device, memory_format=config.speed.memory)
    optimiser = torch.optim.AdamW(model.parameters(), lr=config.lr, weight_decay=config.weight_decay)
    steps = config.epochs * len(loader)
    schedule = torch.optim.lr_scheduler.LambdaLR(optimiser, lambda step: _rate(step, config.warmup_steps, steps))

    folder.mkdir(parents=True)
    (folder / "config.json").write_text(json.dumps({
        **asdict(config), "kind": KIND, "device_used": device, "hardware": hardware, "commit": commit(),
        "torch": torch.__version__, "training_photos": len(training), "validation_photos": len(validation),
        "training_by_group": _by_group(training), "validation_by_group": _by_group(validation),
        "loss_weights": LOSS_WEIGHTS, "started": dt.datetime.now().isoformat(timespec="seconds"),
    }, indent=1), encoding="utf-8")
    best = None
    step = 0
    with (folder / "losses.jsonl").open("w", encoding="utf-8") as losses, \
         (folder / "epochs.jsonl").open("w", encoding="utf-8") as epochs:
        for epoch in range(1, config.epochs + 1):
            started = time.perf_counter()
            model.train()
            running = []
            for image, target in loader:
                target = Targets(*(t.to(device, non_blocking=True) for t in target))
                with config.speed.autocast(device):
                    heads = model(image.to(device, non_blocking=True).contiguous(memory_format=config.speed.memory))
                terms = loss_terms(heads, target)
                loss = total(terms)
                optimiser.zero_grad(set_to_none=True)
                loss.backward()
                optimiser.step()
                schedule.step()
                step += 1
                running.append(float(loss.detach()))
                losses.write(json.dumps({"step": step, "epoch": epoch, "loss": running[-1],
                                         **{name: float(term.detach()) for name, term in terms.items()},
                                         "lr": schedule.get_last_lr()[0]}) + "\n")
                if step % 50 == 0:
                    losses.flush()
                    print(f"[epoch {epoch}/{config.epochs}] step {step}/{steps} loss {running[-1]:.4f}", file=log, flush=True)
            trained = time.perf_counter() - started
            print(f"[epoch {epoch}/{config.epochs}] validating on {len(validation)} Photos ...", file=log, flush=True)
            figures = tallies(model, device, validation, config)
            key = figures["all"].key()
            chosen = best is None or key > best
            _save_weights(model, epoch, folder / "last.pt")
            if chosen:
                best = key
                _save_weights(model, epoch, folder / "best.pt")
            epochs.write(json.dumps({"epoch": epoch, "mean_loss": sum(running) / len(running), "train_seconds": trained,
                                     "validate_seconds": time.perf_counter() - started - trained, "best": chosen,
                                     "figures": {name: tally.as_dict() for name, tally in figures.items()}}) + "\n")
            epochs.flush()
            for name, tally in figures.items():
                for line in tally.lines():
                    print(f"[epoch {epoch}/{config.epochs}] {name}: {line}", file=log, flush=True)
    return folder


def _by_group(photos: list[Photo]) -> dict[str, int]:
    counts: dict[str, int] = {}
    for photo in photos:
        counts[group_of(photo)] = counts.get(group_of(photo), 0) + 1
    return dict(sorted(counts.items()))


def predict(data: DataDir, run: str, weights: str = "best", split: str = "val", device_choice: str = "auto",
            workers: int = 4, threshold: float = THRESHOLD, log=None) -> Path:
    """Every find on the split's Photos, in Photo pixels, each marked labelled or not: the unlabelled ones are
    what the owner reviews after run 1."""
    log = log or sys.stderr
    folder, saved = run_config(data, run)
    if saved.get("kind") != KIND:
        raise DartsMlError(f"{folder} is not a whole-dart run")
    use_tuned_kernels(data)
    device, _ = resolve_device(device_choice)
    config = RunConfig(saved["name"], size=saved["size"], batch=saved["batch"], workers=workers,
                       bf16=saved["bf16"] and device == "cuda", channels_last=saved["channels_last"])
    model = load_weights(folder / f"{weights}.pt", device).to(memory_format=config.speed.memory)
    chosen = photos(data, None if split == "all" else split)
    tally, records = Tally(), []
    print(f"reading {len(chosen)} Photos ...", file=log, flush=True)
    for photo, matrix, found in found_in(model, device, chosen, config, threshold):
        reading = read(photo, matrix, found)
        tally.add(photo, found, reading)
        records.append({"id": photo.id, "file": str(photo.path.relative_to(data.root)), "split": photo.split,
                        "board": photo.to_board is not None, "labels": len(photo.darts),
                        "darts": [_record(j, f, invert(matrix), reading) for j, f in enumerate(found)]})
    for line in tally.lines():
        print(line, file=log, flush=True)
    target = folder / f"whole-dart-{weights}-{split}.json"
    target.write_text(json.dumps({"run": run, "weights": weights, "split": split, "threshold": threshold,
                                  "coordinates": "original photo pixels", "commit": commit(),
                                  "figures": tally.as_dict(), "photos": records}, indent=1), encoding="utf-8")
    return target


def _record(index: int, found: Found, to_photo: np.ndarray, reading) -> dict:
    entry, rear = project(to_photo, [found.entry, found.rear])
    x0, y0, x1, y1 = found.box
    corners = project(to_photo, [(x0, y0), (x1, y0), (x1, y1), (x0, y1)])
    kind = None
    if reading is not None:
        kind = ("labelled" if index in reading.matched.values() else "masked" if index in reading.masked
                else "split" if index in reading.split else "swapped" if index in reading.swapped else "unlabelled")
    return {"tip": [round(float(v), 1) for v in entry], "back": [round(float(v), 1) for v in rear],
            "box": [round(float(v), 1) for v in (*corners.min(axis=0), *corners.max(axis=0))],
            "confidence": round(found.confidence, 4), "entry_heat": round(found.entry_heat, 4),
            "rear_heat": None if found.rear_heat is None else round(found.rear_heat, 4),
            "rear_visible": round(found.rear_visible, 4), "kind": kind}
