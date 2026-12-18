import { describe, expect, it, vi } from "vitest";
import { handleRequest, validMessages, type Env } from "./index";

function mockEnv() {
  const values = new Map<string, string>();
  const env: Env = {
    JARVIS_ACCESS_TOKEN: "a-very-long-test-access-token-for-jarvis",
    RATE_LIMITS: {
      get: async (key) => values.get(key) ?? null,
      put: async (key, value) => { values.set(key, value); }
    },
    AI: {
      run: vi.fn(async () => ({ response: "A model response." }))
    }
  };
  return env;
}

function request(body: unknown, token = "a-very-long-test-access-token-for-jarvis") {
  return new Request("https://jarvis.example.workers.dev/v1/chat", {
    method: "POST",
    headers: {
      "content-type": "application/json",
      ...(token ? { authorization: `Bearer ${token}` } : {})
    },
    body: JSON.stringify(body)
  });
}

describe("JARVIS Worker API", () => {
  it("accepts only bounded chat message arrays", () => {
    expect(validMessages([{ role: "user", content: "Explain SHM." }])).toBe(true);
    expect(validMessages([{ role: "tool", content: "run this" }])).toBe(false);
    expect(validMessages([])).toBe(false);
    expect(validMessages([{ role: "user", content: "x".repeat(8001) }])).toBe(false);
  });

  it("rejects requests without authentication", async () => {
    const response = await handleRequest(request({ messages: [{ role: "user", content: "hi" }] }, ""), mockEnv());
    expect(response.status).toBe(401);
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

  it("applies the per-token request window", async () => {
    const env = mockEnv();
    let last: Response | undefined;
    for (let i = 0; i < 11; i++) {
      last = await handleRequest(request({ messages: [{ role: "user", content: "hello" }] }), env);
    }
    expect(last?.status).toBe(429);
  });
});
