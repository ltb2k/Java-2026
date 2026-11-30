# Kiến trúc hiện tại trên develop

```text
React Web -> Nginx :80 -> /api -> Spring Boot :5001 -> PostgreSQL :5432
Flutter Customer -------------> /api -----^
ESP32 -> MQTT Mosquitto :1883 -> telemetry/ACK -> Spring Boot
ESP32 HTTP sample ------------> POST /api/sensors (JWT nhân viên)
Spring Boot -> MQTT commands -> thiết bị chấp hành
```

Compose gốc publish Web 3000, backend 5001, PostgreSQL loopback 5433, MQTT 1883 và WebSocket 9001. Vite phát triển trên 5173 proxy `/api` sang 5001.

Backend chia controller → service → repository/JPA, xác thực JWT và kiểm tra vai trò/chủ sở hữu. PostgreSQL dùng ID số và các bảng `users`, `rooms`, `trays`, `rentals`, `rental_trays`, `rental_tray_outcomes`, `growth_logs`, `devices`, `sensor_readings`, `env_thresholds` cùng các bảng liên quan. Schema init ở `database/schema.sql`; Hibernate hiện dùng `ddl-auto: update`.

Môi trường nhận nhiệt độ, độ ẩm, ánh sáng; cảnh báo yêu cầu hai mẫu liên tiếp vượt ngưỡng. Nhân viên gửi lệnh chờ ACK tối đa 10 giây. Khách kích hoạt thuê qua mã một lần, xem khay và phòng tương ứng; báo cáo hoàn tất lưu theo hợp đồng, trả text/plain.

`java-rebuild/` và `web-admin/` là mã cũ, không tham gia stack này. [Internet data reference](../internet-data.md) mô tả adapter legacy; không phải tính năng đang chạy trong Java. Camera live, thanh toán và giao hàng chưa có pipeline hoàn chỉnh trong bản hiện tại.
