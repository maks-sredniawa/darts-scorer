import { DurableObject } from "cloudflare:workers";
import { handle } from "./handler.ts";
import { LimitCounter, type Kind, type Verdict } from "./limits.ts";

export interface Env {
  BUCKET: R2Bucket;
  LIMITS: DurableObjectNamespace<Limits>;
  REFUSALS: AnalyticsEngineDataset;
  SENDING_PAUSED?: string;
}

export class Limits extends DurableObject<Env> {
  private readonly counter = new LimitCounter({
    get: (key) => this.ctx.storage.get(key),
    put: (key, value) => this.ctx.storage.put(key, value),
    delete: (keys) => this.ctx.storage.delete(keys),
    list: (options) => this.ctx.storage.list(options),
  });

  admit(kind: Kind, ip: string): Promise<Verdict> {
    return this.counter.admit(kind, ip);
  }
}

export default {
  fetch(request, env): Promise<Response> {
    return handle(request, {
      bucket: env.BUCKET,
      limits: env.LIMITS.jurisdiction("eu").getByName("limits"),
      refusals: env.REFUSALS,
      paused: env.SENDING_PAUSED === "true",
      now: () => new Date(),
    });
  },
} satisfies ExportedHandler<Env>;
