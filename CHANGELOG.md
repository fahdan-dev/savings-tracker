# Savings Tracker changes

## v1.1 · Phase 1

Android version **1.1** (code 3). This minor release adds per-goal currency, decimal USD and a user-visible upgrade workflow.

### Financial accuracy

- Track whole rupiah and integer USD cents. Separate active and archived totals by currency, with exact arithmetic across goals. No exchange rates are applied.
- Keep malformed text editable and reject incorrect decimal precision, grouping and out-of-range amounts. Preserve overdue deadlines on unrelated edits.
- Read balances and history consistently. Verify the full ledger in one normal aggregate query, with an exact fallback if SQLite overflows.
- Refuse to confirm malformed legacy reversals, even when the cached balance matches. Prevent duplicate in-flight saves and competing reversals.

### Upgrading a v1 database

The migration preserves original rows, IDs, timestamps and reversal links. Each legacy goal starts unassigned. Review the preview before confirming a currency, including on archived goals. IDR keeps its integer value. Whole USD becomes cents exactly once. Confirmation is permanent. Leave mixed or uncertain histories unconfirmed. Older transaction dates are labeled using UTC because their original calendar day is unknown.

Before upgrading, check the signing certificate and test on disposable data. Never uninstall to work around a failed update or downgrade an upgraded database. After an interrupted save, inspect history before retrying.

### Reliability and remaining checks

Database open repairs trigger definitions only when needed. Host measurements showed fewer schema writes and lower median open times. On one Android 16 phone, the isolated optimized build launched faster than the debug build. Their datasets differed, so this is not a controlled speedup estimate. Settings shows a retryable error on preference write I/O failure. Both translations are packaged for offline switching. Release builds stay unsigned unless signing is explicitly configured. The sideload APK uses the same Android debug certificate as v1.0.1 by explicit choice.

The [validation record](docs/stabilization.md) covers 113 host cases, 16 connected tests, a disposable v1 upgrade and interrupted writes. Physical testing used synthetic data and isolated IDs. Minimum API, power loss, accessibility and long-term testing remain open.
