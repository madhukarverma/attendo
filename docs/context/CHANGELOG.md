# Changelog

## 2026-12-25 — v0.40.0 Block and report in Friends
- **Block** at the end of a student's page ends the friendship, removes requests both ways, and stops them
  from opening your page or sending requests. Neither finds the other in search, and they aren't told.
  Unblock on their page or in the Blocked list at the bottom of Friends.
- **Report** sends a reason and optional details to the `reports` collection in Firestore, and blocks too
  unless you untick it. The developer reviews reports in the Firebase console: `docs/REPORTS.md`. DEC-030.
- **Friends rules** to agree to before signing in. Students who are already signed in are asked once;
  until they agree, nothing new is shared.
- Friend requests, received and sent, open the student's page.
- Delete account, in the app and on the web page, also deletes the blocked list. Reports stay until reviewed.
- New messages: FR-411 (student not available), FR-412 (account suspended), FR-413 (already reported).
  A student's page that can't load now shows a coded message instead of Firebase's own text.
- **Publish the updated Firestore rules before installing this version.**
- Tests: 78 unit tests (2 new) and 62 Firestore tests (20 new).

## 2026-12-25 — v0.39.0 Delete account
- Friends › **Delete account** (was "Delete profile") also removes the sign-in account, which used to
  stay behind. Google asks you to confirm first. Picking another Google account deletes nothing
  (FR-409), and if the very last step fails you're signed out and told how to finish (FR-410).
- A web page does the same for someone who no longer has the app (`firebase/hosting/`). It still has to
  be published: `docs/ACCOUNT_DELETION.md`. DEC-029.
- A phone that is still signed in to an account deleted on the web page or on another phone now signs
  out of Friends. Before, it wrote the profile again.
- Messages in Friends show under the profile card instead of below the friend list.
- `docs/PUBLISHING_PLAN.md`: what Google Play still needs and what to build next, in order.

## 2026-12-24 — v0.38.0 Targets Android 16
- Compiles against and targets Android 16 (SDK 36), which Google Play requires for new apps.
- Build tools: Android Gradle plugin 8.5.2 → 8.13.2, Gradle 8.9 → 8.13. Kotlin, Compose and the
  other libraries are unchanged, so nothing else about the app should differ.
- Tablets and foldables keep the portrait lock, which Android 16 would otherwise ignore. DEC-028.

## 2026-11-15 — v0.37.0 Original corners back, with Apple's continuous curve
- The single app-wide corner radius from v0.35.0 is gone. Every box has its original radius again,
  restored line by line from v0.34.0, and v0.36.0's mix-ups are fixed too (some cards had turned
  into capsules and some chips had square-ish corners, because identical lines were swapped).
- Rounded boxes now use Apple's continuous corners (`ContinuousShape`): the curve eases into the
  edge like on iOS. Capsules and circles are unchanged.
- The newer pieces (Feedback, Settings › Font, settings rows, error notes) use radii that match
  their neighbours. DEC-027.

## 2026-11-15 — v0.36.0 Apple look back, aligned titles, font picker, DNA mascots
- Back to the Apple design: the phone's own font by default, and capsule buttons, chips, tab bar
  and day strip again (cards keep their 16 dp corners). DEC-026.
- **Settings › Font** (new, above Theme): Theme font, System, Roboto, Open Sans, Montserrat, Lato,
  Poppins, Plus Jakarta Sans, Monospace, Typewriter, Handwritten; each shown in its own font.
  Fonts ship as one file per weight, so bold really is bold.
- All five tab titles start at the same height (shared `PageHeader`); Focus and Statistics no
  longer reserve an empty bar above their title.
- Classes: undo remembers every mark made on the screen, from the list or from Tinder mode, and puts
  back the previous mark (not just "unmarked"); switching modes keeps it.
- Tinder mode: the card stack sizes itself to the space left, so the five buttons are never under
  the tab bar; on short screens the card text shrinks. The hint line is shorter.
- Mascots follow a DNA nucleotide: pentagon (pentose sugar) on Home, circle (phosphate) on Classes
  and the subject pages, rectangle (nitrogenous base) on Tasks. Every mascot idles (hop when happy,
  sway when sad, breathe when neutral), and the onboarding blob breathes and rocks. Still when
  Animations is None.

## 2026-11-15 — v0.35.0 Feedback, design system, error codes
- **Settings › Support › Send feedback** (new `:feature:feedback`): 1–5 star rating, category
  (Problem / Idea / Praise / Other), message (2,000 characters), optional reply email, optional phone
  details, a designed thank-you state with a reference code, and a "saved, sends when online" state.
  Feedback goes to the `feedback` collection in Firestore, readable only in the Firebase console
  (docs/FEEDBACK.md). Rules: anyone can create, nobody can read, change or delete; known fields
  and limits only. One send a minute per phone. **Publish the updated rules.**
- Design rules applied everywhere (DEC-024): one spacing scale (`Space`, 493 values moved onto it),
  one 16 dp corner radius (`Corner`, 74 radii and 26 pill shapes), bundled Plus Jakarta Sans font,
  real icons instead of text symbols (✓ ✕ ↺ ↓ ↷ ✱), designed empty states (Stats, focus stats,
  Friends search and list), no purple (one swipe-card colour replaced; there were no gradients),
  and Settings rows without cards.
- Every error message ends with a stable code (`ST-`, `IM-`, `BK-`, `FR-`, `FB-`), listed in
  docs/ERROR_CODES.md; errors in forms show in place with an icon.
- Firebase setup shared by Friends and feedback (`FirebaseProject`).
- Tests: 76 unit tests (6 new) and 39 Firestore rules tests (7 new), all passing.

## 2026-11-15 — v0.34.0 Security audit
- Firestore rules: only Google accounts count as signed in, and every timestamp must be the
  server's time (no junk-stuffed fields). New test suite `firebase/test/` (32 checks on the local
  emulator; the old rules failed 5, the new ones pass all). **Publish the new rules** in the
  Firebase console.
- Android backup: the system cloud backup and phone transfer leave out sign-in tokens and
  Firestore's cache of friends' data.
- Libraries: Firebase BoM 33.7.0 → 34.12.0, Play services auth 21.4.0 → 22.0.0, Credential
  Manager 1.3.0 → 1.5.0, coroutines 1.8.1 → 1.10.2 (the newest the current build tools can
  compile); Guava pinned to 33.8.0 (CVE-2026-102554). OSV check of all 168 release libraries.
- Build: the Gradle download is verified by SHA-256.
- Privacy: a real name used as a code example is replaced with a made-up one.
- Audit results and what doesn't apply to the app are in `docs/SECURITY.md`; no secrets found in
  any commit, the APK or the code. The GitHub repository was found to be public and was made
  private the same day (release links now need a GitHub login).

## 2026-11-15 — v0.33.1 Animation performance
- New project skill `.claude/skills/animation-performance/SKILL.md` (the one the apple-design
  skill refers to), written for Compose with web equivalents: draw-phase reads, transforms over
  layout, idle loops, blur cost, gestures, lists, stability, start-up, and how to measure.
- Applied to the app: progress bars on Stats, Focus stats (7-day chart and per-subject bars) and
  the Syllabus hero no longer re-measure every frame; they share one `ProgressBar` that animates
  in the draw phase. The attendance card deck reads its drag offsets only inside layer lambdas,
  so dragging redraws the card without recomposing the deck.
- Audit: every other animation (press effects, rubber band, top-bar fade, focus dial, mascots,
  glass) already reads its values in the draw phase.

## 2026-11-15 — v0.33.0 Release key, cleanup, Apple-style motion
- **Release signing (fix 8):** releases are signed with Attendo's own key, kept outside the
  repository and read through a git-ignored `keystore.properties` (docs/RELEASE_SIGNING.md).
  Phones on v0.32.0 or older must uninstall once, after a backup. The key's SHA-1 must be added
  in Firebase for Google sign-in.
- **Cleanup:** removed dead code (`openCount`, `classesToday`, `accentDark`), 66 unused imports and
  three unused module dependencies. Shared controls moved to `component/Controls.kt` (pill
  button, hero stat, text-field colours, date and time pickers: 20 copies before). Home and the
  Focus dial now show the same countdown (`formatClock` in core:model).
- **Apple-style motion and materials** (WWDC "Designing Fluid Interfaces" and related talks):
  - Attendance cards follow the finger 1:1 from wherever they are, count a flick by where it is
    heading (momentum projection), fly out or spring back at the finger's speed, and can be
    caught mid-spring. A light tick marks the "let go to record" point; recording confirms.
  - Springs are critically damped by default; the small bounce (`Motion.release`) is kept for
    things the finger threw. Repositioning springs use Apple's 0.4 s response.
  - Overscroll uses Apple's rubber-band formula, sized to the screen.
  - The tab bar is frosted glass: screens scroll underneath and show through, blurred (Android
    12+), with a bright hairline where light catches the edge.
  - Top bars fade content out as it scrolls under them instead of drawing a hard divider.
  - Type scale with size-specific tracking (tighter large text, slightly open small text) and
    matching leading.
  - Haptics through one helper (tick, confirm, grab): board drag ticks as the drop slot changes
    and confirms the drop; the focus timer confirms when a session ends.
- Tests: 70 (new: flick projection, rubber band and its inverse, countdown format).

## 2026-11-15 — v0.32.0 Fixes from the code scan
- Google backup: the automatic backup now reacts to every data file (grades, timetable, events,
  syllabus, checklist and board changes were missed). It watches `AttendoData.changes`, built from
  the list of tables, so a new data file is covered without extra wiring.
- Signing in to Google no longer restores a backup over a phone that only has a timetable,
  personal events or syllabus ticks (`hasNoUserData` counts them now).
- Storage safety: a data file that can't be read is copied to `<name>.unreadable-<time>` before
  anything is saved over it; a failed save keeps the previous data and shows a message instead
  of crashing (`StorageProblems`, shown as a toast).
- Friends: search returns at most 20 students per query and the full list can't be downloaded;
  friend codes always come from the account id, and the rules reject profiles or requests that
  claim someone else's code. New **Delete profile** (with a confirmation) removes your profile,
  friendships, requests and shared data, then signs out. Re-publish `firebase/firestore.rules`.
- Targets Android 15 (compileSdk/targetSdk 35); `DebugProbesKt.bin` no longer ships in the APK.
- Cleanup: removed unused `AttendoLogo.kt`, `GreenDark`, `HandFont`, `Timetable.sorted`,
  `selectedDayEvents` and `R.color.green`; lint tidy-ups in `LargeTitle` and the reminders page.
  Merging `mipmap-anydpi-v26` into `mipmap-anydpi` broke resource linking on AGP 8.5, so it stays
  (ISSUE-019).
- Docs: README (all 13 data files, modules), flowchart, master context, current state, test
  report, security notes; `CLAUDE.md` maps updated.
- Tests: 66 (new: backup watcher sees every table, empty-phone check, unreadable and unsaveable
  files, unreadable-file copy).

## 2026-11-12 — v0.31.0 Focus tab: animated dial timer and the syllabus
- Timer redesigned after the user's references: a dial of 60 ticks that fade as time passes with a
  glowing marker gliding between seconds, and a soft disc that slowly fills with a two-layer wave
  and rising bubbles while a session runs (frozen when paused; nothing moves in "None" mode). Big
  play/pause button with reset and skip, "Up next" and "Today" cards, session dots.
- The curriculum moved into the Focus tab as **Syllabus** (Timer · Syllabus · Stats) and was
  redesigned: overall "units covered" card, one card per course with a progress ring, units as a
  timeline you tick off (stored in `syllabus.csv`), topics as text, course outcomes, and "Focus on
  DSA" which picks that subject on the timer. Home's curriculum card and the old screen are gone;
  a subject page shows its own timeline with "All courses".
- Feature modules no longer depend on each other: the app passes the syllabus into Focus and the
  subject page as composable slots.

## 2026-11-12 — v0.30.1 Firebase project connected
- Built with the Firebase project `attendo-65239` (app/google-services.json from the console, not
  committed): Friends sign-in and the Google backup authorise against it. The project's Android
  OAuth client matches the build PC's debug SHA-1. Firestore rules and the Drive API / consent
  screen steps (docs/FRIENDS_SETUP.md parts 4–5) must also be done in the console.

## 2026-11-12 — v0.30.0 friends
- New `:core:social` (Firebase Auth + Cloud Firestore, Credential Manager "Sign in with Google")
  and `:feature:friends` (Friends screen from the person icon on Home and Settings › Friends; a
  student page per classmate).
- LeetCode-style friends: search classmates by name prefix or 6-character friend code, send a
  request, the other student accepts or declines; friends see each other's friend lists and, while
  sharing is on, each other's attendance (overall + per subject). Attendance sharing is a toggle
  (on at first sign-in); grades are shared only if that toggle is turned on (off by default).
  Shared copies are refreshed 3 s after changes and deleted when a toggle is turned off.
- `firebase/firestore.rules` enforces it server-side: profiles readable by signed-in users; friend
  lists and shared data readable only by the owner and the owner's friends; friendships created
  only by accepting a pending request; field and size validation.
- Config: `app/google-services.json` (as downloaded from Firebase) or `firebase.properties` is read
  at build time into BuildConfig; both git-ignored. Without them Friends shows "Not set up yet".
- docs/FRIENDS_SETUP.md: one Firebase project for friends and the Drive backup (one Android OAuth
  client per package + SHA-1 can exist only once). APK grows from ~2 MB to ~3.3 MB.

## 2026-11-12 — v0.29.0 personalised MCA calendar
- Weekly timetable (new Timetable screen from the calendar): subject, weekday, start/end time,
  room; overlap warning; weekend days appear when used. Stored in `timetable.csv`.
- Your own calendar events (exam/test, deadline, event, holiday; one or more days, note), stored in
  `events.csv` and merged into the academic calendar everywhere it's used: calendar grid and lists
  (marked "Yours", tap to edit), the Classes day strip and Penta's lines, Home's upcoming exams.
- Calendar: tapping a day opens its agenda (timetable classes, calendar entries, reminders) with
  "Add event" and "Mark attendance"; "Set timetable" / "Add event" buttons at the top.
- Classes tab: with a timetable, the selected day's scheduled subjects come first in class order
  with their times and rooms; other subjects fold under "Not on this day's timetable"; Tinder mode
  swipes through the scheduled ones. Home shows "Now: …" / "Next: …" from the timetable.
- Deleting a subject removes its timetable slots. Planner maths in `Timetable` (core:model).

## 2026-11-12 — v0.28.0 grades (private)
- Each subject page has a Grades section: add marks per assessment (title with one-tap
  suggestions, scored / out of, date), edit or delete, and see the subject's total, percentage and
  a guide letter grade on the 10-point S–F scale. Marked "Private": grades stay on the phone and in
  the user's own backups; nothing shares them.
- Stats tab: a "Grades · Only you" card with the overall percentage and each subject's.
- Stored in `grades.csv` (id,subject_id,title,scored,max_marks,date,created_at); included in export,
  CSV restore (matched by its columns) and the Google backup. Deleting a subject deletes its marks.

## 2026-11-11 — v0.27.0 security hardening and bug sweep
- Android Lint run across every module: no security or correctness errors (remaining warnings are
  the intentional portrait lock and style notes).
- CSV injection: exported cells starting with = + - @ are neutralised with a leading apostrophe;
  CSV restore strips it again (`Csv.neutralizeFormula` / `restoreFormula`).
- Backup zip limits (64 entries, 60 MB total) and a 64 MB cap on Drive responses; the Drive query
  escapes the file name.
- HTTPS only: `usesCleartextTraffic="false"` and a network security config trusting system CAs.
- Reminder notifications hide their title on the lock screen.
- Bug: an interrupted CSV write (old file removed, temp file not yet renamed) now recovers from the
  temp file instead of looking like lost data.
- Bug: the official lecture hours were refilled on every start, undoing a manual "Clear"; the fill
  now runs once (`migration.catalog_lecture_hours` in settings.csv).
- Segmented control thumb uses the lambda offset (no recomposition per animation frame).
- `docs/SECURITY.md` lists every measure and the known limitations.

## 2026-11-11 — v0.26.0 MCA curriculum
- New `:feature:curriculum`: the Semester I curriculum from "MCA Detailed Curriculum" (NIT
  Tiruchirappalli) bundled as `curriculum/mca_semester1.csv` (one row per unit). Screen with an
  overview (5 courses, 200 contact hours, 25 units) and expandable course cards: hours, type,
  assessment, units with topic chips, course outcomes. Opened from a Home card.
- Subject page: "Syllabus" section for catalog courses, with a link to the full curriculum.
- Catalog subjects CA711–CA719 carry 40 lecture hours (the curriculum's contact hours); existing
  subjects with empty hours are filled once at start-up (user-entered hours are never changed).
  Labs (CA701, CA703) aren't in the PDF, so they have no syllabus or hours.

## 2026-11-11 — v0.25.0 weekday checklist replaces the to-do list
- Tasks tab: Checklist · Board · Reminders. The checklist is a habit tracker: each task repeats
  on chosen weekdays; a week strip (with per-day progress and previous/next week) picks the day,
  rows show that week's marks (done / planned / missed) and the streak. Future days can be
  planned but not ticked. Stored in `habits.csv` (days as `MON|WED|FRI`) and `habit_log.csv`.
- The plain to-do list is gone. Reminders (a time is now required) stay, with notifications.
  Existing to-dos without a time are moved onto the board once at start-up and after a restore
  (`AttendoData.migratePlainTodosToBoard`): open ones to the first column, done ones to "Done".
- Home: "Today's checklist" (tick in place) and a board summary replace "Today's to-dos".
- Streak and week maths in `HabitWeek` (core:model) with unit tests.

## 2026-11-11 — v0.24.0 Kanban board
- The To-do tab is now **Tasks** (`:feature:todo` renamed `:feature:tasks`) with a segmented
  control: Board · To-do.
- Board: columns side by side (starts with To do / Doing / Done; add, rename, reorder, delete,
  mark a column as "done"). Cards have a title, notes, due date and priority; tap to edit or
  delete, long-press and drag to move within or between columns (the board scrolls near the
  edges), or tap the arrow to send a card to the next column. Overdue cards are flagged unless
  they sit in a done column.
- Storage: `kanban_columns.csv` and `kanban_cards.csv`, included in export, CSV restore and the
  Google backup. Ordering rules live in `KanbanOps` (core:model) with unit tests.
- `SegmentedControl` moved to the design system (shared with the Pomodoro screen).

## 2026-11-11 — v0.23.0 double class
- A mark can stand for two classes: `count` column in attendance.csv (missing = 1), summed by
  `AttendanceSummary.from`, so percentages and lectures left count a double class twice.
- Tinder mode: swipe up (or the ×2 button) = present for a double class, with a "PRESENT ×2" stamp.
- List mode: an "×2" chip on each row doubles the day's present/absent mark. Status and history
  show "Present ×2". Closes ISSUE-001 for the two-classes case.

## 2026-11-11 — v0.22.0 theme dropdown and four new themes
- Settings › Theme is one dropdown of every theme (with colour swatches) plus Custom.
- New themes: Ledger (paper, black ink, magenta; Android's typewriter face "serif-monospace"),
  Neon (near-black, lime, orange), Pastel (white, sky blue, mint, butter yellow) and VS Code
  (colours read from VS Code 1.145's "Dark 2026" theme; system monospace font).
- Themes now carry fonts (`AttendoFonts`: body, bubble font, size scale) as well as colours; only
  fonts that ship with Android are used, nothing is bundled.
- Palette gets optional fill colours (`accentFill`, `pinkFill`, `blueFill`) for themes whose
  accents are too pale to read as text; `AttendoColors.on(fill)` picks the text colour on a fill.
  Primary buttons, the selected tab, mark chips and the mascot use the fills.

## 2026-11-09 — v0.21.0 Google account backup
- New `:core:backup` module (`GoogleDriveBackup`): Google sign-in via Play services
  `AuthorizationClient` for the `drive.appdata` scope, and a small Drive v3 REST client. All CSV
  files plus the launch image are stored as one `attendo-backup.zip` (with `manifest.csv`) in the
  account's hidden app-data folder; only the newest copy is kept.
- Settings › Backup › Google account: sign in, last backup time, automatic backup a few seconds
  after every change (switch), Back up now, Restore (confirm), Sign out (revokes access, the backup
  stays). At sign-in: no backup → upload; empty phone → restore; both → the user chooses.
- Welcome screen: "Used Attendo before? Restore from Google" restores and skips set-up.
- Needs a one-time Google Cloud OAuth client for `com.attendo.app` + the signing SHA-1:
  `docs/GOOGLE_BACKUP_SETUP.md`. Adds the INTERNET permission.

## 2026-11-09 — v0.20.0 restore from CSV
- Settings › Backup › CSV files: Export (as before) and Restore. Restore opens the system file
  picker (several files at once), matches each file to a table by its header row (renamed files,
  Excel's BOM/CRLF and reordered columns are fine), shows what will be replaced and how many rows,
  then replaces only those tables. Rows that don't decode are skipped.
- Data layer: `AttendoData.planCsvImport` / `applyCsvImport`, plus `snapshot` / `restoreSnapshot`
  (full replace) for the coming account backup; `CsvStore.replaceRows`.
- Launch screen no longer waits forever if settings say there's a launch image but the file is gone.

## 2026-11-09 — v0.19.0 Home summary + tab bar
- New `:feature:dashboard` = Home tab and start screen: greeting with the nickname, attendance card
  (overall %, subjects below target, today's marking, lectures left, Penta's mood), Pomodoro card
  (live countdown with start/pause, or today's focus and streak), today's to-dos (tick off in
  place, overdue count), upcoming reminders, upcoming exams from the academic calendar. Settings
  moved to the gear on Home.
- One app-wide tab bar (`AttendoTabBar`): Home · Classes · To-do · Timer · Stats. The selected tab
  is the green pill with its label; the bar hides on pushed screens. Standard bottom-nav back stack
  (one copy of each tab, state saved, Back returns to Home). Tab switches: instant in iOS mode,
  cross-fade in Smooth, fade-through in Android, none in None.
- `:feature:home` renamed to `:feature:attendance` (AttendanceRoute/Screen/ViewModel); its header
  reads "Classes" and the old pill bar component was removed. Pomodoro, Stats and To-do no longer
  show a back button (they are tabs). Picking a day on the calendar from Home opens Classes on it.

## 2026-11-09 — v0.18.0 to-do list and reminders
- New `:feature:todo` module: to-dos belong to a day; adding a time makes it a reminder. Sections
  Overdue / Today / Upcoming / Done (clearable). Stored in `todos.csv`
  (id,title,date,remind_at,done,created_at) and included in CSV export.
- Reminders: `ReminderScheduler` (app module) keeps one AlarmManager alarm per pending reminder,
  re-synced whenever todos.csv changes and after boot / app update / clock or time-zone changes.
  `ReminderReceiver` re-checks the file before notifying; the notification has "Mark done" and
  opens the To-do screen. Android 13+ notification permission is asked when the first reminder
  is set. Exact alarms via USE_EXACT_ALARM (SCHEDULE_EXACT_ALARM on 12/12L), inexact fallback.
- Academic calendar shows to-dos: ring marker on the day, "Your to-dos" card, and per-month rows.
- Bottom bar: the green button is now "To-do"; "Add a subject" moved under the subject list.

## 2026-11-09 — v0.17.0 lecture hours
- Subjects have optional total lecture hours (`lecture_hours` column in subjects.csv; 1 lecture =
  1 hour). Lectures left = hours - classes held (cancelled classes don't count).
- Subject detail: "Course hours" card (lectures left, progress, edit dialog) and an outlook line
  (how many of the remaining lectures can be missed and still finish at the target, or the best
  final percentage when the target is out of reach). Add-subject form takes the hours too; Home
  rows show "N left".

## 2026-11-09 — v0.16.0 nickname
- Names longer than 10 characters are shown as their first 4 letters ("Alexandra Fernandes" ->
  "Alex") via `Nickname.of` / `AppSettings.nickname`. The full name stays in settings.csv;
  onboarding and Settings show the nickname that will be used.

## 2026-11-09 — v0.15.0 dark theme legibility
- Text and icons that didn't pass a colour fell back to black (Material 3 only sets
  `LocalContentColor` inside a Surface), so they vanished on the dark theme. `AttendoTheme` now
  provides the palette's text colour, and every Material colour slot (dialogs, pickers, menus)
  comes from the palette.
- Swipe-card text and the mascot face use fixed colours, since what they sit on doesn't change
  with the theme.

## 2026-11-09 — v0.14.0 launch screen, rotation lock, header, Penta
- Generated launch art removed; launch screen shows "MCA 2026-29", an optional user-picked image
  (Settings › Launch screen, system photo picker) on a background sampled from the image's edges,
  the wordmark and the developer credit. Android 12+ system splash no longer shows an icon.
- App locked to portrait.
- Home header top padding 24 → 14 dp, list spacing 10 → 8 dp (constants in HomeScreen.kt).
- Penta (pentagon mascot, name is a code-only easter egg) is 156 dp; mood = in the clear (all
  subjects at/above target) → happy, else sad, independent of the day. Bubble alternates between
  the day's significance and the attendance warning only when not in the clear.

## 2026-11-09 — v0.13.0 themes
- Light / Dark (pitch black + dark grey) / Custom (11 hex colours); stored as `theme`, `color.<key>`.

## 2026-11-09 — v0.12.0 animation modes
- Smooth / iOS / Android / None slider (`animation_mode`); Apple spring model for iOS; high refresh
  rate in Smooth and iOS; None removes transitions, motion and the launch screen.

## 2026-11-09 — v0.11.0 academic calendar screen
- Calendar button beside the date; month grids, legend, coming-up list; weekends are holidays.

## 2026-11-09 — v0.10.0 animations switch + launch screen
- Settings "Animations" switch (on by default, key `ios_motion`). Off = every animation instant:
  `AppMotionScale` (MotionDurationScale) is installed in the activity's own Recomposer, nav
  transitions become None, rubber-band bounce and the pentagon's idle loop are disabled, no ripples.
- Android stretch overscroll removed app-wide.
- New launch screen on #1A1D1A (the colour the user's reference image uses at its edges) with an
  original flat-vector portrait (`LaunchArt`), wordmark and a greyed "Developed by @madhukarverma"
  credit; Android 12+ system splash uses the same colour. Credit also in Settings › About.

## 2026-11-09 — v0.9.0 UI tweaks
- Tinder mode hides the mascot; month separators in the day strip; selected date in the header.
- Cards use short names on distinct solid colours; sad pentagon light red; Pomodoro without bubble,
  short subject names, no labs.

## 2026-11-09 — v0.8.0 academic calendar
- Bundled `core/data/src/main/resources/calendar/academic_calendar.csv` transcribed from the official
  NIT Trichy PG/MCA (I) July 2026 calendar PDF: classes 13 Aug – 25 Nov, finals to 17 Dec, holidays,
  assessments, CCM deadlines, Sportsfete, Festember.
- Home day strip now spans the whole semester with coloured dots (pink holiday, blue exam,
  green fest/milestone, yellow deadline).
- Mascot bubble talks about the selected day (holiday, assessment day N of M, deadlines, first/last
  day of class) and gives a heads-up 1–3 days before an event.

## 2026-11-09 — v0.7.0 Tinder mode
- Home switch shows swipeable subject cards: right present, left absent, down no class; undo.

## 2026-11-09 — v0.6.0 Pomodoro
- `:feature:pomodoro` with Timer / Stats tabs (segmented control), opened from a new bottom-bar button.
- `PomodoroTimer` (core:data): wall-clock based, app-scoped; focus 15/25/45/60, 5 min short break,
  15 min long break after 4 focus sessions; pause / resume / reset / skip; per-subject focus.
- Sessions saved to `pomodoro.csv` (completed runs, and focus runs stopped after ≥ 60 s).
- Stats: today / week / all-time focus, sessions, streak, 7-day chart, per-subject bars, recent list.
- Export pomodoro.csv from the Stats tab; Settings export now includes it.
- Haptic on finish; screen kept on while running. Unit tests for timer and stats.

## 2026-11-09 — v0.5.0 mood mascot
- Pentagon bounces (green) when on track, sways (slate blue) when below target, breathes when neutral.

## 2026-11-09 — v0.4.0 course catalog
- `CourseCatalog` with the semester's 7 subjects (CA711, CA713, CA715, CA717, CA719, CA701 lab, CA703 lab).
- Onboarding checkbox (on by default) adds them; empty Home shows a one-tap "Add my semester subjects".
- Add Subject screen offers not-yet-added course subjects as tap-to-fill suggestions.
- `SubjectRepository.addFromCatalog` skips codes that already exist (single CSV write).

## 2026-11-09 — v0.3.0 logo splash
- Original flat-polygon brand logo (`AttendoLogo`) and a ~1.5 s launch splash (`:feature:splash`).

## 2026-11-09 — v0.2.0 iOS-style motion
- Push/pop transitions with 30% parallax and dimming; swipe-back via Android predictive back.
- Add Subject presented as a sheet: slides up, screen behind scales back.
- Rubber-band overscroll with fling bounce on every scrolling screen.
- Collapsing large titles with "‹ Home" back button on Stats, Settings and Subject detail.
- Press feedback: row highlight, button dim, spring scale on chips/day pills; haptic tick on marking.
- Animated list insert/remove, animated percentages and stats bars.
- Settings toggle "iOS-style motion" (saved as `ios_motion` in settings.csv); off = Material defaults.

## 2026-11-09 — v0.1.0
- feature/settings: change name, export all CSV files through the Android share sheet (FileProvider).
- feature/stats: overall card + per-subject progress bars with target marker.
- feature/subject-detail: percentage, can-skip / must-attend tips, history, delete with confirmation.
- feature/attendance: Present / Absent / No class per day, live percentages, mascot mood.
- feature/subjects: add subject (name, code, target %), list on home.

## 2026-11-09 — base framework
- Multi-module Gradle project (version catalog, JDK 17, AGP 8.5.2).
- `:core:model` with attendance maths + unit tests.
- `:core:data` CSV storage (settings/subjects/attendance) + unit tests.
- `:core:designsystem` theme, mascots (pentagon, triangle, blob), speech bubble, day strip, pill bar.
- `:feature:onboarding`, `:feature:home` shell, navigation in `:app`.
