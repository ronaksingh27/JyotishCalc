package com.jyotishcalc.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.jyotishcalc.engine.Tone

/** Fixed meaning colours: they must not change with the phone's theme colour. */
object Signal {
    @Composable fun good(): Color = if (isSystemInDarkTheme()) Color(0xFF81C784) else Color(0xFF2E7D32)
    @Composable fun caution(): Color = if (isSystemInDarkTheme()) Color(0xFFEF9A9A) else Color(0xFFC62828)
    @Composable fun mixed(): Color = if (isSystemInDarkTheme()) Color(0xFFFFCC80) else Color(0xFFB26A00)
}

/** "Good" / "Caution" label; neutral lines get no tag. */
@Composable
fun ToneTag(tone: Tone) {
    val (label, color) = when (tone) {
        Tone.GOOD -> "Good" to Signal.good()
        Tone.CAUTION -> "Caution" to Signal.caution()
        Tone.NEUTRAL -> return
    }
    Text(
        label,
        Modifier.clip(RoundedCornerShape(6.dp)).background(color.copy(alpha = 0.14f)).padding(horizontal = 8.dp, vertical = 2.dp),
        style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, color = color,
    )
}

private val REASONS = listOf(
    "Inaccurate or made-up facts",
    "Mentions health, money, legal or other sensitive topics",
    "Offensive or inappropriate",
    "Something else",
)

/**
 * In-app flagging for AI-generated text. Reporting hides the text on this phone immediately.
 * Telling the developer is optional and sends no chart data: it only opens an issue form titled
 * with the reason; the user decides whether to paste anything.
 */
@Composable
fun AiReportDialog(onDismiss: () -> Unit, onHide: (reason: String) -> Unit) {
    var reason by remember { mutableStateOf(REASONS.first()) }
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Report this AI text") },
        text = {
            Column(Modifier.selectableGroup()) {
                Text("The text will be hidden on this phone.", style = MaterialTheme.typography.bodyMedium)
                REASONS.forEach { r ->
                    Row(
                        Modifier.fillMaxWidth().selectable(selected = r == reason, onClick = { reason = r }, role = Role.RadioButton)
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = r == reason, onClick = null)
                        Text(r, Modifier.padding(start = 8.dp), style = MaterialTheme.typography.bodyMedium)
                    }
                }
                TextButton(onClick = {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(
                        "https://github.com/ronaksingh27/JyotishCalc/issues/new?title=" + Uri.encode("AI text report: $reason"))))
                }) { Text("Also tell the developer (optional)") }
            }
        },
        confirmButton = { TextButton(onClick = { onHide(reason) }) { Text("Report and hide") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
