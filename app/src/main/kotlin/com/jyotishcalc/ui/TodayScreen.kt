package com.jyotishcalc.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.unit.sp
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jyotishcalc.data.City
import com.jyotishcalc.engine.DayPanchang
import com.jyotishcalc.engine.Element
import com.jyotishcalc.engine.Quality
import com.jyotishcalc.engine.Span
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val dayTitle = DateTimeFormatter.ofPattern("EEE, d MMM yyyy", Locale.ENGLISH)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TodayScreen(vm: MainViewModel) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val day by vm.today.collectAsStateWithLifecycle()
    val date by vm.todayDate.collectAsStateWithLifecycle()
    val ready by vm.todayReady.collectAsStateWithLifecycle()
    var pickCity by remember { mutableStateOf(false) }
    val home = settings.home

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Panchang") },
                navigationIcon = { IconButton(onClick = { vm.back() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
                actions = { TextButton(onClick = { pickCity = true }) { Text(home?.name ?: "Set city") } },
            )
        },
    ) { pad ->
        Column(Modifier.fillMaxSize().padding(pad)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(onClick = { vm.setTodayDate(date.minusDays(1)) }) { Text("‹") }
                Text(dayTitle.format(date), Modifier.weight(1f).clickable { vm.setTodayDate(LocalDate.now()) },
                    style = MaterialTheme.typography.titleMedium, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                OutlinedButton(onClick = { vm.setTodayDate(date.plusDays(1)) }) { Text("›") }
            }
            val d = day
            when {
                home == null -> Message("Choose your city once to see daily timings. It's stored only on this phone.")
                !ready -> Message("Calculating…")
                d == null -> Message("The Sun doesn't rise or set at ${home.name} on this date, so sunrise-based timings don't apply.")
                else -> PanchangBody(d, ZoneId.of(home.zoneId))
            }
        }
    }
    if (pickCity) CityPickerDialog(vm, onDismiss = { pickCity = false }) { vm.setHomeCity(it); pickCity = false }
}

@Composable
private fun Message(text: String) =
    Text(text, Modifier.padding(24.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)

@Composable
private fun PanchangBody(d: DayPanchang, zone: ZoneId) {
    val now = Instant.now()
    fun t(i: Instant) = Fmt.hm(i, zone)
    fun span(s: Span) = "${t(s.start)} – ${t(s.end)}"
    fun el(e: Element) = e.name + (e.endsAt?.let { " until ${t(it)}${if (it.atZone(zone).toLocalDate() != d.date) " (next day)" else ""}, then ${e.next}" } ?: "")
    val current = MaterialTheme.colorScheme.primaryContainer

    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
                Column(Modifier.padding(16.dp)) {
                    Text("${d.vara} · Moon in ${d.moonSign.display}", style = MaterialTheme.typography.titleMedium)
                    Text("Sunrise ${t(d.sunrise)} · Sunset ${t(d.sunset)}", style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
        item {
            KeyValues(listOf("Tithi" to el(d.tithi), "Nakshatra" to el(d.nakshatra), "Yoga" to el(d.yoga), "Karana" to el(d.karana)))
        }
        item { Section("Times to avoid") }
        item {
            KeyValues(listOf("Rahu Kaal" to span(d.rahuKaal), "Yamaganda" to span(d.yamaganda), "Gulika Kaal" to span(d.gulika)),
                highlight = { k -> listOf(d.rahuKaal, d.yamaganda, d.gulika)[listOf("Rahu Kaal", "Yamaganda", "Gulika Kaal").indexOf(k)].contains(now) })
        }
        item { Section("Auspicious") }
        item {
            KeyValues(listOf("Abhijit Muhurat" to span(d.abhijit) + if (d.vara == "Budhavara") " (traditionally skipped on Wednesdays)" else ""),
                highlight = { d.abhijit.contains(now) })
        }
        item { Section("Choghadiya") }
        items(d.choghadiya) { c ->
            Row(
                Modifier.fillMaxWidth().heightIn(min = 40.dp)
                    .background(if (now in c.span) current else Color.Transparent).padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(if (c.night) "Night" else "Day", Modifier.width(56.dp), style = MaterialTheme.typography.bodySmall)
                Text(c.name, Modifier.weight(1f), fontWeight = FontWeight.Medium)
                Text(c.quality.label, Modifier.width(72.dp), style = MaterialTheme.typography.bodySmall,
                    color = when (c.quality) {
                        Quality.GOOD -> MaterialTheme.colorScheme.primary
                        Quality.AVOID -> MaterialTheme.colorScheme.error
                        Quality.NEUTRAL -> MaterialTheme.colorScheme.onSurfaceVariant
                    })
                Text(span(c.span), style = MaterialTheme.typography.bodySmall)
            }
        }
        item { Section("Hora") }
        items(d.horas) { h ->
            Row(
                Modifier.fillMaxWidth().heightIn(min = 36.dp)
                    .background(if (now in h.span) current else Color.Transparent).padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(h.lord.display, Modifier.weight(1f))
                Text(span(h.span), style = MaterialTheme.typography.bodySmall)
            }
        }
        item {
            Text("Times are for ${zone.id}, based on local sunrise and sunset. The highlighted row is in effect now.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp))
        }
    }
}

@Composable
private fun Section(title: String) =
    Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp))

@Composable
private fun KeyValues(rows: List<Pair<String, String>>, highlight: (String) -> Boolean = { false }) {
    Column {
        rows.forEach { (k, v) ->
            Row(
                Modifier.fillMaxWidth()
                    .background(if (highlight(k)) MaterialTheme.colorScheme.errorContainer else Color.Transparent)
                    .padding(vertical = 8.dp, horizontal = 4.dp),
            ) {
                Text(k, Modifier.width(120.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(v, Modifier.weight(1f))
            }
            HorizontalDivider()
        }
    }
}

/** Compact one-glance summary for the home screen. */
@Composable
fun TodayCard(vm: MainViewModel, onOpen: () -> Unit) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val day by vm.today.collectAsStateWithLifecycle()
    var pickCity by remember { mutableStateOf(false) }
    val home = settings.home
    Card(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
            .clickable { if (home == null) pickCity = true else onOpen() },
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
    ) {
        Column(Modifier.padding(16.dp)) {
            val d = day
            if (home == null) {
                Text("Today's panchang", style = MaterialTheme.typography.titleMedium)
                Text("Tap to choose your city for daily Rahu Kaal, Choghadiya and tithi.", style = MaterialTheme.typography.bodyMedium)
            } else if (d != null) {
                val z = ZoneId.of(home.zoneId)
                Text("Today · ${home.name}", style = MaterialTheme.typography.labelLarge)
                Text("${d.tithi.name} · ${d.nakshatra.name}", style = MaterialTheme.typography.titleMedium)
                Text("Rahu Kaal ${Fmt.hm(d.rahuKaal.start, z)} – ${Fmt.hm(d.rahuKaal.end, z)} · Sunrise ${Fmt.hm(d.sunrise, z)}",
                    style = MaterialTheme.typography.bodyMedium)
            } else {
                Text("Today · ${home.name}", style = MaterialTheme.typography.titleMedium)
            }
        }
    }
    if (pickCity) CityPickerDialog(vm, onDismiss = { pickCity = false }) { vm.setHomeCity(it); pickCity = false }
}

@Composable
fun CityPickerDialog(vm: MainViewModel, onDismiss: () -> Unit, onPick: (City) -> Unit) {
    var q by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<City>>(emptyList()) }
    LaunchedEffect(q) {
        delay(120)
        results = withContext(Dispatchers.Default) { vm.searchCities(q) }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Your city") },
        text = {
            Column {
                OutlinedTextField(q, { q = it }, label = { Text("Search (offline)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                LazyColumn(Modifier.heightIn(max = 320.dp)) {
                    items(results.take(12)) { c ->
                        ListItem(modifier = Modifier.clickable { onPick(c) }, headlineContent = { Text(c.label) },
                            supportingContent = { Text(c.zoneId) })
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** Personal daily reading for the chart marked as "Me". Rules first; optional on-device AI rewrite. */
@Composable
fun YourDayCard(vm: MainViewModel) {
    val day by vm.yourDay.collectAsStateWithLifecycle()
    val profiles by vm.profiles.collectAsStateWithLifecycle()
    val aiAvailable by vm.aiState.collectAsStateWithLifecycle()
    val dayAi by vm.dayAi.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val context = androidx.compose.ui.platform.LocalContext.current
    var showWhy by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { vm.checkAi() }

    val d = day
    if (d == null) {
        if (profiles.size > 1) {
            Text("Tap ★ next to your own chart to see Your day here.",
                Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        return
    }
    val r = d.reading
    val cs = MaterialTheme.colorScheme
    val (accent, tint) = when (r.rating) {
        com.jyotishcalc.engine.DayRating.FAVOURABLE -> cs.primary to cs.primaryContainer
        com.jyotishcalc.engine.DayRating.CAREFUL -> cs.error to cs.errorContainer
        com.jyotishcalc.engine.DayRating.MIXED -> cs.secondary to cs.secondaryContainer
    }
    val alert = r.lines.firstOrNull { it.title.startsWith("Chandrashtama until") }
    val rows = r.lines.filter { it !== alert }

    Card(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        colors = CardDefaults.cardColors(containerColor = cs.surfaceContainerHigh),
    ) {
        Column {
            // Header band: date, whose chart, and the day's rating as the headline.
            Column(
                Modifier.fillMaxWidth().background(tint.copy(alpha = 0.55f)).padding(horizontal = 18.dp, vertical = 14.dp),
            ) {
                Text(
                    "YOUR DAY · ${dayHeader.format(r.date).uppercase()}",
                    style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant, letterSpacing = 1.2.sp,
                )
                Text(r.rating.label, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold,
                    color = accent, modifier = Modifier.padding(top = 2.dp))
                Text(d.profile.name, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
            }

            Column(Modifier.padding(horizontal = 18.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                alert?.let { a ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(cs.errorContainer).padding(12.dp),
                    ) {
                        Column {
                            Text(a.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = cs.onErrorContainer)
                            Text(a.text, style = MaterialTheme.typography.bodySmall, color = cs.onErrorContainer)
                            if (showWhy) Text(a.basis, style = MaterialTheme.typography.labelSmall, color = cs.onErrorContainer.copy(alpha = 0.75f),
                                modifier = Modifier.padding(top = 4.dp))
                        }
                    }
                }

                // Optional on-device AI note, shown as a quote above the facts.
                when (val ai = if (settings.aiEnabled) dayAi else AiState.Hidden) {
                    is AiState.Writing, is AiState.Done -> Row(Modifier.fillMaxWidth()) {
                        Box(Modifier.width(3.dp).heightIn(min = 40.dp).clip(RoundedCornerShape(2.dp)).background(accent))
                        Column(Modifier.padding(start = 12.dp)) {
                            Text(
                                (ai as? AiState.Writing)?.text?.ifEmpty { "Writing…" } ?: (ai as AiState.Done).text,
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            if (ai is AiState.Done) Text(
                                "Written on this phone by Gemini Nano" + if (ai.filtered) " · some sentences removed by the safety filter" else "",
                                style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp),
                            )
                        }
                    }
                    is AiState.Failed -> Text(ai.message, style = MaterialTheme.typography.bodySmall, color = cs.error)
                    else -> {}
                }

                rows.forEach { l ->
                    Row(verticalAlignment = Alignment.Top) {
                        Box(
                            Modifier.padding(top = 6.dp).size(8.dp).clip(CircleShape).background(
                                when (l.tone) {
                                    com.jyotishcalc.engine.Tone.GOOD -> cs.primary
                                    com.jyotishcalc.engine.Tone.CAUTION -> cs.error
                                    com.jyotishcalc.engine.Tone.NEUTRAL -> cs.outline
                                },
                            ),
                        )
                        Column(Modifier.padding(start = 12.dp)) {
                            Text(l.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Medium)
                            Text(l.text, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                            if (showWhy) Text(l.basis, style = MaterialTheme.typography.labelSmall, color = cs.outline,
                                modifier = Modifier.padding(top = 2.dp))
                        }
                    }
                }
            }

            // Actions: one quiet row.
            Row(Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { showWhy = !showWhy }) { Text(if (showWhy) "Hide why" else "Why?") }
                val canAi = settings.aiEnabled &&
                    (aiAvailable is AiState.Ready || aiAvailable is AiState.Done || aiAvailable is AiState.Writing)
                if (canAi && dayAi !is AiState.Writing) {
                    TextButton(onClick = { vm.explainDay() }) { Text(if (dayAi is AiState.Done) "Rewrite" else "Explain in plain words") }
                }
                Spacer(Modifier.weight(1f))
                if (dayAi is AiState.Done) {
                    TextButton(onClick = {
                        context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW,
                            android.net.Uri.parse("https://github.com/ronaksingh27/JyotishCalc/issues/new?title=Problem+with+AI+daily+note")))
                    }) { Text("Report") }
                }
            }
        }
    }
}

private val dayHeader = DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH)
