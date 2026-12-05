# Mushroom IoT — Hệ thống quản lý nuôi trồng và cho thuê khay nấm

Mushroom IoT kết hợp quản lý trang trại, cho khách hàng thuê khay nấm và giám sát môi trường bằng ESP32. Hệ thống hiện có backend Java, Web cho ba vai trò, ứng dụng Flutter cho khách hàng và firmware cảm biến/điều khiển quạt qua MQTT.

README này là điểm bắt đầu chung, đối chiếu với mã nguồn trong repository ngày **05/12/2026**. Tình trạng thử nghiệm phần cứng được dẫn từ báo cáo ngày 04/12/2026; có chức năng trong code không đồng nghĩa đã nghiệm thu trên thiết bị thật.

## Mục lục

- [Hệ thống đã có gì](#he-thong-da-co)
- [Kiến trúc và cấu trúc repository](#kien-truc)
- [Chạy nhanh bằng Docker](#chay-docker)
- [Tài khoản demo cục bộ](#tài-khoản-demo-cục-bộ)
- [Hướng dẫn sử dụng](#su-dung)
- [Dữ liệu và nâng cấp](#du-lieu)
- [Phát triển từng thành phần](#phat-trien)
- [Kiểm thử và mức độ xác minh](#kiem-thu)
- [Giới hạn hiện tại](#gioi-han)
- [Xử lý lỗi thường gặp](#xu-ly-loi)
- [Tài liệu chi tiết](#tai-lieu)

<a id="he-thong-da-co"></a>
## Hệ thống đã có gì

| Nhóm chức năng | Nội dung đã triển khai | Nơi sử dụng |
|---|---|---|
| Tài khoản và phân quyền | Đăng ký CUSTOMER, đăng nhập JWT, kiểm tra phiên; hồ sơ và đổi mật khẩu qua API; khóa đăng nhập 15 phút sau 5 lần sai | Web, Mobile, API |
| Quản trị người dùng | Danh sách, tìm kiếm, tạo/cập nhật tài khoản, vai trò/trạng thái và đặt lại mật khẩu | Web ADMIN |
| Gói thuê | Tên, thời hạn, giá VNĐ, mô tả, bật/ngưng áp dụng; danh sách gói GET công khai | ADMIN quản lý; khách xem/chọn |
| Phòng và khay | Tạo/cập nhật, lọc danh sách, trạng thái, giống nấm, ngày/giai đoạn sinh trưởng; có xử lý lưu trữ khi xóa đối tượng đang liên kết theo điều kiện service | Web ADMIN/OPERATOR |
| Yêu cầu và hợp đồng thuê | Thuê 1–5 khay, ghi chú, duyệt/từ chối, phân bổ đúng số khay, mã liên kết một lần có hạn 24 giờ, kích hoạt thuê | Web nhân viên; Web/Mobile khách hàng |
| Sinh trưởng | Cập nhật giai đoạn theo chiều tiến, ghi nhật ký theo chu kỳ thuê và người thực hiện | Web nhân viên; Mobile khách xem nhật ký |
| Thu hoạch và cuối kỳ | Lập kế hoạch, ghi sản lượng/chất lượng; chốt kết quả từng khay; đóng hợp đồng, tạo báo cáo TXT; xác nhận vệ sinh để tái sử dụng khay | Web nhân viên; Web/Mobile khách tải báo cáo |
| Giám sát môi trường | Nhiệt độ, độ ẩm, ánh sáng; lưu PostgreSQL, API số đo mới nhất/lịch sử, biểu đồ Web theo phòng, đánh dấu dữ liệu quá 90 giây | Web, API; Mobile xem số đo khi tải/làm mới |
| Ngưỡng và cảnh báo | Ngưỡng dùng chung toàn trại, kiểm tra đơn vị; 2 mẫu liên tiếp ngoài dải mở cảnh báo, 2 mẫu trong dải tự đóng; nhân viên đánh dấu đọc/xử lý | Web nhân viên; khách xem cảnh báo được phép |
| Thiết bị và quạt | Đăng ký theo phòng, heartbeat/ONLINE/OFFLINE/ERROR, lịch sử lệnh; FAN bật/tắt thủ công và AUTO theo nhiệt độ, chờ ACK tối đa 10 giây | Web ADMIN/OPERATOR, ESP32 |
| Cập nhật Web | WebSocket bằng ticket một lần, REST tải lại dữ liệu theo quyền, polling bổ sung mỗi 5 giây | Web nhân viên và cổng Customer |

**Khác biệt giữa các giao diện:** Web Customer hiện có gói/yêu cầu thuê, nhập mã, khay, môi trường của phòng chứa khay đầu tiên, cảnh báo và tải báo cáo. Mobile bổ sung màn hình hồ sơ/đổi mật khẩu, hủy yêu cầu PENDING và chi tiết nhật ký khay. Những API tương ứng tồn tại không có nghĩa mọi thao tác đều có nút trên cả hai giao diện.

<a id="kien-truc"></a>
## Kiến trúc và cấu trúc repository

```text
React Web ── Nginx /api + /ws ── Spring Boot :5001 ── PostgreSQL :5432
Flutter Customer ───── /api ────────┘      │
                                         │ MQTT telemetry / state / commands / ACK
ESP32: DHT22 + đầu dò + LDR + relay ── Mosquitto :1883
```

| Thành phần | Công nghệ/cấu hình hiện có |
|---|---|
| Backend | Java 21, Maven, Spring Boot 3.3.5, Spring Security, JPA/Hibernate, Validation, BCrypt/JWT, Paho MQTT, OpenAPI |
| Web chính | React 19, Vite 8, Tailwind CSS 4; Node.js 24 trong Docker build; Nginx phục vụ bundle và proxy API/WebSocket |
| Mobile | Flutter, Dart `^3.14.0`, HTTP, SharedPreferences, Share Plus |
| Database | PostgreSQL 16; ID số Integer/Long; schema và seed trong `database/` |
| IoT | ESP32 classic, Arduino C++, DHT22, ADC độ ẩm/ánh sáng, relay quạt, LCD I²C; MQTT QoS 1 |
| Triển khai cục bộ | Docker Compose gồm `postgres`, `mosquitto`, `backend`, `frontend` |

```text
Java-2026/
├── README.md                 Tổng quan, chạy hệ thống và hướng dẫn nghiệp vụ
├── docker-compose.yml        Stack chính gồm 4 dịch vụ
├── .env.example              Biến môi trường tham khảo cho Compose
├── backend-java/             Backend Spring Boot, cấu hình, Dockerfile, test Java
├── frontend-web/             Web React đang được stack chính build
├── mobile/                   Flutter dành cho CUSTOMER và test API/widget
├── database/                 Schema, seed và migration có phạm vi riêng
├── iot/                      Firmware ESP32, mẫu broker TLS/ACL, test tích hợp
├── docs/                     SRS, kiến trúc và hướng dẫn kiểm thử
├── reports/                  Báo cáo kiểm thử/kết nối đã lưu
├── java-rebuild/              Bản Express + React cũ để tham khảo
└── web-admin/                Giao diện cũ gọi API khác bản Java
```

`java-rebuild/` và `web-admin/` không tham gia stack chính. `java-rebuild/database/` có schema số nhưng thiếu các cấu trúc của Java hiện tại; không dùng thay `database/` ở gốc. Xem [kiến trúc và dữ liệu](docs/architecture/README.md) để biết các bảng và luồng tích hợp.

<a id="chay-docker"></a>
## Chạy nhanh bằng Docker

### 1. Chuẩn bị

Cần Docker Desktop với Linux containers và Docker Compose. Khi chạy toàn bộ bằng Docker, không cần cài riêng Java, Maven, Node.js hay Flutter trên máy host. Flutter/Arduino chỉ cần nếu chạy ứng dụng Mobile hoặc nạp ESP32.

Mở PowerShell tại thư mục gốc repository:

```powershell
docker compose version
if (-not (Test-Path .env)) { Copy-Item .env.example .env }
```

Sửa `.env` trước khi chạy. Với database mới, điền `POSTGRES_PASSWORD`; với database đã có, dùng đúng mật khẩu đã khởi tạo. Giữ file này trên máy, không đưa giá trị riêng lên Git.

| Biến ở `.env` gốc | Tác dụng |
|---|---|
| `POSTGRES_PASSWORD` | Mật khẩu PostgreSQL và thông tin backend kết nối database; Compose có fallback phát triển nếu để trống |
| `JWT_SECRET` | Khóa ký JWT; có thể đặt khóa riêng tối thiểu 32 ký tự cho môi trường cục bộ |
| `CORS_ORIGIN` | Danh sách origin Web được phép, ngăn cách bằng dấu phẩy; cũng dùng kiểm tra origin WebSocket |
| `VITE_API_URL` | Mặc định `/api`; được nhúng lúc build Web |
| `DEMO_ACCOUNTS_ENABLED` | `true` để tạo tài khoản demo còn thiếu |
| `MQTT_BROKER_URL` | Bỏ trống dùng Mosquitto trong Compose; có thể trỏ broker ngoài |
| `MQTT_USERNAME`, `MQTT_PASSWORD` | Thông tin broker ngoài nếu cần xác thực |

### 2. Khởi động và mở giao diện

**Nếu nâng cấp database Java đã có, đọc [Dữ liệu và nâng cấp](#du-lieu) trước bước này.**

```powershell
docker compose config --quiet
docker compose up -d --build
docker compose ps
Invoke-RestMethod http://localhost:5001/health
```

| Dịch vụ | Địa chỉ trên máy chạy Docker |
|---|---|
| Web | [http://localhost:3000](http://localhost:3000) |
| API nghiệp vụ | [http://localhost:5001/api](http://localhost:5001/api) — cần đường dẫn endpoint cụ thể |
| Health | [http://localhost:5001/health](http://localhost:5001/health) |
| Swagger | [Swagger UI](http://localhost:5001/swagger-ui/index.html), [OpenAPI JSON](http://localhost:5001/v3/api-docs) |
| PostgreSQL | `127.0.0.1:5433` → container `5432`; database `mushroom_iot`, user `mushroom` |
| MQTT | `tcp://localhost:1883`; listener MQTT over WebSocket `ws://localhost:9001` |

Backend/PostgreSQL có healthcheck trong Compose. `/health` trả `status: ok` và `mqtt_connected`; kết quả này không xác minh cảm biến hay quạt thật. Cổng 9001 của broker khác với WebSocket ứng dụng `/ws/iot` qua Web/API.

### 3. Truy cập từ LAN

Mở Web bằng `http://<IPv4-máy-chạy-Docker>:3000`. Bundle mặc định gọi `/api` và `/ws/iot` cùng origin qua Nginx. Thêm origin LAN này vào `CORS_ORIGIN` rồi tạo lại backend để WebSocket được phép kết nối:

```powershell
docker compose up -d backend
```

Điện thoại thật và ESP32 cần cùng mạng có thể truy cập máy backend/broker. Cho phép các cổng sử dụng qua firewall. Mobile gọi trực tiếp `http://<LAN_IP>:5001/api`; Android emulator dùng `http://10.0.2.2:5001/api`.

### 4. Dừng và cập nhật

```powershell
docker compose stop
docker compose up -d

# Khi cần build lại sau khi cập nhật mã nguồn
docker compose up -d --no-deps --build backend
docker compose up -d --no-deps --build frontend

docker compose logs --tail 100 postgres backend mosquitto frontend
```

Đổi `VITE_API_URL` cần build lại frontend. Đổi biến backend cần chạy `docker compose up -d backend` để Compose áp dụng cấu hình, thay vì chỉ restart container.

## Tài khoản demo cục bộ

Khi `DEMO_ACCOUNTS_ENABLED=true`, backend tạo các tài khoản còn thiếu:

| Vai trò | Email | Mật khẩu khởi tạo |
|---|---|---|
| ADMIN | `admin@mushroom.local` | `Admin@123456` |
| OPERATOR | `operator@mushroom.local` | `Operator@123456` |
| CUSTOMER | `customer@mushroom.local` | `Customer@123456` |

Tài khoản đã tồn tại giữ nguyên mật khẩu hiện có. Đăng ký công khai luôn tạo CUSTOMER. ADMIN/OPERATOR làm việc trên Web; Mobile chỉ chấp nhận CUSTOMER.

<a id="su-dung"></a>
## Hướng dẫn sử dụng

### Thuê khay và hoàn tất hợp đồng

1. Khách đăng nhập Web hoặc Mobile, chọn gói đang hoạt động, gửi yêu cầu thuê **1–5 khay** kèm ghi chú.
2. Nhân viên mở **Yêu cầu thuê**, duyệt hoặc từ chối. Khi phân bổ, chọn đúng số khay AVAILABLE và không trùng nhau. Backend cũng cho phép phân bổ trực tiếp từ PENDING, đồng thời ghi thông tin duyệt.
3. Hệ thống chuyển hợp đồng sang ASSIGNED và tạo mã **8 ký tự, dùng một lần, hạn 24 giờ**. Khách nhập mã thuộc tài khoản của mình để kích hoạt.
4. Hợp đồng sang ACTIVE, khay sang RENTED; ngày thuê bắt đầu lúc liên kết. Khách xem khay/môi trường/cảnh báo theo quyền, Mobile xem nhật ký của chu kỳ đang thuê.
5. Nhân viên cập nhật sinh trưởng, lập kế hoạch và ghi nhận thu hoạch. Thao tác ghi thu hoạch cập nhật giai đoạn HARVESTED, chưa tự đóng hợp đồng.
6. Tại **Yêu cầu thuê**, chốt sản lượng/chất lượng cuối kỳ cho từng khay. Khi đủ kết quả của tất cả khay, hợp đồng sang COMPLETED, báo cáo được lưu, các khay chuyển MAINTENANCE chờ vệ sinh.
7. Khách tải `hop-dong-ID.txt` từ Web hoặc lưu/chia sẻ trên Mobile. Nhân viên xác nhận vệ sinh từng khay; khay chưa lưu trữ trở lại AVAILABLE, giai đoạn PREPARATION, ngày sinh trưởng 1.

```text
Luồng thường: PENDING → APPROVED → ASSIGNED → ACTIVE → COMPLETED
Từ chối:      PENDING → REJECTED
Hủy:         CANCELLED theo quyền/trạng thái; khách chỉ hủy PENDING qua Mobile/API
```

Không tự hoàn tất hợp đồng chỉ vì đến `end_date`. Hủy hợp đồng ACTIVE cũng đưa khay vào chờ vệ sinh; không cho hủy hợp đồng đã đóng hoặc đã chốt kết quả khay.

### Giám sát và điều khiển IoT

1. Tạo/kiểm tra phòng và các thiết bị **SENSOR**, **FAN** trong Web; lấy ID thật để cấu hình ESP32. Seed chưa tạo thiết bị loại SENSOR phù hợp cho telemetry.
2. Làm theo [IoT README](iot/README.md) để đấu nối, cấu hình Wi-Fi/MQTT, hiệu chuẩn và nạp firmware.
3. Heartbeat mặc định mỗi 15 giây; quá 60 giây chưa nhận được thì thiết bị OFFLINE. Số đo gửi mỗi 30 giây; Web đánh dấu dữ liệu cũ sau 90 giây.
4. Trong **Cấu hình ngưỡng**, đặt dải phù hợp và đúng đơn vị. Ngưỡng cảnh báo dùng chung toàn trại; seed nhiệt độ/độ ẩm chỉ là dữ liệu mẫu, LIGHT chưa có ngưỡng. Đầu dò giá thể và quang trở cần hiệu chuẩn theo bộ thật.
5. Trong **Thiết bị**, chỉ FAN được điều khiển. Bật/tắt thủ công ưu tiên 5 phút; AUTO dùng hai ngưỡng nhiệt độ bật/tắt cấu hình từ Web. Ngưỡng AUTO của từng quạt độc lập với ngưỡng cảnh báo toàn trại.
6. Chờ ACK tối đa 10 giây. Offline trả 409; lệnh thất bại trả 502; hết thời gian trả 504. Kiểm tra lịch sử lệnh, không xem việc bấm nút là xác nhận quạt đã chạy.

Firmware đưa đầu ra OFF khi mất MQTT hoặc nhiệt độ hợp lệ quá cũ; không nhận bật quạt/AUTO khi thiếu nhiệt độ mới. Giá trị `is_on` xác nhận mức điều khiển GPIO, chưa phải đo vòng quay quạt.

<a id="du-lieu"></a>
## Dữ liệu và nâng cấp

- Volume PostgreSQL của stack chính là **`backend-java_pgdata`**. `database/schema.sql` và `database/seed.sql` chỉ tự chạy khi volume trống. Đổi script hoặc biến mật khẩu không cập nhật database đã khởi tạo.
- Seed gồm 1 phòng, 2 khay, 2 gói thuê 30/60 ngày, 4 thiết bị OFFLINE và ngưỡng nhiệt độ/độ ẩm. User demo do Java tạo; không có dữ liệu cảm biến thật, hợp đồng hay ngưỡng LIGHT được tạo sẵn.
- Hibernate hiện dùng `ddl-auto: update`. Repository chưa có Flyway/Liquibase tự áp dụng các file trong `database/migrations/`.
- Database từ bản cũ phải đối chiếu schema và sao lưu trước. Bản Express trong `java-rebuild/` dùng ID số nhưng schema giản lược; nếu gặp database legacy UUID thì cũng không có migration tự động sang ID số của Java.
- Không dùng `docker compose down -v` trên stack cần giữ dữ liệu: tùy chọn `-v` xóa volume.

| Migration | Phạm vi áp dụng |
|---|---|
| [20261130_add_light_sensor.sql](database/migrations/20261130_add_light_sensor.sql) | Database Java cũ có CHECK constraint chưa chấp nhận LIGHT |
| [20261204_iot_integration.sql](database/migrations/20261204_iot_integration.sql) | Database Java trước bản IoT: thêm cấu hình AUTO, nguồn cảm biến và unique index `message_id`; áp dụng trước backend mới. Nếu có ID bản tin trùng, cần kiểm tra dữ liệu trước khi tạo index |
| [20261011_add_active_rental_constraint.sql](database/migrations/20261011_add_active_rental_constraint.sql) | Bản Node.js thuê một khay; không áp dụng hàng loạt cho Java có `rental_trays` nhiều khay |

Có thể dùng `psql` hoặc công cụ PostgreSQL để chạy đúng migration sau khi sao lưu. Các file này không chuyển đổi toàn bộ database legacy; không chạy tất cả chỉ dựa vào ngày trên tên file.

<a id="phat-trien"></a>
## Phát triển từng thành phần

| Thành phần | Công cụ trên máy host | Điểm bắt đầu |
|---|---|---|
| Backend | JDK 21, Maven 3.9+, PostgreSQL; broker nếu dùng IoT | [Backend README](backend-java/README.md) |
| Web | Node.js 24 và npm; backend tại 5001 | [Web README](frontend-web/README.md) |
| Mobile | Flutter có Dart tương thích `^3.14.0`; Android SDK hoặc macOS/Xcode theo thiết bị | [Mobile README](mobile/README.md) |
| ESP32 | Arduino IDE/CLI, ESP32 board support và thư viện của sketch | [IoT README](iot/README.md) |

Vite mặc định chạy 5173, proxy `/api` và `/ws` tới backend. Backend chạy Maven/JAR không tự đọc `.env`; cần biến môi trường trong terminal/IDE. Không có `package.json` ở gốc để chạy toàn dự án bằng `npm start`.

<a id="kiem-thu"></a>
## Kiểm thử và mức độ xác minh

[Hướng dẫn kiểm thử](docs/testing/README.md) tập trung lệnh Java, lint/build Web, Flutter và stack IoT riêng. Các file test hiện có bao phủ xác thực/phân quyền, thuê và vệ sinh khay, schema, cảnh báo, telemetry, trạng thái thiết bị và lệnh/ACK.

Bằng chứng được lưu trong repository:

| Báo cáo ngày 04/12/2026 | Nội dung ghi nhận |
|---|---|
| [Kiểm thử phần mềm IoT](reports/iot-validation-2026-12-04.json) | Java test, Web build/lint, Flutter analyze/test và firmware compile; tích hợp broker/Java/PostgreSQL/WebSocket bằng client MQTT tạo số liệu thử |
| [Kết nối ESP32 thật](reports/iot-demo-connection-2026-12-04.json) | Đã nạp firmware; HUMIDITY và LIGHT thật tới database/Web. DHT22 trả NaN; quạt báo OFF qua giao thức, chuyển động quạt vật lý chưa được xác minh |

Các báo cáo là kết quả tại thời điểm ghi, không thay thế việc chạy lại kiểm thử trên phiên bản/môi trường đang dùng.

<a id="gioi-han"></a>
## Giới hạn hiện tại

- Chưa có pipeline camera trực tiếp, thanh toán/hoàn tiền thật, giao hàng hoặc xuất báo cáo PDF/CSV trong stack Java/Web/Mobile hiện tại. Báo cáo hợp đồng đang là TXT UTF-8.
- API xác minh email tồn tại nhưng đăng ký đang kích hoạt và đánh dấu email đã xác minh ngay; chưa có gửi email hoặc quy trình quên mật khẩu hoàn chỉnh.
- Đăng nhập trả refresh token nhưng chưa có endpoint refresh; access token mặc định 8 giờ, hết phiên cần đăng nhập lại.
- Mobile chưa dùng WebSocket; dữ liệu tải khi mở/làm mới màn hình. Web Customer chưa có đủ các thao tác hồ sơ, hủy yêu cầu và xem nhật ký như Mobile.
- Bộ demo dùng HUMIDITY từ đầu dò giá thể và LIGHT theo % sáng tương đối; không xem đó là độ ẩm không khí/lux đã hiệu chuẩn. CO2 còn trong enum/schema cho dữ liệu cũ nhưng luồng MQTT hiện từ chối CO2.
- Điều khiển hiện hỗ trợ FAN. Những bản ghi mẫu MIST/LED/ESP32 không phải bằng chứng có firmware điều khiển tương ứng.
- DHT22 lỗi và vận hành thủ công/AUTO trên quạt vật lý còn cần kiểm chứng theo báo cáo phần cứng. TLS/ACL có mẫu cấu hình, Compose mặc định vẫn là broker anonymous cho phát triển LAN.
- Chưa có cấu hình CI kiểm thử trong `.github/workflows/` của repository hiện tại.

<a id="xu-ly-loi"></a>
## Xử lý lỗi thường gặp

| Hiện tượng | Kiểm tra |
|---|---|
| Backend không lên / lỗi database | `docker compose ps -a`, log `postgres backend`; đối chiếu mật khẩu và schema của volume hiện có |
| Cổng bị chiếm | Stack dùng 3000, 5001, 5433, 1883, 9001; dừng stack khác có tên container/cổng trùng |
| Web không gọi API | Với Compose dùng `/api`; xem log frontend/backend. Đổi `VITE_API_URL` cần build lại Web |
| WebSocket lỗi khi truy cập LAN | Thêm đúng `http://<LAN_IP>:3000` vào `CORS_ORIGIN`, tạo lại backend; kiểm tra proxy `/ws/` |
| Mobile không nối API | Emulator Android dùng `10.0.2.2`; điện thoại thật dùng IP LAN, kiểm tra mạng/firewall và `API_URL` |
| Thiết bị OFFLINE / thiếu số đo | Kiểm tra broker, Wi-Fi, ID SENSOR/FAN, heartbeat; dữ liệu seed không làm thiết bị thật tự online |
| `T:Err` hoặc không bật được AUTO | Kiểm tra DHT22/nguồn/dây theo IoT README; firmware yêu cầu nhiệt độ mới và đồng hồ đã đồng bộ |
| Không thấy khay ở tài khoản khách | Yêu cầu phải được gán khay rồi nhập mã để ACTIVE; khách không xem khay của tài khoản khác |
| Có thu hoạch nhưng chưa có báo cáo | Chốt kết quả cuối kỳ cho đủ từng khay; ghi thu hoạch riêng chưa hoàn tất hợp đồng |

<a id="tai-lieu"></a>
## Tài liệu chi tiết

- [Backend Java và API](backend-java/README.md)
- [Web React](frontend-web/README.md)
- [Mobile Customer](mobile/README.md)
- [ESP32, giao thức MQTT, đấu nối và hiệu chuẩn](iot/README.md)
- [Kiến trúc, dữ liệu và phân quyền](docs/architecture/README.md)
- [Lệnh kiểm thử và kịch bản kiểm tra](docs/testing/README.md)
- [SRS](docs/SRS.md): đặc tả yêu cầu/thiết kế; đối chiếu trạng thái triển khai thực tế ở README này
- [Bản Express cũ](java-rebuild/README.md), [Web Admin cũ](web-admin/README.md): chỉ để tham khảo
