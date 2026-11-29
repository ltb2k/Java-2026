# Architecture
Mobile/Web clients -> REST API (Spring Boot, `backend-java/`) -> PostgreSQL.
ESP32 sensors -> Mosquitto (MQTT) -> Spring Boot -> PostgreSQL -> Web dashboard.
Camera stream is represented by camera records; a real RTSP/WebRTC/HLS gateway must be deployed for live video.

The [Internet data reference](../internet-data.md) describes the legacy weather and media adapters. The current Docker stack runs PostgreSQL, Mosquitto, Spring Boot and the React Web app from the [root Compose file](../../docker-compose.yml).
