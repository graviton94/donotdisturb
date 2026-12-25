@file:Suppress("UNUSED_PARAMETER")
// Only the names platform/Account.kt uses.
package com.google.firebase.auth

import kotlinx.coroutines.tasks.Task

open class AuthCredential
interface UserInfo { val providerId: String }
interface AuthResult { val user: FirebaseUser? }
class FirebaseUser { val uid: String get() = TODO(); val isAnonymous: Boolean get() = false; val displayName: String? get() = null; val providerData: List<UserInfo> get() = TODO() }
class FirebaseAuth {
    val currentUser: FirebaseUser? get() = null
    fun signInWithCredential(c: AuthCredential): Task<AuthResult> = TODO()
    fun signInWithCustomToken(t: String): Task<AuthResult> = TODO()
    fun signInAnonymously(): Task<AuthResult> = TODO()
    fun signOut() {}
    companion object { fun getInstance(): FirebaseAuth = TODO() }
}
object GoogleAuthProvider { fun getCredential(id: String?, access: String?): AuthCredential = TODO() }
