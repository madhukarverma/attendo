package com.attendo.core.social

import android.app.Activity
import android.content.Context
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.attendo.core.data.AttendoData
import com.attendo.core.data.csv.CsvTable
import com.attendo.core.model.AppException
import com.attendo.core.model.AttendanceSummary
import com.attendo.core.model.CourseCatalog
import com.attendo.core.model.ErrorCode
import com.attendo.core.model.Grades
import com.attendo.core.model.StudentReport
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.gms.tasks.Task
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.QuerySnapshot
import com.google.firebase.firestore.Source
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File

/**
 * Friends, LeetCode-style, on Firebase (free Spark plan): sign in with Google, find classmates by
 * name or friend code, send a request the other student approves, then see each other's friends
 * and (if shared) attendance. Attendance sharing is a toggle; grades are private unless the student
 * turns sharing on. Students agree to the Friends rules first, and can block or report each other.
 *
 * Firestore layout (enforced by `firebase/firestore.rules`):
 * - `users/{uid}`: name, searchName, code, programme, updatedAt — readable by signed-in students
 * - `users/{uid}/friends/{friendUid}`: name, since — readable by the owner and the owner's friends
 * - `users/{uid}/shared/attendance|grades` — readable by the owner and the owner's friends;
 *   the document only exists while that sharing switch is on
 * - `users/{uid}/blocked/{otherUid}`: since — private to the owner; the other student can't open
 *   the owner's profile or send them a request
 * - `requests/{from}_{to}`: pending friend requests, readable by the two students involved
 * - `reports/{reporter}_{reported}`: reports for the developer to review (docs/REPORTS.md)
 */
class SocialService(
    context: Context,
    private val project: FirebaseProject,
    private val scope: CoroutineScope,
    private val data: AttendoData,
    private val programme: String,
) {
    private val app = context.applicationContext
    private val config: FirebaseConfig? = project.config
    private val auth: FirebaseAuth? get() = project.auth
    private val db: FirebaseFirestore? get() = project.db

    /** Local sharing switches and agreeing to the rules (kept outside the backed-up CSV folder). */
    private val prefs = CsvTable(File(app.filesDir, "social/prefs.csv"), listOf("key", "value"))

    private val _state = MutableStateFlow(SocialState(configured = config?.isComplete == true))
    val state: StateFlow<SocialState> = _state.asStateFlow()

    private var listeners: Job? = null
    private var lastPublished: Map<String, Any?> = emptyMap()

    /** Held while publishing shared documents, and while deleting the account (so nothing is re-published). */
    private val publishLock = Mutex()
    @Volatile private var deleting = false

    init {
        scope.launch {
            val saved = withContext(Dispatchers.IO) {
                runCatching { prefs.read().associate { it["key"].orEmpty() to it["value"].orEmpty() } }.getOrDefault(emptyMap())
            }
            _state.update {
                it.copy(
                    shareAttendance = saved["share_attendance"] != "false",
                    shareGrades = saved["share_grades"] == "true",
                    rulesAccepted = saved["rules_accepted"] == "true",
                )
            }
            val user = runCatching { auth?.currentUser }.getOrNull()
            if (user != null) runCatching { resume(user) }.onFailure(::fail)
            _state.update { it.copy(loaded = true) }
            publishOnChanges()
        }
    }

    // ---- Sign-in -------------------------------------------------------------------------------

    /**
     * Shows Google's account picker (Credential Manager) and signs in to Firebase with it. Call it
     * once the student has agreed to the Friends rules: signing in publishes their name.
     */
    suspend fun signIn(activity: Activity) {
        val firebaseAuth = auth ?: return fail(AppException(ErrorCode.FRIENDS_NOT_SET_UP))
        working("Signing in…")
        runCatching {
            val google = googleAccount(activity) ?: throw AppException(ErrorCode.FRIENDS_NOT_SET_UP)
            val user = firebaseAuth.signInWithCredential(GoogleAuthProvider.getCredential(google.idToken, null)).await().user
                ?: throw AppException(ErrorCode.FRIENDS_SIGN_IN_FAILED, "Firebase returned no account")
            setRulesAccepted(true)
            onSignedIn(user.uid, google.displayName, create = true)
        }.onSuccess { done("Signed in. Find classmates by name or friend code.") }.onFailure(::fail)
    }

    /** For students who signed in before there were rules to agree to. */
    fun acceptRules() {
        scope.launch {
            setRulesAccepted(true)
            // Sends what was held back until now: the profile here, shared data in publishOnChanges.
            runCatching { auth?.currentUser?.let { resume(it) } }.onFailure(::fail)
        }
    }

    private suspend fun setRulesAccepted(accepted: Boolean) {
        _state.update { it.copy(rulesAccepted = accepted) }
        savePrefs()
    }

    /** The Google account picked in Google's account picker, or null when the build has no Firebase settings. */
    private suspend fun googleAccount(activity: Activity): GoogleIdTokenCredential? {
        val cfg = config?.takeIf { it.isComplete } ?: return null
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(GetSignInWithGoogleOption.Builder(cfg.webClientId).build())
            .build()
        val credential = CredentialManager.create(activity).getCredential(activity, request).credential
        if (credential !is CustomCredential || credential.type != GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
            throw AppException(ErrorCode.FRIENDS_SIGN_IN_FAILED, "Google didn't return an account")
        }
        return GoogleIdTokenCredential.createFrom(credential.data)
    }

    fun signOut(activity: Activity) {
        scope.launch {
            signOutNow("Signed out. What you shared stays visible to friends until you sign in and turn it off.", activity)
        }
    }

    private suspend fun signOutNow(message: String, context: Context = app, isError: Boolean = false) {
        listeners?.cancel()
        runCatching { auth?.signOut() }
        runCatching { CredentialManager.create(context).clearCredentialState(ClearCredentialStateRequest()) }
        lastPublished = emptyMap()
        _state.update {
            it.copy(me = null, friends = emptyList(), incoming = emptyList(), outgoing = emptyList(), blocked = emptyList(),
                busy = false, message = message, isError = isError)
        }
        // Whoever signs in next agrees for themselves.
        setRulesAccepted(false)
    }

    /**
     * Deletes the student's account: what they share, both sides of every friendship, who they
     * blocked, pending requests, the public profile and finally the Firebase sign-in account itself.
     * Reports stay until the developer has reviewed them (docs/REPORTS.md).
     * Google's account picker comes first: Firebase only deletes an account that signed in within
     * the last few minutes, and finding that out after the data is gone would leave half an account.
     * Nothing on the phone is touched; signing in again later creates a new, empty account.
     * The web page does the same (firebase/hosting/public/delete-account/), so change both together.
     */
    fun deleteAccount(activity: Activity) {
        val me = _state.value.me ?: return
        val store = db ?: return
        val user = auth?.currentUser ?: return fail(AppException(ErrorCode.FRIENDS_SIGN_IN_FIRST))
        if (_state.value.busy) return
        working("Confirm with Google that it's you…")
        scope.launch {
            runCatching {
                val google = googleAccount(activity) ?: throw AppException(ErrorCode.FRIENDS_NOT_SET_UP)
                user.reauthenticate(GoogleAuthProvider.getCredential(google.idToken, null)).await()
            }.onFailure { e ->
                if (e is GetCredentialCancellationException) done("Nothing was deleted.") else fail(e)
                return@launch
            }

            deleting = true
            listeners?.cancel()
            working("Deleting your account…")
            publishLock.withLock { runCatching { deleteFriendsData(store, me.uid) } }.onFailure { e ->
                deleting = false
                listen(me.uid)
                fail(e)
                return@launch
            }
            // Signed out even if this last step fails, so nothing is published again.
            runCatching { user.delete().await() }
                .onSuccess { signOutNow("Your account is deleted. Nothing on this phone was changed.", activity) }
                .onFailure { e ->
                    val reason = e.message ?: e.javaClass.simpleName
                    signOutNow(ErrorCode.FRIENDS_ACCOUNT_LEFT.message(reason), activity, isError = true)
                }
            deleting = false
        }
    }

    /** Everything the server holds about [uid]. Reads skip the phone's cache, which may be out of date. */
    private suspend fun deleteFriendsData(store: FirebaseFirestore, uid: String) {
        val mine = store.collection(USERS).document(uid)
        val friendIds = mine.collection(FRIENDS).get(Source.SERVER).await().documents.map { it.id }
        val blocked = mine.collection(BLOCKED).get(Source.SERVER).await().documents
        val requests = store.collection(REQUESTS).whereEqualTo("from", uid).get(Source.SERVER).await().documents +
            store.collection(REQUESTS).whereEqualTo("to", uid).get(Source.SERVER).await().documents
        val refs = buildList {
            add(mine.collection(SHARED).document(ATTENDANCE))
            add(mine.collection(SHARED).document(GRADES_DOC))
            friendIds.forEach { id ->
                add(store.collection(USERS).document(id).collection(FRIENDS).document(uid))
                add(mine.collection(FRIENDS).document(id))
            }
            blocked.forEach { add(it.reference) }
            requests.forEach { add(it.reference) }
        }
        refs.chunked(BATCH_LIMIT).forEach { chunk ->
            val batch = store.batch()
            chunk.forEach { batch.delete(it) }
            batch.commit().await()
        }
        // Last: the profile is what makes a student findable.
        mine.delete().await()
    }

    /**
     * Picks up the sign-in from an earlier run. The account may have been deleted since, on the web
     * page or another phone, and this phone's sign-in can work for up to an hour after that. So the
     * profile is only refreshed here, never created: that would bring the account back.
     */
    private suspend fun resume(user: FirebaseUser) {
        // Offline this can't be checked; the refresh below then waits for a connection.
        val refused = runCatching { user.reload().await() }.exceptionOrNull() as? FirebaseAuthInvalidUserException
        if (refused?.errorCode == ACCOUNT_DISABLED) return signOutNow(ErrorCode.FRIENDS_SUSPENDED.message(), isError = true)
        if (refused != null) return signOutNow(ACCOUNT_GONE)
        try {
            onSignedIn(user.uid, user.displayName, create = false)
        } catch (e: FirebaseFirestoreException) {
            if (e.code != FirebaseFirestoreException.Code.NOT_FOUND) throw e
            signOutNow(ACCOUNT_GONE)
        }
    }

    /**
     * Refreshes the student's public profile ([create]s it after signing in), then follows friends and
     * requests. Until they've agreed to the Friends rules, the server keeps the profile it has.
     */
    private suspend fun onSignedIn(uid: String, googleName: String?, create: Boolean) {
        val store = db ?: return
        val settings = data.settings.settings.filterNotNull().let { flow -> runCatching { flowFirst(flow) }.getOrNull() }
        val name = settings?.userName?.takeIf { it.isNotBlank() } ?: googleName?.takeIf { it.isNotBlank() } ?: "Student"
        val me = StudentProfile(uid, name.trim().take(MAX_NAME), friendCode(uid), programme)
        val profile = store.collection(USERS).document(uid)
        if (_state.value.rulesAccepted) {
            (if (create) profile.set(profileMap(me)) else profile.update(profileMap(me))).await()
        }
        _state.update { it.copy(me = me) }
        listen(uid)
    }

    private fun profileMap(p: StudentProfile): Map<String, Any> = mapOf(
        "name" to p.name,
        "searchName" to p.name.lowercase(),
        "code" to p.code,
        "programme" to p.programme.take(MAX_NAME),
        "updatedAt" to FieldValue.serverTimestamp(),
    )

    private fun listen(uid: String) {
        val store = db ?: return
        listeners?.cancel()
        listeners = scope.launch {
            launch {
                store.collection(USERS).document(uid).snapshots()
                    .catch { stopped(it) }
                    .collect { if (!it.exists() && !it.metadata.isFromCache) accountGone() }
            }
            launch {
                store.collection(USERS).document(uid).collection(FRIENDS).snapshots()
                    .catch { stopped(it) }
                    .collect { snap ->
                        _state.update { s -> s.copy(friends = snap.documents.map { it.toFriend() }.sortedBy { it.name.lowercase() }) }
                    }
            }
            launch {
                store.collection(USERS).document(uid).collection(BLOCKED).snapshots()
                    .catch { stopped(it) }
                    .collectLatest { snap ->
                        val uids = snap.documents.map { it.id }
                        // At once, then again with their names, which only the server has.
                        _state.update { s -> s.copy(blocked = uids.map { id -> s.blocked.find { it.uid == id } ?: unnamed(id) }) }
                        val named = blockedProfiles(uids)
                        _state.update { s -> s.copy(blocked = named) }
                    }
            }
            launch {
                store.collection(REQUESTS).whereEqualTo("to", uid).snapshots()
                    .catch { stopped(it) }
                    .collect { snap -> _state.update { s -> s.copy(incoming = snap.documents.mapNotNull { it.toRequest() }) } }
            }
            launch {
                store.collection(REQUESTS).whereEqualTo("from", uid).snapshots()
                    .catch { stopped(it) }
                    .collect { snap -> _state.update { s -> s.copy(outgoing = snap.documents.mapNotNull { it.toRequest() }) } }
            }
        }
    }

    /** A listener ended with an error. Firebase signs out by itself when the account no longer exists. */
    private fun stopped(e: Throwable) {
        if (auth?.currentUser == null) accountGone() else fail(e)
    }

    /** Deleted on the web page or another phone while this one was signed in. */
    private fun accountGone() {
        scope.launch { signOutNow(ACCOUNT_GONE) }
    }

    // ---- Search and requests -------------------------------------------------------------------

    /** Students whose name starts with [query], or whose friend code is [query]. */
    suspend fun search(query: String): List<StudentProfile> {
        val store = db ?: return emptyList()
        val me = _state.value.me ?: return emptyList()
        val q = query.trim().take(MAX_NAME)
        if (q.length < 2) return emptyList()
        return runCatching {
            val byName = store.collection(USERS).orderBy("searchName").startAt(q.lowercase()).endAt(q.lowercase() + "")
                .limit(SEARCH_LIMIT).get().await().documents
            val byCode = if (q.length in 4..8 && q.all(Char::isLetterOrDigit)) {
                store.collection(USERS).whereEqualTo("code", q.uppercase()).limit(5).get().await().documents
                    // A profile can only claim the code of its own account (the rules check this too).
                    .filter { friendCode(it.id) == q.uppercase() }
            } else {
                emptyList()
            }
            val found = (byCode + byName).mapNotNull { it.toProfile() }.distinctBy { it.uid }
                .filter { it.uid != me.uid && !_state.value.isBlocked(it.uid) }
            withoutBlockers(found)
        }.onFailure(::fail).getOrDefault(emptyList())
    }

    /**
     * Leaves out students who blocked me. The rules can't filter a search, but they do refuse to open
     * the profile of someone who blocked you, so that is tried for each result. Friends are skipped:
     * blocking ends a friendship.
     */
    private suspend fun withoutBlockers(found: List<StudentProfile>): List<StudentProfile> = coroutineScope {
        found.map { student -> async { student.takeIf { _state.value.isFriend(it.uid) || !hasBlockedMe(it.uid) } } }
            .awaitAll().filterNotNull()
    }

    private suspend fun hasBlockedMe(uid: String): Boolean =
        runCatching { db!!.collection(USERS).document(uid).get().await() }.exceptionOrNull().isRefusal()

    fun sendRequest(to: StudentProfile) = action("Sending request…", "Request sent to ${to.name}.") {
        val me = requireMe()
        // They already asked us: accepting is the same as asking back.
        _state.value.requestFrom(to.uid)?.let { return@action acceptNow(it) }
        val request = mapOf(
            "from" to me.uid,
            "to" to to.uid,
            "fromName" to me.name,
            "fromCode" to me.code,
            "toName" to to.name.take(MAX_NAME),
            "createdAt" to FieldValue.serverTimestamp(),
        )
        try {
            db!!.collection(REQUESTS).document("${me.uid}_${to.uid}").set(request).await()
        } catch (e: FirebaseFirestoreException) {
            throw if (e.isRefusal() && hasBlockedMe(to.uid)) AppException(ErrorCode.FRIENDS_STUDENT_HIDDEN) else e
        }
    }

    fun accept(request: FriendRequest) = action("Accepting…", "You and ${request.fromName} are now friends.") { acceptNow(request) }

    private suspend fun acceptNow(request: FriendRequest) {
        val me = requireMe()
        val store = db!!
        val batch = store.batch()
        val since = FieldValue.serverTimestamp()
        batch.set(store.collection(USERS).document(me.uid).collection(FRIENDS).document(request.from), mapOf("name" to request.fromName, "since" to since))
        batch.set(store.collection(USERS).document(request.from).collection(FRIENDS).document(me.uid), mapOf("name" to me.name, "since" to since))
        batch.delete(store.collection(REQUESTS).document("${request.from}_${me.uid}"))
        batch.commit().await()
    }

    fun decline(request: FriendRequest) = action("Declining…", null) {
        db!!.collection(REQUESTS).document("${request.from}_${request.to}").delete().await()
    }

    fun cancel(request: FriendRequest) = action("Cancelling…", null) {
        db!!.collection(REQUESTS).document("${request.from}_${request.to}").delete().await()
    }

    fun unfriend(friend: StudentProfile) = action("Removing…", "Removed ${friend.name} from your friends.") {
        val me = requireMe()
        val store = db!!
        val batch = store.batch()
        batch.delete(store.collection(USERS).document(me.uid).collection(FRIENDS).document(friend.uid))
        batch.delete(store.collection(USERS).document(friend.uid).collection(FRIENDS).document(me.uid))
        batch.commit().await()
    }

    // ---- Blocking and reporting ----------------------------------------------------------------

    /**
     * Ends any friendship, removes requests in both directions, and stops the other student from
     * opening my profile or sending requests. They aren't told.
     */
    fun block(student: StudentProfile) = action("Blocking…", null) {
        delivered { blockNow(student.uid).await() }
    }

    fun unblock(student: StudentProfile) = action("Unblocking…", "Unblocked ${student.name}.") {
        val me = requireMe()
        delivered { db!!.collection(USERS).document(me.uid).collection(BLOCKED).document(student.uid).delete().await() }
    }

    /**
     * One batch, so there's never a block with the friendship still in place. It deletes whatever
     * could be between the two without looking first: this phone may not know about a request yet.
     */
    private fun blockNow(uid: String): Task<Void> {
        val me = requireMe()
        val store = db!!
        val batch = store.batch()
        batch.set(store.collection(USERS).document(me.uid).collection(BLOCKED).document(uid), mapOf("since" to FieldValue.serverTimestamp()))
        batch.delete(store.collection(USERS).document(me.uid).collection(FRIENDS).document(uid))
        batch.delete(store.collection(USERS).document(uid).collection(FRIENDS).document(me.uid))
        batch.delete(store.collection(REQUESTS).document("${me.uid}_$uid"))
        batch.delete(store.collection(REQUESTS).document("${uid}_${me.uid}"))
        return batch.commit()
    }

    /**
     * Sends [report] to the developer, and blocks the student too if [alsoBlock]. The block doesn't
     * depend on the report: it stays even when the report is refused. True when the server has it,
     * false when it's saved on the phone and goes out with the next connection.
     */
    suspend fun report(report: StudentReport, alsoBlock: Boolean): Result<Boolean> = readable {
        val me = requireMe()
        val store = db ?: throw AppException(ErrorCode.FRIENDS_NOT_SET_UP)
        val document = store.collection(REPORTS).document("${me.uid}_${report.uid}")
        val blocking = if (alsoBlock) blockNow(report.uid) else null
        val sending = document.set(
            mapOf(
                "reporter" to me.uid,
                "reported" to report.uid,
                "name" to report.name.take(MAX_NAME),
                "reason" to report.reason.key,
                "details" to report.details.trim().take(StudentReport.MAX_DETAILS),
                "createdAt" to FieldValue.serverTimestamp(),
            ),
        )
        delivered {
            blocking?.await()
            try {
                sending.await()
            } catch (e: FirebaseFirestoreException) {
                throw if (e.isRefusal()) whyRefused(document, report.uid) ?: e else e
            }
        }
    }

    /**
     * The rules take one report per pair of students, about someone who still has a profile. Null when
     * it's neither of those (the published rules are out of date).
     */
    private suspend fun whyRefused(report: DocumentReference, uid: String): AppException? {
        suspend fun exists(document: DocumentReference) = runCatching { document.get(Source.SERVER).await().exists() }.getOrNull()
        return when {
            exists(report) == true -> AppException(ErrorCode.FRIENDS_ALREADY_REPORTED)
            exists(db!!.collection(USERS).document(uid)) == false -> AppException(ErrorCode.FRIENDS_STUDENT_GONE)
            else -> null
        }
    }

    /**
     * Waits for the server to confirm a write. Offline, Firestore keeps the write and sends it later,
     * even after a restart, so after a few seconds this gives up waiting and returns false.
     */
    private suspend fun delivered(write: suspend () -> Unit): Boolean =
        withTimeoutOrNull(WRITE_TIMEOUT_MS) { write(); true } ?: false

    /** Current names for the students I blocked. Someone who blocked me too can't be looked up. */
    private suspend fun blockedProfiles(uids: List<String>): List<StudentProfile> = coroutineScope {
        uids.map { uid ->
            async {
                runCatching { db!!.collection(USERS).document(uid).get().await() }
                    .fold({ it.toProfile() ?: StudentProfile(uid, "Deleted account", friendCode(uid)) }, { unnamed(uid) })
            }
        }.awaitAll().sortedBy { it.name.lowercase() }
    }

    private fun unnamed(uid: String) = StudentProfile(uid, "Blocked student", friendCode(uid))

    /** Another student's page: profile, and (when you're friends) their friends and what they share. */
    suspend fun loadStudent(uid: String): Result<FriendView> = readable {
        val store = db ?: throw AppException(ErrorCode.FRIENDS_NOT_SET_UP)
        requireMe()
        val user = try {
            store.collection(USERS).document(uid).get().await()
        } catch (e: FirebaseFirestoreException) {
            throw if (e.isRefusal()) AppException(ErrorCode.FRIENDS_STUDENT_HIDDEN) else e
        }
        val profile = user.toProfile() ?: throw AppException(ErrorCode.FRIENDS_STUDENT_GONE)
        val isFriend = _state.value.isFriend(uid)
        if (!isFriend) return@readable FriendView(profile, false, null, null, emptyList())
        val shared = store.collection(USERS).document(uid).collection(SHARED)
        FriendView(
            profile = profile,
            isFriend = true,
            attendance = shared.document(ATTENDANCE).get().await().toAttendance(),
            grades = shared.document(GRADES_DOC).get().await().toGrades(),
            friends = store.collection(USERS).document(uid).collection(FRIENDS).get().await().documents.map { it.toFriend() }
                .sortedBy { it.name.lowercase() },
        )
    }

    // ---- Sharing -------------------------------------------------------------------------------

    fun setShareAttendance(enabled: Boolean) {
        _state.update { it.copy(shareAttendance = enabled) }
        scope.launch { savePrefs(); publishNow() }
    }

    fun setShareGrades(enabled: Boolean) {
        _state.update { it.copy(shareGrades = enabled) }
        scope.launch { savePrefs(); publishNow() }
    }

    /** Keeps the shared documents in step with the phone's data a few seconds after changes. */
    @OptIn(FlowPreview::class)
    private fun publishOnChanges() {
        scope.launch {
            combine(
                data.subjects.subjects,
                data.attendance.records,
                data.grades.assessments,
                _state.map { listOf(it.me?.uid, it.shareAttendance, it.shareGrades, it.rulesAccepted) }.distinctUntilChanged(),
            ) { _, _, _, _ -> Unit }
                .debounce(PUBLISH_DELAY_MS)
                .collect { publishNow() }
        }
    }

    private suspend fun publishNow() {
        publishLock.withLock { if (!deleting) publishLocked() }
    }

    private suspend fun publishLocked() {
        val s = _state.value
        val me = s.me ?: return
        val store = db ?: return
        if (!s.rulesAccepted) return
        runCatching {
            val subjects = flowFirst(data.subjects.subjects)
            val records = flowFirst(data.attendance.records)
            val marks = flowFirst(data.grades.assessments)
            val shared = store.collection(USERS).document(me.uid).collection(SHARED)

            val attendance: Map<String, Any>? = if (!s.shareAttendance) {
                null
            } else {
                val summaries = subjects.map { AttendanceSummary.from(it, records) }
                val held = summaries.sumOf { it.held }
                mapOf(
                    "overall" to (if (held == 0) -1.0 else summaries.sumOf { it.present } * 100.0 / held),
                    "subjects" to summaries.take(MAX_SUBJECTS).map {
                        mapOf(
                            "code" to it.subject.code.take(12),
                            "name" to CourseCatalog.shortName(it.subject).take(MAX_NAME),
                            "present" to it.present,
                            "held" to it.held,
                            "percent" to it.percent,
                            "target" to it.subject.targetPercent,
                        )
                    },
                )
            }
            val grades: Map<String, Any>? = if (!s.shareGrades) {
                null
            } else {
                val bySubject = Grades.bySubject(subjects, marks).filter { it.percent != null }
                mapOf(
                    "overall" to (Grades.overall(bySubject) ?: -1.0),
                    "subjects" to bySubject.take(MAX_SUBJECTS).map {
                        mapOf(
                            "code" to it.subject.code.take(12),
                            "name" to CourseCatalog.shortName(it.subject).take(MAX_NAME),
                            "percent" to (it.percent ?: 0.0),
                            "grade" to it.grade.orEmpty(),
                            "assessments" to it.assessments.size,
                        )
                    },
                )
            }
            val payload = mapOf("uid" to me.uid, ATTENDANCE to attendance, GRADES_DOC to grades)
            if (payload == lastPublished) return@runCatching
            if (attendance == null) shared.document(ATTENDANCE).delete().await()
            else shared.document(ATTENDANCE).set(attendance + ("updatedAt" to FieldValue.serverTimestamp())).await()
            if (grades == null) shared.document(GRADES_DOC).delete().await()
            else shared.document(GRADES_DOC).set(grades + ("updatedAt" to FieldValue.serverTimestamp())).await()
            lastPublished = payload
        }.onFailure { if (it !is FirebaseNetworkException) fail(it) }
    }

    private suspend fun savePrefs() = withContext(Dispatchers.IO) {
        val s = _state.value
        runCatching {
            prefs.write(
                listOf(
                    mapOf("key" to "share_attendance", "value" to s.shareAttendance.toString()),
                    mapOf("key" to "share_grades", "value" to s.shareGrades.toString()),
                    mapOf("key" to "rules_accepted", "value" to s.rulesAccepted.toString()),
                ),
            )
        }
    }

    // ---- Plumbing ------------------------------------------------------------------------------

    private fun requireMe(): StudentProfile = _state.value.me ?: throw AppException(ErrorCode.FRIENDS_SIGN_IN_FIRST)

    private fun action(working: String, success: String?, block: suspend () -> Unit) {
        scope.launch {
            working(working)
            runCatching { block() }.onSuccess { done(success) }.onFailure(::fail)
        }
    }

    private fun working(message: String) = _state.update { it.copy(busy = true, message = message, isError = false) }

    private fun done(message: String?) = _state.update { it.copy(busy = false, message = message, isError = false) }

    private fun fail(e: Throwable) = _state.update { it.copy(busy = false, message = describe(e), isError = true) }

    /** Runs [block]; a failure carries the message to show, code included. */
    private inline fun <T> readable(block: () -> T): Result<T> =
        runCatching(block).recoverCatching { e -> throw if (e is CancellationException || e is AppException) e else Exception(describe(e), e) }

    private fun Throwable?.isRefusal() = (this as? FirebaseFirestoreException)?.code == FirebaseFirestoreException.Code.PERMISSION_DENIED

    /** A message with its code (docs/ERROR_CODES.md); cancelling isn't an error, so it has none. */
    private fun describe(e: Throwable): String = when (e) {
        is GetCredentialCancellationException -> "Sign-in cancelled."
        is NoCredentialException -> ErrorCode.FRIENDS_NO_ACCOUNT.message()
        is GetCredentialException -> ErrorCode.FRIENDS_SIGN_IN_FAILED.message(e.message ?: e.type)
        is FirebaseNetworkException -> ErrorCode.FRIENDS_OFFLINE.message()
        is FirebaseFirestoreException -> when (e.code) {
            FirebaseFirestoreException.Code.PERMISSION_DENIED -> ErrorCode.FRIENDS_NOT_ALLOWED.message()
            FirebaseFirestoreException.Code.UNAVAILABLE -> ErrorCode.FRIENDS_UNAVAILABLE.message()
            else -> ErrorCode.FRIENDS_UNEXPECTED.message(e.code.name.lowercase().replace('_', ' '))
        }
        is FirebaseAuthException -> when (e.errorCode) {
            // The second one: the account picked has never been used with Attendo.
            "ERROR_USER_MISMATCH", "ERROR_USER_NOT_FOUND" -> ErrorCode.FRIENDS_WRONG_ACCOUNT.message()
            ACCOUNT_DISABLED -> ErrorCode.FRIENDS_SUSPENDED.message()
            else -> ErrorCode.FRIENDS_SIGN_IN_FAILED.message(e.message ?: e.errorCode)
        }
        is AppException -> e.message.orEmpty()
        else -> ErrorCode.FRIENDS_UNEXPECTED.message(e.message ?: e.javaClass.simpleName)
    }

    private fun DocumentSnapshot.toProfile(): StudentProfile? {
        val name = getString("name") ?: return null
        // The code always comes from the account id, never from what the document claims.
        return StudentProfile(id, name, friendCode(id), getString("programme").orEmpty())
    }

    private fun DocumentSnapshot.toFriend() = StudentProfile(id, getString("name") ?: "Friend", friendCode(id))

    private fun DocumentSnapshot.toRequest(): FriendRequest? {
        val from = getString("from") ?: return null
        val to = getString("to") ?: return null
        return FriendRequest(from, to, getString("fromName") ?: "Student", friendCode(from), getString("toName") ?: "Student")
    }

    @Suppress("UNCHECKED_CAST")
    private fun DocumentSnapshot.subjectMaps(): List<Map<String, Any?>> =
        (get("subjects") as? List<*>)?.filterIsInstance<Map<String, Any?>>().orEmpty()

    private fun DocumentSnapshot.toAttendance(): SharedAttendance? {
        if (!exists()) return null
        return SharedAttendance(
            overall = getDouble("overall")?.takeIf { it >= 0 },
            subjects = subjectMaps().map {
                SharedSubject(
                    code = it["code"] as? String ?: "",
                    name = it["name"] as? String ?: "",
                    present = (it["present"] as? Number)?.toInt() ?: 0,
                    held = (it["held"] as? Number)?.toInt() ?: 0,
                    percent = (it["percent"] as? Number)?.toDouble() ?: 0.0,
                    target = (it["target"] as? Number)?.toInt() ?: 75,
                )
            },
            updatedAt = getTimestamp("updatedAt")?.toDate()?.time ?: 0L,
        )
    }

    private fun DocumentSnapshot.toGrades(): SharedGrades? {
        if (!exists()) return null
        return SharedGrades(
            overall = getDouble("overall")?.takeIf { it >= 0 },
            subjects = subjectMaps().map {
                SharedGradeSubject(
                    code = it["code"] as? String ?: "",
                    name = it["name"] as? String ?: "",
                    percent = (it["percent"] as? Number)?.toDouble() ?: 0.0,
                    grade = it["grade"] as? String ?: "",
                    assessments = (it["assessments"] as? Number)?.toInt() ?: 0,
                )
            },
            updatedAt = getTimestamp("updatedAt")?.toDate()?.time ?: 0L,
        )
    }

    private companion object {
        const val USERS = "users"
        const val FRIENDS = "friends"
        const val SHARED = "shared"
        const val BLOCKED = "blocked"
        const val REQUESTS = "requests"
        const val REPORTS = "reports"
        const val ATTENDANCE = "attendance"
        const val GRADES_DOC = "grades"
        const val MAX_NAME = 40
        const val MAX_SUBJECTS = 20
        const val SEARCH_LIMIT = 20L
        const val PUBLISH_DELAY_MS = 3_000L
        const val WRITE_TIMEOUT_MS = 8_000L

        /** Firebase's code for an account switched off in the console (docs/REPORTS.md). */
        const val ACCOUNT_DISABLED = "ERROR_USER_DISABLED"
        const val ACCOUNT_GONE = "You're signed out. This account was deleted or needs a new sign-in."

        /** Firestore allows 500 writes per batch. */
        const val BATCH_LIMIT = 400
    }
}

private suspend fun <T> flowFirst(flow: Flow<T>): T = flow.first()

/** Includes metadata changes, which tell when a missing document is missing on the server too. */
private fun DocumentReference.snapshots(): Flow<DocumentSnapshot> = callbackFlow {
    val registration = addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
        if (error != null) close(error) else if (snapshot != null) trySend(snapshot)
    }
    awaitClose { registration.remove() }
}

private fun Query.snapshots(): Flow<QuerySnapshot> = callbackFlow {
    val registration = addSnapshotListener { snapshot, error ->
        if (error != null) close(error) else if (snapshot != null) trySend(snapshot)
    }
    awaitClose { registration.remove() }
}
