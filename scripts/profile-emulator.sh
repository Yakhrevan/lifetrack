#!/usr/bin/env bash
# Run only on an isolated Android emulator. No data reset or third-party test tools.
set -euo pipefail
pkg=com.yakhrevan.lifetrack
serial="${ANDROID_SERIAL:-$(adb devices | awk '$1 ~ /^emulator-/ && $2=="device" {print $1; exit}')}"
[[ "$serial" == emulator-* ]] || { echo "Isolated emulator required"; exit 2; }
a() { adb -s "$serial" "$@"; }
out=app/build/reports/lifetrack-profile
mkdir -p "$out"
a wait-for-device
a shell am force-stop "$pkg"
a shell am start -W -n "$pkg/.MainActivity" > "$out/startup.txt"
grep -q 'Status: ok' "$out/startup.txt"
sleep 2
a shell dumpsys meminfo "$pkg" > "$out/memory-before.txt"
grep -q 'TOTAL PSS:' "$out/memory-before.txt"
for i in $(seq 1 10); do
  a shell input keyevent KEYCODE_HOME
  a shell am start -W -n "$pkg/.MainActivity" >> "$out/resume.txt"
  sleep 1
done
a shell dumpsys meminfo "$pkg" > "$out/memory-after.txt"
grep -q 'TOTAL PSS:' "$out/memory-after.txt"
a shell dumpsys gfxinfo "$pkg" > "$out/frame-stats.txt"
a logcat -b crash -d > "$out/crash-log.txt"
if grep -E -q "Process: $pkg([,[:space:]]|$)" "$out/crash-log.txt"; then
  echo "LifeTrack process crash recorded"; exit 1
fi
before=$(awk '/TOTAL PSS:/ {print $3; exit}' "$out/memory-before.txt")
after=$(awk '/TOTAL PSS:/ {print $3; exit}' "$out/memory-after.txt")
[[ "$before" =~ ^[0-9]+$ && "$after" =~ ^[0-9]+$ ]] || { echo "Missing memory measurements"; exit 1; }
printf 'PSS before: %s KiB\nPSS after: %s KiB\nDelta: %s KiB\n' "$before" "$after" "$((after-before))" | tee "$out/summary.txt"
echo "Smoke profiling complete; PSS change is observational, not proof of leak freedom." | tee -a "$out/summary.txt"
