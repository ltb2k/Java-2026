# Mobile Customer — Mushroom Farm

Ứng dụng Flutter hiện tại nằm trong `mobile/`, gọi trực tiếp backend Java dưới `/api`. Mobile chỉ dành cho **CUSTOMER**; tài khoản ADMIN/OPERATOR dùng [Web chính](../frontend-web/README.md).

## Chức năng hiện có

- Đăng ký/đăng nhập, khôi phục phiên, đăng xuất; HTTP 401 yêu cầu đăng nhập lại, mất mạng tạm thời không xóa phiên đã lưu.
- Xem gói ACTIVE, giá VNĐ/thời hạn/mô tả; gửi yêu cầu thuê 1–5 khay, ghi chú và tổng tiền dự kiến.
- Xem hợp đồng/trạng thái/danh sách khay/lý do từ chối hoặc hủy; hủy yêu cầu còn PENDING.
- Nhập mã liên kết dùng một lần, hạn 24 giờ, để kích hoạt đúng hợp đồng của tài khoản.
- Xem khay đang thuê, giống nấm, phòng, giai đoạn/ngày sinh trưởng, nhật ký chu kỳ hiện tại và số đo mới nhất theo `room_id`.
- Xem cảnh báo được phép, cập nhật họ tên và đổi mật khẩu.
- Khi hợp đồng có `report_available=true`, tải nội dung TXT UTF-8 và chia sẻ/lưu `hop-dong-ID.txt` qua chức năng của nền tảng.
- Kéo xuống/nút làm mới, màn hình rỗng/lỗi và thử lại. Hiện chưa kết nối WebSocket, không có thông báo push nền.

Mobile không duyệt/gán khay hoặc điều khiển thiết bị. Không có camera live, thanh toán hoặc giao hàng trong ứng dụng hiện tại. Phạm vi và quy trình đầy đủ xem [README tổng](../README.md#su-dung).

## Chuẩn bị và chạy

Cần Flutter có Dart đáp ứng **`^3.14.0`** theo [pubspec.yaml](pubspec.yaml), backend đang chạy và công cụ cho thiết bị đích. Android cần Android SDK/emulator hoặc điện thoại; build iOS cần macOS/Xcode. Trên Windows, bật Developer Mode nếu Flutter báo thiếu quyền symlink plugin.

```powershell
# Từ gốc repository
cd mobile
flutter --version
flutter doctor
flutter pub get

# Android emulator
flutter run --dart-define=API_URL=http://10.0.2.2:5001/api

# Điện thoại Android thật: thay bằng IPv4 máy chạy backend
flutter run --dart-define=API_URL=http://192.168.1.100:5001/api

# iOS simulator trên macOS
flutter run --dart-define=API_URL=http://localhost:5001/api

# Thử bằng Chrome, dùng origin đã có trong CORS mặc định
flutter run -d chrome --web-port=5173 --dart-define=API_URL=http://localhost:5001/api
```

Các lệnh `flutter run` là phương án thay thế theo thiết bị, không cần chạy liên tiếp. Không để Vite chiếm cổng 5173 khi chọn lệnh Chrome này.

`API_URL` được truyền lúc run/build; chấp nhận URL gốc hoặc có hậu tố `/api`, tự bỏ dấu `/` cuối. Mặc định Android dùng `10.0.2.2`, nền tảng khác dùng `localhost`. Điện thoại thật phải truyền IP/hostname của backend, không dùng localhost. Flutter Web cần origin được cho phép bởi `CORS_ORIGIN`; điện thoại và backend cần mạng/firewall cho phép cổng 5001.

Android đã khai báo INTERNET và cho phép HTTP. iOS có quyền mạng nội bộ và `NSAllowsLocalNetworking`; với server IP trên iPhone thật nên dùng HTTPS hợp lệ để đáp ứng ATS.

## API đang dùng

Các đường dẫn dưới đây đặt sau prefix `/api`:

| Luồng | Endpoint |
|---|---|
| Tài khoản | `POST /auth/register`, `POST /auth/login`, `GET/PUT /auth/me`, `PUT /auth/change-password` |
| Gói | `GET /packages`, lọc ACTIVE trong ứng dụng |
| Thuê/hợp đồng | `GET/POST /rentals`, `POST /rentals/{id}/cancel`, `POST /rentals/link` |
| Báo cáo | `GET /rentals/{id}/report` |
| Khay/nhật ký | `GET /trays`, `GET /trays/{id}`, `GET /trays/{id}/growth-logs` |
| Môi trường/cảnh báo | `GET /sensors/latest?room_id={id}`, `GET /alerts?limit=50` |

Backend lọc theo chủ sở hữu và lease ACTIVE. Cảm biến cần `room_id` có khay đang thuê; nhật ký chỉ thuộc chu kỳ hiện tại. Mobile không có thao tác đánh dấu đọc/xử lý cảnh báo dành cho nhân viên.

## Mã nguồn và kiểm thử

`lib/main.dart` xử lý khôi phục phiên, `lib/services/api_service.dart` xử lý URL/JWT/HTTP/UTF-8/lỗi, `lib/screens/` chứa đăng nhập, trang chủ, gói thuê, hợp đồng, chi tiết khay, cảnh báo và hồ sơ. `lib/models/` và `lib/widgets/` chứa mô hình/hiển thị dùng chung. Phiên được lưu bằng SharedPreferences, báo cáo chia sẻ bằng Share Plus.

```powershell
# Từ mobile/
flutter analyze
flutter test
flutter build web
flutter build apk --debug --dart-define=API_URL=http://10.0.2.2:5001/api
```

Test dùng MockClient/widget để kiểm tra payload, header, phiên, UTF-8, lỗi và các luồng giao diện; không thay thế thử thiết bị với backend thật. Kịch bản cần thử: đăng ký → yêu cầu 2 khay → nhân viên gán trên Web → nhập mã → xem khay/cảm biến/nhật ký → chốt hợp đồng trên Web → tải/chia sẻ báo cáo. Kiểm tra thêm mã sai/hết hạn, mất mạng và phiên hết hạn theo [hướng dẫn kiểm thử](../docs/testing/README.md).
