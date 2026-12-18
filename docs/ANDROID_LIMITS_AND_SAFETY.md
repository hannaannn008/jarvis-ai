# Android reliability boundaries

JARVIS targets a normal Android 13 installation. It does not attempt to hide from the owner, evade Android security, block Settings, or prevent force-stop/uninstall/Safe Mode/factory reset.

A foreground service can improve process importance while active, but Android, the user, OEM power management, and system resource pressure can still stop it. START_STICKY is a recovery hint, not a guarantee. Boot restoration is intentionally not enabled until the user's opt-in setting and persistence are implemented.

No five-second response guarantee is possible for every OS event. The target is for locally observable events while the guardian is running and permitted. Cloud model responses are outside this latency guarantee.

The Hold Fast integration is not yet wired. Its actual package, signing identity, exported components, and supported protocol must be inspected from source before any command is sent. Never guess package names or broadcast actions.
