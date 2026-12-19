type ChatMessage = { role: "system" | "user" | "assistant"; content: string };

type RateLimitTransaction = {
  get<T>(key: string): Promise<T | undefined>;
  put(key: string, value: unknown): Promise<void>;
};
type RateLimitStorage = {
  transaction<T>(closure: (transaction: RateLimitTransaction) => Promise<T>): Promise<T>;
};
type RateLimitState = { storage: RateLimitStorage };
type RateLimitNamespace = {
  idFromName(name: string): unknown;
  get(id: unknown): { fetch(input: RequestInfo | URL, init?: RequestInit): Promise<Response> };
};

export interface Env {
  AI: {
    run(model: string, input: { messages: ChatMessage[]; max_tokens: number }, options?: { rejectIfBusy?: boolean }): Promise<unknown>;
  };
  JARVIS_ACCESS_TOKEN: string;
  RATE_LIMITER: RateLimitNamespace;
  /** Optional exact browser origin. Native Android requests normally have no Origin header. */
  ALLOWED_ORIGIN?: string;
}

const MODEL = "@cf/zai-org/glm-4.7-flash";
const MAX_BODY_BYTES = 32_000;
const MAX_MESSAGES = 21;
const MAX_MESSAGE_CHARS = 8_000;
const WINDOW_SECONDS = 3600;
const MAX_REQUESTS_PER_WINDOW = 30;
const MAX_OUTPUT_CHARS = 16_000;
const COUNTER_KEY = "hourly-counter";

const json = (body: unknown, status = 200, origin?: string) => {
  const headers = new Headers({
    "content-type": "application/json; charset=utf-8",
    "cache-control": "no-store",
    "x-content-type-options": "nosniff",
    "referrer-policy": "no-referrer"
  });
  if (origin) {
    headers.set("access-control-allow-origin", origin);
    headers.set("vary", "Origin");
  }
  return new Response(JSON.stringify(body), { status, headers });
};

type BoundedBodyResult =
  | { ok: true; text: string }
  | { ok: false; reason: "too_large" | "invalid_encoding" | "read_error" };

/** Reads at most maxBytes from the request stream; never buffers an unbounded body. */
export async function readBoundedBody(request: Request, maxBytes: number): Promise<BoundedBodyResult> {
  if (!Number.isSafeInteger(maxBytes) || maxBytes < 0) {
    throw new RangeError("maxBytes must be a non-negative safe integer");
  }
  const reader = request.body?.getReader();
  if (!reader) return { ok: true, text: "" };
  const chunks: Uint8Array[] = [];
  let totalBytes = 0;
  try {
    while (true) {
      const { done, value } = await reader.read();
      if (done) break;
      if (!value) continue;
      totalBytes += value.byteLength;
      if (totalBytes > maxBytes) {
        await reader.cancel("request body exceeds configured limit").catch(() => undefined);
        return { ok: false, reason: "too_large" };
      }
      chunks.push(value);
    }
    const bytes = new Uint8Array(totalBytes);
    let offset = 0;
    for (const chunk of chunks) {
      bytes.set(chunk, offset);
      offset += chunk.byteLength;
    }
    try {
      return { ok: true, text: new TextDecoder("utf-8", { fatal: true }).decode(bytes) };
    } catch {
      return { ok: false, reason: "invalid_encoding" };
    }
  } catch {
    await reader.cancel().catch(() => undefined);
    return { ok: false, reason: "read_error" };
  } finally {
    try { reader.releaseLock(); } catch { /* reader may already be released */ }
  }
}

export function validMessages(value: unknown): value is ChatMessage[] {
  if (!Array.isArray(value) || value.length < 1 || value.length > MAX_MESSAGES) return false;
  if (!value.every((item) =>
    item && typeof item === "object" &&
    ["system", "user", "assistant"].includes((item as ChatMessage).role) &&
    typeof (item as ChatMessage).content === "string" &&
    (item as ChatMessage).content.trim().length > 0 &&
    (item as ChatMessage).content.length <= MAX_MESSAGE_CHARS
  )) return false;

  const messages = value as ChatMessage[];
  let index = 0;
  if (messages[0].role === "system") index = 1;
  if (index >= messages.length) return false;
  for (let i = index; i < messages.length; i++) {
    const expected = (i - index) % 2 === 0 ? "user" : "assistant";
    if (messages[i].role !== expected) return false;
  }
  return messages[messages.length - 1].role === "user";
}

async function sha256(value: string): Promise<string> {
  const bytes = await crypto.subtle.digest("SHA-256", new TextEncoder().encode(value));
  return [...new Uint8Array(bytes)].map((b) => b.toString(16).padStart(2, "0")).join("");
}

export function safeEqual(a: string, b: string): boolean {
  if (a.length !== b.length) return false;
  let diff = 0;
  for (let i = 0; i < a.length; i++) diff |= a.charCodeAt(i) ^ b.charCodeAt(i);
  return diff === 0;
}

async function checkRateLimit(env: Env, tokenHash: string): Promise<boolean | null> {
  try {
    const id = env.RATE_LIMITER.idFromName(tokenHash);
    const stub = env.RATE_LIMITER.get(id);
    const response = await stub.fetch("https://rate-limiter.internal/check", {
      method: "POST",
      headers: { "content-type": "application/json" },
      body: JSON.stringify({ limit: MAX_REQUESTS_PER_WINDOW, windowSeconds: WINDOW_SECONDS })
    });
    if (!response.ok) return null;
    const result = await response.json() as { allowed?: unknown };
    return result.allowed === true;
  } catch {
    // Fail closed: a rate-limiter outage must not silently remove the abuse limit.
    return null;
  }
}

/** One Durable Object per hashed bearer token; transactional counter updates avoid KV races. */
export class RateLimiterDO {
  constructor(private readonly state: RateLimitState) {}

  async fetch(request: Request): Promise<Response> {
    if (request.method !== "POST" || new URL(request.url).pathname !== "/check") {
      return new Response("Not found", { status: 404 });
    }
    let input: { limit?: number; windowSeconds?: number };
    try {
      input = await request.json() as { limit?: number; windowSeconds?: number };
    } catch {
      return new Response("Bad request", { status: 400 });
    }
    const limit = Math.floor(Number(input.limit));
    const windowSeconds = Math.floor(Number(input.windowSeconds));
    if (!Number.isFinite(limit) || limit < 1 || limit > 1000 ||
        !Number.isFinite(windowSeconds) || windowSeconds < 60 || windowSeconds > 86400) {
      return new Response("Bad request", { status: 400 });
    }
    const bucket = Math.floor(Date.now() / (windowSeconds * 1000));
    const allowed = await this.state.storage.transaction(async (transaction) => {
      const current = await transaction.get<{ bucket: number; count: number }>(COUNTER_KEY);
      const count = current?.bucket === bucket ? current.count : 0;
      if (count >= limit) return false;
      await transaction.put(COUNTER_KEY, { bucket, count: count + 1 });
      return true;
    });
    return Response.json({ allowed });
  }
}

export async function handleRequest(request: Request, env: Env): Promise<Response> {
  const origin = request.headers.get("origin") ?? "";
  const configuredOrigin = (env.ALLOWED_ORIGIN ?? "").trim();

  if (origin) {
    if (!configuredOrigin || configuredOrigin === "*" || origin !== configuredOrigin) {
      return json({ error: "origin_not_allowed" }, 403);
    }
  }
  if (request.method === "OPTIONS") {
    if (!origin || !configuredOrigin || origin !== configuredOrigin) {
      return new Response(null, { status: 403 });
    }
    return new Response(null, { status: 204, headers: {
      "access-control-allow-origin": configuredOrigin,
      "access-control-allow-methods": "POST, OPTIONS",
      "access-control-allow-headers": "authorization, content-type",
      "access-control-max-age": "86400",
      "vary": "Origin"
    }});
  }
  const responseOrigin = origin ? configuredOrigin : undefined;
  const respond = (body: unknown, status = 200) => json(body, status, responseOrigin);
  if (request.method !== "POST" || new URL(request.url).pathname !== "/v1/chat") {
    return respond({ error: "not_found" }, 404);
  }
  const contentType = (request.headers.get("content-type") ?? "").split(";")[0].trim().toLowerCase();
  if (contentType !== "application/json") {
    return respond({ error: "unsupported_media_type" }, 415);
  }
  const auth = request.headers.get("authorization") ?? "";
  if (!auth.startsWith("Bearer ") || auth.length <= 7 || !env.JARVIS_ACCESS_TOKEN ||
      env.JARVIS_ACCESS_TOKEN.length < 32) {
    return respond({ error: "unauthorized" }, 401);
  }
  const suppliedToken = auth.slice(7);
  if (suppliedToken.trim() !== suppliedToken || /\\s/.test(suppliedToken)) {
    return respond({ error: "unauthorized" }, 401);
  }
  const suppliedHash = await sha256(suppliedToken);
  const expectedHash = await sha256(env.JARVIS_ACCESS_TOKEN);
  if (!safeEqual(suppliedHash, expectedHash)) return respond({ error: "unauthorized" }, 401);

  const declaredLengthHeader = request.headers.get("content-length");
  if (declaredLengthHeader !== null) {
    const declaredLength = Number(declaredLengthHeader);
    if (!Number.isFinite(declaredLength) || declaredLength < 0) return respond({ error: "invalid_content_length" }, 400);
    if (declaredLength > MAX_BODY_BYTES) return respond({ error: "request_too_large" }, 413);
  }

  const body = await readBoundedBody(request, MAX_BODY_BYTES);
  if (!body.ok) {
    return body.reason === "too_large"
      ? respond({ error: "request_too_large" }, 413)
      : respond({ error: body.reason === "invalid_encoding" ? "invalid_body_encoding" : "invalid_body" }, 400);
  }

  let payload: { messages?: unknown; max_output_tokens?: number };
  try {
    payload = JSON.parse(body.text) as { messages?: unknown; max_output_tokens?: number };
  } catch {
    return respond({ error: "invalid_json" }, 400);
  }
  if (!payload || typeof payload !== "object" || !validMessages(payload.messages)) {
    return respond({ error: "invalid_messages" }, 400);
  }

  const allowed = await checkRateLimit(env, suppliedHash);
  if (allowed === null) return respond({ error: "rate_limiter_unavailable" }, 503);
  if (!allowed) return respond({ error: "rate_limited", retry_after_seconds: WINDOW_SECONDS }, 429);

  const requestedTokens = Number(payload.max_output_tokens ?? 900);
  const maxTokens = Number.isFinite(requestedTokens)
    ? Math.min(Math.max(Math.floor(requestedTokens), 64), 1200)
    : 900;
  try {
    if (request.signal.aborted) return respond({ error: "request_cancelled" }, 408);
    const result = await env.AI.run(MODEL, {
      messages: payload.messages,
      max_tokens: maxTokens
    }, { rejectIfBusy: true });
    if (request.signal.aborted) return respond({ error: "request_cancelled" }, 408);
    const answer = typeof result === "object" && result !== null &&
      "response" in result && typeof (result as { response?: unknown }).response === "string"
      ? (result as { response: string }).response.trim()
      : "";
    if (!answer || answer.length > MAX_OUTPUT_CHARS) {
      return respond({ error: answer ? "provider_response_too_large" : "empty_model_response" }, 502);
    }
    return respond({ text: answer, provider_id: "cloudflare-workers-ai", model_id: MODEL }, 200);
  } catch {
    if (request.signal.aborted) return respond({ error: "request_cancelled" }, 408);
    return respond({ error: "provider_unavailable" }, 503);
  }
}

export default { fetch: handleRequest };
