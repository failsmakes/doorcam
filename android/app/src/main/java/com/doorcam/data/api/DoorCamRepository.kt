package com.doorcam.data.api

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.doorcam.data.model.*
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

private val Context.dataStore by preferencesDataStore("doorcam_prefs")

@Singleton
class DoorCamRepository @Inject constructor(
    @ApplicationContext private val context: Context
) {
    companion object {
        val KEY_TOKEN       = stringPreferencesKey("api_token")
        val KEY_DEVICE_IP   = stringPreferencesKey("device_ip")
        val KEY_DEVICE_PORT = stringPreferencesKey("device_port")
    }

    private var api: DoorCamApi? = null
    private var currentIp = ""
    private var currentPort = 80

    val tokenFlow: Flow<String>    = context.dataStore.data.map { it[KEY_TOKEN]     ?: "" }
    val deviceIpFlow: Flow<String> = context.dataStore.data.map { it[KEY_DEVICE_IP] ?: "" }

    suspend fun getToken()    = tokenFlow.first()
    suspend fun getDeviceIp() = deviceIpFlow.first()

    fun buildApi(ip: String, port: Int = 80) {
        currentIp   = ip
        currentPort = port
        val logging = HttpLoggingInterceptor().apply {
            level = HttpLoggingInterceptor.Level.BASIC
        }
        val client = OkHttpClient.Builder()
            .addInterceptor(logging)
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(10, TimeUnit.SECONDS)
            .build()
        api = Retrofit.Builder()
            .baseUrl("http://$ip:$port/")
            .addConverterFactory(GsonConverterFactory.create())
            .client(client)
            .build()
            .create(DoorCamApi::class.java)
    }

    private suspend fun ensureApi(): DoorCamApi {
        if (api == null) {
            val ip   = getDeviceIp()
            val port = context.dataStore.data.first()[KEY_DEVICE_PORT]?.toIntOrNull() ?: 80
            if (ip.isBlank()) error("Device IP not configured")
            buildApi(ip, port)
        }
        return api!!
    }

    suspend fun saveConnection(ip: String, port: Int) {
        context.dataStore.edit {
            it[KEY_DEVICE_IP]   = ip
            it[KEY_DEVICE_PORT] = port.toString()
        }
        buildApi(ip, port)
    }

    suspend fun login(user: String, pass: String): ApiResult<LoginResponse> = runCatching {
        val resp = ensureApi().login(LoginRequest(user, pass))
        if (resp.isSuccessful && resp.body() != null) {
            val body = resp.body()!!
            context.dataStore.edit { it[KEY_TOKEN] = body.token }
            ApiResult(data = body)
        } else {
            ApiResult(error = "Login failed: ${resp.code()}")
        }
    }.getOrElse { ApiResult(error = it.message ?: "Network error") }

    suspend fun getStatus()    = runApi { getStatus(bearer()) }
    suspend fun getBattery()   = runApi { getBattery(bearer()) }
    suspend fun getEvents()    = runApi { getEvents(bearer()) }
    suspend fun getFiles()     = runApi { getFiles(bearer()) }
    suspend fun startRecord()  = runApi { startRecord(bearer()) }
    suspend fun stopRecord()   = runApi { stopRecord(bearer()) }
    suspend fun capturePhoto() = runApi { capturePhoto(bearer()) }
    suspend fun getSettings()  = runApi { getSettings(bearer()) }
    suspend fun postSettings(s: DeviceSettings) = runApi { postSettings(bearer(), s) }
    suspend fun deleteFile(path: String) = runApi { deleteFile(bearer(), path) }
    suspend fun changePassword(newPass: String) = runApi {
        changePassword(bearer(), mapOf("new_password" to newPass))
    }

    fun streamUrl(ip: String = ""): String {
        val host = ip.ifBlank { currentIp }
        return "http://$host:81/stream"
    }

    private suspend fun bearer() = "Bearer ${getToken()}"

    private suspend inline fun <reified T> runApi(
        crossinline block: suspend DoorCamApi.() -> retrofit2.Response<T>
    ): ApiResult<T> = runCatching {
        val resp = ensureApi().block()
        if (resp.isSuccessful && resp.body() != null) {
            ApiResult(data = resp.body())
        } else {
            ApiResult(error = "Error ${resp.code()}: ${resp.message()}")
        }
    }.getOrElse { ApiResult(error = it.message ?: "Network error") }
}
