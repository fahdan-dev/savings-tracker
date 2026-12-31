# Savings Tracker — Android Design

**Original design** 2026-12-02. [Phase 1 decisions and verification](phase-1.md) supersede earlier assumptions.
**Status:** Original MVP reference. See the [stabilization addendum](stabilization.md) for the current implementation.

The current v2 storage layer keeps immutable ledger rows, maps confirmed legacy whole dollars to cents and checks reversal references even when totals agree. Database open verifies complete trigger definitions, repairing differences in a transaction. The app bundles Indonesian and English resources. Release builds require explicit private signing to produce a signed APK.
**Scope:** MVP, 4 weeks

---

## 1. Intent

A simple, offline-only Android app for manually tracking personal savings across multiple goals. It exists because spreadsheets and notebooks are tedious, and banking apps are built for accounts, not goals. Success is a user trusting the balance shown without an internet connection.

## 2. Users

- Students saving allowance for a specific purchase
- Young adults juggling several goals at once
- Anyone who wants manual cash in/cash out tracking with visible progress

**Success at Week 4:** a stable, installable APK where a user can create goals, record cash in and cash out entries, see accurate balances and progress, review history, survive restarts, and never encounter a corrupt financial state. Primary workflows pass automated and manual testing without critical crashes.

## 3. Goals / Non-goals / Anti-goals

**Goals**
- Multiple savings goals with target amounts and optional deadlines
- Accurate ledger-derived balances, remaining targets, progress
- Append-only transaction history with reversals
- Fully offline, data persists across restarts
- Minimalist, accessible UI with light/dark and ID/EN

**Non-goals (MVP)**
Cloud sync, authentication, payments, banking integration, multi-user, recurring transactions, analytics, notifications/reminders, currency conversion/FX rates, transaction editing or deletion, Rust/JNI.

**Anti-goals (failure even if it runs)**
Any path where displayed balance disagrees with the ledger; silently swallowed write failures; loss of history through edit/delete; blocking the UI on database work.

## 4. Constraints

- Android only, `minSdk 26`, `targetSdk 35`
- Kotlin only; Jetpack Compose + Material 3; Room/SQLite; Hilt; Coroutines/StateFlow; Gradle KTS
- Four Gradle modules: `app`, `data`, `domain`, `ui`
- `domain` is pure Kotlin/JVM — no Android or Room imports
- Integer minor units, one currency per goal, explicit confirmation for older goals.

## 5. Decisions

| Decision | Choice | Why |
|---|---|---|
| Financial integrity | Domain-owned invariants + Room write-through + SQL backstops | Testable without Android; cache drift nearly impossible |
| Language switching | Compose-provided localized `Context`/`Configuration` (no activity recreation) | Avoids the blank/black frame AppCompat locale changes cause |
| Default language | Indonesian resources with English translation | DataStore uses the current app locale until explicitly chosen |
| Navigation | Single Activity + Navigation Compose, type-safe routes | Standard, low overhead |
| Settings storage | DataStore (theme, currency, language) | No Room settings table needed |
| Ledger consistency | Debug-only verification job | Catches drift in development, no release cost |
| Balance storage | Cached `current_amount`, updated in the same Room transaction | Fast dashboard/progress queries with guaranteed consistency |

**Consequence:** the originally proposed `app_settings` table is dropped. Room stores `savings_goals`, `transactions` and the `legacy_usd` mapping.

## 6. Architecture

```
app  ──▶ ui ──▶ domain ◀── data
 └──────────────┘   (Hilt wiring, navigation host, Application class)
```

- `app`: `Application`, Hilt modules wiring `data` implementations to `domain` interfaces, `MainActivity`, nav host, top-level scaffold.
- `ui`: Compose screens, ViewModels (`StateFlow<UiState>`), design system, string resources, navigation destinations.
- `domain`: models, repository interfaces, use cases, validators, `DomainResult`/`DomainError`.
- `data`: Room entities, DAOs, database, mappers, repository implementations, DataStore settings.

MVVM applies per screen: Composable → ViewModel → use case → repository interface. No ViewModel touches a DAO or an entity. `data` and `ui` depend on `domain`; `domain` depends on nothing.

## 7. Data model

### `savings_goals`
| Column | Type | Rules |
|---|---|---|
| `id` | TEXT PK | UUID v4 |
| `name` | TEXT | trimmed, 1–60 chars, not blank |
| `target_amount` | INTEGER | Positive, at most 999,999,999,999 major units |
| `currency` | TEXT NULL | IDR or USD. NULL only for unconfirmed v1 goals |
| `current_amount` | INTEGER | `>= 0`, default 0, ledger-derived cache |
| `deadline_epoch_day` | INTEGER NULL | Calendar day. An existing expired day may be retained |
| `is_archived` | INTEGER | 0/1, default 0 |
| `created_at` / `updated_at` | INTEGER | epoch millis UTC |

### `transactions`
| Column | Type | Rules |
|---|---|---|
| `id` | TEXT PK | UUID v4 |
| `goal_id` | TEXT | FK → `savings_goals(id)`, `ON DELETE RESTRICT`, indexed |
| `type` | TEXT | Trigger restricts values to DEPOSIT or WITHDRAWAL |
| `amount` | INTEGER | Positive minor units. Immutable v1 rows retain whole units |
| `note` | TEXT NULL | trimmed, ≤ 200 chars |
| `occurred_at` | INTEGER | Original epoch millis preserved, new writes default to the recording instant |
| `calendar_day` | INTEGER NULL | Chosen epoch day on new entries. NULL means legacy UTC fallback |
| `created_at` | INTEGER | epoch millis UTC |
| `reversal_of_id` | TEXT NULL | FK → `transactions(id)`, **UNIQUE**, `ON DELETE RESTRICT` |

Indexes on `(goal_id, occurred_at)`, `occurred_at` and unique `reversal_of_id` remain in place. The default order is ascending. Results explicitly sort by effective day, creation time and ID descending. Room exports schemas 1 and 2.

### `legacy_usd`
`id` is a primary key and restricted foreign key to `transactions.id`. One immutable `cents` value per legacy transaction is inserted only after explicit USD confirmation. The goal fixes the unit of all its entries.

`transactions` is append-only at the database level: `BEFORE UPDATE` and `BEFORE DELETE` triggers raise `ABORT`, so even a future DAO cannot rewrite history. Triggers are refreshed on every database open so definition changes reach existing installs without a schema version bump.

## 8. Financial rules

- `Money` carries a checked `Long` and currency. A dollar has 100 minor units and a rupiah has one. Checked overflow returns `DomainError.Overflow`.
- Amounts are strictly positive; direction comes from `type`.
- Balance: `SUM(DEPOSIT) - SUM(WITHDRAWAL)`. `current_amount` is a cache, never an independent truth.
- Each ledger append uses Room `withTransaction`. An insert and exactly one cache update must both succeed.
- Both the domain and database triggers enforce nonnegative balances.
- **Reversals:** reversing a `DEPOSIT` inserts a `WITHDRAWAL` with `reversal_of_id = original.id`, and vice versa. Amount equals the original. Rules:
  - Cannot reverse a transaction that is already reversed (unique constraint + domain check)
  - Cannot reverse a reversal
  - Cannot reverse if it would push the goal below zero (e.g. deposit reversal requires `current_amount >= original.amount`)
  - Reversal and optional corrected replacement are two separate ledger entries; the replacement is a normal transaction
- **Goal lifecycle:** goals with any transactions can only be archived. Archived goals reject new transactions and reversals until unarchived. Deposits past `target_amount` are allowed; progress display clamps at 100%.
- **Totals** use `BigInteger` per currency, split by archive state in a single pass. Unconfirmed goals remain visible but do not contribute.
- Date-only selections survive zone changes. A labeled UTC day preserves deterministic grouping where the original time zone is unknown.

## 9. Validation matrix

| Operation | Rules |
|---|---|
| Create/edit goal | Name 1–60, nonblank. Positive target within cap. New or changed deadlines must be today or later. Unarchive before editing. Confirm currency before editing legacy goals. |
| Cash in | Active goal with matching confirmed currency, positive amount within cap and no overflow |
| Cash out | as above, plus amount ≤ `current_amount` |
| Reverse | original exists; belongs to an active goal; not itself a reversal; not already reversed; resulting balance ≥ 0 |
| Archive | allowed always; blocks future writes |
| Delete | not available |

All failures return typed `DomainError` values; the UI renders localized messages, never raw exceptions.

## 10. UI

**Screens**
- **Dashboard:** total savings, active goal cards (name, balance, remaining, progress bar), archived-funds note, create-goal FAB
- **Goals:** full list with active/archived filter, sorted by `updated_at` desc
- **Goal detail:** balance, target, remaining, progress, deadline, cash in/cash out actions, per-goal history, edit/archive menu
- **Transaction form** preserves raw text and checks locale separators, precision, balance, type, date and note before committing.
- **History:** global list grouped by date, filter by goal/type, reversal badges and links to originals
- **Settings** includes theme, new-goal currency, language, about and the debug ledger check.

**Design system:** emerald primary, neutral surfaces, Material 3 tokens with dynamic color disabled for brand consistency; 4dp spacing grid; restrained type scale; rounded 12–16dp cards; subtle elevation; edge-to-edge; light/dark parity; 48dp touch targets; content descriptions on all icons; `StateFlow`-driven loading/empty/error states on every screen.

**Language:** `res/values/` = Indonesian (default), `res/values-en/` = English. The chosen language is applied by providing a localized `Context`/`Configuration` in Compose, so switching does not recreate the activity. Number/date formatting is locale-aware.

## 11. Testing

- **Domain unit tests:** validation, overflow boundaries, insufficient balance, reversal correctness (including double-reverse and reverse-a-reversal), progress/remaining math, archived rules
- **Room tests** exercise triggers, foreign keys, unique reversals, atomic rollback, exported v1 upgrades and query budgets.
- **Repository integration:** ledger-to-cache consistency after mixed sequences
- **Compose UI tests:** form validation, navigation, state rendering, language/theme switching
- **End-to-end:** create goal → cash in → cash out → reverse → verify balances and history
- **Debug ledger verification:** every goal's `current_amount` recomputed from ledger; mismatch logged loudly

## 12. Four-week roadmap

| Week | Deliverables | Exit criteria |
|---|---|---|
| 1 | Gradle setup, four modules, Hilt, Compose theme + tokens, Room schema v1, domain models, navigation shell | App builds; empty screens navigate; schema exports |
| 2 | DAOs, repositories, use cases, validators, atomic writes, unit + Room tests | Ledger rules proven by tests; no UI required |
| 3 | Dashboard, goals, detail, forms, history, settings, ViewModels, ID/EN resources | Full workflow usable end to end |
| 4 | Integration/E2E tests, ledger verification, reversal UX polish, error handling, performance pass, docs, signed release build | Test suite green; release APK installs and passes manual checklist |

## 13. Risks

| Risk | Mitigation |
|---|---|
| Cache drift | Single transactional write path + debug verifier + integration tests |
| Date/timezone bugs | Epoch days for deadlines and transaction dates, UTC fallback for historical instants |
| Compose test flakiness | Semantic test tags, idling resources, few but meaningful UI tests |
| Locale switch recreation issues | Test theme + language switching explicitly in Week 3 |
| Week 3 scope creep | Screens locked in this doc; anything new waits for post-MVP |

## 14. Calls made (check these)

1. `Money` for parsed and converted values, explicit units on domain models, `Long` columns and exact cross-goal sums.
2. DataStore persists theme, default currency and language independently of the Room database.
3. Reversal and corrected replacement are independent ledger entries (no `replaces_id` column).
4. Goals sorted by `updated_at`; no manual reordering in MVP.
5. Archived goals cannot be edited until unarchived.
6. No notifications or deadline reminders in MVP.

## 15. Excluded by design

Rust, JNI, native builds, cross-ABI toolchains, cloud sync, auth, payments, banking, multi-user, recurring transactions, analytics. The `domain` boundary keeps a future native engine possible without restructuring.
