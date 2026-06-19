package com.doorcam.ui.screens

import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsRun
import androidx.compose.material.icons.automirrored.filled.EventNote
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.doorcam.ui.theme.*
import com.doorcam.viewmodel.*
import com.doorcam.data.model.*
import androidx.compose.ui.tooling.preview.Preview

@Composable
fun HomeScreen(vm: MainViewModel) {
    val ui by vm.ui.collectAsState()

    LaunchedEffect(Unit) { vm.refreshStatus() }

    HomeScreenContent(
        ui = ui,
        onStartRecord = { vm.startRecord() },
        onStopRecord = { vm.stopRecord() },
        onCapturePhoto = { vm.capturePhoto() },
        onRefreshStatus = { vm.refreshStatus() }
    )
}

@Composable
fun HomeScreenContent(
    ui: MainUiState,
    onStartRecord: () -> Unit,
    onStopRecord: () -> Unit,
    onCapturePhoto: () -> Unit,
    onRefreshStatus: () -> Unit
) {
    val status  = ui.status
    val battery = ui.battery

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {

        // ── Canlı Yayın ─────────────────────────────────────────
        Card(Modifier.fillMaxWidth().height(220.dp)) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                if (ui.streamUrl.isNotBlank()) {
                    MjpegView(url = ui.streamUrl)
                } else {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            Icons.Default.VideocamOff, null,
                            tint     = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(48.dp)
                        )
                        Text("Camera offline",
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }

                // REC rozeti
                if (status?.recording == true) {
                    Box(
                        Modifier
                            .align(Alignment.TopEnd)
                            .padding(8.dp)
                            .background(AccentOrange, MaterialTheme.shapes.small)
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text("● REC", color = Color.White, fontSize = 11.sp)
                    }
                }
            }
        }

        // ── Kamera Kontrolleri ───────────────────────────────────
        val isRec = status?.recording == true
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = { if (isRec) onStopRecord() else onStartRecord() },
                modifier = Modifier.weight(1f),
                colors   = ButtonDefaults.buttonColors(
                    containerColor = if (isRec) AccentOrange
                                     else MaterialTheme.colorScheme.primary
                )
            ) {
                Icon(
                    if (isRec) Icons.Default.Stop
                    else Icons.Default.FiberManualRecord, null
                )
                Spacer(Modifier.width(4.dp))
                Text(if (isRec) "Stop" else "Record")
            }

            OutlinedButton(
                onClick  = onCapturePhoto,
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Default.CameraAlt, null)
                Spacer(Modifier.width(4.dp))
                Text("Photo")
            }

            OutlinedButton(
                onClick  = onRefreshStatus,
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Default.Refresh, null)
                Spacer(Modifier.width(4.dp))
                Text("Refresh")
            }
        }

        // ── Durum Kartları ───────────────────────────────────────
        Text("Device Status", style = MaterialTheme.typography.titleMedium)

        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            StatusCard(
                modifier = Modifier.weight(1f),
                icon     = Icons.Default.BatteryFull,
                label    = "Battery",
                value    = "${battery?.percent ?: "--"}%",
                sub      = "%.2fV".format(battery?.voltage ?: 0f),
                tint     = when {
                    (battery?.percent ?: 100) < 20 -> AccentOrange
                    (battery?.percent ?: 100) < 50 -> AccentYellow
                    else                           -> AccentGreen
                }
            )
            StatusCard(
                modifier = Modifier.weight(1f),
                icon     = Icons.Default.Wifi,
                label    = "Signal",
                value    = "${status?.wifiRssi ?: "--"} dBm",
                sub      = "WiFi RSSI",
                tint     = AccentBlue
            )
        }

        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            StatusCard(
                modifier = Modifier.weight(1f),
                icon     = Icons.Default.Videocam,
                label    = "Camera",
                value    = if (status?.camPowered == true) "ON" else "OFF",
                sub      = if (status?.recording  == true) "Recording" else "Standby",
                tint     = if (status?.camPowered == true) AccentGreen else TextSecondary
            )
            StatusCard(
                modifier = Modifier.weight(1f),
                icon     = Icons.Default.AccessTime,
                label    = "Uptime",
                value    = formatUptime(status?.uptimeS ?: 0L),
                sub      = "Since last boot",
                tint     = AccentBlue
            )
        }

        // ── Hareket / Zil uyarısı ───────────────────────────────
        if (status?.motionActive == true) {
            Card(
                Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = AccentOrange.copy(alpha = 0.15f)
                )
            ) {
                Row(
                    Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.AutoMirrored.Filled.DirectionsRun, null, tint = AccentOrange)
                    Spacer(Modifier.width(8.dp))
                    Text("Motion detected!", color = AccentOrange)
                }
            }
        }

        // ── SD Kart Kullanımı ────────────────────────────────────
        ui.files?.let { fl ->
            LinearProgressIndicator(
                progress = { if (fl.sdTotalMb > 0) fl.sdUsedMb.toFloat() / fl.sdTotalMb else 0f },
                modifier = Modifier.fillMaxWidth(),
                color    = AccentBlue
            )
            Text(
                "SD: ${fl.sdUsedMb} / ${fl.sdTotalMb} MB",
                fontSize = 11.sp,
                color    = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

// ─── STATUS CARD ─────────────────────────────────────────────────
@Composable
fun StatusCard(
    modifier: Modifier,
    icon: ImageVector,
    label: String,
    value: String,
    sub: String,
    tint: Color
) {
    Card(modifier) {
        Column(
            Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(icon, null, tint = tint, modifier = Modifier.size(20.dp))
            Text(value, style = MaterialTheme.typography.titleMedium)
            Text(label,
                color    = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 12.sp)
            Text(sub,
                color    = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 11.sp)
        }
    }
}

// ─── MJPEG WEBVIEW ───────────────────────────────────────────────
@Composable
fun MjpegView(url: String) {
    AndroidView(
        factory = { ctx ->
            WebView(ctx).apply {
                settings.javaScriptEnabled    = false
                settings.loadWithOverviewMode = true
                settings.useWideViewPort      = true
                webViewClient                 = WebViewClient()
                loadUrl(url)
            }
        },
        update  = { it.loadUrl(url) },
        modifier = Modifier.fillMaxSize()
    )
}

// ─── UTIL ─────────────────────────────────────────────────────────
private fun formatUptime(secs: Long): String {
    val h = secs / 3600
    val m = (secs % 3600) / 60
    return "${h}h ${m}m"
}

@Preview(showBackground = true)
@Composable
fun HomeScreenPreview() {
    DoorCamTheme {
        HomeScreenContent(
            ui = MainUiState(
                status = DeviceStatus(
                    camPowered = true,
                    recording = true,
                    wifiRssi = -55,
                    uptimeS = 3661,
                    motionActive = true
                ),
                battery = BatteryStatus(
                    percent = 85,
                    voltage = 4.1f
                ),
                files = FileList(
                    sdUsedMb = 512,
                    sdTotalMb = 1024
                )
            ),
            onStartRecord = {},
            onStopRecord = {},
            onCapturePhoto = {},
            onRefreshStatus = {}
        )
    }
}
