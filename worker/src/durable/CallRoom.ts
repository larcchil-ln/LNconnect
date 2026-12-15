import { DurableObject } from "cloudflare:workers";
import type { Env } from "../types";

/**
 * CallRoom Durable Object (WebRTC call state & 45s timeout foundation; expanded in Fase 5).
 */
export class CallRoom extends DurableObject<Env> {
  async fetch(_request: Request): Promise<Response> {
    return Response.json({ ok: true });
  }

  async alarm(): Promise<void> {
    // Fase 5 handles unanswered call timeout cleanup
  }
}
