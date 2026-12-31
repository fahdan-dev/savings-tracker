# Manual test checklist

Use a disposable emulator and synthetic records only. Keep physical devices disconnected.
Repeat in Indonesian and English, light and dark themes, and with larger text at 320 dp width.

## First launch

- [ ] Check the initial language against the app locale and the initial theme against the system.
- [ ] Bottom navigation shows Beranda, Tujuan, Riwayat, Pengaturan.
- [ ] Dashboard shows Rp 0 and the empty-state create button.
- [ ] Rotate the device; the screen state survives.

## Goals

- [ ] Create a goal with a name and target. It appears on Dashboard and Goals.
- [ ] Blank name, 61-character name, target 0, and target above
      999,999,999,999 are blocked with localized messages.
- [ ] Reject yesterday on creation. Allow today and future days. Leave a new deadline open across midnight and verify Save rechecks it.
- [ ] Rename an overdue goal and change its target. Keep its old date or remove it. Reject another past day, accept a future replacement.
- [ ] Goal detail shows balance 0, target, remaining, 0% progress, deadline.
- [ ] Edit the goal name/target; lists update after returning.
- [ ] Archived goals cannot be edited until unarchived.

## Ledger

- [ ] Cash in 100,000; balance becomes 100,000 and history shows one entry.
- [ ] Cash out 40,000; balance becomes 60,000.
- [ ] A cash out above the balance is blocked and does not create history.
- [ ] Amount 0 and amounts above the cap are blocked.
- [ ] Notes longer than 200 characters are blocked.
- [ ] Confirm balance equals the visible ledger:
      cash in minus cash out.
- [ ] Change the transaction date; history groups it under that date.
- [ ] Kill the app from recents and reopen; balances and history persist.

## Reversals

- [ ] Reverse a cash in; a cash out entry with the same amount appears,
      balance drops accordingly, and the original shows a "Dibalik" badge.
- [ ] The reversal entry shows a "Pembalik" badge.
- [ ] Try to reverse the same transaction again; it is blocked.
- [ ] Try to reverse the reversal; it is blocked.
- [ ] Cash out most of a cash in, then try to reverse that cash in; it is
      blocked because the balance would go negative.
- [ ] Archive a goal, then verify cash in, cash out, edit, and reverse are all
      blocked until unarchived.

## Dashboard and history

- [ ] Total savings excludes archived goals; archived funds are shown as a note.
- [ ] Progress clamps at 100% after overfunding; remaining shows 0.
- [ ] History groups entries by date, newest first.
- [ ] Goal and type filters combine correctly.
- [ ] Tapping a history row opens the correct goal; original links work.

## Settings

- [ ] Switch theme to Light, then Dark, then System; the UI updates immediately
      and the choice survives a restart.
- [ ] Switch language to English; every screen and dialog is English, with no
      black flash during the switch. Switch back to Indonesian; the choice
      survives a restart.
- [ ] Change the default to USD. Existing rupiah goals still show Rp. Start a USD goal, deposit `10.50` in English, switch language and check `$10,50`.
- [ ] Verify separate totals before, during and after archiving a funded goal in each currency. No balance should appear twice.
- [ ] Version is shown.
- [ ] Debug builds show "Periksa buku besar"; it reports all balances match.
- [ ] Release builds do not show the debug tools section at all.
- [ ] Select March 10 and November 3, 2024. Reopen history across Jakarta, Makassar, Jayapura, UTC, New York and Tokyo. Only formatting should change.

## Integrity/edge cases

- [ ] Two goals with many mixed cash in, cash out, and reversals still show
      balances equal to the ledger.
- [ ] Force-stop during a save (or simulate slow storage); no partial write is
      visible after reopening.
- [ ] Recreate the activity with an invalid pasted value. Check ordinary drafts retain the exact text, currency, day and note. Press Save rapidly on a corrected value and verify a single ledger row.
- [ ] Large amounts near 999,999,999,999 do not overflow or wrap.
- [ ] TalkBack: all icon buttons have content descriptions and 48dp targets.


## Pasting, readability and upgrades

- [ ] Paste `-50000`, `100abc500`, `1e10`, `1,00,000`, `12.999` and `1234567890123` into both English forms. Inspect errors, cursor movement and disabled Save. Correct to `0000000000015` and verify 15 major units.
- [ ] In Indonesian, accept `1.000.000` IDR and `12,50` USD. Reject `1.00.000` and fractional rupiah.
- [ ] Check maximum amounts, multi-line errors, both action buttons, keyboard insets, captions, dark mode and large fonts. Verify TalkBack reads amounts and the legacy date label.
- [ ] On a disposable v1 installation, record synthetic IDR and whole-dollar goals, reversal links, archive flags and settings. Take an emulator snapshot before upgrading with the same signing key.
- [ ] After upgrading, verify unconfirmed goals show neutral values even with USD as the default. No edits, deposits or reversals may bypass confirmation. Preview both choices, leave and reopen without confirming.
- [ ] Confirm 100 whole dollars as $100.00 and 100 rupiah as Rp 100 on separate goals. Check history, settings, timestamps, archived balances and the debug ledger check after restart. Restore the emulator snapshot to repeat. Never downgrade a live v2 database.

## Phase 1 release checks on disposable installations

- [ ] Confirm isolated package IDs, certificates and fresh application data before starting. Use only synthetic records. A signing mismatch stops the test.
- [ ] Exercise API 26 and a current API. Verify themed and round icons, back navigation, both languages offline after bundle installation and settings write failure followed by retry.
- [ ] Upgrade a v1 fixture with 1, 10, 100, 150 and 1,000 whole USD. Expect 100, 1,000, 10,000, 15,000 and 100,000 cents after explicit confirmation. Confirm IDR separately. Verify empty, archived, overdue, completed and very large balances.
- [ ] Cancel and retry. Reopen twice. Verify no rescaling, intact dates, IDs, links, original amounts, separate totals, SQLite integrity and foreign keys. Do not confirm an ambiguous mixed-unit history.
- [ ] Switch tabs repeatedly with rapid saves and reversals. Background, recreate and rotate with an unfinished decimal draft. Verify single delivery and correct details after return.
- [ ] In an isolated fixture interrupt before and just after commit. Reopen and inspect history before any retry. Check pre-commit rollback and durable committed amounts.
- [ ] Compare cold, warm and hot launches under the same conditions. Separate first install and migration. Record initial and usable display separately. Watch memory, temperature, jank and responsiveness during a bounded session.
- [ ] Validate signing continuity and an upgrade on a disposable installation before any distribution. Never clear a live database or reinstall over it for testing.
