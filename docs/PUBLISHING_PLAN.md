# Publishing plan

What Attendo needs before it can go on Google Play, and what to build after that, in order. Drawn up on
2026-12-24 from Google's rules and a comparison with popular student apps.

## 1. Required to publish

| | What | Status |
|---|---|---|
| 1 | **Target Android 16.** Google [only accepts new apps that do](https://support.google.com/googleplay/android-developer/answer/11926878?hl=en), and it can change how the app behaves, so everything else is built on top. | Done in v0.38.0 |
| 2 | **Finish account deletion**, [in the app and on a web page](https://support.google.com/googleplay/android-developer/answer/13327111?hl=en), including the sign-in account. | Built in v0.39.0. The web page still has to be [published](ACCOUNT_DELETION.md#publish-the-web-page) |
| 3 | **Add block and report to Friends.** Students can search for each other, so Google's [user content rules](https://support.google.com/googleplay/android-developer/answer/9876937?hl=en) apply. | Built in v0.40.0, with rules students agree to first. The new Firestore rules still have to be published, and someone has to [check the reports](REPORTS.md) |
| 4 | **Write the privacy policy**, [linked in the app and on the store page](https://support.google.com/googleplay/android-developer/answer/10144311). After 2 and 3, so it describes how data is finally handled. | To do |
| 5 | **Test on real phones.** Go through every feature once 1 to 4 are in, and fix what breaks. | To do. No version has been fully tested on a phone |
| 6 | **Run the closed test.** A personal developer account created after 13 November 2023 needs [12 testers for 14 days in a row](https://support.google.com/googleplay/android-developer/answer/14151465?hl=en) before it can publish. | To do |

Can start any time: set up the Play Console developer account, and line up testers (more than 12, in case
some drop out).

## 2. Open it to any student

- Let students set up their own college, course, holidays and syllabus. Today the calendar and syllabus
  are built in for one MCA semester.
- Add semesters that can be archived and started fresh.

## 3. New features, in order

1. A daily "mark your classes" notification with Present and Absent buttons (ISSUE-003)
2. Home-screen widgets for the next class and attendance, like MyStudyLife (ISSUE-007)
3. A focus timer that alerts you when the app is closed (ISSUE-009)
4. Repeating reminders and snooze (ISSUE-012)
5. A GPA/CGPA calculator, like BunkMeter
6. Later: a timetable from a photo, typing "test Friday 10am" to add a task like TickTick, and app
   blocking during focus like Forest

## 4. Quality, alongside the rest

Automatic builds and tests on GitHub (ISSUE-006), crash reports, accessibility checks, and translations
such as Hindi.
