#!/usr/bin/env python3
"""Read-only security inventory. Never emits raw URL paths, queries or preference values.

Source evidence only: merged manifests, runtime dependency resolution, native/dynamic
endpoints and network capture remain separate checks.
"""
import collections
import pathlib
import re
import xml.etree.ElementTree as ET

ROOT = pathlib.Path(__file__).resolve().parents[1]
SRC = ROOT / "TMessagesProj/src"
NS = "{http://schemas.android.com/apk/res/android}"
COMPONENTS = {"activity", "activity-alias", "service", "receiver", "provider"}
URL = re.compile(r'https?://([a-zA-Z0-9][a-zA-Z0-9.-]*)(?=[:/\s"\x27<>?#)]|$)')
TELEMETRY = re.compile(r'firebase-(?:analytics|crashlytics|config)|FirebaseAnalytics|FirebaseCrashlytics|FirebaseRemoteConfig')
CALLERS = re.compile(r'\b(?:SmsReceiver|SMS_RETRIEVED_ACTION|SEND_PERMISSION|VideoEncodingService|ImportingService|StoryUploadingService|LocationSharingService|MusicPlayerService|BringAppForegroundService|NotificationsService|MusicBrowserService)\b')

def local(path):
    return str(path.relative_to(ROOT))

def main():
    manifests = sorted(set(SRC.glob("*/AndroidManifest.xml")) | set((ROOT / "TMessagesProj/config").rglob("AndroidManifest.xml")))
    main_manifest = SRC / "main/AndroidManifest.xml"
    assert main_manifest in manifests
    for path in manifests:
        root = ET.parse(path).getroot()
        print("MANIFEST", local(path))
        app = root.find("application")
        if app is None:
            continue
        print("  app flags:", {key: app.get(NS + key) for key in (
            "allowBackup", "backupAgent", "usesCleartextTraffic",
            "allowAudioPlaybackCapture", "largeHeap", "requestLegacyExternalStorage"
        ) if app.get(NS + key) is not None})
        for component in app:
            if component.tag not in COMPONENTS:
                continue
            exported = component.get(NS + "exported")
            if exported == "true" or (exported is None and component.find("intent-filter") is not None):
                print("  boundary", component.tag, component.get(NS + "name"),
                      "exported=" + str(exported),
                      "permission=" + str(component.get(NS + "permission")),
                      "actions=" + ",".join(a.get(NS + "name", "") for a in component.findall("intent-filter/action")))
    manifest = ET.parse(main_manifest).getroot()
    sms = [r for r in manifest.findall("application/receiver") if r.get(NS+"name") == ".SmsReceiver"]
    assert len(sms) == 1 and sms[0].get(NS+"permission") == "com.google.android.gms.auth.api.phone.permission.SEND"
    assert not any(p.get(NS+"name") == "com.google.android.gms.auth.api.phone.permission.SEND" for p in manifest.findall("uses-permission"))

    internal_services = [".VideoEncodingService","org.telegram.ui.Stories.recorder.StoryUploadingService",".ImportingService",".LocationSharingService"]
    for name in internal_services:
        entries = [s for s in manifest.findall("application/service") if s.get(NS+"name") == name]
        assert len(entries) == 1 and entries[0].get(NS+"exported") == "false", name
        assert entries[0].find("intent-filter") is None, name
    print("Internal service boundary checks passed:", len(internal_services))

    app_sources = SRC / "main/java"
    own = app_sources / "com/exteragram"
    hosts = collections.Counter()
    telemetry = []
    callers = collections.defaultdict(set)
    files = 0
    for path in sorted(SRC.rglob("*")):
        if path.suffix not in {".java", ".kt", ".xml"} or not path.is_file():
            continue
        files += 1
        data = path.read_text(encoding="utf-8", errors="replace")
        if path.is_relative_to(own) and path.suffix in {".java", ".kt"}:
            hosts.update(set(m.group(1).lower() for m in URL.finditer(data)))
        if TELEMETRY.search(data):
            telemetry.append(local(path))
        if path.suffix in {".java", ".kt"}:
            for name in set(CALLERS.findall(data)):
                callers[name].add(local(path))
    for path in (ROOT / "build.gradle", ROOT / "TMessagesProj/build.gradle"):
        data = path.read_text(encoding="utf-8")
        if TELEMETRY.search(data):
            telemetry.append(local(path))
    print("SOURCE FILES", files)
    print("HOST INVENTORY (literal candidates; not observed traffic)")
    for host, count in sorted(hosts.items()):
        print(" ", host, count)
    print("TELEMETRY SOURCE MATCHES", len(telemetry))
    for path in telemetry:
        print(" ", path)
    print("BOUNDARY CALLER INVENTORY")
    for name, paths in sorted(callers.items()):
        print(" ", name, len(paths), "files")
        for path in sorted(paths):
            print("   ", path)
    print("Source inventory complete; no runtime-security claim.")

if __name__ == "__main__":
    main()
