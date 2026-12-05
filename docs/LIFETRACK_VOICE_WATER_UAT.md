# LifeTrack voice + hydration reliability acceptance
Native Gradle/JUnit/Android instrumentation on API 35; no paid test platform. Run `bash scripts/run-uat.sh` on an isolated Android emulator. CI status is authoritative, not this checklist.

## Competitor benchmark
- TickTick: https://ticktick.com/features — recurring tasks, multiple/constant reminders, calendar, habits, focus.
- Todoist: https://www.todoist.com/help/todoist/features/introduction-to-reminders-9PezfU — configurable recurring alerts.
- WaterMinder: https://waterminder.com/ — hydration-specific smart reminders and progress.
- This change focuses on voice/chime fallback, hydration snooze, overnight hours, settings consistency and native regression testing. Constant ringing, multi-reminder UX, full feature parity, and smart meeting-aware deferral remain separate work.

## Acceptance gates
1. Unit tests, lint, APK, connected Android tests all green for exact SHA.
2. Water notification quick log and snooze use one settings store; disabled water cancels both work requests; goal reached and overnight boundaries suppress alerts.
3. Voice mode opt-in with offline English voice; quiet hours, channel mute and DND respected. Chime remains if no voice engine. No cloud service.
4. On actual phone check spoken content, OEM heads-up, snooze, screen locked, reboot, Doze and exact-alarm timing. No physical-phone pass inferred from CI.
5. Preserve personal data; signed update only if certificate matches. Do not uninstall.
