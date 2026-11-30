# Mushroom IoT Web

Giao diện React 19, Vite 8 và Tailwind CSS 4 cho ADMIN, OPERATOR, CUSTOMER. Đây là Web được build bởi Compose gốc; `../web-admin/` là bản cũ.

## Phát triển

Yêu cầu Node.js 24 và npm. Từ thư mục này:

```powershell
npm ci
npm run dev
```

Mở [localhost:5173](http://localhost:5173); chạy backend Java tại `localhost:5001`. Vite proxy `/api` về backend theo `vite.config.js`.

Mặc định không cần `.env`. Có thể sao chép `.env.example` thành `.env.local`; `VITE_API_URL=/api` dùng proxy. Để gọi backend khác, đặt URL gốc hoặc URL kết thúc `/api`, rồi khởi động lại Vite.

## Build

```powershell
npm run build
npm run lint
npm run preview
```

Output ở `dist/`. `vite preview` chỉ xem thử bundle, không phải máy chủ production. Thư viện và phiên bản chính xác xem `package.json`, `package-lock.json`.

## Docker

Từ gốc repo:

```powershell
docker compose build frontend
docker compose up -d frontend
```

Image build bằng Node.js 24 rồi serve bằng Nginx trên port 80 (host 3000). Nginx trả `index.html` cho đường dẫn SPA và proxy `/api/` đến service `backend:5001`.

`VITE_API_URL` là build argument; mặc định `/api` để truy cập Web qua localhost hoặc LAN. Khi gọi trực tiếp một backend khác trong LAN, đặt URL của máy đó lúc build và cho phép origin Web qua `CORS_ORIGIN`. Không thể thay URL bundle bằng biến môi trường runtime của Nginx.

## Mã nguồn

- `src/services/api.js`: chuẩn hóa URL API, JWT, xử lý lỗi và tải báo cáo.
- `src/pages/`: dashboard, phòng/khay, thuê, thiết bị, ngưỡng, sinh trưởng, thu hoạch, tài khoản, gói thuê và cổng Customer.
- `src/layouts/`, `src/components/`: bố cục, header và sidebar.

Mật khẩu demo và luồng nghiệp vụ xem [README gốc](../README.md). Kết quả lint/build khi rà soát xem [SOURCE_REVIEW](../docs/SOURCE_REVIEW.md).
