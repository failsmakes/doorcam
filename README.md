# DoorCam – Smart Doorbell & Security Camera System

Kapsamlı akıllı kapı zili ve güvenlik kamerası sistemi.  
ESP32-S3 + ESP32-CAM + Android (Kotlin/Compose)

---

## İçindekiler

1. [Sistem Mimarisi](#sistem-mimarisi)
2. [Donanım Bağlantı Şeması](#donanım-bağlantı-şeması)
3. [Güç Yönetimi](#güç-yönetimi)
4. [ESP32-S3 Kurulumu](#esp32-s3-kurulumu)
5. [ESP32-CAM Kurulumu](#esp32-cam-kurulumu)
6. [Android Kurulumu](#android-kurulumu)
7. [REST API](#rest-api)
8. [MQTT Dokümantasyonu](#mqtt-dokümantasyonu)
9. [Home Assistant Entegrasyonu](#home-assistant-entegrasyonu)
10. [İlk Kurulum](#ilk-kurulum)

---

## Sistem Mimarisi

```
                    ┌─────────────────────────────────┐
                    │         Android App              │
                    │   Kotlin + Jetpack Compose       │
                    └──────────┬──────────────────────┘
                               │ REST API (HTTP/JSON)
                               │ MJPEG Stream
                               │ FCM Push Notifications
                    ┌──────────▼──────────────────────┐
  PIR ──────────────►                                  │
  Doorbell Button ──►        ESP32-S3                  ◄──── MQTT Broker
  Config Button ────►    (Ana Kontrolcü)               │     (Home Assistant)
  Battery ADC ───────►                                 │
                    │  WiFi / REST API / MQTT           │
                    └──────────┬──────────────────────┘
                               │ UART (115200 baud)
                               │ MOSFET Power Control
                    ┌──────────▼──────────────────────┐
                    │         ESP32-CAM                │
                    │   OV2640 + SD Card               │
                    │   MJPEG Stream (port 81)         │
                    │   File Server (port 82)          │
                    └─────────────────────────────────┘
```

---

## Donanım Bağlantı Şeması

### ESP32-S3 Pin Atamaları

| Pin        | GPIO | Bağlantı              | Açıklama                  |
|------------|------|-----------------------|---------------------------|
| PIR_IN     | 4    | PIR Sensor OUT        | Hareket algılama          |
| DOORBELL   | 5    | Zil Butonu (GND'ye)   | INPUT_PULLUP              |
| CONFIG_BTN | 6    | Config Butonu (GND'ye)| INPUT_PULLUP              |
| STATUS_LED | 7    | LED + 330Ω + GND      | Durum LED'i               |
| CAM_POWER  | 8    | MOSFET Gate           | ESP32-CAM güç kontrolü    |
| BATT_ADC   | 1    | Voltaj bölücü orta    | Pil voltajı ölçümü        |
| UART_TX    | 17   | ESP32-CAM RX (U0RXD)  | Komut gönderme            |
| UART_RX    | 18   | ESP32-CAM TX (U0TXD)  | Yanıt alma                |

### Pil Voltaj Bölücü Devresi

```
VBAT ──┬── R1 (100kΩ) ──┬── R2 (100kΩ) ── GND
       │                 │
       │                 └── GPIO1 (ADC)
       │
       └── ESP32-S3 VIN (3.3V regülatör üzerinden)

Vout = Vbat × R2/(R1+R2) = Vbat/2
Maksimum ölçülebilir voltaj: 3.3V × 2 = 6.6V (4.2V pil için güvenli)
```

### ESP32-CAM Güç Kontrolü (MOSFET)

```
ESP32-S3 GPIO8 ──── Gate (AO3400 / SI2302)
                     │
                     Drain ──── ESP32-CAM VCC (5V)
                     │
                     Source ── GND

NOT: 10kΩ pull-down direnci Gate-GND arası eklenmelidir.
```

### ESP32-CAM (AI-Thinker) Pinout

| Pin     | Bağlantı              |
|---------|-----------------------|
| 5V      | MOSFET Drain          |
| GND     | Ortak GND             |
| U0TXD   | ESP32-S3 GPIO18 (RX)  |
| U0RXD   | ESP32-S3 GPIO17 (TX)  |
| GPIO0   | GND (Flash mode) / NC |
| SD_MMC  | MicroSD (dahili)      |

---

## Güç Yönetimi

### ESP32-S3 Deep Sleep

- Uyku akımı hedefi: **20-50 µA**
- Uyandırma kaynakları:
  - `EXT0`: GPIO4 (PIR) → hareket algılandığında
  - `EXT1`: GPIO5 (Zil) → zile basıldığında
  - `RTC Timer`: 60 saniyede bir periyodik kontrol

### ESP32-CAM Güç Tasarrufu

- **Varsayılan**: Tamamen kapalı (MOSFET OFF)
- **Aktif**: Sadece gerektiğinde açılır
- **Otomatik kapatma**: 30 saniye inaktivite sonrası

### Pil Ömrü Tahmini

| Durum               | Tüketim   | Süre/Gün    |
|---------------------|-----------|-------------|
| Deep Sleep          | ~40 µA    | Sürekli     |
| WiFi bağlantı       | ~150 mA   | <5 sn/olay  |
| CAM aktif + stream  | ~350 mA   | İstek bazlı |
| 2500 mAh pil, 5 olay/gün | — | ~30-45 gün |

---

## ESP32-S3 Kurulumu

### Gereksinimler

- PlatformIO CLI veya VS Code + PlatformIO eklentisi
- Python 3.8+

### Derleme ve Yükleme

```bash
cd esp32-s3
pio run --target upload
pio device monitor  # Seri monitör
```

### Bağımlılıklar (platformio.ini'den otomatik yüklenir)

- PubSubClient (MQTT)
- ArduinoJson
- WiFiManager
- NTPClient

---

## ESP32-CAM Kurulumu

### Flash Modu

ESP32-CAM'i flash moduna almak için:
1. GPIO0 pinini GND'ye bağlayın
2. Güç verin veya reset atın
3. Upload edin
4. GPIO0'ı serbest bırakın, reset atın

```bash
cd esp32-cam
pio run --target upload
```

### SD Kart Formatı

- FAT32 formatında MicroSD kart
- Maksimum 32GB önerilir
- `/photos` ve `/videos` klasörleri otomatik oluşturulur

---

## Android Kurulumu

### Gereksinimler

- Android Studio Hedgehog veya üstü
- JDK 17
- Android SDK API 29+
- Firebase projesi (push bildirimler için)

### Firebase Kurulumu

1. [Firebase Console](https://console.firebase.google.com) → Yeni proje
2. Android app ekle: `com.doorcam`
3. `google-services.json` indir → `android/app/` klasörüne koy
4. FCM token'ı cihaz ayarlarında kaydet

### Derleme

```bash
cd android
./gradlew assembleRelease
# APK: app/build/outputs/apk/release/app-release.apk
```

---

## REST API

Tüm endpoint'ler (login hariç) `Authorization: Bearer <token>` header'ı gerektirir.

### Kimlik Doğrulama

```http
POST /login
Content-Type: application/json

{"username": "admin", "password": "admin"}

→ {"token": "abc123...", "first_boot": true}
```

### Cihaz Durumu

```http
GET /status
Authorization: Bearer <token>

→ {
    "cam_powered": false,
    "recording": false,
    "battery_pct": 85,
    "battery_v": 3.92,
    "wifi_rssi": -62,
    "uptime_s": 3600,
    "timestamp": 1700000000,
    "motion_active": false
  }
```

### Pil Durumu

```http
GET /battery
→ {"percent": 85, "voltage": 3.92}
```

### Olaylar

```http
GET /events
→ [{"msg": "Motion detected", "ts": 1700000000}, ...]
```

### Dosya Listesi

```http
GET /files
→ {
    "photos": [{"name": "/photos/20241201_143022.jpg", "size": 45678}],
    "videos": [{"name": "/videos/20241201_143022.avi", "size": 2345678}],
    "sd_used_mb": 512,
    "sd_total_mb": 16384
  }
```

### Kayıt Kontrolü

```http
POST /record/start   → {"recording": true}
POST /record/stop    → {"recording": false}
POST /photo          → {"photo": "/photos/20241201_143022.jpg"}
```

### Canlı Yayın

```
http://<IP>:81/stream    (MJPEG, doğrudan browser veya Android WebView)
```

### Ayarlar

```http
GET  /settings
POST /settings
Content-Type: application/json

{
    "record_duration_s": 30,
    "motion_cooldown_ms": 10000,
    "cam_timeout_ms": 30000,
    "mqtt_host": "192.168.1.10",
    "mqtt_port": 1883,
    "jpeg_quality": 10,
    "notify_motion": true,
    "notify_doorbell": true,
    "notify_batt_low": true,
    "fcm_token": "...",
    "wa_phone": "+905XXXXXXXXX",
    "wa_api_key": "..."
}
```

### Şifre Değiştirme

```http
POST /password
Authorization: Bearer <token>

{"new_password": "yeniSifre123"}
```

---

## MQTT Dokümantasyonu

### Broker Bağlantısı

MQTT ayarları `/settings` API veya Android uygulaması üzerinden yapılır.

| Parametre | Varsayılan  |
|-----------|-------------|
| Port      | 1883        |
| Client ID | doorcam     |
| Will Topic| doorcam/state |
| Will Payload | offline |

### Topic Listesi

| Topic              | Yön     | Açıklama               |
|--------------------|---------|------------------------|
| `doorcam/state`    | Publish | `online` / `offline`   |
| `doorcam/motion`   | Publish | Hareket olayı          |
| `doorcam/doorbell` | Publish | Zil olayı              |
| `doorcam/battery`  | Publish | Pil durumu             |
| `doorcam/recording`| Publish | Kayıt durumu           |
| `doorcam/cmd`      | Subscribe | Komut alma            |

### Payload Örnekleri

**Hareket:**
```json
{"detected": true, "timestamp": 1700000000}
```

**Zil:**
```json
{"pressed": true, "timestamp": 1700000000}
```

**Pil:**
```json
{"percent": 85, "voltage": 3.92}
```

**Komut (doorcam/cmd'e gönder):**
```json
{"cmd": "record_start"}
{"cmd": "record_stop"}
{"cmd": "photo"}
{"cmd": "cam_on"}
{"cmd": "cam_off"}
```

---

## Home Assistant Entegrasyonu

ESP32-S3 açıldığında MQTT Discovery otomatik olarak aşağıdaki entity'leri oluşturur:

| Entity                              | Tip             | Topic                  |
|-------------------------------------|-----------------|------------------------|
| DoorCam Motion                      | binary_sensor   | doorcam/motion         |
| DoorCam Doorbell                    | binary_sensor   | doorcam/doorbell       |
| DoorCam Battery                     | sensor (%)      | doorcam/battery        |

**configuration.yaml (manuel alternatif):**

```yaml
mqtt:
  binary_sensor:
    - name: "DoorCam Motion"
      state_topic: "doorcam/motion"
      value_template: "{{ value_json.detected }}"
      device_class: motion
      availability_topic: "doorcam/state"

    - name: "DoorCam Doorbell"
      state_topic: "doorcam/doorbell"
      value_template: "{{ value_json.pressed }}"
      device_class: occupancy

  sensor:
    - name: "DoorCam Battery"
      state_topic: "doorcam/battery"
      value_template: "{{ value_json.percent }}"
      unit_of_measurement: "%"
      device_class: battery

camera:
  - platform: mjpeg
    name: DoorCam Live
    mjpeg_url: "http://192.168.1.XXX:81/stream"
    still_image_url: "http://192.168.1.XXX/photo"
```

**Automation örneği (zil bildirimi):**
```yaml
automation:
  - alias: "DoorCam Zil Bildirimi"
    trigger:
      platform: mqtt
      topic: doorcam/doorbell
    action:
      service: notify.mobile_app
      data:
        message: "Kapıda biri var!"
        title: "DoorCam"
```

---

## İlk Kurulum

### Adım 1: ESP32-CAM Yükle

```bash
cd esp32-cam && pio run --target upload
```

### Adım 2: ESP32-S3 Yükle

```bash
cd esp32-s3 && pio run --target upload
```

### Adım 3: WiFi Yapılandır

1. Telefon/bilgisayardan `DoorBellSetup` WiFi'ye bağlan (Şifre: `failsmakes`)
2. Tarayıcı otomatik açılır, ev WiFi bilgilerini gir
3. Cihaz yeniden başlar ve ev ağına bağlanır
4. IP adresi seri monitörde görünür

### Adım 4: Android Uygulama

1. APK derle veya Android Studio'dan yükle
2. Uygulamayı aç → Cihaz IP'sini gir
3. `admin` / `admin` ile giriş yap
4. **Şifre değiştirme ekranı otomatik açılır** — yeni şifre belirle

### Adım 5: MQTT (Opsiyonel)

Ayarlar → MQTT Host/Port gir → Kaydet

### Adım 6: Config Butonu Kullanımı

| Basış Süresi | İşlem                    |
|--------------|--------------------------|
| 5 saniye     | WiFi ayarlarını sil      |
| 30 saniye    | Fabrika ayarlarına dön   |

---

## WhatsApp Bildirimleri (CallMeBot)

1. [callmebot.com](https://www.callmebot.com/blog/free-api-whatsapp-messages/) adresine git
2. WhatsApp'tan `+34 644 57 91 99` numarasına `I allow callmebot to send me messages` mesajı gönder
3. API key'i al
4. Android uygulaması → Ayarlar → WhatsApp bölümüne gir

---

## Güvenlik Notları

- İlk girişte şifre mutlaka değiştirilmeli
- API token her boot'ta NVS'de saklanır
- `usesCleartextTraffic="true"` yerel ağda çalışmak için gereklidir
- Dış ağ erişimi için reverse proxy + HTTPS önerilir (nginx/Caddy)
- Üretim kullanımında `admin/admin` varsayılan credential mutlaka değiştirilmelidir
