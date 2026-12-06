package com.jyotishcalc.data

import android.content.Context
import com.jyotishcalc.engine.Ayanamsa
import com.jyotishcalc.engine.CalcConfig
import com.jyotishcalc.engine.NodeType

enum class ChartStyle(val label: String) { NORTH("North Indian"), SOUTH("South Indian") }

data class AppSettings(
    val ayanamsa: Ayanamsa = Ayanamsa.LAHIRI,
    val nodeType: NodeType = NodeType.MEAN,
    val chartStyle: ChartStyle = ChartStyle.NORTH,
    val dashaYearDays: Double = 365.2425,
    /** Home city for the daily panchang; chosen once by the user (no location permission). */
    val home: City? = null,
    /** The user's own chart, used for "Your day". */
    val meId: String? = null,
    /** On-device AI explanations; opt-in, and only possible on phones with Gemini Nano. */
    val aiEnabled: Boolean = false,
) {
    val calcConfig: CalcConfig get() = CalcConfig(ayanamsa, nodeType, dashaYearDays)
}

class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    fun load(): AppSettings {
        val d = AppSettings()
        return AppSettings(
            ayanamsa = enumOr(prefs.getString("ayanamsa", null), d.ayanamsa),
            nodeType = enumOr(prefs.getString("node", null), d.nodeType),
            chartStyle = enumOr(prefs.getString("style", null), d.chartStyle),
            dashaYearDays = prefs.getString("dashaYear", null)?.toDoubleOrNull() ?: d.dashaYearDays,
            home = runCatching {
                prefs.getString("homeName", null)?.let { name ->
                    City(name, prefs.getString("homeCountry", "")!!, prefs.getString("homeLat", null)!!.toDouble(),
                        prefs.getString("homeLon", null)!!.toDouble(), java.time.ZoneId.of(prefs.getString("homeZone", null)).id)
                }
            }.getOrNull(),
            meId = prefs.getString("meId", null),
            aiEnabled = prefs.getBoolean("aiEnabled", false),
        )
    }

    fun save(s: AppSettings) {
        prefs.edit()
            .putString("ayanamsa", s.ayanamsa.name)
            .putString("node", s.nodeType.name)
            .putString("style", s.chartStyle.name)
            .putString("dashaYear", s.dashaYearDays.toString())
            .putString("homeName", s.home?.name)
            .putString("homeCountry", s.home?.country)
            .putString("homeLat", s.home?.latitude?.toString())
            .putString("homeLon", s.home?.longitude?.toString())
            .putString("homeZone", s.home?.zoneId)
            .putString("meId", s.meId)
            .putBoolean("aiEnabled", s.aiEnabled)
            .apply()
    }

    private inline fun <reified E : Enum<E>> enumOr(name: String?, default: E): E =
        name?.let { runCatching { enumValueOf<E>(it) }.getOrNull() } ?: default
}
