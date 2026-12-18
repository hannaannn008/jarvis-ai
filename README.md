# JARVIS

A separate Android AI mentor and focus companion for Hold Fast. JARVIS owns its own app, UI, storage, settings, and release lifecycle. Hold Fast remains the focus-enforcement app.

## Product design

JARVIS is the mentor and animated interface; Hold Fast enforces the focus rules the owner configured. The apps communicate through a narrow Android activity-result bridge. JARVIS can read a focus-state snapshot and request a visible mentor nudge. The bridge does not silently change Hold Fast policies or block device settings.

The visual direction is a futuristic animated humanoid with a holographic HUD, moving scan lines, breathing motion, eye blinking, and mentor gestures.

## Implemented in the current source tree

- Native Kotlin Android app using Jetpack Compose.
- Separate application ID: `com.nexora.jarvis`.
- Animated holographic humanoid rendered natively in Compose Canvas.
- Offline deterministic mentor decision engine with confidence gating and escalating but respectful reminders.
- Opt-in foreground guardian using Android Usage Access to observe foreground app transitions.
- Local-only app classification for a small set of known social and entertainment apps. Browsers and YouTube remain UNKNOWN to avoid misclassifying JEE lessons.
- Five-second polling target while the foreground service is active; Android scheduling and device conditions can delay it.
- Mentor alerts are notifications. JARVIS does not silently close apps or take over the screen.
- User-visible Hold Fast bridge: read-only focus status snapshot and an intervention prompt. Caller identity is checked through the activity-result caller component.
- Explicit Usage Access and notification-permission onboarding.
- User-enabled guardian state can be restored after reboot where Android permits it.
- GitHub Actions builds a debug APK and runs unit tests.

## Not implemented yet

- Full voice input/output.
- Persistent JEE mission editor, subject/chapter context, and long-term memory.
- Remote high-reasoning model provider or secure server proxy.
- Advanced diagnostics with P50/P95/P99 latency measurements.
- Automated end-to-end tests between both installed apps.
- Physical-device validation on the Lenovo Tab M8 Android 13.
- Signed production release.

## Privacy and app classification

- Usage Access must be granted manually in Android Settings.
- JARVIS reads foreground package transitions only. It does not read screen text, messages, keystrokes, notification contents, or browsing history.
- Classification is intentionally conservative. YouTube and browsers are treated as UNKNOWN because they may be used for lessons.
- Usage events remain on-device; no activity history is uploaded.
- The guardian is user-controlled and displays an ongoing foreground-service notification.
- The user can pause the guardian from JARVIS. Boot restoration happens only if the user previously enabled it.

## Reliability and response-time target

- Target: begin a local mentor intervention within 5 seconds of a recognized distraction transition while the foreground service is running and permissions are granted.
- This is a target, not a guarantee. Android may delay background work, restrict services, revoke permissions, or stop the process.
- Local action is independent of any remote model so network latency cannot delay a basic intervention.
- Release gates require successful CI, automated tests, and real-device validation. No zero-defect or always-on guarantee is made.

## Android control and recovery boundary

An ordinary Android app cannot make itself impossible to uninstall or force-stop, and it cannot take unrestricted control of a personal tablet. JARVIS will not hide itself, evade Android security controls, block Settings recovery screens, or prevent the owner from uninstalling or force-stopping it.

A properly provisioned Android Enterprise / Device Owner kiosk deployment is a separate, owner-managed device configuration. It is not part of this JARVIS build and must retain a documented recovery path.

## AI architecture

1. **Local deterministic core:** event classification, confidence checks, intervention selection, and fallback messages.
2. **Optional remote reasoning provider:** deeper contextual reasoning can be added through a server-side proxy or adult-managed provider configuration. API secrets must never be embedded in the APK or committed to Git.
3. **Provider abstraction:** a future model/provider can be changed without rewriting the app.
4. **Latency budget:** local action first; remote reasoning may enrich later but must not block time-critical alerts.

A powerful model is not created by an interface or app label. Actual reasoning capability depends on the provider, model, context window, network, cost, and rate limits.

## Hold Fast bridge

- Hold Fast package: `com.lockin.app`.
- JARVIS package: `com.nexora.jarvis`.
- Status action returns whether a focus session is active, its title, detail, and kind.
- Intervention action displays a Hold Fast confirmation prompt. The user can open Hold Fast or dismiss it.
- The bridge checks that the caller started the activity for a result and that the calling package is JARVIS.
- The bridge does not expose commands to disable Hold Fast, change its app allowlist, alter device-owner settings, or bypass the user's recovery controls.
- If Hold Fast is missing or the bridge is outdated, JARVIS continues in local-only mode.

## Device target

Initial target: Lenovo Tab M8 running Android 13. Animation and background work should remain lightweight for modest CPU, memory, and battery budgets. Device-specific capabilities must be detected rather than assumed.

## Development gates

1. Keep both apps as separate Android packages and repositories.
2. Build and test the Hold Fast bridge.
3. Build JARVIS local monitoring, permissions onboarding, and intervention engine.
4. Verify cross-app status and intervention flows on-device.
5. Add voice, mission context, diagnostics, and optional model-provider support.
6. Run static analysis, unit tests, instrumentation tests, battery/latency tests, and real-device validation.
7. Publish a signed release only after signing-key handling and recovery procedures are verified.
