# LifeTrack 1.2.3-rc — integrity hardening

This branch preserves the general-purpose app, existing screen designs, application ID and features. It does not insert personal profiles, contacts, sample records or learning content.

## Changes

- Hydration: canonical tracker rows are authoritative. Schema 1 hydration is merged once by ID; matching canonical amounts and dates win, and legacy time metadata is preserved. Legacy-only records are imported conservatively because historical deletions cannot be distinguished from unsynchronized records. Raw pre-migration data is retained for recovery. New writes never re-import the retired duplicate list.
- Backup: format 2 adds portable planner, alarm, timer, focus, health settings, launcher and legacy habit history stores. Legacy format 1 and entry-array backups remain readable. Device credentials, document permissions, delivery caches, and backup vault material are intentionally excluded. Malformed tracker data blocks mutation instead of being silently replaced.
- Concurrent writes: canonical tracker CRUD uses a process-wide monitor and durable commits against the latest stored list. Task, habit, routine, note, goal, study and focus mutations use per-repository synchronization. Whole-list replacement is restricted to explicit restore/reset or existing whole-list APIs; this is not a complete Room migration or a cross-process transaction engine.
- Versioning: app versionCode 7, versionName 1.2.3-rc; tracker schema 2 and backup format 2. The normal Android downgrade path is blocked by versionCode. Forced installation of an older APK, rooting, and manual editing cannot be made safe by a new version alone.
- Money: person IDs are persisted and included in CSV/backup; old name-based data retains a deterministic identity. New people can be distinguished even when their display names match. Exact chart periods are passed to category detail; paired comparisons include both displayed ranges without including intervening dates.
- Local backup retention: keep the newest ten indexed local snapshots, remove only validated app-owned evicted files after durable index update, and prune older orphaned app snapshots only when ten valid indexed files remain. Off-device files are not deleted.
- Maintainability: extract MoneyAnalyticsScreen, MoneyTransactionOverlays, MoneyDateScope and the detail state presenter; tracker state belongs to TrackerEntriesViewModel. Existing visual components are reused. This is incremental separation, not a wholesale rewrite of every screen.

## Validation

Regression tests cover migration, same-name contacts, legacy contact identity, invalid repayments, chart boundaries, old backups, portable settings, concurrent canonical writes and hydration deletion with stale legacy data. Run unit tests, lint, APK build and emulator UAT before merge. Physical-device upgrade, real signed APK compatibility and backup/restore on the user's device remain separate gates.
