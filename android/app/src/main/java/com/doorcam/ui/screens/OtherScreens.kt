package com.doorcam.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsRun
import androidx.compose.material.icons.automirrored.filled.EventNote
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.doorcam.data.model.DeviceSettings
import com.doorcam.data.model.EventEntry
import com.doorcam.data.model.FileEntry
import com.doorcam.data.model.FileList
import androidx.compose.ui.tooling.preview.Preview
import com.doorcam.ui.theme.AccentOrange
import com.doorcam.ui.theme.DoorCamTheme
import com.doorcam.viewmodel.MainViewModel
import java.text.SimpleDateFormat
import java.util.*

// ─── EVENTS SCREEN ───────────────────────────────────────────────
@Composable
fun EventsScreen(vm: MainViewModel) {
    val ui by vm.ui.collectAsState()
    LaunchedEffect(Unit) { vm.loadEvents() }

    EventsContent(ui.events)
}

@Composable
fun EventsContent(events: List<EventEntry>) {
    if (events.isEmpty()) {
        EmptyState(Icons.AutoMirrored.Filled.EventNote, "No events yet")
        return
    }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding     = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(events) { evt ->
            Card(Modifier.fillMaxWidth()) {
                Row(
                    Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val icon = when {
                        evt.msg.contains("Motion",   ignoreCase = true) -> Icons.AutoMirrored.Filled.DirectionsRun
                        evt.msg.contains("Doorbell", ignoreCase = true) -> Icons.Default.Notifications
                        evt.msg.contains("Battery",  ignoreCase = true) -> Icons.Default.BatteryAlert
                        evt.msg.contains("Error",    ignoreCase = true) -> Icons.Default.Error
                        else -> Icons.Default.Info
                    }
                    val iconTint = when {
                        evt.msg.contains("Motion",   ignoreCase = true) -> MaterialTheme.colorScheme.primary
                        evt.msg.contains("Doorbell", ignoreCase = true) -> MaterialTheme.colorScheme.secondary
                        evt.msg.contains("Battery",  ignoreCase = true) -> MaterialTheme.colorScheme.error
                        evt.msg.contains("Error",    ignoreCase = true) -> MaterialTheme.colorScheme.error
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    }
                    Icon(icon, null, tint = iconTint, modifier = Modifier.size(20.dp))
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
    val ui      by vm.ui.collectAsState()
    val context = LocalContext.current
    LaunchedEffect(Unit) { vm.loadFiles() }

    RecordingsContent(
        files      = ui.files,
        isLoading  = ui.isLoading,
        deviceIp   = ui.deviceIp,
        onDownload = { fileName ->
            val url = "http://${ui.deviceIp}:82/file?path=$fileName"
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
            context.startActivity(intent)
        },
        onDelete   = { vm.deleteFile(it) }
    )
}

@Composable
fun RecordingsContent(
    files: FileList?,
    isLoading: Boolean,
    deviceIp: String,
    onDownload: (String) -> Unit,
    onDelete: (String) -> Unit
) {
    val videos = files?.videos ?: emptyList()

    Column(Modifier.fillMaxSize()) {
        // SD kart özeti
        files?.let { fl ->
            Surface(
                color    = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    "SD Card: ${fl.sdUsedMb} / ${fl.sdTotalMb} MB  |  ${videos.size} video",
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    color    = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp
                )
            }
        }

        if (isLoading) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            return@Column
        }

        if (videos.isEmpty()) {
            EmptyState(Icons.Default.VideoLibrary, "No recordings yet")
            return@Column
        }

        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding      = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(videos, key = { it.name }) { vid ->
                Card(Modifier.fillMaxWidth()) {
                    Row(
                        Modifier.padding(12.dp).fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment     = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier          = Modifier.weight(1f)
                        ) {
                            Icon(
                                Icons.Default.VideoFile, null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text(
                                    vid.name.substringAfterLast('/'),
                                    fontSize = 13.sp,
                                    maxLines = 1
                                )
                                Text(
                                    formatFileSize(vid.size),
                                    fontSize = 11.sp,
                                    color    = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Row {
                            IconButton(onClick = { onDownload(vid.name) }) {
                                Icon(Icons.Default.Download, "Download")
                            }
                            IconButton(onClick = { onDelete(vid.name) }) {
                                Icon(Icons.Default.Delete, "Delete", tint = AccentOrange)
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
    val ui      by vm.ui.collectAsState()
    val context = LocalContext.current
    LaunchedEffect(Unit) { vm.loadFiles() }

    val photos = ui.files?.photos ?: emptyList()

    Column(Modifier.fillMaxSize()) {
        // SD kart özeti
        ui.files?.let { fl ->
            Surface(
                color    = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    "SD Card: ${fl.sdUsedMb} / ${fl.sdTotalMb} MB  |  ${photos.size} photo",
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    color    = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp
                )
            }
        }

        if (ui.isLoading) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            return@Column
        }

        if (photos.isEmpty()) {
            EmptyState(Icons.Default.PhotoLibrary, "No photos yet")
            return@Column
        }

        LazyVerticalGrid(
            columns             = GridCells.Fixed(2),
            contentPadding      = PaddingValues(16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement   = Arrangement.spacedBy(8.dp)
        ) {
            items(photos, key = { it.name }) { photo ->
                Card {
                    Column {
                        // Coil ile gerçek fotoğraf önizlemesi
                        Box(
                            Modifier.fillMaxWidth().height(120.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            AsyncImage(
                                model              = "http://${ui.deviceIp}:82/file?path=${photo.name}",
                                contentDescription = photo.name.substringAfterLast('/'),
                                contentScale       = ContentScale.Crop,
                                modifier           = Modifier.fillMaxSize(),
                                // Yükleme sırasında placeholder
                                placeholder        = null,
                                error              = null
                            )
                        }

                        Row(
                            Modifier.padding(horizontal = 6.dp, vertical = 2.dp).fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment     = Alignment.CenterVertically
                        ) {
                            Text(
                                photo.name.substringAfterLast('/').take(14),
                                fontSize = 9.sp,
                                color    = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f)
                            )
                            Row {
                                IconButton(
                                    onClick  = {
                                        val url = "http://${ui.deviceIp}:82/file?path=${photo.name}"
                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                                    },
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Icon(Icons.Default.Download, "Download",
                                        modifier = Modifier.size(16.dp))
                                }
                                IconButton(
                                    onClick  = { vm.deleteFile(photo.name) },
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Icon(Icons.Default.Delete, "Delete",
                                        tint     = AccentOrange,
                                        modifier = Modifier.size(16.dp))
                                }
                            }
                        }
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

    val s = ui.settings ?: DeviceSettings()

    // Her alan için ayrı state — remember key olarak primitif değer kullanılıyor
    var recordDur  by remember(s.recordDurationS)  { mutableStateOf(s.recordDurationS.toString()) }
    var jpegQual   by remember(s.jpegQuality)       { mutableStateOf(s.jpegQuality.toString()) }
    var camTimeout by remember(s.camTimeoutMs)      { mutableStateOf((s.camTimeoutMs / 1000).toString()) }
    var mqttHost   by remember(s.mqttHost)          { mutableStateOf(s.mqttHost) }
    var mqttPort   by remember(s.mqttPort)          { mutableStateOf(s.mqttPort.toString()) }
    var mqttUser   by remember(s.mqttUser)          { mutableStateOf(s.mqttUser) }
    var mqttPass   by remember(s.mqttPass)          { mutableStateOf(s.mqttPass) }
    var notifyMo   by remember(s.notifyMotion)      { mutableStateOf(s.notifyMotion) }
    var notifyDb   by remember(s.notifyDoorbell)    { mutableStateOf(s.notifyDoorbell) }
    var notifyBatt by remember(s.notifyBattLow)     { mutableStateOf(s.notifyBattLow) }
    var waPhone    by remember(s.waPhone)            { mutableStateOf(s.waPhone) }
    var waApiKey   by remember(s.waApiKey)           { mutableStateOf(s.waApiKey) }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding      = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {

        // ── Kayıt ───────────────────────────────────────────────
        item { SettingSection("Recording") }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value           = recordDur,
                    onValueChange   = { recordDur = it },
                    label           = { Text("Duration (s)") },
                    modifier        = Modifier.weight(1f),
                    singleLine      = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                )
                OutlinedTextField(
                    value           = jpegQual,
                    onValueChange   = { jpegQual = it },
                    label           = { Text("JPEG Quality (1-63)") },
                    modifier        = Modifier.weight(1f),
                    singleLine      = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                )
            }
        }
        item {
            OutlinedTextField(
                value           = camTimeout,
                onValueChange   = { camTimeout = it },
                label           = { Text("Camera idle timeout (s)") },
                modifier        = Modifier.fillMaxWidth(),
                singleLine      = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
            )
        }

        // ── MQTT ────────────────────────────────────────────────
        item { SettingSection("MQTT") }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value         = mqttHost,
                    onValueChange = { mqttHost = it },
                    label         = { Text("Host") },
                    modifier      = Modifier.weight(3f),
                    singleLine    = true
                )
                OutlinedTextField(
                    value           = mqttPort,
                    onValueChange   = { mqttPort = it },
                    label           = { Text("Port") },
                    modifier        = Modifier.weight(1f),
                    singleLine      = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                )
            }
        }
        item {
            OutlinedTextField(
                value         = mqttUser,
                onValueChange = { mqttUser = it },
                label         = { Text("MQTT Username") },
                modifier      = Modifier.fillMaxWidth(),
                singleLine    = true
            )
        }
        item {
            OutlinedTextField(
                value                  = mqttPass,
                onValueChange          = { mqttPass = it },
                label                  = { Text("MQTT Password") },
                modifier               = Modifier.fillMaxWidth(),
                singleLine             = true,
                visualTransformation   = PasswordVisualTransformation()
            )
        }

        // ── Bildirimler ─────────────────────────────────────────
        item { SettingSection("Push Notifications") }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                LabeledSwitch("Motion detected",  notifyMo)   { notifyMo   = it }
                LabeledSwitch("Doorbell pressed",  notifyDb)   { notifyDb   = it }
                LabeledSwitch("Battery low",       notifyBatt) { notifyBatt = it }
            }
        }

        // ── WhatsApp ────────────────────────────────────────────
        item { SettingSection("WhatsApp (CallMeBot)") }
        item {
            OutlinedTextField(
                value           = waPhone,
                onValueChange   = { waPhone = it },
                label           = { Text("Phone (+905XXXXXXXXX)") },
                modifier        = Modifier.fillMaxWidth(),
                singleLine      = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone)
            )
        }
        item {
            OutlinedTextField(
                value         = waApiKey,
                onValueChange = { waApiKey = it },
                label         = { Text("CallMeBot API Key") },
                modifier      = Modifier.fillMaxWidth(),
                singleLine    = true
            )
        }

        // ── Kaydet ──────────────────────────────────────────────
        item { Spacer(Modifier.height(4.dp)) }
        item {
            Button(
                onClick  = {
                    vm.saveSettings(
                        DeviceSettings(
                            recordDurationS  = recordDur.toIntOrNull()            ?: 30,
                            jpegQuality      = jpegQual.toIntOrNull()?.coerceIn(1, 63) ?: 10,
                            camTimeoutMs     = (camTimeout.toIntOrNull() ?: 30)   * 1000,
                            mqttHost         = mqttHost,
                            mqttPort         = mqttPort.toIntOrNull()             ?: 1883,
                            mqttUser         = mqttUser,
                            mqttPass         = mqttPass,
                            notifyMotion     = notifyMo,
                            notifyDoorbell   = notifyDb,
                            notifyBattLow    = notifyBatt,
                            waPhone          = waPhone,
                            waApiKey         = waApiKey
                        )
                    )
                },
                modifier = Modifier.fillMaxWidth().height(50.dp)
            ) {
                Icon(Icons.Default.Save, null)
                Spacer(Modifier.width(8.dp))
                Text("Save Settings")
            }
        }
    }
}

// ─── PAYLAŞILAN YARDIMCILAR ──────────────────────────────────────
@Composable
fun SettingSection(title: String) {
    Column {
        Spacer(Modifier.height(4.dp))
        Text(
            title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary
        )
        HorizontalDivider(Modifier.padding(top = 4.dp))
    }
}

@Composable
fun LabeledSwitch(label: String, checked: Boolean, onToggle: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment     = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Switch(checked = checked, onCheckedChange = onToggle)
    }
}

@Composable
fun EmptyState(icon: ImageVector, text: String) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(icon, null,
                tint     = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(64.dp))
            Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

// ─── UTIL ─────────────────────────────────────────────────────────
fun formatTs(ts: Long): String {
    if (ts == 0L) return "—"
    return SimpleDateFormat("dd MMM yyyy HH:mm:ss", Locale.getDefault())
        .format(Date(ts * 1000))
}

fun formatFileSize(bytes: Long): String = when {
    bytes >= 1_048_576 -> "%.1f MB".format(bytes / 1_048_576.0)
    bytes >= 1_024     -> "${bytes / 1024} KB"
    else               -> "$bytes B"
}

@Preview(showBackground = true)
@Composable
fun EventsScreenPreview() {
    DoorCamTheme {
        EventsContent(
            events = listOf(
                EventEntry("Motion detected in Front Yard", System.currentTimeMillis() / 1000),
                EventEntry("Doorbell pressed", System.currentTimeMillis() / 1000 - 3600),
                EventEntry("Battery low: 15%", System.currentTimeMillis() / 1000 - 7200),
                EventEntry("System Error: SD Card failure", System.currentTimeMillis() / 1000 - 86400)
            )
        )
    }
}

@Preview(showBackground = true)
@Composable
fun RecordingsScreenPreview() {
    DoorCamTheme {
        RecordingsContent(
            files = FileList(
                videos = listOf(
                    FileEntry("/sd/rec/20231027_101500.mp4", 1024 * 1024 * 5),
                    FileEntry("/sd/rec/20231027_112030.mp4", 1024 * 1024 * 12),
                    FileEntry("/sd/rec/20231027_154512.mp4", 1024 * 512)
                ),
                sdUsedMb = 256,
                sdTotalMb = 32000
            ),
            isLoading = false,
            deviceIp = "192.168.1.50",
            onDownload = {},
            onDelete = {}
        )
    }
}
