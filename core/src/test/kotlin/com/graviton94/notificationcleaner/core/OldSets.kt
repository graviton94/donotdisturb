package com.graviton94.notificationcleaner.core

/** The two-effect sets of before 12-28. Studies still compare against them, so their rules stay tested. */
internal fun RuleSet.Companion.oldSets() = growthV1().copy(setPlay=SetBook(),relay=StarEvolution.relay,counterBp=100)
internal fun oldSession(s: GameState, now: Long, rules: RuleSet = RuleSet.oldSets()) = WebSession(Engine(rules),s,now)
