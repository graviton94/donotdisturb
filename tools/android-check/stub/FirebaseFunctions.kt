@file:Suppress("UNUSED_PARAMETER")
// Only the names platform/Account.kt uses.
package com.google.firebase.functions

import kotlinx.coroutines.tasks.Task

class HttpsCallableResult { @get:JvmName("data") val data: Any? get() = null; fun getData(): Any? = null }
class HttpsCallableReference { fun setTimeout(n: Long, unit: java.util.concurrent.TimeUnit) {}
    fun call(data: Any?): Task<HttpsCallableResult> = TODO(); fun call(): Task<HttpsCallableResult> = TODO() }
class FirebaseFunctions { fun getHttpsCallable(name: String): HttpsCallableReference = TODO()
    companion object { fun getInstance(region: String): FirebaseFunctions = TODO() } }
