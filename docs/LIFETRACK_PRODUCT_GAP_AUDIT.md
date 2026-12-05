# LifeTrack product gap audit
Scope: official product documentation, not hands-on competitive testing. Review baseline main 701ca220 and feature branch.

| Product / official reference | Relevant feature | LifeTrack gap / acceptance |
| --- | --- | --- |
| [TickTick](https://ticktick.com/features) | Constant reminders, calendar, habits, Pomodoro | Opt-in bounded exact-learning-task loop added; full per-task alarm controls and multiple alarms pending |
| [Todoist](https://www.todoist.com/help/todoist/features/introduction-to-reminders-9PezfU) | Configurable recurring reminders | Existing task recurrence; audit per-occurrence snooze, time changes, multiple reminder UX |
| [WaterMinder](https://waterminder.com/) | Personalized hydration, smart reminders, quick logging | Hydration overnight, snooze and settings fixes; adaptive timing and device delivery validation pending |
| [Habitica](https://habitica.com/static/features) | Rewards and habit progression | Study achievements exist; cross-module rewards pending |
| [Forest](https://forestapp.cc/) | Focus timer, history, distraction management | Study timer and digital wellbeing present; distraction policy and focus-session integration pending |
| [Anki](https://apps.ankiweb.net/) | Intelligent flashcard scheduling | Flashcards and review dates exist; retention metrics and adaptive review validation pending |
| [Notion](https://www.notion.com/help/guides/getting-started-with-projects-and-tasks) | Connected projects, tasks, notes and views | Study resources and notes exist; relationships, unified search and cross-linking pending |

## Release gates
- CI unit tests, lint, APK, instrumentation and profiling must pass on exact commit; review PSS before/after, startup, frame stats and crash log; no claim of leak-free operation.
- Physical UAT: screen on/off, voice playback and fallback, blocked notifications, DND, exact permission, ring stop/timeout, reboot, battery/Doze, water actions and existing-data in-place update.
- Signed APK: verify existing installed certificate; use existing certificate-gated workflow and confirm real signed artifact; no signing bypass or uninstall.
- Adaptive learning insights are offline rules using study minutes, past adherence and due revisions; not an LLM, no automatic schedule rewriting.
