// Deletes an Attendo account without the app (docs/ACCOUNT_DELETION.md).
// Keep the Firebase version the same as in firebase/test, which tests delete-data.js with it.
import { initializeApp } from 'https://www.gstatic.com/firebasejs/11.10.0/firebase-app.js';
import {
  GoogleAuthProvider, browserPopupRedirectResolver, deleteUser, getAdditionalUserInfo, inMemoryPersistence,
  initializeAuth, signInWithPopup, signOut,
} from 'https://www.gstatic.com/firebasejs/11.10.0/firebase-auth.js';
import * as firestore from 'https://www.gstatic.com/firebasejs/11.10.0/firebase-firestore.js';
import { deleteFriendsData } from './delete-data.js';

/** Firebase only deletes an account that signed in within the last 5 minutes. */
const FRESH_SIGN_IN_MS = 4 * 60 * 1000;

const byId = (id) => document.getElementById(id);
const buttons = document.querySelectorAll('button');

let auth;
let db;
let user;
let signedInAt = 0;

function say(message, isError = false) {
  byId('status').textContent = message;
  byId('status').classList.toggle('error', isError);
}

/** Shows one part of the card: 'signed-out', 'confirm', or neither once the account is gone. */
function show(part) {
  byId('signed-out').hidden = part !== 'signed-out';
  byId('confirm').hidden = part !== 'confirm';
}

/** Runs [action] on a click with the buttons off, and explains what went wrong if it fails. */
function onClick(id, action) {
  byId(id).addEventListener('click', async () => {
    buttons.forEach((button) => { button.disabled = true; });
    try {
      await action();
    } catch (error) {
      say(describe(error), true);
    } finally {
      buttons.forEach((button) => { button.disabled = false; });
    }
  });
}

function describe(error) {
  switch (error.code) {
    case 'auth/popup-closed-by-user':
    case 'auth/cancelled-popup-request':
      return 'Sign-in was cancelled. Nothing was deleted.';
    case 'auth/popup-blocked':
      return "Your browser blocked Google's sign-in window. Allow pop-ups for this page, then try again.";
    case 'auth/user-disabled':
      return 'This account is suspended, so it has to be deleted by email. See "Can\'t sign in?" below.';
    case 'auth/network-request-failed':
    case 'unavailable':
      return 'No connection to the server. Check your internet connection, then try again.';
    default:
      return `Something went wrong (${error.code ?? error.message}). Try again, or ask by email as described below.`;
  }
}

onClick('sign-in', async () => {
  say('');
  const provider = new GoogleAuthProvider();
  provider.setCustomParameters({ prompt: 'select_account' });
  const result = await signInWithPopup(auth, provider);
  if (getAdditionalUserInfo(result)?.isNewUser) {
    // Signing in has just created this account, so there was nothing to delete. Don't leave it behind.
    await deleteUser(result.user);
    say(`There is no Attendo account for ${result.user.email}.`);
    return;
  }
  user = result.user;
  signedInAt = Date.now();
  byId('who').textContent = user.email ?? user.displayName;
  show('confirm');
  byId('confirm').focus();
});

onClick('cancel', async () => {
  await signOut(auth);
  show('signed-out');
  say('Nothing was deleted.');
});

onClick('delete', async () => {
  // Checked before anything is deleted, so a sign-in that ran out can't leave half an account.
  if (Date.now() - signedInAt > FRESH_SIGN_IN_MS) {
    await signOut(auth);
    show('signed-out');
    say('Your sign-in ran out. Sign in again to continue.');
    return;
  }
  say('Deleting your account…');
  await deleteFriendsData(firestore, db, user.uid);
  await deleteUser(user);
  show(null);
  say('Your Attendo account and its data are deleted. Attendo on your phone signs out of Friends by itself.');
});

try {
  // Firebase Hosting serves the project's own settings here, so none are kept in the repository.
  const response = await fetch('/__/firebase/init.json');
  if (!response.ok) throw new Error(`settings ${response.status}`);
  const app = initializeApp(await response.json());
  // In memory only: nobody stays signed in on a shared computer.
  auth = initializeAuth(app, { persistence: inMemoryPersistence, popupRedirectResolver: browserPopupRedirectResolver });
  db = firestore.getFirestore(app);
  byId('sign-in').disabled = false;
} catch (error) {
  say(describe(error), true);
}
