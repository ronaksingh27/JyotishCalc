package com.jyotishcalc.engine

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

enum class DayRating(val label: String) { FAVOURABLE("Favourable day"), MIXED("Mixed day"), CAREFUL("Careful day") }

enum class Tone { GOOD, CAUTION, NEUTRAL }

/** One line of the daily reading: a short title, one sentence, and the chart fact it rests on. */
data class DayLine(val title: String, val text: String, val basis: String, val tone: Tone = Tone.NEUTRAL)

data class DailyReading(
    val date: LocalDate,
    val rating: DayRating,
    val lines: List<DayLine>,
    val sookshma: DashaPeriod?,
    val chandrashtamaUntil: Instant?,
    val nextChandrashtama: Instant?,
)

/**
 * "Your day": today's Moon (Tarabala, Chandrabala, Chandrashtama, house theme) plus the running
 * Sookshma dasha and any planet changes today. Pure rules; same safety wording as [Highlights].
 */
class DailyReadingCalc(private val eph: Ephemeris) {

    private val TARA = listOf(
        Triple("Janma", false, "Your birth star returns. Keep plans modest and pace yourself."),
        Triple("Sampat", true, "A supportive day to start things and make progress."),
        Triple("Vipat", false, "Better for routine work than for new beginnings."),
        Triple("Kshema", true, "A steady, comfortable day. Good for settling matters."),
        Triple("Pratyari", false, "Expect some friction. Avoid forcing decisions."),
        Triple("Sadhana", true, "Effort is rewarded. Good for working toward goals."),
        Triple("Vadha", false, "Traditionally a day to postpone important starts."),
        Triple("Mitra", true, "Friendly and cooperative. Good for meetings and asking for help."),
        Triple("Parama Mitra", true, "One of the best days of the cycle for new starts."),
    )
    private val GOOD_CHANDRA = setOf(1, 3, 6, 7, 10, 11)

    private val SHORT_THEME = mapOf(
        Planet.SUN to "confidence, authority and visibility",
        Planet.MOON to "feelings, home and people around you",
        Planet.MARS to "energy, courage and getting things done",
        Planet.MERCURY to "learning, communication and plans",
        Planet.JUPITER to "guidance, learning and growth",
        Planet.VENUS to "relationships, comfort and creativity",
        Planet.SATURN to "discipline, patience and steady work",
        Planet.RAHU to "ambition and unfamiliar paths",
        Planet.KETU to "reflection, research and letting go",
    )

    fun compute(chart: NatalChart, now: Instant, zone: ZoneId): DailyReading {
        val cfg = chart.config
        val jd = JulianDay.fromInstant(now)
        val date = now.atZone(zone).toLocalDate()
        val moonLon = { t: Double -> eph.position(t, Planet.MOON, cfg).longitude }
        val natalMoon = chart.moon
        val tMoon = moonLon(jd)
        val tSign = Sign.ofLongitude(tMoon)
        val tNak = Nakshatra.ofLongitude(tMoon)
        val date2 = { i: Instant -> i.atZone(zone).toLocalDate().let { d -> "${d.dayOfWeek.name.take(3).lowercase().replaceFirstChar(Char::uppercase)} ${d.dayOfMonth} ${d.month.name.take(3).lowercase().replaceFirstChar(Char::uppercase)}" } }
        val time = { i: Instant -> i.atZone(zone).toLocalTime().let { "%02d:%02d".format(it.hour, it.minute) } }

        val lines = mutableListOf<DayLine>()

        // 1. Chandrashtama (Moon in the 8th sign from the natal Moon).
        val fromMoon = houseFrom(natalMoon.sign, tSign)
        val eighth = natalMoon.sign.plus(8)
        var until: Instant? = null
        var next: Instant? = null
        if (fromMoon == 8) {
            until = crossing(jd, 4.0) { Sign.ofLongitude(moonLon(it)) != eighth }
            lines += DayLine(
                "Chandrashtama until ${date2(until!!)} ${time(until)}",
                "Traditionally a time to postpone new beginnings and keep a low profile.",
                "Moon in ${tSign.display}, 8th from your Moon sign ${natalMoon.sign.display}",
                Tone.CAUTION,
            )
        } else {
            next = crossing(jd, 30.0) { Sign.ofLongitude(moonLon(it)) == eighth }
        }

        // 2. Tarabala (today's nakshatra counted from the birth nakshatra).
        val taraIdx = ((tNak.ordinal - natalMoon.nakshatra.ordinal + 27) % 27) % 9
        val (taraName, taraGood, taraText) = TARA[taraIdx]
        lines += DayLine("$taraName tara", taraText,
            "Moon in ${tNak.display}, ${taraName} tara from your birth star ${natalMoon.nakshatra.display}",
            if (taraGood) Tone.GOOD else Tone.CAUTION)

        // 3. Moon's house theme (from Lagna) and Chandrabala.
        val houseL = houseFrom(chart.lagna, tSign)
        val chandraGood = fromMoon in GOOD_CHANDRA
        lines += DayLine(
            "Moon in your ${Highlights.ord(houseL)} house",
            Highlights.HOUSE_THEME[houseL - 1].replaceFirstChar(Char::uppercase) + "." +
                if (chandraGood) " Chandrabala is favourable." else "",
            "Moon in ${tSign.display}: ${Highlights.ord(houseL)} from Lagna, ${Highlights.ord(fromMoon)} from your Moon",
            if (chandraGood) Tone.GOOD else Tone.NEUTRAL,
        )

        // 4. The week's undertone: Sookshma dasha.
        val chain = Vimshottari.runningAt(chart.mahadashas, jd, depth = 4)
        val sook = chain.getOrNull(3)
        if (sook != null) {
            val lord = sook.lord
            val startedToday = sook.start.atZone(zone).toLocalDate() == date
            val h = chart.grahas.getValue(lord).house
            lines += DayLine(
                if (startedToday) "New ${lord.display} period begins" else "${lord.display} period · until ${date2(sook.end)}",
                "Focus on ${SHORT_THEME.getValue(lord)}, linked to your ${Highlights.ord(h)} house (${Highlights.HOUSE_THEME[h - 1]}).",
                "Sookshma dasha ${sook.label}; exact timing depends on an accurate birth time",
            )
        }

        // 5. Planet changes today (sign changes and retrograde/direct stations).
        val dayStart = JulianDay.fromInstant(date.atStartOfDay(zone).toInstant())
        val dayEnd = dayStart + 1.0
        for (p in listOf(Planet.SUN, Planet.MARS, Planet.MERCURY, Planet.JUPITER, Planet.VENUS, Planet.SATURN, Planet.RAHU)) {
            val a = eph.position(dayStart, p, cfg)
            val b = eph.position(dayEnd, p, cfg)
            val sa = Sign.ofLongitude(a.longitude); val sb = Sign.ofLongitude(b.longitude)
            if (sa != sb) lines += DayLine(
                "${p.display} enters ${sb.display}",
                "Brings ${SHORT_THEME.getValue(p)} to your " +
                    "${Highlights.ord(houseFrom(chart.lagna, sb))} house (${Highlights.HOUSE_THEME[houseFrom(chart.lagna, sb) - 1]}).",
                "${p.display} ingress today",
            )
            if (p != Planet.SUN && p != Planet.RAHU && (a.speed < 0) != (b.speed < 0)) lines += DayLine(
                "${p.display} turns ${if (b.speed < 0) "retrograde" else "direct"}",
                if (b.speed < 0) "Review and rethink matters of ${SHORT_THEME.getValue(p)} rather than pushing ahead."
                else "Delayed matters of ${SHORT_THEME.getValue(p)} can move forward again.",
                "${p.display} station today",
            )
        }
        if (next != null && next.isBefore(now.plusSeconds(3 * 86400L))) {
            lines += DayLine("Chandrashtama ahead", "Begins ${date2(next)} at ${time(next)}.",
                "Moon reaches ${eighth.display}, 8th from your Moon")
        }

        val rating = when {
            fromMoon == 8 -> DayRating.CAREFUL
            taraGood && chandraGood -> DayRating.FAVOURABLE
            !taraGood && !chandraGood -> DayRating.CAREFUL
            else -> DayRating.MIXED
        }
        return DailyReading(date, rating, lines, sook, until, next)
    }

    /** First time after [jd] (within [maxDays]) when [cond] becomes true; 6-hour scan, then bisection. */
    private fun crossing(jd: Double, maxDays: Double, cond: (Double) -> Boolean): Instant? {
        var t = jd
        while (t < jd + maxDays) {
            val t2 = t + 0.25
            if (cond(t2)) {
                var lo = t; var hi = t2
                while (hi - lo > 1.0 / 1440) { val m = (lo + hi) / 2; if (cond(m)) hi = m else lo = m }
                return JulianDay.toInstant(hi)
            }
            t = t2
        }
        return null
    }
}
