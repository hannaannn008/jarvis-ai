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

## 4. Wake-up and clock-change recovery

The poll cursor is advanced while the display is non-interactive. This prevents the first poll after wake-up from replaying foreground events collected during the locked interval. If the wall clock is corrected backwards or the poll window is no longer valid, Guardian clears the candidate package and continuous-visit timer and waits for fresh app activity.

If Usage Access is revoked between the permission check and the event query, Guardian stops the session, clears its persisted enabled flag, and asks the user to re-enable access manually. It does not continue with stale foreground data.

## Verification boundary

Automated tests cover the deterministic continuous-visit gate and intervention throttle. They do not prove Android service survival, notification delivery, reboot restoration, permission revocation handling, or UsageEvents ordering on a physical device. Those behaviours require installation and testing on the target tablet and supported Android versions.

## 5. Notification delivery guard

Before consuming the persisted intervention quota, Guardian checks whether app notifications are enabled and, on Android 8.0+, whether the Mentor Interventions channel is blocked. If delivery is disabled, it does not count the nudge as sent and updates the ongoing Guardian diagnostic with the required user action. Android notification permission and channel settings remain user-controlled.
