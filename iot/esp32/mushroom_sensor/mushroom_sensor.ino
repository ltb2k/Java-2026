#include <WiFi.h>
#include <WiFiClientSecure.h>
#include <ArduinoMqttClient.h>
#include <ArduinoJson.h>
#include <DHT.h>
#include <Wire.h>
#include <LiquidCrystal_I2C.h>
#include <Preferences.h>
#include <time.h>
#include <math.h>
#include "config.h"

#ifndef TEMPERATURE_DEVICE_ID
#define TEMPERATURE_DEVICE_ID SENSOR_DEVICE_ID
#endif
#ifndef LIGHT_DEVICE_ID
#define LIGHT_DEVICE_ID SENSOR_DEVICE_ID
#endif

static_assert(SENSOR_DEVICE_ID > 0 && FAN_DEVICE_ID > 0 && SENSOR_DEVICE_ID != FAN_DEVICE_ID, "Use two distinct registered device IDs");
static_assert(TEMPERATURE_DEVICE_ID > 0 && LIGHT_DEVICE_ID > 0 && TEMPERATURE_DEVICE_ID != FAN_DEVICE_ID && LIGHT_DEVICE_ID != FAN_DEVICE_ID, "Sensor IDs must not be the FAN ID");
static_assert(HUM_DRY_ADC != HUM_WET_ADC && LIGHT_DARK_ADC != LIGHT_BRIGHT_ADC, "Calibration endpoints must differ");
static_assert(SENSOR_INTERVAL_MS >= 2000, "DHT22 needs at least two seconds between samples");

// Only the actual demo's sensors are used: no synthetic measurements.
DHT dht(DHT_PIN, DHT22);
LiquidCrystal_I2C lcd(LCD_ADDRESS, 16, 2);
#if MQTT_USE_TLS
WiFiClientSecure network;
#else
WiFiClient network;
#endif
MqttClient mqtt(network);
Preferences prefs;
bool fanOn = false, autoEnabled = false, overrideActive = false;
float temperature = NAN, humidity = NAN, lightPercent = NAN;
float temperatureOn = NAN, temperatureOff = NAN;
uint32_t lastTemperature = 0, overrideStarted = 0, sampleAt = 0, heartbeatAt = 0;
uint32_t telemetryAt = 0, reconnectAt = 0, sequence = 0;
uint32_t lastCommandSequence = 0;
String bootId, queuedCommand, lastCommandId, lastAck;
const int sensorIds[] = { TEMPERATURE_DEVICE_ID, SENSOR_DEVICE_ID, LIGHT_DEVICE_ID };
String pendingTelemetry[3];
uint32_t pendingAt[3] = {};
bool queuedRetained = false;
String topic(int id, const char* suffix) { return "mushroom/devices/" + String(id) + "/" + suffix; }

void setFan(bool on) {
  fanOn = on;
  digitalWrite(RELAY_FAN_PIN, (on == bool(RELAY_ACTIVE_LOW)) ? LOW : HIGH);
}

bool publishJson(const String& destination, const String& payload) {
  if (!mqtt.connected()) return false;
  if (!mqtt.beginMessage(destination, (unsigned long)payload.length(), false, 1)) return false;
  mqtt.print(payload);
  return mqtt.endMessage() == 1;
}

float relativePercent(int raw, int low, int high) {
  if (low == high) return NAN;
  return constrain(100.0f * (raw - low) / (high - low), 0.0f, 100.0f);
}

int readAdc(int pin) {
  long sum = 0;
  for (int i = 0; i < 10; ++i) { sum += analogRead(pin); delay(2); }
  return sum / 10;
}

void heartbeat() {
  JsonDocument doc;
  String payload;
  for (int i = 0; i < 3; ++i) {
    bool duplicate = false;
    for (int j = 0; j < i; ++j) if (sensorIds[j] == sensorIds[i]) duplicate = true;
    if (duplicate) continue;
    bool ok = true;
    if (sensorIds[i] == TEMPERATURE_DEVICE_ID) ok &= isfinite(temperature);
    if (sensorIds[i] == SENSOR_DEVICE_ID) ok &= isfinite(humidity);
    if (sensorIds[i] == LIGHT_DEVICE_ID) ok &= isfinite(lightPercent);
    doc.clear(); doc["device_id"] = sensorIds[i]; doc["online"] = true; doc["sensor_ok"] = ok;
    payload = ""; serializeJson(doc, payload);
    publishJson(topic(sensorIds[i], "state"), payload);
  }
  doc.clear();
  doc["device_id"] = FAN_DEVICE_ID; doc["online"] = true;
  doc["is_on"] = fanOn; doc["auto_enabled"] = autoEnabled;
  doc["manual_override"] = overrideActive;
  if (isfinite(temperatureOn) && isfinite(temperatureOff)) {
    doc["temperature_on"] = temperatureOn; doc["temperature_off"] = temperatureOff;
  }
  payload = ""; serializeJson(doc, payload);
  publishJson(topic(FAN_DEVICE_ID, "state"), payload);
}

void acknowledge(const String& id, bool success, const char* message) {
  JsonDocument ack;
  ack["device_id"] = FAN_DEVICE_ID; ack["command_id"] = id;
  ack["status"] = success ? "ACKED" : "FAILED";
  ack["is_on"] = fanOn; ack["auto_enabled"] = autoEnabled;
  ack["message"] = message;
  lastCommandId = id; lastAck = ""; serializeJson(ack, lastAck);
  prefs.putString("last-id", id);
  publishJson(topic(FAN_DEVICE_ID, "ack"), lastAck);
  heartbeat();
}

void processCommand() {
  if (queuedCommand.isEmpty()) return;
  String body = queuedCommand; queuedCommand = "";
  bool retained = queuedRetained;
  JsonDocument doc;
  if (deserializeJson(doc, body)) return;
  String id = doc["command_id"] | "";
  if (id.isEmpty() || id.length() > 64) return;
  if (id == lastCommandId) {
    if (!lastAck.isEmpty()) publishJson(topic(FAN_DEVICE_ID, "ack"), lastAck);
    else acknowledge(id, false, "Device rebooted; issue a new command_id");
    return;
  }
  // DB command IDs increase monotonically. Persist the floor before executing:
  // ON A -> OFF B -> redelivered A must never turn the fan back on.
  if (!doc["command_seq"].is<uint32_t>() || doc["command_seq"].as<uint32_t>() == 0) {
    acknowledge(id, false, "Missing command sequence"); return;
  }
  uint32_t commandSequence = doc["command_seq"].as<uint32_t>();
  if (commandSequence <= lastCommandSequence) {
    acknowledge(id, false, "Superseded command; issue a new command"); return;
  }
  lastCommandSequence = commandSequence;
  prefs.putUInt("last-seq", lastCommandSequence);
  time_t now = time(nullptr);
  long long expires = doc["expires_at"] | 0LL;
  if (retained || now < 1700000000 || expires < now || expires > now + 15) {
    acknowledge(id, false, "Retained/expired command or clock not synchronized"); return;
  }
  String action = doc["action"] | "";
  bool temperatureFresh = isfinite(temperature) && lastTemperature != 0 && millis() - lastTemperature <= 10000UL;
  if (action == "TURN_ON" || action == "TURN_OFF") {
    if (action == "TURN_ON" && !temperatureFresh) {
      acknowledge(id, false, "Temperature sensor unavailable; check DHT22 wiring"); return;
    }
    overrideActive = true; overrideStarted = millis();
    setFan(action == "TURN_ON");
    acknowledge(id, true, "GPIO applied; manual override 5 minutes");
  } else if (action == "CONFIG") {
    JsonObject p = doc["payload"].as<JsonObject>();
    float on = p["temperature_on"] | NAN, off = p["temperature_off"] | NAN;
    if (!p["auto_enabled"].is<bool>() || !isfinite(on) || !isfinite(off) || off >= on || off < -40 || on > 80) {
      acknowledge(id, false, "Invalid thermostat thresholds"); return;
    }
    if (p["auto_enabled"].as<bool>() && !temperatureFresh) {
      acknowledge(id, false, "Cannot enable AUTO without fresh temperature"); return;
    }
    autoEnabled = p["auto_enabled"].as<bool>(); temperatureOn = on; temperatureOff = off;
    overrideActive = false;
    prefs.putBool("auto", autoEnabled); prefs.putFloat("temp-on", on); prefs.putFloat("temp-off", off);
    if (!autoEnabled) setFan(false);
    thermostat();
    acknowledge(id, true, "Thermostat configuration stored");
  } else acknowledge(id, false, "Unsupported action");
}

void receiveCommand(int size) {
  // Defer publishing/IO until after mqtt.poll(): callback must not re-enter MQTT parser.
  String body;
  while (mqtt.available()) { char c = mqtt.read(); if (body.length() < 1024) body += c; }
  if (size > 1024 || !queuedCommand.isEmpty() || mqtt.messageTopic() != topic(FAN_DEVICE_ID, "commands")) return;
  queuedRetained = mqtt.messageRetain(); queuedCommand = body;
}

void sampleSensors() {
  float current = dht.readTemperature();
  temperature = current;
  if (isfinite(current)) lastTemperature = millis();
#if HUMIDITY_FROM_PROBE
  humidity = relativePercent(readAdc(HUMIDITY_PIN), HUM_DRY_ADC, HUM_WET_ADC);
#else
  humidity = dht.readHumidity();
#endif
  lightPercent = relativePercent(readAdc(LIGHT_PIN), LIGHT_DARK_ADC, LIGHT_BRIGHT_ADC);
  Serial.printf("T=%.1f C | H=%.1f %% | Light=%.1f %% relative | Fan=%s | MQTT=%s\n",
      temperature, humidity, lightPercent, fanOn ? "ON" : "OFF", mqtt.connected() ? "online" : "offline");
}

void thermostat() {
  if (!mqtt.connected() || lastTemperature == 0 || millis() - lastTemperature > 10000UL) {
    setFan(false); overrideActive = false; return;
  }
  if (overrideActive && millis() - overrideStarted >= MANUAL_OVERRIDE_MS) {
    overrideActive = false;
    if (!autoEnabled) setFan(false);
  }
  if (!autoEnabled || overrideActive || !isfinite(temperature)) return;
  if (temperature >= temperatureOn) setFan(true);
  else if (temperature <= temperatureOff) setFan(false);
}

void prepareTelemetry() {
  String messageId = bootId + "-" + String(++sequence);
  for (int i = 0; i < 3; ++i) {
    bool duplicate = false;
    for (int j = 0; j < i; ++j) if (sensorIds[j] == sensorIds[i]) duplicate = true;
    if (duplicate || !pendingTelemetry[i].isEmpty()) continue;
    JsonDocument doc;
    doc["device_id"] = sensorIds[i]; doc["message_id"] = messageId;
    JsonArray readings = doc["readings"].to<JsonArray>();
    auto add = [&](const char* metric, float value, const char* unit, const char* source) {
      if (!isfinite(value)) return;
      JsonObject r = readings.add<JsonObject>();
      r["sensor_type"] = metric; r["value"] = roundf(value * 10) / 10;
      r["unit"] = unit; r["source"] = source;
    };
    if (sensorIds[i] == TEMPERATURE_DEVICE_ID) add("TEMPERATURE", temperature, "°C", "DHT22");
    if (sensorIds[i] == SENSOR_DEVICE_ID) add("HUMIDITY", humidity, "%", HUMIDITY_FROM_PROBE ? "SUBSTRATE_PROBE" : "DHT22");
    if (sensorIds[i] == LIGHT_DEVICE_ID) add("LIGHT", lightPercent, "%", "LDR_RELATIVE");
    if (readings.size()) { serializeJson(doc, pendingTelemetry[i]); pendingAt[i] = millis(); }
  }
}

void updateLcd() {
#if LCD_ENABLED
  char row[17];
  if (isfinite(temperature)) snprintf(row, sizeof(row), "H:%3.0f%% T:%4.1fC", humidity, temperature);
  else snprintf(row, sizeof(row), "H:%3.0f%% T:Err  ", humidity);
  lcd.setCursor(0, 0); lcd.print("                "); lcd.setCursor(0, 0); lcd.print(row);
  snprintf(row, sizeof(row), "L:%3.0f%% F:%s %c", lightPercent, fanOn ? "ON " : "OFF", autoEnabled ? 'A' : 'M');
  lcd.setCursor(0, 1); lcd.print("                "); lcd.setCursor(0, 1); lcd.print(row);
#endif
}

void setup() {
  Serial.begin(115200);
  digitalWrite(RELAY_FAN_PIN, RELAY_ACTIVE_LOW ? HIGH : LOW);
  pinMode(RELAY_FAN_PIN, OUTPUT); setFan(false);
  dht.begin(); analogReadResolution(12);
  Wire.begin(I2C_SDA, I2C_SCL);
#if LCD_ENABLED
  lcd.init(); lcd.backlight();
#endif
  prefs.begin("mushroom", false);
  if (prefs.getInt("fan-id", 0) != FAN_DEVICE_ID) {
    prefs.clear(); prefs.putInt("fan-id", FAN_DEVICE_ID);
  }
  autoEnabled = prefs.getBool("auto", false);
  temperatureOn = prefs.getFloat("temp-on", NAN); temperatureOff = prefs.getFloat("temp-off", NAN);
  if (!isfinite(temperatureOn) || !isfinite(temperatureOff) || temperatureOff >= temperatureOn) autoEnabled = false;
  lastCommandId = prefs.getString("last-id", "");
  lastCommandSequence = prefs.getUInt("last-seq", 0);
  bootId = String((uint32_t)(ESP.getEfuseMac() >> 32), HEX) + String(esp_random(), HEX);
  WiFi.mode(WIFI_STA); WiFi.begin(WIFI_SSID, WIFI_PASSWORD);
  configTime(0, 0, NTP_SERVER);
#if MQTT_USE_TLS
  network.setCACert(MQTT_CA_CERT); // No insecure TLS fallback.
#endif
  mqtt.setId("esp32-" + String(SENSOR_DEVICE_ID) + "-" + bootId);
  mqtt.setUsernamePassword(MQTT_USERNAME, MQTT_PASSWORD);
  mqtt.setKeepAliveInterval(15000); mqtt.setConnectionTimeout(2000);
  mqtt.onMessage(receiveCommand);
}

void loop() {
  uint32_t now = millis();
  if (now - sampleAt >= SENSOR_INTERVAL_MS) { sampleAt = now; sampleSensors(); updateLcd(); }
  if (!mqtt.connected() && now - reconnectAt >= 5000UL) {
    reconnectAt = now;
    if (WiFi.status() != WL_CONNECTED) WiFi.reconnect();
    else if (mqtt.connect(MQTT_HOST, MQTT_PORT)) {
      mqtt.subscribe(topic(FAN_DEVICE_ID, "commands"), 1);
      heartbeat(); heartbeatAt = millis();
    }
  }
  if (mqtt.connected()) mqtt.poll();
  processCommand();
  bool before = fanOn; thermostat();
  if (before != fanOn && mqtt.connected()) heartbeat();
  if (millis() - heartbeatAt >= HEARTBEAT_INTERVAL_MS) { heartbeatAt = millis(); heartbeat(); }
  if (millis() - telemetryAt >= TELEMETRY_INTERVAL_MS) {
    telemetryAt = millis(); prepareTelemetry();
  }
  for (int i = 0; i < 3; ++i) if (!pendingTelemetry[i].isEmpty()) {
    if (millis() - pendingAt[i] > 90000UL) pendingTelemetry[i] = "";
    else if (mqtt.connected() && publishJson("mushroom/telemetry/" + String(sensorIds[i]), pendingTelemetry[i])) pendingTelemetry[i] = "";
  }
  delay(5);
}
