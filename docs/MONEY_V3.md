# Money V3: personal accounting and settlements

- Raw records remain cash movements. Existing records default to ordinary Income/Expense; no automatic name-based migration.
- People & settlements is available from Money Overview. Classify advances before receipts. Select the same person (trimmed, case-insensitive). Repayments allocate FIFO across that person's open principal in transaction-date order, independently for receivable and payable balances.
- Paid for someone and money lent are receivables, not personal expenses. A two-person split includes only the user's explicitly entered share in expense reports. Borrowing and principal repayment are cash movements, not earnings or personal expenses.
- Linked purchase refunds reduce the original purchase's personal spending period; cash is received in the actual refund period. Refunds cannot exceed the original expense. Own-account transfer records are excluded from consolidated cash and personal reports (no per-account balance model).
- The Money Overview separates recorded net cash flow, personal earnings/spending, and all-time unsettled amounts. Chart modes: personal spending or cash out. Budgets, Money Analytics, monthly statement, Home and Insights use personal projections.
- Optional due dates are shown and overdue claims highlighted in the ledger. No notification scheduling is introduced in this version.
- Stable record IDs and optional metadata survive JSON encoding, backup/restore and CSV export. Older app versions may drop the new fields if they rewrite records; do not downgrade with V3 data.
- Tests cover multiple advances, partial settlements, borrowing, splitting, invalid/overpaid repayments, deletion, refunds, transfers, and codec compatibility. Android CI and physical-device tests are required before release.
- Limitations: a split has one counterparty; no multi-person atomic allocation, stable contact IDs, per-account reconciliation, automatic migration, or settlement reminder notifications. Legacy rows need explicit classification.
