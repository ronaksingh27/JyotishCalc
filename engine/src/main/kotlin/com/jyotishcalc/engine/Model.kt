package com.jyotishcalc.engine

import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset

/** Normalise any angle to [0, 360). */
fun norm360(x: Double): Double {
    val r = x % 360.0
    return if (r < 0) r + 360.0 else r
}

enum class Planet(val short: String, val swe: Int) {
    SUN("Su", 0), MOON("Mo", 1), MARS("Ma", 4), MERCURY("Me", 2),
    JUPITER("Ju", 5), VENUS("Ve", 3), SATURN("Sa", 6), RAHU("Ra", -1), KETU("Ke", -1);

    val display: String get() = name.lowercase().replaceFirstChar { it.uppercase() }

    companion object {
        /** The seven visible grahas (used by Ashtakavarga and dignities). */
        val SEVEN = listOf(SUN, MOON, MARS, MERCURY, JUPITER, VENUS, SATURN)
    }
}

enum class Sign(val short: String, val lord: Planet) {
    ARIES("Ar", Planet.MARS), TAURUS("Ta", Planet.VENUS), GEMINI("Ge", Planet.MERCURY),
    CANCER("Cn", Planet.MOON), LEO("Le", Planet.SUN), VIRGO("Vi", Planet.MERCURY),
    LIBRA("Li", Planet.VENUS), SCORPIO("Sc", Planet.MARS), SAGITTARIUS("Sg", Planet.JUPITER),
    CAPRICORN("Cp", Planet.SATURN), AQUARIUS("Aq", Planet.SATURN), PISCES("Pi", Planet.JUPITER);

    val number: Int get() = ordinal + 1
    val isOdd: Boolean get() = ordinal % 2 == 0           // Aries = 1st = odd
    val isMovable: Boolean get() = ordinal % 3 == 0       // Ar, Cn, Li, Cp
    val isFixed: Boolean get() = ordinal % 3 == 1         // Ta, Le, Sc, Aq
    val isDual: Boolean get() = ordinal % 3 == 2          // Ge, Vi, Sg, Pi
    val display: String get() = name.lowercase().replaceFirstChar { it.uppercase() }

    /** Sign that is [n] signs from this one, counting this sign as 1 (Vedic counting). */
    fun plus(n: Int): Sign = of(ordinal + n - 1)

    companion object {
        fun of(index: Int): Sign = entries[((index % 12) + 12) % 12]
        fun ofLongitude(lon: Double): Sign = of((norm360(lon) / 30.0).toInt())
    }
}

/** House number (1..12) of [target] counted from [from], inclusive. */
fun houseFrom(from: Sign, target: Sign): Int = ((target.ordinal - from.ordinal + 12) % 12) + 1

enum class Nakshatra(val lord: Planet) {
    ASHWINI(Planet.KETU), BHARANI(Planet.VENUS), KRITTIKA(Planet.SUN), ROHINI(Planet.MOON),
    MRIGASHIRA(Planet.MARS), ARDRA(Planet.RAHU), PUNARVASU(Planet.JUPITER), PUSHYA(Planet.SATURN),
    ASHLESHA(Planet.MERCURY), MAGHA(Planet.KETU), PURVA_PHALGUNI(Planet.VENUS),
    UTTARA_PHALGUNI(Planet.SUN), HASTA(Planet.MOON), CHITRA(Planet.MARS), SWATI(Planet.RAHU),
    VISHAKHA(Planet.JUPITER), ANURADHA(Planet.SATURN), JYESHTHA(Planet.MERCURY), MULA(Planet.KETU),
    PURVA_ASHADHA(Planet.VENUS), UTTARA_ASHADHA(Planet.SUN), SHRAVANA(Planet.MOON),
    DHANISHTA(Planet.MARS), SHATABHISHA(Planet.RAHU), PURVA_BHADRAPADA(Planet.JUPITER),
    UTTARA_BHADRAPADA(Planet.SATURN), REVATI(Planet.MERCURY);

    val display: String
        get() = name.split('_').joinToString(" ") { it.lowercase().replaceFirstChar(Char::uppercase) }

    companion object {
        const val SPAN = 360.0 / 27.0            // 13°20'
        const val PADA_SPAN = SPAN / 4.0         // 3°20'
        // Multiply before dividing so exact boundaries (e.g. 120° = Magha pada 1) stay exact.
        fun ofLongitude(lon: Double): Nakshatra = entries[(norm360(lon) * 27.0 / 360.0).toInt().coerceIn(0, 26)]
        fun padaOf(lon: Double): Int = ((norm360(lon) * 108.0 / 360.0).toInt().coerceIn(0, 107) % 4) + 1
        /** Fraction (0..1) of the nakshatra already traversed. */
        fun elapsedFraction(lon: Double): Double {
            val x = norm360(lon) * 27.0 / 360.0
            return x - x.toInt()
        }
    }
}

/** Swiss Ephemeris sidereal-mode ids. */
enum class Ayanamsa(val sweId: Int, val label: String) {
    LAHIRI(1, "Lahiri (Chitrapaksha)"),
    TRUE_CHITRA(27, "True Chitra"),
    RAMAN(3, "B.V. Raman"),
    KRISHNAMURTI(5, "Krishnamurti (KP)"),
    YUKTESHWAR(7, "Sri Yukteshwar"),
}

enum class NodeType(val sweId: Int, val label: String) { MEAN(10, "Mean node"), TRUE(11, "True node") }

data class CalcConfig(
    val ayanamsa: Ayanamsa = Ayanamsa.LAHIRI,
    val nodeType: NodeType = NodeType.MEAN,
    /** Days per dasha year. 365.2425 (mean Gregorian year) is the common default; some use 365.25 or 360. */
    val dashaYearDays: Double = 365.2425,
)

/**
 * Birth data. [utcOffsetOverrideMinutes] lets the user force a fixed offset for old
 * or uncertain records (e.g. pre-1955 India local times, war time).
 */
data class BirthData(
    val name: String,
    val localDateTime: LocalDateTime,
    val zoneId: ZoneId,
    val latitude: Double,
    val longitude: Double,
    val placeName: String = "",
    val utcOffsetOverrideMinutes: Int? = null,
) {
    init {
        require(latitude in -90.0..90.0) { "Latitude out of range" }
        require(longitude in -180.0..180.0) { "Longitude out of range" }
    }

    val instant: Instant
        get() = utcOffsetOverrideMinutes?.let { localDateTime.toInstant(ZoneOffset.ofTotalSeconds(it * 60)) }
            ?: localDateTime.atZone(zoneId).toInstant()

    val effectiveZone: ZoneId
        get() = utcOffsetOverrideMinutes?.let { ZoneOffset.ofTotalSeconds(it * 60) } ?: zoneId
}

object JulianDay {
    private const val UNIX_EPOCH_JD = 2440587.5
    fun fromInstant(i: Instant): Double = UNIX_EPOCH_JD + (i.epochSecond + i.nano / 1e9) / 86400.0
    fun toInstant(jd: Double): Instant {
        val millis = Math.round((jd - UNIX_EPOCH_JD) * 86400000.0)
        return Instant.ofEpochMilli(millis)
    }
}

/** Degrees → "12°34'56"" within the sign. */
fun formatDms(lon: Double, withinSign: Boolean = true): String {
    val v = if (withinSign) norm360(lon) % 30.0 else lon
    var totalSec = Math.round(v * 3600.0)
    if (withinSign && totalSec >= 30 * 3600) totalSec = 30 * 3600 - 1
    val d = totalSec / 3600
    val m = (totalSec % 3600) / 60
    val s = totalSec % 60
    return String.format(java.util.Locale.ROOT, "%d°%02d'%02d\"", d, m, s)
}
