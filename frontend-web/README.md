# Web React — Mushroom IoT

`frontend-web/` là giao diện chính được Docker Compose gốc build. Web hỗ trợ ADMIN, OPERATOR và CUSTOMER, kết nối backend Java cổng 5001. Công nghệ: React 19, Vite 8, Tailwind CSS 4; dependency cụ thể xem [package.json](package.json).

## Các màn hình hiện có

| Vai trò | Màn hình và thao tác |
|---|---|
| ADMIN | Toàn bộ nghiệp vụ nhân viên; thêm quản lý tài khoản, vai trò/trạng thái, đặt lại mật khẩu và gói thuê |
| OPERATOR/ADMIN | Dashboard IoT theo phòng, biểu đồ số đo, cảnh báo; phòng/khay; yêu cầu thuê và phân bổ; kết quả cuối kỳ/vệ sinh; thiết bị/lệnh/quạt AUTO; ngưỡng; sinh trưởng và thu hoạch |
| CUSTOMER | Đăng ký/đăng nhập, chọn gói thuê 1–5 khay, nhập mã kích hoạt, xem khay/hợp đồng, môi trường phòng của khay đầu tiên, cảnh báo và tải báo cáo TXT |

Cổng Customer hiện chưa có màn hình hồ sơ/đổi mật khẩu, hủy yêu cầu hoặc đọc nhật ký chi tiết như Mobile, dù một số hàm API đã được khai báo. Web chưa có camera live, thanh toán hoặc giao hàng.

## Phát triển

Cần Node.js 24 và npm. Chạy backend tại `localhost:5001`, sau đó từ gốc repository:

```powershell
cd frontend-web
npm ci
npm run dev
```

Mở [http://localhost:5173](http://localhost:5173). [vite.config.js](vite.config.js) proxy `/api` và WebSocket `/ws` về backend 5001. Khi cần truy cập Vite qua LAN, chạy `npm run dev -- --host 0.0.0.0` và thêm origin đúng cổng vào `CORS_ORIGIN` của backend.

Mặc định không cần file env. Nếu dùng backend khác, tạo `.env.local` từ [.env.example](.env.example), sửa `VITE_API_URL` rồi khởi động lại Vite. URL chấp nhận dạng `/api`, `http://<host>:5001` hoặc `http://<host>:5001/api`; service chuẩn hóa để có một hậu tố `/api`.

## Build và Docker

```powershell
# Từ frontend-web/
npm run lint
npm run build
npm run preview
```

Bundle ở `dist/`. `npm run preview` dùng xem bundle; cấu hình proxy hiện nằm trong `server` của Vite. Để kiểm tra API/WebSocket qua cùng origin với cấu hình triển khai, dùng stack Docker.

```powershell
# Từ gốc repository, sau khi chuẩn bị .env
docker compose up -d --build frontend
```

Image build bằng Node.js 24, sau đó Nginx phục vụ cổng 80, publish host 3000. [nginx.conf](nginx.conf) xử lý SPA fallback, proxy `/api/` và nâng cấp WebSocket `/ws/` đến service `backend:5001`. `VITE_API_URL` được nhúng **lúc build**, mặc định `/api`; sửa biến runtime Nginx không đổi URL trong bundle.

WebSocket lấy ticket một lần bằng JWT rồi nối `/ws/iot`, không đặt JWT trong URL. Dashboard/workspace/Customer tải lại dữ liệu theo tín hiệu và polling mỗi 5 giây. Khi mở Web bằng IP LAN, thêm origin `http://<LAN_IP>:3000` vào `CORS_ORIGIN` rồi tạo lại backend; proxy không bỏ qua bước kiểm tra origin WebSocket.

## Các phần mã nguồn chính

- `src/App.jsx`: khôi phục phiên, chọn giao diện theo vai trò, điều hướng các tab.
- `src/services/api.js`: URL API, lưu phiên trong localStorage, request/error, tải báo cáo và ticket WebSocket.
- `src/hooks/useIotStream.js`: kết nối lại, gom tín hiệu refresh và polling bổ sung.
- `src/pages/`: auth, dashboard, phòng/khay, thuê, thiết bị, ngưỡng, sinh trưởng, thu hoạch, tài khoản, gói và Customer.
- `src/components/iot/`: số đo/đơn vị/nguồn/dữ liệu cũ và cấu hình quạt theo nhiệt độ.
- `src/layouts/`, `src/components/header/`, `src/components/sidebar/`: bố cục giao diện nhân viên.

Backend kiểm tra quyền và quyền sở hữu dữ liệu. Web lưu refresh token nhưng chưa có API refresh để dùng; gặp HTTP 401 sẽ xóa phiên và yêu cầu đăng nhập lại.

[Tổng quan, tài khoản demo và nghiệp vụ](../README.md) · [Kiểm thử](../docs/testing/README.md) · [IoT](../iot/README.md)
