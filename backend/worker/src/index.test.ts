import { describe, expect, it, vi } from "vitest";
import { handleRequest, validMessages, readBoundedBody, RateLimiterDO, type Env } from "./index";

function mockEnv() {
  const counts = new Map<string, number>();
  const env: Env = {
    JARVIS_ACCESS_TOKEN: "a-very-long-test-access-token-for-jarvis",
    RATE_LIMITER: {
      idFromName: (name) => name,
      get: (id) => ({
        fetch: async (_input, init) => {
          const body = JSON.parse(String(init?.body ?? "{}")) as { limit: number; windowSeconds: number };
          const key = String(id);
          const count = counts.get(key) ?? 0;
          if (count >= body.limit) return Response.json({ allowed: false });
          counts.set(key, count + 1);
          return Response.json({ allowed: true });
        }
      })
    },
    AI: {
      run: vi.fn(async () => ({ response: "A model response." }))
    }
  };
  return env;
}

function request(
  body: unknown,
  token = "a-very-long-test-access-token-for-jarvis",
  headers: Record<string, string> = {}
) {
  return new Request("https://jarvis.example.workers.dev/v1/chat", {
    method: "POST",
    headers: {
      "content-type": "application/json",
      ...(token ? { authorization: `Bearer ${token}` } : {}),
      ...headers
    },
    body: JSON.stringify(body)
  });
}

describe("JARVIS Worker API", () => {
  it("accepts only bounded alternating chat messages", () => {
    expect(validMessages([{ role: "user", content: "Explain SHM." }])).toBe(true);
    expect(validMessages([{ role: "system", content: "Tutor" }, { role: "user", content: "Explain SHM." }])).toBe(true);
    expect(validMessages([{ role: "tool", content: "run this" }])).toBe(false);
    expect(validMessages([{ role: "assistant", content: "unsolicited" }])).toBe(false);
    expect(validMessages([{ role: "user", content: "one" }, { role: "user", content: "two" }])).toBe(false);
    expect(validMessages([])).toBe(false);
    expect(validMessages([{ role: "user", content: "x".repeat(8001) }])).toBe(false);
  });

  it("stops reading a chunked request as soon as the byte limit is exceeded", async () => {
    let cancelled = false;
    const stream = new ReadableStream<Uint8Array>({
      pull(controller) {
        controller.enqueue(new Uint8Array(16_001));
        if (cancelled) controller.close();
      },
      cancel() { cancelled = true; }
    });
    const oversized = new Request("https://jarvis.example.workers.dev/v1/chat", {
      method: "POST",
      headers: {
        "content-type": "application/json",
        authorization: "Bearer a-very-long-test-access-token-for-jarvis"
      },
      body: stream,
      duplex: "half"
    } as RequestInit);
    const env = mockEnv();
    const response = await handleRequest(oversized, env);
    expect(response.status).toBe(413);
    expect(env.AI.run).not.toHaveBeenCalled();
  });

  it("rejects invalid UTF-8 request bodies", async () => {
    const requestWithInvalidUtf8 = new Request("https://jarvis.example.workers.dev/v1/chat", {
      method: "POST",
      headers: {
        "content-type": "application/json",
        authorization: "Bearer a-very-long-test-access-token-for-jarvis"
      },
      body: new Uint8Array([0xff, 0xfe])
    });
    const response = await handleRequest(requestWithInvalidUtf8, mockEnv());
    expect(response.status).toBe(400);
    expect(await response.json()).toMatchObject({ error: "invalid_body_encoding" });
  });

  it("reads a body exactly at the configured byte limit", async () => {
    const requestAtLimit = new Request("https://jarvis.example.workers.dev", {
      method: "POST",
      body: "12345"
    });
    expect(await readBoundedBody(requestAtLimit, 5)).toEqual({ ok: true, text: "12345" });
  });

  it("rejects requests without authentication", async () => {
    const response = await handleRequest(request({ messages: [{ role: "user", content: "hi" }] }, ""), mockEnv());
    expect(response.status).toBe(401);
  });

  it("rejects short server-side tokens and malformed content types", async () => {
    const env = mockEnv();
    env.JARVIS_ACCESS_TOKEN = "short";
    expect((await handleRequest(request({ messages: [{ role: "user", content: "hi" }] }), env)).status).toBe(401);
    const wrongType = new Request("https://jarvis.example.workers.dev/v1/chat", {
      method: "POST",
      headers: { authorization: "Bearer a-very-long-test-access-token-for-jarvis", "content-type": "text/plain" },
      body: "hello"
    });
    expect((await handleRequest(wrongType, mockEnv())).status).toBe(415);
  });

  it("forwards a valid authenticated chat and normalizes the response", async () => {
    const env = mockEnv();
    const response = await handleRequest(request({
      messages: [{ role: "user", content: "Explain SHM." }],
      max_output_tokens: 500
    }), env);
    expect(response.status).toBe(200);
    expect(await response.json()).toMatchObject({
      text: "A model response.",
      provider_id: "cloudflare-workers-ai"
    });
    expect(env.AI.run).toHaveBeenCalledTimes(1);
  });

  it("applies a per-token request window", async () => {
    const env = mockEnv();
    let last: Response | undefined;
    for (let i = 0; i < 31; i++) {
      last = await handleRequest(request({ messages: [{ role: "user", content: "hello" }] }), env);
    }
    expect(last?.status).toBe(429);
  });

  it("fails closed when the durable rate limiter is unavailable", async () => {
    const env = mockEnv();
    env.RATE_LIMITER = {
      idFromName: (name) => name,
      get: () => ({ fetch: async () => new Response("unavailable", { status: 500 }) })
    };
    const response = await handleRequest(request({ messages: [{ role: "user", content: "hello" }] }), env);
    expect(response.status).toBe(503);
    expect(env.AI.run).not.toHaveBeenCalled();
  });

  it("rejects unconfigured and wildcard browser origins", async () => {
    const env = mockEnv();
    const originRequest = request({ messages: [{ role: "user", content: "hello" }] }, undefined as never, { origin: "https://evil.example" });
    expect((await handleRequest(originRequest, env)).status).toBe(403);
    env.ALLOWED_ORIGIN = "*";
    expect((await handleRequest(originRequest, env)).status).toBe(403);
  });

  it("allows only the configured browser origin", async () => {
    const env = mockEnv();
    env.ALLOWED_ORIGIN = "https://jarvis.example";
    const allowed = request({ messages: [{ role: "user", content: "hello" }] }, "a-very-long-test-access-token-for-jarvis", { origin: "https://jarvis.example" });
    const response = await handleRequest(allowed, env);
    expect(response.status).toBe(200);
    expect(response.headers.get("access-control-allow-origin")).toBe("https://jarvis.example");
  });

  it("serializes durable rate-limit counter updates transactionally", async () => {
    const values = new Map<string, unknown>();
    const state = {
      storage: {
        transaction: async <T>(fn: (tx: { get<U>(key: string): Promise<U | undefined>; put(key: string, value: unknown): Promise<void> }) => Promise<T>) =>
          fn({
            get: async <U>(key: string) => values.get(key) as U | undefined,
            put: async (key: string, value: unknown) => { values.set(key, value); }
          })
      }
    };
    const limiter = new RateLimiterDO(state);
    const call = () => limiter.fetch(new Request("https://rate-limiter.internal/check", {
      method: "POST",
      headers: { "content-type": "application/json" },
      body: JSON.stringify({ limit: 2, windowSeconds: 3600 })
    }));
    expect((await (await call()).json()).allowed).toBe(true);
    expect((await (await call()).json()).allowed).toBe(true);
    expect((await (await call()).json()).allowed).toBe(false);
  });
});
