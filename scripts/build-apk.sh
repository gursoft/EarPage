#!/usr/bin/env bash
# Android APK (ve Play Store için AAB) üretir.
# Çıktılar:
#   composeApp/build/outputs/apk/release/composeApp-release.apk
#   composeApp/build/outputs/bundle/release/composeApp-release.aab
set -euo pipefail
cd "$(dirname "$0")/.."
chmod +x gradlew
./gradlew :composeApp:assembleRelease :composeApp:bundleRelease
mkdir -p dist
cp composeApp/build/outputs/apk/release/composeApp-release.apk dist/EarPage.apk
cp composeApp/build/outputs/bundle/release/composeApp-release.aab dist/EarPage.aab
echo "Hazır: dist/EarPage.apk ve dist/EarPage.aab"
