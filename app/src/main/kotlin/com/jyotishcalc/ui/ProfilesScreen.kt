package com.jyotishcalc.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import android.net.Uri
import android.widget.Toast
import com.jyotishcalc.data.Backup
import com.jyotishcalc.data.BackupException
import kotlinx.coroutines.launch
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jyotishcalc.data.Profile
import java.time.format.DateTimeFormatter
import java.util.Locale

private val listDate = DateTimeFormatter.ofPattern("dd MMM yyyy, HH:mm", Locale.ENGLISH)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfilesScreen(vm: MainViewModel) {
    val profiles by vm.profiles.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    var toDelete by remember { mutableStateOf<Profile?>(null) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var menu by remember { mutableStateOf(false) }
    var askBackupPassword by remember { mutableStateOf(false) }
    var backupPassword by remember { mutableStateOf<String?>(null) }
    var lockedBackup by remember { mutableStateOf<ByteArray?>(null) }
    fun toast(msg: String) = Toast.makeText(context, msg, Toast.LENGTH_LONG).show()

    fun writeBackup(uri: Uri?) {
        if (uri == null) return
        val pw = backupPassword
        scope.launch {
            runCatching { ShareActions.write(context, uri, vm.backupBytes(pw)) }
                .onSuccess { toast("Backed up ${profiles.size} chart${if (profiles.size == 1) "" else "s"}") }
                .onFailure { toast("Backup failed: ${it.message}") }
        }
    }
    val savePlain = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { writeBackup(it) }
    val saveLocked = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { writeBackup(it) }

    fun restore(bytes: ByteArray, pw: String?) = scope.launch {
        runCatching { vm.restore(bytes, pw) }
            .onSuccess { toast(it) }
            .onFailure { toast(if (it is BackupException) it.message ?: "Restore failed" else "Restore failed: ${it.message}") }
    }
    val openBackup = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            runCatching { ShareActions.read(context, uri) }
                .onSuccess { bytes -> if (Backup.isEncrypted(bytes)) { lockedBackup = bytes } else { restore(bytes, null) } }
                .onFailure { toast("Couldn't read the file: ${it.message}") }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Jyotish Calc") },
                actions = {
                    IconButton(onClick = { vm.navigate(Route.Settings) }) {
                        Icon(Icons.Default.Settings, contentDescription = "Settings")
                    }
                    Box {
                        IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, contentDescription = "More") }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            DropdownMenuItem(
                                text = { Text("Back up all charts") }, enabled = profiles.isNotEmpty(),
                                onClick = { menu = false; askBackupPassword = true },
                            )
                            DropdownMenuItem(
                                text = { Text("Restore from backup") },
                                onClick = { menu = false; openBackup.launch(arrayOf("*/*")) },
                            )
                        }
                    }
                },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { vm.navigate(Route.Edit(null)) },
                icon = { Icon(Icons.Default.Add, contentDescription = null) },
                text = { Text("New chart") },
            )
        },
    ) { pad ->
        if (profiles.isEmpty()) {
            Column(Modifier.fillMaxSize().padding(pad)) {
                TodayCard(vm) { vm.navigate(Route.Today) }
            Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("No charts yet", style = MaterialTheme.typography.titleLarge)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Add birth details to calculate the Rasi chart, divisional charts, dashas and transits. " +
                            "Everything is calculated on this phone; nothing is uploaded.",
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            }
        } else {
            LazyColumn(
                Modifier.fillMaxSize().padding(pad),
                contentPadding = PaddingValues(bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(0.dp),
            ) {
                item(key = "yourday") { YourDayCard(vm) }
                item(key = "today") { TodayCard(vm) { vm.navigate(Route.Today) } }
                item(key = "match") {
                    ListItem(
                        modifier = Modifier.fillMaxWidth().clickable { vm.navigate(Route.Match) },
                        headlineContent = { Text("Kundli matching") },
                        supportingContent = { Text("36-guna Ashtakoota and Manglik check for two saved charts") },
                        trailingContent = { Icon(Icons.Default.Favorite, contentDescription = null) },
                    )
                }
                items(profiles, key = { it.id }) { p ->
                    ListItem(
                        modifier = Modifier.fillMaxWidth().clickable { vm.navigate(Route.Chart(p)) },
                        headlineContent = { Text(p.name) },
                        supportingContent = { Text("${listDate.format(p.localDateTime)} · ${p.placeName}") },
                        trailingContent = {
                            androidx.compose.foundation.layout.Row {
                                val isMe = (settings.meId ?: profiles.singleOrNull()?.id) == p.id
                                IconButton(onClick = { vm.setMe(p) }) {
                                    Icon(Icons.Default.Star, contentDescription = if (isMe) "${p.name} is you" else "Mark ${p.name} as you",
                                        tint = if (isMe) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant)
                                }
                                IconButton(onClick = { vm.navigate(Route.Edit(p)) }) {
                                    Icon(Icons.Default.Edit, contentDescription = "Edit ${p.name}")
                                }
                                IconButton(onClick = { toDelete = p }) {
                                    Icon(Icons.Default.Delete, contentDescription = "Delete ${p.name}")
                                }
                            }
                        },
                    )
                }
            }
        }
    }

    if (askBackupPassword) {
        PasswordDialog(
            title = "Back up ${profiles.size} chart${if (profiles.size == 1) "" else "s"}",
            message = "Optional password. Without one, anyone who gets the file can read the birth details in it.",
            confirm = "Choose where to save",
            onDismiss = { askBackupPassword = false },
            onConfirm = { pw ->
                askBackupPassword = false
                backupPassword = pw.ifEmpty { null }
                val date = java.time.LocalDate.now()
                if (pw.isEmpty()) savePlain.launch("jyotish-backup-$date.json")
                else saveLocked.launch("jyotish-backup-$date.jcbak")
            },
        )
    }

    lockedBackup?.let { bytes ->
        PasswordDialog(
            title = "Password-protected backup",
            message = "Enter the password used when this backup was made.",
            confirm = "Restore",
            onDismiss = { lockedBackup = null },
            onConfirm = { pw -> lockedBackup = null; restore(bytes, pw) },
        )
    }

    toDelete?.let { p ->
        AlertDialog(
            onDismissRequest = { toDelete = null },
            title = { Text("Delete ${p.name}?") },
            text = { Text("This chart will be removed from this device. This can't be undone.") },
            confirmButton = { TextButton(onClick = { vm.deleteProfile(p); toDelete = null }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { toDelete = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun PasswordDialog(title: String, message: String, confirm: String, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var pw by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                Text(message)
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    pw, { pw = it }, label = { Text("Password") }, singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                )
            }
        },
        confirmButton = { TextButton(onClick = { onConfirm(pw) }) { Text(confirm) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
