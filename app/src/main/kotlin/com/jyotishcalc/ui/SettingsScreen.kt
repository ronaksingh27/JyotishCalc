package com.jyotishcalc.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jyotishcalc.data.ChartStyle
import com.jyotishcalc.engine.Ayanamsa
import com.jyotishcalc.engine.NodeType

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(vm: MainViewModel) {
    val s by vm.settings.collectAsStateWithLifecycle()
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Settings") },
                navigationIcon = { IconButton(onClick = { vm.back() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
            )
        },
    ) { pad ->
        Column(Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(16.dp)) {
            Section("Chart style")
            Options(ChartStyle.entries, s.chartStyle, { it.label }) { vm.updateSettings(s.copy(chartStyle = it)) }

            Section("Ayanamsa")
            Options(Ayanamsa.entries, s.ayanamsa, { it.label }) { vm.updateSettings(s.copy(ayanamsa = it)) }

            Section("Rahu / Ketu")
            Options(NodeType.entries, s.nodeType, { it.label }) { vm.updateSettings(s.copy(nodeType = it)) }

            Section("Dasha year length")
            Options(listOf(365.2425, 365.25, 360.0), s.dashaYearDays, {
                when (it) { 365.2425 -> "365.2425 days (Gregorian, default)"; 365.25 -> "365.25 days (Julian)"; else -> "360 days (Savana)" }
            }) { vm.updateSettings(s.copy(dashaYearDays = it)) }

            Section("On-device AI")
            AiSetting(vm)

            HorizontalDivider(Modifier.padding(vertical = 16.dp))
            Section("About")
            Text(
                "Privacy: this app has no internet permission. Birth details are stored only on this device, " +
                    "encrypted with a key held in the Android Keystore, and are excluded from cloud backup.\n\n" +
                    "Astronomy: Swiss Ephemeris ${runCatching { com.jyotishcalc.engine.SwissEph.version() }.getOrDefault("")} " +
                    "by Astrodienst AG, used under the GNU AGPL v3. This app is free software under the same licence; " +
                    "the full source code is available from the project repository.\n\n" +
                    "City data: GeoNames (CC BY 4.0).",
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

@Composable
private fun Section(title: String) {
    Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 16.dp, bottom = 4.dp))
}

@Composable
private fun <T> Options(options: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit) {
    Column(Modifier.selectableGroup()) {
        options.forEach { o ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .selectable(selected = o == selected, onClick = { onSelect(o) }, role = Role.RadioButton)
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(selected = o == selected, onClick = null)
                Text(label(o), Modifier.padding(start = 8.dp))
            }
        }
    }
}

@Composable
private fun AiSetting(vm: MainViewModel) {
    val s by vm.settings.collectAsStateWithLifecycle()
    val ai by vm.aiState.collectAsStateWithLifecycle()
    androidx.compose.runtime.LaunchedEffect(Unit) { vm.checkAi() }
    val supported = ai !is AiState.Hidden && ai !is AiState.Checking
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("Explain in plain words", style = MaterialTheme.typography.bodyLarge,
                color = if (supported) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f))
            Text(
                when (ai) {
                    AiState.Checking -> "Checking whether this phone supports it…"
                    AiState.Hidden -> "Not available on this phone. It needs Google's on-device model (Gemini Nano), found on recent flagships."
                    AiState.NeedsDownload -> if (s.aiEnabled) "Waiting for Android to download the model…"
                        else "Android will download Google's model once (several GB, Wi-Fi recommended). Everything then runs on this phone."
                    is AiState.Downloading -> "Android is downloading the model" + ((ai as AiState.Downloading).percent?.let { " ($it%)" } ?: "…")
                    is AiState.Failed -> "Download didn't finish. Turn the switch off and on to retry."
                    else -> "Rewrites your highlights and daily reading into plain language, on this phone. Nothing is sent anywhere."
                },
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        androidx.compose.material3.Switch(
            checked = s.aiEnabled && supported,
            onCheckedChange = { vm.setAiEnabled(it) },
            enabled = supported,
            modifier = Modifier.padding(start = 12.dp),
        )
    }
}
