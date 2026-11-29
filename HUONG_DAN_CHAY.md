# Chạy Java-2026 bằng Docker Compose trên Windows

## 1. Chuẩn bị tại thư mục gốc

Mở Docker Desktop ở chế độ Linux containers. Mở PowerShell tại thư mục `Java-2026` chứa `docker-compose.yml`, `backend-java/`, `frontend-web/` và `database/`. Chạy các lệnh dưới đây trong cùng thư mục.

```powershell
docker compose version
if (-not (Test-Path .env)) { Copy-Item .env.example .env }
```

Khi cài mới, đặt `POSTGRES_PASSWORD` trong file `.env` trước lần khởi động đầu tiên. Nếu đã có cơ sở dữ liệu, dùng cấu hình khớp với mật khẩu PostgreSQL hiện tại. Mật khẩu đăng nhập Web thuộc từng tài khoản ứng dụng.

## 2. Khởi động và kiểm tra

```powershell
docker compose up -d --build
docker compose ps
```

Chờ `postgres` và `backend` báo `healthy`, còn `mosquitto` và `frontend` báo `Up`. Sau đó kiểm tra Backend từ PowerShell trên máy chạy Docker.

```powershell
Invoke-RestMethod http://localhost:5001/health
```

Khi Backend sẵn sàng, phản hồi có `status` bằng `ok`. Trường `mqtt_connected` cho biết Backend đã kết nối với broker MQTT hay chưa.

## 3. Đăng nhập trên Web

Mở [giao diện Web](http://localhost:3000), nhập email trong bảng và mật khẩu hiện tại của tài khoản, rồi chọn **Đăng nhập**. Để kiểm tra vai trò tiếp theo, chọn **Đăng xuất** trước khi nhập tài khoản khác.

| Vai trò | Email | Màn hình sau khi đăng nhập |
|---|---|---|
| Admin | `admin@mushroom.local` | Giám sát IoT với quyền Quản trị viên |
| Operator | `operator@mushroom.local` | Giám sát IoT với quyền Nhân viên vận hành |
| Customer | `customer@mushroom.local` | Cổng Khách thuê |

## 4. Dừng, chạy lại và cập nhật Web

```powershell
# Tạm dừng các dịch vụ
docker compose stop

# Chạy lại với dữ liệu hiện có
docker compose up -d

# Sau khi sửa frontend-web, build và thay riêng container Web
docker compose up -d --no-deps --build frontend
```

PostgreSQL lưu dữ liệu tại volume `backend-java_pgdata`. Các tập lệnh `database/schema.sql` và `database/seed.sql` chỉ chạy khi PostgreSQL khởi tạo thư mục dữ liệu trống. Giữ volume này khi dừng hoặc cập nhật ứng dụng.

## 5. Khi Web hoặc Backend chưa phản hồi

```powershell
docker compose ps -a
docker compose logs --tail 50 postgres backend mosquitto frontend
```

- Nếu Backend đang chờ PostgreSQL, kiểm tra trạng thái `postgres` và log của hai dịch vụ. Nếu log báo lỗi xác thực PostgreSQL, đối chiếu cấu hình trong `.env` với cơ sở dữ liệu đang dùng.
- Nếu Docker báo cổng đã bị chiếm, dùng `netstat -ano` để xác định tiến trình đang nghe trên cổng mà Docker nêu. Compose sử dụng các cổng máy chủ `3000` (Web), `5001` (Backend), `5433` (PostgreSQL), `1883` và `9001` (MQTT).
- Nếu Web vẫn hiển thị giao diện cũ sau khi build, mở [Web](http://localhost:3000) và nhấn **Ctrl + F5** để tải lại.
