package com.doorcam.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.doorcam.data.model.DeviceSettings
import com.doorcam.ui.theme.AccentOrange
import com.doorcam.viewmodel.MainViewModel
import java.text.SimpleDateFormat
import java.util.*

// ─── EVENTS SCREEN ───────────────────────────────────────────────
@Composable
fun EventsScreen(vm: MainViewModel) {
    val ui by vm.ui.collectAsState()
    LaunchedEffect(Unit) { vm.loadEvents() }

    if (ui.events.isEmpty()) {
        EmptyState(Icons.Default.EventNote, "No events yet")
        return
    }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items(ui.events) { evt ->
            Card(Modifier.fillMaxWidth()) {
                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    val icon = when {
                        evt.msg.contains("Motion") -> Icons.Default.DirectionsRun
                        evt.msg.contains("Doorbell") -> Icons.Default.Notifications
                        evt.msg.contains("Battery") -> Icons.Default.BatteryAlert
                        else -> Icons.Default.Info
                    }
                    Icon(icon, null, tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(evt.msg, style = MaterialTheme.typography.bodyMedium)
                        Text(
                            formatTs(evt.ts),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

// ─── RECORDINGS SCREEN ───────────────────────────────────────────
@Composable
fun RecordingsScreen(vm: MainViewModel) {
    val ui by vm.ui.collectAsState()
    LaunchedEffect(Unit) { vm.loadFiles() }

    val videos = ui.files?.videos ?: emptyList()
    if (videos.isEmpty()) {
        EmptyState(Icons.Default.VideoLibrary, "No recordings")
        return
    }

    Column(Modifier.fillMaxSize()) {
        ui.files?.let { fl ->
            Text(
                "SD: ${fl.sdUsedMb} / ${fl.sdTotalMb} MB",
                modifier = Modifier.padding(16.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 13.sp
            )
        }
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(videos) { vid ->
                Card(Modifier.fillMaxWidth()) {
                    Row(
                        Modifier.padding(12.dp).fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.VideoFile, null,
                                tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text(vid.name.substringAfterLast('/'), fontSize = 13.sp)
                                Text("${vid.size / 1024} KB",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        Row {
                            val ip = ui.deviceIp
                            IconButton(onClick = { /* open download URL */ }) {
                                Icon(Icons.Default.Download, null)
                            }
                            IconButton(onClick = { /* delete */ }) {
                                Icon(Icons.Default.Delete, null, tint = AccentOrange)
                            }
                        }
                    }
                }
            }
        }
    }
}

// ─── PHOTOS SCREEN ───────────────────────────────────────────────
@Composable
fun PhotosScreen(vm: MainViewModel) {
    val ui by vm.ui.collectAsState()
    LaunchedEffect(Unit) { vm.loadFiles() }

    val photos = ui.files?.photos ?: emptyList()
    if (photos.isEmpty()) {
        EmptyState(Icons.Default.PhotoLibrary, "No photos")
        return
    }

    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        contentPadding = PaddingValues(16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(photos) { photo ->
            Card {
                Column {
                    Box(
                        Modifier.fillMaxWidth().height(120.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.Image, null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(48.dp))
                    }
                    Row(
                        Modifier.padding(8.dp).fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(photo.name.substringAfterLast('/').take(14),
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Icon(Icons.Default.Delete, null, tint = AccentOrange,
                            modifier = Modifier.size(16.dp))
                    }
                }
            }
        }
    }
}

// ─── SETTINGS SCREEN ─────────────────────────────────────────────
@Composable
fun SettingsScreen(vm: MainViewModel) {
    val ui by vm.ui.collectAsState()
    LaunchedEffect(Unit) { vm.loadSettings() }

    val s = remember(ui.settings) { ui.settings?.copy() ?: DeviceSettings() }
    var recordDur  by remember(s) { mutableStateOf(s.recordDurationS.toString()) }
    var mqttHost   by remember(s) { mutableStateOf(s.mqttHost) }
    var mqttPort   by remember(s) { mutableStateOf(s.mqttPort.toString()) }
    var notifyMo   by remember(s) { mutableStateOf(s.notifyMotion) }
    var notifyDb   by remember(s) { mutableStateOf(s.notifyDoorbell) }
    var notifyBatt by remember(s) { mutableStateOf(s.notifyBattLow) }
    var fcmToken   by remember(s) { mutableStateOf(s.fcmToken) }
    var waPhone    by remember(s) { mutableStateOf(s.waPhone) }
    var waApiKey   by remember(s) { mutableStateOf(s.waApiKey) }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { SettingSection("Recording") }
        item {
            OutlinedTextField(
                value = recordDur, onValueChange = { recordDur = it },
                label = { Text("Recording duration (s)") },
                modifier = Modifier.fillMaxWidth()
            )
        }
        item { SettingSection("MQTT") }
        item {
            OutlinedTextField(
                value = mqttHost, onValueChange = { mqttHost = it },
                label = { Text("MQTT Host") },
                modifier = Modifier.fillMaxWidth()
            )
        }
        item {
            OutlinedTextField(
                value = mqttPort, onValueChange = { mqttPort = it },
                label = { Text("MQTT Port") },
                modifier = Modifier.fillMaxWidth()
            )
        }
        item { SettingSection("Notifications") }
        item {
            LabeledSwitch("Motion detected", notifyMo) { notifyMo = it }
            LabeledSwitch("Doorbell pressed", notifyDb) { notifyDb = it }
            LabeledSwitch("Battery low", notifyBatt) { notifyBatt = it }
        }
        item { SettingSection("WhatsApp (CallMeBot)") }
        item {
            OutlinedTextField(
                value = waPhone, onValueChange = { waPhone = it },
                label = { Text("Phone number") },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = waApiKey, onValueChange = { waApiKey = it },
                label = { Text("CallMeBot API key") },
                modifier = Modifier.fillMaxWidth()
            )
        }
        item {
            Button(
                onClick = {
                    vm.saveSettings(DeviceSettings(
                        recordDurationS  = recordDur.toIntOrNull() ?: 30,
                        mqttHost         = mqttHost,
                        mqttPort         = mqttPort.toIntOrNull() ?: 1883,
                        notifyMotion     = notifyMo,
                        notifyDoorbell   = notifyDb,
                        notifyBattLow    = notifyBatt,
                        fcmToken         = fcmToken,
                        waPhone          = waPhone,
                        waApiKey         = waApiKey
                    ))
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Save Settings") }
        }
    }
}

// ─── HELPERS ─────────────────────────────────────────────────────
@Composable
fun SettingSection(title: String) {
    Text(title, style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 8.dp))
    Divider()
}

@Composable
fun LabeledSwitch(label: String, checked: Boolean, onToggle: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label)
        Switch(checked = checked, onCheckedChange = onToggle)
    }
}

@Composable
fun EmptyState(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(64.dp))
            Spacer(Modifier.height(12.dp))
            Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private fun formatTs(ts: Long): String {
    if (ts == 0L) return "—"
    return SimpleDateFormat("dd MMM yyyy HH:mm:ss", Locale.getDefault())
        .format(Date(ts * 1000))
}
