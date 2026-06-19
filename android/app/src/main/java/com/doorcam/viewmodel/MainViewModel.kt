package com.doorcam.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.doorcam.data.api.DoorCamRepository
import com.doorcam.data.model.*
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject

data class MainUiState(
    val isLoggedIn: Boolean        = false,
    val isFirstBoot: Boolean       = false,
    val isLoading: Boolean         = false,
    val error: String?             = null,
    val deviceIp: String           = "",
    val status: DeviceStatus?      = null,
    val battery: BatteryStatus?    = null,
    val events: List<EventEntry>   = emptyList(),
    val files: FileList?           = null,
    val settings: DeviceSettings?  = null,
    val streamUrl: String          = "",
    val snackbar: String?          = null
)

@HiltViewModel
class MainViewModel @Inject constructor(
    private val repo: DoorCamRepository
) : ViewModel() {

    private val _ui = MutableStateFlow(MainUiState())
    val ui: StateFlow<MainUiState> = _ui.asStateFlow()

    private var pollingJob: Job? = null

    init {
        viewModelScope.launch {
            val ip = repo.getDeviceIp()
            val tk = repo.getToken()
            if (ip.isNotBlank() && tk.isNotBlank()) {
                repo.buildApi(ip)
                _ui.update { it.copy(
                    isLoggedIn = true,
                    deviceIp   = ip,
                    streamUrl  = repo.streamUrl(ip)
                )}
                startPolling()
            }
        }
    }

    // ─── AUTH ────────────────────────────────────────────────────
    fun connectAndLogin(ip: String, port: Int, user: String, pass: String) {
        viewModelScope.launch {
            _ui.update { it.copy(isLoading = true, error = null) }
            repo.saveConnection(ip, port)
            val result = repo.login(user, pass)
            if (result.isSuccess) {
                _ui.update { it.copy(
                    isLoggedIn  = true,
                    isFirstBoot = result.data!!.firstBoot,
                    deviceIp    = ip,
                    streamUrl   = repo.streamUrl(ip),
                    isLoading   = false
                )}
                startPolling()
            } else {
                _ui.update { it.copy(isLoading = false, error = result.error) }
            }
        }
    }

    fun changePassword(newPass: String) {
        viewModelScope.launch {
            val res = repo.changePassword(newPass)
            if (res.isSuccess) {
                _ui.update { it.copy(isFirstBoot = false, snackbar = "Password changed successfully") }
            } else {
                _ui.update { it.copy(snackbar = res.error ?: "Failed to change password") }
            }
        }
    }

    // ─── POLLING ─────────────────────────────────────────────────
    private fun startPolling() {
        pollingJob?.cancel()
        pollingJob = viewModelScope.launch {
            while (true) {
                fetchStatusAndBattery()
                delay(5_000)
            }
        }
    }

    private suspend fun fetchStatusAndBattery() {
        repo.getStatus().data?.let  { s -> _ui.update { it.copy(status  = s) } }
        repo.getBattery().data?.let { b -> _ui.update { it.copy(battery = b) } }
    }

    fun refreshStatus() {
        viewModelScope.launch { fetchStatusAndBattery() }
    }

    // ─── CAMERA ACTIONS ──────────────────────────────────────────
    fun startRecord() = viewModelScope.launch {
        val res = repo.startRecord()
        _ui.update { it.copy(snackbar = if (res.isSuccess) "Recording started" else res.error) }
        if (res.isSuccess) fetchStatusAndBattery()
    }

    fun stopRecord() = viewModelScope.launch {
        val res = repo.stopRecord()
        _ui.update { it.copy(snackbar = if (res.isSuccess) "Recording stopped" else res.error) }
        if (res.isSuccess) fetchStatusAndBattery()
    }

    fun capturePhoto() = viewModelScope.launch {
        val res = repo.capturePhoto()
        _ui.update { it.copy(snackbar = if (res.isSuccess) "Photo captured" else res.error) }
    }

    // ─── FILES ───────────────────────────────────────────────────
    fun loadFiles() = viewModelScope.launch {
        _ui.update { it.copy(isLoading = true) }
        val res = repo.getFiles()
        _ui.update { it.copy(files = res.data, isLoading = false, error = res.error) }
    }

    fun deleteFile(path: String) = viewModelScope.launch {
        val res = repo.deleteFile(path)
        if (res.isSuccess) {
            loadFiles()
            _ui.update { it.copy(snackbar = "File deleted") }
        } else {
            _ui.update { it.copy(snackbar = res.error ?: "Delete failed") }
        }
    }

    // ─── EVENTS ──────────────────────────────────────────────────
    fun loadEvents() = viewModelScope.launch {
        val res = repo.getEvents()
        res.data?.let { ev ->
            _ui.update { it.copy(events = ev.sortedByDescending { e -> e.ts }) }
        }
    }

    // ─── SETTINGS ────────────────────────────────────────────────
    fun loadSettings() = viewModelScope.launch {
        val res = repo.getSettings()
        res.data?.let { s -> _ui.update { it.copy(settings = s) } }
    }

    fun saveSettings(s: DeviceSettings) = viewModelScope.launch {
        val res = repo.postSettings(s)
        _ui.update { it.copy(snackbar = if (res.isSuccess) "Settings saved" else res.error) }
        if (res.isSuccess) _ui.update { it.copy(settings = s) }
    }

    fun clearSnackbar() = _ui.update { it.copy(snackbar = null) }
    fun clearError()    = _ui.update { it.copy(error    = null) }
}
