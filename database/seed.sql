-- Java demo farm data. Re-running does not replace existing rows.
-- Demo users are created by DemoAccountInitializer, not by this script.
INSERT INTO rooms(name, location)
SELECT 'Phòng trồng 01', 'Khu A'
WHERE NOT EXISTS (SELECT 1 FROM rooms WHERE name = 'Phòng trồng 01');

INSERT INTO rental_packages(name, duration_days, price, description)
SELECT 'Gói 30 ngày', 30, 1500000, 'Thuê 1 khay trong 30 ngày'
WHERE NOT EXISTS (SELECT 1 FROM rental_packages WHERE name = 'Gói 30 ngày');
INSERT INTO rental_packages(name, duration_days, price, description)
SELECT 'Gói 60 ngày', 60, 2700000, 'Thuê 1 khay trong 60 ngày'
WHERE NOT EXISTS (SELECT 1 FROM rental_packages WHERE name = 'Gói 60 ngày');

INSERT INTO trays(room_id, code, mushroom_variety)
SELECT id, 'TRAY-A101', 'Nấm Bào Ngư Xám' FROM rooms
WHERE name = 'Phòng trồng 01' AND NOT EXISTS (SELECT 1 FROM trays WHERE code = 'TRAY-A101');
INSERT INTO trays(room_id, code, mushroom_variety)
SELECT id, 'TRAY-A102', 'Nấm Bào Ngư Trắng' FROM rooms
WHERE name = 'Phòng trồng 01' AND NOT EXISTS (SELECT 1 FROM trays WHERE code = 'TRAY-A102');

INSERT INTO devices(room_id, name, device_type, status)
SELECT id, 'ESP32 Room 01', 'ESP32', 'OFFLINE' FROM rooms
WHERE name = 'Phòng trồng 01' AND NOT EXISTS (SELECT 1 FROM devices WHERE name = 'ESP32 Room 01');
INSERT INTO devices(room_id, name, device_type, status)
SELECT id, 'Bơm phun sương', 'MIST', 'OFFLINE' FROM rooms
WHERE name = 'Phòng trồng 01' AND NOT EXISTS (SELECT 1 FROM devices WHERE name = 'Bơm phun sương');
INSERT INTO devices(room_id, name, device_type, status)
SELECT id, 'Quạt thông gió', 'FAN', 'OFFLINE' FROM rooms
WHERE name = 'Phòng trồng 01' AND NOT EXISTS (SELECT 1 FROM devices WHERE name = 'Quạt thông gió');
INSERT INTO devices(room_id, name, device_type, status)
SELECT id, 'Đèn LED', 'LED', 'OFFLINE' FROM rooms
WHERE name = 'Phòng trồng 01' AND NOT EXISTS (SELECT 1 FROM devices WHERE name = 'Đèn LED');

INSERT INTO env_thresholds(metric, lower_bound, upper_bound, unit)
SELECT 'TEMPERATURE', 24, 28, '°C'
WHERE NOT EXISTS (SELECT 1 FROM env_thresholds WHERE metric = 'TEMPERATURE');
INSERT INTO env_thresholds(metric, lower_bound, upper_bound, unit)
SELECT 'HUMIDITY', 85, 95, '%'
WHERE NOT EXISTS (SELECT 1 FROM env_thresholds WHERE metric = 'HUMIDITY');
-- Set LIGHT bounds through the operator UI after calibrating the actual sensor.
