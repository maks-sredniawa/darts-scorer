import { handle, TOKEN_HEADER, type Deps, type Store } from "../src/handler.ts";
import { LimitCounter, hex, type CounterStore } from "../src/limits.ts";

export const BASE = "https://share.test";
export const TODAY = "2026-12-10";

type Op = "get" | "head" | "put" | "delete";

interface Pause {
  op: Op;
  key: string;
  reached: Promise<void>;
  arrive: () => void;
  gate: Promise<void>;
  release: () => void;
}

export class FakeBucket implements Store {
  readonly objects = new Map<string, Uint8Array | string>();
  readonly log: string[] = [];
  private pauses: Pause[] = [];
  private failures: { op: Op; key: string }[] = [];

  pauseBefore(op: Op, key: string): { reached: Promise<void>; release: () => void } {
    let arrive = () => {};
    let release = () => {};
    const reached = new Promise<void>((resolve) => (arrive = resolve));
    const gate = new Promise<void>((resolve) => (release = resolve));
    const pause = { op, key, reached, arrive, gate, release };
    this.pauses.push(pause);
    return { reached, release };
  }

  failBefore(op: Op, key: string): void {
    this.failures.push({ op, key });
  }

  writes(): string[] {
    return this.log.filter((entry) => entry.startsWith("put ") || entry.startsWith("delete "));
  }

  keys(): string[] {
    return [...this.objects.keys()].sort();
  }

  private async before(op: Op, key: string): Promise<void> {
    const failure = this.failures.findIndex((f) => f.op === op && f.key === key);
    if (failure >= 0) {
      this.failures.splice(failure, 1);
      throw new Error(`killed before ${op} ${key}`);
    }
    const index = this.pauses.findIndex((p) => p.op === op && p.key === key);
    if (index >= 0) {
      const [pause] = this.pauses.splice(index, 1);
      pause.arrive();
      await pause.gate;
    }
    this.log.push(`${op} ${key}`);
  }

  async get(key: string) {
    await this.before("get", key);
    const value = this.objects.get(key);
    if (value === undefined) return null;
    return { text: async () => (typeof value === "string" ? value : new TextDecoder().decode(value)) };
  }

  async head(key: string) {
    await this.before("head", key);
    return this.objects.has(key) ? {} : null;
  }

  async put(key: string, value: Uint8Array | string) {
    await this.before("put", key);
    this.objects.set(key, typeof value === "string" ? value : value.slice());
    return {};
  }

  async delete(key: string) {
    await this.before("delete", key);
    this.objects.delete(key);
  }
}

export class MapStore implements CounterStore {
  readonly map = new Map<string, unknown>();
  readonly puts: { key: string; value: unknown }[] = [];

  async get<T>(key: string) {
    return this.map.get(key) as T | undefined;
  }

  async put<T>(key: string, value: T) {
    this.puts.push({ key, value: structuredClone(value) });
    this.map.set(key, structuredClone(value));
  }

  async delete(keys: string[]) {
    let count = 0;
    for (const key of keys) if (this.map.delete(key)) count++;
    return count;
  }

  async list<T>({ prefix }: { prefix: string }) {
    const found = new Map<string, T>();
    for (const [key, value] of this.map) if (key.startsWith(prefix)) found.set(key, value as T);
    return found;
  }
}

export class World {
  readonly bucket = new FakeBucket();
  readonly store = new MapStore();
  readonly points: { blobs: string[] }[] = [];
  paused = false;
  clock = Date.parse(`${TODAY}T12:00:00Z`);
  private counter = new LimitCounter(this.store, () => this.clock);

  deps(): Deps {
    return {
      bucket: this.bucket,
      limits: this.counter,
      refusals: { writeDataPoint: (point) => this.points.push(point) },
      paused: this.paused,
      now: () => new Date(this.clock),
    };
  }

  send(request: Request): Promise<Response> {
    return handle(request, this.deps());
  }

  evict(): void {
    this.counter = new LimitCounter(this.store, () => this.clock);
  }

  fillDay(kind: "upload" | "delete", count: number): void {
    this.store.map.set(`day:${kind}`, { day: TODAY, count });
  }
}

export interface Sendable {
  id: string;
  token: string;
  labels: Record<string, unknown>;
  photo: Uint8Array;
}

export async function sendable(overrides: Record<string, unknown> = {}): Promise<Sendable> {
  const tokenBytes = crypto.getRandomValues(new Uint8Array(32));
  const deleteHash = hex(new Uint8Array(await crypto.subtle.digest("SHA-256", tokenBytes)));
  const id = crypto.randomUUID();
  const labels = {
    schema: 1,
    id,
    deleteHash,
    consent: { version: 1, adult: true },
    day: TODAY,
    app: {
      versionName: "0.6.0",
      versionCode: 60,
      models: { keypoint: "a".repeat(64), wholeDart: "b".repeat(64) },
      route: "keypoint",
    },
    source: "camera",
    board: { "d20-top": [1012.5, 140.25], "d6-right": [1890, 1020] },
    read: [{ point: [1000, 500], bed: "T20", score: 60, confidence: 0.91, unsure: false }],
    darts: [
      { point: [1000, 500], bed: "T20", score: 60, how: "kept" },
      { point: [1200, 900], bed: "D16", score: 32, how: "keypad" },
      { point: null, bed: "miss", score: 0, how: "miss" },
    ],
    total: { score: 92, byHand: false },
    ...overrides,
  };
  return { id, token: hex(tokenBytes), labels, photo: jpeg({ width: 2048, height: 1536 }) };
}

export function jpeg({ width, height, app1 = false }: { width: number; height: number; app1?: boolean }): Uint8Array {
  const segment = (marker: number, payload: number[]) => [
    0xff,
    marker,
    (payload.length + 2) >> 8,
    (payload.length + 2) & 0xff,
    ...payload,
  ];
  const jfif = segment(0xe0, [0x4a, 0x46, 0x49, 0x46, 0, 1, 1, 0, 0, 1, 0, 1, 0, 0]);
  const exif = app1 ? segment(0xe1, [0x45, 0x78, 0x69, 0x66, 0, 0, 0x4d, 0x4d, 0, 0x2a]) : [];
  const sof = segment(0xc0, [8, height >> 8, height & 0xff, width >> 8, width & 0xff, 1, 1, 0x11, 0]);
  const sos = segment(0xda, [1, 1, 0, 0, 0x3f, 0]);
  return new Uint8Array([0xff, 0xd8, ...jfif, ...exif, ...sof, ...sos, 0x12, 0x34, 0x56, 0xff, 0xd9]);
}

export function post(
  s: Sendable,
  { ip = "198.51.100.7", photo = s.photo, labels = JSON.stringify(s.labels), extra = false } = {},
): Request {
  const form = new FormData();
  form.append("photo", new Blob([photo], { type: "image/jpeg" }), "photo.jpg");
  form.append("labels", labels);
  if (extra) form.append("note", "hello");
  return new Request(`${BASE}/v1/photos`, {
    method: "POST",
    body: form,
    headers: { "cf-connecting-ip": ip },
  });
}

export function del(id: string, token: string, ip = "198.51.100.7"): Request {
  return new Request(`${BASE}/v1/photos/${id}`, {
    method: "DELETE",
    headers: { [TOKEN_HEADER]: token, "cf-connecting-ip": ip },
  });
}

export function randomToken(): string {
  return hex(crypto.getRandomValues(new Uint8Array(32)));
}
