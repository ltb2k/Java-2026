# Bản Express + React cũ — lưu tham khảo

Thư mục `java-rebuild/` lưu backend Express/PostgreSQL và giao diện React trước bản Java. Không tham gia stack Docker ở gốc. Dự án hiện tại dùng [README tổng](../README.md), [backend-java](../backend-java/README.md), [frontend-web](../frontend-web/README.md), [Mobile](../mobile/README.md) và [firmware ESP32](../iot/README.md).

| Thư mục | Nội dung thực tế |
|---|---|
| `backend/` | Express, JWT; route auth/dashboard/sensors/devices/trays/alerts; cổng mặc định 5000 |
| `web-admin/` | React/Vite; API mặc định `http://localhost:5000/api` |
| `database/` | Schema số SERIAL và seed giản lược của Express; thiếu nhiều bảng/cột/ràng buộc của Java hiện tại |
| `docs/` | Ghi chú kiến trúc/cài đặt bản lưu trữ |
| `mobile/`, `iot/esp32/` | Placeholder cũ, không có ứng dụng/firmware hiện tại |

Nếu nghiên cứu chạy riêng, dùng database/volume thử nghiệm riêng. Compose tại đây chỉ chạy PostgreSQL, host 5433, user/password `postgres/postgres`, database `mushroom_iot`; container `mushroom-postgres` trùng tên stack chính nên không chạy đồng thời. `.env.example` của backend cũ ghi port 5432; phải điều chỉnh theo cổng host thực tế khi dùng Compose này.

Script `create-admin` thuộc backend cũ và đặt lại tài khoản mẫu bằng mật khẩu trong script; không dùng để khởi tạo backend Java hoặc chạy lên database đang dùng. Luồng toggle thiết bị cũ chỉ cập nhật database, không tương đương luồng FAN/MQTT/ACK hiện tại.
