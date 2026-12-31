# Phase 1 correctness and migration report

This records the initial implementation at `b39f34e`. The [v1.1 stabilization addendum](stabilization.md) supersedes its version, warning counts, test totals, signing guidance and readiness assessment.

## Scope and baseline

This is a development build of Savings Tracker 1.0.1 (code 2), package `com.savings.tracker`. The app still uses the original four modules, Kotlin 2.1.20, Hilt, Jetpack Compose and Material 3, Room 2.7.1, and DataStore. The build used JDK 17.0.21, Gradle 8.11.1, AGP 8.9.2, min SDK 26 and compile/target SDK 35. Robolectric 4.14.1 is a host-test dependency only. The debug variant uses `com.savings.tracker.debug` and `1.0.1-debug`. No version bump or release was prepared.

The original local `main` was clean at `40f631e`. A fetch showed three upstream documentation/license commits through `7b60413` and no source changes. The development branch `fix/phase-1-correctness` starts at that fetched tip so the README and license work are retained. Local main stayed in place. A timestamped source ZIP, SHA-256 list and Git history bundle were created outside this repository before editing. User databases, connected devices, signing keys and remote branches were outside the work.

The starting ZIP passed its integrity check with 119 tracked files. Both SHA-256 values matched on recheck and Git verified the bundle. No unrelated local files were staged.

The initial debug assembly succeeded. The existing 43 domain and 14 UI test results were green (Gradle up to date). Data and application host tests had no sources. The data and UI instrumentation packages built. UI lint failed on `LocalContextConfigurationRead` in `AppLocale.kt`. The locale provider now reads `LocalConfiguration.current` while keeping the activity wrapper required for Hilt. No separate Detekt or ktlint task was present.

## What changed and how to reproduce it

Paths below are relative to [modules](../modules). Kotlin packages start under `src/main/kotlin/com/savings/tracker`.

| Exercise | Previous result or risk | Phase 1 result | Main code |
|---|---|---|---|
| Paste `-50000`, `100abc500` or thirteen significant digits | Characters stripped or digits truncated | Original text stays editable, localized error, save blocked | `domain/validation/MoneyInput.kt`, `ui/goalform/GoalFormViewModel.kt`, `ui/transaction/TransactionFormViewModel.kt` |
| Type `0000000000015` | Zeros consumed the old limit | 15 major units | `domain/model/Money.kt`, `domain/validation/GoalValidator.kt` and `TransactionValidator.kt` |
| Change the default from IDR to USD with a funded goal | Existing balance could acquire a different symbol | Default only seeds new goals. Stored goals keep their unit | `domain/model/Currency.kt`, `ui/components/CurrencyPicker.kt`, `ui/format/Formatters.kt` |
| Open v1 with USD selected | No historical evidence for each goal | Every old goal starts unassigned and needs a preview and confirmation | `data/db/SavingsDatabase.kt`, `ui/goaldetail/GoalDetailScreen.kt` |
| Rename a goal that expired yesterday | Creation rule blocked the edit | Current persisted deadline can stay or be removed. A different past date fails | `domain/usecase/GoalUseCases.kt`, `data/repository/SavingsRepositoryImpl.kt` |
| Move a funded goal between active and archived | Independent collections could briefly disagree | One list emission partitions both sets by currency | `domain/model/DashboardData.kt`, `domain/usecase/ObserveUseCases.kt` |
| Observe detail/history during a write or currency assignment | Independent reads could pair new metadata with old entries | Room invalidation triggers a transactional read of related data | `data/repository/SavingsRepositoryImpl.kt`, `ui/history/HistoryViewModel.kt` |
| Sum two balances of `Long.MAX_VALUE` | Saturation displayed one maximum | Exact total `18446744073709551614` in that currency's minor units | `domain/model/Money.kt`, `domain/model/DashboardData.kt` |
| Verify while recording or reversing | Separate balance reads could report transient drift and scale with goal count | One snapshot and a grouped query, with exact overflow handling | `data/db/dao/TransactionDao.kt`, `data/repository/SavingsRepositoryImpl.kt` |
| Select March 10, 2024 and change zone | Local midnight could move to the previous day | March 10 remains the selected day independent of the clock | `domain/model/Transaction.kt`, `ui/transaction/TransactionFormScreen.kt`, `ui/history/HistoryScreen.kt` |
| Tap Save repeatedly, recreate an unfinished form or request an unknown type | Duplicate-launch window, lost drafts or accidental deposit fallback | Synchronous save guard, bounded saved state, invalid type blocks writes | Both form ViewModels and `ui/components/DomainErrorText.kt` |

### Local changes

The local commit `0f7beb1` keeps the cross-module contract, migration, UI and adapted existing assertions together. Commit `543c5b4` adds host-only test dependencies and the regression suites. The documentation commit records these results. Use `git log --oneline 7b60413..HEAD` on the development branch for the full local sequence.

### Findings that needed qualification

The Compose integration test also found an archive prompt rendered in English on an Indonesian screen. Android popup windows can resolve resources against the host configuration. The archive flow now resolves localized strings before entering the dialog and reuses the existing confirmation component. Date pickers also receive the selected app language. Both create buttons have explicit action descriptions. In debug builds a failed ledger comparison logs a count, keeping names and amounts in the in-app diagnostic view.

The original repository already used transactions for ledger writes, rechecked balances, rejected archived writes and protected reversals with a unique index. The inconsistent reads concerned **verification** and multi-source UI observations. Oversaving the target remains allowed. A reversal is a new opposite entry. There is no ordinary transaction deletion or auto-repair. The schema uses triggers for many rules described as CHECK constraints in the old design notes. The exported timestamp indexes use SQLite's default ascending order. Settings live in DataStore. The only historical Room schema in the checkout was v1.

## Input and arithmetic policy

The field owns the raw text. Only parsing trims surrounding whitespace. Blank means no value. An entered zero is a nonpositive amount error. Plain integers allow leading zeros. Grouped integers require a nonzero leading group of one to three digits, then exactly three digits per group. Use ASCII digits. Internal spaces, currency signs, minus/plus signs, scientific notation, mixed conventions, missing integer or fractional parts and excess precision fail closed. The app never guesses a second locale or rounds pasted values.

| Language | Group | Decimal | Accepted examples | Rejected examples |
|---|---|---|---|---|
| Indonesian | `.` | `,` | IDR `1.000.000`, USD `1.000,05` | IDR `12,50`, `1.00.000` |
| English | `,` | `.` | IDR `1,000,000`, USD `12.5` or `12.50` | USD `12.999`, `1,00,000` |

A separator matching valid grouping in the active language means grouping. For example `10.000` in Indonesian means ten thousand. Use an ungrouped integer if the source locale is uncertain. Language controls punctuation. IDR has zero decimal places, USD has two. Both target and transaction caps remain exactly **999,999,999,999 major units** (USD 999,999,999,999.00). The cap applies to the numeric result after removing padding. Malformed input, out-of-business-range amounts and unrepresentable integers have separate errors. Balances can exceed the target or individual entry cap, up to the signed 64-bit limit.

`Money` rejects cross-currency arithmetic. Deposits, withdrawals, reversals and whole-unit scaling use checked operations. Per-currency `BigInteger` totals and integer percentages never saturate financial values. Only the bounded progress indicator becomes a Float after decimal division. Nonpositive targets yield zero progress in domain math. Invalid stored values are rejected on mapping so a screen can show an error instead of presenting corrupt totals.

## Storage and upgrade policy

Compare [v1](../modules/data/schemas/com.savings.tracker.data.db.SavingsDatabase/1.json) with [v2](../modules/data/schemas/com.savings.tracker.data.db.SavingsDatabase/2.json). A single explicit migration covers both money and dates. There is no destructive fallback.

| Storage | v1 | v2 |
|---|---|---|
| `savings_goals` | Eight columns, whole-number target and cache | Adds nullable `currency TEXT`. Confirmed goals store minor units |
| `transactions` | Eight columns, whole-number amount, two timestamps and reversal link | Adds nullable `calendar_day INTEGER`. New amounts are minor units and new rows require a day |
| `legacy_usd` | Absent | Immutable `id TEXT PRIMARY KEY` referencing the transaction with delete restricted, plus `cents INTEGER NOT NULL` |
| Keys and indexes | Two goal indexes, four transaction indexes including unique reversal, restricted FKs | All retained. Mapping indexed by primary key |
| Settings | DataStore outside Room | No settings reset. Default currency has no authority over historical rows |

1. Room adds two nullable columns and an empty mapping table. Existing amounts, IDs, creation and occurrence timestamps, notes, reversal links, deadlines and archive states stay unchanged. The app has no evidence for the old intended currency or time zone.
2. Unassigned goals display neutral numbers and are excluded from currency totals with an explicit notice. Open the goal, including through the archived filter when necessary. Review its balance, target, history and count. Select a unit to see a preview. Leave without confirming if the intent is uncertain. Editing, cash movements and reversals require confirmation.
3. Explicit IDR confirmation keeps every number. Explicit whole-dollar confirmation treats 100 as $100.00 and stores 10,000 cents for the cache and target. The original transaction rows remain immutable. Corresponding cents are appended separately and joined by transaction ID. New USD entries use cents directly. This is a unit choice for the whole goal, never a foreign exchange calculation.
4. The repository verifies the exact signed ledger before confirmation and checks the resulting balance in the same write transaction. Drift, overflow or failed inserts prevent conversion. An archived goal can be assigned a historical currency without being unarchived. New goals choose their unit at creation. Once set, the unit is fixed even before the first entry. A mistaken assignment has no in-app undo.
5. Goal and transaction dates are ISO epoch days. New transaction `created_at` remains an instant. The selected day controls display and grouping. For old rows the UI labels the UTC day of the preserved `occurred_at` using floor division, including pre-1970 values. This may differ from the original local date. Results sort by effective day, creation timestamp and ID descending.

## Verification and performance

The verifier runs inside `RoomDatabase.withTransaction` and performs no financial writes. A left join includes archived and empty goals. Signed integer `SUM` counts each entry once, including reversals. `COALESCE` supplies zero for no entries and selects confirmed cents for legacy dollars. A database failure aborts verification and never returns a partial success. A real balance disagreement returns an explicit mismatch. Cancellation propagates.

SQLite can overflow during summation even when the final result fits. Only its integer-overflow exception selects a second path in the same snapshot. Two bulk reads then sum effective entries in `BigInteger`, for at most three application reads including the failed aggregate. This path uses memory proportional to the ledger. Other exceptions fail verification. The fallback was tested with over 92,000 individually valid deposits and with an offsetting withdrawal.

The query-budget test reproduces the previous goal read plus per-goal conditional SQL against the same disposable database, then calls the current repository. See `LedgerIntegrityTest.queryBudget` under [data tests](../modules/data/src/test/kotlin/com/savings/tracker/data/LedgerIntegrityTest.kt). Each goal has one deposit. The benchmark warms up each path once, then reports the median of three timed repetitions per size. Counts come from Room's query callback and exclude transaction control. The baseline loop uses the old SQL directly rather than the old generated suspend DAO, so the times compare query strategies on this host. They are not device latency estimates.

| Goals | Old SELECTs | New SELECTs | Old median (ms) | New median (ms) |
|---:|---:|---:|---:|---:|
| 1 | 2 | 1 | 6.772 | 4.168 |
| 10 | 11 | 1 | 12.773 | 3.460 |
| 100 | 101 | 1 | 126.544 | 5.516 |
| 1000 | 1001 | 1 | 169.282 | 6.330 |

A second run with the test tasks forced to execute and the Gradle build cache disabled reproduced the query counts. Its median times varied, as expected for a host benchmark.

| Goals | Old median (ms), repeat | New median (ms), repeat |
|---|---:|---:|
| 1 | 10.809 | 6.010 |
| 10 | 19.129 | 3.922 |
| 100 | 94.322 | 3.802 |
| 1,000 | 207.421 | 7.010 |

The captured plan for the actual audit scans goals via the primary-key index and searches transactions via `index_transactions_goal_id_occurred_at` and the cents mapping via its primary key. No extra index was needed for verification. History's calendar expression can still require a sort.

## Initial test evidence

| Layer | Baseline | Passing tests | Coverage |
|---|---:|---:|---|
| domain | 43 | 55 | Exact arithmetic, parser, deadline, date, result and flow contracts |
| data | No host tests | 24 | Room repository contract, six v1 migration cases, trigger checks, races and query benchmark |
| ui | 14 | 20 | Form state, real ViewModels, duplicate gating, settings and locale formatting |
| app | No host tests | 3 | Real activity, navigation, Hilt, Room, language and theme through Compose |

**102 host tests passed**, zero failed, errored or skipped. All four test tasks also passed a forced offline rerun with the build cache disabled. The shared data instrumentation source ran on the host. It counts once here. The full journeys created IDR and USD goals, used whole-field replacements to simulate pasting, blocked invalid precision, recorded both transaction directions, reversed a withdrawal, archived, unarchived, and checked separate totals. They also edited an overdue goal, changed theme and language, and checked a visible English error on a 320 dp wide host. Dashboard accessibility and dialog localization were checked using Compose semantics.

Debug assembly and the app, data and UI lint tasks passed. There were 6 remaining lint warnings and zero errors. The UI module reported one `AppBundleLocaleChanges` warning. The app module reported two `MonochromeLauncherIcon`, one `ObsoleteSdkInt` and two `UnusedAttribute` warnings. These concern launcher icon resources, platform-specific attributes and packaging of languages in app bundles. No warnings were suppressed. All three Android test assembly tasks succeeded. APK assembly alone does not execute instrumentation.

The debug APK is `modules/app/build/outputs/apk/debug/app-debug.apk` (20,741,490 bytes). The Android build tools verified its v2 signature and identified only the application-specific non-exported receiver permission. It declares no Internet permission. Both languages have matching resource identifiers and format arguments.

SHA-256 `2d5f5b63b798b63779e28196c89f53b42f73d2c5d3765045c94b5c78ce92f170`

### Development decision

The initial host results supported further Phase 1 validation. Treat release readiness as a separate decision after disposable emulator upgrade and interaction checks. No live data has been upgraded.

The old saturation assertions were replaced with exact values above Long range. The existing USD formatting assertion still expects $1,234.00 with the corresponding input now expressed as 123,400 cents. Existing archive checks now read the per-currency snapshot. No failing tests were removed.

Host runs used SDK 35 Robolectric sandboxes, in-memory Room, temporary on-disk upgrades and deterministic fake clocks where business dates matter. Disposable migrations construct original tables and indexes from the exported v1 JSON. Tests compare ordered projections of all original columns before and after upgrade, check null units and dates, mixed deposits, withdrawals, reversals, archived and completed goals, overdue deadlines, preserved preferences, confirmed cents and unchanged original ledger rows. Reopening, foreign-key checks and SQLite integrity checks are included. Failure injection covers a schema upgrade, cents insertion and a cache update. Separate tests cover a mismatched cache, currency scaling overflow, concurrent mixed writes, competing reversals and cancellation.

The dashboard flow tests count subscriptions and exercise cancellation, resubscription, rapid moves, deposits, withdrawals, reversals and multiple units. Time zone tests vary recording instants for Jakarta, Makassar, Jayapura, UTC, New York and Tokyo across both 2024 US daylight saving transitions. Calendar days are checked independently of the timestamp.

### Test sources

- [Monetary and flow cases](../modules/domain/src/test/kotlin/com/savings/tracker/domain/PhaseOneTest.kt)
- [Room migration and rollback](../modules/data/src/test/kotlin/com/savings/tracker/data/MigrationTest.kt)
- [ViewModel saved state, invalid input and rapid taps](../modules/ui/src/test/kotlin/com/savings/tracker/ui/FormRegressionTest.kt)
- [Compose application journeys](../modules/app/src/test/kotlin/com/savings/tracker/SavingsJourneyTest.kt)

### Reproduce locally

Use JDK 17 and Android SDK 35. First-time host tests need their build dependencies and Robolectric's Android runtime cached. The APK itself needs no network connection.

```powershell
.\gradlew.bat --no-parallel --max-workers=2 :domain:test :data:testDebugUnitTest :ui:testDebugUnitTest :app:testDebugUnitTest
.\gradlew.bat --no-parallel --max-workers=2 :app:assembleDebug :app:lintDebug :data:lintDebug :ui:lintDebug
.\gradlew.bat --no-parallel --max-workers=2 :data:assembleDebugAndroidTest :ui:assembleDebugAndroidTest :app:assembleDebugAndroidTest
```

### Limits and next check

No isolated Android Virtual Device, emulator binary or system image was present. Connected instrumentation was **not run**. This initial host run used no phone. No emulator image was downloaded. Host UI assertions verify semantics and visibility, not pixel-perfect clipping, OS clipboard behavior or TalkBack. Use the [manual checklist](manual-test-checklist.md) before release, on disposable data only. Verify rotation, font scaling, process termination around a commit, real time zone changes, minimum API 26 and upgrades with a matching signing key. Do not install this build over a live database for testing.

Saved state retains ordinary drafts. Very large pastes are kept in memory for editing but excluded from Android saved state to protect the transaction size limit. A killed process cannot promise exactly-once delivery between database commit and UI acknowledgment. Check history before retrying a save interrupted by process death. Old goals that mixed units within one history require independent review. Never confirm a single unit if doing so would misstate their history.
