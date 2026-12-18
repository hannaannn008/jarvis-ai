# Sentinel-first product contract

JARVIS exists to protect study time and coordinate the study system. It is not a JEE doubt-solving tutor.

## Primary operating loop
1. Read Hold Fast's read-only focus/timetable/mission snapshot.
2. Read Nexora's authenticated daily recall-slot completion state.
3. Observe only Android Usage Access signals that the user explicitly enables.
4. During an active study window, detect configured distraction apps and long periods without meaningful study-app activity.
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
- YouTube and browsers are ambiguous; package-level usage cannot determine whether content is educational. Apply a user-configured allow/limit rule rather than pretending to classify content.
- Android background operation is subject to visible permissions, notifications, battery optimisation and OS scheduling.
- Never claim monitoring is active when Usage Access or required permissions are absent.

## Completion criteria
The Sentinel is only considered connected when authenticated Nexora recall data, Hold Fast context, and JARVIS intervention logic are verified together on the installed Android 13 tablet. CI success alone is insufficient.
