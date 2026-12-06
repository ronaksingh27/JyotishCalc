import com.jyotishcalc.engine.*
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.Instant

/**
 * Golden-value harness: prints a chart as tab-separated lines that verify.py checks
 * against the reference pyswisseph library and independent re-implementations.
 * Args: ephePath name yyyy-MM-ddTHH:mm:ss zone lat lon [ayanamsa] [node]
 */
fun main(args: Array<String>) {
    val eph = SwissEphemeris(args[0].ifEmpty { null })
    val cfg = CalcConfig(
        ayanamsa = args.getOrNull(6)?.let { Ayanamsa.valueOf(it) } ?: Ayanamsa.LAHIRI,
        nodeType = args.getOrNull(7)?.let { NodeType.valueOf(it) } ?: NodeType.MEAN,
    )
    val birth = BirthData(args[1], LocalDateTime.parse(args[2]), ZoneId.of(args[3]), args[4].toDouble(), args[5].toDouble())
    val t0 = System.nanoTime()
    val chart = ChartCalculator(eph).natal(birth, cfg)
    val t1 = System.nanoTime()
    println("JD\t${chart.jdUt}")
    println("AYA\t${chart.ayanamsa}")
    println("ASC\t${chart.ascendant}")
    for (g in chart.grahas.values) {
        println("P\t${g.planet}\t${g.longitude}\t${g.speed}\t${g.sign}\t${g.house}\t${g.nakshatra}\t${g.pada}\t${g.dignity}\t${g.retrograde}\t${g.combust}")
    }
    for (v in Varga.entries) {
        val vc = chart.varga(v)
        println("V\t${v.n}\tAS\t${vc.lagna.ordinal}")
        for ((p, s) in vc.signs) println("V\t${v.n}\t$p\t${s.ordinal}")
    }
    for (md in chart.mahadashas) {
        println("MD\t${md.lord}\t${md.startJd}\t${md.endJd}")
    }
    val ad = Vimshottari.subPeriods(chart.mahadashas[0])
    for (a in ad) println("AD\t${a.label}\t${a.startJd}\t${a.endJd}")
    val p = chart.panchang
    println("PANCH\t${p.tithi}\t${p.tithiName}\t${p.vara}\t${p.nakshatra}\t${p.yoga}\t${p.karana}\t${p.sunrise}\t${p.sunset}")
    for ((pl, b) in chart.ashtakavarga.bav) println("BAV\t$pl\t${b.joinToString(",")}\t${b.sum()}")
    println("SAV\t${chart.ashtakavarga.sav.joinToString(",")}\t${chart.ashtakavarga.sav.sum()}")
    val t2 = System.nanoTime()
    val tr = TransitCalculator(eph).report(chart, Instant.parse("2026-12-06T16:00:00Z"))
    val t3 = System.nanoTime()
    println("SADESATI\t${tr.sadeSati}\t${tr.kantakaShani}")
    for (i in tr.upcomingIngresses) println("ING\t${i.planet}\t${i.at}\t${i.from}\t${i.to}")
    // Warm timing (JIT-ed) for a realistic per-chart cost.
    val t4 = System.nanoTime()
    repeat(100) { ChartCalculator(eph).natal(birth, cfg) }
    val t5 = System.nanoTime()
    println("TIME\tfirst_chart_ms=${(t1 - t0) / 1e6}\ttransit_year_ms=${(t3 - t2) / 1e6}\twarm_chart_ms=${(t5 - t4) / 1e8}")
    println("VERSION\t${SwissEph.version()}")
}
