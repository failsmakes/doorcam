package com.doorcam.ui.screens

import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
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
import com.doorcam.viewmodel.MainViewModel
import java.text.SimpleDateFormat
import java.util.*

@Composable
fun HomeScreen(vm: MainViewModel) {
    val ui by vm.ui.collectAsState()
    val status  = ui.status
    val battery = ui.battery

    LaunchedEffect(Unit) { vm.refreshStatus() }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // ── Live Stream ──────────────────────────────────────────
        Card(Modifier.fillMaxWidth().height(220.dp)) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                if (ui.streamUrl.isNotBlank()) {
                    MjpegView(url = ui.streamUrl)
                } else {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Default.VideocamOff, null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(48.dp))
                        Text("Camera offline", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }

                // Recording badge
                if (status?.recording == true) {
                    Box(
                        Modifier.align(Alignment.TopEnd).padding(8.dp)
                            .background(AccentOrange, MaterialTheme.shapes.small)
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text("● REC", color = Color.White, fontSize = 11.sp)
                    }
                }
            }
        }

        // ── Camera Controls ─────────────────────────────────────
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val isRec = status?.recording == true
            Button(
                onClick = { if (isRec) vm.stopRecord() else vm.startRecord() },
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isRec) AccentOrange else MaterialTheme.colorScheme.primary
                )
            ) {
                Icon(if (isRec) Icons.Default.Stop else Icons.Default.FiberManualRecord, null)
                Spacer(Modifier.width(4.dp))
                Text(if (isRec) "Stop" else "Record")
            }
            OutlinedButton(onClick = { vm.capturePhoto() }, modifier = Modifier.weight(1f)) {
                Icon(Icons.Default.CameraAlt, null)
                Spacer(Modifier.width(4.dp))
                Text("Photo")
            }
            OutlinedButton(onClick = { vm.refreshStatus() }, modifier = Modifier.weight(1f)) {
                Icon(Icons.Default.Refresh, null)
                Spacer(Modifier.width(4.dp))
                Text("Refresh")
            }
        }

        // ── Status Grid ─────────────────────────────────────────
        Text("Device Status", style = MaterialTheme.typography.titleMedium)

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatusCard(
                modifier = Modifier.weight(1f),
                icon     = Icons.Default.BatteryFull,
                label    = "Battery",
                value    = "${battery?.percent ?: "--"}%",
                sub      = "${String.format("%.2f", battery?.voltage ?: 0f)}V",
                tint     = when {
                    (battery?.percent ?: 100) < 20 -> AccentOrange
                    (battery?.percent ?: 100) < 50 -> AccentYellow
                    else -> AccentGreen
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
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatusCard(
                modifier = Modifier.weight(1f),
                icon     = Icons.Default.Videocam,
                label    = "Camera",
                value    = if (status?.camPowered == true) "ON" else "OFF",
                sub      = if (status?.recording == true) "Recording" else "Standby",
                tint     = if (status?.camPowered == true) AccentGreen else TextSecondary
            )
            StatusCard(
                modifier = Modifier.weight(1f),
                icon     = Icons.Default.SdCard,
                label    = "Uptime",
                value    = formatUptime(status?.uptimeS ?: 0),
                sub      = "Since last boot",
                tint     = AccentBlue
            )
        }

        // ── Motion / Doorbell indicators ────────────────────────
        if (status?.motionActive == true) {
            Card(
                Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = AccentOrange.copy(alpha = 0.15f))
            ) {
                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.DirectionsRun, null, tint = AccentOrange)
                    Spacer(Modifier.width(8.dp))
                    Text("Motion detected!", color = AccentOrange)
                }
            }
        }
    }
}

@Composable
fun StatusCard(
    modifier: Modifier, icon: ImageVector,
    label: String, value: String, sub: String, tint: Color
) {
    Card(modifier) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Icon(icon, null, tint = tint, modifier = Modifier.size(20.dp))
            Text(value, style = MaterialTheme.typography.titleMedium)
            Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
            Text(sub,   color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
        }
    }
}

@Composable
fun MjpegView(url: String) {
    AndroidView(
        factory = { ctx ->
            WebView(ctx).apply {
                settings.javaScriptEnabled = false
                settings.loadWithOverviewMode = true
                settings.useWideViewPort = true
                webViewClient = WebViewClient()
                loadUrl(url)
            }
        },
        modifier = Modifier.fillMaxSize()
    )
}

private fun formatUptime(secs: Long): String {
    val h = secs / 3600
    val m = (secs % 3600) / 60
    return "${h}h ${m}m"
}
