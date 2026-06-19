package com.doorcam.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.doorcam.viewmodel.MainViewModel
import com.doorcam.viewmodel.MainUiState
import com.doorcam.ui.theme.DoorCamTheme
import androidx.compose.ui.tooling.preview.Preview

@Composable
fun LoginScreen(vm: MainViewModel) {
    val ui by vm.ui.collectAsState()
    LoginScreenContent(
        ui = ui,
        onLogin = { ip, port, user, pass ->
            vm.connectAndLogin(ip, port, user, pass)
        }
    )
}

@Composable
fun LoginScreenContent(
    ui: MainUiState,
    onLogin: (String, Int, String, String) -> Unit
) {
    var ip       by remember { mutableStateOf("") }
    var port     by remember { mutableStateOf("80") }
    var user     by remember { mutableStateOf("admin") }
    var pass     by remember { mutableStateOf("") }
    var showPass by remember { mutableStateOf(false) }

    Box(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        contentAlignment = Alignment.Center
    ) {
        Column(
            Modifier
                .padding(32.dp)
                .fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Logo
            Icon(
                Icons.Default.Videocam, null,
                tint     = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(72.dp)
            )
            Text("DoorCam",    style = MaterialTheme.typography.headlineLarge)
            Text("Smart Doorbell & Security Camera",
                color    = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 13.sp)

            Spacer(Modifier.height(8.dp))

            // Cihaz bağlantısı
            Text("Device Connection",
                style    = MaterialTheme.typography.titleSmall,
                color    = MaterialTheme.colorScheme.primary,
                modifier = Modifier.align(Alignment.Start))

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value           = ip,
                    onValueChange   = { ip = it },
                    label           = { Text("Device IP") },
                    placeholder     = { Text("192.168.1.100") },
                    modifier        = Modifier.weight(3f),
                    singleLine      = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri)
                )
                OutlinedTextField(
                    value           = port,
                    onValueChange   = { port = it },
                    label           = { Text("Port") },
                    modifier        = Modifier.weight(1f),
                    singleLine      = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                )
            }

            // Kimlik doğrulama
            HorizontalDivider()
            Text("Credentials",
                style    = MaterialTheme.typography.titleSmall,
                color    = MaterialTheme.colorScheme.primary,
                modifier = Modifier.align(Alignment.Start))

            OutlinedTextField(
                value         = user,
                onValueChange = { user = it },
                label         = { Text("Username") },
                modifier      = Modifier.fillMaxWidth(),
                singleLine    = true
            )

            OutlinedTextField(
                value                  = pass,
                onValueChange          = { pass = it },
                label                  = { Text("Password") },
                modifier               = Modifier.fillMaxWidth(),
                singleLine             = true,
                visualTransformation   = if (showPass) VisualTransformation.None
                                         else PasswordVisualTransformation(),
                keyboardOptions        = KeyboardOptions(keyboardType = KeyboardType.Password),
                trailingIcon           = {
                    IconButton(onClick = { showPass = !showPass }) {
                        Icon(
                            if (showPass) Icons.Default.VisibilityOff
                            else          Icons.Default.Visibility,
                            contentDescription = if (showPass) "Hide password" else "Show password"
                        )
                    }
                }
            )

            // Hata mesajı
            ui.error?.let {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        it,
                        color    = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(12.dp),
                        fontSize = 13.sp
                    )
                }
            }

            // Bağlan butonu
            Button(
                onClick  = {
                    onLogin(
                        ip.trim(),
                        port.toIntOrNull() ?: 80,
                        user.trim(),
                        pass
                    )
                },
                modifier = Modifier.fillMaxWidth().height(50.dp),
                enabled  = !ui.isLoading && ip.isNotBlank() && user.isNotBlank() && pass.isNotBlank()
            ) {
                if (ui.isLoading) {
                    CircularProgressIndicator(
                        modifier  = Modifier.size(20.dp),
                        strokeWidth = 2.dp,
                        color     = MaterialTheme.colorScheme.onPrimary
                    )
                } else {
                    Text("Connect & Login", fontSize = 16.sp)
                }
            }

            Text(
                "Default credentials: admin / admin",
                color    = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 11.sp
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
fun LoginScreenPreview() {
    DoorCamTheme {
        LoginScreenContent(
            ui = MainUiState(),
            onLogin = { _, _, _, _ -> }
        )
    }
}

@Preview(showBackground = true)
@Composable
fun LoginScreenLoadingPreview() {
    DoorCamTheme {
        LoginScreenContent(
            ui = MainUiState(isLoading = true),
            onLogin = { _, _, _, _ -> }
        )
    }
}

@Preview(showBackground = true)
@Composable
fun LoginScreenErrorPreview() {
    DoorCamTheme {
        LoginScreenContent(
            ui = MainUiState(error = "Invalid credentials. Please try again."),
            onLogin = { _, _, _, _ -> }
        )
    }
}
