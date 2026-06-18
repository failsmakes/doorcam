/**
 * DoorCam – ESP32-CAM Firmware
 * Camera, Streaming, Recording, SD Card Management
 */

#include <Arduino.h>
#include "esp_camera.h"
#include <SD_MMC.h>
#include <FS.h>
#include <ArduinoJson.h>
#include <WiFi.h>
#include <WebServer.h>
#include "time.h"

// ─── PIN MAP (AI-THINKER ESP32-CAM) ──────────────────────────────
#define CAM_PIN_PWDN    32
#define CAM_PIN_RESET   -1
#define CAM_PIN_XCLK     0
#define CAM_PIN_SIOD    26
#define CAM_PIN_SIOC    27
#define CAM_PIN_D7      35
#define CAM_PIN_D6      34
#define CAM_PIN_D5      39
#define CAM_PIN_D4      38
#define CAM_PIN_D3      37
#define CAM_PIN_D2      36
#define CAM_PIN_D1      21
#define CAM_PIN_D0       5
#define CAM_PIN_VSYNC   25
#define CAM_PIN_HREF    23
#define CAM_PIN_PCLK    22

// ─── CONFIG ───────────────────────────────────────────────────────
#define STREAM_PORT     81
#define FILE_PORT       82
#define UART_BAUD       115200
#define PHOTO_DIR       "/photos"
#define VIDEO_DIR       "/videos"
#define AVI_HEADER_SIZE 240
#define FRAME_INTERVAL_MS 66   // ~15 FPS

// ─── GLOBALS ──────────────────────────────────────────────────────
WebServer streamServer(STREAM_PORT);
WebServer fileServer(FILE_PORT);
static bool   recording    = false;
static File   aviFile;
static uint32_t frameCount = 0;
static uint32_t recStartMs = 0;
static char   currentAviPath[64] = "";
static uint8_t jpegQuality = 10;

// ─── CAMERA INIT ──────────────────────────────────────────────────
bool initCamera() {
    camera_config_t config = {};
    config.ledc_channel = LEDC_CHANNEL_0;
    config.ledc_timer   = LEDC_TIMER_0;
    config.pin_d0       = CAM_PIN_D0;
    config.pin_d1       = CAM_PIN_D1;
    config.pin_d2       = CAM_PIN_D2;
    config.pin_d3       = CAM_PIN_D3;
    config.pin_d4       = CAM_PIN_D4;
    config.pin_d5       = CAM_PIN_D5;
    config.pin_d6       = CAM_PIN_D6;
    config.pin_d7       = CAM_PIN_D7;
    config.pin_xclk     = CAM_PIN_XCLK;
    config.pin_pclk     = CAM_PIN_PCLK;
    config.pin_vsync    = CAM_PIN_VSYNC;
    config.pin_href     = CAM_PIN_HREF;
    config.pin_sscb_sda = CAM_PIN_SIOD;
    config.pin_sscb_scl = CAM_PIN_SIOC;
    config.pin_pwdn     = CAM_PIN_PWDN;
    config.pin_reset    = CAM_PIN_RESET;
    config.xclk_freq_hz = 20000000;
    config.pixel_format = PIXFORMAT_JPEG;
    config.frame_size   = FRAMESIZE_VGA;    // 640x480
    config.jpeg_quality = jpegQuality;
    config.fb_count     = 2;
    config.grab_mode    = CAMERA_GRAB_WHEN_EMPTY;

    if (psramFound()) {
        config.fb_count     = 2;
        config.fb_location  = CAMERA_FB_IN_PSRAM;
    }

    esp_err_t err = esp_camera_init(&config);
    if (err != ESP_OK) {
        Serial.printf("[CAM] Init failed: 0x%x\n", err);
        return false;
    }
    sensor_t* s = esp_camera_sensor_get();
    s->set_quality(s, jpegQuality);
    Serial.println("[CAM] Camera initialized");
    return true;
}

// ─── SD CARD ──────────────────────────────────────────────────────
bool initSD() {
    if (!SD_MMC.begin("/sdcard", true)) {
        Serial.println("[SD] Mount failed");
        return false;
    }
    if (SD_MMC.cardType() == CARD_NONE) {
        Serial.println("[SD] No card");
        return false;
    }
    if (!SD_MMC.exists(PHOTO_DIR)) SD_MMC.mkdir(PHOTO_DIR);
    if (!SD_MMC.exists(VIDEO_DIR)) SD_MMC.mkdir(VIDEO_DIR);
    Serial.printf("[SD] Ready – %llu MB free\n",
        (SD_MMC.totalBytes() - SD_MMC.usedBytes()) / (1024 * 1024));
    return true;
}

// ─── TIMESTAMP FILENAME ───────────────────────────────────────────
String timestampFilename(const char* dir, const char* ext) {
    struct tm tm;
    if (!getLocalTime(&tm)) return String(dir) + "/notime" + ext;
    char buf[64];
    snprintf(buf, sizeof(buf), "%s/%04d%02d%02d_%02d%02d%02d%s",
        dir, tm.tm_year+1900, tm.tm_mon+1, tm.tm_mday,
        tm.tm_hour, tm.tm_min, tm.tm_sec, ext);
    return String(buf);
}

// ─── AVI RECORDING ───────────────────────────────────────────────
/*
 * Minimal AVI/MJPEG container:
 * We write a fixed-size RIFF header, append JFIF frames as
 * 00dc chunks, then patch the header sizes on stop.
 */
static uint8_t aviHeader[AVI_HEADER_SIZE];

void buildAviHeader(uint32_t totalFrames, uint32_t totalSize,
                    uint16_t w, uint16_t h, uint32_t fps) {
    memset(aviHeader, 0, AVI_HEADER_SIZE);
    uint8_t* p = aviHeader;
    auto write4cc = [&](const char* s) { memcpy(p, s, 4); p += 4; };
    auto write32  = [&](uint32_t v)   { memcpy(p, &v, 4); p += 4; };
    auto write16  = [&](uint16_t v)   { memcpy(p, &v, 2); p += 2; };

    write4cc("RIFF");
    write32(totalSize - 8);
    write4cc("AVI ");
    write4cc("LIST");
    write32(192);
    write4cc("hdrl");
    write4cc("avih");
    write32(56);
    write32(1000000 / fps);   // microsec per frame
    write32(0);               // max bytes per sec
    write32(0);               // padding
    write32(0x10);            // flags (AVIF_HASINDEX)
    write32(totalFrames);
    write32(0);               // initial frames
    write32(1);               // streams
    write32(0);               // suggested buffer
    write32(w);
    write32(h);
    write32(0); write32(0); write32(0); write32(0); // reserved
    write4cc("LIST");
    write32(116);
    write4cc("strl");
    write4cc("strh");
    write32(56);
    write4cc("vids");
    write4cc("MJPG");
    write32(0); write32(0);
    write32(1);               // scale
    write32(fps);             // rate
    write32(0); write32(totalFrames);
    write32(0); write32(-1); write32(0);
    write16(w); write16(h);
    write4cc("strf");
    write32(40);
    write32(40); write32(w); write32(h);
    write16(1); write16(24);
    write4cc("MJPG");
    write32(w * h * 3);
    write32(0); write32(0); write32(0); write32(0);
    write4cc("LIST");
    write32(totalSize - AVI_HEADER_SIZE - 8);
    write4cc("movi");
}

bool startRecording() {
    if (recording) return true;
    String path = timestampFilename(VIDEO_DIR, ".avi");
    path.toCharArray(currentAviPath, sizeof(currentAviPath));
    aviFile = SD_MMC.open(path, FILE_WRITE);
    if (!aviFile) { Serial.println("[REC] Cannot open file"); return false; }
    // Write placeholder header
    buildAviHeader(0, AVI_HEADER_SIZE + 8, 640, 480, 15);
    aviFile.write(aviHeader, AVI_HEADER_SIZE);
    frameCount = 0;
    recStartMs = millis();
    recording  = true;
    Serial.printf("[REC] Started: %s\n", currentAviPath);
    Serial.println("{\"status\":\"recording_started\"}");
    return true;
}

void writeFrame(const uint8_t* data, size_t len) {
    if (!recording || !aviFile) return;
    // 00dc chunk
    uint8_t chunk[8];
    memcpy(chunk, "00dc", 4);
    uint32_t l = len;
    memcpy(chunk + 4, &l, 4);
    aviFile.write(chunk, 8);
    aviFile.write(data, len);
    if (len & 1) aviFile.write((uint8_t)0); // pad odd
    frameCount++;
}

void stopRecording() {
    if (!recording) return;
    recording = false;
    uint32_t totalSize = aviFile.size();
    aviFile.seek(0);
    buildAviHeader(frameCount, totalSize, 640, 480, 15);
    aviFile.write(aviHeader, AVI_HEADER_SIZE);
    aviFile.close();
    Serial.printf("[REC] Stopped: %u frames, %u bytes\n", frameCount, totalSize);
    Serial.println("{\"status\":\"recording_stopped\"}");
}

// ─── PHOTO CAPTURE ────────────────────────────────────────────────
String capturePhoto() {
    camera_fb_t* fb = esp_camera_fb_get();
    if (!fb) { Serial.println("[PHOTO] Capture failed"); return ""; }
    String path = timestampFilename(PHOTO_DIR, ".jpg");
    File f = SD_MMC.open(path, FILE_WRITE);
    if (f) { f.write(fb->buf, fb->len); f.close(); }
    esp_camera_fb_return(fb);
    Serial.printf("[PHOTO] Saved: %s\n", path.c_str());
    return path;
}

// ─── MJPEG STREAM ────────────────────────────────────────────────
void handleStream() {
    WiFiClient client = streamServer.client();
    String boundary = "frame";
    String response =
        "HTTP/1.1 200 OK\r\n"
        "Content-Type: multipart/x-mixed-replace; boundary=" + boundary + "\r\n\r\n";
    client.print(response);

    uint32_t lastFrameMs = 0;
    while (client.connected()) {
        uint32_t now = millis();
        if (now - lastFrameMs < FRAME_INTERVAL_MS) { delay(5); continue; }
        lastFrameMs = now;
        camera_fb_t* fb = esp_camera_fb_get();
        if (!fb) continue;
        client.printf("--%s\r\nContent-Type: image/jpeg\r\nContent-Length: %u\r\n\r\n",
            boundary.c_str(), fb->len);
        client.write(fb->buf, fb->len);
        client.print("\r\n");
        if (recording) writeFrame(fb->buf, fb->len);
        esp_camera_fb_return(fb);
    }
}

// ─── FILE SERVER ──────────────────────────────────────────────────
void listFiles(const char* dir, JsonArray& arr) {
    File root = SD_MMC.open(dir);
    File file = root.openNextFile();
    while (file) {
        JsonObject o = arr.createNestedObject();
        o["name"] = String(file.name());
        o["size"] = file.size();
        file = root.openNextFile();
    }
}

void handleFileList() {
    StaticJsonDocument<4096> doc;
    JsonObject root = doc.to<JsonObject>();
    JsonArray photos = root.createNestedArray("photos");
    JsonArray videos = root.createNestedArray("videos");
    listFiles(PHOTO_DIR, photos);
    listFiles(VIDEO_DIR, videos);
    uint64_t used  = SD_MMC.usedBytes();
    uint64_t total = SD_MMC.totalBytes();
    root["sd_used_mb"]  = used  / (1024*1024);
    root["sd_total_mb"] = total / (1024*1024);
    String out; serializeJson(doc, out);
    fileServer.send(200, "application/json", out);
}

void handleFileDownload() {
    String path = fileServer.arg("path");
    if (!path.length() || (!path.startsWith("/photos/") && !path.startsWith("/videos/"))) {
        fileServer.send(403); return;
    }
    if (!SD_MMC.exists(path)) { fileServer.send(404); return; }
    File f = SD_MMC.open(path, FILE_READ);
    fileServer.streamFile(f, path.endsWith(".jpg") ? "image/jpeg" : "video/avi");
    f.close();
}

void handleFileDelete() {
    String path = fileServer.arg("path");
    if (!path.length()) { fileServer.send(400); return; }
    SD_MMC.remove(path);
    fileServer.send(200, "application/json", "{\"ok\":true}");
}

// ─── UART COMMAND HANDLER ────────────────────────────────────────
void handleUARTCommand(const String& json) {
    StaticJsonDocument<256> doc;
    if (deserializeJson(doc, json) != DeserializationError::Ok) return;
    String cmd = doc["cmd"] | "";
    Serial.printf("[CMD] %s\n", cmd.c_str());

    if (cmd == "start_record") {
        startRecording();
    } else if (cmd == "stop_record") {
        stopRecording();
    } else if (cmd == "capture_photo") {
        String path = capturePhoto();
        Serial.printf("{\"photo\":\"%s\"}\n", path.c_str());
    } else if (cmd == "get_file_list") {
        StaticJsonDocument<4096> d;
        JsonObject root = d.to<JsonObject>();
        JsonArray ph = root.createNestedArray("photos");
        JsonArray vi = root.createNestedArray("videos");
        listFiles(PHOTO_DIR, ph);
        listFiles(VIDEO_DIR, vi);
        String out; serializeJson(d, out);
        Serial.println(out);
    } else if (cmd == "set_quality") {
        jpegQuality = doc["quality"] | 10;
        sensor_t* s = esp_camera_sensor_get();
        if (s) s->set_quality(s, jpegQuality);
    }
}

// ─── SETUP ───────────────────────────────────────────────────────
void setup() {
    Serial.begin(UART_BAUD);
    Serial.println("[DoorCam-CAM] Booting...");

    if (!initCamera()) while(1) delay(1000);
    if (!initSD())     Serial.println("[SD] Continuing without SD");

    // NTP (use IP from parent device's WiFi)
    configTime(0, 0, "pool.ntp.org");

    // Stream server
    streamServer.on("/stream", HTTP_GET, handleStream);
    streamServer.begin();
    Serial.printf("[STREAM] Server on port %d\n", STREAM_PORT);

    // File server
    fileServer.on("/files",  HTTP_GET,    handleFileList);
    fileServer.on("/file",   HTTP_GET,    handleFileDownload);
    fileServer.on("/file",   HTTP_DELETE, handleFileDelete);
    fileServer.begin();
    Serial.printf("[FILES] Server on port %d\n", FILE_PORT);

    // Signal ready
    Serial.println("{\"status\":\"ready\"}");
}

// ─── LOOP ────────────────────────────────────────────────────────
void loop() {
    streamServer.handleClient();
    fileServer.handleClient();

    // UART commands from ESP32-S3
    if (Serial.available()) {
        String line = Serial.readStringUntil('\n');
        line.trim();
        if (line.length()) handleUARTCommand(line);
    }

    delay(5);
}
