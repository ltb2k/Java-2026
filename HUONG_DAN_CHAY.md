# Chạy Java-2026 bằng Docker Compose

## Chuẩn bị

Bật Docker Desktop ở chế độ Linux containers. Mở PowerShell tại thư mục gốc `Java-2026`:

```powershell
docker compose version
if (-not (Test-Path .env)) { Copy-Item .env.example .env }
```

Điền `POSTGRES_PASSWORD` trong `.env` khi cài mới. Nếu dùng lại database, mật khẩu phải khớp với database đó; đổi biến môi trường không đổi mật khẩu của PostgreSQL đã khởi tạo.

Các biến tùy chọn: `JWT_SECRET`, `CORS_ORIGIN`, `VITE_API_URL` (mặc định `/api`), `DEMO_ACCOUNTS_ENABLED`. Compose đọc `.env` ở gốc để nội suy. Chạy Java bằng Maven/JAR không tự đọc file này.

## Khởi động

```powershell
docker compose config --quiet
docker compose up -d --build
docker compose ps
Invoke-RestMethod http://localhost:5001/health
```

PostgreSQL và backend phải báo `healthy`; frontend và mosquitto chạy. `/health` trả `status: ok`; `mqtt_connected` xác nhận kết nối broker, không kiểm tra cảm biến/thiết bị thật.

Mở [Web](http://localhost:3000). Tài khoản demo và mật khẩu khởi tạo xem [README](README.md#tài-khoản-demo-cục-bộ). Tài khoản đã tồn tại giữ mật khẩu cũ.

## Truy cập từ LAN và Mobile

Web: mở `http://<LAN_IP>:3000`. Mặc định Nginx proxy `/api` về backend nên trình duyệt không gọi localhost của thiết bị người dùng.

Mobile Android emulator dùng `http://10.0.2.2:5001/api`; điện thoại thật dùng `http://<LAN_IP>:5001/api`. Cho phép các cổng cần dùng qua Windows Firewall và dùng cùng mạng LAN. Flutter Web gọi thẳng API cần origin có trong `CORS_ORIGIN`; xem [Mobile README](mobile/README.md).

## Dừng và cập nhật

```powershell
docker compose stop
docker compose up -d

# Build lại riêng Web hoặc backend sau khi sửa mã
docker compose up -d --no-deps --build frontend
docker compose up -d --no-deps --build backend

docker compose logs --tail 100 postgres backend mosquitto frontend
```

`VITE_API_URL` được nhúng lúc build Web. Sửa biến này phải build lại frontend; đặt biến runtime cho Nginx không thay đổi bundle.

## Database mới và database đã có

- PostgreSQL giữ dữ liệu ở volume `backend-java_pgdata`. Hai script `database/schema.sql`, `database/seed.sql` chỉ tự chạy khi volume trống.
- Schema hiện tại dùng ID số, khớp entity Java; seed tạo phòng, hai khay, hai gói thuê, bốn thiết bị OFFLINE và ngưỡng nhiệt độ/độ ẩm. Backend tạo user demo nếu được bật. Ngưỡng LIGHT cần được thiết lập qua Web.
- Database Java đã có: Hibernate đang dùng `ddl-auto: update`; thay SQL init không cập nhật dữ liệu mẫu. Với database Java cũ thiếu LIGHT trong CHECK constraint, xem `database/migrations/20261130_add_light_sensor.sql`, sao lưu rồi áp dụng đúng database.
- Database Node.js cũ có `users.id` UUID và các bảng `cultivation_rooms/cultivation_trays`: không dùng trực tiếp với Java. Cần sao lưu và chuyển đổi riêng; repo chưa có migration UUID → Integer. Để thử cài mới mà giữ volume cũ, tạo Compose override đổi tên volume sang một tên mới.
- `20261011_add_active_rental_constraint.sql` chỉ dành cho schema Node.js cũ, không áp dụng đại trà lên Java có quan hệ nhiều khay.

Không chạy `docker compose down -v` trên database cần giữ: lệnh này xóa volume dữ liệu.

## Chạy riêng backend stack

File `backend-java/docker-compose.yml` chỉ chạy PostgreSQL, Mosquitto và backend, không có Web:

```powershell
cd backend-java
docker compose --env-file ../.env config --quiet
docker compose --env-file ../.env up -d --build
```

Dừng stack gốc trước khi chuyển vì hai file dùng chung tên container, network và volume. Dịch vụ backend trong file phụ có tên `backend-java`; trong file gốc là `backend`.

## Xử lý lỗi

```powershell
docker compose ps -a
docker compose logs --tail 100 postgres backend mosquitto frontend
netstat -ano
```

- Lỗi PostgreSQL authentication: đối chiếu mật khẩu trong `.env` với volume hiện có.
- Lỗi kiểu UUID/Integer hoặc thiếu cột legacy: kiểm tra schema/database đã dùng trước đây.
- Lỗi cổng: stack dùng 3000, 5001, 5433 (chỉ loopback), 1883 và 9001 trên máy host.
- Web cũ sau build: Ctrl+F5. API sai địa chỉ: kiểm tra `VITE_API_URL`, build lại Web.
- MQTT chưa nối: kiểm tra log mosquitto/backend; broker cục bộ cho phép anonymous, chỉ phù hợp môi trường phát triển tin cậy.
