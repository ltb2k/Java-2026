# Kiểm thử Mushroom IoT

Các lệnh dưới đây chạy từ gốc repository, trừ khi ghi rõ thư mục. Dùng kết quả lệnh trên phiên bản đang kiểm tra; báo cáo cũ chỉ là bằng chứng tại thời điểm ghi.

## Backend Java

Cần JDK 21 và Maven 3.9+:

```powershell
mvn -f backend-java/pom.xml clean test
```

Test dùng profile `test`, H2 PostgreSQL mode và tắt MQTT. Hiện có test xác thực, khóa đăng nhập, security/controller, quyền Customer, thuê/phân bổ/hoàn tất/vệ sinh, cảnh báo, schema/seed và nghiệp vụ IoT.

Test schema dùng Hibernate validate để đối chiếu SQL init/entity, bỏ riêng expression index PostgreSQL vì H2 không hỗ trợ. Test IoT Java có thay thế/mock phần MQTT; không xem H2 hoặc mock là xác nhận broker/PostgreSQL/phần cứng thật. Dockerfile build backend bỏ test bằng `-DskipTests`.

## Web React

```powershell
cd frontend-web
npm ci
npm run lint
npm run build
cd ..
```

Lint kiểm tra mã tĩnh, build xác nhận tạo bundle; hai lệnh không thay thế kiểm thử thao tác trình duyệt. `package.json` hiện chưa có script test Web tự động riêng.

## Mobile Flutter

Cần Flutter/Dart tương thích `pubspec.yaml`:

```powershell
cd mobile
flutter pub get
flutter analyze
flutter test
flutter build web
cd ..
```

`test/api_service_test.dart` dùng MockClient kiểm tra HTTP/payload/phiên/lỗi/UTF-8; `test/widget_test.dart` kiểm tra giao diện và các luồng khách hàng. Muốn kiểm tra Android debug có thể chạy `flutter build apk --debug --dart-define=API_URL=http://10.0.2.2:5001/api` trong `mobile/`. Chạy trên điện thoại thật phải dùng URL LAN phù hợp và thử chia sẻ/lưu file với ứng dụng trên thiết bị.

## Firmware ESP32

Sau khi chuẩn bị board support, thư viện và `config.h` theo [IoT README](../../iot/README.md), chạy từ gốc:

```powershell
arduino-cli compile --fqbn esp32:esp32:esp32 iot/esp32/mushroom_sensor
```

Compile xác nhận sketch build được cho board này; không xác minh dây, điện áp, cảm biến, LCD, hiệu chuẩn hay chuyển động quạt. Không nạp firmware chỉ để kiểm tra tài liệu.

## Tích hợp MQTT, PostgreSQL, Java và WebSocket

Dùng stack riêng [iot/tests/compose.yml](../../iot/tests/compose.yml), cần Docker và Node.js 24/npm. Script dùng `fetch`/`WebSocket` có sẵn trong runtime và client `mqtt`.

```powershell
# Từ gốc repository
docker compose -f iot/tests/compose.yml config --quiet
docker compose -f iot/tests/compose.yml up -d --build
npm ci --prefix iot/tests
node iot/tests/integration.mjs
# Dừng sau kiểm thử
docker compose -f iot/tests/compose.yml down
```

PostgreSQL của stack này dùng tmpfs, cổng host MQTT **11883**, API **15001**, Web **13000**. Script cố định các cổng test, tạo phòng/thiết bị/tài khoản và publish số đo tổng hợp; không đổi script trỏ tới database/broker demo. Dữ liệu tmpfs không giữ khi container bị xóa. Kết quả mới lưu tại `iot/tests/last-run.json` (Git ignore).

Các kiểm tra gồm heartbeat, ticket WebSocket dùng một lần, telemetry/nguồn/đơn vị, refresh sau commit, bỏ trùng, từ chối topic sai ID, ACK/cấu hình thermostat, FAILED/TIMEOUT và lịch sử, quyền Customer trên API/sự kiện. Đây là tích hợp phần mềm với client MQTT thử nghiệm, chưa chứng minh quạt/cảm biến thật hoạt động.

## Kiểm tra thao tác toàn hệ thống

Khởi động stack chính theo [README tổng](../../README.md#chay-docker). Khi kiểm thử nghiệp vụ tạo/sửa dữ liệu, dùng database thử nghiệm phù hợp:

1. Đăng nhập ADMIN/OPERATOR/CUSTOMER; kiểm tra tab và gọi API trực tiếp để xác nhận quyền. Thử đăng ký kèm role ADMIN/OPERATOR; backend vẫn phải tạo CUSTOMER.
2. Khách gửi thuê 2 khay. Nhân viên duyệt và gán đúng 2 khay AVAILABLE; thử ID trùng/thiếu số lượng phải bị từ chối. Khách nhập mã hợp lệ để ACTIVE, thử thêm mã sai/hết hạn/đã dùng.
3. Dùng Customer khác truy cập khay/nhật ký/thu hoạch và cảm biến phòng không thuê; phải bị từ chối. GET cảm biến của Customer cần `room_id`.
4. Cấu hình ngưỡng và đơn vị đúng. Gửi 2 mẫu liên tiếp ngoài dải để mở cảnh báo, 2 mẫu trong dải để tự đóng. Replay `message_id` không tạo thêm số đo; ngắt chuỗi quá 90 giây phải tính lại chuỗi.
5. Theo dõi heartbeat và số đo quá hạn. Thử lệnh với ACK đúng, ACK sai thiết bị, FAILED và không ACK; đối chiếu trạng thái HTTP và lịch sử lệnh.
6. Ghi sinh trưởng/thu hoạch, rồi chốt kết quả từng khay. Chỉ đủ kết quả mới có báo cáo; khách tải TXT đúng tiếng Việt. Xác nhận vệ sinh và kiểm tra khay về trạng thái sẵn sàng.
7. Mở Web bằng IP LAN, cho phép đúng origin WebSocket trong `CORS_ORIGIN`. Kiểm tra cập nhật Web và fallback polling; thử Mobile với backend thật, mạng gián đoạn và phiên hết hạn.

## Bằng chứng đã lưu và phần cứng còn cần thử

- [Báo cáo phần mềm 04/12/2026](../../reports/iot-validation-2026-12-04.json) ghi nhận test Java, build/lint Web, Flutter analyze/test, compile firmware và tích hợp MQTT thử nghiệm.
- [Báo cáo ESP32 thật 04/12/2026](../../reports/iot-demo-connection-2026-12-04.json) ghi nhận firmware đã nạp, HUMIDITY/LIGHT thật tới database/Web; DHT22 trả NaN và chuyển động quạt chưa xác minh.

Để kiểm chứng phần cứng: xử lý DHT22 trước; hiệu chuẩn đầu dò/LDR; xác nhận quạt thủ công/AUTO, mất Wi-Fi/MQTT, mất nhiệt độ, reboot và LCD với nguồn/dây thật. TLS/ACL cũng cần kiểm thử trên broker được cấu hình thực tế. Không dùng kết quả phần mềm để kết luận các bước này đã đạt.
