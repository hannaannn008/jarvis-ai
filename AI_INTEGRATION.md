# JARVIS AI integration — Phase 1 implementation

## Architecture now present in the feature branch

- `AiProvider`, `AiRequest`, `AiResponse` and `AiConversationEngine` provide a provider-neutral contract.
- `AiRuntime` serializes requests and shares bounded in-memory conversation context between typed messages and voice transcripts.
- `CloudflareWorkerProvider` calls the normalized HTTPS Worker endpoint. OkHttp timeouts and coroutine cancellation cancel the active HTTP call.
- `AiBackendSettings` encrypts the Worker access token with AES-GCM using a non-exportable Android Keystore key.
- `MainActivity` sends typed messages through `AiRuntime` and displays replies.
- `VoiceSessionService` sends recognized commands through that same `AiRuntime`, speaks successful responses through the existing TTS engine, and broadcasts replies to the activity.
- The existing holographic avatar receives LISTENING, THINKING, SPEAKING and ERROR states.
- Local guardian/intervention logic remains independent of remote AI.

## Backend

The backend source is in `backend/worker` and uses Cloudflare Workers AI with the allow-listed model `@cf/zai-org/glm-4.7-flash`. Provider inference credentials are managed by Cloudflare's AI binding; the Android app does not contain a provider key.

The Worker requires:
- `JARVIS_ACCESS_TOKEN` configured as a Worker secret.
- `RATE_LIMITS` KV namespace.
- Workers AI enabled for the Cloudflare account.
- HTTPS deployment URL.

See `backend/worker/README.md` for deployment and API details.

## Android setup after deployment

In JARVIS, open **CONFIGURE AI BACKEND**:
- Worker URL: the HTTPS origin assigned by Cloudflare, without `/v1/chat`.
- Worker access token: the same secret configured as `JARVIS_ACCESS_TOKEN`.

The token is encrypted locally by Android Keystore. Never commit it or paste it into source files.

## API contract

`POST /v1/chat`

Header: `Authorization: Bearer <token>`

Body:
```json
{
  "messages": [
    {"role": "user", "content": "Explain simple harmonic motion."}
  ],
  "max_output_tokens": 900
}
```

Response:
```json
{
  "text": "The model response",
  "provider_id": "cloudflare-workers-ai",
  "model_id": "@cf/zai-org/glm-4.7-flash"
}
```

## Security and limitations

- The Worker validates method/path, bearer token, message roles, message count, per-message length, body size and output token bounds.
- It applies a KV-backed limit of 10 requests per token per 60-second bucket. KV is eventually consistent and concurrent increments may race; treat this as best-effort protection, not a billing-grade quota.
- The Worker never returns provider exception details.
- Android requires HTTPS and applies connection/read/call timeouts. Coroutine cancellation cancels the HTTP call.
- Conversation context is in memory and bounded; it is not long-term memory.
- Local focus enforcement does not call the AI service and cannot be modified by model output.
- The model is not granted device-control tools or direct Hold Fast policy access.
- A real provider response has not yet been verified because the Worker has not been deployed and configured.

## External blockers

A real end-to-end AI response requires the owner to authenticate to Cloudflare, create a KV namespace, deploy the Worker, set the Worker secret and enter the Worker URL/token in JARVIS. Physical-device testing is also required for microphone and TTS behaviour.
