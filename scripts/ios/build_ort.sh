#!/usr/bin/env bash
# ONNX Runtime'ı iOS (iphoneos arm64) için kaynaktan derler ve iosApp/ORT altına koyar:
#   iosApp/ORT/onnxruntime.framework   (C/C++ API, dinamik çerçeve)
#   iosApp/ORT/objc/                   (ORT'nin Objective-C sarmalayıcısının kaynakları)
# Microsoft'un hazır iOS paketleri (SPM deposu, download.onnxruntime.ai) artık erişilemediği için gerekli.
# Kullanım: scripts/ios/build_ort.sh [sürüm]   (ör. v1.32.0)
set -euo pipefail
VER="${1:-v1.32.0}"
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
OUT="$ROOT/iosApp/ORT"
WORK="${ORT_WORK:-$ROOT/build/ort-src}"
rm -rf "$WORK"
git clone --depth 1 --branch "$VER" --recurse-submodules --shallow-submodules https://github.com/microsoft/onnxruntime.git "$WORK"
cd "$WORK"
python3 -m pip install --quiet --break-system-packages -r requirements-dev.txt 2>/dev/null || python3 -m pip install --quiet --break-system-packages numpy packaging flatbuffers || true
./build.sh --config Release --use_xcode --ios --apple_sysroot iphoneos --osx_arch arm64 --apple_deploy_target 16.0 \
  --build_apple_framework --skip_tests --parallel --compile_no_warning_as_error \
  --cmake_extra_defines CMAKE_POLICY_VERSION_MINIMUM=3.5 onnxruntime_BUILD_UNIT_TESTS=OFF
FW=$(find build -type d -name "onnxruntime.framework" -path "*iphoneos*" | head -1)
echo "çerçeve: $FW"
rm -rf "$OUT" && mkdir -p "$OUT/objc"
cp -R "$FW" "$OUT/"
cp -R objectivec/* "$OUT/objc/"
rm -rf "$OUT/objc/test" "$OUT/objc/docs" 2>/dev/null || true
find "$OUT" -maxdepth 3 | head -80
