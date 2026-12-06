package com.jyotishcalc.data

import android.content.Context
import java.text.Normalizer

data class City(
    val name: String,
    val country: String,
    val latitude: Double,
    val longitude: Double,
    val zoneId: String,
) {
    val label: String get() = "$name, $country"
}

/**
 * Offline gazetteer: ~34,000 cities with population ≥ 15,000 (GeoNames, CC-BY 4.0), each with
 * its IANA time zone so historical DST/offsets come from the device's tz database.
 * Rows are pre-sorted by population, so the first matches are the most likely places.
 */
class CityDb(private val context: Context) {
    private val cities: List<City> by lazy { load() }
    private val keys: Array<String> by lazy { Array(cities.size) { fold(cities[it].name) } }

    private fun load(): List<City> =
        context.assets.open("cities.tsv").bufferedReader().useLines { lines ->
            lines.mapNotNull { line ->
                val f = line.split('\t')
                if (f.size < 5) null
                else City(f[0], f[1], f[2].toDouble(), f[3].toDouble(), f[4])
            }.toList()
        }

    /** Prefix matches first, then substring matches; each in population order. */
    fun search(query: String, limit: Int = 25): List<City> {
        val q = fold(query.trim())
        if (q.length < 2) return emptyList()
        val k = keys
        val prefix = ArrayList<City>()
        val contains = ArrayList<City>()
        for (i in k.indices) {
            if (k[i].startsWith(q)) {
                prefix += cities[i]
                if (prefix.size >= limit) break
            } else if (contains.size < limit && k[i].contains(q)) {
                contains += cities[i]
            }
        }
        return (prefix + contains).take(limit)
    }

    /** Warm the index off the main thread so the first keystroke is instant. */
    fun preload() { keys.size }

    private fun fold(s: String): String =
        Normalizer.normalize(s, Normalizer.Form.NFD).replace(DIACRITICS, "").lowercase()

    private companion object {
        val DIACRITICS = Regex("\\p{Mn}+")
    }
}
