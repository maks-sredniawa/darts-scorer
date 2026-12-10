import { isAppJpeg } from "./jpeg.ts";
import { parseLabels, receiptOf, type Receipt } from "./labels.ts";
import { fromHex, hex, type Kind, type Verdict } from "./limits.ts";

export const MAX_BODY = 3 * 1024 * 1024;
export const MAX_PHOTO = 2.5 * 1024 * 1024;
export const REFUSAL_HEADER = "Darts-Share-Refusal";
export const TOKEN_HEADER = "Darts-Share-Token";

export type Refusal = "paused" | "full" | "rate" | "delete-rate" | "delete-full" | "conflict" | "invalid";

export interface Store {
  get(key: string): Promise<{ text(): Promise<string> } | null>;
  head(key: string): Promise<unknown>;
  put(key: string, value: Uint8Array | string, options?: { httpMetadata?: { contentType?: string } }): Promise<unknown>;
  delete(key: string): Promise<void>;
}

export interface Limits {
  admit(kind: Kind, ip: string): Promise<Verdict>;
}

export interface Refusals {
  writeDataPoint(point: { blobs: string[] }): void;
}

export interface Deps {
  bucket: Store;
  limits: Limits;
  refusals: Refusals;
  paused: boolean;
  now: () => Date;
}

export function isPaused(value: string | undefined): boolean {
  const word = value?.trim().toLowerCase() ?? "";
  return word !== "" && word !== "false" && word !== "0";
}

const PHOTO_ID = /^\/v1\/photos\/([0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12})$/;
const TOKEN = /^[0-9a-f]{64}$/;

const photoKey = (id: string) => `photos/${id}.jpg`;
const labelsKey = (id: string) => `labels/${id}.json`;
const tombstoneKey = (id: string) => `deleted/${id}`;

export async function handle(request: Request, deps: Deps): Promise<Response> {
  const { pathname } = new URL(request.url);
  if (pathname === "/v1/photos" && request.method === "POST") return upload(request, deps);
  const match = PHOTO_ID.exec(pathname);
  if (match && request.method === "DELETE") return remove(request, match[1], deps);
  return refuse(deps, 404, "invalid");
}

async function upload(request: Request, deps: Deps): Promise<Response> {
  const body = await readCapped(request);
  if (body === null) return refuse(deps, 413, "invalid");
  const parts = await multipart(request, body);
  if (parts === null || parts.photo.length > MAX_PHOTO) return refuse(deps, 400, "invalid");
  const receipt = receiptOf(parts.labels);
  if (receipt === null) return refuse(deps, 400, "invalid");

  const { bucket } = deps;
  const stored = await bucket.get(labelsKey(receipt.id));
  const tombstoned = (await bucket.head(tombstoneKey(receipt.id))) !== null;
  if (tombstoned) return refuse(deps, 409, "conflict");
  if (stored !== null) {
    const storedHash = receiptOf(JSON.parse(await stored.text()))?.deleteHash;
    if (storedHash !== receipt.deleteHash) return refuse(deps, 409, "conflict");
    if ((await bucket.head(photoKey(receipt.id))) !== null) return created(receipt.id);
    if (!isAppJpeg(parts.photo)) return refuse(deps, 400, "invalid");
    return writePhotoAndLook(receipt, parts.photo, deps);
  }

  if (deps.paused) return refuse(deps, 503, "paused");
  const labels = parseLabels(parts.labels, day(deps.now()));
  if (labels === null || !isAppJpeg(parts.photo)) return refuse(deps, 400, "invalid");
  const verdict = await deps.limits.admit("upload", clientIp(request));
  if (verdict === "rate") return refuse(deps, 429, "rate");
  if (verdict !== "ok") return refuse(deps, 503, "full");

  await bucket.put(labelsKey(receipt.id), JSON.stringify(labels), {
    httpMetadata: { contentType: "application/json" },
  });
  return writePhotoAndLook(receipt, parts.photo, deps);
}

async function writePhotoAndLook(receipt: Receipt, photo: Uint8Array, { bucket }: Deps): Promise<Response> {
  await bucket.put(photoKey(receipt.id), photo, { httpMetadata: { contentType: "image/jpeg" } });
  if ((await bucket.head(tombstoneKey(receipt.id))) !== null) await deleteObjects(bucket, receipt.id);
  return created(receipt.id);
}

async function remove(request: Request, id: string, deps: Deps): Promise<Response> {
  const token = request.headers.get(TOKEN_HEADER);
  if (token === null || !TOKEN.test(token)) return refuse(deps, 400, "invalid");
  const { bucket } = deps;
  const stored = await bucket.get(labelsKey(id));
  if (stored !== null) {
    const storedHash = receiptOf(JSON.parse(await stored.text()))?.deleteHash ?? "";
    if (!sameHex(await sha256(fromHex(token)), storedHash)) return refuse(deps, 403, "invalid");
    await bucket.put(tombstoneKey(id), day(deps.now()));
    await deleteObjects(bucket, id);
    return new Response(null, { status: 204 });
  }

  const verdict = await deps.limits.admit("delete", clientIp(request));
  if (verdict === "delete-rate") return refuse(deps, 429, "delete-rate");
  if (verdict !== "ok") return refuse(deps, 503, "delete-full");
  await bucket.put(tombstoneKey(id), day(deps.now()));
  if ((await bucket.head(labelsKey(id))) !== null) await deleteObjects(bucket, id);
  return new Response(null, { status: 204 });
}

async function deleteObjects(bucket: Store, id: string): Promise<void> {
  await bucket.delete(photoKey(id));
  await bucket.delete(labelsKey(id));
}

async function readCapped(request: Request): Promise<Uint8Array | null> {
  const declared = Number(request.headers.get("content-length") ?? "0");
  if (declared > MAX_BODY) return null;
  if (request.body === null) return new Uint8Array();
  const reader = request.body.getReader();
  const chunks: Uint8Array[] = [];
  let total = 0;
  for (;;) {
    const { done, value } = await reader.read();
    if (done) break;
    total += value.length;
    if (total > MAX_BODY) {
      await reader.cancel();
      return null;
    }
    chunks.push(value);
  }
  const body = new Uint8Array(total);
  let at = 0;
  for (const chunk of chunks) {
    body.set(chunk, at);
    at += chunk.length;
  }
  return body;
}

async function multipart(request: Request, body: Uint8Array): Promise<{ photo: Uint8Array; labels: unknown } | null> {
  const type = request.headers.get("content-type") ?? "";
  if (!type.toLowerCase().startsWith("multipart/form-data")) return null;
  let form: FormData;
  try {
    form = await new Response(body, { headers: { "content-type": type } }).formData();
  } catch {
    return null;
  }
  const names = [...form.keys()];
  if (names.length !== 2 || !names.includes("photo") || !names.includes("labels")) return null;
  const photo = form.get("photo");
  const labels = form.get("labels");
  if (photo === null || typeof photo === "string" || labels === null) return null;
  try {
    const text = typeof labels === "string" ? labels : await labels.text();
    return { photo: new Uint8Array(await photo.arrayBuffer()), labels: JSON.parse(text) };
  } catch {
    return null;
  }
}

function refuse(deps: Deps, status: number, word: Refusal): Response {
  deps.refusals.writeDataPoint({ blobs: [word, day(deps.now())] });
  return new Response(JSON.stringify({ refusal: word }), {
    status,
    headers: { "content-type": "application/json", [REFUSAL_HEADER]: word },
  });
}

function created(id: string): Response {
  return new Response(JSON.stringify({ id }), {
    status: 201,
    headers: { "content-type": "application/json" },
  });
}

/** An IPv6 sender holds a whole /64, so it is counted as one. */
export function clientIp(request: Request): string {
  const ip = request.headers.get("cf-connecting-ip") ?? "unknown";
  if (!ip.includes(":")) return ip;
  const [head, tail] = ip.split("::");
  const left = head ? head.split(":") : [];
  const right = tail ? tail.split(":") : [];
  const groups = tail === undefined ? left : [...left, ...Array(8 - left.length - right.length).fill("0"), ...right];
  return `${groups.slice(0, 4).map((g) => parseInt(g, 16).toString(16)).join(":")}::/64`;
}

function day(at: Date): string {
  return at.toISOString().slice(0, 10);
}

async function sha256(bytes: Uint8Array<ArrayBuffer>): Promise<string> {
  return hex(new Uint8Array(await crypto.subtle.digest("SHA-256", bytes)));
}

function sameHex(a: string, b: string): boolean {
  if (a.length !== b.length) return false;
  let diff = 0;
  for (let i = 0; i < a.length; i++) diff |= a.charCodeAt(i) ^ b.charCodeAt(i);
  return diff === 0;
}
