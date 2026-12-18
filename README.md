# JARVIS

A standalone Android AI mentor and focus companion that integrates with Hold Fast while keeping its own application, UI, storage, and release lifecycle.

## Product goal

JARVIS is the intelligence and visual interface. Hold Fast remains the focus-enforcement system. JARVIS observes only permitted app-usage signals, interprets the current study mission, and sends authenticated, narrowly scoped focus recommendations or commands to Hold Fast.

The visual direction is a futuristic animated humanoid with a holographic HUD, expressive states, voice interaction, and fast intervention screens.

## Core requirements

- Native Android application using Kotlin and Jetpack Compose.
- Separate repository, package, database, settings, and release from Hold Fast.
- Animated humanoid with idle, listening, speaking, warning, thinking, and mission-complete states.
- Hold Fast integration through a documented, authenticated, versioned interface.
- Local-first operation for core monitoring and intervention; cloud AI is optional.
- JEE-aware missions, subjects, chapters, revision targets, and study context.
- Voice input/output with explicit microphone permission and visible listening state.
- Attention estimates and app-usage classification must be presented as estimates, not certainty.
- Battery-aware background execution, crash recovery, diagnostics, and accessible settings.
- Privacy controls, data export/deletion, and a clear pause/recovery route.

## Reliability and response-time targets

- Target: initiate a local intervention within 5 seconds of a qualifying, observable distraction event under supported device conditions.
- Measure end-to-end latency and publish P50/P95/P99 metrics in diagnostics.
- Use event-driven signals where available, a foreground service only when justified and permitted, WorkManager for deferrable work, and boot restoration only with the required Android permissions and user-visible disclosure.
- Persist mission and integration state so process death does not silently lose context.
- Use bounded retries, idempotent commands, timeouts, circuit breakers, and a safe disconnected mode.
- Never promise zero defects or perfect availability. Release gates must include automated tests, device tests, and a rollback path.

## Android control and kiosk-mode boundary

Android does not allow an ordinary third-party app to make itself impossible to uninstall or force-stop, nor to take unrestricted control of a personal tablet.

Where the owner deliberately configures the tablet as a managed device, an authorized Device Owner / Android Enterprise kiosk configuration may provide stronger app-pinning and allowlisted-app controls. This requires explicit provisioning and may require a factory reset. It must remain owner-controlled and documented, with a safe exit, recovery, and reset procedure. JARVIS must not hide itself, evade Android security controls, or obstruct the owner from recovering the device.

JARVIS must never claim that it can prevent every force-stop, reboot, battery restriction, OS update, crash, or uninstall.

## AI architecture

Use a hybrid design:
1. **Local deterministic core:** fast event classification, policy checks, mission lookup, intervention selection, caching, and fallback messages.
2. **Optional remote reasoning provider:** deeper contextual reasoning and natural conversation through a server-side proxy or user-supplied provider configuration. API secrets must not be embedded in the APK or committed to Git.
3. **Provider abstraction:** model/provider can be changed without rewriting the app.
4. **Latency budget:** immediate local action first; optional model reasoning may enrich the message afterward. A slow or unavailable model must never block a time-critical intervention.

A powerful model is not guaranteed by the UI or by an app label. Model capability depends on the selected provider, model, context window, network, cost, and rate limits.

## Hold Fast integration contract (to be finalized after source inspection)

- App identity and protocol version handshake.
- Authenticated local transport; no unauthenticated exported command receiver.
- Typed events: focus state, active mission, permitted app-activity signal, intervention request, and completion.
- Typed commands: request intervention, open a study mission, pause/resume within owner policy, and query status.
- Explicit allowlist of commands and caller signature/package verification where supported.
- Schema validation, replay protection, idempotency, bounded timeouts, and audit diagnostics.
- Graceful fallback when Hold Fast is absent, stopped, upgraded, or incompatible.

Do not assume an integration API until the Hold Fast source and manifest have been inspected.

## Device target

Initial target: Lenovo Tab M8 running Android 13. Optimize animation quality and background work for modest CPU, memory, and battery budgets. Device-specific features must be capability-detected rather than assumed.

## Repository status

The JARVIS repository was empty when this specification was added. The Hold Fast repository is private and currently exposes ZIP archives rather than an unpacked source tree through its browsable contents. Integration details must therefore be confirmed from the actual source archive before implementation.

## Development gates

1. Inspect Hold Fast source, package name, min/target SDK, manifest, services, accessibility usage, and existing focus-event logic.
2. Agree on a versioned integration contract.
3. Build the JARVIS shell and accessible holographic UI.
4. Implement local event pipeline and deterministic intervention engine.
5. Add Hold Fast bridge and integration tests.
6. Add optional AI provider and voice.
7. Run static analysis, unit tests, instrumentation tests, battery/latency tests, and real-device validation.
8. Publish a signed release only after signing-key handling and recovery procedures are verified.
