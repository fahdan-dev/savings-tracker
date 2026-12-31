# Phase 1 stabilization

[Upgrade policy](phase-1.md#storage-and-upgrade-policy) · [Manual verification](manual-test-checklist.md) · [Release notes](../CHANGELOG.md)

Version 1.1 (code 3) targets Android 8.0 and later. The downloadable APK retains the v1.0.1 Android debug certificate for sideload compatibility. Default builds do not silently select that certificate.

## Money and migration

A goal owns one currency. Record whole rupiah or USD cents. Dashboard totals keep units and archived balances separate. Unassigned goals show neutral amounts and remain outside currency totals. Before confirming a legacy goal, check the entire history and preview. If the historical unit is unknown or inconsistent, leave it unassigned. Confirmation is permanent.

Migration from v1 adds nullable currency and calendar-day fields and an empty mapping table. The app preserves the original ledger, including IDs and timestamps. Confirmation scales whole dollars once in a single Room transaction, writes cents keyed by the old transaction IDs and verifies balances. IDR values stay unchanged. A v1 foreign key can point to an existing transaction in another goal. Audit and confirmation now require the same goal, the opposite direction, the same effective amount and an original entry that is not itself a reversal.

The [migration tests](../modules/data/src/test/kotlin/com/savings/tracker/data/MigrationTest.kt) construct the exported v1 schema and cover empty and populated databases, cancellation, simultaneous confirmations, archived goals, ambiguous preferences, retry, overflow and malformed records. Schema version 2 remains unchanged. No destructive migration or automatic financial repair is used.

## Storage and UI

- [Shared Room tests](../modules/data/src/androidTest/kotlin/com/savings/tracker/data/FinancialStabilityTest.kt) exercise rollback at insert and balance boundaries, cancellation, concurrent reversal, archive and edit ordering, history, dashboard observations, foreign keys and reopened state. A separate [host test](../modules/data/src/test/kotlin/com/savings/tracker/data/HeavyLedgerTest.kt) uses seeds 41 and 73 with 10, 100, 500 and 1,000 operations. Ordered execution can vary. The checks derive balances from accepted requests.
- [Database opening](../modules/data/src/test/kotlin/com/savings/tracker/data/DatabaseOpenTest.kt) checks for unchanged schema versions on healthy files and repairs missing, obsolete or modified triggers. SQLite previously performed 16 schema changes per healthy reopen. The corrected path compares complete definitions, issuing no schema writes when they match.
- [Compose journeys](../modules/app/src/test/kotlin/com/savings/tracker/SavingsJourneyTest.kt) cover multiple currencies, an overdue goal, theme and language changes, navigation and unfinished draft recreation. Preference write failures now show the localized storage error. Successful retries clear it.

## Validation

Use JDK 17 and Android SDK 35. Host tests require the project dependencies and Robolectric runtime in the local cache for offline runs.

```powershell
.\gradlew.bat --no-build-cache --no-parallel --max-workers=2 :domain:test --rerun :data:testDebugUnitTest --rerun :ui:testDebugUnitTest --rerun :app:testDebugUnitTest --rerun
.\gradlew.bat :app:lintDebug :ui:lintDebug :data:lintDebug :app:assembleDebug :app:bundleDebug
.\gradlew.bat :app:assembleDebugAndroidTest :ui:assembleDebugAndroidTest :data:assembleDebugAndroidTest
```

The Gradle wrapper pins the [8.11.1 distribution checksum](https://gradle.org/release-checksums/). Release builds apply code and resource shrinking and stay unsigned without explicit signing material.

### Current host results

All 102 existing tests and 11 added tests passed. The 113 unique cases comprise 55 domain, 33 data, 21 UI and 4 application tests. No failures, errors or skips remained. All four host tasks ran with the build cache disabled, followed by a forced rerun of the affected UI and application tasks after adding the settings retry case. Debug lint reported zero errors and zero warnings across app, UI and data.

Eight concurrency scenarios submitted 3,220 operations. Independent totals and committed IDs matched. Separate SQLite child-process interruption checks passed at 34 boundaries covering migration and financial writes. The child-process harness exercises host SQL and is separate from the Room tests. It does not establish Android process-death or power-loss durability.

### Timing and limits

The database test uses one warmup and ten measured opens per size. On the development host, the 1,000-goal median fell from 32.47 to 27.84 ms. The maximum increased from 38.62 to 108.12 ms. Variable system load makes the upper tail inconclusive. A separate query-budget test verified one aggregate read instead of 1,001 reads at this size. Database microbenchmarks do not measure launch latency.

### Physical validation

One Redmi 13 family phone running Android 16 was tested using separate application IDs, temporary signing and synthetic data. The app code was exercised before the final version metadata change. All 15 connected Room cases and one Compose instrumentation case passed. The 15 shared data cases overlap the host set. Two additional fixture tests confirmed multiple currencies and rejected repeated assignment. They are separate from the repository test count.

The real historical application populated a disposable v1 installation. A matching-signer upgrade retained six goals and twelve transactions including a linked reversal. The UI preview converted 1,111 whole USD to $1,111.00 after explicit confirmation. A process stop before commit rolled back both a currency confirmation and, in a separate test, a deposit. A stop after commit retained one extra seven-cent deposit. Reopened balances, dates, IDs, foreign keys and integrity were checked. These tests do not establish power-loss durability.

Median [Android launch timings](https://developer.android.com/topic/performance/vitals/launch-time) in milliseconds from Activity Manager, with three observations per mode except two optimized hot resumes.

| Build | Cold | Warm | Hot |
|---|---:|---:|---:|
| Isolated debug, six goals | 4,201 | 831 | 496 |
| Optimized, empty | 1,640 | 261 | 165.5 |

The earlier 5,241 ms debug launch included migration. The new isolated upgrade took 4,246 ms on its first launch. Separate empty first launch of the optimized build took 1,362 ms. These small samples used different ledgers and build settings. They cannot isolate the cause or measure fully drawn time. No universal speedup is claimed.

The public package was not installed over a live copy. Long-term stability, power loss, physical rotation, TalkBack, minimum API and other devices remain unverified. Inspect history before retrying an interrupted save.

## Lint decisions

Both adaptive icons include a monochrome layer. API 26 is already the minimum. The application documents its two API 33 manifest attributes with `tools:targetApi`. Older devices retain AndroidX back handling and in-app localization. Both languages ship together by disabling [language splitting](https://developer.android.com/guide/app-bundle/configure-base#handling_language_changes). A narrowly scoped library lint annotation on the locale helper accounts for lint being unable to see the consuming app bundle configuration. Keep this assumption under review if another application consumes the UI module.
