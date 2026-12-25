/** Firestore allows 500 writes per batch. */
const BATCH_LIMIT = 400;

/**
 * Deletes everything the server holds about [uid]: the web twin of deleteFriendsData in
 * SocialService.kt, so change both together. [firestore] is the Firebase Firestore module, passed
 * in so firebase/test can run this against the emulator and the real rules.
 */
export async function deleteFriendsData(firestore, db, uid) {
  const { collection, deleteDoc, doc, getDocsFromServer, query, where, writeBatch } = firestore;
  const requests = collection(db, 'requests');
  const [friends, blocked, sent, received] = await Promise.all([
    getDocsFromServer(collection(db, `users/${uid}/friends`)),
    getDocsFromServer(collection(db, `users/${uid}/blocked`)),
    getDocsFromServer(query(requests, where('from', '==', uid))),
    getDocsFromServer(query(requests, where('to', '==', uid))),
  ]);
  const refs = [
    doc(db, `users/${uid}/shared/attendance`),
    doc(db, `users/${uid}/shared/grades`),
    ...friends.docs.flatMap((friend) => [doc(db, `users/${friend.id}/friends/${uid}`), friend.ref]),
    ...[...blocked.docs, ...sent.docs, ...received.docs].map((found) => found.ref),
  ];
  for (let i = 0; i < refs.length; i += BATCH_LIMIT) {
    const batch = writeBatch(db);
    refs.slice(i, i + BATCH_LIMIT).forEach((ref) => batch.delete(ref));
    await batch.commit();
  }
  // Last: the profile is what makes a student findable.
  await deleteDoc(doc(db, `users/${uid}`));
}
