# IoT ESP32 ↔ Java ↔ Web

Dùng bộ demo thực tế: DHT22 GPIO4, đầu dò độ ẩm giá thể GPIO34, quang trở GPIO35, relay quạt GPIO26 và LCD I²C. Không dùng CO₂. LDR gửi **% sáng tương đối**, không giả lux. [Đấu nối và hiệu chuẩn](#đấu-nối-nguồn-và-hiệu-chuẩn) · [Hợp đồng trao đổi](#hợp-đồng-trao-đổi-dữ-liệu).

## Tình trạng được ghi nhận

[Báo cáo phần mềm ngày 04/12/2026](../reports/iot-validation-2026-12-04.json) ghi nhận firmware compile và tích hợp MQTT/Java/PostgreSQL/WebSocket với số đo thử. [Báo cáo bộ thật cùng ngày](../reports/iot-demo-connection-2026-12-04.json) ghi nhận firmware đã nạp, độ ẩm giá thể và ánh sáng thật tới database/Web; DHT22 còn trả NaN, quạt vật lý/AUTO và LCD chưa được kiểm chứng đầy đủ. Đây là kết quả lịch sử, không phải trạng thái kết nối hiện tại.

## Backend và thiết bị

Database Java đang có dữ liệu cần chạy [migration IoT](../database/migrations/20261204_iot_integration.sql) trước backend mới. Không xóa volume. Unique index từ chối nếu message_id trùng: rà soát dữ liệu trùng trước, không tự xóa. Database mới dùng schema.sql mới.

Build/chạy stack và chuẩn bị database theo [README tổng](../README.md#chay-docker). Broker LAN ở `<IP-máy-chạy-Docker>:1883`; ESP32 cùng mạng, cho phép cổng 1883 trên firewall mạng riêng. localhost trên ESP32 không phải máy chạy Java.

Web → Thiết bị: tạo/kiểm tra hai bản ghi cùng phòng, loại SENSOR (nhận số đo) và FAN (quạt). Ghi hai ID thật, không giả định ID seed. Seed hiện có ESP32/MIST/FAN/LED nhưng chưa có SENSOR; bản ghi loại ESP32 không thay cho SENSOR nhận telemetry. Thiết bị mới OFFLINE đến heartbeat. Chỉ Admin/Operator điều khiển; backend hiện chỉ gửi lệnh cho FAN.

## Firmware

Mở [mushroom_sensor.ino](esp32/mushroom_sensor/mushroom_sensor.ino) bằng Arduino IDE. Bộ demo dùng ESP32 classic, board ESP32 Dev Module (`esp32:esp32:esp32`); xác minh model trước nạp và cài ESP32 board support. Thư viện ghi nhận trong lần kiểm tra build:

| Thư viện | Phiên bản |
|---|---|
| ArduinoMqttClient | 0.1.8 |
| ArduinoJson | 7.4.2 |
| DHT sensor library | 1.4.6 |
| Adafruit Unified Sensor | 1.1.15 |
| LiquidCrystal I2C | 1.1.2 |

Ở lần cài đặt đầu, copy [config.example.h](esp32/mushroom_sensor/config.example.h) → config.h trong cùng thư mục sketch; nếu đã có config.h thì chỉnh file hiện có, không copy đè. Điền Wi-Fi 2,4 GHz, IP broker, SENSOR_DEVICE_ID và FAN_DEVICE_ID. config.h được Git ignore; không commit credentials. NTP mặc định pool.ntp.org; mạng không Internet cần NTP nội bộ. Lệnh bị từ chối khi chưa đồng bộ đồng hồ để tránh chạy lệnh cũ. Các lệnh dưới chạy từ gốc repository:

    if (-not (Test-Path iot/esp32/mushroom_sensor/config.h)) {
        Copy-Item iot/esp32/mushroom_sensor/config.example.h iot/esp32/mushroom_sensor/config.h
    }
    # Sửa config.h trước khi nạp.
    arduino-cli compile --fqbn esp32:esp32:esp32 iot/esp32/mushroom_sensor
    arduino-cli board list
    arduino-cli upload -p COMx --fqbn esp32:esp32:esp32 iot/esp32/mushroom_sensor

Thay COMx bằng cổng đúng, đóng Serial Monitor trước upload. Có thể dùng Verify/Upload trong Arduino IDE. Cần xác minh dây/nguồn theo mục đấu nối bên dưới trước khi nạp.

## Demo nghiệp vụ

1. Cấp nguồn, Serial 115200, xử lý T:Err trước khi demo AUTO.
2. SENSOR/FAN lên ONLINE sau heartbeat mỗi 15 giây. SENSOR ERROR nếu thiếu số đo; không nhận heartbeat 60 giây thì OFFLINE.
3. Dashboard chọn đúng phòng. Telemetry gửi mỗi 30 giây; xem nhiệt độ, độ ẩm giá thể và mức sáng tương đối. Customer chỉ thấy phòng có khay đang thuê ACTIVE.
4. Cấu hình ngưỡng cảnh báo theo số đo. LDR chọn **%**, không dùng lux. API số đo đánh dấu UNCONFIGURED khi thiếu ngưỡng khớp đơn vị; đánh giá cảnh báo trả UNCONFIGURED hoặc UNIT_MISMATCH tương ứng. Ngưỡng cảnh báo dùng chung toàn trại; ngưỡng nhiệt độ AUTO riêng từng FAN.
5. Thiết bị → Quạt tự động: nhập ngưỡng bật/tắt theo nhiệt độ thực tế, bật AUTO, gửi và chờ ACK. Thay đổi ngưỡng trên Web, không cần nạp lại firmware.
6. Làm ấm cảm biến vừa phải để vượt ngưỡng, quan sát quạt/LCD/Web; hạ đến ngưỡng tắt để dừng. Không dùng nguồn nhiệt mạnh hoặc nhúng DHT vào nước.
7. Thử bật/tắt thủ công sau xác nhận trên Web. Ưu tiên tối đa 5 phút; CONFIG trở lại AUTO ngay.
8. Cảnh báo mở sau 2 mẫu ngoài dải, đóng sau 2 mẫu trong dải. Replay message_id không tăng mẫu/cảnh báo.
9. Ngắt Wi-Fi: board đưa đầu ra OFF; Web giữ trạng thái GPIO xác nhận lần cuối kèm OFFLINE, không bịa ACK tắt. Số đo quá 90 giây đánh dấu dữ liệu cũ. Nối lại nhận trạng thái mới.

WebSocket phát tín hiệu cập nhật, REST vẫn kiểm quyền; fallback mỗi 5 giây. Nginx/Vite đã có proxy /ws/. Khi truy cập Web qua IP LAN, thêm origin đó vào CORS_ORIGIN và tạo lại backend để handshake được phép. Broker anonymous dành LAN phát triển; [TLS và phân quyền](#broker-tls-và-phân-quyền) cần cấu hình riêng.

## Kiểm thử riêng, không tác động database demo

Lệnh và phạm vi xác minh nằm trong [hướng dẫn kiểm thử](../docs/testing/README.md#tích-hợp-mqtt-postgresql-java-và-websocket). Stack riêng dùng PostgreSQL tmpfs, MQTT 11883, API 15001, Web 13000. Client MQTT dùng **số giả dành kiểm thử**, chỉ được dùng với stack riêng này. Kiểm thử phần mềm không xác minh cảm biến, điện áp, hiệu chuẩn hoặc quạt thật.

## Nhiều ID cảm biến trên cùng một ESP32

Mặc định TEMPERATURE_DEVICE_ID và LIGHT_DEVICE_ID dùng chung SENSOR_DEVICE_ID. Có thể tách theo các thiết bị SENSOR đã đăng ký cùng phòng: SENSOR_DEVICE_ID cho độ ẩm, TEMPERATURE_DEVICE_ID cho nhiệt độ và LIGHT_DEVICE_ID cho ánh sáng. Firmware gom chỉ số chung ID thành một batch, gửi heartbeat riêng cho từng ID khác nhau. Ví dụ trong báo cáo DEMO ngày 04/12/2026: SENSOR_DEVICE_ID=18 (nhiệt độ + độ ẩm), LIGHT_DEVICE_ID=19, FAN_DEVICE_ID=20; TEMPERATURE_DEVICE_ID giữ alias SENSOR_DEVICE_ID. Không dùng ID ví dụ cho phòng khác.

## Đấu nối, nguồn và hiệu chuẩn

Bộ demo được ghi nhận ngày 04/12/2026 gồm ESP32 classic, AM2303/DHT22, đầu dò độ ẩm giá thể, quang trở AO, relay một kênh, quạt DC và LCD I²C 16×2. Chưa kiểm tra trực tiếp đầy đủ tín hiệu điện/đấu nối trên mạch.

| Bộ phận | Chân | Ý nghĩa |
|---|---|---|
| AM2303/DHT22 DATA | GPIO4 | Nhiệt độ; có thể lấy thêm độ ẩm không khí |
| Đầu dò độ ẩm AO | GPIO34 (ADC1) | Độ ẩm **giá thể** tương đối, không phải %RH không khí |
| Quang trở AO | GPIO35 (ADC1) | Mức sáng tương đối 0–100%, chưa phải lux |
| Relay IN | GPIO26 | LOW bật, HIGH tắt |
| LCD SDA/SCL | GPIO21/22 | Mặc định ESP32 classic, đối chiếu dây thực tế |
| LCD address | 0x27 | Đổi 0x3F nếu module dùng địa chỉ khác |

### Nguồn và đấu quạt

GPIO34/35 chỉ dùng input. Tín hiệu vào ESP32 theo mức 3,3 V; module analog cấp 5 V có thể xuất AO vượt mức đó, cần đo hoặc chia áp phù hợp. LCD backpack cấp 5 V thường có pull-up I²C lên 5 V: dùng chuyển mức nếu có. Đấu theo nhãn module, không suy thứ tự chân từ màu dây.

Relay cấp nguồn đúng thông số, kiểm tra IN tương thích logic 3,3 V. ESP32 và phần điều khiển relay chung GND. Dòng quạt lấy từ nguồn riêng qua tiếp điểm, không qua GPIO/3V3 ESP32:

    Nguồn DC (+) → COM relay
    NO relay → (+) quạt
    (-) quạt → (-) nguồn quạt
    GPIO26 → IN relay
    GND ESP32 → GND phần điều khiển relay

Đọc tem quạt và dùng nguồn đúng điện áp/đủ dòng; pin 9 V không bảo đảm quạt 12 V chạy ổn định. Sơ đồ chỉ dành tải DC thấp áp của bộ demo.

### Khắc phục T:Err

1. Ngắt nguồn, kiểm tra DATA đúng GPIO4, nguồn và GND đúng nhãn AM2303.
2. Nếu cảm biến rời thiếu pull-up, thêm 4,7–10 kΩ DATA về 3,3 V theo module/datasheet. Không tự thêm pull-up về 5 V.
3. Serial 115200, chờ 3 giây; nhiệt độ phải là số hợp lệ. Không thay nan bằng số giả.
4. Kiểm tra dây ngắn/nguồn ổn định; ngắt tải quạt để thử nhiễu nguồn, thử DHT khác nếu cần.
5. Chu kỳ DHT mặc định 2,5 giây, không giảm dưới 2 giây.

DHT lỗi vẫn gửi được đầu dò và ánh sáng. SENSOR báo ERROR. Không có nhiệt độ hợp lệ quá 10 giây hoặc mất MQTT thì đưa đầu ra quạt OFF; không nhận lệnh bật/AUTO khi thiếu nhiệt độ mới. Đây là trạng thái điều khiển GPIO, không phải bằng chứng quạt đã quay/dừng (cần tachometer).

### Hiệu chuẩn

Giá trị HUM_DRY_ADC=0/HUM_WET_ADC=3200 giữ từ sketch gốc, chỉ là điểm khởi tạo. Đo lại đầu dò khô và giá thể ẩm tham chiếu; firmware hỗ trợ cả cực tính ADC tăng hoặc giảm. LIGHT_DARK_ADC/LIGHT_BRIGHT_ADC đo lại khi che tối và chiếu sáng tham chiếu.

Phép map ADC 0–1000 trong sketch cũ chưa biến số đọc thành lux chính xác. Firmware mới gửi % sáng tương đối. Muốn lux cần cảm biến lux hoặc đường hiệu chuẩn có tham chiếu và driver tương ứng. Không giả có BH1750 trên bộ demo.

HUMIDITY_FROM_PROBE=1 giữ đầu dò GPIO34. Đổi thành 0 để lấy độ ẩm **không khí** DHT22; backend lưu source để Web phân biệt.

### Hành vi quạt mới

AUTO mặc định chưa bật; Web gửi ngưỡng bật/tắt sau khi DHT đọc được. Ví dụ bật ≥30°C, tắt ≤28°C, giữa hai ngưỡng giữ trạng thái. Thủ công ưu tiên 5 phút; sau đó trở về AUTO, hoặc OFF nếu AUTO tắt. CONFIG hủy ưu tiên thủ công. Tắt AUTO tắt đầu ra. Cấu hình lưu NVS nhưng boot luôn OFF. Không điều khiển theo ánh sáng nữa.

Nguồn kỹ thuật: [ESP32 ADC](https://docs.espressif.com/projects/arduino-esp32/en/latest/api/adc.html), [ESP32 datasheet](https://www.espressif.com/sites/default/files/documentation/esp32_datasheet_en.pdf), [Adafruit DHT](https://github.com/adafruit/DHT-sensor-library), [ArduinoMqttClient](https://github.com/arduino-libraries/ArduinoMqttClient).

Lệnh mang command_seq tăng dần và lưu mốc vào NVS để không chạy lại lệnh cũ sau lệnh mới/reboot. Nếu đổi sang database mới reset sequence, đăng ký FAN mới (ID khác) hoặc xóa namespace mushroom của firmware có chủ đích, rồi cấu hình lại AUTO. Không xóa NVS mỗi lần boot.

## Hợp đồng trao đổi dữ liệu

Phạm vi: nhiệt độ DHT22, độ ẩm giá thể từ đầu dò GPIO34, mức sáng tương đối từ LDR GPIO35 và quạt làm mát. LIGHT của bộ demo dùng unit=% và source=LDR_RELATIVE; HUMIDITY dùng source=SUBSTRATE_PROBE. Nguồn DHT22 có thể dùng cho độ ẩm không khí nếu đổi cấu hình firmware. Không dùng CO₂ trong nghiệm thu. Một ESP32/phòng có một hoặc nhiều bản ghi `SENSOR` theo chỉ số và một bản ghi `FAN`, cùng `room_id`. Mặc định các chỉ số dùng chung SENSOR_DEVICE_ID; TEMPERATURE_DEVICE_ID và LIGHT_DEVICE_ID có thể tách sang ID SENSOR khác. ID lấy từ Web, không dùng ID seed giả định.

### MQTT

Tất cả publish dùng QoS 1, không retain telemetry/lệnh/ACK. Backend chỉ nhận telemetry trên `mushroom/telemetry/{deviceId}` và heartbeat trên `mushroom/devices/{deviceId}/state`. Topic phải khớp `device_id`; phòng được suy từ thiết bị đã đăng ký, không tin room_id do board gửi. Khi triển khai broker có xác thực, ACL giới hạn mỗi board vào các ID đã cấp cho nó; broker LAN anonymous hiện chưa ràng buộc danh tính người gửi.

```json
{"device_id":1,"message_id":"1-a12bc345-42","readings":[{"sensor_type":"TEMPERATURE","value":29.3,"unit":"°C","source":"DHT22"},{"sensor_type":"HUMIDITY","value":85,"unit":"%","source":"SUBSTRATE_PROBE"},{"sensor_type":"LIGHT","value":82,"unit":"%","source":"LDR_RELATIVE"}]}
```

Chu kỳ số đo 30 giây; lỗi cảm biến bỏ chỉ số lỗi, không gửi số giả. `message_id` tối đa 40 ký tự, duy nhất qua reboot; retry giữ nguyên ID. Backend dùng khóa thiết bị để tuần tự hóa ingest và unique message_id tại DB. Timestamp lưu là lúc backend nhận; không giả đó là thời gian đo khi replay. Firmware giữ tối đa một mẫu chờ gửi cho mỗi ID cảm biến trong RAM, bỏ khi quá 90 giây.

Heartbeat mỗi 15 giây, không retain:

```json
{"device_id":2,"online":true,"is_on":false,"auto_enabled":true,"temperature_on":30,"temperature_off":28,"manual_override":false}
```

Thiết bị chưa có heartbeat hoặc quá 60 giây được xem OFFLINE. Heartbeat SENSOR có `sensor_ok`; lỗi đọc các cảm biến của bộ demo hiển thị ERROR. FAN `is_on` là mức GPIO điều khiển, không phải xác nhận cánh quạt quay (cần tachometer nếu yêu cầu).

Lệnh `mushroom/devices/{fanId}/commands`:

```json
{"command_id":"UUID","command_seq":123,"action":"TURN_ON","expires_at":1796400000,"payload":{}}
```

Payload trên chỉ minh họa cấu trúc; `expires_at` thực tế do backend tính bằng thời gian hiện tại cộng 10 giây, không dùng lại timestamp hoặc sequence mẫu để điều khiển.

`TURN_ON`, `TURN_OFF`: ưu tiên thủ công 5 phút. `CONFIG` payload `{"auto_enabled":true,"temperature_on":30,"temperature_off":28}`: bật/tắt thermostat; `temperature_off < temperature_on`, phạm vi DHT22 -40..80 °C. Trả ACK trên `mushroom/devices/{fanId}/ack` có `device_id`, `command_id`, `status: ACKED|FAILED`, `is_on` thực tế và `message`. Backend chỉ chấp nhận ACK từ đúng topic/ID đang chờ. Lệnh hết hạn sau 10 giây; firmware từ chối retained, hết hạn, đồng hồ chưa đồng bộ hoặc action không hỗ trợ. Thực hiện lặp cùng command_id gần nhất trả ACK cũ, không thực hiện lần nữa. command_seq là ID bản ghi lệnh tăng dần; firmware lưu số lớn nhất vào NVS trước khi thực hiện. Replay A sau B bị từ chối, không đổi GPIO. Khi đổi sang database mới đã reset sequence, phải đăng ký FAN mới hoặc xóa riêng namespace NVS mushroom có chủ đích trước khi cấu hình lại.

Thermostat chạy trên ESP32: bật khi nhiệt độ >= on, tắt khi <= off, giữ trạng thái trong khoảng giữa. Chỉ chạy khi DHT mới, cấu hình hợp lệ và MQTT còn kết nối. Lệnh bật và bật AUTO bị từ chối nếu chưa có nhiệt độ hợp lệ. Mất mạng hoặc không có nhiệt độ hợp lệ quá 10 giây: đưa đầu ra OFF, không tự bật từ dữ liệu cũ. Cấu hình và command gần nhất lưu NVS; boot luôn OFF. Không tự bật AUTO trước khi người vận hành cấu hình.

### REST/Web

Giữ endpoint `/api/devices`, `/api/devices/{id}/command` và `/api/devices/{id}/commands`. Admin/Operator mới được quản lý/điều khiển. Tạo/sửa metadata không được giả trạng thái online hoặc bật quạt. 409 khi offline; 502 khi FAILED; 504 khi TIMEOUT. Lịch sử dùng DTO, không serialize User/password/token. PENDING được commit trước khi publish và FAILED/TIMEOUT vẫn lưu sau lỗi HTTP.

`POST /api/iot/stream-ticket` dùng JWT trả ticket một lần, sống 30 giây; WebSocket `/ws/iot?ticket=...` phát tín hiệu `refresh` sau transaction commit. Chỉ Admin/Operator nhận sự kiện toàn trại; Customer chỉ nhận sự kiện phòng có lease ACTIVE. Không gửi JWT trong URL. Client reconnect với ticket mới và fetch lại bằng API phân quyền hiện có.

Broker LAN port 1883 chỉ dùng phát triển. Cấu hình TLS/ACL riêng trong `iot/broker/`; không tuyên bố bản LAN đạt MQTT/TLS.

## Broker TLS và phân quyền

Compose gốc dùng anonymous port 1883 cho demo LAN. Firmware/backend hỗ trợ username/password; firmware dùng CA-verified TLS, Java Paho dùng ssl://hostname:8883 và truststore JVM.

1. Tạo iot/broker/private/ (Git ignore), copy các file .example từ iot/broker/. Thay SENSOR_ID/FAN_ID trong ACL. Nếu tách LIGHT_DEVICE_ID hoặc TEMPERATURE_DEVICE_ID, bổ sung quyền telemetry/state cho từng ID SENSOR đó; báo cáo DEMO ngày 04/12/2026 ghi các ID 18/19/20, cần đối chiếu lại database đang dùng. Mỗi board chỉ ghi telemetry/state/ACK và đọc lệnh của ID được cấp.
2. Tạo password tương tác bằng mosquitto_passwd -c private/passwords mushroom-backend, rồi mosquitto_passwd private/passwords esp32-room-a. Không commit password hoặc đưa vào command lưu trong Git.
3. Cấp server.crt/server.key cho hostname broker, mount đúng đường dẫn trong mẫu; bảo vệ key riêng. Mẫu xác thực server, không yêu cầu client certificate.
4. Backend: MQTT_BROKER_URL=ssl://hostname:8883, MQTT_USERNAME và MQTT_PASSWORD. Với CA riêng, import CA vào JVM truststore và truyền -Djavax.net.ssl.trustStore qua JAVA_TOOL_OPTIONS.
5. Board: MQTT_USE_TLS=1, port 8883, hostname đúng certificate, CA công khai trong MQTT_CA_CERT, credentials riêng. Cần đồng bộ NTP; không dùng setInsecure().
6. Kiểm thử password sai, CA sai, board A đọc/ghi topic board B: đều phải bị chặn.

Mẫu chưa phải một broker đã cấp certificate/chạy kiểm chứng. Không tự thay broker nhóm đang dùng chỉ bằng cách copy file. Main Compose cho phép đổi MQTT_BROKER_URL để trỏ broker TLS riêng.

[Mosquitto config](https://mosquitto.org/man/mosquitto-conf-5.html) · [mosquitto_passwd](https://mosquitto.org/man/mosquitto_passwd-1.html).
