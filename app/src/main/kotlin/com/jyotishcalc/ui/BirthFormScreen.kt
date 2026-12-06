package com.jyotishcalc.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.jyotishcalc.data.City
import com.jyotishcalc.data.Profile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

private val dateLabel = DateTimeFormatter.ofPattern("EEE, dd MMM yyyy", Locale.ENGLISH)
private val OFFSET_RE = Regex("""^([+-])(\d{1,2}):?(\d{2})$""")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BirthFormScreen(vm: MainViewModel, existing: Profile?) {
    var name by rememberSaveable { mutableStateOf(existing?.name ?: "") }
    var dateIso by rememberSaveable { mutableStateOf((existing?.localDateTime?.toLocalDate() ?: LocalDate.of(1990, 1, 1)).toString()) }
    var hh by rememberSaveable { mutableStateOf(existing?.localDateTime?.hour?.toString() ?: "12") }
    var mm by rememberSaveable { mutableStateOf(existing?.localDateTime?.minute?.let { "%02d".format(it) } ?: "00") }
    var ss by rememberSaveable { mutableStateOf(existing?.localDateTime?.second?.let { "%02d".format(it) } ?: "00") }
    var place by rememberSaveable { mutableStateOf(existing?.placeName ?: "") }
    var lat by rememberSaveable { mutableStateOf(existing?.latitude?.toString() ?: "") }
    var lon by rememberSaveable { mutableStateOf(existing?.longitude?.toString() ?: "") }
    var zone by rememberSaveable { mutableStateOf(existing?.zoneId ?: "") }
    var manual by rememberSaveable { mutableStateOf(false) }
    var offsetOverride by rememberSaveable {
        mutableStateOf(existing?.utcOffsetOverrideMinutes?.let { Fmt.offset(it * 60).removePrefix("UTC") } ?: "")
    }
    var query by rememberSaveable { mutableStateOf("") }
    var results by remember { mutableStateOf<List<City>>(emptyList()) }
    var showDate by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    val date = LocalDate.parse(dateIso)

    LaunchedEffect(query) {
        delay(120)   // debounce typing
        results = withContext(Dispatchers.Default) { vm.searchCities(query) }
    }

    // Live feedback: which UTC offset applies at that moment, and DST gaps/overlaps.
    val tzInfo: String? = run {
        val t = parseTime(hh, mm, ss) ?: return@run null
        if (offsetOverride.isNotBlank()) {
            return@run parseOffset(offsetOverride)?.let { "Using fixed offset ${Fmt.offset(it * 60)}" } ?: "Offset must look like +05:30"
        }
        val z = runCatching { ZoneId.of(zone) }.getOrNull() ?: return@run null
        val ldt = LocalDateTime.of(date, t)
        val offsets = z.rules.getValidOffsets(ldt)
        when (offsets.size) {
            1 -> "$zone · ${Fmt.offset(offsets[0].totalSeconds)} on that date"
            0 -> "This local time was skipped by a daylight-saving change in $zone. Check the time or set an offset."
            else -> "This local time occurred twice in $zone (clocks went back). Using ${Fmt.offset(offsets[0].totalSeconds)}; set an offset to choose."
        }
    }

    fun save() {
        val t = parseTime(hh, mm, ss) ?: return run { error = "Enter a valid time (24-hour clock)." }
        val la = lat.toDoubleOrNull()?.takeIf { it in -90.0..90.0 } ?: return run { error = "Choose a place or enter a latitude between -90 and 90." }
        val lo = lon.toDoubleOrNull()?.takeIf { it in -180.0..180.0 } ?: return run { error = "Enter a longitude between -180 and 180." }
        val z = runCatching { ZoneId.of(zone.trim()) }.getOrNull() ?: return run { error = "Unknown time zone. Use an IANA name like Asia/Kolkata." }
        val off = if (offsetOverride.isBlank()) null else parseOffset(offsetOverride) ?: return run { error = "Offset must look like +05:30." }
        if (date.year !in 1800..2399) return run { error = "Dates from 1800 to 2399 are supported." }
        error = null
        vm.saveProfile(
            Profile(
                id = existing?.id ?: java.util.UUID.randomUUID().toString(),
                name = name.trim().ifEmpty { "Unnamed" },
                localDateTime = LocalDateTime.of(date, t),
                zoneId = z.id, latitude = la, longitude = lo,
                placeName = place.ifBlank { "%.4f, %.4f".format(la, lo) },
                utcOffsetOverrideMinutes = off,
            ),
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (existing == null) "New chart" else "Edit chart") },
                navigationIcon = {
                    IconButton(onClick = { vm.back() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
                },
                actions = { TextButton(onClick = ::save) { Text("Save") } },
            )
        },
    ) { pad ->
        Column(
            Modifier.fillMaxSize().padding(pad).imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedTextField(name, { name = it }, label = { Text("Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())

            OutlinedButton(onClick = { showDate = true }, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Default.DateRange, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Date of birth: ${dateLabel.format(date)}")
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                val num = KeyboardOptions(keyboardType = KeyboardType.Number)
                OutlinedTextField(hh, { hh = it.filter(Char::isDigit).take(2) }, label = { Text("Hour") }, singleLine = true, keyboardOptions = num, modifier = Modifier.weight(1f))
                OutlinedTextField(mm, { mm = it.filter(Char::isDigit).take(2) }, label = { Text("Min") }, singleLine = true, keyboardOptions = num, modifier = Modifier.weight(1f))
                OutlinedTextField(ss, { ss = it.filter(Char::isDigit).take(2) }, label = { Text("Sec") }, singleLine = true, keyboardOptions = num, modifier = Modifier.weight(1f))
            }
            Text("24-hour local time as recorded at birth.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

            HorizontalDivider()
            Text("Place of birth", style = MaterialTheme.typography.titleMedium)
            if (place.isNotBlank() && lat.isNotBlank()) {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp)) {
                        Text(place, style = MaterialTheme.typography.bodyLarge)
                        val la = lat.toDoubleOrNull(); val lo = lon.toDoubleOrNull()
                        if (la != null && lo != null) {
                            Text("${Fmt.coord(la, 'N', 'S')}  ${Fmt.coord(lo, 'E', 'W')}  ·  $zone", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Enter coordinates manually", Modifier.weight(1f))
                Switch(checked = manual, onCheckedChange = { manual = it })
            }
            if (!manual) {
                OutlinedTextField(query, { query = it }, label = { Text("Search city (offline)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                results.forEach { c ->
                    ListItem(
                        modifier = Modifier.clickable {
                            place = c.label; lat = c.latitude.toString(); lon = c.longitude.toString(); zone = c.zoneId
                            query = ""; results = emptyList()
                        },
                        headlineContent = { Text(c.label) },
                        supportingContent = { Text("${Fmt.coord(c.latitude, 'N', 'S')}  ${Fmt.coord(c.longitude, 'E', 'W')}  ·  ${c.zoneId}") },
                    )
                }
                if (query.length >= 2 && results.isEmpty()) {
                    Text("No match. Try another spelling or a nearby larger town, or enter coordinates manually.",
                        style = MaterialTheme.typography.bodySmall)
                }
            } else {
                OutlinedTextField(place, { place = it }, label = { Text("Place name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val dec = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                    OutlinedTextField(lat, { lat = it }, label = { Text("Latitude (+N)") }, singleLine = true, keyboardOptions = dec, modifier = Modifier.weight(1f))
                    OutlinedTextField(lon, { lon = it }, label = { Text("Longitude (+E)") }, singleLine = true, keyboardOptions = dec, modifier = Modifier.weight(1f))
                }
                OutlinedTextField(zone, { zone = it }, label = { Text("Time zone (e.g. Asia/Kolkata)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }

            OutlinedTextField(
                offsetOverride, { offsetOverride = it },
                label = { Text("UTC offset override (optional, e.g. +05:30)") }, singleLine = true,
                supportingText = { Text("Use for old records with local mean time or war time.") },
                modifier = Modifier.fillMaxWidth(),
            )
            tzInfo?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary) }
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }

            Button(onClick = ::save, modifier = Modifier.fillMaxWidth()) { Text("Calculate chart") }
        }
    }

    if (showDate) {
        val state = rememberDatePickerState(
            initialSelectedDateMillis = date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
            yearRange = 1800..2399,
        )
        DatePickerDialog(
            onDismissRequest = { showDate = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let {
                        dateIso = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate().toString()
                    }
                    showDate = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { showDate = false }) { Text("Cancel") } },
        ) { DatePicker(state = state) }
    }
}

private fun parseTime(h: String, m: String, s: String): LocalTime? {
    val hi = h.toIntOrNull() ?: return null
    val mi = m.ifEmpty { "0" }.toIntOrNull() ?: return null
    val si = s.ifEmpty { "0" }.toIntOrNull() ?: return null
    if (hi !in 0..23 || mi !in 0..59 || si !in 0..59) return null
    return LocalTime.of(hi, mi, si)
}

/** "+05:30" → 330 minutes. */
private fun parseOffset(s: String): Int? {
    val m = OFFSET_RE.matchEntire(s.trim()) ?: return null
    val h = m.groupValues[2].toInt()
    val min = m.groupValues[3].toInt()
    if (h > 14 || min > 59) return null
    val total = h * 60 + min
    return if (m.groupValues[1] == "-") -total else total
}
