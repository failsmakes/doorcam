package com.doorcam.data.model

import com.google.gson.annotations.SerializedName

data class LoginRequest(val username: String, val password: String)

data class LoginResponse(
    val token: String,
    @SerializedName("first_boot") val firstBoot: Boolean
)

data class DeviceStatus(
    @SerializedName("cam_powered")   val camPowered: Boolean,
    val recording: Boolean,
    @SerializedName("battery_pct")  val batteryPct: Int,
    @SerializedName("battery_v")    val batteryV: Float,
    @SerializedName("wifi_rssi")    val wifiRssi: Int,
    @SerializedName("uptime_s")     val uptimeS: Long,
    val timestamp: Long,
    @SerializedName("motion_active") val motionActive: Boolean
)

data class BatteryStatus(val percent: Int, val voltage: Float)

data class EventEntry(val msg: String, val ts: Long)

data class FileEntry(val name: String, val size: Long)

data class FileList(
    val photos: List<FileEntry>,
    val videos: List<FileEntry>,
    @SerializedName("sd_used_mb")  val sdUsedMb: Long,
    @SerializedName("sd_total_mb") val sdTotalMb: Long
)

data class DeviceSettings(
    @SerializedName("record_duration_s")  var recordDurationS: Int    = 30,
    @SerializedName("motion_cooldown_ms") var motionCooldownMs: Int  = 10000,
    @SerializedName("cam_timeout_ms")     var camTimeoutMs: Int       = 30000,
    @SerializedName("mqtt_host")          var mqttHost: String        = "",
    @SerializedName("mqtt_port")          var mqttPort: Int           = 1883,
    @SerializedName("jpeg_quality")       var jpegQuality: Int        = 10,
    @SerializedName("notify_motion")      var notifyMotion: Boolean   = true,
    @SerializedName("notify_doorbell")    var notifyDoorbell: Boolean = true,
    @SerializedName("notify_batt_low")    var notifyBattLow: Boolean  = true,
    @SerializedName("fcm_token")          var fcmToken: String        = "",
    @SerializedName("wa_phone")           var waPhone: String         = "",
    @SerializedName("wa_api_key")         var waApiKey: String        = ""
)

data class ApiResult<T>(val data: T? = null, val error: String? = null) {
    val isSuccess get() = error == null && data != null
}
