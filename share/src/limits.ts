export const UPLOADS_PER_IP_HOUR = 20;
export const UPLOADS_PER_DAY = 1_000;
export const UNKNOWN_DELETES_PER_IP_HOUR = 100;
export const UNKNOWN_DELETES_PER_DAY = 5_000;

export type Kind = "upload" | "delete";
export type Verdict = "ok" | "rate" | "full" | "delete-rate" | "delete-full";

export interface CounterStore {
  get<T>(key: string): Promise<T | undefined>;
  put<T>(key: string, value: T): Promise<void>;
  delete(keys: string[]): Promise<number>;
  list<T>(options: { prefix: string }): Promise<Map<string, T>>;
}

interface DayCount {
  day: string;
  count: number;
}

const HOUR_MS = 3_600_000;

const LIMITS: Record<Kind, { perIp: number; perDay: number; rate: Verdict; full: Verdict }> = {
  upload: { perIp: UPLOADS_PER_IP_HOUR, perDay: UPLOADS_PER_DAY, rate: "rate", full: "full" },
  delete: {
    perIp: UNKNOWN_DELETES_PER_IP_HOUR,
    perDay: UNKNOWN_DELETES_PER_DAY,
    rate: "delete-rate",
    full: "delete-full",
  },
};

/**
 * Per-IP counts live only in this instance's memory, keyed by an HMAC of the address under a key
 * made for the current clock hour and never written anywhere; only the daily counts are stored. An
 * evicted instance starts the hour's counts again (phase-S.md §7).
 */
export class LimitCounter {
  private readonly store: CounterStore;
  private readonly now: () => number;
  private hour = -1;
  private key: Promise<CryptoKey> | undefined;
  private readonly perIp = new Map<string, number>();

  constructor(store: CounterStore, now: () => number = Date.now) {
    this.store = store;
    this.now = now;
  }

  async admit(kind: Kind, ip: string): Promise<Verdict> {
    const at = this.now();
    const limits = LIMITS[kind];
    const ipKey = `${kind}:${await this.hash(ip, Math.floor(at / HOUR_MS))}`;
    const day = new Date(at).toISOString().slice(0, 10);
    const dayKey = `day:${kind}`;
    const stored = await this.store.get<DayCount>(dayKey);
    const perIp = this.perIp.get(ipKey) ?? 0;
    if (perIp >= limits.perIp) return limits.rate;
    const perDay = stored?.day === day ? stored.count : 0;
    if (perDay >= limits.perDay) return limits.full;
    this.perIp.set(ipKey, perIp + 1);
    await this.store.put<DayCount>(dayKey, { day, count: perDay + 1 });
    return "ok";
  }

  private async hash(ip: string, hour: number): Promise<string> {
    if (this.key === undefined || this.hour !== hour) {
      this.hour = hour;
      this.perIp.clear();
      this.key = crypto.subtle.generateKey({ name: "HMAC", hash: "SHA-256" }, false, ["sign"]) as Promise<CryptoKey>;
    }
    const signature = await crypto.subtle.sign("HMAC", await this.key, new TextEncoder().encode(ip));
    return hex(new Uint8Array(signature));
  }
}

/** The first build stored the hour's key and per-address HMACs; this deletes any it left. */
export async function forgetStoredAddresses(store: CounterStore): Promise<void> {
  const keys = ["hour", ...(await store.list({ prefix: "ip:" })).keys()];
  for (let i = 0; i < keys.length; i += 128) await store.delete(keys.slice(i, i + 128));
}

export function hex(bytes: Uint8Array): string {
  return Array.from(bytes, (b) => b.toString(16).padStart(2, "0")).join("");
}

export function fromHex(text: string): Uint8Array<ArrayBuffer> {
  const bytes = new Uint8Array(text.length / 2);
  for (let i = 0; i < bytes.length; i++) bytes[i] = parseInt(text.slice(2 * i, 2 * i + 2), 16);
  return bytes;
}
