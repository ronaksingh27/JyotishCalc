package com.jyotishcalc.engine

/**
 * Parashari Ashtakavarga. For each of the 7 planets, bindus are contributed by 8 reference
 * points (7 planets + Lagna) at the listed house offsets (counted from the contributor).
 * Totals: Sun 48, Moon 49, Mars 39, Mercury 54, Jupiter 56, Venus 52, Saturn 39 = SAV 337.
 */
object Ashtakavarga {
    /** Contributor order: Sun, Moon, Mars, Mercury, Jupiter, Venus, Saturn, Lagna. */
    private val TABLE: Map<Planet, List<IntArray>> = mapOf(
        Planet.SUN to listOf(
            intArrayOf(1, 2, 4, 7, 8, 9, 10, 11), intArrayOf(3, 6, 10, 11),
            intArrayOf(1, 2, 4, 7, 8, 9, 10, 11), intArrayOf(3, 5, 6, 9, 10, 11, 12),
            intArrayOf(5, 6, 9, 11), intArrayOf(6, 7, 12),
            intArrayOf(1, 2, 4, 7, 8, 9, 10, 11), intArrayOf(3, 4, 6, 10, 11, 12),
        ),
        Planet.MOON to listOf(
            intArrayOf(3, 6, 7, 8, 10, 11), intArrayOf(1, 3, 6, 7, 10, 11),
            intArrayOf(2, 3, 5, 6, 9, 10, 11), intArrayOf(1, 3, 4, 5, 7, 8, 10, 11),
            intArrayOf(1, 4, 7, 8, 10, 11, 12), intArrayOf(3, 4, 5, 7, 9, 10, 11),
            intArrayOf(3, 5, 6, 11), intArrayOf(3, 6, 10, 11),
        ),
        Planet.MARS to listOf(
            intArrayOf(3, 5, 6, 10, 11), intArrayOf(3, 6, 11),
            intArrayOf(1, 2, 4, 7, 8, 10, 11), intArrayOf(3, 5, 6, 11),
            intArrayOf(6, 10, 11, 12), intArrayOf(6, 8, 11, 12),
            intArrayOf(1, 4, 7, 8, 9, 10, 11), intArrayOf(1, 3, 6, 10, 11),
        ),
        Planet.MERCURY to listOf(
            intArrayOf(5, 6, 9, 11, 12), intArrayOf(2, 4, 6, 8, 10, 11),
            intArrayOf(1, 2, 4, 7, 8, 9, 10, 11), intArrayOf(1, 3, 5, 6, 9, 10, 11, 12),
            intArrayOf(6, 8, 11, 12), intArrayOf(1, 2, 3, 4, 5, 8, 9, 11),
            intArrayOf(1, 2, 4, 7, 8, 9, 10, 11), intArrayOf(1, 2, 4, 6, 8, 10, 11),
        ),
        Planet.JUPITER to listOf(
            intArrayOf(1, 2, 3, 4, 7, 8, 9, 10, 11), intArrayOf(2, 5, 7, 9, 11),
            intArrayOf(1, 2, 4, 7, 8, 10, 11), intArrayOf(1, 2, 4, 5, 6, 9, 10, 11),
            intArrayOf(1, 2, 3, 4, 7, 8, 10, 11), intArrayOf(2, 5, 6, 9, 10, 11),
            intArrayOf(3, 5, 6, 12), intArrayOf(1, 2, 4, 5, 6, 7, 9, 10, 11),
        ),
        Planet.VENUS to listOf(
            intArrayOf(8, 11, 12), intArrayOf(1, 2, 3, 4, 5, 8, 9, 11, 12),
            intArrayOf(3, 5, 6, 9, 11, 12), intArrayOf(3, 5, 6, 9, 11),
            intArrayOf(5, 8, 9, 10, 11), intArrayOf(1, 2, 3, 4, 5, 8, 9, 10, 11),
            intArrayOf(3, 4, 5, 8, 9, 10, 11), intArrayOf(1, 2, 3, 4, 5, 8, 9, 11),
        ),
        Planet.SATURN to listOf(
            intArrayOf(1, 2, 4, 7, 8, 10, 11), intArrayOf(3, 6, 11),
            intArrayOf(3, 5, 6, 10, 11, 12), intArrayOf(6, 8, 9, 10, 11, 12),
            intArrayOf(5, 6, 11, 12), intArrayOf(6, 11, 12),
            intArrayOf(3, 5, 6, 11), intArrayOf(1, 3, 4, 6, 10, 11),
        ),
    )

    val EXPECTED_TOTALS = mapOf(
        Planet.SUN to 48, Planet.MOON to 49, Planet.MARS to 39, Planet.MERCURY to 54,
        Planet.JUPITER to 56, Planet.VENUS to 52, Planet.SATURN to 39,
    )

    data class Result(
        /** Bhinnashtakavarga: planet → bindus per sign (index 0 = Aries). */
        val bav: Map<Planet, IntArray>,
        /** Sarvashtakavarga per sign (index 0 = Aries). Always sums to 337. */
        val sav: IntArray,
    )

    fun compute(signs: Map<Planet, Sign>, lagna: Sign): Result {
        val contributors: List<Sign> = Planet.SEVEN.map { signs.getValue(it) } + lagna
        val bav = Planet.SEVEN.associateWith { planet ->
            val bindus = IntArray(12)
            TABLE.getValue(planet).forEachIndexed { ci, houses ->
                val from = contributors[ci]
                for (h in houses) bindus[from.plus(h).ordinal]++
            }
            bindus
        }
        val sav = IntArray(12) { s -> bav.values.sumOf { it[s] } }
        return Result(bav, sav)
    }
}
