package com.jyotishcalc.engine

/** One of the eight kootas. */
data class Koota(
    val name: String,
    val measures: String,
    val groomValue: String,
    val brideValue: String,
    val score: Double,
    val max: Int,
    val note: String? = null,
)

data class ManglikStatus(val fromLagna: Boolean, val fromMoon: Boolean, val marsHouseLagna: Int, val marsHouseMoon: Int) {
    val isManglik: Boolean get() = fromLagna || fromMoon
}

data class MatchResult(
    val kootas: List<Koota>,
    val total: Double,
    val verdict: String,
    val groomManglik: ManglikStatus,
    val brideManglik: ManglikStatus,
    val manglikNote: String,
) {
    companion object { const val MAX = 36 }
}

/**
 * North Indian Ashtakoota (Guna Milan) on Moon sign and nakshatra, plus Manglik (Kuja) check.
 * Tables follow the common Parashari convention; regional traditions differ in a few cells
 * (mainly Vashya and Gana), which the UI states plainly.
 */
object Matching {
    // ---- Varna (1) ---------------------------------------------------------------------------
    private fun varna(s: Sign): Int = when (s) {                       // 4 Brahmin … 1 Shudra
        Sign.CANCER, Sign.SCORPIO, Sign.PISCES -> 4
        Sign.ARIES, Sign.LEO, Sign.SAGITTARIUS -> 3
        Sign.TAURUS, Sign.VIRGO, Sign.CAPRICORN -> 2
        else -> 1
    }
    private val VARNA_NAMES = mapOf(4 to "Brahmin", 3 to "Kshatriya", 2 to "Vaishya", 1 to "Shudra")

    // ---- Vashya (2) --------------------------------------------------------------------------
    private enum class Vashya(val label: String) { QUADRUPED("Chatushpada"), HUMAN("Manava"), WATER("Jalachara"), WILD("Vanachara"), INSECT("Keeta") }
    private fun vashya(lon: Double): Vashya {
        val s = Sign.ofLongitude(lon)
        val firstHalf = norm360(lon) % 30.0 < 15.0
        return when (s) {
            Sign.ARIES, Sign.TAURUS -> Vashya.QUADRUPED
            Sign.GEMINI, Sign.VIRGO, Sign.LIBRA, Sign.AQUARIUS -> Vashya.HUMAN
            Sign.CANCER, Sign.PISCES -> Vashya.WATER
            Sign.LEO -> Vashya.WILD
            Sign.SCORPIO -> Vashya.INSECT
            Sign.SAGITTARIUS -> if (firstHalf) Vashya.HUMAN else Vashya.QUADRUPED
            Sign.CAPRICORN -> if (firstHalf) Vashya.QUADRUPED else Vashya.WATER
        }
    }
    private val VASHYA_SCORE = arrayOf(   // rows groom, cols bride: Q, H, Wa, Wi, I
        doubleArrayOf(2.0, 1.0, 1.0, 0.5, 1.0),
        doubleArrayOf(1.0, 2.0, 0.5, 0.0, 1.0),
        doubleArrayOf(1.0, 0.5, 2.0, 1.0, 1.0),
        doubleArrayOf(0.5, 0.0, 1.0, 2.0, 0.0),
        doubleArrayOf(1.0, 1.0, 1.0, 0.0, 2.0),
    )

    // ---- Tara (3) ----------------------------------------------------------------------------
    private val TARA_NAMES = listOf("Janma", "Sampat", "Vipat", "Kshema", "Pratyari", "Sadhana", "Vadha", "Mitra", "Ati-Mitra")
    /** Tara (1..9) of [to] counted from [from], inclusive. */
    private fun tara(from: Nakshatra, to: Nakshatra): Int = ((to.ordinal - from.ordinal + 27) % 27) % 9 + 1
    private fun taraGood(t: Int) = t !in setOf(3, 5, 7)

    // ---- Yoni (4) ----------------------------------------------------------------------------
    val YONI_ANIMALS = listOf("Horse", "Elephant", "Sheep", "Serpent", "Dog", "Cat", "Rat", "Cow", "Buffalo", "Tiger", "Deer", "Monkey", "Mongoose", "Lion")
    /** Animal index per nakshatra (Ashwini … Revati). */
    private val YONI_OF = intArrayOf(0, 1, 2, 3, 3, 4, 5, 2, 5, 6, 6, 7, 8, 9, 8, 9, 10, 10, 4, 11, 12, 11, 13, 0, 13, 7, 1)
    val YONI_SCORE = arrayOf(
        intArrayOf(4, 2, 2, 3, 2, 2, 2, 1, 0, 1, 3, 3, 2, 1),
        intArrayOf(2, 4, 3, 3, 2, 2, 2, 2, 3, 1, 2, 3, 2, 0),
        intArrayOf(2, 3, 4, 2, 1, 2, 1, 3, 3, 1, 2, 0, 3, 1),
        intArrayOf(3, 3, 2, 4, 2, 1, 1, 1, 1, 2, 2, 2, 0, 2),
        intArrayOf(2, 2, 1, 2, 4, 2, 1, 2, 2, 1, 0, 2, 1, 1),
        intArrayOf(2, 2, 2, 1, 2, 4, 0, 2, 2, 1, 3, 3, 2, 1),
        intArrayOf(2, 2, 1, 1, 1, 0, 4, 2, 2, 2, 2, 2, 1, 2),
        intArrayOf(1, 2, 3, 1, 2, 2, 2, 4, 3, 0, 3, 2, 2, 1),
        intArrayOf(0, 3, 3, 1, 2, 2, 2, 3, 4, 1, 2, 2, 2, 1),
        intArrayOf(1, 1, 1, 2, 1, 1, 2, 0, 1, 4, 1, 1, 2, 1),
        intArrayOf(3, 2, 2, 2, 0, 3, 2, 3, 2, 1, 4, 2, 2, 1),
        intArrayOf(3, 3, 0, 2, 2, 3, 2, 2, 2, 1, 2, 4, 3, 2),
        intArrayOf(2, 2, 3, 0, 1, 2, 1, 2, 2, 2, 2, 3, 4, 2),
        intArrayOf(1, 0, 1, 2, 1, 1, 2, 1, 1, 1, 1, 2, 2, 4),
    )
    fun yoniOf(n: Nakshatra) = YONI_ANIMALS[YONI_OF[n.ordinal]]

    // ---- Graha Maitri (5) --------------------------------------------------------------------
    private fun maitri(a: Planet, b: Planet): Double {
        if (a == b) return 5.0
        val r1 = Dignities.naturalRelation(a, b)
        val r2 = Dignities.naturalRelation(b, a)
        val pair = setOf(r1, r2)
        return when {
            r1 == Dignity.FRIEND && r2 == Dignity.FRIEND -> 5.0
            pair == setOf(Dignity.FRIEND, Dignity.NEUTRAL) -> 4.0
            r1 == Dignity.NEUTRAL && r2 == Dignity.NEUTRAL -> 3.0
            pair == setOf(Dignity.FRIEND, Dignity.ENEMY) -> 1.0
            pair == setOf(Dignity.NEUTRAL, Dignity.ENEMY) -> 0.5
            else -> 0.0
        }
    }

    // ---- Gana (6) ----------------------------------------------------------------------------
    private val GANA_NAMES = listOf("Deva", "Manushya", "Rakshasa")
    /** 0 Deva, 1 Manushya, 2 Rakshasa per nakshatra. */
    val GANA_OF = intArrayOf(0, 1, 2, 1, 0, 1, 0, 0, 2, 2, 1, 1, 0, 2, 0, 2, 0, 2, 2, 1, 1, 0, 2, 2, 1, 1, 0)
    private val GANA_SCORE = arrayOf(      // rows groom, cols bride
        doubleArrayOf(6.0, 6.0, 1.0),
        doubleArrayOf(5.0, 6.0, 0.0),
        doubleArrayOf(1.0, 0.0, 6.0),
    )

    // ---- Nadi (8) ----------------------------------------------------------------------------
    private val NADI_NAMES = listOf("Adi", "Madhya", "Antya")
    private val NADI_PATTERN = intArrayOf(0, 1, 2, 2, 1, 0)
    fun nadiOf(n: Nakshatra) = NADI_PATTERN[n.ordinal % 6]

    fun manglik(chart: NatalChart): ManglikStatus {
        val mars = chart.grahas.getValue(Planet.MARS).sign
        val fromL = houseFrom(chart.lagna, mars)
        val fromM = houseFrom(chart.moon.sign, mars)
        val bad = setOf(1, 2, 4, 7, 8, 12)
        return ManglikStatus(fromL in bad, fromM in bad, fromL, fromM)
    }

    fun match(groom: NatalChart, bride: NatalChart): MatchResult {
        val gm = groom.moon.longitude; val bm = bride.moon.longitude
        val gs = Sign.ofLongitude(gm); val bs = Sign.ofLongitude(bm)
        val gn = Nakshatra.ofLongitude(gm); val bn = Nakshatra.ofLongitude(bm)

        val gv = varna(gs); val bv = varna(bs)
        val gva = vashya(gm); val bva = vashya(bm)
        val t1 = tara(bn, gn); val t2 = tara(gn, bn)          // groom from bride, bride from groom
        val gy = YONI_OF[gn.ordinal]; val by = YONI_OF[bn.ordinal]
        val gg = GANA_OF[gn.ordinal]; val bg = GANA_OF[bn.ordinal]
        val g2b = houseFrom(bs, gs); val b2g = houseFrom(gs, bs)
        val bhakootBad = setOf(g2b, b2g) in listOf(setOf(2, 12), setOf(5, 9), setOf(6, 8))
        val gNadi = nadiOf(gn); val bNadi = nadiOf(bn)
        val maitriScore = maitri(gs.lord, bs.lord)

        val bhakootNote = if (bhakootBad && (gs.lord == bs.lord || maitriScore >= 4.0))
            "Bhakoot dosha; traditionally eased because the Moon-sign lords are the same or friendly." else if (bhakootBad) "Bhakoot dosha (${minOf(g2b, b2g)}/${maxOf(g2b, b2g)} relationship)." else null
        val nadiNote = when {
            gNadi != bNadi -> null
            gn == bn && Nakshatra.padaOf(gm) != Nakshatra.padaOf(bm) -> "Nadi dosha; traditionally eased because the nakshatra is the same but the padas differ."
            gs == bs && gn != bn -> "Nadi dosha; traditionally eased because the Moon sign is the same but the nakshatras differ."
            else -> "Nadi dosha (both ${NADI_NAMES[gNadi]})."
        }

        val kootas = listOf(
            Koota("Varna", "Temperament and work ethic", VARNA_NAMES.getValue(gv), VARNA_NAMES.getValue(bv), if (gv >= bv) 1.0 else 0.0, 1),
            Koota("Vashya", "Mutual attraction and influence", gva.label, bva.label, VASHYA_SCORE[gva.ordinal][bva.ordinal], 2),
            Koota("Tara", "Birth-star harmony", TARA_NAMES[t1 - 1], TARA_NAMES[t2 - 1],
                (if (taraGood(t1)) 1.5 else 0.0) + (if (taraGood(t2)) 1.5 else 0.0), 3),
            Koota("Yoni", "Physical and instinctive compatibility", YONI_ANIMALS[gy], YONI_ANIMALS[by], YONI_SCORE[gy][by].toDouble(), 4),
            Koota("Graha Maitri", "Friendship of Moon-sign lords", gs.lord.display, bs.lord.display, maitriScore, 5),
            Koota("Gana", "Nature and temperament", GANA_NAMES[gg], GANA_NAMES[bg], GANA_SCORE[gg][bg], 6),
            Koota("Bhakoot", "Moon-sign relationship (family life)", gs.display, bs.display, if (bhakootBad) 0.0 else 7.0, 7, bhakootNote),
            Koota("Nadi", "Constitution and lineage", NADI_NAMES[gNadi], NADI_NAMES[bNadi], if (gNadi != bNadi) 8.0 else 0.0, 8, nadiNote),
        )
        val total = kootas.sumOf { it.score }
        val verdict = when {
            total < 18 -> "Below 18: traditionally not recommended without a closer look at the full charts."
            total < 25 -> "18–24: traditionally acceptable."
            total < 33 -> "25–32: traditionally a good match."
            else -> "33 or more: traditionally an excellent match."
        }
        val gM = manglik(groom); val bM = manglik(bride)
        val manglikNote = when {
            gM.isManglik && bM.isManglik -> "Both are Manglik, which tradition treats as balanced."
            !gM.isManglik && !bM.isManglik -> "Neither is Manglik."
            else -> "One partner is Manglik. Many families also check cancellations (for example Mars in its own or exaltation sign) with an astrologer."
        }
        return MatchResult(kootas, total, verdict, gM, bM, manglikNote)
    }

    fun toText(groomName: String, brideName: String, r: MatchResult): String = buildString {
        appendLine("Kundli matching (Ashtakoota): $groomName & $brideName")
        appendLine("Total: ${fmt(r.total)} / ${MatchResult.MAX}. ${r.verdict}")
        for (k in r.kootas) {
            appendLine("${k.name}: ${fmt(k.score)}/${k.max} (${k.groomValue} / ${k.brideValue})" + (k.note?.let { " - $it" } ?: ""))
        }
        appendLine("Manglik: $groomName ${if (r.groomManglik.isManglik) "yes" else "no"}, $brideName ${if (r.brideManglik.isManglik) "yes" else "no"}. ${r.manglikNote}")
        append("Calculated offline by Jyotish Calc.")
    }

    fun fmt(d: Double): String = if (d % 1.0 == 0.0) d.toInt().toString() else d.toString()
}
