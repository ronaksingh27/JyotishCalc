package com.jyotishcalc.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import android.widget.Toast
import com.jyotishcalc.engine.ChartExport
import com.jyotishcalc.engine.Highlights
import com.jyotishcalc.engine.Highlight
import androidx.compose.material3.Button
import androidx.compose.runtime.LaunchedEffect
import android.content.Intent
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jyotishcalc.data.ChartStyle
import com.jyotishcalc.data.Profile
import com.jyotishcalc.engine.DashaPeriod
import com.jyotishcalc.engine.JulianDay
import com.jyotishcalc.engine.NatalChart
import com.jyotishcalc.engine.Planet
import com.jyotishcalc.engine.TransitReport
import com.jyotishcalc.engine.Varga
import com.jyotishcalc.engine.Vimshottari
import com.jyotishcalc.engine.formatDms
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset

private val TABS = listOf("Charts", "Daily", "Highlights", "Planets", "Dasha", "Transits", "Panchang", "Ashtakavarga")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChartScreen(vm: MainViewModel, profile: Profile) {
    val state by vm.chart.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    var tabName by rememberSaveable { mutableStateOf(TABS.first()) }
    val aiState by vm.aiState.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { vm.checkAi() }
    // "Ask" exists only on phones that can run Gemini Nano; everywhere else the tab is absent.
    val supportsAi = aiState !is AiState.Hidden && aiState !is AiState.Checking
    val tabs = if (supportsAi) TABS.take(2) + "Ask" + TABS.drop(2) else TABS
    val tab = tabs.indexOf(tabName).coerceAtLeast(0)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val measurer = rememberTextMeasurer()
    var menu by remember { mutableStateOf(false) }
    val ready = state as? ChartState.Ready
    fun toast(msg: String) = Toast.makeText(context, msg, Toast.LENGTH_LONG).show()

    val saveJson = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        val r = vm.chart.value as? ChartState.Ready
        if (uri != null && r != null) scope.launch {
            runCatching {
                val json = withContext(Dispatchers.Default) { ChartExport.toJson(r.chart, ShareActions.generator(context), r.transit) }
                ShareActions.write(context, uri, json.toByteArray(Charsets.UTF_8))
            }.onSuccess { toast("Saved. The file isn't encrypted, so keep it somewhere private.") }
                .onFailure { toast("Couldn't save: ${it.message}") }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(profile.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            "${profile.localDateTime.toLocalDate()} ${profile.localDateTime.toLocalTime()} · ${profile.placeName}",
                            style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                },
                navigationIcon = { IconButton(onClick = { vm.back() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
                actions = {
                    Box {
                        IconButton(enabled = ready != null, onClick = { menu = true }) { Icon(Icons.Default.Share, "Share or export") }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            DropdownMenuItem(text = { Text("Share chart image") }, onClick = {
                                menu = false
                                ready?.let { r ->
                                    scope.launch {
                                        runCatching {
                                            ShareActions.shareImage(context, renderShareImage(r.chart, settings.chartStyle, measurer), profile.name)
                                        }.onFailure { toast("Couldn't share: ${it.message}") }
                                    }
                                }
                            })
                            DropdownMenuItem(text = { Text("Copy as text") }, onClick = {
                                menu = false
                                ready?.let { ShareActions.copyText(context, "Birth chart", ChartExport.toText(it.chart, ShareActions.generator(context))) }
                            })
                            DropdownMenuItem(text = { Text("Save full data (JSON)") }, onClick = {
                                menu = false
                                saveJson.launch("${ShareActions.safeName(profile.name)}-chart.json")
                            })
                        }
                    }
                    IconButton(onClick = { vm.navigate(Route.Edit(profile)) }) { Icon(Icons.Default.Edit, "Edit birth details") }
                },
            )
        },
    ) { pad ->
        Column(Modifier.fillMaxSize().padding(pad)) {
            ScrollableTabRow(selectedTabIndex = tab, edgePadding = 8.dp) {
                tabs.forEachIndexed { i, t -> Tab(selected = tab == i, onClick = { tabName = t }, text = { Text(t) }) }
            }
            when (val s = state) {
                ChartState.Loading -> Centered { CircularProgressIndicator() }
                is ChartState.Error -> Centered { Text("Could not calculate: ${s.message}", color = MaterialTheme.colorScheme.error) }
                is ChartState.Ready -> when (tabs[tab]) {
                    "Charts" -> ChartsTab(s.chart, settings.chartStyle)
                    "Daily" -> DailyTab(vm, profile, s.daily)
                    "Ask" -> AskTab(vm)
                    "Highlights" -> HighlightsTab(vm, s.chart, s.transit)
                    "Planets" -> PlanetsTab(s.chart)
                    "Dasha" -> DashaTab(s.chart)
                    "Transits" -> TransitsTab(vm, s.chart, s.transit, settings.chartStyle)
                    "Panchang" -> PanchangTab(s.chart)
                    else -> AshtakavargaTab(s.chart)
                }
            }
        }
    }
}

@Composable
private fun Centered(content: @Composable () -> Unit) =
    Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) { content() }

// ---------------------------------------------------------------------------------- Charts
@Composable
private fun ChartsTab(chart: NatalChart, style: ChartStyle) {
    var varga by rememberSaveable { mutableStateOf(Varga.D1) }
    val vc = chart.varga(varga)
    val d1 = chart.varga(Varga.D1)
    val labels = chart.grahas.mapValues { planetLabel(it.key, it.value.retrograde) }
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(Varga.entries) { v ->
                    FilterChip(selected = v == varga, onClick = { varga = v }, label = { Text(v.code) })
                }
            }
        }
        item {
            Text("${varga.code} · ${varga.title}", style = MaterialTheme.typography.titleMedium)
        }
        item { ChartDiagram(vc.lagna, vc.signs, style, labels = labels, centerTitle = varga.code) }
        item {
            DataTable(
                headers = listOf("Graha", "Sign", "Lord", if (varga == Varga.D1) "House" else "Vargottama"),
                widths = listOf(84.dp, 110.dp, 84.dp, 96.dp),
                rows = (listOf<Planet?>(null) + Planet.entries).map { p ->
                    if (p == null) listOf("Lagna", vc.lagna.display, vc.lagna.lord.display, if (varga == Varga.D1) "1" else yesNo(vc.lagna == d1.lagna))
                    else {
                        val s = vc.signs.getValue(p)
                        listOf(labels.getValue(p), s.display, s.lord.display,
                            if (varga == Varga.D1) chart.grahas.getValue(p).house.toString() else yesNo(vc.vargottama(d1, p)))
                    }
                },
            )
        }
    }
}

private fun yesNo(b: Boolean) = if (b) "Yes" else ""

// ----------------------------------------------------------------------------------- Daily
@Composable
private fun DailyTab(vm: MainViewModel, profile: Profile, daily: com.jyotishcalc.engine.DailyReading?) {
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (daily == null) {
            item { Text("Couldn't calculate today's reading.", color = MaterialTheme.colorScheme.error) }
        } else {
            item { DailyCard(vm, profile, daily) }
            item {
                Text("Traditional guidance for reflection, not advice. Times are in your phone's time zone; " +
                    "the reading updates each day when you open the app.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

// ------------------------------------------------------------------------------ Highlights
@Composable
private fun HighlightsTab(vm: MainViewModel, chart: NatalChart, transit: TransitReport?) {
    val at by vm.transitAt.collectAsStateWithLifecycle()
    val items = remember(chart, transit, at) { Highlights.compute(chart, transit, at) }
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Text(
                Highlights.DISCLAIMER + " Dasha and transits as of ${Fmt.date(at, ZoneId.systemDefault())}.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        item(key = "ai") { AiCard(vm, chart, items) }
        for ((kind, group) in items.groupBy { it.kind }) {
            item(key = kind.name) {
                Text(kind.label, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 12.dp))
            }
            items(group) { h ->
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(14.dp)) {
                        Text(h.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        Text(h.text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 4.dp))
                        Text("Why: ${h.basis}", style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
                    }
                }
            }
        }
    }
}

/** Shown only on phones with Gemini Nano (AICore). Everything runs on the device. */
@Composable
private fun AiCard(vm: MainViewModel, chart: NatalChart, items: List<Highlight>) {
    val state by vm.aiState.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val context = LocalContext.current
    LaunchedEffect(Unit) { vm.checkAi() }
    if (!settings.aiEnabled || state is AiState.Hidden || state is AiState.Checking) return
    var reporting by remember { mutableStateOf(false) }
    if (reporting) AiReportDialog(onDismiss = { reporting = false }) { reporting = false; vm.hideHighlightsAi() }
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer)) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Explain in plain words", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            when (val s = state) {
                AiState.Hidden, AiState.Checking -> {}
                AiState.NeedsDownload -> {
                    Text("This phone supports on-device AI (Gemini Nano). Android downloads the model once; after that, " +
                        "explanations are written on your phone and nothing is sent anywhere.", style = MaterialTheme.typography.bodySmall)
                    Button(onClick = { vm.downloadAi() }) { Text("Set up") }
                }
                is AiState.Downloading -> Text("Android is downloading the model" + (s.percent?.let { " ($it%)" } ?: "…") +
                    " You can keep using the app.", style = MaterialTheme.typography.bodySmall)
                AiState.Ready -> Button(onClick = { vm.explain(chart, items) }) { Text("Explain these highlights") }
                is AiState.Writing -> Text(s.text.ifEmpty { "Writing…" }, style = MaterialTheme.typography.bodyMedium)
                is AiState.Done -> {
                    Text(s.text, style = MaterialTheme.typography.bodyMedium)
                    Text(
                        "Written on this phone by Gemini Nano from the highlights below; it can be imperfect." +
                            if (s.filtered) " Some sentences were removed by the safety filter." else "",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        TextButton(onClick = { ShareActions.copyText(context, "Chart explanation", s.text) }) { Text("Copy") }
                        TextButton(onClick = { vm.explain(chart, items) }) { Text("Rewrite") }
                        TextButton(onClick = { reporting = true }) { Text("Report") }
                    }
                }
                is AiState.Failed -> {
                    Text(s.message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    TextButton(onClick = { vm.explain(chart, items) }) { Text("Try again") }
                }
            }
        }
    }
}

// --------------------------------------------------------------------------------- Planets
@Composable
private fun PlanetsTab(chart: NatalChart) {
    val d9 = chart.varga(Varga.D9)
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            InfoCard(
                "Lagna ${chart.lagna.display} ${formatDms(chart.ascendant)}",
                "${com.jyotishcalc.engine.Nakshatra.ofLongitude(chart.ascendant).display} pada ${com.jyotishcalc.engine.Nakshatra.padaOf(chart.ascendant)} · " +
                    "${chart.config.ayanamsa.label} ${formatDms(chart.ayanamsa, withinSign = false)}",
            )
        }
        item {
            DataTable(
                headers = listOf("Graha", "Sign", "Degree", "Nakshatra", "Pada", "Star lord", "House", "Dignity", "D9", "Flags"),
                widths = listOf(64.dp, 96.dp, 86.dp, 130.dp, 44.dp, 76.dp, 52.dp, 104.dp, 96.dp, 48.dp),
                rows = Planet.entries.map { p ->
                    val g = chart.grahas.getValue(p)
                    listOf(p.display, g.sign.display, Fmt.dms(g.longitude), g.nakshatra.display, g.pada.toString(),
                        g.nakshatra.lord.display, g.house.toString(), g.dignity.label, d9.signs.getValue(p).display, g.flags())
                },
            )
        }
        item {
            Text("R = retrograde, C = combust. Houses are whole-sign from the Lagna.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

// ----------------------------------------------------------------------------------- Dasha
private data class DashaRow(val period: DashaPeriod, val expandable: Boolean)

@Composable
private fun DashaTab(chart: NatalChart) {
    val zone = chart.birth.effectiveZone
    val nowJd = JulianDay.fromInstant(Instant.now())
    val running = remember(chart) { Vimshottari.runningAt(chart.mahadashas, nowJd, depth = 5) }
    val expanded = remember(chart) {
        mutableStateListOf<String>().apply { running.take(2).forEach { add(it.label) } }
    }
    val rows = buildList {
        fun walk(periods: List<DashaPeriod>) {
            for (p in periods) {
                add(DashaRow(p, p.level < 4))
                if (p.level < 4 && p.label in expanded) walk(Vimshottari.subPeriods(p))
            }
        }
        walk(chart.mahadashas)
    }
    val bal = chart.dashaBalance
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        item {
            InfoCard(
                "Running now",
                running.joinToString("\n") { "${levelName(it.level)}: ${it.lord.display} → until ${Fmt.date(it.end, zone)}" }
                    .ifEmpty { "Outside the 120-year cycle" },
            )
        }
        item {
            Text(
                "Balance at birth: ${bal.lord.display} ${yearsMonthsDays(bal.remainingYears)}. Tap a period to open sub-periods.",
                style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(vertical = 8.dp),
            )
        }
        items(rows, key = { it.period.label }) { r ->
            val p = r.period
            val isRunning = running.any { it.lords == p.lords }
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(if (isRunning) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface)
                    .clickable(enabled = r.expandable) { if (p.label in expanded) expanded.remove(p.label) else expanded.add(p.label) }
                    .padding(start = (12 * (p.level - 1)).dp + 8.dp, top = 10.dp, bottom = 10.dp, end = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    (if (r.expandable) (if (p.label in expanded) "▾ " else "▸ ") else "   ") + p.lord.display,
                    fontWeight = if (p.level == 1) FontWeight.SemiBold else FontWeight.Normal,
                    modifier = Modifier.weight(1f),
                )
                Text("${Fmt.date(p.start, zone)} – ${Fmt.date(p.end, zone)}", style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

private fun levelName(level: Int) = Vimshottari.LEVEL_NAMES.split(',')[level - 1]

private fun yearsMonthsDays(years: Double): String {
    val y = years.toInt()
    val monthsF = (years - y) * 12
    val m = monthsF.toInt()
    val d = ((monthsF - m) * 30.436875).toInt()
    return "${y}y ${m}m ${d}d"
}

// -------------------------------------------------------------------------------- Transits
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TransitsTab(vm: MainViewModel, chart: NatalChart, report: TransitReport?, style: ChartStyle) {
    val at by vm.transitAt.collectAsStateWithLifecycle()
    val zone = ZoneId.systemDefault()
    var pick by remember { mutableStateOf(false) }

    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(Fmt.dateTime(at, zone), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                OutlinedButton(onClick = { vm.setTransitAt(Instant.now()) }) { Text("Now") }
                OutlinedButton(onClick = { pick = true }) { Text("Date") }
            }
        }
        if (report == null) {
            item { Centered { CircularProgressIndicator() } }
            return@LazyColumn
        }
        item {
            ChartDiagram(
                lagna = chart.lagna,
                signs = report.positions.associate { it.planet to it.sign },
                style = style,
                labels = report.positions.associate { it.planet to planetLabel(it.planet, it.retrograde) },
                centerTitle = "Transit",
            )
        }
        item {
            InfoCard(
                "Sade Sati: ${report.sadeSati.label}",
                report.kantakaShani ?: "Natal Moon in ${chart.moon.sign.display}. Houses below are counted from natal Lagna and Moon.",
            )
        }
        item {
            DataTable(
                headers = listOf("Graha", "Sign", "Degree", "Nakshatra", "From Lagna", "From Moon", "BAV", "SAV"),
                widths = listOf(64.dp, 96.dp, 86.dp, 150.dp, 84.dp, 84.dp, 48.dp, 48.dp),
                rows = report.positions.map {
                    listOf(planetLabel(it.planet, it.retrograde), it.sign.display, Fmt.dms(it.longitude),
                        "${it.nakshatra.display} ${it.pada}", it.houseFromLagna.toString(), it.houseFromMoon.toString(),
                        it.bavBindus?.toString() ?: "–", it.savBindus.toString())
                },
            )
        }
        item {
            Text("BAV: the planet's own bindus in that sign (4+ supportive). SAV: total bindus (28+ supportive).",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        item { Text("Sign changes in the next 12 months", style = MaterialTheme.typography.titleMedium) }
        items(report.upcomingIngresses) { i ->
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                Text("${i.planet.display} → ${i.to.display}", Modifier.weight(1f))
                Text(Fmt.dateTime(i.at, zone), style = MaterialTheme.typography.bodySmall)
            }
            HorizontalDivider()
        }
    }

    if (pick) {
        val state = rememberDatePickerState(
            initialSelectedDateMillis = at.atZone(zone).toLocalDate().atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
            yearRange = 1800..2399,
        )
        DatePickerDialog(
            onDismissRequest = { pick = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { ms ->
                        val day = Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC).toLocalDate()
                        val time = at.atZone(zone).toLocalTime()
                        vm.setTransitAt(day.atTime(time).atZone(zone).toInstant())
                    }
                    pick = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { pick = false }) { Text("Cancel") } },
        ) { DatePicker(state = state) }
    }
}

// -------------------------------------------------------------------------------- Panchang
@Composable
private fun PanchangTab(chart: NatalChart) {
    val b = chart.birth
    val zone = b.effectiveZone
    val p = chart.panchang
    val offset = b.instant.atZone(zone).offset.totalSeconds
    val rows = listOf(
        "Birth (local)" to "${b.localDateTime.toLocalDate()} ${b.localDateTime.toLocalTime()} (${Fmt.offset(offset)})",
        "Birth (UTC)" to Fmt.dateTime(b.instant, ZoneOffset.UTC),
        "Place" to "${b.placeName} · ${Fmt.coord(b.latitude, 'N', 'S')} ${Fmt.coord(b.longitude, 'E', 'W')}",
        "Julian day (UT)" to "%.6f".format(chart.jdUt),
        "Ayanamsa" to "${chart.config.ayanamsa.label} ${formatDms(chart.ayanamsa, withinSign = false)}",
        "Lagna" to "${chart.lagna.display} ${formatDms(chart.ascendant)}",
        "Rasi (Moon sign)" to chart.moon.sign.display,
        "Sun sign" to chart.grahas.getValue(Planet.SUN).sign.display,
        "Tithi" to "${p.paksha} ${p.tithiName} (${p.tithi}) · ${(p.tithiElapsed * 100).toInt()}% elapsed",
        "Vara" to "${p.vara} (${p.varaLord.display})",
        "Nakshatra" to "${p.nakshatra.display} pada ${p.nakshatraPada} (lord ${p.nakshatra.lord.display})",
        "Yoga" to p.yoga,
        "Karana" to p.karana,
        "Sunrise" to (p.sunrise?.let { Fmt.time(it, zone) } ?: "—"),
        "Sunset" to (p.sunset?.let { Fmt.time(it, zone) } ?: "—"),
    )
    LazyColumn(contentPadding = PaddingValues(16.dp)) {
        items(rows) { (k, v) ->
            Row(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
                Text(k, Modifier.width(140.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(v, Modifier.weight(1f))
            }
            HorizontalDivider()
        }
        item {
            Text("Vara follows the Vedic day, which begins at local sunrise.",
                style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 12.dp))
        }
    }
}

// ---------------------------------------------------------------------------- Ashtakavarga
@Composable
private fun AshtakavargaTab(chart: NatalChart) {
    val av = chart.ashtakavarga
    val order = (1..12).map { chart.lagna.plus(it) }      // columns in house order from Lagna
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { Text("Sarvashtakavarga (total 337)", style = MaterialTheme.typography.titleMedium) }
        item {
            DataTable(
                headers = listOf("House", "Sign", "Bindus", ""),
                widths = listOf(60.dp, 110.dp, 64.dp, 120.dp),
                rows = order.mapIndexed { i, s ->
                    val v = av.sav[s.ordinal]
                    listOf((i + 1).toString(), s.display, v.toString(), if (v >= 28) "supportive" else "weak")
                },
            )
        }
        item { Text("Bhinnashtakavarga", style = MaterialTheme.typography.titleMedium) }
        item {
            DataTable(
                headers = listOf("Graha") + order.map { it.short } + "Total",
                widths = listOf(72.dp) + List(12) { 38.dp } + 52.dp,
                rows = Planet.SEVEN.map { p ->
                    val b = av.bav.getValue(p)
                    listOf(p.display) + order.map { b[it.ordinal].toString() } + b.sum().toString()
                } + listOf(listOf("SAV") + order.map { av.sav[it.ordinal].toString() } + av.sav.sum().toString()),
            )
        }
        item {
            Text("Columns run in house order from the Lagna (${chart.lagna.display} first).",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

// ---------------------------------------------------------------------------------- shared
@Composable
private fun InfoCard(title: String, body: String) {
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
        Column(Modifier.padding(16.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(body, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

/** Compact table; scrolls sideways when wider than the screen. */
@Composable
fun DataTable(headers: List<String>, widths: List<Dp>, rows: List<List<String>>) {
    Column(Modifier.horizontalScroll(rememberScrollState())) {
        Row(Modifier.background(MaterialTheme.colorScheme.surfaceVariant).padding(vertical = 8.dp)) {
            headers.forEachIndexed { i, h ->
                Text(h, Modifier.width(widths[i]).padding(horizontal = 6.dp), style = MaterialTheme.typography.labelMedium, maxLines = 1)
            }
        }
        rows.forEach { r ->
            Row(Modifier.padding(vertical = 7.dp)) {
                r.forEachIndexed { i, c ->
                    Text(c, Modifier.width(widths[i]).padding(horizontal = 6.dp), style = MaterialTheme.typography.bodyMedium, maxLines = 1)
                }
            }
            HorizontalDivider(Modifier.width(widths.fold(0.dp) { a, w -> a + w }))
        }
    }
}
