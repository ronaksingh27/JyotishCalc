package com.jyotishcalc.engine

import java.time.DayOfWeek
import java.time.Instant

data class Panchang(
    val tithi: Int,            // 1..30 (1–15 Shukla, 16–30 Krishna)
    val tithiName: String,
    val paksha: String,
    val tithiElapsed: Double,  // 0..1 fraction of current tithi
    val vara: String,          // Vedic weekday (changes at sunrise)
    val varaLord: Planet,
    val nakshatra: Nakshatra,
    val nakshatraPada: Int,
    val yoga: String,
    val karana: String,
    val sunrise: Instant?,
    val sunset: Instant?,
)

object PanchangCalc {
    private val TITHIS = listOf(
        "Pratipada", "Dwitiya", "Tritiya", "Chaturthi", "Panchami", "Shashthi", "Saptami",
        "Ashtami", "Navami", "Dashami", "Ekadashi", "Dwadashi", "Trayodashi", "Chaturdashi",
    )
    private val YOGAS = listOf(
        "Vishkambha", "Priti", "Ayushman", "Saubhagya", "Shobhana", "Atiganda", "Sukarma",
        "Dhriti", "Shula", "Ganda", "Vriddhi", "Dhruva", "Vyaghata", "Harshana", "Vajra",
        "Siddhi", "Vyatipata", "Variyan", "Parigha", "Shiva", "Siddha", "Sadhya", "Shubha",
        "Shukla", "Brahma", "Indra", "Vaidhriti",
    )
    private val MOVABLE_KARANAS = listOf("Bava", "Balava", "Kaulava", "Taitila", "Gara", "Vanija", "Vishti")
    private val VARAS = mapOf(
        DayOfWeek.SUNDAY to ("Ravivara" to Planet.SUN), DayOfWeek.MONDAY to ("Somavara" to Planet.MOON),
        DayOfWeek.TUESDAY to ("Mangalavara" to Planet.MARS), DayOfWeek.WEDNESDAY to ("Budhavara" to Planet.MERCURY),
        DayOfWeek.THURSDAY to ("Guruvara" to Planet.JUPITER), DayOfWeek.FRIDAY to ("Shukravara" to Planet.VENUS),
        DayOfWeek.SATURDAY to ("Shanivara" to Planet.SATURN),
    )

    fun tithiName(t: Int): String = when (t) {
        15 -> "Purnima"
        30 -> "Amavasya"
        else -> TITHIS[(t - 1) % 15]
    }

    fun karanaName(index: Int): String = when (index) {    // index 0..59 = half-tithis
        0 -> "Kimstughna"
        57 -> "Shakuni"
        58 -> "Chatushpada"
        59 -> "Naga"
        else -> MOVABLE_KARANAS[(index - 1) % 7]
    }

    fun compute(eph: Ephemeris, jdUt: Double, lat: Double, lon: Double, zone: java.time.ZoneId, cfg: CalcConfig): Panchang {
        val sun = eph.position(jdUt, Planet.SUN, cfg).longitude
        val moon = eph.position(jdUt, Planet.MOON, cfg).longitude
        val elong = norm360(moon - sun)
        val tithi = (elong / 12.0).toInt() + 1
        val yoga = (norm360(sun + moon) * 27.0 / 360.0).toInt().coerceIn(0, 26)
        val karana = (elong / 6.0).toInt().coerceIn(0, 59)

        // Vedic day runs sunrise → sunrise: find the sunrise that began "today".
        val localDate = JulianDay.toInstant(jdUt).atZone(zone).toLocalDate()
        val midnightJd = JulianDay.fromInstant(localDate.atStartOfDay(zone).toInstant())
        val todayRise = eph.nextSunrise(midnightJd, lat, lon)
        val beforeSunrise = todayRise != null && jdUt < todayRise
        val varaDay = if (beforeSunrise) localDate.minusDays(1).dayOfWeek else localDate.dayOfWeek
        val riseForDay = if (beforeSunrise) eph.nextSunrise(midnightJd - 1.0, lat, lon) else todayRise
        val set = riseForDay?.let { eph.nextSunset(it, lat, lon) }
        val (varaName, varaLord) = VARAS.getValue(varaDay)

        return Panchang(
            tithi = tithi,
            tithiName = tithiName(tithi),
            paksha = if (tithi <= 15) "Shukla" else "Krishna",
            tithiElapsed = (elong % 12.0) / 12.0,
            vara = varaName,
            varaLord = varaLord,
            nakshatra = Nakshatra.ofLongitude(moon),
            nakshatraPada = Nakshatra.padaOf(moon),
            yoga = YOGAS[yoga],
            karana = karanaName(karana),
            sunrise = riseForDay?.let(JulianDay::toInstant),
            sunset = set?.let(JulianDay::toInstant),
        )
    }
}
