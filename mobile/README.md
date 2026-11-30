# Mushroom Farm — Mobile khách hàng

Ứng dụng Flutter dùng trực tiếp backend Java `/api`, tương ứng các nghiệp vụ trong `frontend-web/src/pages/customer/CustomerPortal.jsx`. Đây là ứng dụng Mobile hiện tại trên nhánh `develop`; `java-rebuild/mobile/` chỉ là placeholder cũ.

## Chức năng

- Đăng ký tài khoản CUSTOMER, đăng nhập, khôi phục phiên và đăng xuất.
- Gói thuê đang hoạt động: giá VNĐ, thời hạn, mô tả; gửi yêu cầu 1–5 khay kèm ghi chú và tổng tiền dự kiến.
- Hợp đồng: trạng thái, ngày tạo/thời hạn, danh sách khay, ghi chú, lý do từ chối/hủy; hủy yêu cầu PENDING.
- Kích hoạt bằng mã liên kết một lần do nhân viên cấp. Backend kiểm tra chủ sở hữu, thời hạn và trạng thái.
- Báo cáo hợp đồng: nút lưu/chia sẻ file `hop-dong-ID.txt` khi API trả `report_available=true`. Android/iOS mở trình chia sẻ của hệ thống; lưu bằng ứng dụng nhận file có sẵn trên máy. Trình duyệt hỗ trợ tải file khi Web Share không khả dụng.
- Khay đang thuê: giống nấm, phòng, giai đoạn, số ngày sinh trưởng, nhật ký và cảm biến mới nhất theo đúng `room_id`.
- Cảnh báo môi trường, cập nhật họ tên và đổi mật khẩu.
- Kéo xuống để tải lại, hiển thị trạng thái rỗng/lỗi và nút thử lại. Không xóa phiên vì mất mạng; HTTP 401 yêu cầu đăng nhập lại.

Quy trình: gửi yêu cầu → nhân viên duyệt → phân bổ khay → khách nhập mã → hợp đồng ACTIVE và khay xuất hiện. Mobile không duyệt yêu cầu hoặc tự gán khay.

## Chạy

Yêu cầu Flutter 3.50 / Dart 3.14 (theo `pubspec.yaml`), backend đang hoạt động và Android SDK nếu chạy Android. Trên Windows, bật Developer Mode nếu Flutter báo thiếu quyền tạo symlink cho plugin.

```powershell
cd mobile
flutter pub get

# Android emulator
flutter run --dart-define=API_URL=http://10.0.2.2:5001/api

# Android thật: cùng LAN với máy backend, thay địa chỉ bên dưới
flutter run --dart-define=API_URL=http://192.168.1.100:5001/api

# iOS simulator trên macOS hoặc thử giao diện bằng Chrome
flutter run --dart-define=API_URL=http://localhost:5001/api
flutter run -d chrome --web-port=5173 --dart-define=API_URL=http://localhost:5001/api
```

`API_URL` chấp nhận cả URL gốc và URL kết thúc bằng `/api`, tự bỏ dấu `/` cuối. Mặc định Android dùng `10.0.2.2`; iOS simulator/web dùng `localhost`. Điện thoại thật phải truyền URL máy backend, không dùng localhost. Với Flutter Web, origin cần được backend cho phép CORS; cổng 5173 khớp cấu hình phát triển của dự án.

Android đã khai báo INTERNET và hỗ trợ HTTP nội bộ. iOS khai báo quyền mạng nội bộ; với server IP trên iPhone thật nên dùng HTTPS hợp lệ để đáp ứng ATS. Build iOS cần macOS/Xcode.

## API đang dùng

| Luồng | API |
|---|---|
| Tài khoản | POST `/auth/register`, POST `/auth/login`, GET/PUT `/auth/me`, PUT `/auth/change-password` |
| Gói thuê | GET `/packages` (công khai, lọc ACTIVE) |
| Thuê và hợp đồng | GET/POST `/rentals`, POST `/rentals/{id}/cancel`, POST `/rentals/link` |
| Báo cáo | GET `/rentals/{id}/report` (UTF-8, text/plain) |
| Khay | GET `/trays`, GET `/trays/{id}`, GET `/trays/{id}/growth-logs` |
| Môi trường | GET `/sensors/latest?room_id={id}`, GET `/alerts?limit=50` |

Gói thuê do backend trả entity với `durationDays`; mobile cũng chấp nhận `duration_days`. DTO khay/hợp đồng/nhật ký dùng snake_case; nhật ký hiển thị trường `stage`. Khách chỉ xem khay đang thuê, nhật ký chu kỳ hiện tại và cảm biến phòng có khay của mình; API cảm biến cần `room_id`. Các thao tác đánh dấu đã đọc/xử lý cảnh báo dành cho nhân viên không xuất hiện trên mobile khách hàng.

## Kiểm tra

```powershell
flutter analyze
flutter test
flutter build web
flutter build apk --debug --dart-define=API_URL=http://10.0.2.2:5001/api
```

Test API dùng MockClient để kiểm tra payload, header, UTF-8, xử lý lỗi và phiên; test widget kiểm tra đăng nhập/đăng ký màn hình 320px, khôi phục phiên/đăng xuất, form thuê và hợp đồng. Đây là kiểm thử độc lập, không thay thế kiểm thử thiết bị với backend thật.

Kiểm tra thủ công sau khi chạy backend: đăng ký/đăng nhập CUSTOMER → gửi thuê 2 khay kèm ghi chú → duyệt và phân bổ bằng web nhân viên → nhập mã trên mobile → kiểm tra khay/cảm biến/nhật ký → xem cảnh báo → tải/chia sẻ báo cáo khi hợp đồng hoàn tất. Kiểm tra thêm mã sai/hết hạn, mật khẩu sai, tắt mạng và phiên hết hạn.
