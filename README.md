# JARVIS

A separate Android AI mentor and focus companion for Hold Fast. JARVIS owns its own app, UI, storage, settings, and release lifecycle. Hold Fast remains the focus-enforcement app.

## Product architecture

- **JARVIS:** conversation, AI reasoning, JEE tutoring, planning, memory and authorised actions.
- **Hold Fast:** source of truth for timetable, tasks, study sessions and progress.
- **Sentinels / focus enforcement:** deterministic policy remains with the app that owns the relevant restriction. AI may recommend or request an action, but cannot silently weaken enforcement.

The apps remain separate Android packages. Cross-app communication uses a narrow, user-visible Android activity-result bridge. Do not introduce shared database access or unrestricted cross-app commands.

## Implemented in the current source tree

- Native Kotlin Android app using Jetpack Compose.
- Separate application ID: `com.nexora.jarvis`.
- Animated holographic humanoid rendered natively in Compose Canvas.
- Offline deterministic mentor decision engine with confidence gating and respectful reminders.
- Opt-in foreground guardian using Android Usage Access to observe foreground app transitions.
- Local-only app classification for a small set of known social and entertainment apps. Browsers and YouTube remain UNKNOWN to avoid misclassifying JEE lessons.
- Five-second polling target while the foreground service is active; Android scheduling and device conditions can delay it.
- Mentor alerts are notifications. JARVIS does not silently close apps or take over the screen.
- User-visible Hold Fast bridge for a read-only focus status snapshot and a visible intervention prompt.
- Explicit Usage Access and notification-permission onboarding.
- Basic user-started voice session using Android SpeechRecognizer and TextToSpeech.
- Persistent notification with a Stop action and a user-added Quick Settings tile for voice-session controls.
- Provider-neutral AI request/response contracts and a bounded conversation engine foundation.
- GitHub Actions workflow for unit tests and debug APK assembly/upload on pushes or pull requests targeting `main`.

## Not implemented or not yet connected

- No real LLM/model provider is connected. Text and voice commands still use placeholder responses.
- The new AI conversation engine is not yet wired into the text UI or voice service.
- No HTTPS backend/proxy, server-side provider secrets, session authentication, quotas or provider adapter.
- No persistent chat history, user-controlled long-term memory, JEE mission editor or adaptive tutoring workflow.
- No complete structured tool-calling/action registry.
- Hold Fast integration has not yet been revalidated against the current Hold Fast source and installed app.
- Continuous wake-word recognition reliability across screen-off/lock-screen states is not verified on the target tablet.
- No automated end-to-end tests between both installed apps.
- No physical-device validation on the Lenovo Tab M8 Android 13.
- No signed production release.

## Voice and Android boundaries

Voice is explicitly user-started. The microphone session is visible through Android's foreground-service notification and can be stopped by the user. The Quick Settings tile is an additional user-controlled entry point.

This is not a system-owned, always-on hotword detector. Android may stop or restrict background work, speech recognition providers may behave differently, and battery/network conditions may interrupt recognition. No automatic microphone start at boot or after force-stop is implemented.

## Privacy and app classification

- Usage Access must be granted manually in Android Settings.
- JARVIS reads foreground package transitions only. It does not read screen text, messages, keystrokes, notification contents, or browsing history.
- Classification is intentionally conservative. YouTube and browsers are treated as UNKNOWN because they may be used for lessons.
- Usage events remain on-device; no activity history is uploaded.
- The guardian is user-controlled and displays an ongoing foreground-service notification.
- The user can pause the guardian from JARVIS. Boot restoration happens only if the user previously enabled it.

## AI security architecture

1. Android sends minimal conversation requests to an authenticated HTTPS backend.
2. Provider credentials are deployment secrets on the backend, never embedded in the APK or committed to Git.
3. The backend validates sessions, applies rate limits and request-size limits, selects an allow-listed model and normalizes provider responses.
4. Android routes text and recognised speech through the same conversation engine.
5. Model output is untrusted. Tool actions must be registered, typed, validated, permission-checked and confirmed when consequential.
6. AI cannot execute arbitrary Kotlin, access the database/filesystem directly, or bypass Sentinels/Hold Fast policy.

Android Keystore can protect local tokens at rest, but cannot make a client-side provider API key impossible to extract from an instrumented client. A backend proxy is the preferred production design.

## Reliability and response-time target

- Local intervention should not wait for remote model responses.
- A five-second local intervention target is an engineering target, not a guarantee. Android may delay background work or restrict services.
- Remote AI latency depends on network, provider, model, context, quotas and server load.
- Release gates require successful CI, automated tests and real-device validation. No zero-defect or always-on guarantee is made.

## Android control and recovery boundary

An ordinary Android app cannot make itself impossible to uninstall or force-stop, and it cannot take unrestricted control of a personal tablet. JARVIS will not hide itself, evade Android security controls, block Settings recovery screens, or prevent the owner from uninstalling or force-stopping it.

A properly provisioned Android Enterprise / Device Owner kiosk deployment is a separate, owner-managed device configuration. It is not part of this JARVIS build and must retain a documented recovery path.

## Device target

Initial target: Lenovo Tab M8 TB301XU running Android 13. Animation and background work should remain lightweight for modest CPU, memory and battery budgets. Device-specific capabilities must be detected rather than assumed.

## Development gates

1. Verify both repositories and the Hold Fast bridge contract.
2. Complete the provider-neutral conversation engine and tests.
3. Implement an authenticated HTTPS backend and provider adapter with server-side secrets.
4. Route text and voice through the same AI conversation engine.
5. Add explicit, validated tool calling and scoped Hold Fast actions.
6. Add JEE context, chat persistence and user-controlled memory.
7. Add integration tests, diagnostics, latency and battery tests.
8. Validate on the Lenovo tablet, including voice interruption, lock-screen behaviour, recovery and privacy.
9. Produce a signed release only after signing-key handling and recovery procedures are verified.
