package com.graviton94.notificationcleaner.core

import kotlin.test.*

class DungeonBoundaryTest {
    private val e=Engine(RuleSet.growthV1())
    private val now=Contest.start(3000)
    private val s=e.newGame(now,51)
    private val cfg=DungeonRules()
    private val huge=java.math.BigInteger.TEN.pow(150)
    @Test fun bigFileRewardSurvivesProjection() {
        val after=Dungeon.pay(s,"files",huge)
        assertEquals(huge,SaveCodec.decode(SaveCodec.encode(after,true)).backup.filesExact)
        assertEquals(s.backup.lifetimeExact,after.backup.lifetimeExact)
        assertEquals(RankedBuild.encode(RankedBuild.of(s)),RankedBuild.encode(RankedBuild.of(after)))
    }
    @Test fun exactIntegerPartial() {
        assertEquals(huge/20000.toBigInteger(),Dungeon.partial(huge,1))
        assertEquals(huge/2.toBigInteger(),Dungeon.partial(huge,Int.MAX_VALUE))
        assertEquals(0.toBigInteger(),Dungeon.partial(huge,Int.MIN_VALUE))
    }
    @Test fun damagedNestedSaveFallsBack() {
        val bad=s.withAccount { it.copy(dungeon=DungeonBook(run=DungeonRun("a","p",1,1,"broken","2"))) }
        val rec=SaveCodec.recover(SaveCodec.encode(bad,true),SaveCodec.encode(s,true))
        assertEquals(SaveCodec.RecoverySource.PREVIOUS,rec.source)
        assertEquals(s,rec.state)
    }
    @Test fun rollbackCannotRestoreWeeklyEntries() {
        val b=DungeonBook(week=3000,spent=mapOf("p" to 3))
        val start=s.withAccount { it.copy(dungeon=b) }
        val before=Dungeon.current(start,now-1,cfg)
        assertEquals(3,before.account.dungeon!!.spent["p"])
        val after=Dungeon.current(before,now+7*DAY_MS,cfg)
        assertTrue(after.account.dungeon!!.spent.isEmpty())
        assertEquals(after,Dungeon.current(after,now+7*DAY_MS,cfg))
    }
    @Test fun lowPeakIndependentOfRankingRecord() {
        val a=s.copy(level=30,runEarned=e.rules.levelP(30),appLevels=s.appLevels+("alarm" to 9))
        val remembered=Dungeon.remember(a)
        assertEquals(9,remembered.account.dungeon!!.peaks["alarm"])
        assertEquals(a.account.rankRecords,remembered.account.rankRecords)
        assertEquals(9,Dungeon.remember(remembered.copy(appLevels=s.appLevels)).account.dungeon!!.peaks["alarm"])
    }
}
