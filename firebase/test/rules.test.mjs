// Tests for firebase/firestore.rules on the local Firestore emulator (nothing touches the real
// project). Every "app:" test makes the exact write or query SocialService.kt makes; every
// "attack:" test must be refused. Needs Node 18+ and Java 11+ (JAVA_HOME). From this folder:
//   npm install
//   npm test
import { readFileSync } from 'node:fs';
import assert from 'node:assert/strict';
import { after, before, beforeEach, describe, test } from 'node:test';
import { assertFails, assertSucceeds, initializeTestEnvironment } from '@firebase/rules-unit-testing';
import {
  collection, deleteDoc, doc, endAt, getDoc, getDocs, limit, orderBy, query, serverTimestamp, setDoc,
  startAt, where, writeBatch,
} from 'firebase/firestore';
import * as firestore from 'firebase/firestore';
import { deleteFriendsData } from '../hosting/public/delete-account/delete-data.js';

const ALICE = 'alicE1aaaaaaaaaaaaaaaaaaaaaa';
const BOB = 'bobbo2bbbbbbbbbbbbbbbbbbbbbb';
const CAROL = 'carol3cccccccccccccccccccccc';
const code = (uid) => uid.replace(/[^A-Za-z0-9]/g, '').slice(0, 6).toUpperCase();

let env;
const google = (uid) => env.authenticatedContext(uid, { firebase: { sign_in_provider: 'google.com' } }).firestore();
const nobody = () => env.unauthenticatedContext().firestore();

const profile = (uid, name) => ({
  name, searchName: name.toLowerCase(), code: code(uid), programme: 'MCA', updatedAt: serverTimestamp(),
});
const request = (from, to) => ({
  from, to, fromName: 'From', fromCode: code(from), toName: 'To', createdAt: serverTimestamp(),
});
const attendance = () => ({
  overall: 80.5,
  subjects: [{ code: 'CA711', name: 'Maths', present: 8, held: 10, percent: 80, target: 75 }],
  updatedAt: serverTimestamp(),
});

/** Seeds data with the rules switched off. */
async function seed(fn) {
  await env.withSecurityRulesDisabled(async (ctx) => fn(ctx.firestore()));
}

async function makeFriends(a, b) {
  await seed(async (db) => {
    await setDoc(doc(db, `users/${a}/friends/${b}`), { name: 'B', since: new Date() });
    await setDoc(doc(db, `users/${b}/friends/${a}`), { name: 'A', since: new Date() });
  });
}

/** [a] has blocked [b]. */
const block = (a, b) => seed((db) => setDoc(doc(db, `users/${a}/blocked/${b}`), { since: new Date() }));
const pending = (from, to) => seed((db) => setDoc(doc(db, `requests/${from}_${to}`), { ...request(from, to), createdAt: new Date() }));

/** The single batch SocialService.kt sends to block [other], whatever was between the two. */
function blockBatch(db, me, other) {
  const batch = writeBatch(db);
  batch.set(doc(db, `users/${me}/blocked/${other}`), { since: serverTimestamp() });
  batch.delete(doc(db, `users/${me}/friends/${other}`));
  batch.delete(doc(db, `users/${other}/friends/${me}`));
  batch.delete(doc(db, `requests/${me}_${other}`));
  batch.delete(doc(db, `requests/${other}_${me}`));
  return batch;
}

before(async () => {
  const [host, port] = (process.env.FIRESTORE_EMULATOR_HOST ?? '127.0.0.1:8085').split(':');
  env = await initializeTestEnvironment({
    projectId: 'demo-attendo',
    firestore: { rules: readFileSync(process.env.RULES ?? new URL('../firestore.rules', import.meta.url), 'utf8'), host, port: Number(port) },
  });
});
after(async () => env.cleanup());
beforeEach(async () => {
  await env.clearFirestore();
  await seed(async (db) => {
    for (const [uid, name] of [[ALICE, 'Alice'], [BOB, 'Bob'], [CAROL, 'Carol']]) {
      await setDoc(doc(db, `users/${uid}`), { ...profile(uid, name), updatedAt: new Date() });
    }
  });
});

describe('profiles', () => {
  test('app: create and refresh your own profile', async () => {
    await assertSucceeds(setDoc(doc(google(ALICE), `users/${ALICE}`), profile(ALICE, 'Alice A')));
  });
  test('app: open another student', async () => {
    await assertSucceeds(getDoc(doc(google(BOB), `users/${ALICE}`)));
  });
  test('app: search by name (20 results)', async () => {
    const q = query(collection(google(BOB), 'users'), orderBy('searchName'), startAt('al'), endAt('al'), limit(20));
    await assertSucceeds(getDocs(q));
  });
  test('app: search by friend code (5 results)', async () => {
    const q = query(collection(google(BOB), 'users'), where('code', '==', code(ALICE)), limit(5));
    await assertSucceeds(getDocs(q));
  });
  test('attack: download every profile in one query', async () => {
    await assertFails(getDocs(collection(google(BOB), 'users')));
    await assertFails(getDocs(query(collection(google(BOB), 'users'), limit(21))));
  });
  test('attack: read profiles without signing in', async () => {
    await assertFails(getDoc(doc(nobody(), `users/${ALICE}`)));
  });
  test('attack: read profiles with an anonymous or email account', async () => {
    for (const provider of ['anonymous', 'password', 'custom']) {
      const db = env.authenticatedContext(CAROL, { firebase: { sign_in_provider: provider } }).firestore();
      await assertFails(getDoc(doc(db, `users/${ALICE}`)));
    }
  });
  test("attack: claim another student's friend code", async () => {
    await assertFails(setDoc(doc(google(CAROL), `users/${CAROL}`), { ...profile(CAROL, 'Carol'), code: code(ALICE) }));
  });
  test("attack: write someone else's profile", async () => {
    await assertFails(setDoc(doc(google(CAROL), `users/${ALICE}`), profile(ALICE, 'Hacked')));
  });
  test('attack: extra fields or a 500 KB timestamp', async () => {
    await assertFails(setDoc(doc(google(ALICE), `users/${ALICE}`), { ...profile(ALICE, 'Alice'), email: 'a@b.c' }));
    await assertFails(setDoc(doc(google(ALICE), `users/${ALICE}`), { ...profile(ALICE, 'Alice'), updatedAt: 'x'.repeat(500_000) }));
  });
  test('attack: names longer than 40 characters', async () => {
    await assertFails(setDoc(doc(google(ALICE), `users/${ALICE}`), profile(ALICE, 'A'.repeat(41))));
  });
});

describe('friend requests', () => {
  test('app: send a request', async () => {
    await assertSucceeds(setDoc(doc(google(ALICE), `requests/${ALICE}_${BOB}`), request(ALICE, BOB)));
  });
  test('app: see incoming and outgoing requests', async () => {
    await seed((db) => setDoc(doc(db, `requests/${ALICE}_${BOB}`), { ...request(ALICE, BOB), createdAt: new Date() }));
    await assertSucceeds(getDocs(query(collection(google(BOB), 'requests'), where('to', '==', BOB))));
    await assertSucceeds(getDocs(query(collection(google(ALICE), 'requests'), where('from', '==', ALICE))));
  });
  test('app: accept a request', async () => {
    await seed((db) => setDoc(doc(db, `requests/${ALICE}_${BOB}`), { ...request(ALICE, BOB), createdAt: new Date() }));
    const db = google(BOB);
    const batch = writeBatch(db);
    batch.set(doc(db, `users/${BOB}/friends/${ALICE}`), { name: 'From', since: serverTimestamp() });
    batch.set(doc(db, `users/${ALICE}/friends/${BOB}`), { name: 'Bob', since: serverTimestamp() });
    batch.delete(doc(db, `requests/${ALICE}_${BOB}`));
    await assertSucceeds(batch.commit());
  });
  test('app: decline or cancel a request', async () => {
    await seed((db) => setDoc(doc(db, `requests/${ALICE}_${BOB}`), { ...request(ALICE, BOB), createdAt: new Date() }));
    await assertSucceeds(deleteDoc(doc(google(BOB), `requests/${ALICE}_${BOB}`)));
  });
  test('attack: send a request as someone else, or to yourself', async () => {
    await assertFails(setDoc(doc(google(CAROL), `requests/${ALICE}_${BOB}`), request(ALICE, BOB)));
    await assertFails(setDoc(doc(google(ALICE), `requests/${ALICE}_${ALICE}`), request(ALICE, ALICE)));
  });
  test('attack: read other students\' requests', async () => {
    await seed((db) => setDoc(doc(db, `requests/${ALICE}_${BOB}`), { ...request(ALICE, BOB), createdAt: new Date() }));
    await assertFails(getDoc(doc(google(CAROL), `requests/${ALICE}_${BOB}`)));
    await assertFails(getDocs(query(collection(google(CAROL), 'requests'), where('to', '==', BOB))));
  });
  test('attack: overwrite a pending request', async () => {
    await seed((db) => setDoc(doc(db, `requests/${ALICE}_${BOB}`), { ...request(ALICE, BOB), createdAt: new Date() }));
    await assertFails(setDoc(doc(google(ALICE), `requests/${ALICE}_${BOB}`), request(ALICE, BOB)));
  });
  test('attack: request stuffed with a 500 KB field', async () => {
    await assertFails(setDoc(doc(google(ALICE), `requests/${ALICE}_${BOB}`), { ...request(ALICE, BOB), createdAt: 'x'.repeat(500_000) }));
  });
  test('attack: request to an existing friend', async () => {
    await makeFriends(ALICE, BOB);
    await assertFails(setDoc(doc(google(ALICE), `requests/${ALICE}_${BOB}`), request(ALICE, BOB)));
  });
});

describe('friendships', () => {
  test('attack: become friends without a request', async () => {
    const db = google(CAROL);
    await assertFails(setDoc(doc(db, `users/${CAROL}/friends/${ALICE}`), { name: 'Alice', since: serverTimestamp() }));
    await assertFails(setDoc(doc(db, `users/${ALICE}/friends/${CAROL}`), { name: 'Carol', since: serverTimestamp() }));
  });
  test('attack: the sender accepts their own request', async () => {
    await seed((db) => setDoc(doc(db, `requests/${ALICE}_${BOB}`), { ...request(ALICE, BOB), createdAt: new Date() }));
    const db = google(ALICE);
    await assertFails(setDoc(doc(db, `users/${BOB}/friends/${ALICE}`), { name: 'Alice', since: serverTimestamp() }));
    await assertFails(setDoc(doc(db, `users/${ALICE}/friends/${BOB}`), { name: 'Bob', since: serverTimestamp() }));
  });
  test('attack: friendship stuffed with a 500 KB field', async () => {
    await seed((db) => setDoc(doc(db, `requests/${ALICE}_${BOB}`), { ...request(ALICE, BOB), createdAt: new Date() }));
    await assertFails(setDoc(doc(google(BOB), `users/${BOB}/friends/${ALICE}`), { name: 'A', since: 'x'.repeat(500_000) }));
  });
  test('app: friends see each other\'s friend lists; strangers don\'t', async () => {
    await makeFriends(ALICE, BOB);
    await assertSucceeds(getDocs(collection(google(BOB), `users/${ALICE}/friends`)));
    await assertFails(getDocs(collection(google(CAROL), `users/${ALICE}/friends`)));
  });
  test('app: unfriend (either side)', async () => {
    await makeFriends(ALICE, BOB);
    const db = google(ALICE);
    const batch = writeBatch(db);
    batch.delete(doc(db, `users/${ALICE}/friends/${BOB}`));
    batch.delete(doc(db, `users/${BOB}/friends/${ALICE}`));
    await assertSucceeds(batch.commit());
  });
  test("attack: remove other people's friendships", async () => {
    await makeFriends(ALICE, BOB);
    await assertFails(deleteDoc(doc(google(CAROL), `users/${ALICE}/friends/${BOB}`)));
  });
});

describe('shared attendance and grades', () => {
  test('app: publish, then a friend reads it', async () => {
    await makeFriends(ALICE, BOB);
    await assertSucceeds(setDoc(doc(google(ALICE), `users/${ALICE}/shared/attendance`), attendance()));
    await assertSucceeds(getDoc(doc(google(BOB), `users/${ALICE}/shared/attendance`)));
  });
  test('app: turning sharing off deletes it', async () => {
    await seed((db) => setDoc(doc(db, `users/${ALICE}/shared/grades`), { ...attendance(), updatedAt: new Date() }));
    await assertSucceeds(deleteDoc(doc(google(ALICE), `users/${ALICE}/shared/grades`)));
  });
  test('attack: a stranger reads shared attendance', async () => {
    await seed((db) => setDoc(doc(db, `users/${ALICE}/shared/attendance`), { ...attendance(), updatedAt: new Date() }));
    await assertFails(getDoc(doc(google(CAROL), `users/${ALICE}/shared/attendance`)));
    await assertFails(getDoc(doc(nobody(), `users/${ALICE}/shared/attendance`)));
  });
  test("attack: write someone else's shared data, or an unknown document", async () => {
    await makeFriends(ALICE, BOB);
    await assertFails(setDoc(doc(google(BOB), `users/${ALICE}/shared/attendance`), attendance()));
    await assertFails(setDoc(doc(google(ALICE), `users/${ALICE}/shared/notes`), attendance()));
  });
  test('attack: more than 20 subjects, or a 500 KB timestamp', async () => {
    const many = Array.from({ length: 21 }, () => attendance().subjects[0]);
    await assertFails(setDoc(doc(google(ALICE), `users/${ALICE}/shared/attendance`), { ...attendance(), subjects: many }));
    await assertFails(setDoc(doc(google(ALICE), `users/${ALICE}/shared/attendance`), { ...attendance(), updatedAt: 'x'.repeat(500_000) }));
  });
});

describe('blocking', () => {
  test('app: block a friend, which ends the friendship on both sides', async () => {
    await makeFriends(ALICE, BOB);
    await seed((db) => setDoc(doc(db, `users/${ALICE}/shared/attendance`), { ...attendance(), updatedAt: new Date() }));
    await assertSucceeds(blockBatch(google(ALICE), ALICE, BOB).commit());
    await seed(async (db) => {
      assert.equal((await getDoc(doc(db, `users/${ALICE}/friends/${BOB}`))).exists(), false);
      assert.equal((await getDoc(doc(db, `users/${BOB}/friends/${ALICE}`))).exists(), false);
    });
    await assertFails(getDoc(doc(google(BOB), `users/${ALICE}/shared/attendance`)));
    await assertFails(getDocs(collection(google(BOB), `users/${ALICE}/friends`)));
  });
  test('app: block a stranger, or someone with a request pending either way', async () => {
    await assertSucceeds(blockBatch(google(ALICE), ALICE, BOB).commit());
    await pending(CAROL, ALICE);
    await assertSucceeds(blockBatch(google(ALICE), ALICE, CAROL).commit());
    await pending(BOB, CAROL);
    await assertSucceeds(blockBatch(google(BOB), BOB, CAROL).commit());
    await seed(async (db) => assert.equal((await getDocs(collection(db, 'requests'))).size, 0));
  });
  test('app: block someone already blocked on another phone', async () => {
    await block(ALICE, BOB);
    await assertSucceeds(blockBatch(google(ALICE), ALICE, BOB).commit());
  });
  test('app: see who you blocked, open their profile, and unblock', async () => {
    await block(ALICE, BOB);
    const db = google(ALICE);
    await assertSucceeds(getDocs(collection(db, `users/${ALICE}/blocked`)));
    await assertSucceeds(getDoc(doc(db, `users/${BOB}`)));
    await assertSucceeds(deleteDoc(doc(db, `users/${ALICE}/blocked/${BOB}`)));
    await assertSucceeds(setDoc(doc(google(BOB), `requests/${BOB}_${ALICE}`), request(BOB, ALICE)));
  });
  test('app: you can still open your own profile and search', async () => {
    await block(ALICE, BOB);
    await assertSucceeds(getDoc(doc(google(BOB), `users/${BOB}`)));
    await assertSucceeds(getDocs(query(collection(google(BOB), 'users'), orderBy('searchName'), startAt('al'), endAt('al'), limit(20))));
  });
  test('attack: a blocked student opens the profile or sends a request', async () => {
    await block(ALICE, BOB);
    await assertFails(getDoc(doc(google(BOB), `users/${ALICE}`)));
    await assertFails(setDoc(doc(google(BOB), `requests/${BOB}_${ALICE}`), request(BOB, ALICE)));
    await assertSucceeds(getDoc(doc(google(CAROL), `users/${ALICE}`)));
  });
  test('attack: send a request to someone you blocked', async () => {
    await block(ALICE, BOB);
    await assertFails(setDoc(doc(google(ALICE), `requests/${ALICE}_${BOB}`), request(ALICE, BOB)));
  });
  test('attack: a blocked student accepts a request from before the block', async () => {
    await pending(ALICE, BOB);
    await blockBatch(google(ALICE), ALICE, BOB).commit();
    const db = google(BOB);
    const batch = writeBatch(db);
    batch.set(doc(db, `users/${BOB}/friends/${ALICE}`), { name: 'Alice', since: serverTimestamp() });
    batch.set(doc(db, `users/${ALICE}/friends/${BOB}`), { name: 'Bob', since: serverTimestamp() });
    batch.delete(doc(db, `requests/${ALICE}_${BOB}`));
    await assertFails(batch.commit());
  });
  test('attack: find out who blocked you, or unblock yourself', async () => {
    await block(ALICE, BOB);
    const db = google(BOB);
    await assertFails(getDoc(doc(db, `users/${ALICE}/blocked/${BOB}`)));
    await assertFails(getDocs(collection(db, `users/${ALICE}/blocked`)));
    await assertFails(deleteDoc(doc(db, `users/${ALICE}/blocked/${BOB}`)));
  });
  test('attack: block for someone else, block yourself, or add junk', async () => {
    await assertFails(setDoc(doc(google(CAROL), `users/${ALICE}/blocked/${BOB}`), { since: serverTimestamp() }));
    await assertFails(setDoc(doc(google(ALICE), `users/${ALICE}/blocked/${ALICE}`), { since: serverTimestamp() }));
    await assertFails(setDoc(doc(google(ALICE), `users/${ALICE}/blocked/${BOB}`), { since: serverTimestamp(), name: 'Bob' }));
    await assertFails(setDoc(doc(google(ALICE), `users/${ALICE}/blocked/${BOB}`), { since: 'x'.repeat(500_000) }));
  });
  test("attack: delete, or probe for, other students' requests", async () => {
    await pending(ALICE, BOB);
    await assertFails(deleteDoc(doc(google(CAROL), `requests/${ALICE}_${BOB}`)));
    await assertFails(deleteDoc(doc(google(CAROL), `requests/${BOB}_${ALICE}`)));
  });
});

describe('reports', () => {
  const report = (reporter, reported, extra = {}) => ({
    reporter, reported, name: 'Bob', reason: 'harassment', details: 'Keeps sending requests', createdAt: serverTimestamp(), ...extra,
  });
  const path = `reports/${ALICE}_${BOB}`;

  test('app: report a student, with or without details', async () => {
    await assertSucceeds(setDoc(doc(google(ALICE), path), report(ALICE, BOB)));
    await assertSucceeds(setDoc(doc(google(CAROL), `reports/${CAROL}_${BOB}`), report(CAROL, BOB, { reason: 'content', details: '' })));
  });
  test('app: report and block at once', async () => {
    const db = google(ALICE);
    await assertSucceeds(Promise.all([blockBatch(db, ALICE, BOB).commit(), setDoc(doc(db, path), report(ALICE, BOB))]));
  });
  test('app: report someone who blocked you', async () => {
    await block(BOB, ALICE);
    await assertSucceeds(setDoc(doc(google(ALICE), path), report(ALICE, BOB)));
  });
  test('app: check whether your report is still waiting', async () => {
    await assertSucceeds(getDoc(doc(google(ALICE), path)));
    await seed((db) => setDoc(doc(db, path), { ...report(ALICE, BOB), createdAt: new Date() }));
    await assertSucceeds(getDoc(doc(google(ALICE), path)));
  });
  test('attack: see reports about yourself, or list any', async () => {
    await seed((db) => setDoc(doc(db, path), { ...report(ALICE, BOB), createdAt: new Date() }));
    for (const uid of [BOB, CAROL]) {
      await assertFails(getDoc(doc(google(uid), path)));
      await assertFails(getDocs(query(collection(google(uid), 'reports'), limit(1))));
      await assertFails(getDocs(query(collection(google(uid), 'reports'), where('reported', '==', uid))));
    }
    await assertFails(getDoc(doc(nobody(), path)));
  });
  test('attack: change or delete a report', async () => {
    await seed((db) => setDoc(doc(db, path), { ...report(ALICE, BOB), createdAt: new Date() }));
    for (const uid of [ALICE, BOB]) {
      await assertFails(setDoc(doc(google(uid), path), report(ALICE, BOB, { details: 'changed' })));
      await assertFails(deleteDoc(doc(google(uid), path)));
    }
  });
  test('attack: report as someone else, yourself, or without signing in', async () => {
    await assertFails(setDoc(doc(google(CAROL), path), report(ALICE, BOB)));
    await assertFails(setDoc(doc(google(CAROL), path), report(CAROL, BOB)));
    await assertFails(setDoc(doc(google(ALICE), `reports/${ALICE}_${ALICE}`), report(ALICE, ALICE)));
    await assertFails(setDoc(doc(nobody(), path), report(ALICE, BOB)));
  });
  test('attack: flood the list with extra reports or made-up students', async () => {
    await assertFails(setDoc(doc(google(ALICE), 'reports/another'), report(ALICE, BOB)));
    await assertFails(setDoc(doc(google(ALICE), `reports/${ALICE}_${BOB}_2`), report(ALICE, BOB)));
    await assertFails(setDoc(doc(google(ALICE), `reports/${ALICE}_ghost`), report(ALICE, 'ghost')));
  });
  test('attack: junk fields, oversized text or a fake timestamp', async () => {
    const db = google(ALICE);
    await assertFails(setDoc(doc(db, path), report(ALICE, BOB, { extra: 1 })));
    await assertFails(setDoc(doc(db, path), report(ALICE, BOB, { reason: 'boring' })));
    await assertFails(setDoc(doc(db, path), report(ALICE, BOB, { details: 'x'.repeat(501) })));
    await assertFails(setDoc(doc(db, path), report(ALICE, BOB, { name: 'x'.repeat(41) })));
    await assertFails(setDoc(doc(db, path), report(ALICE, BOB, { createdAt: 'x'.repeat(500_000) })));
    const { details, ...missing } = report(ALICE, BOB);
    await assertFails(setDoc(doc(db, path), missing));
  });
});

describe('delete account', () => {
  test('app: deletes shared data, both sides of friendships, blocks, requests, then the profile', async () => {
    await makeFriends(ALICE, BOB);
    await seed(async (db) => {
      await setDoc(doc(db, `users/${ALICE}/shared/attendance`), { ...attendance(), updatedAt: new Date() });
      await setDoc(doc(db, `users/${ALICE}/blocked/someone`), { since: new Date() });
      await setDoc(doc(db, `requests/${ALICE}_${CAROL}`), { ...request(ALICE, CAROL), createdAt: new Date() });
      await setDoc(doc(db, `requests/${CAROL}_${ALICE}`), { ...request(CAROL, ALICE), createdAt: new Date() });
    });
    const db = google(ALICE);
    const reqs = [
      ...(await getDocs(query(collection(db, 'requests'), where('from', '==', ALICE)))).docs,
      ...(await getDocs(query(collection(db, 'requests'), where('to', '==', ALICE)))).docs,
    ];
    const batch = writeBatch(db);
    batch.delete(doc(db, `users/${ALICE}/shared/attendance`));
    batch.delete(doc(db, `users/${ALICE}/shared/grades`));
    batch.delete(doc(db, `users/${BOB}/friends/${ALICE}`));
    batch.delete(doc(db, `users/${ALICE}/friends/${BOB}`));
    batch.delete(doc(db, `users/${ALICE}/blocked/someone`));
    reqs.forEach((r) => batch.delete(r.ref));
    await assertSucceeds(batch.commit());
    await assertSucceeds(deleteDoc(doc(db, `users/${ALICE}`)));
  });
  test('web page: leaves nothing of the student behind, and nobody else changed', async () => {
    await makeFriends(ALICE, BOB);
    await makeFriends(BOB, CAROL);
    await seed(async (db) => {
      await setDoc(doc(db, `users/${ALICE}/shared/attendance`), { ...attendance(), updatedAt: new Date() });
      await setDoc(doc(db, `users/${ALICE}/shared/grades`), { ...attendance(), updatedAt: new Date() });
      await setDoc(doc(db, `users/${ALICE}/blocked/someone`), { since: new Date() });
      await setDoc(doc(db, `users/${CAROL}/blocked/someone`), { since: new Date() });
      await setDoc(doc(db, `requests/${ALICE}_${CAROL}`), { ...request(ALICE, CAROL), createdAt: new Date() });
      await setDoc(doc(db, `requests/${CAROL}_${ALICE}`), { ...request(CAROL, ALICE), createdAt: new Date() });
    });
    await deleteFriendsData(firestore, google(ALICE), ALICE);
    await seed(async (db) => {
      const ids = async (path) => (await getDocs(collection(db, path))).docs.map((d) => d.id).sort();
      assert.deepEqual(await ids('users'), [BOB, CAROL]);
      assert.deepEqual(await ids(`users/${ALICE}/friends`), []);
      assert.deepEqual(await ids(`users/${ALICE}/shared`), []);
      assert.deepEqual(await ids(`users/${ALICE}/blocked`), []);
      assert.deepEqual(await ids(`users/${CAROL}/blocked`), ['someone']);
      assert.deepEqual(await ids(`users/${BOB}/friends`), [CAROL]);
      assert.deepEqual(await ids('requests'), []);
    });
  });
  test('web page: more friends than one batch holds', async () => {
    const friends = Array.from({ length: 250 }, (_, i) => `friend${i}`);
    await seed(async (db) => {
      const batch = writeBatch(db);
      friends.forEach((id) => {
        batch.set(doc(db, `users/${ALICE}/friends/${id}`), { name: 'F', since: new Date() });
        batch.set(doc(db, `users/${id}/friends/${ALICE}`), { name: 'A', since: new Date() });
      });
      await batch.commit();
    });
    await deleteFriendsData(firestore, google(ALICE), ALICE);
    await seed(async (db) => {
      assert.equal((await getDocs(collection(db, `users/${ALICE}/friends`))).size, 0);
      assert.equal((await getDoc(doc(db, `users/${friends[249]}/friends/${ALICE}`))).exists(), false);
    });
  });
  test('web page: a second run, after the data is already gone, still succeeds', async () => {
    await deleteFriendsData(firestore, google(ALICE), ALICE);
    await deleteFriendsData(firestore, google(ALICE), ALICE);
  });
});

describe('feedback', () => {
  const feedback = (extra = {}) => ({
    rating: 4, category: 'idea', message: 'Please add a widget for today', contact: 'student@example.com',
    app: '0.35.0', versionCode: 37, android: 35, device: 'Google Pixel 7', createdAt: serverTimestamp(), ...extra,
  });
  test('app: send feedback without signing in', async () => {
    await assertSucceeds(setDoc(doc(nobody(), 'feedback/abc123'), feedback()));
  });
  test('app: a star rating alone, no details', async () => {
    await assertSucceeds(setDoc(doc(nobody(), 'feedback/abc124'), { rating: 5, category: 'praise', message: '', createdAt: serverTimestamp() }));
  });
  test('app: signed-in students can send it too', async () => {
    await assertSucceeds(setDoc(doc(google(ALICE), 'feedback/abc125'), feedback()));
  });
  test("attack: read anyone's feedback", async () => {
    await seed((db) => setDoc(doc(db, 'feedback/f1'), { ...feedback(), createdAt: new Date() }));
    await assertFails(getDoc(doc(nobody(), 'feedback/f1')));
    await assertFails(getDoc(doc(google(ALICE), 'feedback/f1')));
    await assertFails(getDocs(query(collection(google(ALICE), 'feedback'), limit(1))));
  });
  test('attack: change or delete feedback', async () => {
    await seed((db) => setDoc(doc(db, 'feedback/f1'), { ...feedback(), createdAt: new Date() }));
    await assertFails(setDoc(doc(nobody(), 'feedback/f1'), feedback({ message: 'changed message here' })));
    await assertFails(deleteDoc(doc(google(ALICE), 'feedback/f1')));
  });
  test('attack: junk fields, oversized text or a fake timestamp', async () => {
    const db = nobody();
    await assertFails(setDoc(doc(db, 'feedback/x1'), feedback({ uid: ALICE })));
    await assertFails(setDoc(doc(db, 'feedback/x2'), feedback({ message: 'x'.repeat(2001) })));
    await assertFails(setDoc(doc(db, 'feedback/x3'), feedback({ contact: 'x'.repeat(101) })));
    await assertFails(setDoc(doc(db, 'feedback/x4'), feedback({ createdAt: 'x'.repeat(500_000) })));
    await assertFails(setDoc(doc(db, 'feedback/x5'), feedback({ device: 'x'.repeat(61) })));
  });
  test('attack: invalid rating, category or an empty message', async () => {
    const db = nobody();
    await assertFails(setDoc(doc(db, 'feedback/y1'), feedback({ rating: 6 })));
    await assertFails(setDoc(doc(db, 'feedback/y2'), feedback({ rating: 4.5 })));
    await assertFails(setDoc(doc(db, 'feedback/y3'), feedback({ category: 'spam' })));
    await assertFails(setDoc(doc(db, 'feedback/y4'), feedback({ rating: 0, message: 'short' })));
  });
});
