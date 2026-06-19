package com.doorcam.data.model

import com.google.gson.annotations.SerializedName

data class LoginRequest(val username: String, val password: String)

data class LoginResponse(
    val token: String,
    @SerializedName("first_boot") val firstBoot: Boolean
)

data class DeviceStatus(
    @SerializedName("cam_powered")    val camPowered: Boolean   = false,
    val recording: Boolean            = false,
    @SerializedName("battery_pct")   val batteryPct: Int        = 0,
    @SerializedName("battery_v")     val batteryV: Float        = 0f,
    @SerializedName("wifi_rssi")     val wifiRssi: Int          = 0,
    @SerializedName("uptime_s")      val uptimeS: Long          = 0L,
    val timestamp: Long               = 0L,
    @SerializedName("motion_active") val motionActive: Boolean  = false
)

data class BatteryStatus(
    val percent: Int  = 0,
    val voltage: Float = 0f
)

data class EventEntry(
    val msg: String = "",
    val ts: Long    = 0L
)

data class FileEntry(
    val name: String = "",
    val size: Long   = 0L
)

data class FileList(
    val photos: List<FileEntry>           = emptyList(),
    val videos: List<FileEntry>           = emptyList(),
    @SerializedName("sd_used_mb")  val sdUsedMb: Long  = 0L,
    @SerializedName("sd_total_mb") val sdTotalMb: Long = 0L
)

data class DeviceSettings(
    @SerializedName("record_duration_s")  var recordDurationS: Int    = 30,
    @SerializedName("motion_cooldown_ms") var motionCooldownMs: Int   = 10000,
    @SerializedName("cam_timeout_ms")     var camTimeoutMs: Int       = 30000,
    @SerializedName("mqtt_host")          var mqttHost: String        = "",
    @SerializedName("mqtt_port")          var mqttPort: Int           = 1883,
    @SerializedName("mqtt_user")          var mqttUser: String        = "",
    @SerializedName("mqtt_pass")          var mqttPass: String        = "",
    @SerializedName("jpeg_quality")       var jpegQuality: Int        = 10,
    @SerializedName("notify_motion")      var notifyMotion: Boolean   = true,
    @SerializedName("notify_doorbell")    var notifyDoorbell: Boolean = true,
    @SerializedName("notify_batt_low")    var notifyBattLow: Boolean  = true,
    @SerializedName("fcm_token")          var fcmToken: String        = "",
    @SerializedName("wa_phone")           var waPhone: String         = "",
    @SerializedName("wa_api_key")         var waApiKey: String        = ""
)

data class ApiResult<T>(
    val data: T?     = null,
    val error: String? = null
) {
    val isSuccess get() = error == null && data != null
}
