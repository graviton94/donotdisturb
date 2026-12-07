import com.graviton94.notificationcleaner.core.Backup
import com.graviton94.notificationcleaner.core.Category
import com.graviton94.notificationcleaner.core.Cloud
import com.graviton94.notificationcleaner.core.DeckMutationPilot
import com.graviton94.notificationcleaner.core.Engine
import com.graviton94.notificationcleaner.core.MutationTrials
import com.graviton94.notificationcleaner.core.Row
import com.graviton94.notificationcleaner.core.RowKind
import com.graviton94.notificationcleaner.core.SaveCodec
import com.graviton94.notificationcleaner.core.account
import com.graviton94.notificationcleaner.core.withAccount
import java.io.File
import java.math.BigInteger

fun mutationTrial(output: File, fixtures: File? = null) {
    require(simLiveRules)
    val engine = Engine(simRules().copy(mutationTrialPilot = true))
    fixtures?.mkdirs()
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
            if (fixtures != null && seed == 5L) {
                File(fixtures, "${choice.appId}.json").writeText(SaveCodec.encode(original, checked = true) + "\n")
            }
            val active = checkNotNull(MutationTrials.start(engine.rules, original, choice.appId))
            check(MutationTrials.active(engine.rules, active) == choice)
            check(MutationTrials.active(engine.rules, active.copy(challengeBoard = true)) == null)
            check(MutationTrials.active(engine.rules, active.copy(active = deck - choice.appId)) == null)
            check(MutationTrials.active(engine.rules, active.withAccount { it.copy(premium = mapOf(choice.appId to 4)) }) == null)
            check(engine.swipe(active, Long.MAX_VALUE, start) == null)
            val restored = checkNotNull(engine.factoryReset(active, start + 1))
            check(restored.backup.resets > original.backup.resets)
            check(MutationTrials.active(engine.rules, restored.copy(active = deck, appLevels = original.appLevels)) == null)
            var baseline = original
            var variant = active
            var baseAt30 = BigInteger.ZERO
            var testAt30 = BigInteger.ZERO
            for (turn in 1..31) {
                val now = start + turn * 60_000L
                val baseId = checkNotNull(engine.bestTarget(baseline, now))
                val trialId = checkNotNull(engine.bestTarget(variant, now))
                baseline = checkNotNull(engine.swipe(baseline, baseId, now)).state
                variant = checkNotNull(engine.swipe(variant, trialId, now)).state
                if (turn == 30) {
                    baseAt30 = baseline.runEarned - original.runEarned
                    testAt30 = variant.runEarned - original.runEarned
                    check(variant.account.mutationTrial?.remaining == 0 && MutationTrials.active(engine.rules, variant) == null)
                }
            }
            check(variant.account.mutationTrial?.remaining == 0 && variant.account.premium == original.account.premium)
            check(variant.account.credits == original.account.credits && variant.account.creditsSpent == original.account.creditsSpent)
            listOf(choice.appId, choice.category.name, seed, 30, baseAt30, testAt30, variant.account.mutationTrial?.remaining,
                variant.account.credits - original.account.credits, variant.account.premium == original.account.premium)
        }
    }
    csv(output, listOf("app", "secondary", "seed", "trial_swipes", "base_p", "trial_p", "remaining_after_31", "data_delta", "stars_unchanged"), rows)
}
