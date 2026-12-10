export const SCHEMA = 1;

const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/;
const HEX64 = /^[0-9a-f]{64}$/;
const DAY = /^\d{4}-\d{2}-\d{2}$/;
const VERSION_NAME = /^[0-9A-Za-z.+-]{1,40}$/;
const POINT_NAME = /^[0-9A-Za-z_-]{1,32}$/;
const BED = /^(miss|25|50|[SDT](20|1[0-9]|[1-9]))$/;

const ROUTES = ["keypoint", "whole-dart"];
const SOURCES = ["camera", "mounted"];
const HOWS = ["kept", "dragged", "keypad", "tapped", "added-keypad", "removed", "miss"];

const MAX_DARTS = 20;
const MAX_CALIBRATION_POINTS = 64;
const MAX_PIXEL = 4096;
const MAX_VISIT_SCORE = 180;
const MAX_DAYS_BACK = 31;
const MAX_DAYS_AHEAD = 1;

export type Point = [number, number];

export interface Labels {
  schema: 1;
  id: string;
  deleteHash: string;
  consent: { version: number; adult: true };
  batch?: string;
  day: string;
  app: {
    versionName: string;
    versionCode: number;
    models: { keypoint: string; wholeDart: string };
    route: string;
  };
  source: string;
  board: "none" | Record<string, Point>;
  read: { point: Point; bed: string; score: number; confidence: number; unsure: boolean }[];
  darts: { point: Point | null; bed: string; score: number; how: string }[];
  total: { score: number; byHand: boolean };
}

export interface Receipt {
  id: string;
  deleteHash: string;
}

class Invalid extends Error {}

export function receiptOf(raw: unknown): Receipt | null {
  if (!isObject(raw)) return null;
  const { id, deleteHash } = raw;
  if (typeof id !== "string" || !UUID.test(id)) return null;
  if (typeof deleteHash !== "string" || !HEX64.test(deleteHash)) return null;
  return { id, deleteHash };
}

export function parseLabels(raw: unknown, today: string): Labels | null {
  try {
    return labels(raw, today);
  } catch (e) {
    if (e instanceof Invalid) return null;
    throw e;
  }
}

function labels(raw: unknown, today: string): Labels {
  const o = record(raw, ["schema", "id", "deleteHash", "consent", "batch", "day", "app", "source", "board", "read", "darts", "total"], ["batch"]);
  check(o.schema === SCHEMA);
  const receipt = receiptOf(o);
  check(receipt !== null);
  const consent = record(o.consent, ["version", "adult"]);
  const app = record(o.app, ["versionName", "versionCode", "models", "route"]);
  const models = record(app.models, ["keypoint", "wholeDart"]);
  const total = record(o.total, ["score", "byHand"]);
  const parsed: Labels = {
    schema: SCHEMA,
    id: receipt!.id,
    deleteHash: receipt!.deleteHash,
    consent: { version: int(consent.version, 1, 1000), adult: literalTrue(consent.adult) },
    day: day(o.day, today),
    app: {
      versionName: matching(app.versionName, VERSION_NAME),
      versionCode: int(app.versionCode, 1, 2_147_483_647),
      models: { keypoint: matching(models.keypoint, HEX64), wholeDart: matching(models.wholeDart, HEX64) },
      route: oneOf(app.route, ROUTES),
    },
    source: oneOf(o.source, SOURCES),
    board: board(o.board),
    read: list(o.read).map((r) => {
      const dart = record(r, ["point", "bed", "score", "confidence", "unsure"]);
      const bed = matching(dart.bed, BED);
      return {
        point: point(dart.point),
        bed,
        score: scoreOf(dart.score, bed),
        confidence: fraction(dart.confidence),
        unsure: bool(dart.unsure),
      };
    }),
    darts: list(o.darts).map((d) => {
      const dart = record(d, ["point", "bed", "score", "how"]);
      const bed = matching(dart.bed, BED);
      return {
        point: dart.point === null ? null : point(dart.point),
        bed,
        score: scoreOf(dart.score, bed),
        how: oneOf(dart.how, HOWS),
      };
    }),
    total: { score: int(total.score, 0, MAX_VISIT_SCORE), byHand: bool(total.byHand) },
  };
  if (o.batch !== undefined) parsed.batch = matching(o.batch, UUID);
  return parsed;
}

function check(condition: boolean): void {
  if (!condition) throw new Invalid();
}

function isObject(v: unknown): v is Record<string, unknown> {
  return typeof v === "object" && v !== null && !Array.isArray(v);
}

function record(v: unknown, allowed: string[], optional: string[] = []): Record<string, unknown> {
  check(isObject(v));
  const o = v as Record<string, unknown>;
  for (const key of Object.keys(o)) check(allowed.includes(key));
  for (const key of allowed) check(optional.includes(key) || key in o);
  return o;
}

function list(v: unknown): unknown[] {
  check(Array.isArray(v) && v.length <= MAX_DARTS);
  return v as unknown[];
}

function int(v: unknown, min: number, max: number): number {
  check(typeof v === "number" && Number.isInteger(v) && v >= min && v <= max);
  return v as number;
}

function fraction(v: unknown): number {
  check(typeof v === "number" && Number.isFinite(v) && v >= 0 && v <= 1);
  return v as number;
}

function bool(v: unknown): boolean {
  check(typeof v === "boolean");
  return v as boolean;
}

function literalTrue(v: unknown): true {
  check(v === true);
  return true;
}

function matching(v: unknown, pattern: RegExp): string {
  check(typeof v === "string" && pattern.test(v));
  return v as string;
}

function oneOf(v: unknown, values: string[]): string {
  check(typeof v === "string" && values.includes(v));
  return v as string;
}

function point(v: unknown): Point {
  check(Array.isArray(v) && v.length === 2);
  const [x, y] = v as unknown[];
  return [pixel(x), pixel(y)];
}

function pixel(v: unknown): number {
  check(typeof v === "number" && Number.isFinite(v) && v >= -MAX_PIXEL && v <= MAX_PIXEL);
  return v as number;
}

function board(v: unknown): "none" | Record<string, Point> {
  if (v === "none") return "none";
  check(isObject(v));
  const entries = Object.entries(v as Record<string, unknown>);
  check(entries.length > 0 && entries.length <= MAX_CALIBRATION_POINTS);
  const points: Record<string, Point> = {};
  for (const [name, p] of entries) points[matching(name, POINT_NAME)] = point(p);
  return points;
}

function scoreOf(v: unknown, bed: string): number {
  const score = int(v, 0, 60);
  check(score === bedValue(bed));
  return score;
}

function bedValue(bed: string): number {
  if (bed === "miss") return 0;
  if (bed === "25" || bed === "50") return Number(bed);
  const multiplier = { S: 1, D: 2, T: 3 }[bed[0] as "S" | "D" | "T"];
  return multiplier * Number(bed.slice(1));
}

function day(v: unknown, today: string): string {
  const value = matching(v, DAY);
  const at = Date.parse(`${value}T00:00:00Z`);
  check(!Number.isNaN(at) && new Date(at).toISOString().slice(0, 10) === value);
  const offset = (at - Date.parse(`${today}T00:00:00Z`)) / 86_400_000;
  check(offset >= -MAX_DAYS_BACK && offset <= MAX_DAYS_AHEAD);
  return value;
}
