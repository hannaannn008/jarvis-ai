# JARVIS HTTPS AI backend

Cloudflare Worker + Workers AI. The model runs server-side; no provider key is placed in the APK.

## Free-tier basis

The Worker uses `@cf/zai-org/glm-4.7-flash`, which Cloudflare lists among models available on Workers Free. Workers AI currently includes 10,000 Neurons/day at no charge. Availability and quotas can change; check Cloudflare's current model catalog and billing dashboard before deployment.

## Configure and deploy

Requires a Cloudflare account with Workers AI enabled and Wrangler authenticated.

1. From this directory, install dependencies: `npm install`.
2. Create a KV namespace: `npx wrangler kv namespace create RATE_LIMITS`.
3. Replace `REPLACE_WITH_KV_NAMESPACE_ID` in `wrangler.toml` with the returned ID.
4. Generate a long random access token locally. Do not paste it into GitHub or this chat.
5. Set it as a Worker secret: `npx wrangler secret put JARVIS_ACCESS_TOKEN`.
6. Deploy: `npx wrangler deploy`.
7. Keep the token private. Enter the Worker URL and token in the JARVIS app's backend settings once that client configuration UI is available.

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

## Security and limits

- Provider access is through the Worker AI binding; no model API key is shipped to Android.
- The access token is a server-side secret and must be stored by the Android app using Android Keystore encryption. Do not hard-code it.
- Request body, message count, per-message length, output tokens, and allowed route are bounded.
- KV-based rate limiting is 10 requests per minute per bearer token. KV is eventually consistent; this is a best-effort abuse limit, not a billing-grade global quota.
- CORS is not authentication. The bearer token is the authentication boundary.
- Responses are not cached. Prompts and outputs are sent to Cloudflare Workers AI; review Cloudflare's current data terms before using sensitive information.
- Network/provider errors are returned as safe generic errors; provider credentials and raw exception text are never returned.
- The backend accepts conversation messages only. It has no device-control, Hold Fast policy, or Sentinel mutation endpoint.

## GitHub Actions deployment (no local computer required)

The repository includes `.github/workflows/deploy-ai-backend.yml`, a manual deployment workflow. Before running it:

1. In Cloudflare, create a Workers KV namespace named `RATE_LIMITS` and copy its namespace ID.
2. In the JARVIS GitHub repository settings, add the repository variable `RATE_LIMITS_KV_ID` with that namespace ID.
3. Add these repository Actions secrets:
   - `CLOUDFLARE_API_TOKEN`: a Cloudflare API token with permission to deploy Workers, manage the Worker secret, use Workers AI and write to the KV namespace.
   - `CLOUDFLARE_ACCOUNT_ID`: your Cloudflare account ID.
   - `JARVIS_ACCESS_TOKEN`: a random private token of at least 32 characters. Do not use a password you use elsewhere.
4. Open GitHub Actions → **Deploy JARVIS AI backend** → **Run workflow**.

The workflow installs Wrangler, configures the KV namespace ID, sets the access token as a Worker secret, and deploys the Worker. It does not print the secret in its logs. Do not add these values to source files, issues or pull requests.

After deployment, use the Worker URL and the same access token in JARVIS → **CONFIGURE AI BACKEND**. If you rotate the token, update the Worker secret and the app setting together.
