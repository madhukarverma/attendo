# Account deletion

Friends is the only part of Attendo with an account. Google Play
[requires](https://support.google.com/googleplay/android-developer/answer/13327111?hl=en) two ways to
delete it, and both delete the same things, right away, with no one having to approve it:

- **In the app:** Friends › **Delete account** (Settings › Friends leads there too).
- **On the web**, for someone who no longer has the app: `https://<project-id>.firebaseapp.com/delete-account`.
  This page still has to be published (below).

| Deleted | Kept, and why |
|---|---|
| Sign-in account (name, email, photo) | Data on the phone: uninstalling Attendo removes it |
| Profile: name, friend code, programme | Google Drive backup: it's in the student's own Drive, and the web page says how to delete it |
| Friend list, and the entry in each friend's list | Feedback: it isn't linked to an account |
| Friend requests, sent and received | Reports sent by or about the student: kept until they've been reviewed, to keep students safe ([`REPORTS.md`](REPORTS.md)) |
| The list of students they blocked | Their entry in someone else's blocked list: only an account ID, which means nothing once the account is gone |
| Shared attendance and grades | |

Both ask the student to sign in with Google first, because Firebase only deletes an account that
signed in during the last few minutes. A phone that is still signed in to a deleted account signs out
of Friends by itself and doesn't write the profile again (v0.39.0 and later).

## Publish the web page

Only the owner of the Firebase project can do this. It's free on the Spark plan.

1. In the [Firebase console](https://console.firebase.google.com), open **Project settings › Your apps ›
   Add app › Web**. Name it `Attendo web`, tick **Also set up Firebase Hosting** and register it. Skip the
   SDK steps: the page reads its settings from Hosting. (Missed the tick box? Use **Link to Firebase
   Hosting site** on the app's card.)
2. On a computer with Node, from the repository folder, with your project ID (on the same settings page):

   ```
   cd firebase/hosting
   npx firebase-tools login
   npx firebase-tools deploy --only hosting --project <project-id>
   ```
3. Open `https://<project-id>.firebaseapp.com/delete-account` and sign in with a Google account that has
   never used Friends. It should say there is no Attendo account for it.
4. Set up Friends with a spare Google account, delete that account on the page, and check that it's gone
   from **Authentication › Users** and from `users` in Firestore.
5. In Play Console, open **App content › Data safety** and give this address where it asks for a link
   to delete an account.

Publish again (step 2) whenever something in `firebase/hosting/public/` changes.

| The page says | What to do |
|---|---|
| `settings 404`, `auth/invalid-api-key` | Step 1: the web app isn't registered or linked |
| `auth/unauthorized-domain` | Add the page's domain in Authentication › Settings › Authorized domains |
| This account is suspended | Someone switched it off after a report ([`REPORTS.md`](REPORTS.md)). Delete it by hand, as below |
| `permission-denied` | Publish the latest `firebase/firestore.rules` |

## When someone asks by email

The page tells people who can't sign in to write to the contact email on the Play Store page. Check
that the message comes from the account's own address, then in the Firebase console:

1. **Authentication › Users:** find the email and copy its **User UID**.
2. **Firestore › `users/<UID>/friends`:** for each friend listed, delete `users/<friend>/friends/<UID>`.
3. **Firestore › `requests`:** delete the ones with that UID in `from` or `to`.
4. **Firestore › `users/<UID>`:** delete the document. The console deletes what's inside it too.
5. **Authentication › Users:** delete the account. Do this last, because it has the UID. If the account is
   suspended, the same person can sign up again after this.

## Accounts left behind by older versions

Until v0.38 the button was **Delete profile** and left the sign-in account behind. Those accounts are in
**Authentication › Users** with no matching document in `users`. Delete them there.

## When Friends stores something new

Delete it in all three places in the same change: `deleteFriendsData` in
`core/social/…/SocialService.kt`, its twin in `firebase/hosting/public/delete-account/delete-data.js`
(with its test in `firebase/test/rules.test.mjs`), and the list on the web page (`index.html`).
