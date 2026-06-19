package com.doorcam

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsRun
import androidx.compose.material.icons.automirrored.filled.EventNote
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.navigation.compose.*
import com.doorcam.ui.screens.*
import com.doorcam.ui.theme.DoorCamTheme
import com.doorcam.viewmodel.MainViewModel
import dagger.hilt.android.AndroidEntryPoint

// ─── NAVİGASYON EKRANLARI ────────────────────────────────────────
sealed class Screen(
    val route: String,
    val label: String,
    val icon: ImageVector
) {
    object Home       : Screen("home",       "Home",       Icons.Default.Home)
    object Events     : Screen("events",     "Events",     Icons.AutoMirrored.Filled.EventNote)
    object Recordings : Screen("recordings", "Recordings", Icons.Default.VideoLibrary)
    object Photos     : Screen("photos",     "Photos",     Icons.Default.PhotoLibrary)
    object Settings   : Screen("settings",   "Settings",   Icons.Default.Settings)
}

val bottomNavItems = listOf(
    Screen.Home, Screen.Events, Screen.Recordings, Screen.Photos, Screen.Settings
)

// ─── ACTIVITY ────────────────────────────────────────────────────
@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    private val vm: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            DoorCamTheme {
                DoorCamApp(vm)
            }
        }
    }
}

// ─── ANA UYGULAMA ────────────────────────────────────────────────
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DoorCamApp(vm: MainViewModel) {
    val ui by vm.ui.collectAsState()
    val navController     = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }

    // Snackbar mesajlarını göster
    LaunchedEffect(ui.snackbar) {
        ui.snackbar?.let {
            snackbarHostState.showSnackbar(it)
            vm.clearSnackbar()
        }
    }

    // İlk açılışta şifre değiştirme zorunluluğu
    if (ui.isLoggedIn && ui.isFirstBoot) {
        FirstBootDialog(vm)
        return
    }

    // Giriş yapılmamışsa login ekranı göster
    if (!ui.isLoggedIn) {
        LoginScreen(vm)
        return
    }

    val navBackStack by navController.currentBackStackEntryAsState()
    val currentRoute  = navBackStack?.destination?.route

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text("DoorCam") },
                actions = {
                    Icon(
                        imageVector = if (ui.status?.camPowered == true)
                            Icons.Default.Videocam
                        else
                            Icons.Default.VideocamOff,
                        contentDescription = null,
                        tint = if (ui.status?.camPowered == true)
                            MaterialTheme.colorScheme.secondary
                        else
                            MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text     = "  ${ui.battery?.percent ?: "--"}%  ",
                        color    = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(end = 8.dp)
                    )
                }
            )
        },
        bottomBar = {
            NavigationBar {
                bottomNavItems.forEach { screen ->
                    NavigationBarItem(
                        icon     = { Icon(screen.icon, contentDescription = screen.label) },
                        label    = { Text(screen.label) },
                        selected = currentRoute == screen.route,
                        onClick  = {
                            navController.navigate(screen.route) {
                                popUpTo(navController.graph.startDestinationId) {
                                    saveState = true
                                }
                                launchSingleTop = true
                                restoreState    = true
                            }
                        }
                    )
                }
            }
        }
    ) { innerPadding ->
        NavHost(
            navController    = navController,
            startDestination = Screen.Home.route,
            modifier         = Modifier.padding(innerPadding)
        ) {
            composable(Screen.Home.route)       { HomeScreen(vm) }
            composable(Screen.Events.route)     { EventsScreen(vm) }
            composable(Screen.Recordings.route) { RecordingsScreen(vm) }
            composable(Screen.Photos.route)     { PhotosScreen(vm) }
            composable(Screen.Settings.route)   { SettingsScreen(vm) }
        }
    }
}

// ─── İLK AÇILIŞ ŞİFRE DEĞİŞTİRME DİYALOĞU ──────────────────────
@Composable
fun FirstBootDialog(vm: MainViewModel) {
    var newPass  by remember { mutableStateOf("") }
    var confPass by remember { mutableStateOf("") }
    val mismatch = newPass.length >= 6 && newPass != confPass

    AlertDialog(
        onDismissRequest = { /* zorunlu — kapatılamaz */ },
        title = {
            Text("Change Default Password")
        },
        text = {
            // *** DÜZELTME: Column + importlar doğrudan burada ***
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("For security, please set a new password before continuing.")

                OutlinedTextField(
                    value                = newPass,
                    onValueChange        = { newPass = it },
                    label                = { Text("New password (min 6 chars)") },
                    isError              = newPass.length in 1..5,
                    singleLine           = true,
                    modifier             = Modifier.fillMaxWidth(),
                    visualTransformation = PasswordVisualTransformation()
                )

                OutlinedTextField(
                    value                = confPass,
                    onValueChange        = { confPass = it },
                    label                = { Text("Confirm password") },
                    isError              = mismatch,
                    singleLine           = true,
                    modifier             = Modifier.fillMaxWidth(),
                    visualTransformation = PasswordVisualTransformation()
                )

                if (mismatch) {
                    Text(
                        text  = "Passwords do not match",
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick  = { vm.changePassword(newPass) },
                enabled  = newPass.length >= 6 && newPass == confPass
            ) {
                Text("Save Password")
            }
        }
    )
}
