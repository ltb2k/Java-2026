# Đối chiếu yêu cầu và mã nguồn

[Đặc tả SRS](../SRS.md) mô tả yêu cầu; bảng dưới phản ánh chức năng thực tế của bản Java/Web/Flutter trên `develop`.

| Tác nhân | Đã có |
|---|---|
| Admin | Tài khoản, gói thuê và nghiệp vụ vận hành |
| Operator/Admin | Phòng/khay, duyệt/gán khay, cảm biến/ngưỡng/cảnh báo, lệnh MQTT/ACK, sinh trưởng, thu hoạch, kết quả và vệ sinh khay |
| Customer Web/Mobile | Đăng ký/đăng nhập, hồ sơ/đổi mật khẩu, gói/yêu cầu thuê, mã liên kết, khay/nhật ký/môi trường/cảnh báo, tải/chia sẻ báo cáo |

Giới hạn hiện tại:

- Mobile chỉ dành cho Customer; nghiệp vụ nhân viên dùng Web.
- Cảm biến hiển thị TEMPERATURE, HUMIDITY, LIGHT; CO2 được giữ để đọc dữ liệu cũ.
- Xác minh email có endpoint nhưng đăng ký hiện kích hoạt/xác minh ngay, chưa gửi email thật.
- Có refresh token trong response đăng nhập nhưng chưa có endpoint refresh token.
- Camera trực tiếp, thanh toán online và giao hàng chưa được triển khai hoàn chỉnh.
- MQTT broker mặc định anonymous cho phát triển; sketch ESP32 cần cấu hình theo [IoT README](../../iot/README.md).

Không dùng nội dung kế hoạch trong tài liệu legacy để khẳng định chức năng đã triển khai.
