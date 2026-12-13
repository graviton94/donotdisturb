import com.graviton94.notificationcleaner.core.*
import java.io.File

private class RunSamples(private val out: File) : DailyAudit {
    override val throughDay = 84
    private var day = 0
    private var session = 0
    private val captured = mutableSetOf<String>()

    private fun record(kind: String, state: GameState, now: Long) {
        val band = listOf(2,14,35,70).lastOrNull { it <= day } ?: return
        if (!captured.add("$kind-$band")) return
        File(out,"$kind-$band-$day-$now.json").writeText(SaveCodec.encode(state))
    }

    override fun startSession(day: Int, state: GameState, now: Long) {
        session = if (this.day == day) session + 1 else 1
        this.day = day
        if (session == 4) record("session",state,now)
    }

    override fun observe(engine: Engine, state: GameState, now: Long) {
        if (day < 2 || session != 4 || "warp-" + listOf(2,14,35,70).last { it <= day } in captured) return
        if (state.earnRate.signum() > 0 && state.swipes % 10 == 0 &&
            engine.openShopApps(state).any { !engine.canBuy(state,it.id) })
            record("warp",state,now)
    }

    override fun endSession() { session = if (session == 4) 0 else session }
    override fun swipe(engine: Engine, before: GameState, outcome: SwipeOutcome, now: Long) = Unit
    override fun prestige(kind: String, before: GameState, after: GameState, now: Long,
                          gain: Double, stalls: Int, sessions: Int) {
        if (kind == "reset" && !before.account.backupBoost) record(kind,before,now)
    }
    override fun endDay(day: Int, state: GameState) = Unit
}

internal fun runSamples(out: File) {
    require(screenOnly && simLiveRules && simRules().commerceTrial && simRules().starMode == StarMode.PathTen)
    require(out.mkdirs())
    Payer.entries.flatMap { payer -> (1..8).map { payer to it } }.parallelStream().forEach { (payer,seed) ->
        val dir = File(out,"$payer-$seed")
        check(dir.mkdir())
        playDays(seed.toLong(),84,DayPlan(4,15),true,payer=payer,audit=RunSamples(dir))
        println("sampled $payer $seed")
    }
}
