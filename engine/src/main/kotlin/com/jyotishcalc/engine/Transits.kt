package com.jyotishcalc.engine

import java.time.Instant

data class TransitPosition(
    val planet: Planet,
    val longitude: Double,
    val sign: Sign,
    val nakshatra: Nakshatra,
    val pada: Int,
    val retrograde: Boolean,
    val houseFromLagna: Int,
    val houseFromMoon: Int,
    /** Sarvashtakavarga bindus of the transited sign in the natal chart (0–56; 28+ is supportive). */
    val savBindus: Int,
    /** Bhinnashtakavarga bindus of this planet in the transited sign (0–8; 4+ is supportive). */
    val bavBindus: Int?,
)

data class Ingress(val planet: Planet, val at: Instant, val from: Sign, val to: Sign)

enum class SadeSatiPhase(val label: String) {
    NONE("Not running"), RISING("Rising phase (12th from Moon)"),
    PEAK("Peak phase (over Moon)"), SETTING("Setting phase (2nd from Moon)"),
}

data class TransitReport(
    val at: Instant,
    val positions: List<TransitPosition>,
    val sadeSati: SadeSatiPhase,
    /** Saturn in 4th or 8th from Moon (Ardhashtama / Ashtama Shani). */
    val kantakaShani: String?,
    val upcomingIngresses: List<Ingress>,
)

class TransitCalculator(private val eph: Ephemeris) {

    fun report(natal: NatalChart, at: Instant, ingressDays: Int = 365): TransitReport {
        val cfg = natal.config
        val jd = JulianDay.fromInstant(at)
        val moonSign = natal.moon.sign
        val positions = Planet.entries.map { p ->
            val pos = eph.position(jd, p, cfg)
            val sign = Sign.ofLongitude(pos.longitude)
            TransitPosition(
                planet = p, longitude = pos.longitude, sign = sign,
                nakshatra = Nakshatra.ofLongitude(pos.longitude), pada = Nakshatra.padaOf(pos.longitude),
                retrograde = pos.isRetrograde && p != Planet.SUN && p != Planet.MOON,
                houseFromLagna = houseFrom(natal.lagna, sign),
                houseFromMoon = houseFrom(moonSign, sign),
                savBindus = natal.ashtakavarga.sav[sign.ordinal],
                bavBindus = natal.ashtakavarga.bav[p]?.get(sign.ordinal),
            )
        }
        val saturnFromMoon = positions.first { it.planet == Planet.SATURN }.houseFromMoon
        val sadeSati = when (saturnFromMoon) {
            12 -> SadeSatiPhase.RISING; 1 -> SadeSatiPhase.PEAK; 2 -> SadeSatiPhase.SETTING
            else -> SadeSatiPhase.NONE
        }
        val kantaka = when (saturnFromMoon) {
            4 -> "Ardhashtama Shani (Saturn 4th from Moon)"
            8 -> "Ashtama Shani (Saturn 8th from Moon)"
            else -> null
        }
        return TransitReport(at, positions, sadeSati, kantaka, ingresses(jd, jd + ingressDays, cfg))
    }

    /**
     * Sign changes of all grahas except the Moon in [fromJd, toJd]. Scans daily and refines
     * each crossing by bisection to under a minute, so retrograde re-entries are included.
     */
    fun ingresses(fromJd: Double, toJd: Double, cfg: CalcConfig): List<Ingress> {
        val out = mutableListOf<Ingress>()
        for (p in Planet.entries) {
            if (p == Planet.MOON || p == Planet.KETU) continue   // Ketu mirrors Rahu
            var t = fromJd
            var sign = Sign.ofLongitude(eph.position(t, p, cfg).longitude)
            while (t < toJd) {
                val next = minOf(t + 1.0, toJd)
                val s2 = Sign.ofLongitude(eph.position(next, p, cfg).longitude)
                if (s2 != sign) {
                    var lo = t; var hi = next
                    while (hi - lo > 1.0 / 1440.0) {
                        val mid = (lo + hi) / 2
                        if (Sign.ofLongitude(eph.position(mid, p, cfg).longitude) == sign) lo = mid else hi = mid
                    }
                    out += Ingress(p, JulianDay.toInstant(hi), sign, s2)
                    if (p == Planet.RAHU) out += Ingress(Planet.KETU, JulianDay.toInstant(hi), sign.plus(7), s2.plus(7))
                    sign = s2
                }
                t = next
            }
        }
        return out.sortedBy { it.at }
    }
}
