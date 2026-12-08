import contextlib
import dataclasses
import importlib.util
import io
import json
import tempfile
import unittest
from pathlib import Path
from unittest import mock

import numpy as np
import torch
from PIL import Image

from darts_ml import DartsMlError
from darts_ml.cli import main
from darts_ml.evaluate import PredictedEntry
from darts_ml.export import (KEYPOINT, PARITY_MM, PARITY_PX, WHOLE_DART, Exported, Kind, dart_parity, export, parity,
                             runtime, write_record)
from darts_ml.export_format import Format, exported_path
from darts_ml.heldout import file_sha256
from darts_ml.locate import Located
from darts_ml.model import ENTRY_STRIDES, KeypointNet
from darts_ml.train import RunConfig
from darts_ml.whole_dart_data import Photo
from darts_ml.whole_dart_decode import Found
from darts_ml.whole_dart_model import HEAT, WholeDartNet
from darts_ml.whole_dart_train import KIND, RunConfig as WholeDartConfig
from synthetic import TemporaryData

SIZE = 64
WHOLE_DART_SIZE = 128
RUN = "2026-11-19-tiny"
ONNX = all(importlib.util.find_spec(m) for m in ("onnx", "onnxscript", "onnxruntime"))
LITERT = all(importlib.util.find_spec(m) for m in ("litert_torch", "ai_edge_litert"))


def _model(stride: int) -> KeypointNet:
    torch.manual_seed(stride)
    model = KeypointNet(stride)
    for module in model.modules():
        if isinstance(module, torch.nn.BatchNorm2d):
            module.running_mean.uniform_(-0.5, 0.5)
            module.running_var.uniform_(0.5, 1.5)
    return model.eval()


def _whole_dart_model(seed: int = 0) -> WholeDartNet:
    torch.manual_seed(seed)
    model = WholeDartNet()
    for module in model.modules():
        if isinstance(module, torch.nn.BatchNorm2d):
            module.running_mean.uniform_(-0.5, 0.5)
            module.running_var.uniform_(0.5, 1.5)
    return model.eval()


def _output_names(format_: Format, path: Path) -> list[str]:
    if format_ is Format.ONNX:
        import onnx
        return [o.name for o in onnx.load(str(path)).graph.output]
    from ai_edge_litert.interpreter import Interpreter
    (signature,) = Interpreter(model_path=str(path)).get_signature_list().values()
    return signature["outputs"]


class ExportTest(unittest.TestCase):
    def setUp(self):
        self.directory = tempfile.TemporaryDirectory(prefix="darts-ml-export-")
        self.folder = Path(self.directory.name)

    def tearDown(self):
        self.directory.cleanup()

    def _round_trip(self, format_: Format, tolerance: float):
        for stride in ENTRY_STRIDES:
            with self.subTest(stride=stride):
                model = _model(stride)
                path = self.folder / f"{stride}{format_.suffix}"
                exported = export(model, SIZE, format_, path)
                self.assertEqual(exported.size_bytes, path.stat().st_size)
                self.assertEqual(exported.outside, [])
                self.assertTrue(exported.operations)
                images = torch.randn(2, 3, SIZE, SIZE)
                with torch.no_grad():
                    expected = model(images)
                got = runtime(format_, path, threads=1)(images)
                for name, want, have in zip(("board", "entry"), expected, got, strict=True):
                    self.assertEqual(have.shape, want.shape, name)
                    self.assertLess(float((have - want).abs().max()), tolerance, name)

    @unittest.skipUnless(ONNX, "needs --extra export")
    def test_onnx_runtime_gives_pytorch_heads_for_both_entry_layouts_in_one_file(self):
        self._round_trip(Format.ONNX, 1e-4)
        self.assertEqual(sorted(p.name for p in self.folder.iterdir()), ["2.onnx", "4.onnx"])

    @unittest.skipUnless(LITERT, "needs --extra litert --extra export")
    def test_litert_interpreter_gives_pytorch_heads_for_both_entry_layouts(self):
        self._round_trip(Format.LITERT, 1e-4)

    def _whole_dart_round_trip(self, format_: Format, tolerance: float):
        model = _whole_dart_model()
        path = self.folder / f"whole-dart{format_.suffix}"
        exported = export(model, WHOLE_DART_SIZE, format_, path, WHOLE_DART)
        self.assertEqual(exported.outside, [])
        self.assertEqual(sorted(_output_names(format_, path)), ["dart", "rear"])
        images = torch.randn(2, 3, WHOLE_DART_SIZE, WHOLE_DART_SIZE)
        with torch.no_grad():
            expected = model(images)
        got = runtime(format_, path, threads=1, kind=WHOLE_DART)(images)
        self.assertEqual(got._fields, ("dart", "rear"))
        for name, want, have in zip(("dart", "rear"), expected, got, strict=True):
            self.assertEqual(have.shape, want.shape, name)
            self.assertLess(float((have - want).abs().max()), tolerance, name)

    @unittest.skipUnless(ONNX, "needs --extra export")
    def test_onnx_names_a_whole_dart_models_outputs_dart_and_rear_and_gives_pytorchs_heads(self):
        self._whole_dart_round_trip(Format.ONNX, 1e-4)

    @unittest.skipUnless(LITERT, "needs --extra litert --extra export")
    def test_litert_names_a_whole_dart_models_outputs_dart_and_rear_and_gives_pytorchs_heads(self):
        self._whole_dart_round_trip(Format.LITERT, 1e-4)

    @unittest.skipUnless(ONNX, "needs --extra export")
    def test_onnx_still_names_a_keypoint_models_outputs_board_and_entry(self):
        path = self.folder / "keypoint.onnx"
        export(_model(2), SIZE, Format.ONNX, path)
        self.assertEqual(_output_names(Format.ONNX, path), ["board", "entry"])

    @unittest.skipUnless(LITERT, "needs --extra litert --extra export")
    def test_litert_keeps_a_keypoint_models_outputs_unnamed_the_app_picking_each_by_its_shape(self):
        path = self.folder / "keypoint.tflite"
        export(_model(2), SIZE, Format.LITERT, path)
        self.assertEqual(sorted(_output_names(Format.LITERT, path)), ["output_0", "output_1"])

    @unittest.skipIf(importlib.util.find_spec("litert_torch"), "the LiteRT converter is installed")
    def test_litert_without_its_converter_names_its_own_venv(self):
        with self.assertRaises(DartsMlError) as raised:
            export(_model(2), SIZE, Format.LITERT, self.folder / "best.tflite")
        for part in ("conflicts with both `cpu` and `rocm`", "UV_PROJECT_ENVIRONMENT=", "--extra litert --extra export"):
            self.assertIn(part, str(raised.exception))


class ParityTest(unittest.TestCase):
    TO_BOARD = np.diag([0.5, 0.5, 1.0])

    def located(self, nudge: float = 0.0, entries=((300.0, 100.0),)) -> Located:
        return Located(self.TO_BOARD, {"a": (100.0 + nudge, 100.0), "b": (200.0, 100.0)},
                       tuple(PredictedEntry(x, y, confidence=0.9) for x, y in entries))

    def test_the_same_points_read_the_same(self):
        reading = parity([self.located()], [self.located()])
        self.assertTrue(reading.same)
        self.assertEqual((len(reading.calibration.values), len(reading.entries.values)), (2, 1))
        self.assertEqual(max(reading.calibration.values), 0.0)

    def test_a_point_moved_past_the_limit_is_counted_in_board_millimetres(self):
        reading = parity([self.located()], [self.located(nudge=4 * PARITY_MM)])
        self.assertEqual(reading.calibration.over, 1)
        self.assertAlmostEqual(max(reading.calibration.values), 2 * PARITY_MM)
        self.assertFalse(reading.same)

    def test_a_lost_dart_changes_the_visit_and_a_lost_board_is_named(self):
        reading = parity([self.located(), self.located()], [self.located(entries=()), Located(None)])
        self.assertEqual((reading.unmatched, reading.visits_differ, reading.boards_differ), (1, 2, 1))


class DartParityTest(unittest.TestCase):
    def find(self, entry, rear=(80.0, 80.0)) -> Found:
        return Found(entry, rear, (0.0, 0.0, 1.0, 1.0), 0.9, 0.9, None, 1.0)

    def test_the_same_finds_read_the_same(self):
        finds = (self.find((10.0, 10.0)), self.find((40.0, 10.0)))
        reading = dart_parity([finds, ()], [finds[::-1], ()])
        self.assertTrue(reading.same)
        self.assertEqual((reading.photos, reading.finds, reading.matched, reading.entry_px), (2, (2, 2), 2, 0.0))

    def test_a_find_only_one_side_kept_fails_even_with_the_others_matched(self):
        reading = dart_parity([(self.find((10.0, 10.0)), self.find((40.0, 10.0)))], [(self.find((10.0, 10.0)),)])
        self.assertEqual((reading.counts_differ, reading.matched), (1, 1))
        self.assertFalse(reading.same)

    def test_an_entry_point_moved_past_the_bound_fails_and_a_moved_rear_point_is_reported(self):
        reading = dart_parity([(self.find((10.0, 10.0)),)], [(self.find((10.0, 10.0 + 2 * PARITY_PX), (83.0, 84.0)),)])
        self.assertAlmostEqual(reading.entry_px, 2 * PARITY_PX)
        self.assertAlmostEqual(reading.rear_px, 5.0)
        self.assertFalse(reading.same)

    def test_no_find_on_either_side_on_any_photo_fails_and_says_nothing_was_compared(self):
        reading = dart_parity([(), ()], [(), ()])
        self.assertFalse(reading.same)
        self.assertIn("neither runtime found a dart on any Photo, so nothing was compared", "\n".join(reading.lines()))


class ExportCliTest(unittest.TestCase):
    def setUp(self):
        self.td = TemporaryData()
        self.folder = self.td.data.runs() / RUN

    def tearDown(self):
        self.td.cleanup()

    def run_cli(self, *argv: str) -> tuple[int, str, str]:
        out, err = io.StringIO(), io.StringIO()
        with (mock.patch.dict("os.environ", {"DARTS_DATA": str(self.td.data.root)}),
              contextlib.redirect_stdout(out), contextlib.redirect_stderr(err)):
            code = main(list(argv))
        return code, out.getvalue(), err.getvalue()

    def write_run(self, seed: int) -> None:
        self.folder.mkdir(parents=True, exist_ok=True)
        config = dataclasses.asdict(RunConfig("tiny", device="cpu", size=SIZE, batch=2))
        (self.folder / "config.json").write_text(json.dumps(config), encoding="utf-8")
        torch.manual_seed(seed)
        torch.save({"model": KeypointNet().state_dict(), "epoch": 1}, self.folder / "best.pt")

    def write_whole_dart_run(self) -> None:
        self.folder.mkdir(parents=True, exist_ok=True)
        config = {**dataclasses.asdict(WholeDartConfig("tiny", device="cpu", size=WHOLE_DART_SIZE, batch=2)),
                  "kind": KIND}
        (self.folder / "config.json").write_text(json.dumps(config), encoding="utf-8")
        model = _whole_dart_model()
        with torch.no_grad():
            model.dart_out.weight[HEAT] *= 50
            model.dart_out.bias[HEAT] = 4.0
        torch.save({"model": model.state_dict(), "epoch": 1}, self.folder / "best.pt")

    def exported_model(self) -> tuple[torch.nn.Module, Kind, str]:
        path = exported_path(self.folder, "best", Format.ONNX)
        with mock.patch("darts_ml.export.export", return_value=Exported(path, 5, {})) as converter:
            code, out, err = self.run_cli("export", "--run", RUN, "--format", "onnx")
        self.assertEqual(code, 0, err)
        model, *_, kind = converter.call_args.args
        return model, kind, out

    def test_export_loads_a_whole_dart_run_as_its_own_model_from_the_configs_kind(self):
        self.write_whole_dart_run()
        model, kind, out = self.exported_model()
        self.assertIsInstance(model, WholeDartNet)
        self.assertIs(kind, WHOLE_DART)
        self.assertIn("the raw heads out: dart, rear", out)

    def test_export_loads_a_run_with_no_kind_as_the_keypoint_model(self):
        self.write_run(0)
        model, kind, out = self.exported_model()
        self.assertIs(type(model), KeypointNet)
        self.assertIs(kind, KEYPOINT)
        self.assertIn("the raw heads out: board, entry", out)

    def test_a_kind_with_no_export_is_named(self):
        self.write_run(0)
        (self.folder / "config.json").write_text(json.dumps({"size": SIZE, "batch": 2, "kind": "other"}),
                                                 encoding="utf-8")
        code, _, err = self.run_cli("export", "--run", RUN, "--format", "onnx")
        self.assertEqual(code, 2)
        self.assertIn("a run of kind 'other' has no export", err)

    @unittest.skipUnless(ONNX, "needs --extra export")
    def test_a_whole_dart_runs_export_reads_the_same_finds_as_pytorch_on_framed_photos(self):
        self.write_whole_dart_run()
        photos = []
        shape = (WHOLE_DART_SIZE, WHOLE_DART_SIZE, 3)
        # A letterbox band is a plateau of near-equal heat, where a runtime's rounding moves a find by a cell.
        for i in range(3):
            path = self.td.data.root / f"photo-{i}.jpg"
            Image.fromarray(np.random.default_rng(i).integers(0, 255, shape, dtype=np.uint8)).save(path)
            photos.append(Photo(f"p{i}", path, "s", "val"))
        code, _, err = self.run_cli("export", "--run", RUN, "--format", "onnx")
        self.assertEqual(code, 0, err)
        with mock.patch("darts_ml.whole_dart_data.photos", return_value=photos) as read:
            code, out, err = self.run_cli("export-parity", "--run", RUN, "--format", "onnx", "--photos", "2",
                                          "--workers", "0")
        self.assertEqual(code, 0, out + err)
        self.assertEqual(read.call_args.args[1], "val")
        self.assertIn("2 whole-dart val Photos through PyTorch, then onnx", err)
        self.assertRegex(out, r"2 Photos read; finds: PyTorch ([1-9]\d*), exported \1;")
        self.assertIn("Photos whose number of finds differs 0", out)

    def test_a_missing_run_is_named_not_a_traceback(self):
        for step in ("export", "export-parity"):
            code, _, err = self.run_cli(step, "--run", "nope", "--format", "onnx")
            self.assertEqual(code, 2, step)
            self.assertIn(f"no run at {self.td.data.runs() / 'nope'}", err)

    def test_missing_weights_are_named_not_a_traceback(self):
        self.write_run(0)
        (self.folder / "best.pt").unlink()
        code, _, err = self.run_cli("export", "--run", RUN, "--format", "onnx")
        self.assertEqual(code, 2)
        self.assertIn(f"no weights at {self.folder / 'best.pt'}", err)

    def test_parity_names_weights_deleted_since_export(self):
        self.write_run(0)
        path = exported_path(self.folder, "best", Format.ONNX)
        path.write_bytes(b"model")
        write_record(Exported(path, 5, {}), RUN, "best.pt", file_sha256(self.folder / "best.pt"), SIZE)
        (self.folder / "best.pt").unlink()
        code, _, err = self.run_cli("export-parity", "--run", RUN, "--format", "onnx")
        self.assertEqual(code, 2)
        self.assertIn(f"no weights at {self.folder / 'best.pt'}", err)

    def test_parity_refuses_a_run_never_exported(self):
        self.write_run(0)
        code, _, err = self.run_cli("export-parity", "--run", RUN, "--format", "onnx")
        self.assertEqual(code, 2)
        self.assertIn("no exported model", err)

    def test_the_record_names_the_weights_loaded_not_ones_saved_during_conversion(self):
        self.write_run(0)
        loaded = file_sha256(self.folder / "best.pt")
        path = exported_path(self.folder, "best", Format.ONNX)

        def convert_while_training_saves(*_):
            self.write_run(1)
            path.write_bytes(b"model")
            return Exported(path, 5, {})
        with mock.patch("darts_ml.export.export", side_effect=convert_while_training_saves):
            code, _, _ = self.run_cli("export", "--run", RUN, "--format", "onnx")
        self.assertEqual(code, 0)
        record = json.loads(path.with_name(path.name + ".json").read_text(encoding="utf-8"))
        self.assertEqual(record["weights_sha256"], loaded)
        self.assertNotEqual(file_sha256(self.folder / "best.pt"), loaded)

    @unittest.skipUnless(ONNX, "needs --extra export")
    def test_export_writes_into_the_run_and_parity_refuses_weights_changed_since(self):
        self.write_run(0)
        code, out, _ = self.run_cli("export", "--run", RUN, "--format", "onnx")
        path = exported_path(self.folder, "best", Format.ONNX)
        self.assertEqual(code, 0)
        self.assertIn(f"{path}: {path.stat().st_size} bytes", out)
        self.assertIn("left outside onnx's own operations: none", out)
        self.write_run(1)
        code, _, err = self.run_cli("export-parity", "--run", RUN, "--format", "onnx")
        self.assertEqual(code, 2)
        self.assertIn("export it again", err)


if __name__ == "__main__":
    unittest.main()
