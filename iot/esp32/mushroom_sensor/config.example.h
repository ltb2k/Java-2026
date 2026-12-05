#pragma once
// Copy to config.h locally; never commit Wi-Fi/MQTT credentials.
#define WIFI_SSID "YOUR_WIFI"
#define WIFI_PASSWORD "YOUR_PASSWORD"
#define MQTT_HOST "192.168.1.100"
#define MQTT_PORT 1883
#define MQTT_USERNAME ""
#define MQTT_PASSWORD ""
#define MQTT_USE_TLS 0
// For TLS: broker hostname must match the certificate; paste the public CA here.
static const char MQTT_CA_CERT[] = R"PEM(
-----BEGIN CERTIFICATE-----
PASTE_YOUR_PUBLIC_CA_CERTIFICATE
-----END CERTIFICATE-----
)PEM";
#define NTP_SERVER "pool.ntp.org"

// Create SENSOR and FAN in Web, same room. Replace these IDs before uploading.
#define SENSOR_DEVICE_ID 1
#define FAN_DEVICE_ID 2
// Optional separate registrations; default preserves one SENSOR for all metrics.
#define TEMPERATURE_DEVICE_ID SENSOR_DEVICE_ID
#define LIGHT_DEVICE_ID SENSOR_DEVICE_ID

// Pins from the user's actual demo (classic ESP32, not ESP32-C3/S3).
#define DHT_PIN 4
#define HUMIDITY_PIN 34
#define LIGHT_PIN 35
#define RELAY_FAN_PIN 26
#define RELAY_ACTIVE_LOW 1
#define I2C_SDA 21
#define I2C_SCL 22
#define LCD_ADDRESS 0x27
#define LCD_ENABLED 1

// 1 = substrate probe on GPIO34 (the existing demo), 0 = air humidity from DHT22.
#define HUMIDITY_FROM_PROBE 1
// Initial values from the original sketch: measure dry/wet again for this probe.
#define HUM_DRY_ADC 0
#define HUM_WET_ADC 3200
#define LIGHT_DARK_ADC 4095
#define LIGHT_BRIGHT_ADC 0
// LDR returns relative 0..100 %, never uncalibrated lux.
#define TELEMETRY_INTERVAL_MS 30000UL
#define HEARTBEAT_INTERVAL_MS 15000UL
#define SENSOR_INTERVAL_MS 2500UL
#define MANUAL_OVERRIDE_MS 300000UL
