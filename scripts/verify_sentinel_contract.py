#!/usr/bin/env python3
"""Static release-contract checks for JARVIS cross-app broadcast security."""
from pathlib import Path
import re
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parents[1]
MANIFEST = ROOT / "app/src/main/AndroidManifest.xml"
ANDROID = "{http://schemas.android.com/apk/res/android}"
SIGNATURE_PERMISSION = "com.nexora.jarvis.permission.RECEIVE_NEXORA_STATUS"

tree = ET.parse(MANIFEST)
manifest = tree.getroot()
declared = {
    item.get(ANDROID + "name"): item.get(ANDROID + "protectionLevel")
    for item in manifest.findall("permission")
}
assert declared.get(SIGNATURE_PERMISSION) == "signature", (
    "Cross-app receive permission must be declared with signature protection."
)

application = manifest.find("application")
assert application is not None
assert application.get(ANDROID + "allowBackup") == "false", "Device-bound data must not enter Android Auto Backup."
assert application.get(ANDROID + "usesCleartextTraffic") == "false", "Cleartext network traffic must remain disabled."

expected = {
    ".focus.NexoraRecallStatusReceiver": "com.jeememory.recall.action.RECALL_STATUS",
    ".focus.NexoraPerformanceSummaryReceiver": "com.jeememory.recall.action.PERFORMANCE_SUMMARY",
    ".focus.HoldFastStatusReceiver": "com.nexora.jarvis.action.HOLDFAST_STATUS",
}
seen = set()
for receiver in application.findall("receiver"):
    name = receiver.get(ANDROID + "name", "")
    exported = receiver.get(ANDROID + "exported") == "true"
    permission = receiver.get(ANDROID + "permission")
    if exported:
        assert permission == SIGNATURE_PERMISSION, (
            f"Exported receiver {name} must require the signature permission."
        )
    if name in expected:
        seen.add(name)
        assert exported, f"Cross-app receiver {name} must be exported for explicit IPC."
        assert permission == SIGNATURE_PERMISSION, f"{name} is not signature protected."
        actions = {
            action.get(ANDROID + "name")
            for intent_filter in receiver.findall("intent-filter")
            for action in intent_filter.findall("action")
        }
        assert actions == {expected[name]}, f"Unexpected intent actions for {name}: {actions}"

assert seen == set(expected), f"Missing integration receivers: {set(expected) - seen}"

receiver_sources = {
    ".focus.NexoraRecallStatusReceiver": ROOT / "app/src/main/java/com/nexora/jarvis/focus/NexoraRecallStatusReceiver.kt",
    ".focus.NexoraPerformanceSummaryReceiver": ROOT / "app/src/main/java/com/nexora/jarvis/focus/NexoraPerformanceSummaryReceiver.kt",
    ".focus.HoldFastStatusReceiver": ROOT / "app/src/main/java/com/nexora/jarvis/focus/HoldFastStatusReceiver.kt",
}
for name, path in receiver_sources.items():
    source = path.read_text(encoding="utf-8")
    action = expected[name]
    assert action in source, f"Manifest action {action} is not declared in {path.name}."
    assert SIGNATURE_PERMISSION in source, f"Receiver permission contract missing in {path.name}."

print("Sentinel manifest, backup, cleartext and cross-app signature-permission contracts passed.")
