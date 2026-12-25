# Open Issues / Room for Future Work

- ISSUE-001 — Mixed double class (present for one, absent for the other); today a ×2 mark is all present or all absent.
- ~~ISSUE-002 — Weekly timetable.~~ Done in v0.29.0.
- ISSUE-003 — Daily "mark today's attendance" reminder (to-do reminders exist since v0.18).
- ISSUE-006 — ~~Release signing keystore~~ (done in v0.33.0, docs/RELEASE_SIGNING.md) + CI build (GitHub Actions). Also gives Google sign-in a
  stable SHA-1 (today it's the debug key of the build PC, DEC-012).
- ISSUE-007 — Home-screen widget.
- ISSUE-009 — Pomodoro: notification/alarm when a run ends while the app is in the background, and
  restoring a running timer after the system kills the app (needs a foreground service or AlarmManager).
- ISSUE-010 — Pomodoro: remember the chosen focus length and allow custom break lengths.
- ~~ISSUE-008 — Bundle a grotesk + handwritten font.~~ Plus Jakarta Sans bundled in v0.35.0 (speech bubbles keep the system cursive).
- ISSUE-011 — Lab hours and syllabus (CA701, CA703) aren't in the curriculum PDF; add them when available.
- ISSUE-012 — Reminders: snooze, repeating reminders, and editing a to-do (today: add / tick / delete).
- ISSUE-013 — Reminders on Google Play would need SCHEDULE_EXACT_ALARM + a permission prompt (DEC-009).
- ISSUE-014 — Google backup: merge instead of replace when both phone and account have data;
  backup history (keep a few versions); a periodic backup with WorkManager when the app is closed.
- ISSUE-019 — Lint `ObsoleteSdkInt`: `mipmap-anydpi-v26` can't be merged into `mipmap-anydpi` on
  AGP 8.5 (the launcher icon isn't found at link time). Retry after an AGP update.
- ~~ISSUE-020 — Before targeting Android 16 (SDK 36): check its stricter intent matching against
  `ReminderReceiver`, whose alarm actions aren't listed in its intent filter.~~ (v0.38.0: the
  matching is opt-in through `android:intentMatchingFlags`, which the app doesn't set. Google plans
  to make it the default later; list the actions and their data schemes before then.)
- ISSUE-021 — Forgiveness: undo (a snackbar) after deleting a reminder, board card, checklist task or
  grade, instead of relying on confirmations. Only attendance swipes have undo today.
- ISSUE-022 — Check the v0.33 motion on a phone: glass blur cost on low-end devices, flick
  sensitivity (`Physics.FAST_DECELERATION`), haptic strength; record frame times with
  `adb shell dumpsys gfxinfo com.attendo.app framestats` (animation-performance skill, §10).
- ISSUE-023 — (SDK 36 and AGP 8.13.2 done in v0.38.0.) Upgrade AGP → 9.x and Kotlin 2.0.20 → 2.4 to
  reach the newest Firebase BoM (35.x), Credential Manager 1.6, Google ID 1.2, AndroidX and
  Compose. Needs a phone to check nothing changed at runtime.
- ISSUE-027 — Landscape and tablet layouts, needed before targeting Android 17 (SDK 37), where the
  portrait lock no longer holds on large screens (DEC-028).
- ISSUE-028 — Publish the web page for deleting an account, give its address in Play Console, and try both
  ways of deleting with a spare Google account (`docs/ACCOUNT_DELETION.md`). Only the account owner can.
- ISSUE-029 — Opened without a connection, Friends shows only a spinner until there is one: it waits for
  the profile to refresh before it counts as loaded (`SocialService.init`).
- ISSUE-030 — Publish the v0.40.0 Firestore rules, then the account deletion page again, before installing
  v0.40.0 (`docs/REPORTS.md`, last section). In another order Friends shows FR-405 and deleting an account
  fails, in the app and on the page. These rules also cover ISSUE-025 and the rules part of ISSUE-024.
- ISSUE-031 — Signing out of Friends while something is still being shared (for example without a
  connection) holds up the next sign-in: nothing is shared and Delete account keeps saying "Deleting your
  account…" until the app restarts. `publishLocked` in `SocialService` waits for a write that never
  finishes, and keeps `publishLock`. Older than v0.40.0; seen against the local Firebase.
- ISSUE-032 — Alert the developer when a report arrives. Today someone has to look in the console. Needs
  Firebase's paid plan (Cloud Functions) or a scheduled script.
- ISSUE-025 — Publish the v0.35.0 Firestore rules (adds `feedback`); until then feedback fails with FB-505.
- ISSUE-026 — "Fewer cards, more room" beyond Settings: Home, Classes and the subject page still
  stack many cards. Needs screenshots to judge; do it with the next visual pass (DEC-024).
- ISSUE-024 — Console steps for v0.34.0 (only the account owner can do them): publish the new
  Firestore rules, add the release SHA-1, check the API key's limits (`docs/FRIENDS_SETUP.md` step 7), and
  ~~decide whether the GitHub repo should be private~~ (made private 2026-11-15; APK links now
  need a GitHub login, so friends get the APK file directly or as collaborators).

## Needs to be done (requested, deferred on purpose — 2026-11-11)
- ISSUE-015 — Google account backup: built in v0.21; needs the shared Firebase/Google Cloud project
  (docs/FRIENDS_SETUP.md, step 5) and verification on a phone.
- ~~ISSUE-016 — Friends, LeetCode-style.~~ Built in v0.30.0 on Firebase; needs the Firebase project
  (docs/FRIENDS_SETUP.md) and a test with two accounts.
- ~~ISSUE-017 — Grades in previous assessments, private by default.~~ Done in v0.28.0.
- ~~ISSUE-018 — Personalised MCA calendar.~~ Done in v0.29.0 (timetable, own events, day agenda).
