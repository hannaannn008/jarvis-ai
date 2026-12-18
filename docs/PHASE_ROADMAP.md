# JARVIS Phase Roadmap

## Scope discovery

The repository's earlier README and AI integration notes define product ownership and development gates, but do not define formal Phase 2 and Phase 3 acceptance criteria. This roadmap therefore records a conservative interpretation of the stated product requirements. It does not imply that any item is complete merely because it appears here.

## Architecture invariants

- JARVIS is a separate Android application and owns AI conversation, tutoring, memory and recommendations.
- Hold Fast remains the source of truth for timetable, revision missions/tasks, focus sessions and progress.
- The Hold Fast companion bridge is the only supported cross-app data path. It is explicit, authenticated by Android's calling-activity identity, read-only for data retrieval, bounded and versioned.
- AI/model output is untrusted. It cannot modify Hold Fast data or focus policy.
- Offline local functions remain available when the remote provider is unavailable.
- Actions that change user data or settings require explicit user interaction; consequential actions require confirmation.

## Phase 1 — AI provider foundation (not yet release-complete)

Present on `feature/ai-provider-foundation`:
- Provider-neutral conversation engine and shared text/voice runtime.
- Cloudflare Worker backend source and Android HTTPS client.
- Encrypted Worker token storage using Android Keystore.
- Worker validation, bounded context/output and best-effort KV rate limiting.
- Backend and Android CI tests; debug APK assembly.

Still outstanding:
- Cloudflare deployment and live provider response.
- Real microphone/TTS verification on the target tablet.
- Review and merge of PR #1 only after the release gates are satisfied.

## Phase 2 — durable mentor and verified academic context

Conservative acceptance criteria:
1. User-controlled persistent conversation sessions and memory, with inspect/edit/delete controls and bounded storage.
2. Clear separation between user-authored memory, generated summaries and transient chat history.
3. JEE Main/Advanced tutor context and preferences, with no unsupported claims about syllabus or answer keys.
4. Read-only synchronisation of timetable, open missions and verified progress from Hold Fast.
5. Graceful offline/provider failure behaviour and explicit stale-data timestamps.

Current implementation slice:
- Hold Fast PR adds a versioned read-only study-context snapshot containing focus state, timetable windows, up to 15 open missions and aggregate daily progress.
- JARVIS PR adds an explicit sync control and displays a bounded summary of that snapshot.
- This is not the complete Phase 2. Persistent user-controlled memory, full session management and a dedicated tutoring workflow remain unimplemented.

## Phase 3 — proactive but permission-controlled assistance

Conservative acceptance criteria:
1. Deterministic local recommendations based only on verified Hold Fast data.
2. Transparent explanation of why a recommendation was made.
3. User-approved reminders and plans; no silent edits to Hold Fast.
4. Explicit confirmation for any future write action, with cancellation and audit feedback.
5. Local fallback and recovery paths independent of model availability.

Current implementation slice:
- A pure Kotlin local advisor ranks the bounded mission snapshot by priority, deadline and title.
- JARVIS displays one recommendation and its reason.
- The advisor is read-only and has unit tests.

Not yet implemented:
- Persistent notification/reminder workflow.
- Confirmed multi-step task execution.
- Analytics beyond verified Hold Fast aggregates.
- User-controlled action registry and action audit history.

## Verification gates

For every PR, distinguish:
- **Implemented:** source change exists on a feature branch.
- **CI-verified:** the exact head SHA has a successful workflow run.
- **Live-service-verified:** an external service has returned a real response.
- **Device-tested:** both apps have been installed and exercised on the Lenovo Tab M8 Android 13.

A passing build does not establish live-service or device correctness. Do not merge draft PRs while their dependent bridge/client changes are unverified.
