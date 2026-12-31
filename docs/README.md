# Documentation

Start with the root [README](../README.md) for a quick tour, then use this index
to go deeper.

| Document | What it covers |
|---|---|
| [Stabilization](stabilization.md) | Current checks, upgrade constraints and test scope |
| [Changelog](../CHANGELOG.md) | Release notes and upgrade precautions |
| [Phase 1](phase-1.md) | Monetary input, currency confirmation, migration, verification and test evidence |
| [Design](design.md) | Product intent, users, data model, financial rules, UI, testing, roadmap |
| [Manual test checklist](manual-test-checklist.md) | Step-by-step QA script for a device |
| [Screenshots](screenshots/) | Pre-migration reference screens (dashboard, goals, history, settings) |

## Suggested reading order

1. Root README — what the app does and where the code lives.
2. [Design](design.md) — why the ledger works the way it does.
3. Module `README`-level docs are intentionally omitted; each module is small and
   its package layout mirrors the architecture:
   - `modules/domain` — models, validation, use cases, ledger math
   - `modules/data` — Room, DataStore, repository implementations
   - `modules/ui` — Compose screens, ViewModels, theme, strings
   - `modules/app` — Hilt graph, `MainActivity`, navigation host

## Conventions

- `domain` never imports Android, Room, or Compose.
- Every money write goes through one transactional repository path.
- All user-facing text lives in resource files, never hardcoded in composables.
