import assert from "node:assert/strict";
import { describe, it } from "node:test";
import { REFUSAL_HEADER, isPaused } from "../src/handler.ts";
import { forgetStoredAddresses } from "../src/limits.ts";
import { BASE, MapStore, TODAY, World, del, jpeg, post, randomToken, sendable } from "./fakes.ts";

const photoKey = (id: string) => `photos/${id}.jpg`;
const labelsKey = (id: string) => `labels/${id}.json`;
const tombstoneKey = (id: string) => `deleted/${id}`;

async function refused(response: Response, status: number, word: string): Promise<void> {
  assert.equal(response.status, status);
  assert.equal(response.headers.get(REFUSAL_HEADER), word);
  assert.deepEqual(await response.json(), { refusal: word });
}

async function refusedWithoutWrites(world: World, request: Request, status: number, word: string) {
  const before = world.bucket.writes().length;
  const points = world.points.length;
  await refused(await world.send(request), status, word);
  assert.equal(world.bucket.writes().length, before, "a refusal wrote to the bucket");
  assert.deepEqual(world.points.slice(points), [{ blobs: [word, TODAY] }]);
}

async function stored(world: World) {
  const s = await sendable();
  assert.equal((await world.send(post(s))).status, 201);
  return s;
}

describe("an upload", () => {
  it("stores the Photo and its labels by id, labels first, and nothing else", async () => {
    const world = new World();
    const s = await sendable();
    const response = await world.send(post(s));
    assert.equal(response.status, 201);
    assert.deepEqual(await response.json(), { id: s.id });
    assert.deepEqual(world.bucket.keys(), [labelsKey(s.id), photoKey(s.id)].sort());
    assert.deepEqual(world.bucket.writes(), [`put ${labelsKey(s.id)}`, `put ${photoKey(s.id)}`]);
    assert.deepEqual(JSON.parse(world.bucket.objects.get(labelsKey(s.id)) as string), s.labels);
    assert.deepEqual(world.bucket.objects.get(photoKey(s.id)), s.photo);
    assert.deepEqual(world.points, []);
  });

  it("looks up the id, then a tombstone, before writing, and looks again for a tombstone after", async () => {
    const world = new World();
    const s = await sendable();
    await world.send(post(s));
    assert.deepEqual(world.bucket.log, [
      `get ${labelsKey(s.id)}`,
      `head ${tombstoneKey(s.id)}`,
      `put ${labelsKey(s.id)}`,
      `put ${photoKey(s.id)}`,
      `head ${tombstoneKey(s.id)}`,
    ]);
  });

  it("keeps a batch id when one is sent", async () => {
    const world = new World();
    const s = await sendable({ batch: crypto.randomUUID() });
    assert.equal((await world.send(post(s))).status, 201);
  });
});

describe("the shape and size checks", () => {
  const cases: [string, (s: Awaited<ReturnType<typeof sendable>>) => Request, number][] = [
    ["a PNG", (s) => post(s, { photo: new Uint8Array([0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a, 0, 0]) }), 400],
    ["a JPEG with an APP1 segment", (s) => post(s, { photo: jpeg({ width: 2048, height: 1536, app1: true }) }), 400],
    ["a JPEG over 2048 px", (s) => post(s, { photo: jpeg({ width: 4000, height: 3000 }) }), 400],
    ["a photo part over 2.5 MB", (s) => post(s, { photo: padded(2.6 * 1024 * 1024) }), 400],
    ["a body over 3 MB", (s) => post(s, { photo: padded(5 * 1024 * 1024) }), 413],
    ["a third part", (s) => post(s, { extra: true }), 400],
    ["labels that are not JSON", (s) => post(s, { labels: "{" }), 400],
    ["a labels field not in the list", (s) => post(s, { labels: JSON.stringify({ ...s.labels, phone: "Pixel 9" }) }), 400],
    ["a nested field not in the list", (s) => post(s, { labels: JSON.stringify({ ...s.labels, consent: { version: 1, adult: true, at: "21:04" } }) }), 400],
    ["schema 2", (s) => post(s, { labels: JSON.stringify({ ...s.labels, schema: 2 }) }), 400],
    ["no 18+ tick", (s) => post(s, { labels: JSON.stringify({ ...s.labels, consent: { version: 1, adult: false } }) }), 400],
    ["a Score that is not its bed's", (s) => post(s, { labels: JSON.stringify({ ...s.labels, darts: [{ point: [1, 1], bed: "T20", score: 20, how: "kept" }] }) }), 400],
    ["an unknown way a Dart got there", (s) => post(s, { labels: JSON.stringify({ ...s.labels, darts: [{ point: [1, 1], bed: "S1", score: 1, how: "guessed" }] }) }), 400],
    ["a Visit Score over 180", (s) => post(s, { labels: JSON.stringify({ ...s.labels, total: { score: 181, byHand: true } }) }), 400],
    ["a day far from today", (s) => post(s, { labels: JSON.stringify({ ...s.labels, day: "2025-01-01" }) }), 400],
    ["an id that is not a UUID", (s) => post(s, { labels: JSON.stringify({ ...s.labels, id: "photo-1" }) }), 400],
  ];

  for (const [name, request, status] of cases) {
    it(`refuses ${name} with invalid, before anything is written`, async () => {
      const world = new World();
      await refusedWithoutWrites(world, request(await sendable()), status, "invalid");
    });
  }

  it("accepts all 80 Calibration points, and refuses 81", async () => {
    const segments = [20, 1, 18, 4, 13, 6, 10, 15, 2, 17, 3, 19, 7, 16, 8, 11, 14, 9, 12, 5];
    const board: Record<string, [number, number]> = {};
    for (const wire of ["do", "di", "to", "ti"]) {
      segments.forEach((segment, i) => (board[`${wire}-${segment}-${segments[(i + 1) % 20]}`] = [1000 + i, 500]));
    }
    assert.equal(Object.keys(board).length, 80);
    const world = new World();
    assert.equal((await world.send(post(await sendable({ board })))).status, 201);
    const tooMany = await sendable({ board: { ...board, extra: [1, 1] } });
    await refusedWithoutWrites(world, post(tooMany), 400, "invalid");
  });

  it("accepts a Board that was not found", async () => {
    const world = new World();
    const s = await sendable({ board: "none", read: [], total: { score: 60, byHand: true } });
    assert.equal((await world.send(post(s))).status, 201);
  });
});

describe("a repeated upload of a stored id", () => {
  it("answers 201 again without a second write", async () => {
    const world = new World();
    const s = await stored(world);
    const writes = world.bucket.writes().length;
    const response = await world.send(post(s));
    assert.equal(response.status, 201);
    assert.deepEqual(await response.json(), { id: s.id });
    assert.equal(world.bucket.writes().length, writes);
  });

  it("answers 201 with the kill switch on, the day's cap reached and the IP over its hour", async () => {
    const world = new World();
    const s = await stored(world);
    for (let i = 0; i < 19; i++) await stored(world);
    world.paused = true;
    world.fillDay("upload", 1_000);
    assert.equal((await world.send(post(s))).status, 201);
  });

  it("does not count against the IP's hour", async () => {
    const world = new World();
    const s = await stored(world);
    for (let i = 0; i < 30; i++) assert.equal((await world.send(post(s))).status, 201);
    for (let i = 0; i < 19; i++) await stored(world);
    await refusedWithoutWrites(world, post(await sendable()), 429, "rate");
  });

  it("is refused 409 with another delete hash", async () => {
    const world = new World();
    const s = await stored(world);
    const other = await sendable({ id: s.id });
    await refusedWithoutWrites(world, post(other), 409, "conflict");
  });

  it("writes a Photo the first attempt never wrote, and answers 201", async () => {
    const world = new World();
    const s = await sendable();
    world.bucket.failBefore("put", photoKey(s.id));
    await assert.rejects(world.send(post(s)));
    assert.deepEqual(world.bucket.keys(), [labelsKey(s.id)]);
    world.paused = true;
    assert.equal((await world.send(post(s))).status, 201);
    assert.deepEqual(world.bucket.keys(), [labelsKey(s.id), photoKey(s.id)].sort());
  });

  it("refuses that retry's Photo if it fails the shape check, writing nothing", async () => {
    const world = new World();
    const s = await sendable();
    world.bucket.failBefore("put", photoKey(s.id));
    await assert.rejects(world.send(post(s)));
    await refusedWithoutWrites(world, post(s, { photo: jpeg({ width: 2048, height: 1536, app1: true }) }), 400, "invalid");
    assert.deepEqual(world.bucket.keys(), [labelsKey(s.id)]);
  });
});

describe("the limits", () => {
  it("refuses the 21st upload from one IP in an hour with rate, and not another IP's", async () => {
    const world = new World();
    for (let i = 0; i < 20; i++) await stored(world);
    await refusedWithoutWrites(world, post(await sendable()), 429, "rate");
    assert.equal((await world.send(post(await sendable(), { ip: "203.0.113.9" }))).status, 201);
  });

  it("counts an IPv6 sender by its /64", async () => {
    const world = new World();
    for (let i = 0; i < 20; i++) {
      const s = await sendable();
      assert.equal((await world.send(post(s, { ip: `2001:db8:a:b:${i.toString(16)}::1` }))).status, 201);
    }
    await refusedWithoutWrites(world, post(await sendable(), { ip: "2001:0db8:000a:000b:ffff:1:2:3" }), 429, "rate");
    assert.equal((await world.send(post(await sendable(), { ip: "2001:db8:a:c::1" }))).status, 201);
  });

  it("lets the IP send again once the hour turns", async () => {
    const world = new World();
    for (let i = 0; i < 20; i++) await stored(world);
    world.clock += 3_600_000;
    for (let i = 0; i < 20; i++) await stored(world);
    await refusedWithoutWrites(world, post(await sendable()), 429, "rate");
  });

  it("starts the hour's counts again when the object is evicted, and keeps the day's", async () => {
    const world = new World();
    for (let i = 0; i < 20; i++) await stored(world);
    world.evict();
    assert.equal((await world.send(post(await sendable()))).status, 201);
    assert.deepEqual(world.store.map.get("day:upload"), { day: TODAY, count: 21 });
  });

  it("never writes anything derived from an address to storage", async () => {
    const world = new World();
    const ips = ["198.51.100.7", "203.0.113.9", "2001:db8:a:b::1"];
    for (const ip of ips) {
      for (let i = 0; i < 21; i++) await world.send(post(await sendable(), { ip }));
      await world.send(del(crypto.randomUUID(), randomToken(), ip));
    }
    world.clock += 3_600_000;
    await world.send(post(await sendable()));
    assert.ok(world.store.puts.length > 0);
    for (const { key, value } of world.store.puts) {
      assert.ok(key === "day:upload" || key === "day:delete", `stored ${key}`);
      assert.deepEqual(Object.keys(value as object).sort(), ["count", "day"]);
    }
    assert.deepEqual([...world.store.map.keys()].sort(), ["day:delete", "day:upload"]);
  });

  it("deletes the hour's key and counts an earlier build stored, and keeps the day's", async () => {
    const store = new MapStore();
    store.map.set("hour", { hour: 1, key: "ab" });
    for (let i = 0; i < 300; i++) store.map.set(`ip:upload:${i}`, 1);
    store.map.set("day:upload", { day: TODAY, count: 3 });
    await forgetStoredAddresses(store);
    assert.deepEqual([...store.map.keys()], ["day:upload"]);
  });

  it("refuses an upload past the day's 1,000 with full", async () => {
    const world = new World();
    world.fillDay("upload", 1_000);
    await refusedWithoutWrites(world, post(await sendable()), 503, "full");
  });

  it("reads the kill switch as on for any value but empty, false or 0", () => {
    for (const on of ["true", "True", " true ", "1", "yes", "on", "TRUE\n"]) assert.equal(isPaused(on), true, on);
    for (const off of [undefined, "", " ", "false", "FALSE", " false ", "0"]) assert.equal(isPaused(off), false, off);
  });

  it("answers a new id with paused while the kill switch is on", async () => {
    const world = new World();
    world.paused = true;
    await refusedWithoutWrites(world, post(await sendable()), 503, "paused");
  });
});

describe("a delete of a stored id", () => {
  it("checks the token's hash, writes the tombstone, then removes the Photo before the labels", async () => {
    const world = new World();
    const s = await stored(world);
    world.bucket.log.length = 0;
    const response = await world.send(del(s.id, s.token));
    assert.equal(response.status, 204);
    assert.deepEqual(world.bucket.keys(), [tombstoneKey(s.id)]);
    assert.equal(world.bucket.objects.get(tombstoneKey(s.id)), TODAY);
    assert.deepEqual(world.bucket.log, [
      `get ${labelsKey(s.id)}`,
      `put ${tombstoneKey(s.id)}`,
      `delete ${photoKey(s.id)}`,
      `delete ${labelsKey(s.id)}`,
    ]);
  });

  it("refuses another token, deleting nothing", async () => {
    const world = new World();
    const s = await stored(world);
    await refusedWithoutWrites(world, del(s.id, randomToken()), 403, "invalid");
    assert.deepEqual(world.bucket.keys(), [labelsKey(s.id), photoKey(s.id)].sort());
  });

  it("refuses a missing or malformed token", async () => {
    const world = new World();
    const s = await stored(world);
    await refusedWithoutWrites(world, del(s.id, "not-a-token"), 400, "invalid");
  });

  it("works with the kill switch on and both delete limits reached", async () => {
    const world = new World();
    const s = await stored(world);
    for (let i = 0; i < 100; i++) await world.send(del(crypto.randomUUID(), randomToken()));
    world.fillDay("delete", 5_000);
    world.paused = true;
    assert.equal((await world.send(del(s.id, s.token))).status, 204);
  });

  it("leaves the later upload of that id refused 409", async () => {
    const world = new World();
    const s = await stored(world);
    await world.send(del(s.id, s.token));
    await refusedWithoutWrites(world, post(s), 409, "conflict");
  });

  it("killed after its tombstone, leaves only what sits beside the tombstone", async () => {
    const world = new World();
    const s = await stored(world);
    world.bucket.failBefore("delete", photoKey(s.id));
    await assert.rejects(world.send(del(s.id, s.token)));
    assert.deepEqual(world.bucket.keys(), [tombstoneKey(s.id), labelsKey(s.id), photoKey(s.id)].sort());
  });

  it("killed between its Photo and its labels, leaves the labels beside the tombstone", async () => {
    const world = new World();
    const s = await stored(world);
    world.bucket.failBefore("delete", labelsKey(s.id));
    await assert.rejects(world.send(del(s.id, s.token)));
    assert.deepEqual(world.bucket.keys(), [tombstoneKey(s.id), labelsKey(s.id)].sort());
  });
});

describe("a delete of an unknown id", () => {
  it("writes the tombstone, re-reads the labels at the cost of one read, and answers 204", async () => {
    const world = new World();
    const id = crypto.randomUUID();
    const response = await world.send(del(id, randomToken()));
    assert.equal(response.status, 204);
    assert.deepEqual(world.bucket.keys(), [tombstoneKey(id)]);
    assert.deepEqual(world.bucket.log, [`get ${labelsKey(id)}`, `put ${tombstoneKey(id)}`, `head ${labelsKey(id)}`]);
  });

  it("makes that id's later upload answer 409", async () => {
    const world = new World();
    const s = await sendable();
    await world.send(del(s.id, s.token));
    await refusedWithoutWrites(world, post(s), 409, "conflict");
    assert.deepEqual(world.bucket.keys(), [tombstoneKey(s.id)]);
  });

  it("refuses the 101st in an hour from one IP with delete-rate", async () => {
    const world = new World();
    for (let i = 0; i < 100; i++) assert.equal((await world.send(del(crypto.randomUUID(), randomToken()))).status, 204);
    await refusedWithoutWrites(world, del(crypto.randomUUID(), randomToken()), 429, "delete-rate");
  });

  it("refuses the 5,001st in a day with delete-full", async () => {
    const world = new World();
    world.fillDay("delete", 5_000);
    await refusedWithoutWrites(world, del(crypto.randomUUID(), randomToken()), 503, "delete-full");
  });

  it("is not touched by the kill switch", async () => {
    const world = new World();
    world.paused = true;
    assert.equal((await world.send(del(crypto.randomUUID(), randomToken()))).status, 204);
  });

  it("does not use up the upload limits, nor uploads the delete limits", async () => {
    const world = new World();
    for (let i = 0; i < 100; i++) await world.send(del(crypto.randomUUID(), randomToken()));
    assert.equal((await world.send(post(await sendable()))).status, 201);
  });

  it("keeps two deletes in flight at once as two tombstones", async () => {
    const world = new World();
    const a = crypto.randomUUID();
    const b = crypto.randomUUID();
    const pause = world.bucket.pauseBefore("put", tombstoneKey(a));
    const first = world.send(del(a, randomToken()));
    await pause.reached;
    const second = world.send(del(b, randomToken()));
    assert.equal((await second).status, 204);
    pause.release();
    assert.equal((await first).status, 204);
    assert.deepEqual(world.bucket.keys(), [tombstoneKey(a), tombstoneKey(b)].sort());
  });
});

describe("the race between a delete and an upload of one id", () => {
  it("an upload whose tombstone appears during its writes deletes its own objects, Photo first", async () => {
    const world = new World();
    const s = await sendable();
    const pause = world.bucket.pauseBefore("put", labelsKey(s.id));
    const upload = world.send(post(s));
    await pause.reached;
    const removal = await world.send(del(s.id, s.token));
    assert.equal(removal.status, 204);
    assert.equal(world.bucket.writes().length, 1, "the delete's re-read found nothing and wrote nothing more");
    pause.release();
    assert.equal((await upload).status, 201);
    assert.deepEqual(world.bucket.keys(), [tombstoneKey(s.id)]);
    assert.deepEqual(world.bucket.writes().slice(-2), [`delete ${photoKey(s.id)}`, `delete ${labelsKey(s.id)}`]);
  });

  it("a delete that sees the labels appear on its re-read deletes both objects before its 204", async () => {
    const world = new World();
    const s = await sendable();
    const tombstone = world.bucket.pauseBefore("put", tombstoneKey(s.id));
    const removal = world.send(del(s.id, s.token));
    await tombstone.reached;
    assert.equal((await world.send(post(s))).status, 201);
    tombstone.release();
    assert.equal((await removal).status, 204);
    assert.deepEqual(world.bucket.keys(), [tombstoneKey(s.id)]);
  });

  it("including when the upload's Photo is written after that re-read", async () => {
    const world = new World();
    const s = await sendable();
    const tombstone = world.bucket.pauseBefore("put", tombstoneKey(s.id));
    const photo = world.bucket.pauseBefore("put", photoKey(s.id));
    const removal = world.send(del(s.id, s.token));
    await tombstone.reached;
    const upload = world.send(post(s));
    await photo.reached;
    tombstone.release();
    assert.equal((await removal).status, 204);
    assert.ok(!world.bucket.objects.has(labelsKey(s.id)));
    photo.release();
    assert.equal((await upload).status, 201);
    assert.deepEqual(world.bucket.keys(), [tombstoneKey(s.id)]);
  });

  it("an upload killed between its two writes leaves its labels alone", async () => {
    const world = new World();
    const s = await sendable();
    world.bucket.failBefore("put", photoKey(s.id));
    await assert.rejects(world.send(post(s)));
    assert.deepEqual(world.bucket.keys(), [labelsKey(s.id)]);
  });
});

describe("anything else", () => {
  it("is refused with invalid", async () => {
    const world = new World();
    await refusedWithoutWrites(world, new Request(`${BASE}/`), 404, "invalid");
    await refusedWithoutWrites(world, new Request(`${BASE}/v1/photos`, { method: "GET" }), 404, "invalid");
  });
});

function padded(size: number): Uint8Array {
  const head = jpeg({ width: 2048, height: 1536 });
  const bytes = new Uint8Array(size);
  bytes.set(head);
  return bytes;
}
