# Bản Node.js cũ — chỉ để tham khảo

Thư mục này lưu phiên bản Express/PostgreSQL + React trước backend Java. Không nằm trong stack Docker hiện tại trên `develop`. Để chạy dự án chính, dùng [README gốc](../README.md) và [hướng dẫn Docker](../HUONG_DAN_CHAY.md).

## Nội dung

- `backend/`: Express, JWT, route auth/dashboard/sensors/devices/trays/alerts; mặc định cổng 5000.
- `web-admin/`: React/Vite, mặc định API `http://localhost:5000/api`.
- `database/`: schema/seed cũ của bản Express; không thay thế SQL hiện tại ở gốc repo.
- `mobile/`, `iot/esp32/`: tài liệu khởi tạo cũ, không phải ứng dụng Flutter đang dùng ở `../mobile/`.

## Nếu cần chạy riêng bản lưu trữ

Dùng database/volume thử nghiệm riêng và dừng stack hiện tại trước. Compose trong thư mục này chỉ chạy PostgreSQL: host **5433**, container 5432, user/password `postgres/postgres`, DB `mushroom_iot`. Tên container `mushroom-postgres` trùng với stack gốc.

`.env.example` của backend cũ còn ghi host port 5432; nếu chạy với Compose tại đây phải đổi `DATABASE_URL=postgresql://postgres:postgres@localhost:5433/mushroom_iot`. Cài dependency và chạy các lệnh trong đúng thư mục `java-rebuild/backend`, không tạo thư mục `backend/` ở gốc repo.

Script `npm run create-admin` thuộc riêng backend cũ; nó đặt lại tài khoản demo với mật khẩu ghi cứng trong script. Không chạy script đó trên database dùng chung/production hoặc dùng nó cho bản Java. Hướng dẫn chi tiết cũ không phải bằng chứng chức năng hiện tại đã hoàn thành.
