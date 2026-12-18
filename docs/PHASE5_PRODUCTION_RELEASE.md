# Phase 5 — Production Hardening and Release Verification

## Implemented in this branch

### Worker security and reliability
- Replaces eventually-consistent KV counters with a SQLite-backed Durable Object, one object per SHA-256 bearer-token fingerprint.
- Rate-limit updates are transactional; default policy is 30 accepted requests per token per hour.
- Fails closed with HTTP 503 if the rate limiter is unavailable.
- Rejects wildcard CORS and unconfigured browser origins. Native Android requests without an Origin header remain supported.
- Requires exact JSON media type, HTTPS Android endpoint, a 32–512 character token, bounded request body, bounded messages, valid role order and bounded model output.
- Returns no-store and security headers and does not expose raw provider errors.
- Adds Wrangler deployment dry-run validation.

### Android and CI
- Backend and Android checks run as separate CI jobs.
- Backend CI runs TypeScript checks, API/limiter tests and Wrangler deployment dry-run.
- Android CI runs JVM unit tests, builds debug and unsigned release APKs, verifies output existence/size and calculates SHA-256 for both.
- APKs and checksum files are uploaded as one build artifact.

## Deployment requirements not satisfied by source code

Live deployment still requires the repository owner to configure Cloudflare credentials:
- `CLOUDFLARE_API_TOKEN`
- `CLOUDFLARE_ACCOUNT_ID`
- `JARVIS_ACCESS_TOKEN` (32–512 random characters)

No secrets should be committed or sent in chat. The manual GitHub Actions deployment workflow validates the configured secrets and deploys the Worker and Durable Object migration. This branch does not claim that the Worker is live.

## Release gates still requiring external verification

- Exact final commit CI must pass.
- Cloudflare Worker must be deployed and tested with an authenticated live response.
- Android debug APK can be tested, but production signing requires a private signing key controlled by the owner. Do not commit that key.
- Both apps must be installed and exercised on Lenovo Tab M8 TB301XU / Android 13.
- Verify microphone permission, foreground service, speech recognition, TTS, cancellation, Keystore persistence, notification delivery, reboot behaviour and battery restrictions.
- Verify Hold Fast bridge against the actual installed Hold Fast release.
- Check Cloudflare data terms, quota, model availability and account billing before live use.

## Release policy

No draft PR is merged by automation. No production release is declared until the exact tested APK, deployed backend, device test report and owner-controlled signing process are verified.
