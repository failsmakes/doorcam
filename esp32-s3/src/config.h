#pragma once

// ─── PIN DEFINITIONS ──────────────────────────────────────────────
#define PIN_PIR           GPIO_NUM_4
#define PIN_DOORBELL      GPIO_NUM_5
#define PIN_CONFIG_BTN    GPIO_NUM_6
#define PIN_STATUS_LED    GPIO_NUM_7
#define PIN_CAM_POWER     GPIO_NUM_8   // MOSFET gate → ESP32-CAM power
#define PIN_BATTERY_ADC   GPIO_NUM_1   // Battery voltage divider
#define PIN_UART_TX       GPIO_NUM_17  // → ESP32-CAM RX
#define PIN_UART_RX       GPIO_NUM_18  // ← ESP32-CAM TX

// ─── UART ─────────────────────────────────────────────────────────
#define CAM_UART_NUM      UART_NUM_1
#define CAM_UART_BAUD     115200
#define CAM_UART_TIMEOUT  5000   // ms

// ─── POWER MANAGEMENT ─────────────────────────────────────────────
#define DEEP_SLEEP_US             (60ULL * 1000000ULL)  // 60 s scheduled wake
#define CAM_INACTIVITY_TIMEOUT_MS 30000   // 30 s auto power-off
#define BATTERY_READ_INTERVAL_MS  30000   // 30 s
#define CAM_BOOT_TIMEOUT_MS       8000    // wait for CAM ready

// ─── BATTERY ──────────────────────────────────────────────────────
#define BATTERY_VOLTAGE_DIVIDER   2.0f    // R1=R2 → Vout = Vbat/2
#define BATTERY_ADC_REF           3.3f
#define BATTERY_ADC_MAX           4095.0f
#define BATTERY_FULL_V            4.20f
#define BATTERY_EMPTY_V           3.00f
#define BATTERY_LOW_THRESHOLD     20      // % → trigger low-battery alert

// ─── MOTION / DOORBELL ────────────────────────────────────────────
#define MOTION_COOLDOWN_MS        10000   // 10 s between motion events
#define DEFAULT_RECORD_DURATION_S 30

// ─── CONFIG BUTTON ────────────────────────────────────────────────
#define CONFIG_BTN_WIFI_RESET_MS  5000
#define CONFIG_BTN_FACTORY_MS     30000

// ─── WiFi SETUP AP ────────────────────────────────────────────────
#define WIFI_AP_SSID    "DoorBellSetup"
#define WIFI_AP_PASS    "failsmakes"
#define WIFI_TIMEOUT_S  180

// ─── MQTT ─────────────────────────────────────────────────────────
#define MQTT_CLIENT_ID          "doorcam"
#define MQTT_TOPIC_STATE        "doorcam/state"
#define MQTT_TOPIC_DOORBELL     "doorcam/doorbell"
#define MQTT_TOPIC_MOTION       "doorcam/motion"
#define MQTT_TOPIC_BATTERY      "doorcam/battery"
#define MQTT_TOPIC_CMD          "doorcam/cmd"
#define MQTT_TOPIC_RECORD       "doorcam/recording"
#define MQTT_TOPIC_HA_PREFIX    "homeassistant"
#define MQTT_RECONNECT_MS       5000

// ─── REST API ─────────────────────────────────────────────────────
#define API_PORT        80
#define API_TOKEN_LEN   32
#define DEFAULT_USER    "admin"
#define DEFAULT_PASS    "admin"

// ─── NVS KEYS ─────────────────────────────────────────────────────
#define NVS_NAMESPACE       "doorcam"
#define NVS_KEY_TOKEN       "api_token"
#define NVS_KEY_PASS_HASH   "pass_hash"
#define NVS_KEY_MQTT_HOST   "mqtt_host"
#define NVS_KEY_MQTT_PORT   "mqtt_port"
#define NVS_KEY_MQTT_USER   "mqtt_user"
#define NVS_KEY_MQTT_PASS   "mqtt_pass"
#define NVS_KEY_FCM_TOKEN   "fcm_token"
#define NVS_KEY_WA_PHONE    "wa_phone"
#define NVS_KEY_WA_APIKEY   "wa_apikey"
#define NVS_KEY_SETTINGS    "settings"
#define NVS_KEY_FIRST_BOOT  "first_boot"

// ─── FCM / CALLMEBOT ──────────────────────────────────────────────
#define FCM_ENDPOINT    "https://fcm.googleapis.com/fcm/send"
#define CALLMEBOT_URL   "https://api.callmebot.com/whatsapp.php"
