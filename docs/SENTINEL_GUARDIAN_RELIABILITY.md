# Sentinel Guardian reliability controls

This release candidate adds three safeguards to the local Guardian monitor.

## 1. Screen-state accuracy
When Android reports the display is not interactive, Guardian clears its foreground-package candidate and resets the continuous-visit timer. A locked or sleeping tablet therefore cannot accumulate a distraction visit from a stale package transition. When the display wakes, a new foreground transition must be observed before a visit can qualify.

## 2. Restart-safe intervention limits
Guardian stores only its notification throttle state locally:
- at least 120 seconds between mentor nudges;
- at most six mentor nudges per local calendar day;
- a backwards wall-clock change fails closed for the cooldown;
- the continuous-visit gate still allows only one trigger per visit.

These are limits on JARVIS notifications, not Hold Fast restrictions. Hold Fast remains the enforcement authority. The daily count resets on the device's local date.

## 3. Visible diagnostics
The persistent Guardian notification reports when the display is off, when a fresh active Hold Fast snapshot is required, and after a nudge how many of the six daily nudges have been used. When a cooldown or daily cap prevents a nudge, Guardian says that no new nudge was sent.

## Privacy and platform boundaries
Guardian reads only Android Usage Access package-transition events. It does not inspect screen contents, notifications, messages, keystrokes, microphone input, or browser/YouTube content. Unknown packages remain unclassified. Android may delay or stop background work; this feature does not claim uninterrupted monitoring or forced app launches.
