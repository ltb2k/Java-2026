# Tài khoản thành viên

## Đăng nhập trên máy chạy Docker

1. Mở PowerShell ở thư mục gốc `Java-2026`. Chuẩn bị file `.env` theo [hướng dẫn chạy](HUONG_DAN_CHAY.md), rồi chạy `docker compose up -d --build`.
2. Chạy `docker compose ps`. Khi Backend báo `healthy` và Web báo `Up`, mở [giao diện Web](http://localhost:3000).
3. Nhập email theo vai trò và mật khẩu hiện tại của tài khoản, rồi chọn **Đăng nhập**. Chọn **Đăng xuất** trước khi thử vai trò khác.

| Vai trò | Email |
|---|---|
| Admin | `admin@mushroom.local` |
| Operator | `operator@mushroom.local` |
| Customer | `customer@mushroom.local` |

## Đăng ký tài khoản khách hàng

Trên Web, chọn **Đăng ký Khách hàng**. Nhập họ tên, email, mật khẩu (ít nhất 6 ký tự) và xác nhận mật khẩu. Chọn **Đăng ký tài khoản Khách hàng**. Khi đăng ký thành công, Web tự đăng nhập và mở Cổng Khách thuê.

## Đưa lên mạng

Cấu hình `DATABASE_URL`, `JWT_SECRET` và `CORS_ORIGIN` cho Backend. Khi build Web, đặt `VITE_API_URL` theo địa chỉ Backend đã triển khai. Giữ file `.env` và thông tin xác thực ngoài Git. Xem [hướng dẫn triển khai](DEPLOY_ONLINE.md).
