package com.graviton94.notificationcleaner.core

import kotlin.test.*

class GuardReplayTest {
    private val live=RuleSet.growthV1()
    private val engine=Engine(live)
    private val epoch=400*DAY_MS
    private fun late(seed:Long): GameState {
        val apps=LentDeck.Guard.apps
        val s=engine.newGame(epoch,seed).copy(level=125,active=apps,appLevels=apps.associateWith { 100 },
            freeSwipes=0,swipes=600,backup=Backup(resets=12,bestLevel=125,cloud=Cloud(syncs=8)))
            .withAccount { it.copy(premium=apps.associateWith { 5 }) }
        return SaveCodec.decode(SaveCodec.encode(engine.restoreBoard(s.copy(energy=engine.energyCap(s))),checked=true))
    }
    @Test fun fourQuarterHours() {
        val control=Engine(live.copy(mutePlayForAudit="firewall"))
        fun play(e:Engine,seed:Long):List<Int> {
            var s=late(seed)
            var moves=0;var refunds=0;var calls=0;var overlap=0
            for (slot in 0..3) for (sec in 0 until 900) {
                val now=epoch+slot*14400000L+sec*1000
                s=e.tick(s,now)
                if(!e.canSwipe(s,now)) continue
                val row=s.rows.firstOrNull { it.kind==RowKind.Call } ?: s.rows.first()
                val o=e.swipe(s,row.id,now) ?: continue
                moves++;refunds+=o.guardRefund
                if(row.kind==RowKind.Call) { calls++;overlap+=o.guardRefund }
                s=o.state
            }
            return listOf(moves,refunds,calls,overlap)
        }
        for(seed in 1L..8L) {
            val off=play(control,seed);val on=play(engine,seed)
            println("guard,$seed,$off,$on")
            assertEquals(0,off[1]);assertTrue(on[0]>0)
        }
    }
    @Test fun oldGuardMovesOnCurrentBoard() {
        val build=RankedBuild.of(late(4))
        for (week in (2900L..3000L).filter { LentDeck.of(it)==LentDeck.Guard }.take(4)) {
            val current=Contest.Play(week,build)
            val old=Engine(current.engine.rules.copy(setPlay=null))
            var board=current.state
            var score=current.power
            repeat(Contest.SWIPES) { i ->
                val ms=(i+1)*1000L
                val id=board.rows.first().id
                val hit=old.swipe(board,id,current.at(ms))!!
                score+=ContestTheme.Deck.parts(hit).values.sum()
                board=hit.state.copy(level=board.level,runEarned=java.math.BigInteger.ZERO)
                assertNotNull(current.swipe(id,ms))
            }
            val replay=Contest.replay(ContestRun(week,current.moves,RankedBuild.encode(build)))
            println("legacy,$week,$score,$replay")
            assertEquals(current.points,replay)
        }
    }
}
