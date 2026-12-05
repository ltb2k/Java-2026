# Kiến trúc hệ thống hiện tại

Stack chính gồm `backend-java/`, `frontend-web/`, `mobile/`, `database/` và `iot/`. [README tổng](../../README.md) mô tả chức năng, hướng dẫn sử dụng và giới hạn; tài liệu này tập trung vào luồng dữ liệu và trách nhiệm từng phần.

## Thành phần và kết nối

```mermaid
flowchart LR
    Web[React Web] -->|API và WebSocket| Proxy[Nginx / Vite proxy]
    Proxy --> Java[Spring Boot]
    Mobile[Flutter Customer] -->|REST API /api| Java
    Java --> DB[(PostgreSQL)]
    Sensor[ESP32 SENSOR] -->|telemetry và heartbeat| MQTT[Mosquitto]
    MQTT --> Java
    Java -->|commands| MQTT
    MQTT --> Fan[ESP32 FAN]
    Fan -->|ACK và heartbeat| MQTT
    Java -->|refresh sau commit| Proxy
```

Compose gốc publish Web 3000, Java 5001, PostgreSQL loopback 5433, MQTT 1883 và MQTT over WebSocket 9001. Nginx phục vụ React tại cổng container 80, proxy `/api/` và `/ws/` đến `backend:5001`. Vite phát triển chạy 5173 và proxy cùng hai đường dẫn. Flutter gọi API trực tiếp; không đi qua Nginx khi dùng URL cổng 5001.

WebSocket nghiệp vụ `/ws/iot` dùng backend 5001 hoặc proxy Web 3000/5173. Cổng 9001 là giao thức MQTT over WebSocket của broker, không phải kênh refresh Web.

## Backend và phân quyền

Backend đi theo controller → service → repository/JPA. Controller nhận/validate request và giới hạn vai trò; service kiểm tra trạng thái nghiệp vụ, quyền sở hữu và giao dịch. JWT dùng Bearer header; BCrypt băm mật khẩu. Ba vai trò là ADMIN, OPERATOR, CUSTOMER.

- ADMIN quản lý tài khoản/gói và dùng mọi chức năng vận hành.
- OPERATOR quản lý trang trại, thuê, cảm biến/ngưỡng/cảnh báo, thiết bị, sinh trưởng và thu hoạch.
- CUSTOMER xem hợp đồng của mình, khay có hợp đồng ACTIVE và cảm biến/cảnh báo theo phòng được phép; không điều khiển thiết bị.
- Hồ sơ, khay/nhật ký, cảm biến, thu hoạch và báo cáo còn có kiểm tra quyền trong service/repository; việc ẩn tab trên Web không thay thế kiểm tra tại API.

Endpoint/payload xem [Backend README](../../backend-java/README.md). Các màn hình Customer Web và Mobile khác nhau; không suy chức năng giao diện từ việc API đã tồn tại.

## Mô hình dữ liệu

Schema chính là [database/schema.sql](../../database/schema.sql), ID số Integer/Long:

| Nhóm | Bảng | Quan hệ/nội dung |
|---|---|---|
| Tài khoản | `users` | Vai trò, trạng thái, mật khẩu băm, khóa đăng nhập |
| Trang trại | `rooms`, `trays` | Khay thuộc phòng, thông tin giống/giai đoạn/ngày, cờ lưu trữ và chờ vệ sinh |
| Thuê | `rental_packages`, `rentals`, `rental_trays`, `link_codes` | Khách/gói/hợp đồng; nhiều khay trên hợp đồng; mã dùng một lần |
| Kết quả chu kỳ | `rental_tray_outcomes`, `growth_logs` | Kết quả từng khay và nhật ký gắn chu kỳ; báo cáo chốt lưu trong `rentals.completion_report` |
| Thiết bị | `devices`, `device_commands` | Phòng, heartbeat, mức GPIO, cấu hình AUTO; lịch sử lệnh/ACK/trạng thái |
| Môi trường | `sensor_readings`, `env_thresholds`, `consecutive_violations`, `alerts` | Số đo theo phòng/thiết bị, nguồn/đơn vị/ID bản tin, ngưỡng toàn trại và chuỗi mẫu cảnh báo |
| Thu hoạch | `harvests` | Kế hoạch, ngày thực tế, sản lượng/chất lượng, nhân viên ghi nhận |

`rentals.tray_id` vẫn là khay chính, còn `rental_trays` lưu tập khay được gán. Cần xét cả quan hệ nhiều khay khi kiểm tra quyền và trạng thái; index legacy trên riêng `tray_id` không mô tả toàn bộ luồng thuê Java.

SQL init chỉ chạy trên volume mới. Hibernate hiện `ddl-auto: update`; migration SQL thực hiện riêng, không có bộ chạy Flyway/Liquibase. Xem [Dữ liệu và nâng cấp](../../README.md#du-lieu).

## Luồng thuê, sinh trưởng và kết thúc chu kỳ

Khách gửi yêu cầu PENDING; nhân viên duyệt rồi phân bổ đúng số khay, hoặc phân bổ trực tiếp từ PENDING theo service. Gán khay tạo ASSIGNED và mã 24 giờ. Khách dùng mã đúng chủ sở hữu để ACTIVE, bắt đầu thời hạn thuê và ghi nhật ký chu kỳ. Khay khi đó RENTED.

Nhân viên cập nhật giai đoạn theo chiều tiến, ghi kế hoạch/sản lượng thu hoạch. Ghi thu hoạch chuyển giai đoạn HARVESTED, chưa đóng hợp đồng. Chốt đủ kết quả từng khay mới tạo báo cáo TXT và chuyển hợp đồng COMPLETED; các khay MAINTENANCE chờ vệ sinh. Xác nhận vệ sinh đưa khay chưa lưu trữ về AVAILABLE/PREPARATION/ngày 1. Service không tự đóng hợp đồng theo ngày hết hạn.

## Luồng IoT và cập nhật Web

1. Board publish telemetry QoS 1, không retain, topic gắn ID SENSOR. Backend so topic với `device_id`, tra phòng của thiết bị và kiểm tra dữ liệu. Batch nhận tối đa 3 chỉ số; khóa bản ghi thiết bị cùng unique `message_id` giúp xử lý bản tin lặp.
2. Mỗi số đo được lưu và đánh giá với ngưỡng đúng đơn vị. Hai mẫu ngoài dải mở cảnh báo, hai mẫu trong dải tự đóng; chuỗi bị ngắt nếu mẫu trước quá 90 giây. Ngưỡng dùng chung theo chỉ số toàn trại.
3. Heartbeat 15 giây cập nhật thiết bị; backend kiểm tra thiết bị cũ theo chu kỳ 5 giây, đánh dấu OFFLINE nếu quá 60 giây. Số đo mới nhất quá 90 giây được đánh dấu cũ; không tự biến thành số đo mới/0.
4. Lệnh FAN lưu PENDING trước khi publish; chờ ACK ngoài giao dịch giữ khóa. ACK phải đúng thiết bị/lệnh và xác nhận GPIO. Trạng thái cuối được commit cả khi HTTP trả FAILED/TIMEOUT; lệnh PENDING bị gián đoạn được xử lý lại theo lịch.
5. Sự kiện sau transaction commit phát `refresh` qua WebSocket. Client lấy ticket một lần hạn 30 giây bằng JWT, kết nối `/ws/iot`, rồi gọi lại REST. Customer chỉ nhận sự kiện phòng có thuê ACTIVE; Web polling thêm mỗi 5 giây. Mobile hiện tải theo màn hình/làm mới.

Thermostat chạy trên ESP32 với hai ngưỡng bật/tắt và cấu hình lưu NVS. Lệnh thủ công ưu tiên 5 phút. Firmware kiểm tra đồng hồ, hạn lệnh và sequence chống phát lại; mất MQTT/nhiệt độ mới thì đưa đầu ra OFF. Xem [IoT README](../../iot/README.md) để biết schema bản tin và giới hạn phần cứng.

## Phần lưu tham khảo

`java-rebuild/` là Express + React cũ; `web-admin/` là giao diện cũ gọi API khác hợp đồng Java. Hai phần này không tham gia Compose gốc. Không gộp các route camera, thời tiết, giao dịch hay CSV của giao diện cũ vào danh sách tính năng đã hoàn thành của hệ thống hiện tại.
