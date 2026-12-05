# Backend Java — Mushroom IoT

Backend chính của dự án, cung cấp REST API, phân quyền và nghiệp vụ trang trại/thuê khay; nhận số đo, heartbeat và ACK qua MQTT; phát tín hiệu cập nhật WebSocket cho Web.

Java 21, Spring Boot 3.3.5, Maven, Spring Web/Security/Data JPA/Validation/WebSocket, PostgreSQL, BCrypt, JJWT 0.12.6, Paho MQTT 1.2.5, Springdoc 2.6.0. Phiên bản dependency nằm trong [pom.xml](pom.xml).

## Cấu trúc

Mã Java nằm trong `src/main/java/vn/edu/mushroom/`:

| Thư mục | Trách nhiệm |
|---|---|
| `controller/` | Endpoint HTTP, validation và quyền thao tác |
| `service/` | Nghiệp vụ thuê, khay, môi trường, cảnh báo, thu hoạch, MQTT và thiết bị |
| `repository/`, `entity/` | Truy vấn JPA, khóa bản ghi và ánh xạ dữ liệu |
| `dto/request/`, `dto/response/` | Payload nhận/trả; dữ liệu người dùng/lệnh trả qua DTO |
| `config/` | Security/JWT/CORS, tài khoản demo, Swagger và WebSocket |
| `iot/` | Sự kiện IoT và ticket/kết nối WebSocket |
| `exception/` | Xử lý lỗi HTTP |

Cấu hình chạy: [application.yml](src/main/resources/application.yml). Test: `src/test/java/`, [application-test.yml](src/test/resources/application-test.yml). Schema/seed chính ở [database/](../database/), dùng ID số Integer/Long.

## Chạy bằng Docker

Làm theo [README tổng — Docker](../README.md#chay-docker) để chuẩn bị `.env`, database và khởi động đủ stack.

File Compose trong thư mục này chỉ chạy PostgreSQL, Mosquitto và backend:

```powershell
# Từ backend-java/, đã chuẩn bị ../.env
docker compose --env-file ../.env config --quiet
docker compose --env-file ../.env up -d --build
```

Service ở file phụ tên `backend-java`, còn ở file gốc tên `backend`. Hai cấu hình dùng chung tên container, network và volume; dừng stack trước khi chuyển, không chạy đồng thời. File phụ cố định broker nội bộ và không truyền bộ biến MQTT ngoài như file gốc; dùng Compose gốc nếu cần broker ngoài.

## Chạy Java trực tiếp

Cần JDK 21, Maven 3.9+ và database có schema/seed Java. Từ gốc repository, khởi động hạ tầng rồi chạy Java trong terminal này:

```powershell
# Không để container backend khác chiếm cổng 5001
docker compose up -d postgres mosquitto
cd backend-java
$env:PORT = '5001'
$env:DATABASE_URL = 'jdbc:postgresql://localhost:5433/mushroom_iot'
$env:DATABASE_USER = 'mushroom'
$env:DATABASE_PASSWORD = '<mật khẩu PostgreSQL hiện tại>'
$env:MQTT_BROKER_URL = 'tcp://localhost:1883'
mvn spring-boot:run
```

Hoặc đóng gói và chạy JAR:

```powershell
mvn package
java -jar target/backend-java-2.0.0.jar
```

Spring Boot/Maven/JAR **không tự nạp `.env`**. [.env.example](.env.example) chỉ là mẫu; export biến trong terminal hoặc đặt trong cấu hình IDE. `SPRING_DATASOURCE_URL/USERNAME/PASSWORD` ưu tiên hơn `DATABASE_URL/USER/PASSWORD`. MQTT tắt nếu `MQTT_BROKER_URL` rỗng khi chạy Java trực tiếp.

Các biến khác gồm `JWT_SECRET`, `CORS_ORIGIN`, `DEMO_ACCOUNTS_ENABLED`, `MQTT_USERNAME`, `MQTT_PASSWORD`. JWT access mặc định 8 giờ; có refresh token trong response nhưng chưa có endpoint refresh. Tài khoản demo xem [README tổng](../README.md#tài-khoản-demo-cục-bộ).

## API và phân quyền

API nghiệp vụ dùng prefix `/api`, header `Authorization: Bearer <token>`. [Swagger UI](http://localhost:5001/swagger-ui/index.html) và [OpenAPI JSON](http://localhost:5001/v3/api-docs) mô tả payload/query/response cụ thể khi backend chạy.

| Nhóm | Endpoint chính | Quyền |
|---|---|---|
| Health/docs | `GET /`, `GET /health`, `/api/docs`, `/swagger-ui/index.html`, `/v3/api-docs` | Công khai; `/api/docs` chuyển tới Swagger |
| Auth | `POST /api/auth/register`, `/login`, `/verify-email`; `GET/PUT /api/auth/me`; `PUT /api/auth/change-password` | Ba POST đầu công khai; hồ sơ/đổi mật khẩu cần JWT; đăng ký luôn CUSTOMER |
| Người dùng | `/api/users`, `PUT /api/users/{id}/reset-password` | ADMIN |
| Gói thuê | `/api/packages` | GET công khai; ghi/xóa ADMIN |
| Dashboard/phòng | `/api/dashboard/summary`, `/api/rooms` | ADMIN/OPERATOR |
| Khay/nhật ký | `/api/trays`, `PUT /api/trays/{id}/stage`, `GET /api/trays/{id}/growth-logs` | Nhân viên ghi; Customer đọc khay đang thuê và nhật ký chu kỳ hiện tại |
| Thuê | `/api/rentals`, `/{id}/approve`, `/{id}/reject`, `/{id}/assign-trays`, `/link`, `/{id}/cancel` | Customer tạo/liên kết; nhân viên duyệt/từ chối/gán; đọc/hủy theo chủ sở hữu và trạng thái |
| Kết thúc chu kỳ | `POST /api/rentals/{id}/trays/{trayId}/result`, `POST .../clean` | ADMIN/OPERATOR |
| Báo cáo | `GET /api/rentals/{id}/report` | CUSTOMER chủ hợp đồng COMPLETED; TXT UTF-8 |
| Thiết bị | `/api/devices`, `POST /api/devices/{id}/command`, `GET /api/devices/{id}/commands` | ADMIN/OPERATOR; điều khiển chỉ FAN |
| Cảm biến | `POST /api/sensors`, `GET /api/sensors/latest`, `GET /api/sensors/history` | Nhân viên ingest; Customer đọc cần `room_id` có khay thuê ACTIVE |
| Cảnh báo/ngưỡng | `/api/alerts`, `PUT /{id}/read`, `PUT /{id}/resolve`, `GET /thresholds`, `PUT /thresholds/{metric}` | Customer đọc theo phòng được phép; thao tác và cấu hình ngưỡng dành nhân viên |
| Thu hoạch | `/api/harvests`, `PUT /api/harvests/{id}/record` | Nhân viên ghi; Customer đọc theo quyền khay |
| IoT stream | `POST /api/iot/stream-ticket`, WebSocket `/ws/iot?ticket=...` | JWT để lấy ticket dùng một lần, hạn 30 giây; sự kiện theo quyền |

Các đường dẫn rút gọn trong cùng ô dùng chung prefix của nhóm. Endpoint nhập cảm biến HTTP là `/api/sensors`; không có `/api/sensors/ingest` hay prefix `/api/v1` trong bản này. DTO có cả snake_case và camelCase tùy API; dùng Swagger làm tham chiếu payload, đặc biệt kết quả cuối kỳ dùng `quantityKg`/`quality`.

## MQTT, cảnh báo và cập nhật Web

| Chiều dữ liệu | Topic |
|---|---|
| SENSOR → backend | `mushroom/telemetry/{deviceId}` |
| Thiết bị → backend | `mushroom/devices/{deviceId}/state` |
| Backend → FAN | `mushroom/devices/{deviceId}/commands` |
| FAN → backend | `mushroom/devices/{deviceId}/ack` |

Telemetry cần `device_id`, `message_id`, một chỉ số hoặc `readings` gồm 1–3 chỉ số TEMPERATURE/HUMIDITY/LIGHT. Topic phải khớp ID; thiết bị phải là SENSOR đã gán phòng. Backend suy phòng từ đăng ký, kiểm tra đơn vị/nguồn số đo và bỏ trùng theo ID bản tin. CO2 không được nhận trong luồng MQTT hiện tại.

Heartbeat cập nhật trạng thái; quá 60 giây thiếu heartbeat thì OFFLINE. Số đo quá 90 giây được đánh dấu cũ. Cảnh báo mở sau 2 mẫu ngoài dải và tự đóng sau 2 mẫu trong dải; thiếu ngưỡng hoặc lệch đơn vị không được đem so sánh như cấu hình hợp lệ. Ngưỡng cảnh báo theo chỉ số dùng chung toàn trại; thermostat là cấu hình riêng của FAN.

Lệnh FAN hỗ trợ `TURN_ON`, `TURN_OFF`, `CONFIG`; PENDING được lưu trước publish, ACK chờ tối đa 10 giây. Trạng thái cuối ACKED/FAILED/TIMEOUT được lưu vào lịch sử; lỗi trả 409/502/504 tương ứng điều kiện. WebSocket chỉ phát tín hiệu `refresh` sau commit để Web gọi lại REST theo quyền. Hợp đồng trao đổi đầy đủ và firmware ở [IoT README](../iot/README.md).

## Database và kiểm thử

Đọc [Dữ liệu và nâng cấp](../README.md#du-lieu) trước khi dùng database đã có. Hibernate `ddl-auto: update` không tự chạy các file migration SQL.

```powershell
# Từ backend-java/
mvn clean test
mvn package
```

Test dùng H2 PostgreSQL mode và MQTT tắt; kiểm tra auth/khóa đăng nhập, phân quyền, thuê/hoàn tất/vệ sinh, cảnh báo, schema/seed và nghiệp vụ IoT. Dockerfile đóng gói bằng `-DskipTests`, vì vậy build image thành công không xác nhận test đã chạy. Kiểm thử broker và PostgreSQL thật dùng stack riêng theo [hướng dẫn kiểm thử](../docs/testing/README.md).
