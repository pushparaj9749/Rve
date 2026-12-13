from __future__ import annotations

import subprocess
import sys
import tempfile
import unittest
import xml.etree.ElementTree as ET
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
ANDROID_NS = "http://schemas.android.com/apk/res/android"
MANIFEST_SCRIPT = ROOT / "scripts/inject_tools_manifest.py"
PAYLOAD_SCRIPT = ROOT / "scripts/inject_tool_payload.py"
ASSET_DIR = ROOT / "tools-injector/app/src/main/assets"
REQUIRED_ASSETS = (
    "fused_model_uint8_256.onnx",
    "ai-tools-licenses.txt",
    "LICENSE-Depth-Anything-V2-Apache-2.0.txt",
    "LICENSE-Depth-Anything-Android-Apache-2.0.txt",
    "LICENSE-ONNXRuntime-MIT.txt",
    "ONNXRuntime-ThirdPartyNotices.txt",
)


def android(name: str) -> str:
    return f"{{{ANDROID_NS}}}{name}"


class ToolInjectionTests(unittest.TestCase):
    def test_manifest_injection_adds_private_components_idempotently(self) -> None:
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            manifest = root / "AndroidManifest.xml"
            manifest.write_text(
                f'''<?xml version="1.0" encoding="utf-8"?>
<manifest xmlns:android="{ANDROID_NS}" package="com.ankitmotion.plus">
  <application>
    <activity android:name="com.alightcreative.app.motion.activities.main.MainActivity" />
    <activity android:name="com.alightcreative.app.motion.activities.EditActivity" />
  </application>
</manifest>
''',
                encoding="utf-8",
            )

            for _ in range(2):
                result = subprocess.run(
                    [sys.executable, str(MANIFEST_SCRIPT), str(root)],
                    check=False,
                    capture_output=True,
                    text=True,
                )
                self.assertEqual(result.returncode, 0, result.stderr)

            app = ET.parse(manifest).getroot().find("application")
            self.assertIsNotNone(app)
            assert app is not None
            activities = [a.get(android("name")) for a in app.findall("activity")]
            self.assertIn("com.ankitmotion.tools.ToolsHubActivity", activities)
            self.assertIn("com.ankitmotion.tools.DepthMapActivity", activities)
            self.assertEqual(
                sum(p.get(android("name")) == "com.ankitmotion.tools.ToolsInitProvider"
                    for p in app.findall("provider")),
                1,
            )

    def test_manifest_injection_rejects_unrenamed_package(self) -> None:
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            (root / "AndroidManifest.xml").write_text(
                f'<manifest xmlns:android="{ANDROID_NS}" package="com.alightcreative.motion">'
                "<application /></manifest>",
                encoding="utf-8",
            )
            result = subprocess.run(
                [sys.executable, str(MANIFEST_SCRIPT), str(root)],
                check=False,
                capture_output=True,
                text=True,
            )
            self.assertNotEqual(result.returncode, 0)
            self.assertIn("run change_package.py first", result.stderr)

    def _make_payload(self, path: Path, *, duplicate_model: bool = False) -> None:
        with zipfile.ZipFile(path, "w") as archive:
            archive.writestr("classes.dex", b"payload dex one")
            archive.writestr("classes2.dex", b"payload dex two")
            archive.writestr("lib/arm64-v8a/libonnxruntime.so", b"arm64 runtime")
            archive.writestr("lib/armeabi-v7a/libonnxruntime.so", b"armv7 runtime")
            archive.writestr("lib/x86_64/libonnxruntime.so", b"unused x86 runtime")
            for name in REQUIRED_ASSETS:
                if name == "fused_model_uint8_256.onnx":
                    archive.writestr(f"assets/{name}", b"test-model")
                else:
                    archive.write(ASSET_DIR / name, f"assets/{name}")

    def test_payload_appends_dex_and_only_approved_native_abis(self) -> None:
        with tempfile.TemporaryDirectory() as directory:
            target = Path(directory) / "original.apk"
            payload = Path(directory) / "payload.apk"
            with zipfile.ZipFile(target, "w") as archive:
                archive.writestr("classes.dex", b"original dex")
                archive.writestr("classes11.dex", b"original final dex")
                archive.writestr("assets/original.txt", b"keep me")
            self._make_payload(payload)

            result = subprocess.run(
                [sys.executable, str(PAYLOAD_SCRIPT), str(target), str(payload)],
                check=False,
                capture_output=True,
                text=True,
            )
            self.assertEqual(result.returncode, 0, result.stderr)
            with zipfile.ZipFile(target, "r") as merged:
                names = set(merged.namelist())
                self.assertIn("classes12.dex", names)
                self.assertIn("classes13.dex", names)
                self.assertIn("assets/original.txt", names)
                self.assertIn("lib/arm64-v8a/libonnxruntime.so", names)
                self.assertIn("lib/armeabi-v7a/libonnxruntime.so", names)
                self.assertNotIn("lib/x86_64/libonnxruntime.so", names)
                self.assertIsNone(merged.testzip())

    def test_payload_rejects_duplicate_entries_without_replacing_target(self) -> None:
        with tempfile.TemporaryDirectory() as directory:
            target = Path(directory) / "original.apk"
            payload = Path(directory) / "payload.apk"
            with zipfile.ZipFile(target, "w") as archive:
                archive.writestr("classes.dex", b"original dex")
                archive.writestr("assets/fused_model_uint8_256.onnx", b"do not replace")
            self._make_payload(payload)
            original_bytes = target.read_bytes()

            result = subprocess.run(
                [sys.executable, str(PAYLOAD_SCRIPT), str(target), str(payload)],
                check=False,
                capture_output=True,
                text=True,
            )
            self.assertNotEqual(result.returncode, 0)
            self.assertIn("refusing to overwrite", result.stderr)
            self.assertEqual(target.read_bytes(), original_bytes)


if __name__ == "__main__":
    unittest.main()
