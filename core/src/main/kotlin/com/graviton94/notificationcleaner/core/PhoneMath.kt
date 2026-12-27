package com.graviton94.notificationcleaner.core

import java.math.BigInteger

/** BigInteger.TWO and BigInteger.sqrt() only exist from Android 13: on older phones the first use stops the call. */
internal val BIG_TWO: BigInteger = BigInteger.valueOf(2)

/** The largest whole number whose square is not above [n]. The same answer as BigInteger.sqrt(). */
internal fun floorSqrt(n: BigInteger): BigInteger {
    require(n.signum() >= 0)
    if (n.signum() == 0) return n
    // from above, each step falls until the root is reached
    var x = BigInteger.ONE.shiftLeft((n.bitLength() + 1) / 2)
    while (true) {
        val next = (x + n / x).shiftRight(1)
        if (next >= x) return x
        x = next
    }
}
