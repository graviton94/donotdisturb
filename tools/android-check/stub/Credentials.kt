@file:Suppress("UNUSED_PARAMETER")
// Only the names platform/Account.kt uses.
package androidx.credentials

open class Credential { val type: String get() = TODO(); val data: android.os.Bundle get() = TODO() }
class CustomCredential : Credential()
open class CredentialOption
class GetCredentialRequest { class Builder { fun addCredentialOption(o: CredentialOption) = this; fun build() = GetCredentialRequest() } }
class GetCredentialResponse { val credential: Credential get() = TODO() }
class CredentialManager { suspend fun getCredential(c: android.content.Context, r: GetCredentialRequest): GetCredentialResponse = TODO()
    companion object { fun create(c: android.content.Context): CredentialManager = TODO() } }
