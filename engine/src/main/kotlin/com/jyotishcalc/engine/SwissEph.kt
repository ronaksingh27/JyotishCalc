package com.jyotishcalc.engine

/**
 * JNI bindings to the Swiss Ephemeris C library (libswe.so, built from /native).
 * Calls are serialised with a lock: each takes microseconds, and the C library keeps
 * per-thread global state (sidereal mode), so serialising is simplest and safe.
 */
object SwissEph {
    const val SEFLG_SWIEPH = 2
    const val SEFLG_MOSEPH = 4
    const val SEFLG_SPEED = 256
    const val SEFLG_SIDEREAL = 64 * 1024
    const val SE_CALC_RISE = 1
    const val SE_CALC_SET = 2
    const val SE_SUN = 0

    init {
        System.loadLibrary("swe")
    }

    @JvmStatic private external fun nSetEphePath(path: String?)
    @JvmStatic private external fun nSetSidMode(mode: Int)
    @JvmStatic private external fun nCalcUt(jdUt: Double, ipl: Int, flags: Int, out: DoubleArray): Int
    @JvmStatic private external fun nHouses(jdUt: Double, flags: Int, lat: Double, lon: Double, hsys: Int,
                                            cusps: DoubleArray, ascmc: DoubleArray): Int
    @JvmStatic private external fun nAyanamsaUt(jdUt: Double, flags: Int): Double
    @JvmStatic private external fun nRiseTrans(jdUt: Double, ipl: Int, epheFlag: Int, rsmi: Int,
                                               lon: Double, lat: Double, alt: Double): Double
    @JvmStatic private external fun nVersion(): String

    private val lock = Any()

    fun setEphePath(path: String?) = synchronized(lock) { nSetEphePath(path) }
    fun version(): String = synchronized(lock) { nVersion() }

    fun calcUt(jdUt: Double, ipl: Int, flags: Int, sidMode: Int): DoubleArray = synchronized(lock) {
        nSetSidMode(sidMode)
        val out = DoubleArray(6)
        val ret = nCalcUt(jdUt, ipl, flags, out)
        if (ret < 0) throw EphemerisException("swe_calc_ut failed for body $ipl at JD $jdUt")
        out
    }

    fun ascmc(jdUt: Double, flags: Int, sidMode: Int, lat: Double, lon: Double): DoubleArray = synchronized(lock) {
        nSetSidMode(sidMode)
        val cusps = DoubleArray(13)
        val ascmc = DoubleArray(10)
        val ret = nHouses(jdUt, flags, lat, lon, 'W'.code, cusps, ascmc)
        if (ret < 0) throw EphemerisException("swe_houses_ex failed at JD $jdUt")
        ascmc
    }

    fun ayanamsa(jdUt: Double, flags: Int, sidMode: Int): Double = synchronized(lock) {
        nSetSidMode(sidMode)
        nAyanamsaUt(jdUt, flags)
    }

    fun riseTrans(jdUt: Double, ipl: Int, epheFlag: Int, rsmi: Int, lon: Double, lat: Double): Double =
        synchronized(lock) { nRiseTrans(jdUt, ipl, epheFlag, rsmi, lon, lat, 0.0) }
}

/**
 * Production [Ephemeris]. With the .se1 files on [ephePath] precision is ~0.001";
 * without them Swiss Ephemeris falls back to its built-in Moshier model (~1").
 */
class SwissEphemeris(ephePath: String? = null) : Ephemeris {
    init {
        SwissEph.setEphePath(ephePath)
    }

    private val ephe = SwissEph.SEFLG_SWIEPH

    override fun position(jdUt: Double, planet: Planet, cfg: CalcConfig): BodyPosition {
        if (planet == Planet.KETU) {
            val r = position(jdUt, Planet.RAHU, cfg)
            return BodyPosition(norm360(r.longitude + 180.0), -r.latitude, r.speed)
        }
        val ipl = if (planet == Planet.RAHU) cfg.nodeType.sweId else planet.swe
        val x = SwissEph.calcUt(jdUt, ipl, ephe or SwissEph.SEFLG_SPEED or SwissEph.SEFLG_SIDEREAL, cfg.ayanamsa.sweId)
        return BodyPosition(norm360(x[0]), x[1], x[3])
    }

    override fun angles(jdUt: Double, lat: Double, lon: Double, cfg: CalcConfig): Angles {
        val a = SwissEph.ascmc(jdUt, SwissEph.SEFLG_SIDEREAL, cfg.ayanamsa.sweId, lat, lon)
        return Angles(norm360(a[0]), norm360(a[1]))
    }

    override fun ayanamsa(jdUt: Double, cfg: CalcConfig): Double =
        SwissEph.ayanamsa(jdUt, ephe, cfg.ayanamsa.sweId)

    override fun nextSunrise(jdUt: Double, lat: Double, lon: Double): Double? =
        SwissEph.riseTrans(jdUt, SwissEph.SE_SUN, ephe, SwissEph.SE_CALC_RISE, lon, lat).takeUnless { it.isNaN() }

    override fun nextSunset(jdUt: Double, lat: Double, lon: Double): Double? =
        SwissEph.riseTrans(jdUt, SwissEph.SE_SUN, ephe, SwissEph.SE_CALC_SET, lon, lat).takeUnless { it.isNaN() }
}
