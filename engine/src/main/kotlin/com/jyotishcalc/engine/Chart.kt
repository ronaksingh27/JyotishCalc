package com.jyotishcalc.engine

data class GrahaInfo(
    val planet: Planet,
    val longitude: Double,          // sidereal, 0..360
    val speed: Double,              // deg/day
    val sign: Sign,
    val house: Int,                 // whole-sign house from Lagna
    val nakshatra: Nakshatra,
    val pada: Int,
    val dignity: Dignity,
    val retrograde: Boolean,
    val combust: Boolean,
) {
    val degreeInSign: Double get() = longitude % 30.0
}

data class NatalChart(
    val birth: BirthData,
    val config: CalcConfig,
    val jdUt: Double,
    val ayanamsa: Double,
    val ascendant: Double,
    val mc: Double,
    val grahas: Map<Planet, GrahaInfo>,
    val panchang: Panchang,
    val mahadashas: List<DashaPeriod>,
    val dashaBalance: Vimshottari.Balance,
    val ashtakavarga: Ashtakavarga.Result,
) {
    val lagna: Sign get() = Sign.ofLongitude(ascendant)
    val moon: GrahaInfo get() = grahas.getValue(Planet.MOON)

    /** Varga sign of every graha plus the Lagna ("As") for any divisional chart. */
    fun varga(v: Varga): VargaChart =
        VargaChart(v, v.signOf(ascendant), grahas.mapValues { v.signOf(it.value.longitude) })

    /** Planets grouped by the whole-sign house they occupy (1..12). */
    fun houseOccupants(): Map<Int, List<Planet>> = grahas.values.groupBy({ it.house }, { it.planet })
}

data class VargaChart(val varga: Varga, val lagna: Sign, val signs: Map<Planet, Sign>) {
    fun planetsIn(sign: Sign): List<Planet> = signs.filterValues { it == sign }.keys.sortedBy { it.ordinal }
    /** True when [p] occupies the same sign here as in the Rasi chart [d1]. */
    fun vargottama(d1: VargaChart, p: Planet) = varga != Varga.D1 && signs[p] == d1.signs[p]
}

class ChartCalculator(private val eph: Ephemeris) {

    fun natal(birth: BirthData, cfg: CalcConfig = CalcConfig()): NatalChart {
        val jd = JulianDay.fromInstant(birth.instant)
        val angles = eph.angles(jd, birth.latitude, birth.longitude, cfg)
        val lagna = Sign.ofLongitude(angles.ascendant)
        val raw = Planet.entries.associateWith { eph.position(jd, it, cfg) }
        val sunLon = raw.getValue(Planet.SUN).longitude

        val grahas = raw.mapValues { (p, pos) ->
            val sign = Sign.ofLongitude(pos.longitude)
            // Nodes always move retrograde on average; mean node speed is always negative.
            val retro = pos.isRetrograde && p != Planet.SUN && p != Planet.MOON
            GrahaInfo(
                planet = p, longitude = pos.longitude, speed = pos.speed, sign = sign,
                house = houseFrom(lagna, sign),
                nakshatra = Nakshatra.ofLongitude(pos.longitude), pada = Nakshatra.padaOf(pos.longitude),
                dignity = Dignities.of(p, pos.longitude), retrograde = retro,
                combust = Dignities.isCombust(p, pos.longitude, sunLon, retro),
            )
        }
        val moonLon = grahas.getValue(Planet.MOON).longitude
        return NatalChart(
            birth = birth, config = cfg, jdUt = jd,
            ayanamsa = eph.ayanamsa(jd, cfg),
            ascendant = angles.ascendant, mc = angles.mc, grahas = grahas,
            panchang = PanchangCalc.compute(eph, jd, birth.latitude, birth.longitude, birth.effectiveZone, cfg),
            mahadashas = Vimshottari.mahadashas(moonLon, jd, cfg),
            dashaBalance = Vimshottari.balanceAtBirth(moonLon),
            ashtakavarga = Ashtakavarga.compute(grahas.mapValues { it.value.sign }, lagna),
        )
    }
}
