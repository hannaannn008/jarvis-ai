# Sentinel integration and release verification

This checklist is an acceptance gate, not a statement that the apps have already passed device testing.

## Automated gates

The Android CI pipeline must pass all of the following on the exact candidate commit:

1. `python3 scripts/verify_sentinel_contract.py` — confirms exported cross-app receivers require the declared signature permission, each receiver exposes only its expected action, Android Auto Backup is disabled, and cleartext traffic is disabled.
2. `gradle :app:testDebugUnitTest` — validates deterministic parsing, freshness, monotonicity, Guardian gating and throttle behaviour.
3. `gradle :app:assembleDebug :app:assembleRelease` — verifies both app variants compile.
4. APK existence, non-trivial size and SHA-256 artifact generation.
5. Backend type-check, API/rate-limit tests and deployment dry-run.

A passing build proves compilation and the covered automated contracts only. It does not prove app-signature compatibility, Android lifecycle behaviour, notification delivery, provider availability or successful production deployment.

## Installed-device matrix — Lenovo Tab M8 / Android 13

Use owner-signed candidate builds from the same release certificate. Do not use ephemeral CI-signed APKs to test signature-protected IPC.

| Scenario | Procedure | Required result |
|---|---|---|
| Permissions absent | Deny Usage Access and notifications | Guardian remains disabled or stops; UI explains the missing permission. |
| Hold Fast absent | Launch JARVIS without Hold Fast installed | Local features remain available; integration reports disconnected. |
| Hold Fast focus active | Start a focus session and request a status sync | JARVIS displays the latest read-only state. |
| Hold Fast state changes | Move between ACTIVE, BREAK, BYPASS and VACATION | New signed heartbeat updates status; JARVIS never changes Hold Fast policy. |
| Stale heartbeat | Stop Hold Fast publishing and wait beyond the freshness window | Guardian pauses interventions and reports stale/disconnected state. |
| Nexora recall | Complete one, then multiple recall slots | JARVIS displays the correct date and slot count; duplicate delivery is idempotent. |
| Invalid IPC | Send unknown schema, inconsistent count, stale/future timestamp or oversized values from a test build | Receiver rejects the payload without crashing or changing saved state. |
| Performance share | Confirm the explicit share in Nexora | Only bounded aggregate real-PYQ statistics arrive; no question or answer data is transferred. |
| Clear shared data | Clear performance summary in JARVIS | Stored summary is removed and no longer appears in AI context. |
| Screen off / wake | Lock tablet, wait, unlock | No false sustained-distraction visit is created from stale events. |
| Permission revoked | Revoke Usage Access while Guardian is running | Guardian stops and clears its enabled state. |
| Notification blocked | Block the Mentor Interventions channel | No intervention quota is consumed for an undelivered nudge. |
| Reboot | Reboot after explicitly enabling Guardian | Restore only the previously enabled, permission-valid service; show a persistent notification. |
| Date rollover | Cross local midnight with recall status present | Yesterday's recall is not shown as today's completion. |
| App update | Update each app while preserving its release signer | Data remains readable and authenticated broadcasts continue. |
| Network unavailable | Disable network while using local Guardian | Local safety and focus state remain functional; remote AI reports a recoverable network failure. |

Record Android version, app version, signing-certificate SHA-256, scenario result, and relevant logcat excerpt. Do not include access tokens, private user content, or raw usage history in QA reports.

## Release signing and ownership

- Hold Fast remains the sole authority for schedules, missions, restrictions and enforcement.
- Nexora remains the sole authority for mock attempts, question-level results, chapter analytics and recall completion.
- JARVIS stores only its own local state plus explicitly shared, bounded summaries.
- All three release APKs participating in signature-protected IPC must use the same owner-controlled signing certificate.
- Keep the private keystore and passwords outside GitHub source, notebook output, chat, and CI logs. Use owner-controlled secret storage and document recovery/backup custody.
- Verify the signer certificate fingerprint for every candidate before attempting cross-app IPC.
- Never merge a release candidate solely because CI is green. Device matrix and rollback/recovery checks are mandatory.

## Rollback and recovery

1. Preserve the previous known-good APKs and their SHA-256 hashes.
2. If a new bridge version fails, update or roll back the sender and receiver as a compatible pair.
3. Do not downgrade or replace an installed app with a differently signed APK; Android will reject the update.
4. Keep Hold Fast's manual recovery and enforcement controls accessible.
5. If JARVIS is unstable, stop Guardian from its visible controls or Android App Info; Hold Fast must continue enforcing its own policy independently.
