# IoT — hợp đồng tích hợp backend Java

Backend Java nhận TEMPERATURE (°C), HUMIDITY (%) và LIGHT (lux). ID phòng/khay/thiết bị là số lấy từ API hoặc Web.

## MQTT hiện tại

Broker Compose: `<SERVER_IP>:1883`, topic telemetry `mushroom/telemetry/<tên-thiết-bị>`. Backend subscribe `mushroom/telemetry/#`.

```json
{"room_id":1,"sensor_type":"LIGHT","value":250,"unit":"lux","message_id":"esp32-boot1-001"}
```

Hoặc gửi nhiều chỉ số trong một bản tin:

```json
{"room_id":1,"message_id":"esp32-boot1-002","readings":[{"sensor_type":"TEMPERATURE","value":26.5,"unit":"°C"},{"sensor_type":"HUMIDITY","value":90,"unit":"%"}]}
```

`message_id` cần duy nhất cho mỗi mẫu mới; dùng lại ID khi gửi lại chính mẫu đó. Với `readings`, backend thêm hậu tố loại chỉ số vào ID. Chỉ gửi số đo thật; cảm biến ánh sáng cần driver/hiệu chuẩn theo phần cứng.

Điều khiển: subscribe `mushroom/devices/{deviceId}/commands`, thực hiện lệnh, publish ACK vào `mushroom/devices/{deviceId}/ack` với cùng `command_id`. Backend chờ tối đa 10 giây. Broker Compose cho anonymous để thử trong LAN; backend chưa cấu hình thông tin xác thực/TLS MQTT.

## REST hiện tại

`POST http://<SERVER_IP>:5001/api/sensors`, header `Authorization: Bearer <JWT-của-ADMIN-hoặc-OPERATOR>`, JSON một mẫu như ví dụ đầu. Không dùng `x-device-key`; JWT hết hạn cần đăng nhập lại. Không đưa mật khẩu/tokens thật vào Git.

## Tình trạng sketch đi kèm

`esp32/mushroom_sensor.ino` là mẫu HTTP từ backend UUID/Node.js cũ: DHT22 GPIO 4, chu kỳ 5 giây, URL port 5000 `/api/sensors/ingest`, header `x-device-key`, payload `deviceCode/trayCode/temperature/humidity`. **Sketch này chưa tương thích trực tiếp backend Java**; đổi URL đơn thuần không đủ, cần đổi header/payload hoặc triển khai MQTT theo hợp đồng trên.

Sketch chưa có LIGHT, MQTT, xử lý lệnh hoặc ACK. Chưa có kiểm thử biên dịch Arduino/phần cứng trong bộ test Java/Flutter. Thư viện hiện dùng: WiFi, HTTPClient, ArduinoJson, DHT. Chọn board ESP32 và cấu hình Wi-Fi riêng khi tích hợp.
