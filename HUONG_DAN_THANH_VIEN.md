# Hướng dẫn thành viên

## Bắt đầu

Chạy stack theo [hướng dẫn Docker](HUONG_DAN_CHAY.md), mở [Web cục bộ](http://localhost:3000) hoặc `http://<LAN_IP>:3000`. Tài khoản demo và mật khẩu khởi tạo ở [README](README.md#tài-khoản-demo-cục-bộ); backend chỉ tạo tài khoản còn thiếu, không đổi mật khẩu cũ.

## Vai trò và luồng sử dụng

| Vai trò | Công việc |
|---|---|
| ADMIN | Tài khoản, gói thuê và toàn bộ nghiệp vụ vận hành |
| OPERATOR | Phòng/khay, thiết bị, ngưỡng/cảnh báo, duyệt/gán khay, sinh trưởng và thu hoạch |
| CUSTOMER | Gói thuê, yêu cầu thuê, mã liên kết, khay của mình, môi trường/cảnh báo, hồ sơ và báo cáo |

Đăng ký trên Web luôn tạo CUSTOMER; Web đăng nhập sau khi đăng ký thành công. Mobile chỉ nhận tài khoản CUSTOMER.

Luồng thuê: khách chọn gói, yêu cầu 1–5 khay → nhân viên duyệt → gán khay và cấp mã 24 giờ → khách nhập mã → hợp đồng ACTIVE. Khi kết thúc chu kỳ, nhân viên ghi kết quả và xác nhận vệ sinh; khách tải báo cáo khi `report_available=true`.

Khách chỉ xem khay đang thuê và cảm biến phòng tương ứng. API cảm biến của Customer cần `room_id`. Đăng xuất trước khi thử tài khoản khác.

## Phát triển

Dùng `backend-java/`, `frontend-web/`, `mobile/`, `iot/`. `web-admin/` và `java-rebuild/` ở gốc là bản cũ, không phải Web/backend của stack hiện tại. Xem README từng module và [hướng dẫn kiểm thử](docs/testing/README.md).

Backend Java mặc định chạy cổng 5001. Web Docker dùng proxy `/api`; thiết bị cùng LAN mở `http://<LAN_IP>:3000`. Xem [hướng dẫn chạy](HUONG_DAN_CHAY.md) để cấu hình cục bộ.
