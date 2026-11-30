# Backend Java — Mushroom IoT

Java 21, Maven 3.9+, Spring Boot 3.3.5; Spring Web/Security/Data JPA/Validation, PostgreSQL, JJWT 0.12.6, Paho MQTT 1.2.5 và Springdoc 2.6.0. Các phiên bản lấy từ [pom.xml](pom.xml).

## Cấu trúc

`src/main/java/vn/edu/mushroom/` gồm `config`, `controller`, `dto/request`, `dto/response`, `entity`, `repository`, `service`, `exception`. Cấu hình chính ở `src/main/resources/application.yml`; cấu hình H2 của test ở `src/test/resources/application-test.yml`.

Entity Java dùng ID Integer/Long. Schema khởi tạo tương ứng ở [database/schema.sql](../database/schema.sql); schema của các bản Node.js cũ không đầy đủ cho entity Java.

## Chạy cùng Docker

Từ thư mục gốc repo:

```powershell
docker compose up -d --build
```

Chỉ chạy PostgreSQL, MQTT và backend bằng file Compose trong thư mục này:

```powershell
# Đang ở backend-java/, đã chuẩn bị ../.env
docker compose --env-file ../.env up -d --build
```

Hai stack dùng chung container/network/volume nên không chạy đồng thời. Xem [hướng dẫn Docker](../HUONG_DAN_CHAY.md).

## Chạy Java trực tiếp

Từ gốc repo, khởi động hạ tầng trước:

```powershell
docker compose up -d postgres mosquitto
cd backend-java
$env:PORT = "5001"
$env:DATABASE_URL = "jdbc:postgresql://localhost:5433/mushroom_iot"
$env:DATABASE_USER = "mushroom"
$env:DATABASE_PASSWORD = "<mật khẩu PostgreSQL hiện tại>"
$env:MQTT_BROKER_URL = "tcp://localhost:1883"
mvn spring-boot:run
```

Hoặc `mvn package`, rồi `java -jar target/backend-java-2.0.0.jar`. Đảm bảo `JAVA_HOME` trỏ đến JDK 21.

`.env.example` liệt kê cấu hình tham khảo; Spring Boot/Maven/JAR **không tự nạp file .env**. Cần export biến trong terminal hoặc cấu hình IDE. `SPRING_DATASOURCE_URL/USERNAME/PASSWORD` ưu tiên hơn `DATABASE_URL/USER/PASSWORD`. Nếu bỏ trống `MQTT_BROKER_URL`, backend vẫn chạy nhưng MQTT tắt.

Các biến khác: `JWT_SECRET`, `CORS_ORIGIN`, `DEMO_ACCOUNTS_ENABLED`. Tài khoản demo và quy tắc khởi tạo ở [README gốc](../README.md#tài-khoản-demo-cục-bộ). Cấu hình chạy cục bộ lấy từ các biến môi trường trong terminal hoặc Compose.

## API và phân quyền

API nghiệp vụ dùng prefix `/api`, JWT qua `Authorization: Bearer <token>`. Access token có hạn 8 giờ. Backend trả refresh token nhưng chưa có endpoint refresh; cần đăng nhập lại khi phiên hết hạn.

| Module | API/Quyền |
|---|---|
| Health/docs | `GET /`, `GET /health`, `/swagger-ui/index.html`, `/v3/api-docs` công khai; `/api/docs` chuyển hướng Swagger |
| Auth | `POST /api/auth/register/login/verify-email` công khai; đăng ký luôn CUSTOMER; hồ sơ/đổi mật khẩu cần JWT |
| Dashboard, phòng, thiết bị, ngưỡng | ADMIN/OPERATOR |
| Khay | Customer chỉ khay đang thuê; ghi/sửa/xóa/chuyển giai đoạn: ADMIN/OPERATOR |
| Sinh trưởng | `GET /api/trays/{id}/growth-logs`; Customer chỉ nhật ký chu kỳ thuê hiện tại |
| Gói thuê | GET công khai; tạo/sửa/xóa: ADMIN |
| Thuê | CUSTOMER tạo/liên kết; nhân viên duyệt/từ chối/gán; đọc/hủy theo quyền và trạng thái |
| Kết thúc chu kỳ | Nhân viên: POST `/api/rentals/{id}/trays/{trayId}/result`, POST `.../clean` |
| Báo cáo | CUSTOMER chủ hợp đồng: GET `/api/rentals/{id}/report`, text/plain UTF-8 khi đã hoàn tất |
| Cảm biến | POST `/api/sensors`: nhân viên; GET `latest/history`: Customer cần `room_id` có khay đang thuê |
| Cảnh báo | GET lọc theo quyền; đọc/xử lý và cấu hình ngưỡng: nhân viên |
| Thu hoạch | Đọc theo quyền; lập kế hoạch/ghi sản lượng: nhân viên |
| Người dùng | ADMIN |

Chi tiết payload, query parameter và response xem Swagger; không dùng endpoint `/api/sensors/ingest` hoặc prefix `/api/v1`.

## MQTT

- Nhận telemetry: `mushroom/telemetry/#`, chỉ số `TEMPERATURE`, `HUMIDITY`, `LIGHT`; CO2 hỗ trợ dữ liệu cũ.
- Nhận một mẫu `{"room_id":1,"sensor_type":"LIGHT","value":250,"unit":"lux","message_id":"sample-1"}` hoặc danh sách `readings`.
- `message_id` dùng để bỏ bản tin trùng ở tầng service.
- Lệnh: `mushroom/devices/{deviceId}/commands`; ACK: `mushroom/devices/{deviceId}/ack`, cùng `command_id`. Chờ tối đa 10 giây.
- Ngưỡng nằm trong `env_thresholds`; 2 mẫu liên tiếp ngoài ngưỡng mở cảnh báo; bình thường tự resolve. Seed không đặt sẵn ngưỡng LIGHT.

## Kiểm thử

```powershell
mvn clean test
mvn package
```

Test dùng profile `test`, H2 PostgreSQL mode và không kết nối MQTT. Có kiểm tra phân quyền khách hàng và đối chiếu SQL init với entity bằng Hibernate `validate`. H2 không thay thế kiểm thử PostgreSQL/MQTT thật; Dockerfile bỏ qua test khi đóng gói nên phải chạy test riêng trước build image.
