import { initializeApp } from 'https://www.gstatic.com/firebasejs/11.10.0/firebase-app.js';
import {
  GoogleAuthProvider, browserPopupRedirectResolver, deleteUser, getAdditionalUserInfo, inMemoryPersistence,
  initializeAuth, reauthenticateWithPopup, signInWithPopup, signOut,
} from 'https://www.gstatic.com/firebasejs/11.10.0/firebase-auth.js';
import * as firestore from 'https://www.gstatic.com/firebasejs/11.10.0/firebase-firestore.js';
import { deleteFriendsData } from './delete-data.js';

/** Firebase only deletes an account that signed in within the last 5 minutes. */
const FRESH_SIGN_IN_MS = 4 * 60 * 1000;

const byId = (id) => document.getElementById(id);
const signInButton = byId('sign-in');
const deleteButton = byId('delete');
const cancelButton = byId('cancel');

let auth;
let db;
let user;
let signedInAt = 0;

const provider = new GoogleAuthProvider();
provider.setCustomParameters({ prompt: 'select_account' });

function say(message, isError = false) {
  byId('status').textContent = message;
  byId('status').classList.toggle('error', isError);
}

function show(signedIn) {
  byId('signed-out').hidden = signedIn;
  byId('confirm').hidden = !signedIn;
}

function setBusy(busy) {
  [signInButton, deleteButton, cancelButton].forEach((button) => { button.disabled = busy; });
}

/** Runs one step with the buttons off, and explains what went wrong if it fails. */
async function step(action) {
  setBusy(true);
  try {
    await action();
  } catch (error) {
    say(describe(error), true);
  } finally {
    setBusy(false);
  }
}

function describe(error) {
  switch (error.code) {
    case 'auth/popup-closed-by-user':
    case 'auth/cancelled-popup-request':
      return 'Sign-in was cancelled. Nothing was deleted.';
    case 'auth/popup-blocked':
      return "Your browser blocked Google's sign-in window. Allow pop-ups for this page, then try again.";
    case 'auth/user-mismatch':
      return "That's a different Google account. Nothing was deleted.";
    case 'auth/network-request-failed':
    case 'unavailable':
      return 'No connection to the server. Check your internet connection, then try again.';
    default:
      return `Something went wrong (${error.code ?? error.message}). Try again, or ask for deletion by email as described below.`;
  }
}

signInButton.addEventListener('click', () => step(async () => {
  say('');
  const result = await signInWithPopup(auth, provider);
  if (getAdditionalUserInfo(result)?.isNewUser) {
    // Signing in just created this account, so there was nothing to delete. Don't leave it behind.
    await deleteUser(result.user);
    say(`There is no Attendo account for ${result.user.email}.`);
    return;
  }
  user = result.user;
  signedInAt = Date.now();
  byId('who').textContent = user.email ?? user.displayName;
  show(true);
  deleteButton.focus();
}));

cancelButton.addEventListener('click', () => step(async () => {
  await signOut(auth);
  user = null;
  show(false);
  say('Nothing was deleted.');
}));

deleteButton.addEventListener('click', () => step(async () => {
  // Before anything is deleted, so an expired sign-in can't leave half an account.
  if (Date.now() - signedInAt > FRESH_SIGN_IN_MS) {
    await reauthenticateWithPopup(user, provider);
    signedInAt = Date.now();
  }
  say('Deleting your account…');
  await deleteFriendsData(firestore, db, user.uid);
  await deleteUser(user);
  user = null;
  show(false);
  byId('signed-out').hidden = true;
  say('Your Attendo account and its data are deleted. If Attendo is still on your phone, sign out of Friends there.');
}));

try {
  // Firebase Hosting serves the project's own settings here, so none are kept in the repository.
  const response = await fetch('/__/firebase/init.json');
  if (!response.ok) throw new Error(`settings ${response.status}`);
  const app = initializeApp(await response.json());
  // In memory only: nobody stays signed in on a shared computer.
  auth = initializeAuth(app, { persistence: inMemoryPersistence, popupRedirectResolver: browserPopupRedirectResolver });
  db = firestore.getFirestore(app);
  signInButton.disabled = false;
} catch (error) {
  say(describe(error), true);
}
