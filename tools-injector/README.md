# Original-APK AI tools payload

This standalone Android module is a build container only. CI compiles its DEX and ONNX Runtime libraries, then merges those plus the approved model and license assets into the rebuilt `research/base.apk`. It is not the delivered app and must not be published or installed separately.

## First prototype

The payload implements an image-to-relative-depth prototype using the 256-pixel `fused_model_uint8_256.onnx` export of Depth Anything V2-Small. The model is downloaded during `.github/workflows/recolor-apk.yml`; its binary is intentionally excluded from Git. The official Small weights are Apache-2.0. Base/Large/Giant weights (CC BY-NC 4.0) are not bundled. ONNX Runtime Android 1.20.0 is MIT-licensed. Full license texts and ONNX Runtime third-party notices ship in the APK and are accessible from the AI Tools screen.

The model estimates relative depth only; it is not a metric-distance sensor. Inference runs locally after installation. Test it on actual Android devices before treating it as production-ready.

## Build and inject

Requires JDK 17, Gradle 8.7, and Android SDK platform 35. CI downloads the upstream model, builds `app-release-unsigned.apk`, applies `scripts/inject_tools_manifest.py` to the apktool-decoded host app, rebuilds it, and runs `scripts/inject_tool_payload.py` to append DEX, ARM runtime libraries, the model, and notices before zipaligning and signing.

The manifest injection expects the original app package to have already been changed to `com.ankitmotion.plus`, while the original Home and Editor activity class names remain unchanged. Do not inject the helper app's manifest or resources wholesale; the payload classes deliberately use platform widgets and no generated app resources.
