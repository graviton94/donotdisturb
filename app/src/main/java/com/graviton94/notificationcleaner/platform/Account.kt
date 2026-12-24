package com.graviton94.notificationcleaner.platform

import android.app.Activity
import android.content.Context
import android.util.Log
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.playintegrity.PlayIntegrityAppCheckProviderFactory
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.functions.FirebaseFunctions
import com.graviton94.notificationcleaner.BuildConfig
import com.kakao.sdk.auth.model.OAuthToken
import com.kakao.sdk.common.KakaoSdk
import com.kakao.sdk.user.UserApiClient
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.tasks.await
import org.json.JSONObject
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Sign-in and cloud save (21 platform §4). The game is fully playable as a guest; signing in only adds a
 * backup of the save in Firestore `users/{uid}` and moves progress between phones.
 *
 * - Google: Credential Manager → ID token → Firebase Auth.
 * - Kakao: Kakao SDK access token → Cloud Function `login` checks it with Kakao and returns a Firebase custom token
 *   (uid `kakao:<id>`; functions/main.py).
 * - Delete account: Cloud Function `deleteAccount` removes `users/{uid}` and the Firebase user (Play policy: in-app deletion).
 *
 * Everything is off (enabled = false) in builds without google-services.json.
 */
class Account(private val context: Context) {
    val enabled: Boolean = BuildConfig.FIREBASE && FirebaseApp.getApps(context).isNotEmpty()
    val kakaoEnabled: Boolean = enabled && BuildConfig.KAKAO_KEY.isNotBlank()
    private val auth get() = FirebaseAuth.getInstance()
    private val db get() = FirebaseFirestore.getInstance()
    private val functions get() = FirebaseFunctions.getInstance(REGION)

    // Built in with DND_APP_CHECK=true once the app is registered in the console; test APKs do not come from Play and cannot pass.
    init {
        if (enabled && BuildConfig.APP_CHECK && !BuildConfig.DEBUG) runCatching {
            FirebaseAppCheck.getInstance().installAppCheckProviderFactory(PlayIntegrityAppCheckProviderFactory.getInstance())
        }
    }
    init { if (kakaoEnabled) runCatching { KakaoSdk.init(context, BuildConfig.KAKAO_KEY) } }

    /** {enabled, kakao, signedIn, provider, name} for the page. */
    fun status(): JSONObject {
        val u = if (enabled) auth.currentUser else null
        val provider = when {
            u == null -> null
            u.uid.startsWith("kakao:") -> "kakao"
            u.providerData.any { it.providerId == "google.com" } -> "google"
            else -> "other"
        }
        return JSONObject().put("enabled", enabled).put("kakao", kakaoEnabled).put("google", enabled && webClientId() != null)
            .put("signedIn", u != null).put("provider", provider ?: JSONObject.NULL)
            .put("name", u?.displayName ?: JSONObject.NULL)
    }

    val uid: String? get() = if (enabled) auth.currentUser?.uid else null

    private fun webClientId(): String? {
        val id = context.resources.getIdentifier("default_web_client_id", "string", context.packageName)
        return if (id == 0) null else context.getString(id).takeIf { it.isNotBlank() }
    }

    suspend fun signInGoogle(activity: Activity) {
        val clientId = webClientId() ?: throw IllegalStateException("no web client id")
        val request = GetCredentialRequest.Builder().addCredentialOption(GetSignInWithGoogleOption.Builder(clientId).build()).build()
        val res = CredentialManager.create(activity).getCredential(activity, request)
        val c = res.credential
        if (c !is CustomCredential || c.type != GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) throw IllegalStateException("unexpected credential")
        val idToken = GoogleIdTokenCredential.createFrom(c.data).idToken
        auth.signInWithCredential(GoogleAuthProvider.getCredential(idToken, null)).await()
    }

    /** Python functions start cold in several seconds: wake `login` while the title is up, so the tap feels instant. */
    fun warmUp() {
        if (!kakaoEnabled || auth.currentUser != null) return
        functions.getHttpsCallable("login").call(mapOf("provider" to "warm")).addOnFailureListener { }
    }

    suspend fun signInKakao(activity: Activity) {
        val token = kakaoToken(activity)
        val res = functions.getHttpsCallable("login").apply { setTimeout(25, java.util.concurrent.TimeUnit.SECONDS) }
            .call(mapOf("provider" to "kakao", "token" to token.accessToken)).await()
        val custom = (res.getData() as? Map<*, *>)?.get("token") as? String ?: throw IllegalStateException("no custom token")
        auth.signInWithCustomToken(custom).await()
    }

    private suspend fun kakaoToken(activity: Activity): OAuthToken = suspendCancellableCoroutine { cont ->
        val api = UserApiClient.instance
        val done: (OAuthToken?, Throwable?) -> Unit = { t, e -> if (t != null) cont.resume(t) else cont.resumeWithException(e ?: IllegalStateException("kakao login failed")) }
        if (api.isKakaoTalkLoginAvailable(activity)) {
            api.loginWithKakaoTalk(activity) { t, e ->
                // no account in KakaoTalk or the user backed out of the talk app: fall back to the web login once
                if (t == null && e != null && !(e is com.kakao.sdk.common.model.ClientError && e.reason == com.kakao.sdk.common.model.ClientErrorCause.Cancelled)) api.loginWithKakaoAccount(activity, callback = done)
                else done(t, e)
            }
        } else api.loginWithKakaoAccount(activity, callback = done)
    }

    fun signOut() {
        if (!enabled) return
        val wasKakao = auth.currentUser?.uid?.startsWith("kakao:") == true
        auth.signOut()
        if (wasKakao && kakaoEnabled) UserApiClient.instance.logout { }
    }

    /** Server side first (save + Firebase user), then the local sign-out. The game on this phone stays as a guest. */
    suspend fun deleteAccount() {
        val wasKakao = auth.currentUser?.uid?.startsWith("kakao:") == true
        functions.getHttpsCallable("deleteAccount").call().await()
        auth.signOut()
        if (wasKakao && kakaoEnabled) UserApiClient.instance.unlink { }
    }

    // ---- profile, friends and notes (functions/social.py): the phone never touches those documents itself

    /** One request, one answer: this player's whole view. [args] holds only the fields the server's door knows. */
    suspend fun social(args: Map<String, String>): JSONObject = answer("social", args)

    suspend fun sendFeedback(kind: String, text: String, level: Int, version: String): JSONObject =
        answer("sendFeedback", mapOf("kind" to kind, "text" to text, "level" to level, "version" to version))

    private suspend fun answer(function: String, args: Map<String, Any>): JSONObject =
        JSONObject(functions.getHttpsCallable(function).call(args).await().data as? Map<*, *> ?: emptyMap<String, Any>())

    // ---- weekly rankings: weekly/{week}-L1 (daily challenge) and -C1 (contest), scores/{pseudonym} (firestore.rules: public read, server writes)

    /** Opens a ranked run ("beginWeeklyL1" or "beginContest"). The answer carries ok, runId and the day or week it is for. */
    suspend fun beginRun(function: String): JSONObject {
        val r = functions.getHttpsCallable(function).call(emptyMap<String, Any>()).await().data as? Map<*, *>
        val out = JSONObject()
        r?.forEach { (k, v) -> out.put(k.toString(), v) }
        return out
    }

    /** Sends the recorded moves; the server replays them. Returns null when accepted, else the reason. */
    suspend fun submitRun(function: String, runId: String, points: Int, titleId: String, moves: org.json.JSONArray,
                          build: String): String? {
        val list = (0 until moves.length()).map { i ->
            // Int, not Long: the SDK sends a Long wrapped in a typed object the server would refuse
            moves.getJSONObject(i).let { mapOf("rowId" to it.getInt("rowId"), "atMs" to it.getInt("atMs")) }
        }
        val r = functions.getHttpsCallable(function).call(
            mapOf("runId" to runId, "points" to points, "titleId" to titleId, "moves" to list, "build" to build)
        ).await().data as? Map<*, *>
        return if (r?.get("accepted") == true) null else (r?.get("reason") as? String ?: "refused")
    }

    private fun rankedId(board: String, u: String): String =
        java.security.MessageDigest.getInstance("SHA-256").digest("$board:$u".toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it.toInt() and 255) }

    /** The chosen name, picture and frame of a board entry, and its id so that a rude name can be reported. */
    private fun JSONObject.badge(d: com.google.firebase.firestore.DocumentSnapshot): JSONObject {
        for (k in listOf("nick", "picture", "frame")) d.getString(k)?.takeIf(String::isNotEmpty)?.let { put(k, it) }
        return put("id", d.getString("id") ?: d.id)
    }

    /** Last week's settled result for this player ({rank, tier, of}), or null before settlement / when absent. */
    suspend fun weeklyResult(board: String): JSONObject? {
        val u = uid ?: return null
        val d = db.collection("weekly").document(board).collection("results").document(u).get().await()
        if (!d.exists()) return null
        return JSONObject().put("rank", d.getLong("rank") ?: 0).put("tier", d.getString("tier") ?: "").put("of", d.getLong("of") ?: 0)
            .put("league", d.getLong("league") ?: 0)
    }

    /** Top 20 of the player's league on a board, plus their entry and rank when signed in. [league] is where they would start; an entry made this week keeps its own. */
    suspend fun topWeekly(board: String, league: Int): JSONObject {
        val col = db.collection("weekly").document(board).collection("scores")
        val key = "rankKey"
        val id = uid?.let { rankedId(board, it) }
        val mine = id?.let { col.document(it).get().await() }?.takeIf { it.exists() }
        val held = mine?.getLong("league")?.toInt() ?: league
        // the server prefixes rankKey with the league, so one league is one range ("005:" up to "006:")
        val room = col.whereGreaterThanOrEqualTo(key, "%03d:".format(java.util.Locale.ROOT, held)).whereLessThan(key, "%03d:".format(java.util.Locale.ROOT, held + 1))
        val top = room.orderBy(key, com.google.firebase.firestore.Query.Direction.DESCENDING).limit(20).get().await()
        // last week's first place of this league, written at settlement under this week's pseudonym
        val crown = runCatching { db.collection("weekly").document(board).collection("champions").document("%03d".format(java.util.Locale.ROOT, held)).get().await() }
            .onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }.getOrNull()?.takeIf { it.exists() }
        val king = crown?.getString("id")
        fun row(d: com.google.firebase.firestore.DocumentSnapshot): JSONObject {
            return JSONObject().put("name", d.getString("name").orEmpty()).put("score", (d.getLong("points") ?: 0L).toString())
                .put("me", d.id == id).put("champ", d.id == king).put("titleId", d.getString("titleId").orEmpty()).put("face", d.getString("face").orEmpty()).badge(d)
        }
        val list = org.json.JSONArray()
        top.documents.forEach { list.put(row(it)) }
        val out = JSONObject().put("top", list).put("signedIn", id != null).put("league", held)
        crown?.let { out.put("champ", JSONObject().put("name", it.getString("name").orEmpty()).put("score", (it.getLong("points") ?: 0L).toString()).put("face", it.getString("face").orEmpty()).put("me", king == id).badge(it)) }
        // how many are in the league: the prizes at settlement depend on it (functions/weekly_rank.py tier)
        val size = top.documents.size
        out.put("of", if (size < 20) size.toLong() else runCatching { room.count().get(com.google.firebase.firestore.AggregateSource.SERVER).await().count }
            .onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }.getOrDefault(size.toLong()))
        val value = mine?.get(key) ?: return out
        val over = room.whereGreaterThan(key, value)
        val above = over.count().get(com.google.firebase.firestore.AggregateSource.SERVER).await().count
        out.put("mine", row(mine).put("rank", above + 1))
        // the player to overtake next
        over.orderBy(key, com.google.firebase.firestore.Query.Direction.ASCENDING).limit(1).get().await()
            .documents.firstOrNull()?.let { out.put("next", row(it).put("rank", above)) }
        // and the one right behind, only a nicety: the ladder still opens without it
        runCatching { room.whereLessThan(key, value).orderBy(key, com.google.firebase.firestore.Query.Direction.DESCENDING).limit(1).get().await() }
            .onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }.getOrNull()
            ?.documents?.firstOrNull()?.let { out.put("below", row(it).put("rank", above + 2)) }
        return out
    }

    /**
     * The contest's record board: the same entries as [topWeekly] read by gainedKey, the points won by swiping in one run.
     * Everyone is on one list, so no league. Top 50, my place, how many took part and the first three of the week [before].
     */
    suspend fun topGained(board: String, before: String): JSONObject {
        val key = "gainedKey"
        fun list(b: String) = db.collection("weekly").document(b).collection("scores").orderBy(key, com.google.firebase.firestore.Query.Direction.DESCENDING)
        fun row(d: com.google.firebase.firestore.DocumentSnapshot, me: String?) = JSONObject().put("name", d.getString("name").orEmpty())
            .put("score", (d.getLong("gained") ?: 0L).toString()).put("me", d.id == me)
            .put("titleId", d.getString("titleId").orEmpty()).put("face", d.getString("gainedFace").orEmpty()).badge(d)
        val id = uid?.let { rankedId(board, it) }
        val top = list(board).limit(50).get().await().documents
        val whole = top.size < 50   // the list ends here: nothing left to count
        val out = JSONObject().put("signedIn", id != null)
            .put("top", org.json.JSONArray().apply { top.forEach { put(row(it, id)) } })
            .put("of", if (whole) top.size.toLong() else list(board).count().get(com.google.firebase.firestore.AggregateSource.SERVER).await().count)
        val at = top.indexOfFirst { it.id == id }
        if (at >= 0) out.put("mine", row(top[at], id).put("rank", at + 1L))
        else if (!whole && id != null) {
            val mine = db.collection("weekly").document(board).collection("scores").document(id).get().await()
            mine.getString(key)?.let {
                val above = list(board).whereGreaterThan(key, it).count().get(com.google.firebase.firestore.AggregateSource.SERVER).await().count
                out.put("mine", row(mine, id).put("rank", above + 1))
            }
        }
        // last week's names are last week's pseudonyms; the list still opens without them
        val then = uid?.let { rankedId(before, it) }
        val last = runCatching { list(before).limit(3).get().await().documents }
            .onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }.getOrDefault(emptyList())
        return out.put("last", org.json.JSONArray().apply { last.forEach { put(row(it, then)) } })
    }

    // ---- cloud save: users/{uid} = { save, level, savedAt, app, phone, rev } (firestore.rules: owner only, rev counts writes)

    data class Cloud(val save: String, val level: Int, val savedAt: Long, val rev: Long, val phone: String)

    /** Another phone wrote since this one last did: two games exist and the player picks one. */
    class Elsewhere(val cloud: Cloud) : Exception()

    private val cloudPrefs = context.getSharedPreferences("cloud", 0)
    /** Random, made once per install: it only tells this phone's writes from another phone's. */
    private val phone: String get() = cloudPrefs.getString("phone", null)
        ?: java.util.UUID.randomUUID().toString().also { cloudPrefs.edit().putString("phone", it).apply() }

    /** The game on this phone goes on from this cloud copy (null = there was none), so the next write may replace it. */
    fun goOnFrom(cloud: Cloud?) { uid?.let { cloudPrefs.edit().putLong("rev:$it", cloud?.rev ?: 0L).apply() } }

    suspend fun download(): Cloud? {
        val u = uid ?: return null
        val d = db.collection("users").document(u).get(com.google.firebase.firestore.Source.SERVER).await()
        val save = d.getString("save") ?: return null
        return Cloud(save, (d.getLong("level") ?: 0L).toInt(), d.getTimestamp("savedAt")?.toDate()?.time ?: 0L, d.getLong("rev") ?: 0L, d.getString("phone").orEmpty())
    }

    /** One write, no read. True when it is in the cloud; the rules refuse it when another phone was there first ([Elsewhere]). */
    suspend fun upload(save: String, level: Int): Boolean {
        val u = uid ?: return false
        val seen = cloudPrefs.getLong("rev:$u", -1L)
        try {
            db.collection("users").document(u).set(mapOf("save" to save, "level" to level, "savedAt" to FieldValue.serverTimestamp(),
                "app" to BuildConfig.VERSION_NAME.take(40), "phone" to phone, "rev" to seen + 1)).await()
            cloudPrefs.edit().putLong("rev:$u", seen + 1).apply()
            return true
        } catch (e: FirebaseFirestoreException) {
            Log.w(TAG, "cloud save failed: ${e.code}")
            if (e.code != FirebaseFirestoreException.Code.PERMISSION_DENIED) return false
        }
        val cloud = try { download() } catch (e: FirebaseFirestoreException) { return false }
        when {
            cloud == null -> goOnFrom(null)          // deleted meanwhile: the next backup starts a new one
            cloud.rev == seen -> Unit                // too soon after the last write
            cloud.phone == phone -> goOnFrom(cloud)  // this phone's own write, its answer was lost
            else -> throw Elsewhere(cloud)
        }
        return false
    }

    companion object {
        const val REGION = BuildConfig.FUNCTIONS_REGION
        private const val TAG = "Account"
    }
}
