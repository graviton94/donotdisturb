import com.graviton94.notificationcleaner.core.*
import java.io.File
import java.math.BigInteger

/** Deterministic quotes from the shipped engine. A gap in coverage remains visible as a missing measurement. */
fun progressionAudit(out: File) {
    out.mkdirs()
    val engine = Engine(simRules())
    val rules = engine.rules
    val marks = listOf(1, 4, 5, 6, 7, 9, 10, 24, 25, 49, 50, 99, 100, 199, 200, 499, 500, 501, 600, 1000)
    val rows = sequence {
        for (app in Catalog.apps) for (rank in marks) {
            val current = rules.baseValue(app, rank, Backup()).let { RuleSet.log10(it.first) - RuleSet.log10(it.second) }
            val next = rules.baseValue(app, rank + 1, Backup()).let { RuleSet.log10(it.first) - RuleSet.log10(it.second) }
            val gain = next + kotlin.math.log10(-Math.expm1((current - next) * kotlin.math.ln(10.0)))
            yield(listOf("P", app.id, rank, rules.upgradePrice(app, rank), current, gain,
                rules.nextAppMilestone(rank, app) == rank + 1, "notificationP"))
        }
        val veteran = engine.newGame(1, 17, Backup(bestLevel = 401, resets = 100, cloud = Cloud(syncs = 100)))
        for (item in BackupItem.entries) for (rank in (0..30) + marks.filter { it > 30 }) {
            val state = veteran.copy(backup = veteran.backup.copy(items = mapOf(item to rank)))
            if (engine.backupOpen(state, item)) {
                val key = when (item) {
                    BackupItem.Fever -> "${engine.feverDurationMs(state)}ms ×${engine.feverMultiplier(state) / 1000.0}"
                    BackupItem.SpamFilter -> "${engine.spamInterval(state)} swipes · max ${engine.spamCap(state)}"
                    BackupItem.EnergyCap -> "${engine.energyCap(state)} cells"
                    BackupItem.Value -> "value ×1.25 per rank"
                    BackupItem.Offline -> "+2pp and +1h per rank before legacy cap; wider cap on long growth"
                    else -> item.label
                }
                yield(listOf("files", item.name, rank, engine.backupPriceExact(state, item), null, null,
                    rules.progressionV3 && item in setOf(BackupItem.Fever, BackupItem.SpamFilter, BackupItem.EnergyCap) &&
                        (rank + 1) % 10 == 0, key))
            }
        }
        for (item in CloudItem.entries.filter { it.pack == null }) for (rank in (0..30) + marks.filter { it > 30 }) {
            val state = veteran.copy(backup = veteran.backup.copy(cloud = veteran.backup.cloud.copy(items = mapOf(item to rank))))
            if (engine.cloudOpen(state, item)) {
                val key = when (item) {
                    CloudItem.Recharge -> "${engine.chargeMs(state)}ms per cell"
                    CloudItem.QuietHours -> "${engine.interruptionInterval(state, rules.callEverySwipes)} swipes between call checks"
                    else -> item.label
                }
                yield(listOf("GB", item.name, rank, engine.cloudPriceExact(state, item), null, null,
                    rules.progressionV3 && item in setOf(CloudItem.Recharge, CloudItem.QuietHours) && (rank + 1) % 10 == 0, key))
            }
        }
    }
    csv(File(out, "steps.csv"), listOf("currency", "item", "rank", "next_cost", "log10_effect", "log10_gain", "step", "effect"), rows)
    prestigeSensitivity(out, rules)
    growthTailAudit(out)
}

/** Measure marginal exponents from real quote ratios in log space, using identical saved states. */
private fun prestigeSensitivity(out: File, base: RuleSet) {
    val engine = Engine(base)
    val state = engine.newGame(1, 17)
    fun value(logFiles: Int): Double {
        val b = state.backup.copy(lifetimeWide = BigInteger.TEN.pow(logFiles))
        return RuleSet.log10(engine.appIncomePerMinute(state.copy(level = 401, backup = b), "memo"))
    }
    val beta = value(101) - value(100)
    val rows = sequence {
        for (alpha in listOf(400, 450, 500)) for (gamma in listOf(450, 550, 650)) {
            val r = base.copy(progressionV3 = true, v3BackupAlphaPermille = alpha, v3GbAlphaPermille = alpha,
                v3SoftcapGammaPermille = gamma)
            val anchor = r.levelP(124)
            val fb = r.backupTotalExact(anchor * BigInteger.TEN.pow(14))
            val fa = r.backupTotalExact(anchor * BigInteger.TEN.pow(15))
            val fileSlope = RuleSet.log10(fa) - RuleSet.log10(fb)
            val cb = r.cloudTotalExact(fa * BigInteger.TEN.pow(16))
            val ca = r.cloudTotalExact(fa * BigInteger.TEN.pow(17))
            val gbSlope = RuleSet.log10(ca) - RuleSet.log10(cb)
            yield(listOf(alpha, gamma, r.v3BackupSoftcapDigits, r.v3GbSoftcapDigits, fileSlope, gbSlope,
                beta, fileSlope * beta, fileSlope * gbSlope * 0.5))
        }
    }
    csv(File(out, "prestige-sensitivity.csv"),
        listOf("alpha_permille", "gamma_permille", "backup_threshold_log10", "gb_threshold_log10",
            "backup_slope", "gb_slope", "production_beta", "files_local_loop", "gb_local_loop"), rows)
}
