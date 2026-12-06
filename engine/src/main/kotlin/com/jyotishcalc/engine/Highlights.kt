package com.jyotishcalc.engine

import java.time.Instant

enum class HighlightKind(val label: String) {
    NOW("Running now"), TRANSIT("Transits"), CORE("Lagna & Moon"), YOGA("Yogas"), STRENGTH("Planet strength"),
}

/**
 * One interpretation. [basis] is the exact chart fact that triggered it, so every statement
 * can be checked. Meanings are traditional Parashari themes written as tendencies, never as
 * outcomes; health, death, legal and money outcomes are deliberately not covered.
 */
data class Highlight(val kind: HighlightKind, val title: String, val text: String, val basis: String)

object Highlights {
    const val DISCLAIMER = "Traditional Parashari meanings, for reflection. Not health, legal or financial advice."

    private val KENDRA = setOf(1, 4, 7, 10)
    private val TRIKONA = setOf(1, 5, 9)
    private val DUSTHANA = setOf(6, 8, 12)

    val PLANET_THEME = mapOf(
        Planet.SUN to "Self-confidence, authority, father figures and recognition come into focus.",
        Planet.MOON to "Feelings, home, mother and public life come to the fore; comfort needs matter more.",
        Planet.MARS to "Drive, courage, siblings, property and technical work; favours decisive action, but watch impatience.",
        Planet.MERCURY to "Learning, communication, trade and friendships; good for study, writing and networking.",
        Planet.JUPITER to "Wisdom, teachers, children and faith; a time for guidance, learning and growth.",
        Planet.VENUS to "Relationships, art, comfort and beauty; partnerships and enjoyment get attention.",
        Planet.SATURN to "Duty, discipline and long-term structures; steady effort is rewarded, slowly but lastingly.",
        Planet.RAHU to "Ambition, the unfamiliar, foreign links and technology; strong desires and unconventional paths.",
        Planet.KETU to "Detachment, research and spirituality; attention turns inward and outer goals feel less pressing.",
    )

    val HOUSE_THEME = listOf(
        "self, appearance, personality", "family, speech, values", "courage, siblings, communication, short trips",
        "home, mother, inner peace, property", "creativity, children, study", "daily work, service, competition",
        "partnerships, marriage, public dealings", "transformation, research, the hidden",
        "fortune, teachers, higher learning, dharma", "career, status, public role",
        "friends, networks, aspirations", "solitude, foreign lands, letting go, spiritual practice",
    )

    private val SIGN_TRAITS = mapOf(
        Sign.ARIES to "direct, energetic and pioneering; likes to start things",
        Sign.TAURUS to "steady, patient and sensual; values comfort and reliability",
        Sign.GEMINI to "curious, versatile and talkative; learns through exchange",
        Sign.CANCER to "caring, protective and intuitive; rooted in home and family",
        Sign.LEO to "warm, confident and generous; seeks to lead and be seen",
        Sign.VIRGO to "analytical, practical and precise; improves things through detail",
        Sign.LIBRA to "diplomatic, fair and social; seeks balance and partnership",
        Sign.SCORPIO to "intense, private and determined; drawn to depth and research",
        Sign.SAGITTARIUS to "optimistic, principled and exploratory; seeks meaning",
        Sign.CAPRICORN to "disciplined, ambitious and pragmatic; builds for the long term",
        Sign.AQUARIUS to "independent, inventive and humanitarian; thinks in systems",
        Sign.PISCES to "imaginative, compassionate and spiritual; flows with circumstances",
    )

    /** Deity, symbol, keywords (traditional associations; keywords in our own words). */
    private val NAKSHATRA_INFO = mapOf(
        Nakshatra.ASHWINI to Triple("Ashwini Kumaras", "horse's head", "swift, helpful, pioneering"),
        Nakshatra.BHARANI to Triple("Yama", "yoni", "intense, responsible, transformative"),
        Nakshatra.KRITTIKA to Triple("Agni", "razor / flame", "sharp, purifying, decisive"),
        Nakshatra.ROHINI to Triple("Prajapati", "chariot", "creative, attractive, growth-minded"),
        Nakshatra.MRIGASHIRA to Triple("Soma", "deer's head", "searching, gentle, curious"),
        Nakshatra.ARDRA to Triple("Rudra", "teardrop", "stormy, insightful, renewing"),
        Nakshatra.PUNARVASU to Triple("Aditi", "quiver of arrows", "renewing, generous, hopeful"),
        Nakshatra.PUSHYA to Triple("Brihaspati", "cow's udder", "nourishing, devoted, protective"),
        Nakshatra.ASHLESHA to Triple("Nagas", "coiled serpent", "perceptive, strategic, intense"),
        Nakshatra.MAGHA to Triple("Pitris", "throne", "dignified, traditional, leading"),
        Nakshatra.PURVA_PHALGUNI to Triple("Bhaga", "front legs of a bed", "pleasure-loving, creative, relaxed"),
        Nakshatra.UTTARA_PHALGUNI to Triple("Aryaman", "back legs of a bed", "loyal, committed, supportive"),
        Nakshatra.HASTA to Triple("Savitr", "hand", "skilful, resourceful, witty"),
        Nakshatra.CHITRA to Triple("Tvashtar", "bright jewel", "artistic, design-minded, brilliant"),
        Nakshatra.SWATI to Triple("Vayu", "young sprout", "independent, adaptable, flexible"),
        Nakshatra.VISHAKHA to Triple("Indra-Agni", "triumphal arch", "goal-driven, determined, competitive"),
        Nakshatra.ANURADHA to Triple("Mitra", "lotus", "friendly, devoted, cooperative"),
        Nakshatra.JYESHTHA to Triple("Indra", "earring", "senior, protective, responsible"),
        Nakshatra.MULA to Triple("Nirriti", "bunch of roots", "root-seeking, investigative, uprooting"),
        Nakshatra.PURVA_ASHADHA to Triple("Apas", "fan", "convinced, spirited, persuasive"),
        Nakshatra.UTTARA_ASHADHA to Triple("Vishvadevas", "elephant tusk", "principled, enduring, steady"),
        Nakshatra.SHRAVANA to Triple("Vishnu", "ear", "listening, learning, connecting"),
        Nakshatra.DHANISHTA to Triple("Vasus", "drum", "rhythmic, ambitious, musical"),
        Nakshatra.SHATABHISHA to Triple("Varuna", "empty circle", "private, scientific, independent"),
        Nakshatra.PURVA_BHADRAPADA to Triple("Aja Ekapada", "front of a cot", "idealistic, fiery, intense"),
        Nakshatra.UTTARA_BHADRAPADA to Triple("Ahirbudhnya", "back of a cot", "deep, wise, restrained"),
        Nakshatra.REVATI to Triple("Pushan", "fish", "gentle, nurturing, guiding"),
    )

    private val MAHAPURUSHA = mapOf(
        Planet.MARS to ("Ruchaka" to "courage, drive and leadership"),
        Planet.MERCURY to ("Bhadra" to "intellect, eloquence and business sense"),
        Planet.JUPITER to ("Hamsa" to "wisdom, ethics and respect from others"),
        Planet.VENUS to ("Malavya" to "refinement, artistic taste and comfort"),
        Planet.SATURN to ("Shasha" to "authority, discipline and organising ability"),
    )

    fun ord(n: Int): String = n.toString() + when {
        n % 100 in 11..13 -> "th"
        n % 10 == 1 -> "st"; n % 10 == 2 -> "nd"; n % 10 == 3 -> "rd"
        else -> "th"
    }

    fun compute(chart: NatalChart, transit: TransitReport?, now: Instant = Instant.now()): List<Highlight> {
        val out = mutableListOf<Highlight>()
        val ctx = Ctx(chart)
        dasha(ctx, now, out)
        transit?.let { transits(ctx, it, out) }
        core(ctx, out)
        yogas(ctx, out)
        strength(ctx, out)
        return out
    }

    private class Ctx(val c: NatalChart) {
        val lagna = c.lagna
        val g = c.grahas
        fun house(p: Planet) = g.getValue(p).house
        fun sign(p: Planet) = g.getValue(p).sign
        fun lordOf(house: Int): Planet = lagna.plus(house).lord
        fun housesRuled(p: Planet): List<Int> = (1..12).filter { lordOf(it) == p }
        fun theme(h: Int) = HOUSE_THEME[h - 1]
        fun fromMoon(p: Planet) = houseFrom(sign(Planet.MOON), sign(p))
    }

    // ---- running dasha -----------------------------------------------------------------
    private fun dasha(x: Ctx, now: Instant, out: MutableList<Highlight>) {
        val zone = x.c.birth.effectiveZone
        val date = { i: Instant -> i.atZone(zone).toLocalDate().toString() }
        val running = Vimshottari.runningAt(x.c.mahadashas, JulianDay.fromInstant(now), depth = 2)
        if (running.isEmpty()) return
        for (p in running) {
            val lord = p.lord
            val level = if (p.level == 1) "Mahadasha" else "Antardasha"
            val h = x.house(lord)
            val ruled = x.housesRuled(lord)
            val placement = "${lord.display} sits in your ${ord(h)} house (${x.theme(h)})"
            val rules = when {
                ruled.isNotEmpty() -> " and rules the ${ruled.joinToString(" and ") { ord(it) }} (${ruled.joinToString("; ") { x.theme(it) }})."
                else -> ", acting through its sign lord ${x.sign(lord).lord.display}, placed in your ${ord(x.house(x.sign(lord).lord))}."
            }
            out += Highlight(
                HighlightKind.NOW,
                "${lord.display} $level, until ${date(p.end)}",
                PLANET_THEME.getValue(lord) + " " + placement + rules,
                "${p.label} runs ${date(p.start)} to ${date(p.end)}",
            )
        }
        val ad = running.getOrNull(1) ?: return
        val next = Vimshottari.subPeriods(running[0]).firstOrNull { it.startJd >= ad.endJd - 1e-9 }
            ?: running[0].let { md -> x.c.mahadashas.firstOrNull { it.startJd >= md.endJd - 1e-9 } }
        if (next != null) {
            out += Highlight(
                HighlightKind.NOW, "Next: ${next.label} from ${date(next.start)}",
                PLANET_THEME.getValue(next.lord) + " ${next.lord.display} is in your ${ord(x.house(next.lord))} house (${x.theme(x.house(next.lord))}).",
                "Vimshottari sequence",
            )
        }
    }

    // ---- transits ------------------------------------------------------------------------
    private fun transits(x: Ctx, t: TransitReport, out: MutableList<Highlight>) {
        val pos = t.positions.associateBy { it.planet }
        val sat = pos.getValue(Planet.SATURN)
        val satBasis = "Saturn in ${sat.sign.display}, ${ord(sat.houseFromMoon)} from your Moon (${x.sign(Planet.MOON).display}); " +
            "${sat.bavBindus} of 8 bindus there"
        out += when (t.sadeSati) {
            SadeSatiPhase.RISING, SadeSatiPhase.PEAK, SadeSatiPhase.SETTING -> Highlight(
                HighlightKind.TRANSIT, "Sade Sati: ${t.sadeSati.label.substringBefore(" (").lowercase()}",
                "Saturn's 7½-year passage over your Moon sign. Traditionally a stretch of hard work, restructuring and maturing; " +
                    "steady routines and patience help most.", satBasis,
            )
            else -> when (sat.houseFromMoon) {
                8 -> Highlight(HighlightKind.TRANSIT, "Ashtama Shani",
                    "Saturn 8th from the Moon traditionally asks for patience and care with new commitments.", satBasis)
                4 -> Highlight(HighlightKind.TRANSIT, "Ardhashtama Shani",
                    "Saturn 4th from the Moon puts home life and peace of mind under pressure; keep routines simple.", satBasis)
                3, 6, 11 -> Highlight(HighlightKind.TRANSIT, "Saturn transit: supportive",
                    "Saturn in the ${ord(sat.houseFromMoon)} from the Moon is traditionally a good position: sustained effort in " +
                        "${x.theme(sat.houseFromMoon)} tends to pay off.", satBasis)
                else -> Highlight(HighlightKind.TRANSIT, "Saturn transit",
                    "Saturn is slowly working through your ${ord(sat.houseFromMoon)} from the Moon: ${x.theme(sat.houseFromMoon)}.", satBasis)
            }
        }
        val ju = pos.getValue(Planet.JUPITER)
        val juGood = ju.houseFromMoon in setOf(2, 5, 7, 9, 11)
        out += Highlight(
            HighlightKind.TRANSIT, if (juGood) "Jupiter transit: supportive" else "Jupiter transit",
            "Jupiter is in your ${ord(ju.houseFromMoon)} from the Moon (${x.theme(ju.houseFromMoon)})" +
                if (juGood) ", traditionally a favourable position for growth and good counsel." else ".",
            "Jupiter in ${ju.sign.display}${if (ju.retrograde) " (retrograde)" else ""}; ${ju.bavBindus} of 8 bindus there",
        )
        val ra = pos.getValue(Planet.RAHU)
        val ke = pos.getValue(Planet.KETU)
        out += Highlight(
            HighlightKind.TRANSIT, "Rahu–Ketu axis",
            "Ambition and restlessness around ${x.theme(ra.houseFromMoon)}; detachment around ${x.theme(ke.houseFromMoon)}.",
            "Rahu ${ord(ra.houseFromMoon)} and Ketu ${ord(ke.houseFromMoon)} from your Moon",
        )
    }

    // ---- Lagna, Lagna lord, Moon, nakshatra -------------------------------------------------
    private fun core(x: Ctx, out: MutableList<Highlight>) {
        out += Highlight(HighlightKind.CORE, "${x.lagna.display} Lagna",
            "Your outward approach is ${SIGN_TRAITS.getValue(x.lagna)}.",
            "Ascendant ${formatDms(x.c.ascendant)} ${x.lagna.display}")
        val ll = x.lagna.lord
        val lh = x.house(ll)
        out += Highlight(HighlightKind.CORE, "Lagna lord in the ${ord(lh)}",
            "Your energy naturally flows toward ${x.theme(lh)}.",
            "${ll.display} (lord of ${x.lagna.display}) in ${x.sign(ll).display}, ${ord(lh)} house")
        val moon = x.g.getValue(Planet.MOON)
        out += Highlight(HighlightKind.CORE, "Moon in ${moon.sign.display}",
            "Emotionally you are ${SIGN_TRAITS.getValue(moon.sign)}. The Moon in your ${ord(moon.house)} ties feelings to ${x.theme(moon.house)}.",
            "Moon ${formatDms(moon.longitude)} ${moon.sign.display}, ${ord(moon.house)} house")
        val (deity, symbol, keys) = NAKSHATRA_INFO.getValue(moon.nakshatra)
        out += Highlight(HighlightKind.CORE, "Janma nakshatra: ${moon.nakshatra.display}",
            "Keywords: $keys. Deity $deity; symbol: $symbol. Its lord ${moon.nakshatra.lord.display} began your dasha sequence.",
            "Moon in ${moon.nakshatra.display} pada ${moon.pada}")
    }

    // ---- yogas ---------------------------------------------------------------------------
    private fun yogas(x: Ctx, out: MutableList<Highlight>) {
        val moonSign = x.sign(Planet.MOON)
        fun y(title: String, text: String, basis: String) { out += Highlight(HighlightKind.YOGA, title, text, basis) }

        val juFromMoon = houseFrom(moonSign, x.sign(Planet.JUPITER))
        if (juFromMoon in KENDRA) y("Gajakesari yoga",
            "Traditionally gives sound judgment, resilience and the respect of others.",
            "Jupiter ${ord(juFromMoon)} from the Moon (a kendra)")

        val me = x.g.getValue(Planet.MERCURY)
        if (x.sign(Planet.SUN) == me.sign && !me.combust) y("Budhaditya yoga",
            "Traditionally sharp intellect and articulate expression.",
            "Sun and Mercury together in ${me.sign.display}, Mercury not combust")

        for ((p, nameTheme) in MAHAPURUSHA) {
            val gi = x.g.getValue(p)
            if (gi.house in KENDRA && gi.dignity in setOf(Dignity.EXALTED, Dignity.MOOLATRIKONA, Dignity.OWN)) {
                y("${nameTheme.first} yoga (Pancha Mahapurusha)", "Traditionally brings ${nameTheme.second}.",
                    "${p.display} ${gi.dignity.label.lowercase()} in ${gi.sign.display}, ${ord(gi.house)} house (a kendra)")
            }
        }

        if (x.sign(Planet.MOON) == x.sign(Planet.MARS)) y("Chandra-Mangala yoga",
            "Feelings fuel initiative: enterprising and quick to act on what matters emotionally.",
            "Moon and Mars together in ${moonSign.display}")

        // Yogakaraka: one planet owning both a kendra and a trikona other than the 1st.
        for (p in Planet.SEVEN) {
            val r = x.housesRuled(p)
            val k = r.filter { it in KENDRA && it != 1 }
            val t = r.filter { it in TRIKONA && it != 1 }
            if (k.isNotEmpty() && t.isNotEmpty()) y("${p.display} is your yogakaraka",
                "Ruling both a kendra and a trikona, its periods and placements are traditionally constructive.",
                "${p.display} rules the ${ord(k.first())} and ${ord(t.first())} from ${x.lagna.display} Lagna; sits in the ${ord(x.house(p))}")
        }

        // Raja yoga: a kendra lord and a different trikona lord in the same sign (all pairs in one item).
        val seen = mutableSetOf<Set<Planet>>()
        val raja = mutableListOf<String>()
        for (k in KENDRA) for (t in TRIKONA) {
            val a = x.lordOf(k); val b = x.lordOf(t)
            if (a == b || x.sign(a) != x.sign(b) || !seen.add(setOf(a, b))) continue
            raja += "${a.display} (lord of ${ord(k)}) with ${b.display} (lord of ${ord(t)}) in the ${ord(x.house(a))}"
        }
        if (raja.isNotEmpty()) y("Raja yoga",
            "Lords of a kendra and a trikona join, traditionally supporting status and achievement, especially in their dashas.",
            raja.joinToString("; "))

        // Viparita raja yoga: a dusthana lord placed in another dusthana.
        val viparita = DUSTHANA.mapNotNull { d ->
            val l = x.lordOf(d); val h = x.house(l)
            if (h in DUSTHANA && h != d) "${l.display}, lord of the ${ord(d)}, sits in the ${ord(h)}" else null
        }.distinct()
        if (viparita.isNotEmpty()) y("Viparita raja yoga",
            "Traditionally, setbacks in one area tend to turn into gains of position later.", viparita.joinToString("; "))

        // Parivartana: two planets in each other's signs.
        val sev = Planet.SEVEN
        for (i in sev.indices) for (j in i + 1 until sev.size) {
            val a = sev[i]; val b = sev[j]
            if (x.sign(a).lord == b && x.sign(b).lord == a) y("Parivartana (exchange) yoga",
                "${a.display} and ${b.display} exchange signs, linking ${x.theme(x.house(a))} with ${x.theme(x.house(b))}.",
                "${a.display} in ${x.sign(a).display} (${ord(x.house(a))}), ${b.display} in ${x.sign(b).display} (${ord(x.house(b))})")
        }

        // Neecha bhanga: debilitation cancelled by the debilitation-sign lord or exaltation-sign lord in a kendra.
        for (p in Planet.SEVEN) {
            val gi = x.g.getValue(p)
            if (gi.dignity != Dignity.DEBILITATED) continue
            val ex = Dignities.exaltationSign(p) ?: continue
            val cancellers = listOf(gi.sign.lord, ex.lord).distinct().filter { c ->
                x.house(c) in KENDRA || houseFrom(moonSign, x.sign(c)) in KENDRA
            }
            if (cancellers.isNotEmpty()) y("Neecha bhanga (${p.display})",
                "${p.display} is debilitated, but the debilitation is traditionally cancelled, often giving strength after early struggle.",
                "${cancellers.joinToString { it.display }} in a kendra from the Lagna or Moon")
        }
    }

    // ---- strengths -----------------------------------------------------------------------
    private fun strength(x: Ctx, out: MutableList<Highlight>) {
        val d9 = x.c.varga(Varga.D9)
        val d1 = x.c.varga(Varga.D1)
        val strong = mutableListOf<String>()
        val weak = mutableListOf<String>()
        for (p in Planet.entries) {
            val gi = x.g.getValue(p)
            val notes = mutableListOf<String>()
            when (gi.dignity) {
                Dignity.EXALTED, Dignity.MOOLATRIKONA, Dignity.OWN -> notes += "${gi.dignity.label.lowercase()} in ${gi.sign.display}"
                else -> {}
            }
            if (d9.vargottama(d1, p)) notes += "vargottama"
            if (notes.isNotEmpty()) strong += "${p.display}: ${notes.joinToString(", ")}"
            val w = mutableListOf<String>()
            if (gi.dignity == Dignity.DEBILITATED) w += "debilitated in ${gi.sign.display}"
            if (gi.combust) w += "combust"
            if (w.isNotEmpty()) weak += "${p.display}: ${w.joinToString(", ")}"
        }
        if (strong.isNotEmpty()) out += Highlight(HighlightKind.STRENGTH, "Well-placed planets",
            "These deliver their themes more easily, especially during their dashas.", strong.joinToString("; "))
        if (weak.isNotEmpty()) out += Highlight(HighlightKind.STRENGTH, "Planets that need support",
            "Their themes take more effort; check yogas above for any cancellation.", weak.joinToString("; "))
    }
}
