#!/usr/bin/env bash
# Retry transient Maven dependency rate limiting only, not failed test assertions.
set -euo pipefail

max_attempts=3
log=$(mktemp)
trap 'rm -f "$log"' EXIT

for ((attempt=1; attempt<=max_attempts; attempt++)); do
    echo "Android integration test attempt $attempt/$max_attempts"
    set +e
    gradle assembleDebug connectedDebugAndroidTest 2>&1 | tee "$log"
    statuses=("${PIPESTATUS[@]}")
    set -e
    status=${statuses[0]}
    if (( statuses[1] != 0 )); then
        echo "Could not capture Gradle output." >&2
        exit "${statuses[1]}"
    fi
    if (( status == 0 )); then
        bash scripts/profile-emulator.sh
        exit 0
    fi
    if (( attempt == max_attempts )) ||
        ! grep -Eq 'Could not resolve all files for configuration|Could not resolve [[:alnum:]]' "$log" ||
        ! grep -Eq 'Received status code 429 from server: Too Many Requests' "$log" ||
        grep -Eiq 'There were failing tests|Tests on .* failed|[0-9]+ tests completed, [1-9][0-9]* failed|AssertionError|INSTRUMENTATION_FAILED' "$log"; then
        exit "$status"
    fi
    delay=$((attempt * 45))
    echo "Dependency service rate limited the build; retrying after ${delay}s."
    sleep "$delay"
done
