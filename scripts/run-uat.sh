#!/usr/bin/env bash
# Native Android SDK / Gradle only. Run on an isolated emulator, never clear personal data.
set -euo pipefail
cd "$(dirname "$0")/.."
GRADLE="${GRADLE_BIN:-gradle}"
if [[ -z "${ANDROID_SERIAL:-}" ]]; then
  export ANDROID_SERIAL="$(adb devices | awk '$1 ~ /^emulator-/ && $2=="device" {print $1; exit}')"
fi
[[ "$ANDROID_SERIAL" == emulator-* ]] || { echo "UAT requires an isolated emulator"; exit 2; }
adb -s "$ANDROID_SERIAL" wait-for-device
"$GRADLE" testDebugUnitTest lintDebug assembleDebug connectedDebugAndroidTest
echo "Automated UAT passed. Physical speaker, OEM floating alerts, and real Doze timing still require manual verification."
