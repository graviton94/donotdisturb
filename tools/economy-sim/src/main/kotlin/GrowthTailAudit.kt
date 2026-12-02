import com.graviton94.notificationcleaner.core.Backup
import com.graviton94.notificationcleaner.core.BackupItem
import com.graviton94.notificationcleaner.core.Catalog
import com.graviton94.notificationcleaner.core.Cloud
import com.graviton94.notificationcleaner.core.CloudItem
import com.graviton94.notificationcleaner.core.Engine
import com.graviton94.notificationcleaner.core.PrestigeRun
import com.graviton94.notificationcleaner.core.short
import java.io.File
import java.math.BigInteger

/** Structural stress on the shipping core. Ordinary play and cadence are measured by long-growth. */
fun growthTailAudit(output: File) {
    output.mkdirs()
    val engine = Engine(simRules())
    val rules = engine.rules
    val marks = listOf(124, 399, 400, 401, 500, 1_000, 10_000)
    csv(File(output, "level-tail.csv"),
        listOf("level", "reread_level", "p_digits", "p_short", "level_ratio"), marks.asSequence().map { level ->
            val target = rules.levelP(level)
            val previous = rules.levelP(level - 1)
            val floor = rules.levelFor(target - BigInteger.ONE, 0)
            check(floor == level - 1 && rules.levelFor(target, 0) == level)
            listOf(level, floor + 1, target.toString().length, short(target),
                target.toBigDecimal().divide(previous.toBigDecimal(), java.math.MathContext.DECIMAL64))
        })
    val app = Catalog.app("memo")
    val quoteRows = sequence {
        for (rank in listOf(1, 50, 500, 501, 1_000, 5_000)) {
            val state = engine.newGame(1L, 17L, Backup(bestLevel = 401, resets = 500,
                items = mapOf(BackupItem.Value to rank, BackupItem.Offline to rank),
                cloud = Cloud(syncs = 500, items = mapOf(CloudItem.SyncValue to rank, CloudItem.CloudOffline to rank))))
            val rankPrice = rules.upgradePrice(app, rank)
            yield(listOf(rank, short(rankPrice), rankPrice.toString().length,
                short(engine.backupPriceExact(state, BackupItem.Value)), short(engine.cloudPriceExact(state, CloudItem.SyncValue)),
                engine.offlineCapMs(state) / 3_600_000L))
        }
    }
    csv(File(output, "upgrade-tail-prices.csv"),
        listOf("rank", "memo_price_short", "memo_price_digits", "file_upgrade_short", "gb_upgrade_short", "offline_hours"), quoteRows)
    val payouts = sequence {
        for (level in marks) {
            val fresh = engine.newGame(1L, 17L, Backup(bestLevel = 401, resets = rules.syncMinResets))
            val sample = PrestigeRun(level, BigInteger.TEN)
            val run = fresh.copy(level = level, runEarned = rules.levelP(level),
                prestigeRhythm = fresh.prestigeRhythm.copy(previousRun = sample, latestRun = sample))
            val files = engine.backupFilesExact(run)
            val gb = engine.cloudGbExact(run, 1 + rules.v3FirstSyncMinDays * 86_400_000L)
            yield(listOf(level, files.toString().length, short(files), gb.toString().length, short(gb)))
        }
    }
    csv(File(output, "prestige-tail.csv"), listOf("level", "files_digits", "files_short", "gb_digits", "gb_short"), payouts)
}
