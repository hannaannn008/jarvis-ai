# Sentinel-first product contract

JARVIS exists to protect study time and coordinate the study system. It is not a JEE doubt-solving tutor.

## Primary operating loop
1. Read Hold Fast's read-only timetable/mission snapshot and its signature-protected live focus/break heartbeat.
2. Read Nexora's signature-protected daily recall-slot completion state.
3. Observe only Android Usage Access signals that the user explicitly enables.
4. During an active Hold Fast focus state, detect configured distraction apps only after 20 seconds of continuous foreground use; issue at most one nudge per continuous visit.
5. Use conservative deterministic rules to decide whether to stay quiet, nudge, or offer a visible Hold Fast handoff.
6. Give one concise action: return to the active mission, open Nexora for a due recall slot, or resume the scheduled focus session.
7. Record only minimal local intervention metadata.

## AI's role
AI may generate concise, context-grounded briefings and motivation using verified Hold Fast/Nexora aggregates. It must not answer JEE doubts, solve questions, create PYQ keys, or fabricate scores. Do not send question text or answers to the model.

## Guardrails
- Hold Fast owns enforcement and all focus restrictions.
- JARVIS never changes Hold Fast policies or bypasses them.
- No arbitrary model-generated device commands.
- No covert microphone, keylogging, screen scraping, or private-message reading.
- YouTube and browsers remain UNKNOWN. Package-level usage cannot determine whether content is educational; do not infer content type or claim idle/touch detection.
- Android background operation is subject to visible permissions, notifications, battery optimisation and OS scheduling.
- Both Hold Fast and Nexora broadcasts require the shared owner-controlled release signing certificate. If a heartbeat is missing or stale, JARVIS must stop focus interventions and display a disconnected/stale state.
- Usage Access does not reveal taps or prove inactivity; do not claim that JARVIS detects whether the user is touching the device.
- Never claim monitoring is active when Usage Access or required permissions are absent.

## Completion criteria
The Sentinel is only considered connected when authenticated Nexora recall data, Hold Fast context, and JARVIS intervention logic are verified together on the installed Android 13 tablet. CI success alone is insufficient.
