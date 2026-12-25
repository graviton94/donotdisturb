@file:Suppress("UNUSED_PARAMETER")
// Only the names platform/Account.kt uses.
package com.google.firebase.appcheck

interface AppCheckProviderFactory
class FirebaseAppCheck { fun installAppCheckProviderFactory(f: AppCheckProviderFactory) {}
    companion object { fun getInstance(): FirebaseAppCheck = TODO() } }
