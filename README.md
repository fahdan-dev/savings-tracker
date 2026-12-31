# Savings Tracker

An offline-only Android app for tracking personal savings goals. No account, no
cloud, no network permission — every balance lives on the device.

[Design doc](docs/design.md) · [Docs index](docs/README.md) · [Manual test checklist](docs/manual-test-checklist.md)

[Phase 1 stabilization](docs/stabilization.md) · [Unreleased changes](CHANGELOG.md)

## Install v1.1

[Download the signed APK and verify its checksum](https://github.com/fahdan-dev/savings-tracker/releases/tag/v1.1). This optimized build uses the existing Android debug certificate for personal sideloading. It is unsuitable for Play Store distribution. Keep a copy of important records before upgrading. Do not uninstall an existing copy to resolve a signing mismatch.

On first opening older goals, check their history and choose the original unit. A balance of 100 becomes Rp 100 when confirmed as IDR or $100.00 when confirmed as whole USD. This choice is permanent. Leave uncertain histories unassigned.

## Screenshots

These images show the original MVP before per-goal currency confirmation.

<p align="center">
  <a href="docs/screenshots/01-dashboard.png"><img src="docs/screenshots/01-dashboard.png" width="32%" alt="Dashboard showing total savings and progress toward two goals"></a>
  <a href="docs/screenshots/02-goals.png"><img src="docs/screenshots/02-goals.png" width="32%" alt="Goals with deadlines, progress bars, and an archived goal"></a>
  <a href="docs/screenshots/05-goal-detail.png"><img src="docs/screenshots/05-goal-detail.png" width="32%" alt="Japan Trip goal with its balance, deadline, and transaction history"></a>
</p>

<p align="center">
  <a href="docs/screenshots/06-cash-in.png"><img src="docs/screenshots/06-cash-in.png" width="32%" alt="Cash in form with an amount, date, and note"></a>
  <a href="docs/screenshots/03-history.png"><img src="docs/screenshots/03-history.png" width="32%" alt="History showing deposits and withdrawals grouped by date"></a>
  <a href="docs/screenshots/04-settings.png"><img src="docs/screenshots/04-settings.png" width="32%" alt="Settings for theme, currency, and language"></a>
</p>

## Where to look

| I want to… | Go to |
|---|---|
| Change a screen or component | [`modules/ui/src/main/kotlin`](modules/ui/src/main/kotlin/com/savings/tracker/ui) |
| Change wording / translations | [`values/`](modules/ui/src/main/res/values) (Indonesian) · [`values-en/`](modules/ui/src/main/res/values-en) (English) |
| Change money math or validation | [`modules/domain/src/main/kotlin`](modules/domain/src/main/kotlin/com/savings/tracker/domain) |
| Change the database or queries | [`modules/data/src/main/kotlin`](modules/data/src/main/kotlin/com/savings/tracker/data) |
| Change app wiring or entry point | [`modules/app/src/main/kotlin`](modules/app/src/main/kotlin/com/savings/tracker) |
| Bump a dependency | [`gradle/libs.versions.toml`](gradle/libs.versions.toml) |
| Understand a design decision | [`docs/design.md`](docs/design.md) |

## What it does

- Multiple savings goals with target amounts and optional deadlines
- Append-only ledger of **cash in** and **cash out** entries, with reversals
- Ledger-derived, transactionally cached balances
- Separate dashboard totals by currency, per-goal progress, global and per-goal history
- Archive and restore goals. Archived goals reject new entries
- Light/dark/system theme, Indonesian (default) and English
- Per-goal IDR or USD with separate totals and [explicit legacy confirmation](docs/phase-1.md)
- 100% offline, Room/SQLite persistence, no network permission
- Android cloud backup and device-to-device transfer are disabled

## Project layout

Gradle project paths stay `:app`, `:data`, `:domain`, `:ui`; the folders live
under `modules/` so the repo root stays easy to scan.

```
modules/
├── app/      Application, Hilt graph, MainActivity, nav host
├── data/     Room entities/DAOs, mappers, repository + DataStore implementations
├── domain/   Pure Kotlin models, validation, use cases, ledger math
└── ui/       Compose screens, ViewModels, theme, strings
docs/         Design, docs index, QA checklist, screenshots
gradle/       Version catalog and wrapper
```

## Architecture

```
app  ──▶ ui ──▶ domain ◀── data
 └──────────────┘   (Hilt wiring, navigation host, Application class)
```

- `domain` is pure Kotlin/JVM. No Android, Room, or Compose imports. It owns
  validation, overflow-checked money math, use cases, and repository interfaces.
- `data` contains Room entities, DAOs, SQL backstop triggers, mappers, the
  transactional repository implementation, and DataStore settings.
- `ui` contains Compose screens, the design system, ViewModels, navigation
  routes, and all localized strings.
- `app` contains the Hilt graph, application class, locale bootstrap, nav host,
  and platform resources.

## Financial integrity

Each ledger append goes through `SavingsRepositoryImpl`.

1. Open one Room transaction.
2. Refetch the goal and re-check archived state, balance, and overflow.
3. Insert the immutable ledger row.
4. Update `current_amount` with `WHERE id = ? AND is_archived = 0`.
5. Assert exactly one row changed, otherwise throw and roll back.

SQL backstops (triggers installed in `SavingsDatabase.CALLBACK`) mirror the
domain rules: positive/capped amounts, valid transaction types, note and name
lengths, non-negative cached balances, and valid archive flags. Foreign keys are
enabled on every connection. `reversal_of_id` has a unique index, so a
transaction can never be reversed twice even under concurrency.

Ledger rows are append-only at the database level: triggers reject any `UPDATE`
or `DELETE` on `transactions`, so history cannot be rewritten even by a future
code path. A single goal snapshot produces exact `BigInteger` active and archived
totals for each confirmed currency. Unconfirmed balances are flagged and excluded.
Verification reads one aggregate snapshot, with an exact fallback on SQLite integer overflow.

A reversal must link to an original entry of the same goal and effective amount in the opposite direction. The verifier rejects inconsistent links even when totals agree. Database open compares stored trigger definitions and transactionally repairs missing or stale guards.

A debug-only startup check recomputes every goal balance from the ledger and
logs `LEDGER DRIFT` if the cache disagrees. The same check is exposed in
Settings on debug builds.

## Toolchain

- Kotlin 2.1.20, AGP 8.9.2, Gradle 8.11.1, JDK 17
- `minSdk 26`, `compileSdk 35`, `targetSdk 35`
- Jetpack Compose (BOM 2025.04.01), Material 3, Navigation Compose (type-safe
  routes), Hilt, Room 2.7.1, DataStore, Coroutines/StateFlow
- Dynamic color is disabled to keep the emerald brand identity

## Build

```powershell
# Set ANDROID_HOME or put the SDK directory in local.properties (sdk.dir).
.\gradlew.bat :domain:test :data:testDebugUnitTest :ui:testDebugUnitTest :app:testDebugUnitTest
.\gradlew.bat :app:assembleDebug :app:lintDebug :data:lintDebug :ui:lintDebug
```

Debug builds use `com.savings.tracker.debug`. The APK is written to
`modules/app/build/outputs/apk/debug/app-debug.apk`. Installing it can update
an existing debug copy. Use disposable data for testing.

`.\gradlew.bat :app:assembleRelease` runs R8 and resource shrinking. With no
private `keystore.properties` file the output is **unsigned**. For distribution,
supply the existing authorized signing material privately via `storeFile`,
`storePassword`, `keyAlias` and `keyPassword` in that file. Never commit
secrets. The personal sideload release uses explicit signing outside the checkout. Check signing continuity and
the upgrade path on a disposable installation before publishing. Do not
uninstall a live copy to work around a signature mismatch.

## Tests

| Layer | Location | Command |
|---|---|---|
| Domain rules, use cases, overflow/reversal math | `modules/domain/src/test` | `:domain:test` |
| Form submit gating, settings, money formatting | `modules/ui/src/test` | `:ui:testDebugUnitTest` |
| Room constraints, migration and query counts | `modules/data/src/test` and shared `androidTest` | `:data:testDebugUnitTest` |
| Compose application journeys with disposable data | `modules/app/src/test` | `:app:testDebugUnitTest` |
| Room repository contract on Android | `modules/data/src/androidTest` | isolated emulator |
| Compose component rendering | `modules/ui/src/androidTest` | isolated emulator |

Use only an isolated emulator with disposable data for connected tests.

```powershell
.\gradlew.bat :data:connectedDebugAndroidTest
.\gradlew.bat :ui:connectedDebugAndroidTest
```

Manual end-to-end checklist: [`docs/manual-test-checklist.md`](docs/manual-test-checklist.md).

## Localization, currency, and theme

- Default resources are Indonesian; `values-en` is English.
- Language is applied through a Compose-provided `Context`/`Configuration`
  ([`AppLocale.kt`](modules/ui/src/main/kotlin/com/savings/tracker/ui/localization/AppLocale.kt)),
  with both languages packaged for offline use.
- Settings chooses the initial currency for new goals. Each goal owns an immutable
  IDR or USD unit. Enter whole rupiah or up to two fractional digits in USD.
  English uses `1,234.56` and Indonesian uses `1.234,56`. Pasted invalid values
  stay editable. No exchange rates are used.
- On upgrade, inspect each older goal, including archived ones. Choose its historical
  unit, check the preview and confirm only if certain. Confirmation is permanent.
- Theme mode is stored in DataStore (`SYSTEM`, `LIGHT`, `DARK`) and applied in
  `MainActivity` before the navigation host is composed.
- Transaction dates and deadlines use calendar days. Older transactions retain
  their original timestamps and display a labeled UTC day. See the
  [migration policy and test results](docs/phase-1.md).

## Deliberately out of scope

Cloud sync, auth, payments, banking integration, recurring transactions,
analytics, notifications, currency conversion/FX rates, transaction
editing/deletion, and native/JNI code.

## MIT License

    Copyright (c) 2026 Fazuki

    Permission is hereby granted, free of charge, to any person obtaining a copy
    of this software and associated documentation files (the "Software"), to deal
    in the Software without restriction, including without limitation the rights
    to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
    copies of the Software, and to permit persons to whom the Software is
    furnished to do so, subject to the following conditions :

    The above copyright notice and this permission notice shall be included in all
    copies or substantial portions of the Software.

    THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
    IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
    FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
    AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
    LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
    OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
    SOFTWARE.
