package com.jyotishcalc.ui

import com.jyotishcalc.engine.GrahaInfo
import com.jyotishcalc.engine.Planet
import com.jyotishcalc.engine.formatDms
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

object Fmt {
    private val date = DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.ENGLISH)
    private val dateTime = DateTimeFormatter.ofPattern("dd MMM yyyy, HH:mm", Locale.ENGLISH)
    private val time = DateTimeFormatter.ofPattern("HH:mm:ss", Locale.ENGLISH)
    private val hm = DateTimeFormatter.ofPattern("HH:mm", Locale.ENGLISH)
    fun hm(i: Instant, zone: ZoneId): String = hm.format(i.atZone(zone))

    fun date(i: Instant, zone: ZoneId): String = date.format(i.atZone(zone))
    fun dateTime(i: Instant, zone: ZoneId): String = dateTime.format(i.atZone(zone))
    fun time(i: Instant, zone: ZoneId): String = time.format(i.atZone(zone))
    fun dms(lon: Double): String = formatDms(lon)

    fun offset(totalSeconds: Int): String {
        val sign = if (totalSeconds < 0) "-" else "+"
        val a = kotlin.math.abs(totalSeconds) / 60
        return "UTC%s%02d:%02d".format(sign, a / 60, a % 60)
    }

    fun coord(v: Double, pos: Char, neg: Char): String {
        val a = kotlin.math.abs(v)
        val d = a.toInt()
        val m = ((a - d) * 60).toInt()
        return "%d°%02d'%c".format(d, m, if (v >= 0) pos else neg)
    }
}

fun planetLabel(p: Planet, retro: Boolean) = if (retro && p != Planet.RAHU && p != Planet.KETU) "${p.short}(R)" else p.short

fun GrahaInfo.flags(): String = buildList {
    if (retrograde && planet != Planet.RAHU && planet != Planet.KETU) add("R")
    if (combust) add("C")
}.joinToString(" ")
