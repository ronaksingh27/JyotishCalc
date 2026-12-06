package com.jyotishcalc.engine

import kotlin.math.abs

enum class Dignity(val label: String) {
    EXALTED("Exalted"), MOOLATRIKONA("Moolatrikona"), OWN("Own sign"),
    FRIEND("Friendly"), NEUTRAL("Neutral"), ENEMY("Enemy"), DEBILITATED("Debilitated"),
    NONE("—"),
}

object Dignities {
    private val exaltation = mapOf(
        Planet.SUN to Sign.ARIES, Planet.MOON to Sign.TAURUS, Planet.MARS to Sign.CAPRICORN,
        Planet.MERCURY to Sign.VIRGO, Planet.JUPITER to Sign.CANCER, Planet.VENUS to Sign.PISCES,
        Planet.SATURN to Sign.LIBRA,
    )

    /** Moolatrikona sign and degree range [from, to). */
    private val moolatrikona = mapOf(
        Planet.SUN to Triple(Sign.LEO, 0.0, 20.0),
        Planet.MOON to Triple(Sign.TAURUS, 3.0, 30.0),
        Planet.MARS to Triple(Sign.ARIES, 0.0, 12.0),
        Planet.MERCURY to Triple(Sign.VIRGO, 15.0, 20.0),
        Planet.JUPITER to Triple(Sign.SAGITTARIUS, 0.0, 10.0),
        Planet.VENUS to Triple(Sign.LIBRA, 0.0, 15.0),
        Planet.SATURN to Triple(Sign.AQUARIUS, 0.0, 20.0),
    )

    /** Naisargika (natural) friendships, BPHS. Anything not listed as friend/enemy is neutral. */
    private val friends = mapOf(
        Planet.SUN to setOf(Planet.MOON, Planet.MARS, Planet.JUPITER),
        Planet.MOON to setOf(Planet.SUN, Planet.MERCURY),
        Planet.MARS to setOf(Planet.SUN, Planet.MOON, Planet.JUPITER),
        Planet.MERCURY to setOf(Planet.SUN, Planet.VENUS),
        Planet.JUPITER to setOf(Planet.SUN, Planet.MOON, Planet.MARS),
        Planet.VENUS to setOf(Planet.MERCURY, Planet.SATURN),
        Planet.SATURN to setOf(Planet.MERCURY, Planet.VENUS),
    )
    private val enemies = mapOf(
        Planet.SUN to setOf(Planet.VENUS, Planet.SATURN),
        Planet.MOON to emptySet(),
        Planet.MARS to setOf(Planet.MERCURY),
        Planet.MERCURY to setOf(Planet.MOON),
        Planet.JUPITER to setOf(Planet.MERCURY, Planet.VENUS),
        Planet.VENUS to setOf(Planet.SUN, Planet.MOON),
        Planet.SATURN to setOf(Planet.SUN, Planet.MOON, Planet.MARS),
    )

    fun exaltationSign(p: Planet): Sign? = exaltation[p]

    /** How [of] naturally regards [toward] (Naisargika): FRIEND, NEUTRAL or ENEMY. Seven grahas only. */
    fun naturalRelation(of: Planet, toward: Planet): Dignity = when (toward) {
        in friends.getValue(of) -> Dignity.FRIEND
        in enemies.getValue(of) -> Dignity.ENEMY
        else -> Dignity.NEUTRAL
    }

    fun of(planet: Planet, siderealLon: Double): Dignity {
        val ex = exaltation[planet] ?: return Dignity.NONE   // nodes: no classical dignity
        val sign = Sign.ofLongitude(siderealLon)
        val deg = norm360(siderealLon) % 30.0
        val (mtSign, from, to) = moolatrikona.getValue(planet)
        // Moon (Taurus) and Mercury (Virgo) share exaltation and moolatrikona signs:
        // exaltation then covers only the degrees before the moolatrikona zone.
        if (sign == ex && !(mtSign == ex && deg >= from)) return Dignity.EXALTED
        if (sign == ex.plus(7)) return Dignity.DEBILITATED
        if (sign == mtSign && deg >= from && deg < to) return Dignity.MOOLATRIKONA
        val lord = sign.lord
        if (lord == planet) return Dignity.OWN
        return when (lord) {
            in friends.getValue(planet) -> Dignity.FRIEND
            in enemies.getValue(planet) -> Dignity.ENEMY
            else -> Dignity.NEUTRAL
        }
    }

    /** Combustion orbs (degrees from the Sun); smaller orbs apply to retrograde Mercury/Venus. */
    fun isCombust(planet: Planet, lon: Double, sunLon: Double, retro: Boolean): Boolean {
        val orb = when (planet) {
            Planet.MOON -> 12.0
            Planet.MARS -> 17.0
            Planet.MERCURY -> if (retro) 12.0 else 14.0
            Planet.JUPITER -> 11.0
            Planet.VENUS -> if (retro) 8.0 else 10.0
            Planet.SATURN -> 15.0
            else -> return false
        }
        val d = abs(norm360(lon - sunLon + 180.0) - 180.0)
        return d < orb
    }
}
