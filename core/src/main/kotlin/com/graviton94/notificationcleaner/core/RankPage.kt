package com.graviton94.notificationcleaner.core

/**
 * The place of a player who is not among the listed ones of a ranking page (functions/weekly_rank.py turn_page). The page
 * says how many stand on each rung of points, so the place is exact up to the width of one rung.
 */
object RankPage {
    /** Two leading digits: 12345 stands on 12000. */
    fun rung(points: Long): Long = points.coerceAtLeast(0).let { it / width(it) * width(it) }
    private fun width(points: Long): Long { var w = 1L; while (points / w >= 100) w *= 10; return w }

    fun place(steps: Map<Long, Long>, points: Long, listed: Int): Long {
        val mine = rung(points)
        val above = steps.entries.sumOf { if (it.key > mine) it.value else 0L }
        // spread evenly over the rung: near its top few stand above
        val same = ((steps[mine] ?: 1L) - 1).coerceAtLeast(0)
        val ahead = same * (mine + width(points.coerceAtLeast(0)) - points.coerceAtLeast(0) - 1).coerceAtLeast(0) / width(points.coerceAtLeast(0))
        return maxOf(above + ahead + 1, listed + 1L)
    }
}
