@file:Suppress("UNUSED_PARAMETER")
// Only the names platform/Account.kt uses.
package com.google.android.libraries.identity.googleid

class GetSignInWithGoogleOption : androidx.credentials.CredentialOption() { class Builder(id: String) { fun build() = GetSignInWithGoogleOption() } }
class GoogleIdTokenCredential { val idToken: String get() = TODO()
    companion object { const val TYPE_GOOGLE_ID_TOKEN_CREDENTIAL = "g"; fun createFrom(b: android.os.Bundle): GoogleIdTokenCredential = TODO() } }
