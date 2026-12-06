package com.jyotishcalc.engine

import java.time.Instant

/**
 * One Vimshottari period. [lords] is the chain from Mahadasha down, e.g. [Saturn, Mercury, Ketu]
 * = Saturn MD / Mercury AD / Ketu PD. Sub-periods are computed lazily on demand, so the
 * full 120-year tree never needs to be built.
 */
data class DashaPeriod(val lords: List<Planet>, val startJd: Double, val endJd: Double) {
    val lord: Planet get() = lords.last()
    val level: Int get() = lords.size
    val start: Instant get() = JulianDay.toInstant(startJd)
    val end: Instant get() = JulianDay.toInstant(endJd)
    fun contains(jd: Double) = jd >= startJd && jd < endJd
    val label: String get() = lords.joinToString(" / ") { it.display }
}

object Vimshottari {
    val ORDER = listOf(
        Planet.KETU, Planet.VENUS, Planet.SUN, Planet.MOON, Planet.MARS,
        Planet.RAHU, Planet.JUPITER, Planet.SATURN, Planet.MERCURY,
    )
    val YEARS = mapOf(
        Planet.KETU to 7.0, Planet.VENUS to 20.0, Planet.SUN to 6.0, Planet.MOON to 10.0,
        Planet.MARS to 7.0, Planet.RAHU to 18.0, Planet.JUPITER to 16.0, Planet.SATURN to 19.0,
        Planet.MERCURY to 17.0,
    )
    const val TOTAL_YEARS = 120.0
    const val LEVEL_NAMES = "Maha,Antar,Pratyantar,Sookshma,Prana"

    data class Balance(val lord: Planet, val elapsedFraction: Double, val remainingYears: Double)

    fun balanceAtBirth(moonLon: Double): Balance {
        val nak = Nakshatra.ofLongitude(moonLon)
        val frac = Nakshatra.elapsedFraction(moonLon)
        val yrs = YEARS.getValue(nak.lord)
        return Balance(nak.lord, frac, (1 - frac) * yrs)
    }

    /** The 9 Mahadashas (120 years) starting from the one running at birth. */
    fun mahadashas(moonLon: Double, birthJd: Double, cfg: CalcConfig): List<DashaPeriod> {
        val bal = balanceAtBirth(moonLon)
        val yd = cfg.dashaYearDays
        var start = birthJd - bal.elapsedFraction * YEARS.getValue(bal.lord) * yd
        val first = ORDER.indexOf(bal.lord)
        return (0 until 9).map { i ->
            val lord = ORDER[(first + i) % 9]
            val end = start + YEARS.getValue(lord) * yd
            DashaPeriod(listOf(lord), start, end).also { start = end }
        }
    }

    /** Sub-periods: start with the parent lord, proportional to each lord's years / 120. */
    fun subPeriods(parent: DashaPeriod): List<DashaPeriod> {
        val span = parent.endJd - parent.startJd
        var start = parent.startJd
        val first = ORDER.indexOf(parent.lord)
        return (0 until 9).map { i ->
            val lord = ORDER[(first + i) % 9]
            val end = if (i == 8) parent.endJd else start + span * YEARS.getValue(lord) / TOTAL_YEARS
            DashaPeriod(parent.lords + lord, start, end).also { start = end }
        }
    }

    /** Running chain at [jd], down to [depth] levels (1 = MD only, 5 = Prana). */
    fun runningAt(mahadashas: List<DashaPeriod>, jd: Double, depth: Int = 3): List<DashaPeriod> {
        val chain = mutableListOf<DashaPeriod>()
        var level = mahadashas
        repeat(depth) {
            val p = level.firstOrNull { it.contains(jd) } ?: return chain
            chain += p
            level = subPeriods(p)
        }
        return chain
    }
}
