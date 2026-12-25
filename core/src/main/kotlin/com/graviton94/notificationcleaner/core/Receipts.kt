package com.graviton94.notificationcleaner.core

import kotlinx.serialization.Serializable

/** One purchase in the save: the store product, the bought Data it gave, and the account (a fingerprint) that owns it. */
@Serializable
data class Receipt(val product: String, val data: Long = 0, val owner: String? = null)

/**
 * Two phones can each have a game, and the player keeps one. What was paid for in the other one follows. A receipt that
 * already belongs to another account stays there, so one purchase cannot be handed around by signing in and out.
 * Passes are not here: Play tells every phone about a running pass.
 */
object Receipts {
    const val ULTRA_LOOK = "ultra_look"

    fun own(s: GameState, owner: String): GameState =
        if (s.account.receipts.values.none { it.owner == null }) s
        else s.withAccount { a -> a.copy(receipts = a.receipts.mapValues { (_, r) -> if (r.owner == null) r.copy(owner = owner) else r }) }

    fun release(s: GameState, owner: String): GameState =
        if (s.account.receipts.values.none { it.owner == owner }) s
        else s.withAccount { a -> a.copy(receipts = a.receipts.mapValues { (_, r) -> if (r.owner == owner) r.copy(owner = null) else r }) }

    /** What [from] has paid for and [to] does not know, that [owner] may take along. */
    fun missing(from: GameState, to: GameState, owner: String): Map<String, Receipt> =
        from.account.receipts.filter { (id, r) -> (r.owner == null || r.owner == owner) &&
            id !in to.account.receipts && id !in to.account.processedClaims }
}
