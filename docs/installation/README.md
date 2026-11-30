# Cài đặt

Dùng stack hiện tại: PostgreSQL + Mosquitto + `backend-java/` + `frontend-web/`. Chạy từ thư mục gốc repo:

```powershell
if (-not (Test-Path .env)) { Copy-Item .env.example .env }
# Điền POSTGRES_PASSWORD trong .env nếu cài mới.
docker compose config --quiet
docker compose up -d --build
docker compose ps
Invoke-RestMethod http://localhost:5001/health
```

Mở [Web](http://localhost:3000). Đọc [hướng dẫn đầy đủ](../../HUONG_DAN_CHAY.md) về database hiện có, LAN, cập nhật và xử lý lỗi; [README](../../README.md) có tài khoản demo.

Schema/seed chỉ tự nạp trên volume trống. Volume `backend-java_pgdata` cần được giữ khi cập nhật. Database legacy UUID không chuyển đổi tự động thành schema Java.

Chạy riêng từng module: [backend](../../backend-java/README.md), [Web](../../frontend-web/README.md), [Mobile](../../mobile/README.md). Các hướng dẫn tập trung vào máy cục bộ và mạng LAN.
