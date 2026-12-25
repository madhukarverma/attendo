# Block, report and the Friends rules

Google Play's [user content rules](https://support.google.com/googleplay/android-developer/answer/9876937?hl=en)
apply to Friends, because students see each other's names, subject names and requests. They ask for rules
people agree to first, a way to block, a way to report, and someone who acts on the reports.

- **Friends rules:** shown before signing in, and once to students who were already signed in. Until they
  agree, nothing new is shared. The text is `Rules` in `feature/friends/…/Safety.kt`.
- **Block and Report:** at the end of a student's page. Tap a search result, a friend or a request to open it.
- **Unblock:** the Blocked list at the bottom of Friends, or the student's page.

**Someone has to look at the reports.** Nothing alerts you when one arrives, and Google can remove an app
that keeps ignoring complaints. Check the list at least once a week.

## Read the reports

1. Open https://console.firebase.google.com and pick the Attendo project.
2. **Build › Firestore Database › Data**, then the **`reports`** collection. It appears with the first report.

| Field | What it is |
|---|---|
| `reported` | Account ID (UID) of the student the report is about |
| `name` | Their name as the reporter saw it. They may have changed it since |
| `reason` | `content` (offensive name or subject names), `harassment`, `impersonation`, `spam` or `other` |
| `details` | What the reporter wrote, up to 500 characters. Can be empty |
| `reporter` | Account ID of the student who sent it. Never tell the reported student who it was |
| `createdAt` | When it arrived (server time) |

To see what others see, open `users/<reported>` for the name, and `shared` inside it for the subject names.
Compare them with the report: `name` and `details` come from the reporter, so they can be wrong or made up.

## Act on a report

- **Nothing wrong:** delete the report.
- **It breaks the rules:** suspend the account, then delete the report.

To suspend an account:

1. **Authentication › Users:** search for the UID in `reported`, open its menu and choose **Disable account**.
   Don't delete the account, or the same Google account can sign up again.
2. **Firestore:** remove what others can still see, with steps 2 to 4 under
   [When someone asks by email](ACCOUNT_DELETION.md#when-someone-asks-by-email).

Attendo then signs them out of Friends, and signing in again shows FR-412. Changing a name in the console
doesn't last: the app writes the name from the phone again the next time it starts. To lift a suspension,
choose **Enable account**; the student signs in again and starts with an empty friend list.

Delete reports once you've dealt with them. The app and the web page promise that they're only kept until
then, and the student can only be reported again by the same person after that.

## What blocking does

It ends the friendship on both sides and removes requests in both directions, in one step. After that the
blocked student can't open the other's page, see what they share or send a request, and neither finds the
other in search. They aren't told. Unblocking doesn't bring the friendship back.

The Firestore rules enforce all of this except search, because rules can't filter a search. The app leaves
those results out by checking each one. So a blocked student could still see the name, friend code and
programme with a modified app, or the name and friend code in the friend list of a friend they have in
common. Someone who makes a new Google account isn't blocked.

## Before it works

1. Publish `firebase/firestore.rules` in **Firestore › Rules**. Attendo 0.39 and older keep working with them.
2. Then [publish the web page](ACCOUNT_DELETION.md#publish-the-web-page) again, because it now deletes the
   blocked list too, and install v0.40.0.

In the other order, Friends shows FR-405, and blocking, reporting and deleting an account fail until the
rules are published.
