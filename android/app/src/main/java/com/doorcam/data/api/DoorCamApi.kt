package com.doorcam.data.api

import com.doorcam.data.model.*
import retrofit2.Response
import retrofit2.http.*

interface DoorCamApi {

    @POST("login")
    suspend fun login(@Body req: LoginRequest): Response<LoginResponse>

    @POST("password")
    suspend fun changePassword(
        @Header("Authorization") token: String,
        @Body body: Map<String, String>
    ): Response<Map<String, Boolean>>

    @GET("status")
    suspend fun getStatus(@Header("Authorization") token: String): Response<DeviceStatus>

    @GET("battery")
    suspend fun getBattery(@Header("Authorization") token: String): Response<BatteryStatus>

    @GET("events")
    suspend fun getEvents(@Header("Authorization") token: String): Response<List<EventEntry>>

    @GET("files")
    suspend fun getFiles(@Header("Authorization") token: String): Response<FileList>

    @DELETE("file")
    suspend fun deleteFile(
        @Header("Authorization") token: String,
        @Query("path") path: String
    ): Response<Map<String, Boolean>>

    @POST("record/start")
    suspend fun startRecord(@Header("Authorization") token: String): Response<Map<String, Boolean>>

    @POST("record/stop")
    suspend fun stopRecord(@Header("Authorization") token: String): Response<Map<String, Boolean>>

    @POST("photo")
    suspend fun capturePhoto(@Header("Authorization") token: String): Response<Map<String, String>>

    @GET("settings")
    suspend fun getSettings(@Header("Authorization") token: String): Response<DeviceSettings>

    @POST("settings")
    suspend fun postSettings(
        @Header("Authorization") token: String,
        @Body settings: DeviceSettings
    ): Response<Map<String, Boolean>>
}
