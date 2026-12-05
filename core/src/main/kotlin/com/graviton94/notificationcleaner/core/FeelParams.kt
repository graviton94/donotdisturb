package com.graviton94.notificationcleaner.core

import kotlinx.serialization.json.Json

/** Timing proposal for the main board. These values never delay core actions or change challenge scoring. */
internal object FeelParams {
    val json = Json.parseToJsonElement(
        """
        {
          "version": 1,
          "scope": "main",
          "swipe": {
            "boardWidth": 390,
            "distance": 62,
            "flickDistance": 26,
            "flickSpeed": 0.55,
            "minHorizontalRatio": 1.2,
            "localFeedbackMs": 32,
            "bridgeP95BudgetMs": 60,
            "firstBurstP95BudgetMs": 200
          },
          "chain": {
            "clearMs": 35,
            "firstMergeMs": 75,
            "mergeMs": 115,
            "burstLeadMs": 30,
            "burstIntervalStartMs": 150,
            "burstIntervalStepMs": 8,
            "burstIntervalFloorMs": 95,
            "spawnMs": 40,
            "replayBudgetMs": 2800,
            "hitStops": [
              {"from": 1, "ms": 45, "entryMs": 0},
              {"from": 2, "ms": 52, "entryMs": 8},
              {"from": 4, "ms": 64, "entryMs": 12},
              {"from": 6, "ms": 78, "entryMs": 16},
              {"from": 9, "ms": 100, "entryMs": 20}
            ],
            "haptics": [
              {"from": 6, "offsetsMs": [0, 44], "durationsMs": [16, 26], "amplitudes": [155, 205]},
              {"from": 9, "offsetsMs": [0, 48], "durationsMs": [21, 39], "amplitudes": [185, 235]}
            ]
          },
          "fever": {
            "startHitStopMs": 45,
            "startPulseMs": 75,
            "startBannerMs": 180,
            "endWarningMs": 3000,
            "endPollMaxMs": 50,
            "endAccentMs": 550
          },
          "payout": {
            "walletCountMs": 460,
            "largeWalletCountMs": 650,
            "ordinaryBudgetMs": 900,
            "largeBudgetMs": 1650,
            "directAcquireMs": 700,
            "milestoneAcquireMs": 980
          },
          "levelUp": {
            "miniEnterMs": 260,
            "miniHoldMs": 1600,
            "miniExitMs": 180,
            "fullEnterMs": 180,
            "fullNumberDelayMs": 100,
            "fullNumberMs": 420
          },
          "reducedMotion": {"hitStopMs": 0, "cameraDelayMs": 0}
        }
        """.trimIndent(),
    )
}
