package com.doorcam

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.navigation.compose.*
import com.doorcam.ui.screens.*
import com.doorcam.ui.theme.DoorCamTheme
import com.doorcam.viewmodel.MainViewModel
import dagger.hilt.android.AndroidEntryPoint

sealed class Screen(val route: String, val label: String, val icon: androidx.compose.ui.graphics.vector.ImageVector) {
    object Home       : Screen("home",       "Home",       Icons.Default.Home)
    object Events     : Screen("events",     "Events",     Icons.Default.EventNote)
    object Recordings : Screen("recordings", "Recordings", Icons.Default.VideoLibrary)
    object Photos     : Screen("photos",     "Photos",     Icons.Default.PhotoLibrary)
    object Settings   : Screen("settings",  "Settings",   Icons.Default.Settings)
}

val bottomNavItems = listOf(
    Screen.Home, Screen.Events, Screen.Recordings, Screen.Photos, Screen.Settings
)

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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DoorCamApp(vm: MainViewModel) {
    val ui by vm.ui.collectAsState()
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }

    // Snackbar
    LaunchedEffect(ui.snackbar) {
        ui.snackbar?.let {
            snackbarHostState.showSnackbar(it)
            vm.clearSnackbar()
        }
    }

    // First boot password change dialog
    if (ui.isFirstBoot && ui.isLoggedIn) {
        FirstBootDialog(vm)
        return
    }

    if (!ui.isLoggedIn) {
        LoginScreen(vm)
        return
    }

    val navBackStack by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStack?.destination?.route

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text("DoorCam") },
                actions = {
                    Icon(
                        imageVector = if (ui.status?.camPowered == true) Icons.Default.Videocam else Icons.Default.VideocamOff,
                        contentDescription = null,
                        tint = if (ui.status?.camPowered == true)
                            MaterialTheme.colorScheme.secondary
                        else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text("  ${ui.battery?.percent ?: "--"}%  ",
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            )
        },
        bottomBar = {
            NavigationBar {
                bottomNavItems.forEach { screen ->
                    NavigationBarItem(
                        icon    = { Icon(screen.icon, null) },
                        label   = { Text(screen.label) },
                        selected = currentRoute == screen.route,
                        onClick = {
                            navController.navigate(screen.route) {
                                popUpTo(navController.graph.startDestinationId)
                                launchSingleTop = true
                            }
                        }
                    )
                }
            }
        }
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = Screen.Home.route,
            modifier = Modifier.padding(padding)
        ) {
            composable(Screen.Home.route)       { HomeScreen(vm) }
            composable(Screen.Events.route)     { EventsScreen(vm) }
            composable(Screen.Recordings.route) { RecordingsScreen(vm) }
            composable(Screen.Photos.route)     { PhotosScreen(vm) }
            composable(Screen.Settings.route)   { SettingsScreen(vm) }
        }
    }
}

@Composable
fun FirstBootDialog(vm: MainViewModel) {
    var newPass  by remember { mutableStateOf("") }
    var confPass by remember { mutableStateOf("") }
    val mismatch = newPass.length >= 6 && newPass != confPass

    AlertDialog(
        onDismissRequest = {},
        title   = { Text("Change Default Password") },
        text    = {
            Column {
                Text("For security, please change the default password before continuing.")
                Spacer(Modifier.padding(8.dp))
                OutlinedTextField(
                    value = newPass, onValueChange = { newPass = it },
                    label = { Text("New password (min 6 chars)") },
                    isError = newPass.length in 1..5
                )
                OutlinedTextField(
                    value = confPass, onValueChange = { confPass = it },
                    label = { Text("Confirm password") },
                    isError = mismatch
                )
                if (mismatch) Text("Passwords do not match",
                    color = MaterialTheme.colorScheme.error)
            }
        },
        confirmButton = {
            Button(
                onClick = { vm.changePassword(newPass) },
                enabled = newPass.length >= 6 && newPass == confPass
            ) { Text("Save") }
        }
    )
}
