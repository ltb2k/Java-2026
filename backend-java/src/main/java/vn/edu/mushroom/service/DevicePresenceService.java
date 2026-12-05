package vn.edu.mushroom.service;

import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.mushroom.entity.Device;
import vn.edu.mushroom.entity.enums.DeviceStatus;
import vn.edu.mushroom.exception.AppException;
import vn.edu.mushroom.iot.IotChanged;
import vn.edu.mushroom.repository.DeviceRepository;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class DevicePresenceService {
    private final DeviceRepository devices;
    private final ApplicationEventPublisher events;

    @Transactional
    public void heartbeat(Integer id, Map<String, Object> data) {
        if (!id.equals(asId(data.get("device_id")))) throw AppException.badRequest("ID heartbeat không khớp topic");
        Device d = devices.findForUpdate(id).orElseThrow(() -> AppException.notFound("Thiết bị chưa đăng ký"));
        if (d.getRoom() == null) throw AppException.badRequest("Thiết bị chưa có phòng");
        if (!(data.get("online") instanceof Boolean)) throw AppException.badRequest("online phải là boolean");
        d.setLastSeenAt(OffsetDateTime.now());
        d.setStatus(Boolean.TRUE.equals(data.get("online"))
                ? (Boolean.FALSE.equals(data.get("sensor_ok")) ? DeviceStatus.ERROR : DeviceStatus.ONLINE)
                : DeviceStatus.OFFLINE);
        if (data.get("is_on") instanceof Boolean on) d.setIsOn(on);
        if (data.get("auto_enabled") instanceof Boolean enabled) d.setAutoEnabled(enabled);
        if (data.get("manual_override") instanceof Boolean override) d.setManualOverride(override);
        if (data.get("temperature_on") instanceof Number on && data.get("temperature_off") instanceof Number off) {
            BigDecimal upper = new BigDecimal(on.toString()), lower = new BigDecimal(off.toString());
            if (lower.compareTo(upper) >= 0 || lower.doubleValue() < -40 || upper.doubleValue() > 80)
                throw AppException.badRequest("Ngưỡng thermostat không hợp lệ");
            d.setTemperatureOn(upper); d.setTemperatureOff(lower);
        }
        events.publishEvent(new IotChanged(d.getRoom().getId(), "device"));
    }

    @Scheduled(fixedDelayString = "${app.iot.presence-check-ms:5000}", initialDelayString = "${app.iot.presence-check-ms:5000}")
    @Transactional
    public void expireDevices() {
        OffsetDateTime cutoff = OffsetDateTime.now().minusSeconds(60);
        for (Integer id : devices.findStaleIds(cutoff)) {
            Device d = devices.findForUpdate(id).orElse(null);
            if (d == null || d.getStatus() == DeviceStatus.OFFLINE
                    || (d.getLastSeenAt() != null && !d.getLastSeenAt().isBefore(cutoff))) continue;
            d.setStatus(DeviceStatus.OFFLINE);
            // Last confirmed GPIO state is preserved, never invent a physical OFF ACK.
            events.publishEvent(new IotChanged(d.getRoom() != null ? d.getRoom().getId() : null, "device"));
        }
    }

    public static Integer asId(Object value) {
        try {
            if (value == null) return null;
            return new BigDecimal(value.toString()).intValueExact();
        } catch (RuntimeException ex) { return null; }
    }
}
