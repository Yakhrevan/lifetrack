#!/usr/bin/env bash
# Run only on an isolated Android emulator. Never clear app data.
set -Eeuo pipefail
pkg=com.yakhrevan.lifetrack
serial="${ANDROID_SERIAL:-$(adb devices | awk '$1 ~ /^emulator-/ && $2=="device" {print $1; exit}')}"
[[ "$serial" == emulator-* ]] || { echo "Isolated emulator required"; exit 2; }
a() { adb -s "$serial" "$@"; }
out=app/build/reports/lifetrack-profile
mkdir -p "$out"
trap 'rc=$?; echo "Profiling failed at line $LINENO (exit $rc): $BASH_COMMAND" | tee -a "$out/summary.txt"; exit "$rc"' ERR
: > "$out/summary.txt"
a wait-for-device
# Gradle connected tests may uninstall both APKs after the test run.
# Reinstall the exact build from this job, preserving any retained data.
apk=app/build/outputs/apk/debug/app-debug.apk
[[ -s "$apk" ]] || { echo "Missing debug APK: $apk"; exit 2; }
a install -r -g "$apk" 2>&1 | tee "$out/install.txt"
a shell input keyevent KEYCODE_WAKEUP
a shell wm dismiss-keyguard || true
a shell am force-stop "$pkg"
# Clear only the isolated emulator crash buffer so old test-process crashes do not pollute this measurement.
a logcat -b crash -c
launch() {
  a shell am start -W -n "$pkg/.MainActivity"
}
launch 2>&1 | tee "$out/startup.txt"
grep -Eiq 'Status:[[:space:]]*ok' "$out/startup.txt" || { echo "Activity launch not successful" | tee -a "$out/summary.txt"; exit 1; }
# Wait for process and memory stats, including cold-start rendering.
sleep 3
a shell pidof "$pkg" | tee "$out/pid-before.txt"
# Modern meminfo provides TOTAL PSS; older layouts may use the TOTAL row.
pss() {
  awk '/TOTAL PSS:/ {for(i=1;i<=NF;i++) if($i=="PSS:"){value=$(i+1); print value; printed=1; exit}} /^[[:space:]]*TOTAL[[:space:]]+[0-9]+/ {fallback=$2} END {if(!printed && fallback!="") print fallback}' "$1"
}
a shell dumpsys meminfo "$pkg" > "$out/memory-before.txt"
: > "$out/resume.txt"
for i in $(seq 1 10); do
  a shell input keyevent KEYCODE_HOME
  launch >> "$out/resume.txt" 2>&1
  sleep 1
done
a shell pidof "$pkg" | tee "$out/pid-after.txt"
a shell dumpsys meminfo "$pkg" > "$out/memory-after.txt"
a shell dumpsys gfxinfo "$pkg" > "$out/frame-stats.txt"
a logcat -b crash -d > "$out/crash-log.txt"
if grep -Fq "Process: $pkg," "$out/crash-log.txt"; then
  echo "LifeTrack process crash recorded" | tee -a "$out/summary.txt"; exit 1
fi
before=$(pss "$out/memory-before.txt")
after=$(pss "$out/memory-after.txt")
[[ "$before" =~ ^[0-9]+$ && "$after" =~ ^[0-9]+$ ]] || { echo "Missing memory measurements" | tee -a "$out/summary.txt"; exit 1; }
printf 'PSS before: %s KiB\nPSS after: %s KiB\nDelta: %s KiB\n' "$before" "$after" "$((after-before))" | tee -a "$out/summary.txt"
echo "Ten lifecycle cycles completed; no LifeTrack Java crash observed in this window. PSS change is observational, not proof of leak freedom." | tee -a "$out/summary.txt"
