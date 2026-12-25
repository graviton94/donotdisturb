@file:Suppress("UNUSED_PARAMETER")
// Only the names platform/Account.kt uses.
package kotlinx.coroutines.tasks

class Task<T> { fun addOnFailureListener(f: (Exception) -> Unit): Task<T> = this }
suspend fun <T> Task<T>.await(): T = TODO()
