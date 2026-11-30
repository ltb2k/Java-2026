# Rà soát develop — 30/11/2026

Phạm vi: cấu trúc mã Java/Web/Flutter/IoT và bản lưu trữ, endpoint/cấu hình tích hợp, schema/seed, README/hướng dẫn và Docker. Điểm bắt đầu là commit `769aa51`; kết quả dưới đây áp dụng cho mã sau rà soát và chỉnh sửa.

## Những điểm đã sửa

| Nhóm | Vấn đề và thay đổi |
|---|---|
| Tài liệu | Loại bỏ hướng dẫn chạy Node.js không còn đúng ở gốc; cập nhật cổng 5001, Swagger, Java 21, Node 24, Flutter/Dart, biến môi trường, tài khoản demo và luồng thuê/kết thúc chu kỳ |
| Bản lưu trữ | Đánh dấu rõ `java-rebuild/`, `web-admin/` là mã cũ; placeholder Mobile không phải ứng dụng đang dùng; phân biệt schema/port và script tạo Admin cũ |
| PostgreSQL | SQL init trước đây dùng UUID, bảng/cột của backend cũ, không khớp entity Java. Thay schema theo 16 bảng JPA, ID Integer/Long; seed tương ứng và chạy lại không nhân bản dữ liệu mẫu |
| Docker Web | Dùng Node 24 để build, `npm ci`, API mặc định `/api` qua Nginx thay vì gọi cứng localhost; bỏ biến runtime Vite không có tác dụng |
| Compose | Cho phép ghi đè CORS/API/demo qua `.env`; đồng bộ stack backend phụ, bổ sung healthcheck; dùng `printf`/`exec` khi chạy Mosquitto |
| Docker Java | Thêm `.dockerignore` tránh đưa `.env`/target/node_modules vào build context; bỏ profile prod không có cấu hình riêng |
| Auth | Đăng ký công khai luôn CUSTOMER, không nhận OPERATOR từ client; lỗi đăng nhập không rollback bộ đếm sai mật khẩu/khóa 15 phút |
| Quyền khách hàng | Kiểm tra đúng chủ hợp đồng khi đọc chi tiết khay/thu hoạch; chặn đọc nhật ký khay khác và giới hạn nhật ký vào chu kỳ hiện tại; API cảm biến yêu cầu phòng khách đang thuê; dashboard toàn trang trại chỉ dành nhân viên |
| Web Customer | Lấy cảm biến theo phòng có khay đang thuê; hiển thị tên phòng và trạng thái chưa thuê; đọc đúng `durationDays` của entity gói thuê |
| Web Admin | Hiển thị/sửa thời hạn gói theo `durationDays`, tránh dùng nhầm mặc định 30 ngày khi sửa gói 60 ngày |
| Web lint | Dọn 15 import React không dùng và phép gán thừa; thay đồng bộ state bằng effect bằng giá trị suy ra/draft theo dữ liệu, cập nhật state tải dữ liệu trong callback bất đồng bộ; giữ request và payload nghiệp vụ |
| Chạy cục bộ | Gỡ hướng dẫn deploy online, liên kết liên quan và địa chỉ Render viết cứng trong API/CORS; dùng cấu hình localhost/LAN |
| Demo | Thêm `DEMO_ACCOUNTS_ENABLED` để bật/tắt tạo user demo khi chạy thử; không tự sửa tài khoản đã có |

SQL init mới không phải migration dữ liệu cũ. Không xóa volume hoặc chuyển đổi database đang dùng trong lần rà soát này. Cấu hình/mật khẩu thực tế trong `.env` được giữ nguyên.

## Kết quả kiểm tra

| Kiểm tra | Kết quả |
|---|---|
| Maven test, Java 21 | **25 tests, 0 failures, 0 errors**; trước sửa có 19 tests |
| Maven package | Đóng gói thành công `backend-java-2.0.0.jar`, xác minh bước package dùng trong Dockerfile |
| SQL init/entity | Hibernate `validate` qua trên H2 PostgreSQL mode; seed chạy hai lần, số lượng phòng/khay/gói/thiết bị/ngưỡng không tăng |
| Kiểm thử hồi quy mới | Đăng ký giả role, truy cập khay/nhật ký/thu hoạch/cảm biến của khách khác, truy cập hợp lệ của chủ khay, khóa đăng nhập qua các transaction riêng |
| Web dependency/build | `npm ci` thành công; `npm run build` thành công |
| Web lint | **Đạt: 0 lỗi, 0 cảnh báo**; đã xử lý cả 29 lỗi trước đó, không tắt hoặc hạ mức các rule ESLint |
| Mobile analyze | **Không có vấn đề** trên Flutter 3.50.1/Dart 3.14.0 |
| Mobile tests | **14 tests passed** |
| Compose tĩnh | Ba file YAML parse được, không trùng key; build context, Dockerfile, mount SQL và tên dependency đều tồn tại |
| Tài liệu/diff | Các liên kết file cục bộ đã được kiểm tra sau khi gỡ hướng dẫn online; `git diff --check` đạt |
| Docker thực tế | **Chưa chạy được**: môi trường không có Docker CLI/daemon; chưa xác nhận pull image, build image, Nginx/Mosquitto runtime và khởi động PostgreSQL thật |

H2 không hỗ trợ expression index `lower(email)`, nên test schema bỏ riêng câu tạo index đó. Việc pass H2 không chứng minh toàn bộ hành vi PostgreSQL. Chưa biên dịch sketch Arduino hoặc kiểm thử trên ESP32 thật.

## Các điểm còn cần xử lý/kiểm chứng

- **Web UI:** lint và build đạt; chưa có bộ kiểm thử UI tự động để xác minh toàn bộ luồng với backend thật.
- **JWT hiện tại:** filter tin role/status trong token và chưa đọc lại trạng thái tài khoản ở mỗi request. Khóa tài khoản/đổi vai trò không thu hồi ngay token đã cấp; access token mặc định sống 8 giờ. Chưa có refresh/revoke endpoint.
- **Lịch sử lệnh thiết bị:** `DeviceController.getCommands` trả trực tiếp entity có liên kết `User`; cần DTO giới hạn trường và kiểm tra serialization với database thật. Trong `DeviceService`, nhánh FAILED/TIMEOUT lưu rồi ném runtime exception trong transaction nên có thể rollback bản ghi lịch sử; cần sửa và kiểm thử riêng luồng MQTT.
- **Phần cứng:** sketch hiện là HTTP legacy và chưa tương thích Java; hợp đồng MQTT/REST, các trường cần đổi và chức năng chưa có được ghi rõ trong [IoT README](../iot/README.md).
- **Môi trường cục bộ:** broker Compose anonymous và khóa JWT mặc định dành phát triển. Tắt tạo demo không xóa user demo đã tồn tại.
- **Nâng cấp database:** chưa có migration UUID → Integer; volume đã khởi tạo không chạy lại schema/seed. Migration LIGHT chỉ áp dụng database Java có các bảng tương ứng; migration active-rental cũ dành Node.js đơn khay.

Hướng dẫn kiểm thử container/thiết bị thật: [testing](testing/README.md). Hướng dẫn nâng cấp và giữ dữ liệu: [HUONG_DAN_CHAY](../HUONG_DAN_CHAY.md).
