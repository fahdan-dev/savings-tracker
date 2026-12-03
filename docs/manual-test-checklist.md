# Manual test checklist

Run on a fresh install (or clear app data) first. Repeat the core flow in both
Indonesian and English, and in light and dark theme.

## First launch

- [ ] App opens in Indonesian, light or dark following the system.
- [ ] Bottom navigation shows Beranda, Tujuan, Riwayat, Pengaturan.
- [ ] Dashboard shows Rp 0 and the empty-state create button.
- [ ] Rotate the device; the screen state survives.

## Goals

- [ ] Create a goal with a name and target. It appears on Dashboard and Goals.
- [ ] Blank name, 61-character name, target 0, and target above
      999,999,999,999 are blocked with localized messages.
- [ ] A deadline before today is blocked; today and future dates are accepted.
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
- [ ] Switch currency to USD; amounts render as `$1,234.00` and the stored
      numbers do not change. Switch back to IDR; amounts render as `Rp 1,234`.
- [ ] Version is shown.
- [ ] Debug builds show "Periksa buku besar"; it reports all balances match.
- [ ] Release builds do not show the debug tools section at all.
- [ ] Add a transaction after changing device timezone; dates render in local
      time without changing ledger balances.

## Integrity/edge cases

- [ ] Two goals with many mixed cash in, cash out, and reversals still show
      balances equal to the ledger.
- [ ] Force-stop during a save (or simulate slow storage); no partial write is
      visible after reopening.
- [ ] Recreate the activity while a form is open; unsaved input may reset, but
      no partial ledger state exists.
- [ ] Large amounts near 999,999,999,999 do not overflow or wrap.
- [ ] TalkBack: all icon buttons have content descriptions and 48dp targets.
