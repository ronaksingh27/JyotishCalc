package com.jyotishcalc.engine

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

data class Span(val start: Instant, val end: Instant) {
    operator fun contains(i: Instant) = !i.isBefore(start) && i.isBefore(end)
}

/** A panchang element in force at sunrise, when it ends, and what follows. */
data class Element(val name: String, val endsAt: Instant?, val next: String)

enum class Quality(val label: String) { GOOD("Good"), NEUTRAL("Neutral"), AVOID("Avoid") }
data class Choghadiya(val name: String, val quality: Quality, val span: Span, val night: Boolean)
data class Hora(val lord: Planet, val span: Span, val night: Boolean)

data class DayPanchang(
    val date: LocalDate,
    val sunrise: Instant,
    val sunset: Instant,
    val nextSunrise: Instant,
    val vara: String,
    val varaLord: Planet,
    val tithi: Element,
    val nakshatra: Element,
    val yoga: Element,
    val karana: Element,
    val moonSign: Sign,
    val rahuKaal: Span,
    val yamaganda: Span,
    val gulika: Span,
    val abhijit: Span,
    val choghadiya: List<Choghadiya>,
    val horas: List<Hora>,
)

/**
 * Panchang for a calendar date at a place: elements in force at local sunrise (with end times),
 * and the sunrise-based time divisions people check daily.
 */
object DailyPanchangCalc {
    private val VARAS = mapOf(
        DayOfWeek.SUNDAY to ("Ravivara" to Planet.SUN), DayOfWeek.MONDAY to ("Somavara" to Planet.MOON),
        DayOfWeek.TUESDAY to ("Mangalavara" to Planet.MARS), DayOfWeek.WEDNESDAY to ("Budhavara" to Planet.MERCURY),
        DayOfWeek.THURSDAY to ("Guruvara" to Planet.JUPITER), DayOfWeek.FRIDAY to ("Shukravara" to Planet.VENUS),
        DayOfWeek.SATURDAY to ("Shanivara" to Planet.SATURN),
    )
    // 1-based eighth of daytime, by weekday (Sunday first).
    private val RAHU = mapOf(DayOfWeek.SUNDAY to 8, DayOfWeek.MONDAY to 2, DayOfWeek.TUESDAY to 7, DayOfWeek.WEDNESDAY to 5,
        DayOfWeek.THURSDAY to 6, DayOfWeek.FRIDAY to 4, DayOfWeek.SATURDAY to 3)
    private val YAMA = mapOf(DayOfWeek.SUNDAY to 5, DayOfWeek.MONDAY to 4, DayOfWeek.TUESDAY to 3, DayOfWeek.WEDNESDAY to 2,
        DayOfWeek.THURSDAY to 1, DayOfWeek.FRIDAY to 7, DayOfWeek.SATURDAY to 6)
    private val GULIKA = mapOf(DayOfWeek.SUNDAY to 7, DayOfWeek.MONDAY to 6, DayOfWeek.TUESDAY to 5, DayOfWeek.WEDNESDAY to 4,
        DayOfWeek.THURSDAY to 3, DayOfWeek.FRIDAY to 2, DayOfWeek.SATURDAY to 1)

    /** Choghadiya cycle; each weekday's day starts with its lord's choghadiya. */
    private val CHOG = listOf("Udveg" to Quality.AVOID, "Char" to Quality.NEUTRAL, "Labh" to Quality.GOOD,
        "Amrit" to Quality.GOOD, "Kaal" to Quality.AVOID, "Shubh" to Quality.GOOD, "Rog" to Quality.AVOID)
    private val CHOG_START = mapOf(Planet.SUN to 0, Planet.VENUS to 1, Planet.MERCURY to 2, Planet.MOON to 3,
        Planet.SATURN to 4, Planet.JUPITER to 5, Planet.MARS to 6)

    /** Chaldean order used for horas. */
    private val HORA_ORDER = listOf(Planet.SUN, Planet.VENUS, Planet.MERCURY, Planet.MOON, Planet.SATURN, Planet.JUPITER, Planet.MARS)

    private val YOGAS = listOf(
        "Vishkambha", "Priti", "Ayushman", "Saubhagya", "Shobhana", "Atiganda", "Sukarma", "Dhriti", "Shula", "Ganda",
        "Vriddhi", "Dhruva", "Vyaghata", "Harshana", "Vajra", "Siddhi", "Vyatipata", "Variyan", "Parigha", "Shiva",
        "Siddha", "Sadhya", "Shubha", "Shukla", "Brahma", "Indra", "Vaidhriti",
    )

    /** Returns null at latitudes where the Sun does not rise or set that day. */
    fun compute(eph: Ephemeris, date: LocalDate, lat: Double, lon: Double, zone: ZoneId, cfg: CalcConfig): DayPanchang? {
        val midnight = JulianDay.fromInstant(date.atStartOfDay(zone).toInstant())
        val rise = eph.nextSunrise(midnight, lat, lon) ?: return null
        val set = eph.nextSunset(rise, lat, lon) ?: return null
        val rise2 = eph.nextSunrise(set, lat, lon) ?: return null
        val day = set - rise
        val night = rise2 - set
        val dow = date.dayOfWeek
        val (vara, lord) = VARAS.getValue(dow)
        fun eighth(i: Int) = Span(inst(rise + day * (i - 1) / 8), inst(rise + day * i / 8))

        val sun = { jd: Double -> eph.position(jd, Planet.SUN, cfg).longitude }
        val moon = { jd: Double -> eph.position(jd, Planet.MOON, cfg).longitude }
        val tithiIdx = { jd: Double -> (norm360(moon(jd) - sun(jd)) / 12.0).toInt() }                 // 0..29
        val nakIdx = { jd: Double -> (moon(jd) * 27.0 / 360.0).toInt() % 27 }
        val yogaIdx = { jd: Double -> (norm360(sun(jd) + moon(jd)) * 27.0 / 360.0).toInt() % 27 }
        val karanaIdx = { jd: Double -> (norm360(moon(jd) - sun(jd)) / 6.0).toInt() }                // 0..59

        fun tithiName(i: Int) = (if (i < 15) "Shukla " else "Krishna ") + PanchangCalc.tithiName(i + 1)
        val chog = buildList {
            val d0 = CHOG_START.getValue(lord)
            for (k in 0 until 8) {
                val (n, q) = CHOG[(d0 + k) % 7]
                add(Choghadiya(n, q, Span(inst(rise + day * k / 8), inst(rise + day * (k + 1) / 8)), false))
            }
            val n0 = (d0 + 5) % 7
            for (k in 0 until 8) {
                val (n, q) = CHOG[((n0 - 2 * k) % 7 + 7) % 7]
                add(Choghadiya(n, q, Span(inst(set + night * k / 8), inst(set + night * (k + 1) / 8)), true))
            }
        }
        val horas = buildList {
            val h0 = HORA_ORDER.indexOf(lord)
            for (k in 0 until 24) {
                val span = if (k < 12) Span(inst(rise + day * k / 12), inst(rise + day * (k + 1) / 12))
                else Span(inst(set + night * (k - 12) / 12), inst(set + night * (k - 11) / 12))
                add(Hora(HORA_ORDER[(h0 + k) % 7], span, k >= 12))
            }
        }
        return DayPanchang(
            date = date, sunrise = inst(rise), sunset = inst(set), nextSunrise = inst(rise2),
            vara = vara, varaLord = lord,
            tithi = element(rise, tithiIdx, 30, ::tithiName),
            nakshatra = element(rise, nakIdx, 27) { Nakshatra.entries[it].display },
            yoga = element(rise, yogaIdx, 27) { YOGAS[it] },
            karana = element(rise, karanaIdx, 60) { PanchangCalc.karanaName(it) },
            moonSign = Sign.ofLongitude(moon(rise)),
            rahuKaal = eighth(RAHU.getValue(dow)), yamaganda = eighth(YAMA.getValue(dow)), gulika = eighth(GULIKA.getValue(dow)),
            abhijit = Span(inst(rise + day * 7 / 15), inst(rise + day * 8 / 15)),
            choghadiya = chog, horas = horas,
        )
    }

    /** Value at [jd]; end found by hourly scan then bisection to under a minute. */
    private fun element(jd: Double, idx: (Double) -> Int, count: Int, name: (Int) -> String): Element {
        val i0 = idx(jd)
        var t = jd
        var end: Double? = null
        while (t < jd + 2.0) {                     // every element changes within ~1.1 days
            val t2 = t + 1.0 / 24
            if (idx(t2) != i0) {
                var lo = t; var hi = t2
                while (hi - lo > 1.0 / 1440) { val m = (lo + hi) / 2; if (idx(m) == i0) lo = m else hi = m }
                end = hi; break
            }
            t = t2
        }
        return Element(name(i0), end?.let(::inst), name((i0 + 1) % count))
    }

    private fun inst(jd: Double) = JulianDay.toInstant(jd)
}
