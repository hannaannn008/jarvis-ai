# JARVIS HTTPS AI backend

Cloudflare Worker + Workers AI. The model runs server-side; no provider key is placed in the APK.

## Deploy

Requires a Cloudflare account with Workers AI enabled and Wrangler deployment permissions.

1. Configure the GitHub repository Actions secrets:
   - `CLOUDFLARE_API_TOKEN`: token scoped to this account with permission to deploy Workers, manage Worker secrets and deploy Durable Objects.
   - `CLOUDFLARE_ACCOUNT_ID`: Cloudflare account ID.
   - `JARVIS_ACCESS_TOKEN`: random private token of at least 32 characters. Do not reuse a password.
2. Open GitHub Actions → **Deploy JARVIS AI backend** → **Run workflow**.
3. The workflow installs Wrangler, sets the Worker secret and deploys the Worker plus the SQLite-backed Durable Object migration.
4. Copy the deployed Worker URL and configure JARVIS → **CONFIGURE AI BACKEND** with that URL and the same access token.

The workflow never prints the access token. Do not add secrets to source files, issues or pull requests. If the token is rotated, update the Worker secret and Android app setting together.

## API

`POST /v1/chat` with `Authorization: Bearer <your-token>` and JSON:
```json
{
  "messages": [
    {"role": "user", "content": "Explain simple harmonic motion."}
  ],
  "max_output_tokens": 900
}
```

The response is `{ "text": "...", "provider_id": "...", "model_id": "..." }`.

## Security controls

- Provider access is through the Worker AI binding; no provider API key is shipped to Android.
- The Worker requires a bearer token of at least 32 characters and verifies it without returning secret material.
- Body size, message count, message length, role order and output token count are bounded.
- Only POST `/v1/chat` and a valid JSON content type are accepted.
- Browser CORS is denied by default. If a browser client is ever added, configure one exact allowed origin; wildcard origins are rejected. Native Android requests normally omit the Origin header.
- Rate limiting uses one SQLite-backed Durable Object per hashed bearer token. Counter updates are transactional; the Worker fails closed with 503 if the limiter is unavailable. Default limit: 30 accepted requests per token per hour.
- Responses use `cache-control: no-store`, `nosniff`, and no-referrer headers.
- Provider output must be a string within the response size cap. Raw provider exceptions are never returned.
- The backend accepts chat messages only. It has no device-control, Hold Fast mutation or Sentinel-policy endpoint.

## Data and availability

Prompts and outputs are sent to Cloudflare Workers AI. Review Cloudflare's current data terms, model availability, quotas and billing before using personal or sensitive data. The Worker does not provide end-to-end encryption against the AI provider. Do not send passwords, authentication secrets or sensitive personal information.

Cloudflare service availability, free allocations and model catalog can change. A passing CI test does not establish a deployed live provider response. Verify the deployed Worker with a real authenticated request after deployment, without exposing the token in logs or support messages.
