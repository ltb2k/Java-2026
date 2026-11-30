# Kiểm thử

Chạy từ gốc repository trừ các bước ghi rõ thư mục.

## Backend

Java 21 + Maven 3.9+:

```powershell
mvn -f backend-java/pom.xml clean test
```

Profile `test` dùng H2 PostgreSQL mode, không kết nối MQTT. Bao gồm auth, cảnh báo, thuê khay, security/controller, phân quyền khách hàng và kiểm tra SQL init/entity. Test schema bỏ riêng expression index PostgreSQL vì H2 không hỗ trợ; không xác minh được toàn bộ hành vi PostgreSQL bằng H2.

## Web

```powershell
cd frontend-web
npm ci
npm run build
npm run lint
```

Build và lint là hai kiểm tra khác nhau; cả hai cần chạy thành công. Kết quả kiểm tra ở [SOURCE_REVIEW](../SOURCE_REVIEW.md).

## Mobile

```powershell
cd mobile
flutter pub get
flutter analyze
flutter test
flutter build web
```

Test API/widget độc lập không thay thế chạy trên thiết bị; [Mobile README](../../mobile/README.md) có cấu hình URL và checklist chi tiết.

## Docker và tích hợp thật

```powershell
docker compose config --quiet
docker compose build
docker compose up -d
docker compose ps
Invoke-RestMethod http://localhost:5001/health
```

Thực hiện trên database thử nghiệm riêng:

1. Đăng nhập từng vai trò; kiểm tra quyền Web và API trực tiếp.
2. Thử đăng ký gửi role ADMIN/OPERATOR; kết quả vẫn phải CUSTOMER.
3. Tạo yêu cầu 2 khay → nhân viên duyệt/gán → khách nhập mã → khay ACTIVE.
4. Dùng Customer khác thử URL chi tiết khay/nhật ký/thu hoạch và cảm biến phòng; phải bị từ chối. Customer gọi API cảm biến phải truyền `room_id`.
5. Publish hai mẫu liên tiếp vượt ngưỡng đã cấu hình → cảnh báo mở; mẫu bình thường → tự resolve. Gửi lại `message_id` để kiểm tra bỏ trùng.
6. Gửi lệnh thiết bị với ACK thật rồi thử không ACK để kiểm tra timeout.
7. Ghi kết quả từng khay, xác nhận vệ sinh, tải báo cáo hợp đồng hoàn tất trên Web/Mobile.
8. Mở Web bằng IP LAN từ thiết bị khác; API phải đi qua cùng origin `/api`.

Không dùng số lượng test ghi cứng làm tiêu chí đạt; xem kết quả lệnh trên phiên bản mã đang kiểm tra.
