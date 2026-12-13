#!/usr/bin/env python3
"""Merge the generated tool DEX/runtime/model/notices into a rebuilt original APK."""
from __future__ import annotations

import os
import re
import sys
import tempfile
import zipfile
from pathlib import Path

DEX_RE = re.compile(r"classes(?:(\d+))?\.dex$")
ALLOWED_ABIS = ("arm64-v8a", "armeabi-v7a")
MODEL_ASSET = "assets/fused_model_uint8_256.onnx"
LICENSE_ASSETS = {
    "assets/ai-tools-licenses.txt",
    "assets/LICENSE-Depth-Anything-V2-Apache-2.0.txt",
    "assets/LICENSE-Depth-Anything-Android-Apache-2.0.txt",
    "assets/LICENSE-ONNXRuntime-MIT.txt",
    "assets/ONNXRuntime-ThirdPartyNotices.txt",
}
REQUIRED_ASSETS = LICENSE_ASSETS | {MODEL_ASSET}


def dex_index(name: str) -> int | None:
    match = DEX_RE.fullmatch(name)
    if not match:
        return None
    return int(match.group(1) or 1)


def main() -> None:
    if len(sys.argv) != 3:
        raise SystemExit("usage: inject_tool_payload.py <rebuilt-original.apk> <tool-payload.apk>")
    target = Path(sys.argv[1])
    payload = Path(sys.argv[2])
    if not target.is_file() or not payload.is_file():
        raise SystemExit("target APK or tool payload APK is missing")

    target_mode = target.stat().st_mode & 0o777
    with zipfile.ZipFile(target, "r") as original, zipfile.ZipFile(payload, "r") as tools:
        original_names = set(original.namelist())
        max_dex = max(
            (index for name in original_names if (index := dex_index(name)) is not None),
            default=0,
        )
        tool_dexes = sorted(
            (name for name in tools.namelist() if dex_index(Path(name).name) is not None),
            key=lambda name: dex_index(Path(name).name) or 0,
        )
        if not tool_dexes:
            raise SystemExit("tool payload APK contains no DEX files")

        additions: dict[str, bytes] = {}
        for offset, source_name in enumerate(tool_dexes, start=1):
            new_index = max_dex + offset
            target_name = "classes.dex" if new_index == 1 else f"classes{new_index}.dex"
            additions[target_name] = tools.read(source_name)

        native_abis: set[str] = set()
        for name in tools.namelist():
            if name.startswith("lib/") and name.endswith(".so"):
                parts = name.split("/")
                if len(parts) >= 3 and parts[1] in ALLOWED_ABIS:
                    additions[name] = tools.read(name)
                    native_abis.add(parts[1])
            elif name in REQUIRED_ASSETS:
                additions[name] = tools.read(name)

        if not native_abis:
            raise SystemExit("tool payload APK contains no supported ARM ONNX Runtime libraries")
        missing_abis = set(ALLOWED_ABIS) - native_abis
        if missing_abis:
            raise SystemExit("tool payload is missing ABI libraries: " + ", ".join(sorted(missing_abis)))
        missing_assets = REQUIRED_ASSETS - additions.keys()
        if missing_assets:
            raise SystemExit("tool payload APK missing assets: " + ", ".join(sorted(missing_assets)))
        duplicates = original_names & additions.keys()
        if duplicates:
            raise SystemExit("refusing to overwrite original APK entries: " + ", ".join(sorted(duplicates)))

        with tempfile.NamedTemporaryFile(prefix="injected-", suffix=".apk", dir=target.parent, delete=False) as tmp:
            tmp_path = Path(tmp.name)
        try:
            with zipfile.ZipFile(tmp_path, "w", allowZip64=True) as merged:
                for info in original.infolist():
                    copied = zipfile.ZipInfo(info.filename, info.date_time)
                    copied.compress_type = info.compress_type
                    copied.comment = info.comment
                    copied.extra = info.extra
                    copied.internal_attr = info.internal_attr
                    copied.external_attr = info.external_attr
                    copied.create_system = info.create_system
                    merged.writestr(copied, original.read(info.filename))
                for name, data in additions.items():
                    merged.writestr(name, data, compress_type=zipfile.ZIP_DEFLATED, compresslevel=6)

            with zipfile.ZipFile(tmp_path, "r") as merged:
                corrupt_entry = merged.testzip()
                if corrupt_entry is not None:
                    raise SystemExit(f"merged APK failed ZIP CRC validation at {corrupt_entry}")
            os.chmod(tmp_path, target_mode)
            tmp_path.replace(target)
        finally:
            if tmp_path.exists():
                tmp_path.unlink()

    print(
        f"Injected {len(tool_dexes)} DEX file(s), "
        f"{sum(1 for path in additions if path.startswith('lib/'))} ARM native libraries, "
        f"and {len(REQUIRED_ASSETS)} model/license assets into {target}"
    )


if __name__ == "__main__":
    main()
