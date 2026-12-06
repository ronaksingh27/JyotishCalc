package com.jyotishcalc.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jyotishcalc.data.Profile
import com.jyotishcalc.engine.ManglikStatus
import com.jyotishcalc.engine.MatchResult
import com.jyotishcalc.engine.Matching

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MatchScreen(vm: MainViewModel) {
    val profiles by vm.profiles.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var groomId by rememberSaveable { mutableStateOf<String?>(null) }
    var brideId by rememberSaveable { mutableStateOf<String?>(null) }
    val groom = profiles.firstOrNull { it.id == groomId }
    val bride = profiles.firstOrNull { it.id == brideId }
    var result by remember { mutableStateOf<MatchResult?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(groom, bride, settings.calcConfig) {
        result = null; error = null
        if (groom != null && bride != null) {
            runCatching { vm.match(groom, bride) }.onSuccess { result = it }.onFailure { error = it.message }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Kundli matching") },
                navigationIcon = { IconButton(onClick = { vm.back() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
                actions = {
                    val r = result
                    if (r != null && groom != null && bride != null) {
                        TextButton(onClick = {
                            ShareActions.copyText(context, "Kundli matching", Matching.toText(groom.name, bride.name, r))
                        }) { Text("Copy") }
                    }
                },
            )
        },
    ) { pad ->
        LazyColumn(Modifier.fillMaxSize().padding(pad), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (profiles.size < 2) {
                item { Text("Save at least two charts first (use New chart on the home screen).") }
                return@LazyColumn
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ProfilePicker("Groom", groom, profiles, Modifier.weight(1f)) { groomId = it.id }
                    ProfilePicker("Bride", bride, profiles, Modifier.weight(1f)) { brideId = it.id }
                }
            }
            error?.let { e -> item { Text("Could not calculate: $e", color = MaterialTheme.colorScheme.error) } }
            val r = result ?: return@LazyColumn
            item {
                Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
                    Column(Modifier.padding(16.dp)) {
                        Text("${Matching.fmt(r.total)} / ${MatchResult.MAX}", fontSize = 36.sp, fontWeight = FontWeight.Bold)
                        Text(r.verdict, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            item {
                DataTable(
                    headers = listOf("Koota", "Groom", "Bride", "Points"),
                    widths = listOf(110.dp, 96.dp, 96.dp, 64.dp),
                    rows = r.kootas.map { listOf(it.name, it.groomValue, it.brideValue, "${Matching.fmt(it.score)}/${it.max}") },
                )
            }
            r.kootas.mapNotNull { k -> k.note }.forEach { note -> item { Text(note, style = MaterialTheme.typography.bodyMedium) } }
            item {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        Text("Manglik (Mars) check", style = MaterialTheme.typography.titleMedium)
                        Text("${groom!!.name}: ${manglikLine(r.groomManglik)}")
                        Text("${bride!!.name}: ${manglikLine(r.brideManglik)}")
                        Text(r.manglikNote, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 6.dp))
                    }
                }
            }
            item {
                Text(
                    "Ashtakoota uses each person's Moon sign and nakshatra. Regional traditions score a few cells differently, " +
                        "and a full compatibility reading also looks at both complete charts.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

private fun manglikLine(m: ManglikStatus): String = when {
    m.fromLagna && m.fromMoon -> "Manglik (Mars ${ordinal(m.marsHouseLagna)} from Lagna, ${ordinal(m.marsHouseMoon)} from Moon)"
    m.fromLagna -> "Manglik from Lagna (Mars ${ordinal(m.marsHouseLagna)}); not from Moon"
    m.fromMoon -> "Manglik from Moon (Mars ${ordinal(m.marsHouseMoon)}); not from Lagna"
    else -> "Not Manglik"
}

private fun ordinal(n: Int) = com.jyotishcalc.engine.Highlights.ord(n)

@Composable
private fun ProfilePicker(label: String, selected: Profile?, profiles: List<Profile>, modifier: Modifier, onPick: (Profile) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth()) {
            Text(selected?.name ?: "Choose $label", maxLines = 1)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            profiles.forEach { p ->
                DropdownMenuItem(text = { Text(p.name) }, onClick = { onPick(p); open = false })
            }
        }
    }
}
