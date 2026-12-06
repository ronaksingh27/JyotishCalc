package com.jyotishcalc.ui

import android.app.Application
import androidx.compose.runtime.mutableStateListOf
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.jyotishcalc.JyotishApp
import com.jyotishcalc.data.AppSettings
import com.jyotishcalc.data.Backup
import com.jyotishcalc.data.City
import com.jyotishcalc.data.Profile
import com.jyotishcalc.engine.NatalChart
import com.jyotishcalc.engine.DailyPanchangCalc
import com.jyotishcalc.engine.DayPanchang
import com.jyotishcalc.engine.MatchResult
import com.jyotishcalc.engine.Matching
import com.jyotishcalc.engine.TransitReport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant

sealed interface Route {
    data object Profiles : Route
    data class Edit(val profile: Profile?) : Route
    data class Chart(val profile: Profile) : Route
    data object Settings : Route
    data object Today : Route
    data object Match : Route
}

sealed interface ChartState {
    data object Loading : ChartState
    data class Ready(val chart: NatalChart, val transit: TransitReport?) : ChartState
    data class Error(val message: String) : ChartState
}

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val graph = app as JyotishApp

    /** Simple back stack; survives rotation because it lives in the ViewModel. */
    val backStack = mutableStateListOf<Route>(Route.Profiles)
    val route: Route get() = backStack.last()

    private val _profiles = MutableStateFlow<List<Profile>>(emptyList())
    val profiles: StateFlow<List<Profile>> = _profiles.asStateFlow()

    private val _settings = MutableStateFlow(AppSettings())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    private val _chart = MutableStateFlow<ChartState>(ChartState.Loading)
    val chart: StateFlow<ChartState> = _chart.asStateFlow()

    private val _transitAt = MutableStateFlow(Instant.now())
    val transitAt: StateFlow<Instant> = _transitAt.asStateFlow()

    private var chartJob: Job? = null
    private var transitJob: Job? = null

    init {
        viewModelScope.launch(Dispatchers.IO) {
            _settings.value = graph.settings.load()
            _profiles.value = graph.profiles.load()
            graph.cities.preload()
            graph.ephemeris          // install ephemeris + load native lib before the first chart
            refreshToday()
        }
    }

    // ---- navigation -------------------------------------------------------------------
    fun navigate(r: Route) {
        if (r is Route.Chart) computeChart(r.profile)
        backStack.add(r)
    }

    fun back(): Boolean {
        if (backStack.size <= 1) return false
        backStack.removeAt(backStack.lastIndex)
        (route as? Route.Chart)?.let { computeChart(it.profile) }
        return true
    }

    // ---- profiles ---------------------------------------------------------------------
    fun saveProfile(p: Profile) {
        val updated = _profiles.value.filterNot { it.id == p.id } + p
        _profiles.value = updated.sortedBy { it.name.lowercase() }
        persist()
        backStack.removeAt(backStack.lastIndex)            // leave the edit screen
        if (route is Route.Chart) backStack.removeAt(backStack.lastIndex)
        navigate(Route.Chart(p))
    }

    fun deleteProfile(p: Profile) {
        _profiles.value = _profiles.value.filterNot { it.id == p.id }
        persist()
    }

    private fun persist() {
        val snapshot = _profiles.value
        viewModelScope.launch(Dispatchers.IO) { graph.profiles.save(snapshot) }
    }

    fun searchCities(q: String): List<City> = graph.cities.search(q)

    // ---- daily panchang ---------------------------------------------------------------
    private val _todayDate = MutableStateFlow(java.time.LocalDate.now())
    val todayDate: StateFlow<java.time.LocalDate> = _todayDate.asStateFlow()
    private val _today = MutableStateFlow<DayPanchang?>(null)
    val today: StateFlow<DayPanchang?> = _today.asStateFlow()
    /** False while today's panchang is being computed, so "no sunrise" isn't shown during loading. */
    private val _todayReady = MutableStateFlow(false)
    val todayReady: StateFlow<Boolean> = _todayReady.asStateFlow()
    private var todayJob: Job? = null

    fun setTodayDate(d: java.time.LocalDate) { _todayDate.value = d; refreshToday() }

    fun setHomeCity(c: City) = updateSettings(_settings.value.copy(home = c))

    fun refreshToday() {
        val home = _settings.value.home ?: run { _today.value = null; return }
        todayJob?.cancel()
        _todayReady.value = false
        todayJob = viewModelScope.launch {
            _today.value = withContext(Dispatchers.Default) {
                runCatching {
                    DailyPanchangCalc.compute(graph.ephemeris, _todayDate.value, home.latitude, home.longitude,
                        java.time.ZoneId.of(home.zoneId), _settings.value.calcConfig)
                }.getOrNull()
            }
            _todayReady.value = true
        }
    }

    // ---- matching -----------------------------------------------------------------------
    suspend fun match(groom: Profile, bride: Profile): MatchResult = withContext(Dispatchers.Default) {
        val cfg = _settings.value.calcConfig
        Matching.match(graph.calculator.natal(groom.toBirthData(), cfg), graph.calculator.natal(bride.toBirthData(), cfg))
    }

    // ---- backup / restore -------------------------------------------------------------
    suspend fun backupBytes(password: String?): ByteArray =
        withContext(Dispatchers.Default) { Backup.encode(_profiles.value, password) }

    /** Adds charts from a backup; charts already on the device (same id) are left untouched. */
    suspend fun restore(bytes: ByteArray, password: String?): String = withContext(Dispatchers.Default) {
        val incoming = Backup.decode(bytes, password)
        val have = _profiles.value.map { it.id }.toSet()
        val added = incoming.filter { it.id !in have }
        if (added.isNotEmpty()) {
            _profiles.value = (_profiles.value + added).sortedBy { it.name.lowercase() }
            persist()
        }
        val skipped = incoming.size - added.size
        "Restored ${added.size} chart${if (added.size == 1) "" else "s"}" +
            if (skipped > 0) " ($skipped already on this phone)" else ""
    }

    // ---- settings ---------------------------------------------------------------------
    fun updateSettings(s: AppSettings) {
        _settings.value = s
        viewModelScope.launch(Dispatchers.IO) { graph.settings.save(s) }
        refreshToday()
    }

    // ---- calculation ------------------------------------------------------------------
    private fun computeChart(p: Profile) {
        chartJob?.cancel()
        _chart.value = ChartState.Loading
        chartJob = viewModelScope.launch {
            _chart.value = withContext(Dispatchers.Default) {
                try {
                    val natal = graph.calculator.natal(p.toBirthData(), _settings.value.calcConfig)
                    ChartState.Ready(natal, null)
                } catch (e: Exception) {
                    ChartState.Error(e.message ?: "Calculation failed")
                }
            }
            refreshTransit()
        }
    }

    fun setTransitAt(at: Instant) {
        _transitAt.value = at
        refreshTransit()
    }

    private fun refreshTransit() {
        val ready = _chart.value as? ChartState.Ready ?: return
        transitJob?.cancel()
        transitJob = viewModelScope.launch {
            val report = withContext(Dispatchers.Default) {
                runCatching { graph.transits.report(ready.chart, _transitAt.value) }.getOrNull()
            }
            val current = _chart.value
            if (current is ChartState.Ready && current.chart === ready.chart) {
                _chart.value = current.copy(transit = report)
            }
        }
    }

    /** Re-run the open chart after settings change. */
    fun recomputeOpenChart() {
        backStack.filterIsInstance<Route.Chart>().lastOrNull()?.let { computeChart(it.profile) }
    }
}
