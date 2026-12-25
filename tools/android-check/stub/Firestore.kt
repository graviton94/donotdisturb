@file:Suppress("UNUSED_PARAMETER")
// Only the names platform/Account.kt uses.
package com.google.firebase.firestore

import kotlinx.coroutines.tasks.Task

enum class Source { SERVER, CACHE, DEFAULT }
enum class AggregateSource { SERVER }
class FirebaseFirestoreException(val code: Code) : Exception() { enum class Code { PERMISSION_DENIED, UNAVAILABLE } }
object FieldValue { fun serverTimestamp(): Any = TODO() }
open class DocumentSnapshot {
    val id: String get() = TODO()
    fun exists() = false
    fun getString(k: String): String? = null
    fun getLong(k: String): Long? = null
    fun getTimestamp(k: String): com.google.firebase.Timestamp? = null
    operator fun get(k: String): Any? = null
}
class QuerySnapshot { val documents: List<DocumentSnapshot> get() = TODO() }
class AggregateQuerySnapshot { val count: Long get() = 0 }
class AggregateQuery { fun get(s: AggregateSource): Task<AggregateQuerySnapshot> = TODO() }
open class Query {
    enum class Direction { ASCENDING, DESCENDING }
    fun whereGreaterThanOrEqualTo(k: String, v: Any): Query = this
    fun whereGreaterThan(k: String, v: Any): Query = this
    fun whereLessThan(k: String, v: Any): Query = this
    fun orderBy(k: String, d: Direction): Query = this
    fun limit(n: Long): Query = this
    fun count(): AggregateQuery = TODO()
    fun get(): Task<QuerySnapshot> = TODO()
}
class CollectionReference : Query() { fun document(id: String): DocumentReference = TODO() }
class DocumentReference {
    fun collection(id: String): CollectionReference = TODO()
    fun get(): Task<DocumentSnapshot> = TODO()
    fun get(s: Source): Task<DocumentSnapshot> = TODO()
    fun set(v: Any): Task<Void?> = TODO()
}
class FirebaseFirestore { fun collection(id: String): CollectionReference = TODO()
    companion object { fun getInstance(): FirebaseFirestore = TODO() } }
