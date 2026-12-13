#!/usr/bin/env python3
"""Add private tool components to an apktool-decoded original APK."""
from __future__ import annotations

import sys
import xml.etree.ElementTree as ET
from pathlib import Path

ANDROID_NS = "http://schemas.android.com/apk/res/android"
APP_ID = "com.ankitmotion.plus"
HOME_ACTIVITY = "com.alightcreative.app.motion.activities.main.MainActivity"
EDITOR_ACTIVITY = "com.alightcreative.app.motion.activities.EditActivity"
PROVIDER = "com.ankitmotion.tools.ToolsInitProvider"
HUB = "com.ankitmotion.tools.ToolsHubActivity"
DEPTH = "com.ankitmotion.tools.DepthMapActivity"
AUTHORITY = f"{APP_ID}.aitools.init"


def android(name: str) -> str:
    return f"{{{ANDROID_NS}}}{name}"


def main() -> None:
    if len(sys.argv) != 2:
        raise SystemExit("usage: inject_tools_manifest.py <apktool-decoded-dir>")
    manifest = Path(sys.argv[1]) / "AndroidManifest.xml"
    tree = ET.parse(manifest)
    root = tree.getroot()
    if root.get("package") != APP_ID:
        raise SystemExit(
            f"expected renamed package {APP_ID}, found {root.get('package')!r}; "
            "run change_package.py first"
        )

    app = root.find("application")
    if app is None:
        raise SystemExit("AndroidManifest.xml has no <application>")

    declared_activities = {
        activity.get(android("name")) for activity in app.findall("activity")
    }
    missing_hooks = {HOME_ACTIVITY, EDITOR_ACTIVITY} - declared_activities
    if missing_hooks:
        raise SystemExit(
            "expected Home and Editor activities were not found: "
            + ", ".join(sorted(missing_hooks))
        )

    providers = app.findall("provider")
    matching_provider = next(
        (provider for provider in providers if provider.get(android("name")) == PROVIDER),
        None,
    )
    authority_owner = next(
        (provider for provider in providers
         if provider.get(android("authorities")) == AUTHORITY),
        None,
    )
    if matching_provider is not None:
        if matching_provider.get(android("authorities")) != AUTHORITY:
            raise SystemExit(f"{PROVIDER} is already declared with a different authority")
    elif authority_owner is not None:
        raise SystemExit(f"refusing to reuse provider authority {AUTHORITY}")
    else:
        provider = ET.SubElement(app, "provider")
        provider.set(android("name"), PROVIDER)
        provider.set(android("authorities"), AUTHORITY)
        provider.set(android("exported"), "false")
        provider.set(android("initOrder"), "100")

    for class_name in (HUB, DEPTH):
        if class_name in declared_activities:
            continue
        activity = ET.SubElement(app, "activity")
        activity.set(android("name"), class_name)
        activity.set(android("exported"), "false")
        activity.set(android("theme"), "@android:style/Theme.Material.Light.NoActionBar")
        activity.set(android("screenOrientation"), "unspecified")

    ET.register_namespace("android", ANDROID_NS)
    tree.write(manifest, encoding="utf-8", xml_declaration=True)
    print(f"Injected private AI-tool components into {manifest}")


if __name__ == "__main__":
    main()
