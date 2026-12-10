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

interface HourState {
  hour: number;
  key: string;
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
 * Per-IP counts are keyed by an HMAC of the address under a key made for the current clock hour;
 * the key and every count are deleted when the hour turns, so nothing kept can be tied back to an
 * address after it.
 */
export class LimitCounter {
  private readonly store: CounterStore;
  private readonly now: () => number;

  constructor(store: CounterStore, now: () => number = Date.now) {
    this.store = store;
    this.now = now;
  }

  async admit(kind: Kind, ip: string): Promise<Verdict> {
    const at = this.now();
    const limits = LIMITS[kind];
    const ipKey = `ip:${kind}:${await this.hash(ip, Math.floor(at / HOUR_MS))}`;
    const perIp = (await this.store.get<number>(ipKey)) ?? 0;
    if (perIp >= limits.perIp) return limits.rate;
    const day = new Date(at).toISOString().slice(0, 10);
    const dayKey = `day:${kind}`;
    const stored = await this.store.get<DayCount>(dayKey);
    const perDay = stored?.day === day ? stored.count : 0;
    if (perDay >= limits.perDay) return limits.full;
    await this.store.put(ipKey, perIp + 1);
    await this.store.put<DayCount>(dayKey, { day, count: perDay + 1 });
    return "ok";
  }

  private async hash(ip: string, hour: number): Promise<string> {
    let state = await this.store.get<HourState>("hour");
    if (state?.hour !== hour) {
      const stale = [...(await this.store.list({ prefix: "ip:" })).keys()];
      for (let i = 0; i < stale.length; i += 128) await this.store.delete(stale.slice(i, i + 128));
      state = { hour, key: hex(crypto.getRandomValues(new Uint8Array(32))) };
      await this.store.put("hour", state);
    }
    const key = await crypto.subtle.importKey(
      "raw",
      fromHex(state.key),
      { name: "HMAC", hash: "SHA-256" },
      false,
      ["sign"],
    );
    return hex(new Uint8Array(await crypto.subtle.sign("HMAC", key, new TextEncoder().encode(ip))));
  }
}

export function hex(bytes: Uint8Array): string {
  return Array.from(bytes, (b) => b.toString(16).padStart(2, "0")).join("");
}

export function fromHex(text: string): Uint8Array<ArrayBuffer> {
  const bytes = new Uint8Array(text.length / 2);
  for (let i = 0; i < bytes.length; i++) bytes[i] = parseInt(text.slice(2 * i, 2 * i + 2), 16);
  return bytes;
}
