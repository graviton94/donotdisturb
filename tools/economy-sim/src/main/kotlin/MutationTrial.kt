import com.graviton94.notificationcleaner.core.Backup
import com.graviton94.notificationcleaner.core.Category
import com.graviton94.notificationcleaner.core.Cloud
import com.graviton94.notificationcleaner.core.DeckMutationPilot
import com.graviton94.notificationcleaner.core.Engine
import com.graviton94.notificationcleaner.core.GameState
import com.graviton94.notificationcleaner.core.Row
import com.graviton94.notificationcleaner.core.RowKind
import com.graviton94.notificationcleaner.core.account
import com.graviton94.notificationcleaner.core.withAccount
import java.io.File
import java.math.BigInteger

private class FreeMutationTrial(private val engine: Engine, private val choice: DeckMutationPilot, initial: GameState) {
    private val sync = initial.backup.cloud.syncs
    private val reset = initial.backup.resets
    var remaining = 30
        private set

    private fun eligible(state: GameState): Boolean = !state.challengeBoard && state.deckMutationPilot == null && sync >= 2 &&
        state.backup.cloud.syncs == sync && state.backup.resets == reset &&
        choice.appId in state.active && state.account.stars(choice.appId) == engine.rules.premiumMaxStars

    fun projected(state: GameState): GameState = if (remaining > 0 && eligible(state)) state.copy(deckMutationPilot = choice) else state

    fun swipe(state: GameState, id: Long, now: Long): GameState? {
        val projected = projected(state)
        val result = engine.swipe(projected, id, now) ?: return null
        if (projected !== state) remaining--
        return result.state.copy(deckMutationPilot = state.deckMutationPilot)
    }
}

fun mutationTrial(output: File) {
    require(simLiveRules)
    val engine = Engine(simRules())
    val options = listOf(
        DeckMutationPilot("game_blocks", Category.Media) to listOf("game_blocks", "ott", "dance", "maps", "agoda", "match", "career", "ride"),
        DeckMutationPilot("game_monster", Category.Daily) to listOf("game_monster", "maps", "agoda", "dance", "paypal", "portal", "match", "ride"),
    )
    val start = 1_000_000L
    val rows = options.asSequence().flatMap { (choice, deck) ->
        sequenceOf(5L, 11L, 17L).map { seed ->
            val original = engine.newGame(start, seed, Backup(cloud = Cloud(syncs = 2))).copy(level = 85,
                runEarned = engine.rules.levelP(85), active = deck, appLevels = deck.associateWith { 20 },
                rows = deck.mapIndexed { i, app -> Row(i + 1L, RowKind.App, app, count = 1, threshold = engine.rules.threshold) },
                nextId = deck.size + 1L).withAccount { it.copy(credits = 5_000, premium = mapOf(choice.appId to 5)) }
            val trial = FreeMutationTrial(engine, choice, original)
            check(trial.projected(original.copy(challengeBoard = true)).deckMutationPilot == null)
            check(trial.projected(original.copy(active = deck - choice.appId)).deckMutationPilot == null)
            check(trial.projected(original.withAccount { it.copy(premium = mapOf(choice.appId to 4)) }).deckMutationPilot == null)
            check(trial.swipe(original, Long.MAX_VALUE, start) == null && trial.remaining == 30)
            val active = trial.projected(original)
            check(active.deckMutationPilot == choice)
            val restored = checkNotNull(engine.factoryReset(active, start + 1))
            check(restored.backup.resets > original.backup.resets)
            check(trial.projected(restored.copy(active = deck, appLevels = original.appLevels)).deckMutationPilot == null)
            var baseline = original
            var variant = original
            var baseAt30 = BigInteger.ZERO
            var testAt30 = BigInteger.ZERO
            for (turn in 1..31) {
                val now = start + turn * 60_000L
                val baseId = checkNotNull(engine.bestTarget(baseline, now))
                val trialId = checkNotNull(engine.bestTarget(trial.projected(variant), now))
                baseline = checkNotNull(engine.swipe(baseline, baseId, now)).state
                variant = checkNotNull(trial.swipe(variant, trialId, now))
                if (turn == 30) {
                    baseAt30 = baseline.runEarned - original.runEarned
                    testAt30 = variant.runEarned - original.runEarned
                    check(trial.remaining == 0 && trial.projected(variant).deckMutationPilot == null)
                }
            }
            check(trial.remaining == 0 && variant.account.premium == original.account.premium)
            check(variant.account.credits == original.account.credits && variant.account.creditsSpent == original.account.creditsSpent)
            listOf(choice.appId, choice.category.name, seed, 30, baseAt30, testAt30, trial.remaining,
                variant.account.credits - original.account.credits, variant.account.premium == original.account.premium)
        }
    }
    csv(output, listOf("app", "secondary", "seed", "trial_swipes", "base_p", "trial_p", "remaining_after_31", "data_delta", "stars_unchanged"), rows)
}
