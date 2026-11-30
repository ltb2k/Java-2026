# Cảm biến môi trường

Backend Java nhận ba chỉ số qua MQTT trên `mushroom/telemetry/#`: `TEMPERATURE` (°C), `HUMIDITY` (%) và `LIGHT` (lux). Ví dụ cấu trúc bản tin ánh sáng: `{"room_id":1,"sensor_type":"LIGHT","value":250,"unit":"lux"}`. Thiết bị gửi giá trị đo thực tế và ID phòng tương ứng.

Sketch HTTP mẫu trong `esp32/` đọc nhiệt độ và độ ẩm từ DHT22. Phần đọc ánh sáng cần driver hoặc công thức hiệu chuẩn phù hợp với loại cảm biến thực tế của nhóm.
