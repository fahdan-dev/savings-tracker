# Savings Tracker

Offline-only Android savings tracker built from the MVP design in
[`docs/design.md`](docs/design.md). Four Gradle modules: `app`, `data`, `domain`, `ui`.

## What it does

- Multiple savings goals with target amounts and optional deadlines
- Append-only ledger of deposits and withdrawals, with reversals
- Ledger-derived, transactionally cached balances (IDR, whole rupiah)
- Dashboard total, per-goal progress, global and per-goal history
- Archive/unarchive goals; archived goals reject new writes
- Light/dark/system theme, Indonesian (default) and English
- 100% offline, Room/SQLite persistence, no network permission

## Architecture

```
app  ──▶ ui ──▶ domain ◀── data
 └──────────────┘   (Hilt wiring, navigation host, Application class)
```

- `domain` is pure Kotlin/JVM. No Android, no Room, no Compose imports.
  It owns validation, overflow-checked money math, use cases, and repository
  interfaces.
- `data` contains Room entities, DAOs, SQL backstop triggers, mappers, the
  transactional repository implementation, and DataStore theme settings.
- `ui` contains Compose screens, design system, ViewModels, navigation routes,
  and all localized strings (`values/` = Indonesian, `values-en/` = English).
- `app` contains the Hilt graph, application class, locale bootstrap, nav host,
  and platform resources.

## Financial integrity

Every write goes through `SavingsRepositoryImpl`:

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
# Point Gradle at your SDK (or set ANDROID_HOME)
# sdk.dir=C\:\\Users\\you\\AppData\\Local\\Android\\Sdk
#   in local.properties

.\gradlew.bat :domain:test
.\gradlew.bat :ui:testDebugUnitTest
.\gradlew.bat :app:assembleDebug
```

The debug APK is written to `app/build/outputs/apk/debug/app-debug.apk`.

An installable release APK can be produced with `:app:assembleRelease`. If a
`keystore.properties` file exists at the repo root, it is used; otherwise the
release build falls back to debug signing so the APK still installs. Create
`keystore.properties` for a real release:

```properties
storeFile=release.jks
storePassword=...
keyAlias=...
keyPassword=...
```

## Tests

| Layer | Location | Command |
|---|---|---|
| Domain rules, use cases, overflow/reversal math | `domain/src/test` | `:domain:test` |
| Form submit gating | `ui/src/test` | `:ui:testDebugUnitTest` |
| Room FK/CHECK/unique/atomic writes + repository integration | `data/src/androidTest` | connected device |
| Compose component rendering | `ui/src/androidTest` | connected device |

Instrumented tests require a device or emulator:

```powershell
.\gradlew.bat :data:connectedDebugAndroidTest
.\gradlew.bat :ui:connectedDebugAndroidTest
```

Manual end-to-end checklist: [`docs/manual-test-checklist.md`](docs/manual-test-checklist.md).

## Localization and theme

- Default resources are Indonesian; `values-en` is English.
- `locales_config.xml` plus `AppCompatDelegate.setApplicationLocales()` handles
  per-app language. The first launch pins Indonesian, then the user's choice is
  persisted by the platform (auto-store on API < 33).
- Theme mode is stored in DataStore (`SYSTEM`, `LIGHT`, `DARK`) and applied in
  `MainActivity` before the navigation host is composed.
- Dates are stored as UTC millis, deadlines as date-only epoch days, and all
  display formatting is locale-aware.

## Deliberately out of scope

Cloud sync, auth, payments, recurring transactions, notifications, analytics,
multi-currency, transaction editing/deletion, and native/JNI code.
