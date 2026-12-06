package com.jyotishcalc.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jyotishcalc.engine.AiChat

/** Chat about this chart. Only reachable on phones that support Gemini Nano. */
@Composable
fun AskTab(vm: MainViewModel) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val ai by vm.aiState.collectAsStateWithLifecycle()
    val cs = MaterialTheme.colorScheme

    if (!settings.aiEnabled) {
        Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Chat about this chart, privately", style = MaterialTheme.typography.titleMedium)
            Text(
                "Ask questions about this chart and get answers written on your phone by Google's on-device AI. " +
                    "Answers use only this chart's calculated facts, and nothing leaves your phone. " +
                    "Android may download the AI model once (several GB, Wi-Fi recommended).",
                style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant,
            )
            Button(onClick = { vm.setAiEnabled(true) }) { Text("Turn on") }
        }
        return
    }
    when (val a = ai) {
        AiState.NeedsDownload, is AiState.Downloading -> {
            Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Getting the AI model ready", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Android is downloading the model" + ((a as? AiState.Downloading)?.percent?.let { " ($it%)" } ?: "…") +
                        " You can keep using the app; the chat opens here when it's ready.",
                    style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant,
                )
                if (a is AiState.NeedsDownload) TextButton(onClick = { vm.downloadAi() }) { Text("Start download") }
            }
        }
        else -> Chat(vm)
    }
}

@Composable
private fun Chat(vm: MainViewModel) {
    val messages by vm.chat.collectAsStateWithLifecycle()
    val busy by vm.chatBusy.collectAsStateWithLifecycle()
    var input by rememberSaveable { mutableStateOf("") }
    var reportIndex by remember { mutableStateOf<Int?>(null) }
    val listState = rememberLazyListState()
    val cs = MaterialTheme.colorScheme

    LaunchedEffect(messages.size, busy) {
        val last = listState.layoutInfo.totalItemsCount - 1
        if (last >= 0) listState.animateScrollToItem(last)
    }

    Column(Modifier.fillMaxSize()) {
        LazyColumn(
            Modifier.weight(1f).fillMaxWidth(), state = listState,
            contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (messages.isEmpty()) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Ask about this chart", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Answers are written on this phone from this chart's calculated facts. They describe tendencies, " +
                                "not certain events, and avoid health, legal and money questions.",
                            style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant,
                        )
                        AiChat.SUGGESTIONS.forEach { q -> SuggestionChip(onClick = { vm.ask(q) }, label = { Text(q) }) }
                    }
                }
            } else {
                item {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = { vm.clearChat() }) { Text("Clear chat") }
                    }
                }
            }
            itemsIndexed(messages) { i, m ->
                Column(Modifier.fillMaxWidth(), horizontalAlignment = if (m.fromUser) Alignment.End else Alignment.Start) {
                    Box(
                        Modifier.widthIn(max = 320.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(if (m.fromUser) cs.primaryContainer else cs.surfaceContainerHigh)
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                    ) {
                        Text(m.text, style = MaterialTheme.typography.bodyMedium,
                            color = if (m.fromUser) cs.onPrimaryContainer else cs.onSurface)
                    }
                    if (!m.fromUser && !m.fixed) {
                        TextButton(onClick = { reportIndex = i }) { Text("Report", style = MaterialTheme.typography.labelSmall) }
                    }
                }
            }
            if (busy) item { Text("Thinking…", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant) }
        }
        Row(
            Modifier.fillMaxWidth().imePadding().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedTextField(
                input, { input = it.take(500) }, Modifier.weight(1f),
                placeholder = { Text("Ask about this chart") }, maxLines = 4,
            )
            IconButton(
                onClick = { vm.ask(input); input = "" },
                enabled = input.isNotBlank() && !busy,
            ) { Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send") }
        }
    }
    reportIndex?.let { idx ->
        AiReportDialog(onDismiss = { reportIndex = null }) { reportIndex = null; vm.reportChatMessage(idx) }
    }
}
