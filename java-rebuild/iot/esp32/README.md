# ESP32 trong bản lưu trữ

Đây là tài liệu khởi tạo cho backend Express cũ ở `java-rebuild/backend/`, không phải firmware MQTT hoàn chỉnh.

Hợp đồng tích hợp Java hiện tại, topic telemetry/lệnh/ACK và tình trạng sketch DHT22 được mô tả tại [IoT README chính](../../../iot/README.md). Java dùng cổng 5001, prefix `/api` và ID số; không áp dụng URL port 5000 trong tài liệu cũ cho stack hiện tại.
