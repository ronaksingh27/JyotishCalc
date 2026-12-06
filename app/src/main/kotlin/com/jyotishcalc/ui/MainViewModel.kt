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

sealed interface AiState {
    data object Checking : AiState                     // support not known yet
    data object Hidden : AiState                       // unsupported phone: AI switch stays disabled
    data object NeedsDownload : AiState
    data class Downloading(val percent: Int?) : AiState
    data object Ready : AiState
    data class Writing(val text: String) : AiState
    data class Done(val text: String, val filtered: Boolean) : AiState
    data class Failed(val message: String) : AiState
}

sealed interface ChartState {
    data object Loading : ChartState
    data class Ready(
        val chart: NatalChart,
        val transit: TransitReport?,
        val daily: com.jyotishcalc.engine.DailyReading? = null,
    ) : ChartState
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
            launch(Dispatchers.Main) { checkAi() }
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
        viewModelScope.launch(Dispatchers.IO) { graph.chats.delete(p.id) }
        persist()
    }

    private fun persist() {
        val snapshot = _profiles.value
        viewModelScope.launch(Dispatchers.IO) { graph.profiles.save(snapshot) }
    }

    fun searchCities(q: String): List<City> = graph.cities.search(q)

    // ---- on-device AI (Gemini Nano, supported phones only) -------------------------------
    private val ai by lazy { com.jyotishcalc.ai.OnDeviceAi() }
    private val _ai = MutableStateFlow<AiState>(AiState.Checking)
    val aiState: StateFlow<AiState> = _ai.asStateFlow()
    private var aiJob: Job? = null

    fun checkAi() {
        if (_ai.value !is AiState.Checking) return
        viewModelScope.launch {
            _ai.value = when (ai.availability()) {
                com.jyotishcalc.ai.AiAvailability.AVAILABLE -> AiState.Ready
                com.jyotishcalc.ai.AiAvailability.NEEDS_DOWNLOAD -> AiState.NeedsDownload
                com.jyotishcalc.ai.AiAvailability.UNAVAILABLE -> AiState.Hidden
            }
        }
    }

    /** The Settings switch. Turning it on starts the one-time model download if the phone needs it. */
    fun setAiEnabled(on: Boolean) {
        if (on && (_ai.value is AiState.Hidden || _ai.value is AiState.Checking)) return
        updateSettings(_settings.value.copy(aiEnabled = on))
        if (on && (_ai.value is AiState.NeedsDownload || _ai.value is AiState.Failed)) downloadAi()
        if (!on) { aiJob?.cancel(); if (_dayAi.value is AiState.Writing) _dayAi.value = AiState.Hidden }
    }

    fun downloadAi() {
        aiJob?.cancel()
        aiJob = viewModelScope.launch {
            var total = 0L
            _ai.value = AiState.Downloading(null)
            try {
                ai.download().collect { s ->
                    when (s) {
                        is com.google.mlkit.genai.common.DownloadStatus.DownloadStarted -> {
                            total = s.bytesToDownload; _ai.value = AiState.Downloading(0)
                        }
                        is com.google.mlkit.genai.common.DownloadStatus.DownloadProgress ->
                            _ai.value = AiState.Downloading(if (total > 0) (s.totalBytesDownloaded * 100 / total).toInt() else null)
                        is com.google.mlkit.genai.common.DownloadStatus.DownloadCompleted -> _ai.value = AiState.Ready
                        is com.google.mlkit.genai.common.DownloadStatus.DownloadFailed ->
                            _ai.value = AiState.Failed("Download failed: ${s.e.message}")
                        else -> {}
                    }
                }
            } catch (e: Exception) {
                _ai.value = AiState.Failed("Download failed: ${e.message}")
            }
        }
    }

    fun explain(chart: NatalChart, highlights: List<com.jyotishcalc.engine.Highlight>) {
        aiJob?.cancel()
        aiJob = viewModelScope.launch {
            val sb = StringBuilder()
            _ai.value = AiState.Writing("")
            try {
                ai.stream(com.jyotishcalc.engine.AiPrompt.SYSTEM, com.jyotishcalc.engine.AiPrompt.user(chart, highlights))
                    .collect { sb.append(it); _ai.value = AiState.Writing(sb.toString()) }
                val (clean, filtered) = com.jyotishcalc.engine.AiPrompt.sanitize(sb.toString())
                _ai.value = AiState.Done(clean, filtered)
            } catch (e: Exception) {
                _ai.value = AiState.Failed("Couldn't generate: ${e.message}")
            }
        }
    }

    /** A new chart must never show the previous person's explanation. */
    private fun resetAiOutput() {
        if (_ai.value is AiState.Writing || _ai.value is AiState.Done || _ai.value is AiState.Failed) {
            aiJob?.cancel(); _ai.value = AiState.Ready
        }
    }

    override fun onCleared() {
        runCatching { ai.close() }
    }

    // ---- daily reading per chart (rule-based; optional on-device AI rewrite, once per day) -----
    private val _dayAi = MutableStateFlow<AiState>(AiState.Hidden)
    val dayAi: StateFlow<AiState> = _dayAi.asStateFlow()
    private val dayPrefs by lazy { getApplication<android.app.Application>().getSharedPreferences("day_ai", android.content.Context.MODE_PRIVATE) }

    private fun dayKey(profileId: String, r: com.jyotishcalc.engine.DailyReading) =
        "$profileId|${r.date}|${_settings.value.calcConfig.hashCode()}"

    private fun loadCachedDayAi(profileId: String, r: com.jyotishcalc.engine.DailyReading?) {
        val cached = r?.let { dayPrefs.getString(dayKey(profileId, it), null) }
        _dayAi.value = if (cached != null) AiState.Done(cached, false) else AiState.Hidden
    }

    /** User flagged the daily AI note: hide it and forget the cached copy. */
    fun hideDayAi(profile: Profile, reading: com.jyotishcalc.engine.DailyReading) {
        dayPrefs.edit().remove(dayKey(profile.id, reading)).apply()
        _dayAi.value = AiState.Hidden
    }

    /** User flagged the Highlights AI text: hide it. */
    fun hideHighlightsAi() {
        if (_ai.value is AiState.Done || _ai.value is AiState.Failed) _ai.value = AiState.Ready
    }

    fun explainDay(profile: Profile, reading: com.jyotishcalc.engine.DailyReading) {
        aiJob?.cancel()
        aiJob = viewModelScope.launch {
            val sb = StringBuilder()
            _dayAi.value = AiState.Writing("")
            try {
                ai.stream(com.jyotishcalc.engine.AiPrompt.SYSTEM_DAILY, com.jyotishcalc.engine.AiPrompt.dailyUser(reading))
                    .collect { sb.append(it); _dayAi.value = AiState.Writing(sb.toString()) }
                val (clean, filtered) = com.jyotishcalc.engine.AiPrompt.sanitize(sb.toString())
                // Drop notes from earlier days; keep today's for each chart.
                val today = reading.date.toString()
                val editor = dayPrefs.edit()
                dayPrefs.all.keys.filter { !it.contains("|$today|") }.forEach { editor.remove(it) }
                editor.putString(dayKey(profile.id, reading), clean).apply()
                _dayAi.value = AiState.Done(clean, filtered)
            } catch (e: Exception) {
                _dayAi.value = AiState.Failed("Couldn't generate: ${e.message}")
            }
        }
    }

    // ---- chat per chart (on-device AI only; guarded and grounded in computed facts) ----------
    private val _chat = MutableStateFlow<List<com.jyotishcalc.data.ChatMessage>>(emptyList())
    val chat: StateFlow<List<com.jyotishcalc.data.ChatMessage>> = _chat.asStateFlow()
    private val _chatBusy = MutableStateFlow(false)
    val chatBusy: StateFlow<Boolean> = _chatBusy.asStateFlow()
    private var chatProfileId: String? = null
    private var chatJob: Job? = null

    private fun loadChat(p: Profile) {
        chatJob?.cancel()
        _chatBusy.value = false
        chatProfileId = p.id
        _chat.value = emptyList()
        viewModelScope.launch { _chat.value = withContext(Dispatchers.IO) { graph.chats.load(p.id) } }
    }

    private fun saveChat(profileId: String) {
        val snapshot = _chat.value
        viewModelScope.launch(Dispatchers.IO) { runCatching { graph.chats.save(profileId, snapshot) } }
    }

    fun ask(question: String) {
        val q = question.trim()
        if (q.isEmpty() || _chatBusy.value) return
        val ready = _chart.value as? ChartState.Ready ?: return
        val pid = chatProfileId ?: return
        val history = _chat.value
        val turns = buildList {
            var i = 0
            while (i < history.size - 1) {
                val a = history[i]; val b = history[i + 1]
                if (a.fromUser && !b.fromUser && !b.fixed) { add(com.jyotishcalc.engine.AiChat.Turn(a.text, b.text)); i += 2 } else i++
            }
        }
        val withQuestion = history + com.jyotishcalc.data.ChatMessage(true, q)
        _chat.value = withQuestion
        // Sensitive questions get a fixed reply and never reach the model.
        com.jyotishcalc.engine.AiChat.screen(q)?.let { (_, reply) ->
            _chat.value = withQuestion + com.jyotishcalc.data.ChatMessage(false, reply, fixed = true)
            saveChat(pid)
            return
        }
        _chatBusy.value = true
        chatJob = viewModelScope.launch {
            try {
                val now = Instant.now()
                val ctx = withContext(Dispatchers.Default) {
                    com.jyotishcalc.engine.AiChat.context(ready.chart, ready.daily,
                        com.jyotishcalc.engine.Highlights.compute(ready.chart, ready.transit, now), now, java.time.ZoneId.systemDefault())
                }
                val sb = StringBuilder()
                ai.stream(com.jyotishcalc.engine.AiChat.SYSTEM, com.jyotishcalc.engine.AiChat.user(ctx, turns, q)).collect { sb.append(it) }
                // Only the filtered answer is ever shown.
                val (clean, _) = com.jyotishcalc.engine.AiPrompt.sanitize(sb.toString())
                val answer = clean.ifBlank {
                    "I can only talk about what this chart shows. Try asking about the current dasha, the chart's strengths, or today."
                }
                _chat.value = withQuestion + com.jyotishcalc.data.ChatMessage(false, answer)
                saveChat(pid)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                _chat.value = withQuestion + com.jyotishcalc.data.ChatMessage(false, "Couldn't answer right now. Please try again.", fixed = true)
            } finally {
                _chatBusy.value = false
            }
        }
    }

    /** User reported an answer: replace it in place and keep the record of that on this phone only. */
    fun reportChatMessage(index: Int) {
        val pid = chatProfileId ?: return
        val list = _chat.value.toMutableList()
        if (index !in list.indices || list[index].fromUser) return
        list[index] = com.jyotishcalc.data.ChatMessage(false, "This answer was hidden after you reported it.", fixed = true)
        _chat.value = list
        saveChat(pid)
    }

    fun clearChat() {
        val pid = chatProfileId ?: return
        chatJob?.cancel()
        _chat.value = emptyList()
        viewModelScope.launch(Dispatchers.IO) { graph.chats.delete(pid) }
    }

    // ---- daily panchang ---------------------------------------------------------------
    private val _todayDate = MutableStateFlow(java.time.LocalDate.now())
    val todayDate: StateFlow<java.time.LocalDate> = _todayDate.asStateFlow()
    private val _today = MutableStateFlow<DayPanchang?>(null)
    val today: StateFlow<DayPanchang?> = _today.asStateFlow()
    /** False while today's panchang is being computed, so "no sunrise" isn't shown during loading. */
    private val _todayReady = MutableStateFlow(false)
    val todayReady: StateFlow<Boolean> = _todayReady.asStateFlow()
    private var todayJob: Job? = null

    /** Called when the app comes to the foreground, so a new day shows new readings. */
    fun onResumed() {
        _todayDate.value = java.time.LocalDate.now()
        refreshToday()
        (route as? Route.Chart)?.let { computeChart(it.profile) }   // new day → new daily reading
    }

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
        resetAiOutput()
        if (chatProfileId != p.id) loadChat(p)
        chartJob?.cancel()
        _chart.value = ChartState.Loading
        chartJob = viewModelScope.launch {
            _chart.value = withContext(Dispatchers.Default) {
                try {
                    val natal = graph.calculator.natal(p.toBirthData(), _settings.value.calcConfig)
                    val daily = runCatching {
                        com.jyotishcalc.engine.DailyReadingCalc(graph.ephemeris).compute(natal, Instant.now(), java.time.ZoneId.systemDefault())
                    }.getOrNull()
                    ChartState.Ready(natal, null, daily)
                } catch (e: Exception) {
                    ChartState.Error(e.message ?: "Calculation failed")
                }
            }
            loadCachedDayAi(p.id, (_chart.value as? ChartState.Ready)?.daily)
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
