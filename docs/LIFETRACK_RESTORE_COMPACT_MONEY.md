# LifeTrack 1.2.4-rc targeted hotfix

- Restore the original compact 115 dp expense donut and side legend; remove the extra personal accounting summary and Personal spending/Cash paid out toggle. The chart shows gross recorded external cash expenses, excluding internal transfers. Accurate arc sweeps, all categories, period-aware details, and click handling remain.
- People & settlements remains accessible via a compact link below recent transactions. Personal accounting calculations, repayments, contact IDs, budget logic and existing features remain unchanged.
- A successful explicit restore completes onboarding inside the rollback-protected operation. An empty legacy profile section no longer erases the existing profile. Previously restored records/profile can open Home even if an old backup omitted setup_complete.
- File and local snapshot restores refresh the same app state, categories, theme, goals, hydration settings, and widgets; snapshot errors are surfaced. Manual exports read the durable canonical repository instead of stale UI state.
- Fix quick-add water date argument: the label is now passed as a note, not an invalid date.
- Restore is still replacement, not merge. Data already absent from the selected backup cannot be recovered by this patch. Existing local files and backups are not deleted by the patch.
- Instrumentation regressions cover legacy profile and entry-only restore. Verify CI and on-device upgrades before release. No personal profile defaults are added.
