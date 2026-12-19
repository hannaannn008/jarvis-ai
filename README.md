# JARVIS

A separate Android AI mentor and focus companion for Hold Fast. JARVIS owns its own app, UI, storage, settings, and release lifecycle. Hold Fast remains the focus-enforcement app.

## Product architecture

- **JARVIS:** conversation, AI reasoning, JEE tutoring, planning, memory and authorised actions.
- **Hold Fast:** source of truth for timetable, tasks, study sessions and progress.
- **Sentinels / focus enforcement:** deterministic policy remains with the app that owns the relevant restriction. AI may recommend or request an action, but cannot silently weaken enforcement.

The apps remain separate Android packages. Cross-app communication uses a narrow, user-visible Android activity-result bridge. Do not introduce shared database access or unrestricted cross-app commands.

## Implemented in this feature branch

- Native Kotlin Android app using Jetpack Compose.
- Separate application ID: `com.nexora.jarvis`.
- Animated holographic humanoid rendered natively in Compose Canvas; existing visual design is preserved.
- Offline deterministic mentor decision engine and opt-in foreground guardian.
- User-started voice session using Android SpeechRecognizer and TextToSpeech, with persistent notification Stop control and optional Quick Settings tile.
- Provider-neutral `AiProvider` / `AiConversationEngine` contract with encrypted persistent conversation history and user-controlled learner memory.
- Cloudflare Worker backend source using the Workers AI binding and an allow-listed model.
- HTTPS Android client with connect/read/call timeouts and cancellation of the active HTTP call.
- Worker access token stored encrypted using an Android Keystore AES-GCM key.
- Typed messages and recognised voice commands route through the same process-wide `AiRuntime`; voice replies are spoken through the existing TTS and sent back to the UI.
- Visible configuration dialog for the Worker HTTPS URL and access token.
- Local focus/guardian features remain independent of remote AI.

## Not yet verified / remaining

- The Worker has not been deployed; no real provider response has been verified end-to-end.
- No Cloudflare account, KV namespace, Worker URL or access token has been supplied/configured.
- KV rate limiting is best-effort because KV is eventually consistent; it is not a billing-grade global limiter.
- Local encrypted conversation history and user-controlled learner memory are available; there is no cloud memory sync.
- No user-controlled JEE memory/mission editor or adaptive tutoring workflow.
- A narrow user-approved multi-step reminder planner exists; model-generated tool calls and Hold Fast write actions are not supported.
- Hold Fast source and bridge could not be revalidated from the currently accessible repository contents.
- Physical-device validation on the Lenovo Tab M8 Android 13 is still required.
- No signed production release.

## Deploy the backend

See [backend/worker/README.md](backend/worker/README.md). Deployment requires a Cloudflare account, Workers AI availability, a KV namespace, and a private access token. The provider model key is not required in the Android app. After deployment, open JARVIS → **CONFIGURE AI BACKEND**, enter the HTTPS Worker URL and the same access token configured as the Worker secret. The app encrypts the token using Android Keystore.

Free allocations are limited and can change. Review Cloudflare's current Workers AI model availability, usage and data terms before relying on it.

## Voice and Android boundaries

Voice is explicitly user-started. The microphone session is visible through Android's foreground-service notification and can be stopped by the user. The Quick Settings tile is an additional user-controlled entry point.

This is not a system-owned, always-on hotword detector. Android may stop or restrict background work, speech recognition providers may behave differently, and battery/network conditions may interrupt recognition. No automatic microphone start at boot or after force-stop is implemented.

## Privacy and app classification

- Usage Access must be granted manually in Android Settings.
- JARVIS reads foreground package transitions only. It does not read screen text, messages, keystrokes, notification contents, or browsing history.
- Classification is intentionally conservative. YouTube and browsers are treated as UNKNOWN because they may be used for lessons.
- Usage events remain on-device; no activity history is uploaded.
- Chat prompts and bounded conversation context are sent to the configured AI backend when a user sends a message. Do not send sensitive personal information.
- The guardian is user-controlled and displays an ongoing foreground-service notification.

## AI security boundaries

- Provider inference runs behind the HTTPS Worker; no provider API key is embedded in the APK.
- Backend requests require a bearer token, validate message roles/count/length, cap output tokens and reject oversized payloads.
- Model output is untrusted. No arbitrary device actions, database access or filesystem access are exposed.
- AI cannot bypass Sentinels or change Hold Fast enforcement policy.
- Android Keystore protects the locally stored Worker access token at rest, but a determined attacker with control of a rooted/instrumented device may still extract runtime secrets.
- CORS is not authentication. Keep the Worker token private and rotate it if exposed.

## Reliability

- Local interventions do not wait for remote AI.
- Remote AI depends on network availability, provider capacity, free quota and Cloudflare service limits.
- Errors and offline conditions are reported without disabling local JARVIS functions.
- A successful CI build does not prove physical-device microphone, TTS, or lock-screen behaviour.

## Android control and recovery boundary

An ordinary Android app cannot make itself impossible to uninstall or force-stop, and it cannot take unrestricted control of a personal tablet. JARVIS will not hide itself, evade Android security controls, block Settings recovery screens, or prevent the owner from uninstalling or force-stopping it.

## Device target

Initial target: Lenovo Tab M8 TB301XU running Android 13. Animation and background work should remain lightweight for modest CPU, memory and battery budgets.

## Release gates

1. Deploy and verify the authenticated Worker against a real provider response.
2. Run Android unit tests and debug APK build on the latest feature commit.
3. Verify text, voice, TTS, cancellation, offline errors and token persistence on-device.
4. Revalidate the Hold Fast bridge against its actual source and installed app.
5. Add backend integration tests and stronger globally consistent rate limiting before production use.
6. Complete physical-device validation and owner-controlled production signing before any release.
