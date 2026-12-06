package com.jyotishcalc.engine

/** Raw sidereal position of one body. */
data class BodyPosition(val longitude: Double, val latitude: Double, val speed: Double) {
    val isRetrograde: Boolean get() = speed < 0
}

data class Angles(val ascendant: Double, val mc: Double)

/**
 * Astronomy back end. The production implementation is [SwissEphemeris]; keeping this
 * an interface lets every astrology rule be unit-tested without native code.
 */
interface Ephemeris {
    /** Sidereal ecliptic position. Ketu is derived by callers (Rahu + 180°). */
    fun position(jdUt: Double, planet: Planet, cfg: CalcConfig): BodyPosition
    fun angles(jdUt: Double, lat: Double, lon: Double, cfg: CalcConfig): Angles
    fun ayanamsa(jdUt: Double, cfg: CalcConfig): Double
    /** Next sunrise / sunset strictly after [jdUt], or null at polar latitudes. */
    fun nextSunrise(jdUt: Double, lat: Double, lon: Double): Double?
    fun nextSunset(jdUt: Double, lat: Double, lon: Double): Double?
}

class EphemerisException(msg: String) : RuntimeException(msg)
