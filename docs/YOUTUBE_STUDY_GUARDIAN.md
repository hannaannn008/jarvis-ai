# JARVIS YouTube Study Guardian — implementation contract

## Intended behaviour
- Runs only inside a study-monitoring session explicitly started by the user.
- The first use case is a YouTube lecture. Android can identify YouTube as the foreground app, but cannot identify which video is playing or prove it is educational.
- 10–15 minutes without touch is a camera-check trigger, never a sleep verdict. Passive lecture watching is normal.
- A future on-device camera analyzer should sample intermittently, only while the session is visibly active, and only after runtime camera permission.
- Reduce each frame immediately to coarse cues (alertness, head pose, timestamp), then discard the frame. No face images, embeddings, video, or cloud uploads.
- A stale camera sample may request one visible check. A gentle check-in requires multiple independent cues and a confidence threshold. The user can dismiss or pause monitoring.
- Do not infer confusion, comprehension, motivation, or actual sleep from facial appearance. Scores are heuristic indicators only.

## Current code in this branch
StudyGuardianEngine is a pure Kotlin decision layer. It has no camera, image, microphone, network, or Android service dependency. It ensures inactivity alone cannot label a user drowsy, ignores non-lecture contexts, supports a cooldown, and emits no action, a request for a visible camera check, or a gentle check-in.

## Remaining integration work before this is user-facing
1. Add an opt-in Compose control, camera-in-use indicator, and pause/stop controls.
2. Add CameraX lifecycle-bound ImageAnalysis and an on-device pose/face cue model compatible with the Lenovo Tab M8; measure thermal and battery impact before choosing sampling intervals.
3. Connect Android usage events to lecture context with a user-configurable allowlist; treat unknown foreground apps as unknown.
4. Add foreground-service and permission lifecycle handling for the target Android version. Never launch camera capture invisibly or on boot.
5. Add device tests for permission denial, app backgrounding, screen lock, rotation, camera unavailable, and false positives.

This branch is a foundation, not a claim that camera detection is already active.
