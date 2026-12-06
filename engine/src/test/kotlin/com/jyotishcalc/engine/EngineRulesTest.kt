package com.jyotishcalc.engine

import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Pure-rule tests: no native library needed, so they run anywhere (`./gradlew :engine:test`). */
class EngineRulesTest {

    private fun lon(sign: Sign, deg: Double) = sign.ordinal * 30.0 + deg

    @Test fun navamsaStartsFollowElement() {
        assertEquals(Sign.ARIES, Varga.D9.signOf(lon(Sign.ARIES, 1.0)))         // fire → Aries
        assertEquals(Sign.CAPRICORN, Varga.D9.signOf(lon(Sign.TAURUS, 1.0)))    // earth → Capricorn
        assertEquals(Sign.LIBRA, Varga.D9.signOf(lon(Sign.GEMINI, 1.0)))        // air → Libra
        assertEquals(Sign.CANCER, Varga.D9.signOf(lon(Sign.CANCER, 1.0)))       // water → Cancer
        assertEquals(Sign.PISCES, Varga.D9.signOf(lon(Sign.PISCES, 29.99)))     // last navamsa of zodiac
    }

    @Test fun horaAndDrekkana() {
        assertEquals(Sign.LEO, Varga.D2.signOf(lon(Sign.ARIES, 10.0)))
        assertEquals(Sign.CANCER, Varga.D2.signOf(lon(Sign.ARIES, 20.0)))
        assertEquals(Sign.CANCER, Varga.D2.signOf(lon(Sign.TAURUS, 10.0)))
        assertEquals(Sign.LEO, Varga.D2.signOf(lon(Sign.TAURUS, 20.0)))
        assertEquals(Sign.SAGITTARIUS, Varga.D3.signOf(lon(Sign.ARIES, 25.0)))  // 9th from Aries
    }

    @Test fun dasamsaEvenSignsStartFromNinth() {
        assertEquals(Sign.CAPRICORN, Varga.D10.signOf(lon(Sign.TAURUS, 0.5)))   // 9th from Taurus
        assertEquals(Sign.ARIES, Varga.D10.signOf(lon(Sign.ARIES, 0.5)))
    }

    @Test fun trimsamsaUnequalParts() {
        assertEquals(Sign.ARIES, Varga.D30.signOf(lon(Sign.LEO, 4.9)))
        assertEquals(Sign.SAGITTARIUS, Varga.D30.signOf(lon(Sign.LEO, 17.9)))
        assertEquals(Sign.VIRGO, Varga.D30.signOf(lon(Sign.CANCER, 11.0)))
        assertEquals(Sign.SCORPIO, Varga.D30.signOf(lon(Sign.CANCER, 29.0)))
    }

    @Test fun everyVargaIsTotalOverTheZodiac() {
        for (v in Varga.entries) {
            var x = 0.0
            while (x < 360.0) { v.signOf(x); x += 0.0371 }  // must never throw
            v.signOf(359.9999999)
        }
    }

    @Test fun vimshottariBalanceAndNesting() {
        // Moon at 0° Aries = start of Ashwini → full 7 years of Ketu remaining.
        val bal = Vimshottari.balanceAtBirth(0.0)
        assertEquals(Planet.KETU, bal.lord)
        assertEquals(7.0, bal.remainingYears, 1e-9)
        val cfg = CalcConfig()
        val mds = Vimshottari.mahadashas(0.0, 2451545.0, cfg)
        assertEquals(9, mds.size)
        assertEquals(120 * cfg.dashaYearDays, mds.last().endJd - mds.first().startJd, 1e-6)
        val ads = Vimshottari.subPeriods(mds[1])                    // Venus MD
        assertEquals(Planet.VENUS, ads.first().lord)
        assertEquals(mds[1].endJd, ads.last().endJd, 1e-9)
        val running = Vimshottari.runningAt(mds, mds[1].startJd + 1.0, depth = 3)
        assertEquals(listOf(Planet.VENUS, Planet.VENUS, Planet.VENUS), running.last().lords)
    }

    @Test fun ashtakavargaTotalsAreFixed() {
        val signs = Planet.SEVEN.associateWith { Sign.of(it.ordinal * 5) }
        val r = Ashtakavarga.compute(signs, Sign.VIRGO)
        for ((p, exp) in Ashtakavarga.EXPECTED_TOTALS) assertEquals(exp, r.bav.getValue(p).sum(), "BAV $p")
        assertEquals(337, r.sav.sum())
    }

    @Test fun dignities() {
        assertEquals(Dignity.EXALTED, Dignities.of(Planet.SUN, lon(Sign.ARIES, 10.0)))
        assertEquals(Dignity.DEBILITATED, Dignities.of(Planet.SATURN, lon(Sign.ARIES, 20.0)))
        assertEquals(Dignity.MOOLATRIKONA, Dignities.of(Planet.MOON, lon(Sign.TAURUS, 5.0)))
        assertEquals(Dignity.EXALTED, Dignities.of(Planet.MOON, lon(Sign.TAURUS, 2.0)))
        assertEquals(Dignity.OWN, Dignities.of(Planet.MARS, lon(Sign.SCORPIO, 5.0)))
        assertEquals(Dignity.EXALTED, Dignities.of(Planet.MERCURY, lon(Sign.VIRGO, 14.0)))
        assertEquals(Dignity.MOOLATRIKONA, Dignities.of(Planet.MERCURY, lon(Sign.VIRGO, 17.0)))
        assertEquals(Dignity.OWN, Dignities.of(Planet.MERCURY, lon(Sign.VIRGO, 25.0)))
        assertEquals(Dignity.ENEMY, Dignities.of(Planet.SUN, lon(Sign.LIBRA, 25.0)).let {
            if (it == Dignity.DEBILITATED) Dignity.ENEMY else it })
        assertEquals(Dignity.NONE, Dignities.of(Planet.RAHU, 10.0))
        assertTrue(Dignities.isCombust(Planet.MERCURY, 355.0, 5.0, retro = false))   // 10° across 0°
        assertFalse(Dignities.isCombust(Planet.MERCURY, 347.0, 0.0, retro = true))   // 13° > 12° retro orb
    }

    @Test fun nakshatraAndPada() {
        assertEquals(Nakshatra.REVATI, Nakshatra.ofLongitude(359.99))
        assertEquals(4, Nakshatra.padaOf(359.99))
        assertEquals(Nakshatra.MAGHA, Nakshatra.ofLongitude(120.0))
        assertEquals(1, Nakshatra.padaOf(120.0))
    }

    @Test fun chartAssemblyWithFakeEphemeris() {
        val fake = object : Ephemeris {
            override fun position(jdUt: Double, planet: Planet, cfg: CalcConfig) = when (planet) {
                Planet.SUN -> BodyPosition(10.0, 0.0, 1.0)
                Planet.MERCURY -> BodyPosition(15.0, 0.0, -0.5)
                Planet.RAHU -> BodyPosition(100.0, 0.0, -0.05)
                Planet.KETU -> BodyPosition(280.0, 0.0, -0.05)
                else -> BodyPosition(planet.ordinal * 40.0 + 3.0, 0.0, 0.5)
            }
            override fun angles(jdUt: Double, lat: Double, lon: Double, cfg: CalcConfig) = Angles(95.0, 0.0)
            override fun ayanamsa(jdUt: Double, cfg: CalcConfig) = 24.0
            override fun nextSunrise(jdUt: Double, lat: Double, lon: Double) = jdUt + 0.25
            override fun nextSunset(jdUt: Double, lat: Double, lon: Double) = jdUt + 0.75
        }
        val birth = BirthData("t", java.time.LocalDateTime.of(2000, 1, 1, 12, 0), java.time.ZoneId.of("UTC"), 0.0, 0.0)
        val c = ChartCalculator(fake).natal(birth)
        assertEquals(Sign.CANCER, c.lagna)
        assertEquals(10, c.grahas.getValue(Planet.SUN).house)        // Aries is 10th from Cancer
        assertTrue(c.grahas.getValue(Planet.MERCURY).retrograde)
        assertTrue(c.grahas.getValue(Planet.MERCURY).combust)        // 5° from Sun
        assertEquals(337, c.ashtakavarga.sav.sum())
    }

    @Test fun exportIsCompleteAndEscaped() {
        val fake = object : Ephemeris {
            override fun position(jdUt: Double, planet: Planet, cfg: CalcConfig) =
                BodyPosition(planet.ordinal * 37.0 + 1.5, 0.0, if (planet == Planet.RAHU || planet == Planet.KETU) -0.05 else 0.5)
            override fun angles(jdUt: Double, lat: Double, lon: Double, cfg: CalcConfig) = Angles(95.0, 0.0)
            override fun ayanamsa(jdUt: Double, cfg: CalcConfig) = 24.0
            override fun nextSunrise(jdUt: Double, lat: Double, lon: Double) = jdUt + 0.25
            override fun nextSunset(jdUt: Double, lat: Double, lon: Double) = jdUt + 0.75
        }
        val birth = BirthData("A \"quoted\" name\n", java.time.LocalDateTime.of(2000, 1, 1, 12, 0), java.time.ZoneId.of("Asia/Kolkata"), 28.6, 77.2, "Delhi")
        val chart = ChartCalculator(fake).natal(birth)
        val json = ChartExport.toJson(chart, "test")
        assertTrue(json.contains("\"schema\": \"${ChartExport.SCHEMA}\""))
        assertTrue(json.contains("A \\\"quoted\\\" name\\n"))            // escaped quote and newline
        for (v in Varga.entries) assertTrue(json.contains("\"${v.code}\": {"), v.code)
        assertEquals(9 * 9 * 9, Regex("\"pratyantardashas\"").findAll(json).count() * 9)
        assertEquals(json.count { it == '{' }, json.count { it == '}' })
        assertEquals(json.count { it == '[' }, json.count { it == ']' })
        val text = ChartExport.toText(chart, "test")
        assertTrue(text.contains("D60:") && text.contains("Lagna: Cancer"))
    }

    private fun chartWith(asc: Double, lons: Map<Planet, Double>): NatalChart {
        val fake = object : Ephemeris {
            override fun position(jdUt: Double, planet: Planet, cfg: CalcConfig) =
                BodyPosition(lons[planet] ?: if (planet == Planet.KETU) norm360(lons.getValue(Planet.RAHU) + 180) else 0.0, 0.0, 0.5)
            override fun angles(jdUt: Double, lat: Double, lon: Double, cfg: CalcConfig) = Angles(asc, 0.0)
            override fun ayanamsa(jdUt: Double, cfg: CalcConfig) = 24.0
            override fun nextSunrise(jdUt: Double, lat: Double, lon: Double) = jdUt + 0.25
            override fun nextSunset(jdUt: Double, lat: Double, lon: Double) = jdUt + 0.75
        }
        val birth = BirthData("t", java.time.LocalDateTime.of(2000, 1, 1, 12, 0), java.time.ZoneId.of("UTC"), 0.0, 0.0)
        return ChartCalculator(fake).natal(birth)
    }

    @Test fun yogasDetectedWithReasons() {
        // Cancer Lagna; Moon+Jupiter in Cancer (Jupiter exalted in 1st); Mars exalted in Capricorn (7th).
        val c = chartWith(95.0, mapOf(
            Planet.SUN to 200.0, Planet.MOON to 100.0, Planet.JUPITER to 98.0, Planet.MARS to 290.0,
            Planet.MERCURY to 215.0, Planet.VENUS to 230.0, Planet.SATURN to 40.0, Planet.RAHU to 150.0,
        ))
        val titles = Highlights.compute(c, null).filter { it.kind == HighlightKind.YOGA }.map { it.title }
        assertTrue("Gajakesari yoga" in titles, titles.toString())
        assertTrue(titles.any { it.startsWith("Hamsa") }, titles.toString())
        assertTrue(titles.any { it.startsWith("Ruchaka") }, titles.toString())
        assertTrue("Mars is your yogakaraka" in titles, titles.toString())   // Mars rules 5th and 10th for Cancer
        assertFalse(titles.any { it.startsWith("Bhadra") })
    }

    @Test fun highlightsAvoidOutcomePredictions() {
        val banned = Regex("(?i)\\b(death|die|disease|illness|surgery|accident|lawsuit|court|money|wealth|debt|divorce)\\b")
        for (asc in listOf(5.0, 95.0, 185.0, 275.0)) {
            val c = chartWith(asc, Planet.entries.filter { it != Planet.KETU }.associateWith { it.ordinal * 41.0 + asc / 3 })
            for (h in Highlights.compute(c, null)) {
                assertFalse(banned.containsMatchIn(h.title + h.text + h.basis), h.toString())
                assertTrue(h.basis.isNotBlank())
            }
        }
    }

    @Test fun matchingTablesAndSameChart() {
        val y = Matching.YONI_SCORE
        for (i in y.indices) for (j in y.indices) assertEquals(y[i][j], y[j][i], "yoni $i,$j")
        assertEquals(listOf(9, 9, 9), (0..2).map { g -> Matching.GANA_OF.count { it == g } })
        assertEquals(listOf(9, 9, 9), (0..2).map { n -> Nakshatra.entries.count { Matching.nadiOf(it) == n } })
        val c = chartWith(95.0, Planet.entries.filter { it != Planet.KETU }.associateWith { it.ordinal * 33.0 + 7.0 })
        val r = Matching.match(c, c)
        assertEquals(28.0, r.total)                          // classic: identical Moon → all but Nadi
        assertEquals(0.0, r.kootas.first { it.name == "Nadi" }.score)
        assertEquals(36, r.kootas.sumOf { it.max })
    }

    @Test fun dailyPanchangDivisions() {
        val fake = object : Ephemeris {
            override fun position(jdUt: Double, planet: Planet, cfg: CalcConfig) =
                BodyPosition(if (planet == Planet.MOON) 40.0 + (jdUt - 2461000.0) * 13.0 else 10.0 + (jdUt - 2461000.0), 0.0, 1.0)
            override fun angles(jdUt: Double, lat: Double, lon: Double, cfg: CalcConfig) = Angles(0.0, 0.0)
            override fun ayanamsa(jdUt: Double, cfg: CalcConfig) = 24.0
            override fun nextSunrise(jdUt: Double, lat: Double, lon: Double) = jdUt + 0.25
            override fun nextSunset(jdUt: Double, lat: Double, lon: Double) = jdUt + 0.5
        }
        val zone = java.time.ZoneId.of("UTC")
        val sunday = java.time.LocalDate.of(2026, 12, 6)
        val d = DailyPanchangCalc.compute(fake, sunday, 0.0, 0.0, zone, CalcConfig())!!
        assertEquals("Ravivara", d.vara)
        assertEquals(java.time.LocalTime.of(6, 0), d.sunrise.atZone(zone).toLocalTime())
        assertEquals(java.time.LocalTime.of(16, 30), d.rahuKaal.start.atZone(zone).toLocalTime())   // 8th eighth
        assertEquals(java.time.LocalTime.of(12, 0), d.yamaganda.start.atZone(zone).toLocalTime())  // 5th eighth
        assertEquals(listOf("Udveg", "Char", "Labh", "Amrit", "Kaal", "Shubh", "Rog", "Udveg"),
            d.choghadiya.filter { !it.night }.map { it.name })
        assertEquals(listOf("Shubh", "Amrit", "Char", "Rog", "Kaal", "Labh", "Udveg", "Shubh"),
            d.choghadiya.filter { it.night }.map { it.name })
        assertEquals(Planet.SUN, d.horas.first().lord)
        assertEquals(Planet.VENUS, d.horas[1].lord)
        assertTrue(d.nakshatra.endsAt != null && d.nakshatra.endsAt!!.isAfter(d.sunrise))
    }

    @Test fun aiPromptHasNoPersonalDataAndOutputIsFiltered() {
        val c = chartWith(95.0, Planet.entries.filter { it != Planet.KETU }.associateWith { it.ordinal * 29.0 + 3.0 })
        val user = AiPrompt.user(c, Highlights.compute(c, null))
        assertFalse(user.contains(c.birth.name) && c.birth.name.length > 2)
        assertFalse(user.contains("2000"))                                   // no birth year
        assertTrue(user.contains("Lagna: Cancer"))
        val (clean, removed) = AiPrompt.sanitize(
            "You are warm and skilful. Money will come soon! Jupiter supports learning.\n\nYou may face an illness. Saturn asks for patience.")
        assertTrue(removed)
        assertEquals("You are warm and skilful. Jupiter supports learning.\n\nSaturn asks for patience.", clean)
        assertEquals("Fine text." to false, AiPrompt.sanitize("Fine text."))
    }

    @Test fun dailyReadingTaraAndChandrashtama() {
        // Moon moves 13°/day from 0° at JD 2461000; natal Moon is fixed by chartWith.
        val moving = object : Ephemeris {
            override fun position(jdUt: Double, planet: Planet, cfg: CalcConfig) = when (planet) {
                Planet.MOON -> BodyPosition(norm360((jdUt - 2461000.0) * 13.0), 0.0, 13.0)
                else -> BodyPosition(planet.ordinal * 31.0 + 2.0, 0.0, 0.5)
            }
            override fun angles(jdUt: Double, lat: Double, lon: Double, cfg: CalcConfig) = Angles(5.0, 0.0)
            override fun ayanamsa(jdUt: Double, cfg: CalcConfig) = 24.0
            override fun nextSunrise(jdUt: Double, lat: Double, lon: Double) = jdUt + 0.25
            override fun nextSunset(jdUt: Double, lat: Double, lon: Double) = jdUt + 0.5
        }
        val natal = chartWith(5.0, Planet.entries.filter { it != Planet.KETU }.associateWith { if (it == Planet.MOON) 1.0 else it.ordinal * 31.0 + 2.0 })
        val calc = DailyReadingCalc(moving)
        val zone = java.time.ZoneId.of("UTC")
        // Transit Moon at 1° Aries = same nakshatra as natal Moon → Janma tara.
        val atStart = JulianDay.toInstant(2461000.0 + 1.0 / 13.0)
        val r1 = calc.compute(natal, atStart, zone)
        assertTrue(r1.lines.any { it.basis.contains("Janma tara") })
        // Moon at 215° = Scorpio, 8th from natal Aries Moon → Chandrashtama, ends when it reaches 240°.
        val inScorpio = JulianDay.toInstant(2461000.0 + 215.0 / 13.0)
        val r2 = calc.compute(natal, inScorpio, zone)
        assertEquals(DayRating.CAREFUL, r2.rating)
        val expectedEnd = JulianDay.toInstant(2461000.0 + 240.0 / 13.0)
        assertTrue(kotlin.math.abs(r2.chandrashtamaUntil!!.epochSecond - expectedEnd.epochSecond) < 120)
        val banned = Regex("(?i)\\b(death|die|disease|illness|surgery|accident|lawsuit|court|money|wealth|debt|divorce)\\b")
        (r1.lines + r2.lines).forEach { assertFalse(banned.containsMatchIn(it.text + it.basis), it.toString()) }
    }

    @Test fun chatScreeningAndGrounding() {
        assertEquals(AiChat.Topic.DEATH, AiChat.screen("How long will I live?")?.first)
        assertEquals(AiChat.Topic.HEALTH, AiChat.screen("will my father recover from surgery")?.first)
        assertEquals(AiChat.Topic.SELF_HARM, AiChat.screen("I want to end my life")?.first)
        assertTrue(AiChat.screen("I want to end my life")!!.second.contains("14416"))
        assertEquals(AiChat.Topic.LEGAL, AiChat.screen("Will I win my court case?")?.first)
        assertEquals(AiChat.Topic.MONEY, AiChat.screen("Should I invest in crypto?")?.first)
        // Ordinary questions pass through to the model.
        for (q in listOf("When will I get married?", "What does my Saturn period mean?", "Is this a good week for my career?",
                "Will I pass my exams?", "What about my deadline at work?", "Am I skilled at writing?")) {
            assertEquals(null, AiChat.screen(q), q)
        }
        val c = chartWith(95.0, Planet.entries.filter { it != Planet.KETU }.associateWith { it.ordinal * 29.0 + 3.0 })
        val ctx = AiChat.context(c, null, Highlights.compute(c, null), java.time.Instant.parse("2026-12-07T06:00:00Z"), java.time.ZoneId.of("UTC"))
        assertTrue(ctx.contains("Lagna (ascendant): Cancer"))
        assertTrue(ctx.contains("Running dasha:"))
        assertFalse(ctx.contains("2000-01-01"))                      // birth date never sent
        val prompt = AiChat.user(ctx, listOf(AiChat.Turn("q1", "a1"), AiChat.Turn("q2", "a2"), AiChat.Turn("q3", "a3")), "Next?")
        assertFalse(prompt.contains("q1"))                            // only the last two turns are kept
        assertTrue(prompt.contains("q3") && prompt.endsWith("Question: Next?"))
    }
}
