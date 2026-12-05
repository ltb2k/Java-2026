package vn.edu.mushroom.service;

import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.mushroom.dto.request.SensorIngestRequest;
import vn.edu.mushroom.dto.response.DashboardSummaryResponse;
import vn.edu.mushroom.dto.response.SensorReadingResponse;
import vn.edu.mushroom.entity.Device;
import vn.edu.mushroom.entity.Room;
import vn.edu.mushroom.entity.SensorReading;
import vn.edu.mushroom.entity.Tray;
import vn.edu.mushroom.entity.enums.SensorType;
import vn.edu.mushroom.exception.AppException;
import vn.edu.mushroom.repository.*;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.*;

@Service
@RequiredArgsConstructor
public class SensorService {

    private final SensorReadingRepository sensorReadingRepository;
    private final RoomRepository roomRepository;
    private final TrayRepository trayRepository;
    private final DeviceRepository deviceRepository;
    private final RentalRepository rentalRepository;
    private final AlertService alertService;
    private final org.springframework.context.ApplicationEventPublisher events;
    private final EnvThresholdRepository thresholdRepository;

    @Transactional
    public Map<String, Object> ingestReading(SensorIngestRequest request) {
        Map<String, Object> response = new HashMap<>();

        // Deduplication check via message_id
        if (request.getMessage_id() != null && !request.getMessage_id().isBlank()) {
            if (sensorReadingRepository.existsByMessageId(request.getMessage_id().trim())) {
                response.put("duplicate", true);
                response.put("message", "Mẫu số liệu đã được ghi nhận trước đó (bỏ qua bản ghi trùng)");
                return response;
            }
        }

        SensorType metric = request.getSensor_type();
        BigDecimal value = request.getValue();

        if (metric == null || value == null) {
            throw AppException.badRequest("sensor_type và value là bắt buộc");
        }

        // Derive room_id if missing
        Integer roomId = request.getRoom_id();
        Tray tray = null;
        if (request.getTray_id() != null) {
            tray = trayRepository.findById(request.getTray_id()).orElse(null);
            if (roomId == null && tray != null && tray.getRoom() != null) {
                roomId = tray.getRoom().getId();
            }
        }

        Device device = null;
        if (request.getDevice_id() != null) {
            device = deviceRepository.findById(request.getDevice_id()).orElse(null);
            if (roomId == null && device != null && device.getRoom() != null) {
                roomId = device.getRoom().getId();
            }
        }

        Room room = roomId != null ? roomRepository.findById(roomId).orElse(null) : null;
        if (room == null) throw AppException.badRequest("Cần phòng trồng hợp lệ cho số đo");
        if (device != null && (device.getRoom() == null || !device.getRoom().getId().equals(roomId)))
            throw AppException.badRequest("Thiết bị không thuộc phòng gửi số đo");
        if (value.abs().compareTo(new BigDecimal("99999999")) > 0
                || (metric == SensorType.TEMPERATURE && (value.doubleValue() < -40 || value.doubleValue() > 80))
                || (metric == SensorType.HUMIDITY && (value.doubleValue() < 0 || value.doubleValue() > 100))
                || (metric == SensorType.LIGHT && value.signum() < 0))
            throw AppException.badRequest("Giá trị cảm biến ngoài phạm vi hợp lệ");

        String unit = request.getUnit();
        if (unit == null || unit.isBlank()) {
            unit = metric.defaultUnit();
        }

        SensorReading reading = SensorReading.builder()
                .room(room)
                .tray(tray)
                .device(device)
                .sensorType(metric)
                .value(value)
                .unit(unit)
                .source(request.getSource())
                .messageId(request.getMessage_id() != null ? request.getMessage_id().trim() : null)
                .build();

        SensorReading saved = sensorReadingRepository.save(reading);
        events.publishEvent(new vn.edu.mushroom.iot.IotChanged(room.getId(), "telemetry"));

        // Evaluate against 2-consecutive-sample alert rules
        Map<String, Object> evalResult = null;
        if (room != null) {
            evalResult = alertService.evaluateReading(room.getId(), metric, value, unit);
        }

        response.put("reading", SensorReadingResponse.fromEntity(saved));
        response.put("alertEvaluation", evalResult);
        return response;
    }

    /**
     * Ingestion handler for MQTT telemetry messages from ESP32.
     */
    @Transactional
    public void handleMqttTelemetry(Map<String, Object> data) {
        Integer deviceId = parseInteger(data.get("device_id"));
        if (deviceId == null) throw AppException.badRequest("device_id là bắt buộc");
        Device device = deviceRepository.findForUpdate(deviceId)
                .orElseThrow(() -> AppException.notFound("Thiết bị chưa đăng ký"));
        if (device.getRoom() == null || !"SENSOR".equalsIgnoreCase(device.getDeviceType()))
            throw AppException.badRequest("Telemetry phải đến từ SENSOR đã gán phòng");
        if (data.containsKey("room_id") && !device.getRoom().getId().equals(parseInteger(data.get("room_id"))))
            throw AppException.badRequest("room_id không khớp thiết bị đã đăng ký");
        Object rawId = data.get("message_id");
        if (!(rawId instanceof String messageId) || !messageId.matches("[A-Za-z0-9_-]{1,40}"))
            throw AppException.badRequest("message_id cần 1–40 ký tự chữ/số/_/-");
        List<?> items = data.get("readings") instanceof List<?> list ? list : List.of(data);
        if (items.isEmpty() || items.size() > 3) throw AppException.badRequest("Cần 1–3 chỉ số môi trường");
        Set<SensorType> seen = new HashSet<>();
        for (Object item : items) {
            if (!(item instanceof Map<?, ?> reading)) throw AppException.badRequest("Mẫu số đo không hợp lệ");
            Object rawType = reading.containsKey("sensor_type") ? reading.get("sensor_type") : reading.get("metric");
            SensorType type;
            try { type = SensorType.valueOf(String.valueOf(rawType).toUpperCase(Locale.ROOT)); }
            catch (RuntimeException ex) { throw AppException.badRequest("Loại cảm biến không hợp lệ"); }
            if (type == SensorType.CO2 || !seen.add(type)) throw AppException.badRequest("Chỉ số không hỗ trợ hoặc bị lặp");
            BigDecimal value = parseBigDecimal(reading.get("value"));
            if (value == null) throw AppException.badRequest("value phải là số hữu hạn");
            String unit = reading.get("unit") == null ? type.defaultUnit() : reading.get("unit").toString();
            boolean validUnit = type.defaultUnit().equals(unit)
                    || (type == SensorType.LIGHT && Set.of("adc", "%").contains(unit));
            if (!validUnit) throw AppException.badRequest("Đơn vị cảm biến không hợp lệ");
            String source = reading.get("source") == null ? "UNKNOWN" : reading.get("source").toString();
            if (!Set.of("UNKNOWN", "DHT22", "SUBSTRATE_PROBE", "LDR_RELATIVE", "BH1750").contains(source))
                throw AppException.badRequest("Nguồn số đo không hỗ trợ");
            if (("LDR_RELATIVE".equals(source) && !"%".equals(unit))
                    || ("BH1750".equals(source) && !"lux".equals(unit))
                    || ("%".equals(unit) && (value.doubleValue() < 0 || value.doubleValue() > 100)))
                throw AppException.badRequest("Đơn vị hoặc giá trị không khớp nguồn cảm biến");
            SensorIngestRequest req = new SensorIngestRequest();
            req.setRoom_id(device.getRoom().getId()); req.setDevice_id(deviceId);
            req.setMessage_id(deviceId + "_" + messageId + "_" + type.name());
            req.setSensor_type(type); req.setValue(value); req.setUnit(unit); req.setSource(source);
            ingestReading(req);
        }
    }

    @Transactional(readOnly = true)
    public List<SensorReadingResponse> getSensorHistory(
            Integer roomId,
            Integer trayId,
            SensorType sensorType,
            OffsetDateTime from,
            OffsetDateTime to,
            int limit,
            Integer customerId,
            String role
    ) {
        // Customer IDOR check
        if ("CUSTOMER".equals(role)) {
            checkCustomerRoomAccess(roomId, customerId, role);
            if (trayId != null && !rentalRepository.hasCustomerActiveLeaseForTray(customerId, trayId)) {
                throw AppException.forbidden("Bạn không có quyền truy cập dữ liệu của khay này");
            }
        }

        int safeLimit = Math.min(Math.max(limit, 1), 1000);
        PageRequest pageRequest = PageRequest.of(0, safeLimit);

        List<SensorReading> list = sensorReadingRepository.findHistory(roomId, trayId, sensorType, from, to, pageRequest);
        return list.stream().map(SensorReadingResponse::fromEntity).toList();
    }

    @Transactional(readOnly = true)
    public void checkCustomerRoomAccess(Integer roomId, Integer customerId, String role) {
        if ("CUSTOMER".equals(role) && (customerId == null || roomId == null ||
                !rentalRepository.hasCustomerActiveLeaseInRoom(customerId, roomId))) {
            throw AppException.forbidden("Cần chọn phòng có khay bạn đang thuê để xem cảm biến");
        }
    }

    @Transactional(readOnly = true)
    public DashboardSummaryResponse.EnvironmentStats getLatestReadings(Integer roomId) {
        DashboardSummaryResponse.EnvironmentStats stats = new DashboardSummaryResponse.EnvironmentStats();

        OffsetDateTime latestTime = null;

        Optional<SensorReading> tempOpt = sensorReadingRepository.findLatestBySensorTypeAndRoomId(SensorType.TEMPERATURE, roomId);
        if (tempOpt.isPresent()) {
            SensorReading r = tempOpt.get();
            stats.setTemperature(metricValue(r));
            latestTime = r.getRecordedAt();
        }

        Optional<SensorReading> humOpt = sensorReadingRepository.findLatestBySensorTypeAndRoomId(SensorType.HUMIDITY, roomId);
        if (humOpt.isPresent()) {
            SensorReading r = humOpt.get();
            stats.setHumidity(metricValue(r));
            if (latestTime == null || r.getRecordedAt().isAfter(latestTime)) {
                latestTime = r.getRecordedAt();
            }
        }

        Optional<SensorReading> lightOpt = sensorReadingRepository.findLatestBySensorTypeAndRoomId(SensorType.LIGHT, roomId);
        if (lightOpt.isPresent()) {
            SensorReading r = lightOpt.get();
            stats.setLight(metricValue(r));
            if (latestTime == null || r.getRecordedAt().isAfter(latestTime)) {
                latestTime = r.getRecordedAt();
            }
        }

        stats.setLast_updated(latestTime);
        return stats;
    }

    private DashboardSummaryResponse.MetricValue metricValue(SensorReading r) {
        var result = new DashboardSummaryResponse.MetricValue(r.getValue(), r.getUnit(), r.getRecordedAt());
        result.setStale(r.getRecordedAt().isBefore(OffsetDateTime.now().minusSeconds(90)));
        result.setSource(r.getSource());
        result.setThreshold_status(thresholdRepository.findByMetric(r.getSensorType())
                .filter(t -> Objects.equals(t.getUnit(), r.getUnit())).isPresent() ? "CONFIGURED" : "UNCONFIGURED");
        return result;
    }

    private Integer parseInteger(Object val) {
        return DevicePresenceService.asId(val);
    }

    private BigDecimal parseBigDecimal(Object val) {
        if (val instanceof BigDecimal) return (BigDecimal) val;
        if (val instanceof Number n && Double.isFinite(n.doubleValue())) return BigDecimal.valueOf(n.doubleValue());
        if (val instanceof String) {
            try { return new BigDecimal((String) val); } catch (Exception e) { return null; }
        }
        return null;
    }
}
