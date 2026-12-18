type ChatMessage = { role: "system" | "user" | "assistant"; content: string };

export interface Env {
  AI: {
    run(model: string, input: { messages: ChatMessage[]; max_tokens: number }, options?: { rejectIfBusy?: boolean }): Promise<unknown>;
  };
  JARVIS_ACCESS_TOKEN: string;
  RATE_LIMITS: {
    get(key: string): Promise<string | null>;
    put(key: string, value: string, options?: { expirationTtl?: number }): Promise<void>;
  };
  ALLOWED_ORIGIN?: string;
}

const MODEL = "@cf/zai-org/glm-4.7-flash";
const MAX_BODY_BYTES = 32_000;
const MAX_MESSAGES = 20;
const MAX_MESSAGE_CHARS = 8_000;
const WINDOW_SECONDS = 3600;
const MAX_REQUESTS_PER_WINDOW = 30;

const json = (body: unknown, status = 200, origin = "*") =>
  new Response(JSON.stringify(body), {
    status,
    headers: {
      "content-type": "application/json; charset=utf-8",
      "cache-control": "no-store",
      "access-control-allow-origin": origin,
      "access-control-allow-methods": "POST, OPTIONS",
      "access-control-allow-headers": "authorization, content-type",
      "vary": "origin"
    }
  });

export function validMessages(value: unknown): value is ChatMessage[] {
  if (!Array.isArray(value) || value.length < 1 || value.length > MAX_MESSAGES) return false;
  return value.every((item) =>
    item && typeof item === "object" &&
    ["system", "user", "assistant"].includes((item as ChatMessage).role) &&
    typeof (item as ChatMessage).content === "string" &&
    (item as ChatMessage).content.trim().length > 0 &&
    (item as ChatMessage).content.length <= MAX_MESSAGE_CHARS
  );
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

async function rateLimited(env: Env, key: string): Promise<boolean> {
  const bucket = Math.floor(Date.now() / (WINDOW_SECONDS * 1000));
  const storageKey = `minute:${key}:${bucket}`;
  const current = Number(await env.RATE_LIMITS.get(storageKey) ?? "0");
  if (current >= MAX_REQUESTS_PER_WINDOW) return true;
  await env.RATE_LIMITS.put(storageKey, String(current + 1), { expirationTtl: WINDOW_SECONDS * 2 });
  return false;
}

export async function handleRequest(request: Request, env: Env): Promise<Response> {
    const origin = request.headers.get("origin") ?? "";
    const allowedOrigin = env.ALLOWED_ORIGIN || "*";
    if (request.method === "OPTIONS") {
      return new Response(null, { status: 204, headers: {
        "access-control-allow-origin": allowedOrigin === "*" ? "*" : allowedOrigin,
        "access-control-allow-methods": "POST, OPTIONS",
        "access-control-allow-headers": "authorization, content-type",
        "access-control-max-age": "86400"
      }});
    }
    if (request.method !== "POST" || new URL(request.url).pathname !== "/v1/chat") {
      return json({ error: "not_found" }, 404, allowedOrigin);
    }
    if (allowedOrigin !== "*" && origin && origin !== allowedOrigin) {
      return json({ error: "origin_not_allowed" }, 403, allowedOrigin);
    }
    const auth = request.headers.get("authorization") ?? "";
    if (!auth.startsWith("Bearer ") || !env.JARVIS_ACCESS_TOKEN) {
      return json({ error: "unauthorized" }, 401, allowedOrigin);
    }
    const suppliedHash = await sha256(auth.slice(7));
    const expectedHash = await sha256(env.JARVIS_ACCESS_TOKEN);
    if (!safeEqual(suppliedHash, expectedHash)) {
      return json({ error: "unauthorized" }, 401, allowedOrigin);
    }
    const clientKey = await sha256(auth.slice(7));
    if (await rateLimited(env, clientKey)) {
      return json({ error: "rate_limited", retry_after_seconds: WINDOW_SECONDS }, 429, allowedOrigin);
    }
    const declaredLength = Number(request.headers.get("content-length") ?? "0");
    if (declaredLength > MAX_BODY_BYTES) return json({ error: "request_too_large" }, 413, allowedOrigin);

    let payload: { messages?: unknown; max_output_tokens?: number };
    try {
      const raw = await request.text();
      if (new TextEncoder().encode(raw).byteLength > MAX_BODY_BYTES) {
        return json({ error: "request_too_large" }, 413, allowedOrigin);
      }
      payload = JSON.parse(raw);
    } catch {
      return json({ error: "invalid_json" }, 400, allowedOrigin);
    }
    if (!validMessages(payload.messages)) return json({ error: "invalid_messages" }, 400, allowedOrigin);

    const requestedTokens = Number(payload.max_output_tokens ?? 900);
    const maxTokens = Number.isFinite(requestedTokens)
      ? Math.min(Math.max(Math.floor(requestedTokens), 64), 1200)
      : 900;
    try {
      if (request.signal.aborted) return json({ error: "request_cancelled" }, 408, allowedOrigin);
      const result = await env.AI.run(MODEL, {
        messages: payload.messages,
        max_tokens: maxTokens
      }, { rejectIfBusy: true });
      if (request.signal.aborted) return json({ error: "request_cancelled" }, 408, allowedOrigin);
      const answer = typeof result === "object" && result !== null && "response" in result
        ? String((result as { response: unknown }).response ?? "").trim()
        : "";
      if (!answer) return json({ error: "empty_model_response" }, 502, allowedOrigin);
      return json({ text: answer, provider_id: "cloudflare-workers-ai", model_id: MODEL }, 200, allowedOrigin);
    } catch (error) {
      if (request.signal.aborted) return json({ error: "request_cancelled" }, 408, allowedOrigin);
      return json({ error: "provider_unavailable" }, 503, allowedOrigin);
    }
  }
};

export default {
  fetch: handleRequest
};
