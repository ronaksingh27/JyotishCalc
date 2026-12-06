package com.jyotishcalc.engine

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Serialises a [NatalChart] to JSON (complete, machine-readable, versioned) or to plain text
 * (compact, for notes, messages or pasting into an AI assistant). No dependencies.
 */
object ChartExport {
    const val SCHEMA = "jyotishcalc.chart/1"
    private val DATE = DateTimeFormatter.ofPattern("yyyy-MM-dd", Locale.ROOT)

    fun toJson(chart: NatalChart, generator: String, transit: TransitReport? = null): String {
        val b = chart.birth
        val zone = b.effectiveZone
        val d = { i: Instant -> DATE.format(i.atZone(zone)) }
        val root = linkedMapOf<String, Any?>(
            "schema" to SCHEMA,
            "generator" to generator,
            "birth" to mapOf(
                "name" to b.name,
                "localDateTime" to b.localDateTime.toString(),
                "timeZone" to b.zoneId.id,
                "utcOffsetMinutes" to b.instant.atZone(zone).offset.totalSeconds / 60,
                "utc" to b.instant.toString(),
                "place" to b.placeName,
                "latitude" to b.latitude,
                "longitude" to b.longitude,
            ),
            "settings" to mapOf(
                "ayanamsa" to chart.config.ayanamsa.label,
                "ayanamsaDegrees" to chart.ayanamsa,
                "node" to chart.config.nodeType.label,
                "houseSystem" to "Whole sign",
                "dashaYearDays" to chart.config.dashaYearDays,
            ),
            "julianDayUT" to chart.jdUt,
            "lagna" to point(chart.ascendant),
            "grahas" to Planet.entries.map { p ->
                val g = chart.grahas.getValue(p)
                linkedMapOf<String, Any?>("planet" to p.display) + point(g.longitude) + mapOf(
                    "speedDegPerDay" to g.speed,
                    "house" to g.house,
                    "nakshatraLord" to g.nakshatra.lord.display,
                    "dignity" to g.dignity.label,
                    "retrograde" to g.retrograde,
                    "combust" to g.combust,
                )
            },
            "vargas" to Varga.entries.associate { v ->
                val vc = chart.varga(v)
                v.code to (linkedMapOf<String, Any?>("Lagna" to vc.lagna.display) +
                    Planet.entries.associate { it.display to vc.signs.getValue(it).display })
            },
            "vimshottari" to mapOf(
                "balanceAtBirth" to mapOf("lord" to chart.dashaBalance.lord.display, "years" to chart.dashaBalance.remainingYears),
                "mahadashas" to chart.mahadashas.map { md ->
                    period(md, d) + ("antardashas" to Vimshottari.subPeriods(md).map { ad ->
                        period(ad, d) + ("pratyantardashas" to Vimshottari.subPeriods(ad).map { period(it, d) })
                    })
                },
            ),
            "panchang" to chart.panchang.let { p ->
                mapOf(
                    "tithi" to "${p.paksha} ${p.tithiName}", "tithiNumber" to p.tithi,
                    "vara" to p.vara, "nakshatra" to p.nakshatra.display, "nakshatraPada" to p.nakshatraPada,
                    "yoga" to p.yoga, "karana" to p.karana,
                    "sunrise" to p.sunrise?.toString(), "sunset" to p.sunset?.toString(),
                )
            },
            "ashtakavarga" to mapOf(
                "sarva" to Sign.entries.associate { it.display to chart.ashtakavarga.sav[it.ordinal] },
                "bhinna" to Planet.SEVEN.associate { p ->
                    p.display to Sign.entries.associate { it.display to chart.ashtakavarga.bav.getValue(p)[it.ordinal] }
                },
            ),
        )
        if (transit != null) {
            root["transit"] = mapOf(
                "at" to transit.at.toString(),
                "sadeSati" to transit.sadeSati.label,
                "saturnNote" to transit.kantakaShani,
                "positions" to transit.positions.map {
                    linkedMapOf<String, Any?>("planet" to it.planet.display) + point(it.longitude) + mapOf(
                        "retrograde" to it.retrograde, "houseFromLagna" to it.houseFromLagna,
                        "houseFromMoon" to it.houseFromMoon, "bav" to it.bavBindus, "sav" to it.savBindus,
                    )
                },
            )
        }
        return MiniJson.write(root)
    }

    fun toText(chart: NatalChart, generator: String, now: Instant = Instant.now()): String = buildString {
        val b = chart.birth
        val zone: ZoneId = b.effectiveZone
        val off = b.instant.atZone(zone).offset.totalSeconds / 60
        val d = { i: Instant -> DATE.format(i.atZone(zone)) }
        appendLine("Vedic birth chart: ${b.name}")
        appendLine("Born ${b.localDateTime.toLocalDate()} ${b.localDateTime.toLocalTime()} (UTC${offset(off)}), " +
            "${b.placeName} (${"%.4f".format(Locale.ROOT, b.latitude)}, ${"%.4f".format(Locale.ROOT, b.longitude)})")
        appendLine("Settings: ${chart.config.ayanamsa.label} ayanamsa ${formatDms(chart.ayanamsa, false)}, " +
            "${chart.config.nodeType.label.lowercase()}, whole-sign houses. Calculated by $generator.")
        appendLine()
        appendLine("Lagna: ${chart.lagna.display} ${formatDms(chart.ascendant)}, " +
            "${Nakshatra.ofLongitude(chart.ascendant).display} pada ${Nakshatra.padaOf(chart.ascendant)}")
        appendLine("Planet | Sign | Degree | Nakshatra (pada) | House | Dignity | Flags")
        for (p in Planet.entries) {
            val g = chart.grahas.getValue(p)
            val flags = listOfNotNull("retrograde".takeIf { g.retrograde && p != Planet.RAHU && p != Planet.KETU },
                "combust".takeIf { g.combust }).joinToString(", ")
            appendLine("${p.display} | ${g.sign.display} | ${formatDms(g.longitude)} | ${g.nakshatra.display} (${g.pada}) | " +
                "${g.house} | ${g.dignity.label} | $flags")
        }
        appendLine()
        appendLine("Divisional charts (sign of Lagna, then each planet):")
        for (v in Varga.entries) {
            val vc = chart.varga(v)
            appendLine("${v.code}: Lagna ${vc.lagna.short}, " +
                Planet.entries.joinToString(", ") { "${it.short} ${vc.signs.getValue(it).short}" })
        }
        appendLine()
        val running = Vimshottari.runningAt(chart.mahadashas, JulianDay.fromInstant(now), depth = 3)
        if (running.isNotEmpty()) {
            appendLine("Running dasha on ${d(now)}: " + running.joinToString(" / ") { it.lord.display } +
                " (until ${d(running.last().end)})")
        }
        appendLine("Vimshottari dasha (Mahadasha: Antardashas with start dates):")
        for (md in chart.mahadashas) {
            appendLine("${md.lord.display} ${d(md.start)} to ${d(md.end)}: " +
                Vimshottari.subPeriods(md).joinToString(", ") { "${it.lord.short} ${d(it.start)}" })
        }
        appendLine()
        val p = chart.panchang
        appendLine("Panchang: ${p.paksha} ${p.tithiName}, ${p.vara}, ${p.nakshatra.display} pada ${p.nakshatraPada}, " +
            "yoga ${p.yoga}, karana ${p.karana}")
        appendLine("Sarvashtakavarga by house from Lagna: " +
            (1..12).joinToString(" ") { h -> "$h:${chart.ashtakavarga.sav[chart.lagna.plus(h).ordinal]}" })
    }

    private fun point(lon: Double) = linkedMapOf<String, Any?>(
        "longitude" to lon,
        "sign" to Sign.ofLongitude(lon).display,
        "degreeInSign" to formatDms(lon),
        "nakshatra" to Nakshatra.ofLongitude(lon).display,
        "pada" to Nakshatra.padaOf(lon),
    )

    private fun period(p: DashaPeriod, d: (Instant) -> String) =
        linkedMapOf<String, Any?>("lord" to p.lord.display, "start" to d(p.start), "end" to d(p.end))

    private fun offset(min: Int) = "%s%02d:%02d".format(Locale.ROOT, if (min < 0) "-" else "+", kotlin.math.abs(min) / 60, kotlin.math.abs(min) % 60)
}

/** Minimal pretty-printing JSON writer for maps, lists, strings, numbers, booleans and null. */
internal object MiniJson {
    fun write(v: Any?): String = StringBuilder().also { write(v, it, 0) }.toString()

    private fun write(v: Any?, sb: StringBuilder, ind: Int) {
        when (v) {
            null -> sb.append("null")
            is String -> str(v, sb)
            is Boolean, is Int, is Long -> sb.append(v.toString())
            is Double -> num(v, sb)
            is Map<*, *> -> block('{', '}', v.entries, sb, ind) { e, s, i -> str(e.key.toString(), s); s.append(": "); write(e.value, s, i) }
            is Iterable<*> -> block('[', ']', v, sb, ind) { e, s, i -> write(e, s, i) }
            else -> str(v.toString(), sb)
        }
    }

    private fun <T> block(open: Char, close: Char, items: Iterable<T>, sb: StringBuilder, ind: Int,
                          each: (T, StringBuilder, Int) -> Unit) {
        val list = items.toList()
        if (list.isEmpty()) { sb.append(open).append(close); return }
        sb.append(open).append('\n')
        list.forEachIndexed { i, e ->
            repeat(ind + 1) { sb.append("  ") }
            each(e, sb, ind + 1)
            if (i < list.lastIndex) sb.append(',')
            sb.append('\n')
        }
        repeat(ind) { sb.append("  ") }
        sb.append(close)
    }

    private fun num(d: Double, sb: StringBuilder) {
        if (d.isNaN() || d.isInfinite()) { sb.append("null"); return }
        // 7 decimals ≈ 0.0004″ for degrees; trailing zeros trimmed.
        sb.append(java.math.BigDecimal(d).setScale(7, java.math.RoundingMode.HALF_UP).stripTrailingZeros().toPlainString())
    }

    private fun str(s: String, sb: StringBuilder) {
        sb.append('"')
        for (c in s) when {
            c == '"' -> sb.append("\\\"")
            c == '\\' -> sb.append("\\\\")
            c == '\n' -> sb.append("\\n")
            c == '\r' -> sb.append("\\r")
            c == '\t' -> sb.append("\\t")
            c < ' ' -> sb.append("\\u%04x".format(c.code))
            else -> sb.append(c)
        }
        sb.append('"')
    }
}
