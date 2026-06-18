/**
 * DoorCam – ESP32-S3 Main Firmware
 * Smart Doorbell & Security Camera Controller
 */

#include <Arduino.h>
#include <WiFi.h>
#include <WiFiManager.h>
#include <PubSubClient.h>
#include <ArduinoJson.h>
#include <WebServer.h>
#include <NTPClient.h>
#include <WiFiUDP.h>
#include <Preferences.h>
#include <esp_sleep.h>
#include <esp_task_wdt.h>
#include <mbedtls/md.h>
#include <HardwareSerial.h>
#include "config.h"

// ─── GLOBALS ──────────────────────────────────────────────────────
WiFiClient        wifiClient;
PubSubClient      mqtt(wifiClient);
WebServer         server(API_PORT);
Preferences       prefs;
WiFiUDP           ntpUDP;
NTPClient         timeClient(ntpUDP, "pool.ntp.org", 0, 60000);
HardwareSerial    camSerial(1);

// State
static bool     camPowered        = false;
static bool     recording         = false;
static bool     motionActive      = false;
static uint32_t camLastActivityMs = 0;
static uint32_t lastMotionMs      = 0;
static uint32_t lastBatteryMs     = 0;
static float    batteryVoltage    = 0.0f;
static uint8_t  batteryPercent    = 0;
static String   apiToken          = "";
static bool     firstBoot         = true;

struct Settings {
    uint16_t recordDurationS  = DEFAULT_RECORD_DURATION_S;
    uint16_t motionCooldownMs = MOTION_COOLDOWN_MS;
    uint16_t camTimeoutMs     = CAM_INACTIVITY_TIMEOUT_MS;
    char     mqttHost[64]     = "";
    uint16_t mqttPort         = 1883;
    char     mqttUser[32]     = "";
    char     mqttPass[64]     = "";
    char     fcmToken[256]    = "";
    char     waPhone[20]      = "";
    char     waApiKey[64]     = "";
    uint8_t  streamWidth      = 0;
    uint8_t  jpegQuality      = 10;
    bool     notifyMotion     = true;
    bool     notifyDoorbell   = true;
    bool     notifyBattLow    = true;
} settings;

struct EventLog {
    static const int MAX = 100;
    struct Entry { char msg[128]; uint32_t ts; };
    Entry entries[MAX];
    int   head = 0, count = 0;

    void add(const char* msg) {
        snprintf(entries[head].msg, sizeof(entries[head].msg), "%s", msg);
        entries[head].ts = timeClient.getEpochTime();
        head = (head + 1) % MAX;
        if (count < MAX) count++;
    }
} eventLog;

// ─── FORWARD DECLARATIONS ─────────────────────────────────────────
void sendCamCmd(const char* json);
void camPowerOn();
void camPowerOff();
void onMotionDetected();
void onDoorbellPressed();
void publishMotion(bool detected);
void publishDoorbell();
void publishBattery();
void sendFCM(const String& title, const String& body);
void sendWhatsApp(const String& msg);

// ─── UTILITY ──────────────────────────────────────────────────────
String sha256(const String& input) {
    uint8_t hash[32];
    mbedtls_md_context_t ctx;
    mbedtls_md_type_t md_type = MBEDTLS_MD_SHA256;
    mbedtls_md_init(&ctx);
    mbedtls_md_setup(&ctx, mbedtls_md_info_from_type(md_type), 0);
    mbedtls_md_starts(&ctx);
    mbedtls_md_update(&ctx, (const uint8_t*)input.c_str(), input.length());
    mbedtls_md_finish(&ctx, hash);
    mbedtls_md_free(&ctx);
    String hex = "";
    for (int i = 0; i < 32; i++) {
        if (hash[i] < 16) hex += "0";
        hex += String(hash[i], HEX);
    }
    return hex;
}

String generateToken() {
    String t = "";
    for (int i = 0; i < API_TOKEN_LEN; i++)
        t += String((char)random('a', 'z' + 1));
    return t;
}

uint32_t getTimestamp() { return timeClient.getEpochTime(); }

// ─── BATTERY ──────────────────────────────────────────────────────
void readBattery() {
    uint32_t raw = analogRead(PIN_BATTERY_ADC);
    batteryVoltage = (raw / BATTERY_ADC_MAX) * BATTERY_ADC_REF * BATTERY_VOLTAGE_DIVIDER;
    float pct = (batteryVoltage - BATTERY_EMPTY_V) / (BATTERY_FULL_V - BATTERY_EMPTY_V) * 100.0f;
    batteryPercent = (uint8_t)constrain(pct, 0.0f, 100.0f);
}

// ─── CAM UART ─────────────────────────────────────────────────────
void sendCamCmd(const char* json) {
    if (!camPowered) return;
    camSerial.println(json);
    camLastActivityMs = millis();
    Serial.printf("[CAM->] %s\n", json);
}

String camReadResponse(uint32_t timeoutMs = CAM_UART_TIMEOUT) {
    String resp = "";
    uint32_t start = millis();
    while (millis() - start < timeoutMs) {
        if (camSerial.available()) {
            char c = camSerial.read();
            if (c == '\n') break;
            resp += c;
        }
    }
    return resp;
}

// ─── CAMERA POWER ─────────────────────────────────────────────────
void camPowerOn() {
    if (camPowered) { camLastActivityMs = millis(); return; }
    digitalWrite(PIN_CAM_POWER, HIGH);
    camPowered = true;
    camLastActivityMs = millis();
    Serial.println("[CAM] Power ON");
    delay(500);
}

void camPowerOff() {
    if (!camPowered) return;
    if (recording) {
        sendCamCmd("{\"cmd\":\"stop_record\"}");
        recording = false;
    }
    digitalWrite(PIN_CAM_POWER, LOW);
    camPowered = false;
    Serial.println("[CAM] Power OFF");
}

void checkCamTimeout() {
    if (!camPowered) return;
    if (millis() - camLastActivityMs > settings.camTimeoutMs)
        camPowerOff();
}

// ─── NOTIFICATIONS ────────────────────────────────────────────────
void sendFCM(const String& title, const String& body) {
    if (!settings.fcmToken[0]) return;
    Serial.printf("[FCM] %s: %s\n", title.c_str(), body.c_str());
    // HTTPClient integration point
}

void sendWhatsApp(const String& msg) {
    if (!settings.waPhone[0] || !settings.waApiKey[0]) return;
    Serial.printf("[WA] %s\n", msg.c_str());
    // HTTPClient integration point
}

// ─── MQTT ─────────────────────────────────────────────────────────
void publishHA() {
    JsonDocument doc;

    // Motion sensor
    doc["name"]              = "DoorCam Motion";
    doc["state_topic"]       = MQTT_TOPIC_MOTION;
    doc["value_template"]    = "{{ value_json.detected }}";
    doc["device_class"]      = "motion";
    doc["unique_id"]         = "doorcam_motion";
    doc["availability_topic"]= MQTT_TOPIC_STATE;
    doc["payload_available"] = "online";
    doc["payload_not_available"] = "offline";
    String out; serializeJson(doc, out);
    mqtt.publish("homeassistant/binary_sensor/doorcam/motion/config", out.c_str(), true);

    // Doorbell
    doc.clear();
    doc["name"]           = "DoorCam Doorbell";
    doc["state_topic"]    = MQTT_TOPIC_DOORBELL;
    doc["value_template"] = "{{ value_json.pressed }}";
    doc["device_class"]   = "occupancy";
    doc["unique_id"]      = "doorcam_doorbell";
    out = ""; serializeJson(doc, out);
    mqtt.publish("homeassistant/binary_sensor/doorcam/doorbell/config", out.c_str(), true);

    // Battery
    doc.clear();
    doc["name"]           = "DoorCam Battery";
    doc["state_topic"]    = MQTT_TOPIC_BATTERY;
    doc["value_template"] = "{{ value_json.percent }}";
    doc["device_class"]   = "battery";
    doc["unit_of_measurement"] = "%";
    doc["unique_id"]      = "doorcam_battery";
    out = ""; serializeJson(doc, out);
    mqtt.publish("homeassistant/sensor/doorcam/battery/config", out.c_str(), true);
}

void mqttCallback(char* topic, byte* payload, unsigned int len) {
    String msg((char*)payload, len);
    Serial.printf("[MQTT] %s -> %s\n", topic, msg.c_str());

    if (String(topic) == MQTT_TOPIC_CMD) {
        JsonDocument doc;
        if (deserializeJson(doc, msg) == DeserializationError::Ok) {
            String cmd = doc["cmd"] | "";
            if (cmd == "photo")             { camPowerOn(); sendCamCmd("{\"cmd\":\"capture_photo\"}"); }
            else if (cmd == "record_start") { camPowerOn(); sendCamCmd("{\"cmd\":\"start_record\"}"); recording = true; }
            else if (cmd == "record_stop")  { sendCamCmd("{\"cmd\":\"stop_record\"}"); recording = false; }
            else if (cmd == "cam_on")       camPowerOn();
            else if (cmd == "cam_off")      camPowerOff();
        }
    }
}

void mqttConnect() {
    if (!settings.mqttHost[0]) return;
    mqtt.setServer(settings.mqttHost, settings.mqttPort);
    mqtt.setCallback(mqttCallback);
    int tries = 3;
    while (!mqtt.connected() && tries-- > 0) {
        Serial.print("[MQTT] Connecting...");
        bool ok = (settings.mqttUser[0])
            ? mqtt.connect(MQTT_CLIENT_ID, settings.mqttUser, settings.mqttPass,
                           MQTT_TOPIC_STATE, 1, true, "offline")
            : mqtt.connect(MQTT_CLIENT_ID, nullptr, nullptr,
                           MQTT_TOPIC_STATE, 1, true, "offline");
        if (ok) {
            mqtt.publish(MQTT_TOPIC_STATE, "online", true);
            mqtt.subscribe(MQTT_TOPIC_CMD);
            publishHA();
            Serial.println(" OK");
            return;
        }
        Serial.printf(" failed (%d)\n", mqtt.state());
        delay(MQTT_RECONNECT_MS);
    }
}

void publishMotion(bool detected) {
    JsonDocument doc;
    doc["detected"]  = detected;
    doc["timestamp"] = getTimestamp();
    String out; serializeJson(doc, out);
    mqtt.publish(MQTT_TOPIC_MOTION, out.c_str());
}

void publishDoorbell() {
    JsonDocument doc;
    doc["pressed"]   = true;
    doc["timestamp"] = getTimestamp();
    String out; serializeJson(doc, out);
    mqtt.publish(MQTT_TOPIC_DOORBELL, out.c_str());
}

void publishBattery() {
    JsonDocument doc;
    doc["percent"] = batteryPercent;
    doc["voltage"] = batteryVoltage;
    String out; serializeJson(doc, out);
    mqtt.publish(MQTT_TOPIC_BATTERY, out.c_str());
}

// ─── EVENTS ───────────────────────────────────────────────────────
void onMotionDetected() {
    uint32_t now = millis();
    if (now - lastMotionMs < (uint32_t)settings.motionCooldownMs) return;
    lastMotionMs = now;
    motionActive = true;
    Serial.println("[EVENT] Motion detected");
    eventLog.add("Motion detected");
    camPowerOn();
    sendCamCmd("{\"cmd\":\"start_record\"}");
    recording = true;
    if (mqtt.connected()) publishMotion(true);
    if (settings.notifyMotion) {
        sendFCM("DoorCam", "Motion detected!");
        sendWhatsApp("DoorCam: Motion detected!");
    }
}

void onDoorbellPressed() {
    Serial.println("[EVENT] Doorbell pressed");
    eventLog.add("Doorbell pressed");
    camPowerOn();
    if (mqtt.connected()) publishDoorbell();
    if (settings.notifyDoorbell) {
        sendFCM("DoorCam", "Someone is at the door!");
        sendWhatsApp("DoorCam: Someone is at the door!");
    }
}

// ─── REST API ─────────────────────────────────────────────────────
bool checkAuth() {
    if (!server.hasHeader("Authorization")) {
        server.send(401, "application/json", "{\"error\":\"Unauthorized\"}");
        return false;
    }
    String hdr = server.header("Authorization");
    if (!hdr.startsWith("Bearer ") || hdr.substring(7) != apiToken) {
        server.send(401, "application/json", "{\"error\":\"Invalid token\"}");
        return false;
    }
    return true;
}

void apiStatus() {
    if (!checkAuth()) return;
    JsonDocument doc;
    doc["cam_powered"]   = camPowered;
    doc["recording"]     = recording;
    doc["battery_pct"]   = batteryPercent;
    doc["battery_v"]     = batteryVoltage;
    doc["wifi_rssi"]     = WiFi.RSSI();
    doc["uptime_s"]      = millis() / 1000;
    doc["timestamp"]     = getTimestamp();
    doc["motion_active"] = motionActive;
    String out; serializeJson(doc, out);
    server.send(200, "application/json", out);
}

void apiBattery() {
    if (!checkAuth()) return;
    JsonDocument doc;
    doc["percent"] = batteryPercent;
    doc["voltage"] = batteryVoltage;
    String out; serializeJson(doc, out);
    server.send(200, "application/json", out);
}

void apiEvents() {
    if (!checkAuth()) return;
    JsonDocument doc;
    JsonArray arr = doc.to<JsonArray>();
    int start = (eventLog.head - eventLog.count + EventLog::MAX) % EventLog::MAX;
    for (int i = 0; i < eventLog.count; i++) {
        auto& e = eventLog.entries[(start + i) % EventLog::MAX];
        JsonObject o = arr.add<JsonObject>();
        o["msg"] = e.msg;
        o["ts"]  = e.ts;
    }
    String out; serializeJson(doc, out);
    server.send(200, "application/json", out);
}

void apiFiles() {
    if (!checkAuth()) return;
    if (!camPowered) {
        server.send(503, "application/json", "{\"error\":\"Camera offline\"}");
        return;
    }
    sendCamCmd("{\"cmd\":\"get_file_list\"}");
    String resp = camReadResponse();
    server.send(200, "application/json", resp.length() ? resp : "[]");
}

void apiRecordStart() {
    if (!checkAuth()) return;
    camPowerOn();
    sendCamCmd("{\"cmd\":\"start_record\"}");
    recording = true;
    if (mqtt.connected()) mqtt.publish(MQTT_TOPIC_RECORD, "{\"recording\":true}");
    server.send(200, "application/json", "{\"recording\":true}");
}

void apiRecordStop() {
    if (!checkAuth()) return;
    sendCamCmd("{\"cmd\":\"stop_record\"}");
    recording = false;
    if (mqtt.connected()) mqtt.publish(MQTT_TOPIC_RECORD, "{\"recording\":false}");
    server.send(200, "application/json", "{\"recording\":false}");
}

void apiPhoto() {
    if (!checkAuth()) return;
    camPowerOn();
    sendCamCmd("{\"cmd\":\"capture_photo\"}");
    String resp = camReadResponse();
    server.send(200, "application/json", resp.length() ? resp : "{\"ok\":true}");
}

void apiGetSettings() {
    if (!checkAuth()) return;
    JsonDocument doc;
    doc["record_duration_s"]  = settings.recordDurationS;
    doc["motion_cooldown_ms"] = settings.motionCooldownMs;
    doc["cam_timeout_ms"]     = settings.camTimeoutMs;
    doc["mqtt_host"]          = settings.mqttHost;
    doc["mqtt_port"]          = settings.mqttPort;
    doc["jpeg_quality"]       = settings.jpegQuality;
    doc["notify_motion"]      = settings.notifyMotion;
    doc["notify_doorbell"]    = settings.notifyDoorbell;
    doc["notify_batt_low"]    = settings.notifyBattLow;
    String out; serializeJson(doc, out);
    server.send(200, "application/json", out);
}

void apiPostSettings() {
    if (!checkAuth()) return;
    if (!server.hasArg("plain")) {
        server.send(400, "application/json", "{\"error\":\"No body\"}");
        return;
    }
    JsonDocument doc;
    if (deserializeJson(doc, server.arg("plain"))) {
        server.send(400, "application/json", "{\"error\":\"Bad JSON\"}");
        return;
    }
    if (doc["record_duration_s"].is<int>())   settings.recordDurationS  = doc["record_duration_s"];
    if (doc["motion_cooldown_ms"].is<int>())  settings.motionCooldownMs = doc["motion_cooldown_ms"];
    if (doc["cam_timeout_ms"].is<int>())      settings.camTimeoutMs     = doc["cam_timeout_ms"];
    if (doc["mqtt_host"].is<const char*>())   strlcpy(settings.mqttHost,  doc["mqtt_host"],  sizeof(settings.mqttHost));
    if (doc["mqtt_port"].is<int>())           settings.mqttPort         = doc["mqtt_port"];
    if (doc["jpeg_quality"].is<int>())        settings.jpegQuality      = doc["jpeg_quality"];
    if (doc["notify_motion"].is<bool>())      settings.notifyMotion     = doc["notify_motion"];
    if (doc["notify_doorbell"].is<bool>())    settings.notifyDoorbell   = doc["notify_doorbell"];
    if (doc["fcm_token"].is<const char*>())   strlcpy(settings.fcmToken, doc["fcm_token"],   sizeof(settings.fcmToken));
    if (doc["wa_phone"].is<const char*>())    strlcpy(settings.waPhone,  doc["wa_phone"],    sizeof(settings.waPhone));
    if (doc["wa_api_key"].is<const char*>())  strlcpy(settings.waApiKey, doc["wa_api_key"],  sizeof(settings.waApiKey));
    prefs.begin(NVS_NAMESPACE);
    prefs.putBytes(NVS_KEY_SETTINGS, &settings, sizeof(settings));
    prefs.end();
    server.send(200, "application/json", "{\"ok\":true}");
}

void apiLogin() {
    if (!server.hasArg("plain")) {
        server.send(400, "application/json", "{\"error\":\"No body\"}");
        return;
    }
    JsonDocument doc;
    deserializeJson(doc, server.arg("plain"));
    String user = doc["username"] | "";
    String pass = doc["password"] | "";
    prefs.begin(NVS_NAMESPACE, true);
    String stored = prefs.getString(NVS_KEY_PASS_HASH, sha256(String(DEFAULT_PASS)));
    prefs.end();
    if (user == DEFAULT_USER && sha256(pass) == stored) {
        JsonDocument resp;
        resp["token"]      = apiToken;
        resp["first_boot"] = firstBoot;
        String out; serializeJson(resp, out);
        server.send(200, "application/json", out);
    } else {
        server.send(401, "application/json", "{\"error\":\"Invalid credentials\"}");
    }
}

void apiChangePassword() {
    if (!checkAuth()) return;
    JsonDocument doc;
    deserializeJson(doc, server.arg("plain"));
    String np = doc["new_password"] | "";
    if (np.length() < 6) {
        server.send(400, "application/json", "{\"error\":\"Too short\"}");
        return;
    }
    prefs.begin(NVS_NAMESPACE);
    prefs.putString(NVS_KEY_PASS_HASH, sha256(np));
    prefs.putBool(NVS_KEY_FIRST_BOOT, false);
    prefs.end();
    firstBoot = false;
    server.send(200, "application/json", "{\"ok\":true}");
}

void setupAPI() {
    server.on("/login",        HTTP_POST, apiLogin);
    server.on("/password",     HTTP_POST, apiChangePassword);
    server.on("/status",       HTTP_GET,  apiStatus);
    server.on("/battery",      HTTP_GET,  apiBattery);
    server.on("/events",       HTTP_GET,  apiEvents);
    server.on("/files",        HTTP_GET,  apiFiles);
    server.on("/record/start", HTTP_POST, apiRecordStart);
    server.on("/record/stop",  HTTP_POST, apiRecordStop);
    server.on("/photo",        HTTP_POST, apiPhoto);
    server.on("/settings",     HTTP_GET,  apiGetSettings);
    server.on("/settings",     HTTP_POST, apiPostSettings);

    // FIX: collectHeaders requires const char* array + count
    const char* headers[] = { "Authorization", "Content-Type" };
    server.collectHeaders(headers, 2);

    server.begin();
    Serial.printf("[API] Server started on port %d\n", API_PORT);
}

// ─── CONFIG BUTTON ────────────────────────────────────────────────
void handleConfigButton() {
    static uint32_t pressStart = 0;
    static bool     pressed    = false;
    bool btn = (digitalRead(PIN_CONFIG_BTN) == LOW);
    if (btn && !pressed) { pressStart = millis(); pressed = true; }
    if (!btn && pressed) {
        uint32_t held = millis() - pressStart;
        pressed = false;
        if (held >= CONFIG_BTN_FACTORY_MS) {
            Serial.println("[CFG] Factory reset!");
            eventLog.add("Factory reset");
            prefs.begin(NVS_NAMESPACE); prefs.clear(); prefs.end();
            WiFiManager wm; wm.resetSettings();
            ESP.restart();
        } else if (held >= CONFIG_BTN_WIFI_RESET_MS) {
            Serial.println("[CFG] WiFi reset");
            eventLog.add("WiFi settings cleared");
            WiFiManager wm; wm.resetSettings();
            ESP.restart();
        }
    }
}

// ─── WIFI ─────────────────────────────────────────────────────────
void setupWiFi() {
    WiFiManager wm;
    wm.setConfigPortalTimeout(WIFI_TIMEOUT_S);
    if (!wm.autoConnect(WIFI_AP_SSID, WIFI_AP_PASS)) {
        Serial.println("[WiFi] Failed, entering deep sleep");
        esp_deep_sleep(DEEP_SLEEP_US);
    }
    Serial.printf("[WiFi] Connected: %s\n", WiFi.localIP().toString().c_str());
}

// ─── SETUP ────────────────────────────────────────────────────────
void setup() {
    Serial.begin(115200);
    Serial.println("\n[DoorCam] Booting...");

    // Watchdog
    esp_task_wdt_init(30, true);
    esp_task_wdt_add(nullptr);

    // GPIO
    pinMode(PIN_PIR,        INPUT);
    pinMode(PIN_DOORBELL,   INPUT_PULLUP);
    pinMode(PIN_CONFIG_BTN, INPUT_PULLUP);
    pinMode(PIN_STATUS_LED, OUTPUT);
    pinMode(PIN_CAM_POWER,  OUTPUT);
    digitalWrite(PIN_CAM_POWER, LOW);
    digitalWrite(PIN_STATUS_LED, LOW);
    analogReadResolution(12);

    // NVS
    prefs.begin(NVS_NAMESPACE);
    prefs.getBytes(NVS_KEY_SETTINGS, &settings, sizeof(settings));
    apiToken  = prefs.getString(NVS_KEY_TOKEN, "");
    firstBoot = prefs.getBool(NVS_KEY_FIRST_BOOT, true);
    if (apiToken.length() < API_TOKEN_LEN) {
        apiToken = generateToken();
        prefs.putString(NVS_KEY_TOKEN, apiToken);
    }
    prefs.end();

    // Check wake reason
    esp_sleep_wakeup_cause_t wake = esp_sleep_get_wakeup_cause();
    Serial.printf("[BOOT] Wake cause: %d\n", wake);

    // UART -> CAM
    camSerial.begin(CAM_UART_BAUD, SERIAL_8N1, PIN_UART_RX, PIN_UART_TX);

    // WiFi
    setupWiFi();

    // NTP
    timeClient.begin();
    timeClient.update();

    // MQTT
    mqttConnect();

    // API
    setupAPI();

    // Initial battery read
    readBattery();
    eventLog.add("System started");
    Serial.println("[DoorCam] Ready");
    digitalWrite(PIN_STATUS_LED, HIGH);

    // Handle wake events
    if (wake == ESP_SLEEP_WAKEUP_EXT0)      onMotionDetected();
    else if (wake == ESP_SLEEP_WAKEUP_EXT1) onDoorbellPressed();
}

// ─── LOOP ─────────────────────────────────────────────────────────
void loop() {
    esp_task_wdt_reset();
    server.handleClient();

    // MQTT
    if (mqtt.connected()) {
        mqtt.loop();
    } else {
        static uint32_t lastReconnect = 0;
        if (millis() - lastReconnect > MQTT_RECONNECT_MS) {
            lastReconnect = millis();
            mqttConnect();
        }
    }

    // PIR polling
    if (digitalRead(PIN_PIR) == HIGH) onMotionDetected();

    // Doorbell polling
    if (digitalRead(PIN_DOORBELL) == LOW) onDoorbellPressed();

    // Config button
    handleConfigButton();

    // Battery
    if (millis() - lastBatteryMs > BATTERY_READ_INTERVAL_MS) {
        lastBatteryMs = millis();
        readBattery();
        if (mqtt.connected()) publishBattery();
        if (batteryPercent < BATTERY_LOW_THRESHOLD && settings.notifyBattLow) {
            sendFCM("DoorCam", "Battery low: " + String(batteryPercent) + "%");
            eventLog.add("Battery low");
        }
    }

    // CAM timeout
    checkCamTimeout();

    // NTP
    timeClient.update();

    delay(10);
}
