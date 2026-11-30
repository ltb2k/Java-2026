# Mushroom IoT — Java-2026

Nhánh `develop` tích hợp hệ thống quản lý nuôi trồng nấm: backend Java, Web React, ứng dụng khách hàng Flutter và mẫu ESP32.

## Mã nguồn đang sử dụng

| Thư mục | Nội dung |
|---|---|
| `backend-java/` | Java 21, Spring Boot 3.3.5, JPA, Spring Security/JWT, MQTT và OpenAPI |
| `frontend-web/` | React 19, Vite 8, Tailwind CSS 4; giao diện Admin, Operator và Customer |
| `mobile/` | Flutter/Dart; ứng dụng dành cho Customer |
| `database/` | Schema PostgreSQL và dữ liệu mẫu cho backend Java; migration có ghi rõ phạm vi áp dụng |
| `iot/esp32/` | Sketch cảm biến DHT22; xem tình trạng tích hợp trong [IoT README](iot/README.md) |
| `docs/` | Kiến trúc, yêu cầu và hướng dẫn kiểm thử |
| `java-rebuild/`, `web-admin/` | Mã Node.js/Web cũ để tham khảo; không thuộc stack Docker hiện tại |

## Chạy bằng Docker Compose

Mở PowerShell tại thư mục gốc, bật Docker Desktop ở chế độ Linux containers:

```powershell
if (-not (Test-Path .env)) { Copy-Item .env.example .env }
# Điền POSTGRES_PASSWORD trong .env trước lần khởi động đầu tiên.
docker compose config --quiet
docker compose up -d --build
docker compose ps
Invoke-RestMethod http://localhost:5001/health
```

Compose chạy PostgreSQL, Mosquitto, backend Java và Web Nginx. Web dùng đường dẫn cùng origin `/api`, được Nginx chuyển đến `backend:5001`, nên có thể mở `http://<IP-máy-chạy-Docker>:3000` từ máy trong LAN.

| Dịch vụ | Địa chỉ trên máy host |
|---|---|
| Web | [localhost:3000](http://localhost:3000) |
| API | [localhost:5001](http://localhost:5001); nghiệp vụ dưới `/api` |
| Health | [localhost:5001/health](http://localhost:5001/health), `status: ok`, `mqtt_connected` |
| Swagger | [Swagger UI](http://localhost:5001/swagger-ui/index.html), [OpenAPI JSON](http://localhost:5001/v3/api-docs) |
| PostgreSQL | `127.0.0.1:5433` → container `5432`; DB `mushroom_iot`, user `mushroom` |
| MQTT | `tcp://localhost:1883`; WebSocket `ws://localhost:9001` |

**Dữ liệu:** volume hiện có là `backend-java_pgdata`. SQL init chỉ chạy với volume trống. Schema UUID của bản Node.js không tương thích Java; thay SQL không tự chuyển đổi dữ liệu cũ. Xem [hướng dẫn chạy và nâng cấp](HUONG_DAN_CHAY.md) trước khi dùng lại database.

## Tài khoản demo cục bộ

Khi `DEMO_ACCOUNTS_ENABLED=true`, backend tạo tài khoản còn thiếu; không đặt lại mật khẩu tài khoản đã tồn tại.

| Vai trò | Email | Mật khẩu khởi tạo |
|---|---|---|
| ADMIN | `admin@mushroom.local` | `Admin@123456` |
| OPERATOR | `operator@mushroom.local` | `Operator@123456` |
| CUSTOMER | `customer@mushroom.local` | `Customer@123456` |

Tài khoản có sẵn dùng mật khẩu hiện tại. Đăng ký công khai luôn tạo CUSTOMER. Dự án được hướng dẫn chạy cục bộ bằng Docker Compose và truy cập từ các thiết bị cùng LAN.

## Chức năng hiện có

- Admin: quản lý tài khoản, gói thuê và các chức năng vận hành.
- Operator/Admin: phòng, khay, thiết bị, cảm biến, ngưỡng, cảnh báo, sinh trưởng, thu hoạch; duyệt và phân bổ yêu cầu thuê.
- Customer: đăng ký/đăng nhập, hồ sơ, đổi mật khẩu, yêu cầu thuê 1–5 khay, nhập mã liên kết một lần (24 giờ), xem khay/môi trường/cảnh báo và tải báo cáo hợp đồng hoàn tất.
- Thuê khay: `PENDING → APPROVED → ASSIGNED → ACTIVE → COMPLETED`; có từ chối và hủy theo quyền/trạng thái.
- Kết thúc chu kỳ: nhân viên ghi kết quả từng khay rồi xác nhận vệ sinh; báo cáo hợp đồng là file văn bản UTF-8.
- MQTT: nhận `mushroom/telemetry/#`; gửi `mushroom/devices/{id}/commands`, nhận `mushroom/devices/+/ack`, chờ ACK tối đa 10 giây.
- Cảm biến chính: nhiệt độ, độ ẩm, ánh sáng; CO2 còn trong enum để hỗ trợ dữ liệu lịch sử. Cần cấu hình ngưỡng LIGHT theo cảm biến thực tế. Cảnh báo mở sau 2 mẫu vượt ngưỡng liên tiếp và tự đóng khi trở lại bình thường.

Camera trực tiếp, thanh toán online và giao hàng chưa có luồng hoàn chỉnh trong mã Java/Web/Mobile hiện tại.

## Phát triển và kiểm thử

```powershell
# Java 21 + Maven 3.9+
mvn -f backend-java/pom.xml clean test

# Node.js 24, tại frontend-web/
cd frontend-web
npm ci
npm run dev
# Terminal khác trong frontend-web/: npm run build; npm run lint
```

Vite chạy cổng 5173, proxy `/api` sang `localhost:5001`. Xem [backend](backend-java/README.md) và [Web](frontend-web/README.md) để chạy riêng từng phần.

```powershell
# Từ thư mục gốc; Flutter có Dart tương thích ^3.14.0
cd mobile
flutter pub get
flutter run --dart-define=API_URL=http://10.0.2.2:5001/api
# Điện thoại thật: thay 10.0.2.2 bằng IPv4 máy backend.
```

Mobile chỉ dành cho CUSTOMER. Xem [hướng dẫn Mobile](mobile/README.md) và [kiểm thử](docs/testing/README.md).

## Tài liệu

- [Chạy, cập nhật và xử lý lỗi Docker](HUONG_DAN_CHAY.md)
- [Hướng dẫn thành viên](HUONG_DAN_THANH_VIEN.md)
- [Kiến trúc](docs/architecture/README.md), [phạm vi yêu cầu](docs/requirements/README.md)
- [Kết quả rà soát develop](docs/SOURCE_REVIEW.md)
