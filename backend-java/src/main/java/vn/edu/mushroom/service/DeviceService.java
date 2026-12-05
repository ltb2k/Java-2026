package vn.edu.mushroom.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.mushroom.dto.request.DeviceCommandRequest;
import vn.edu.mushroom.dto.request.DeviceRequest;
import vn.edu.mushroom.dto.response.DeviceResponse;
import vn.edu.mushroom.entity.Device;
import vn.edu.mushroom.entity.DeviceCommand;
import vn.edu.mushroom.entity.Room;
import vn.edu.mushroom.entity.Tray;
import vn.edu.mushroom.entity.enums.CommandStatus;
import vn.edu.mushroom.entity.enums.DeviceStatus;
import vn.edu.mushroom.exception.AppException;
import vn.edu.mushroom.repository.*;

import java.time.OffsetDateTime;
import java.util.*;
import java.util.concurrent.TimeoutException;

@Service
@RequiredArgsConstructor
public class DeviceService {

    private final DeviceRepository deviceRepository;
    private final RoomRepository roomRepository;
    private final TrayRepository trayRepository;
    private final DeviceCommandRepository commandRepository;
    private final UserRepository userRepository;
    private final MqttService mqttService;
    private final org.springframework.transaction.PlatformTransactionManager transactionManager;
    private final org.springframework.context.ApplicationEventPublisher events;
    private final ObjectMapper objectMapper = new ObjectMapper();

    private static final Set<String> VALID_ACTIONS = Set.of(
            "TURN_ON", "TURN_OFF", "CONFIG"
    );

    @Transactional(readOnly = true)
    public List<DeviceResponse> listDevices(Integer roomId, String deviceType, DeviceStatus status) {
        return deviceRepository.findWithFilters(roomId, deviceType, null).stream()
                .map(DeviceResponse::fromEntity)
                .filter(d -> status == null || d.getStatus() == status)
                .toList();
    }

    @Transactional(readOnly = true)
    public DeviceResponse getDeviceById(Integer id) {
        Device device = deviceRepository.findById(id)
                .orElseThrow(() -> AppException.notFound("Thiết bị không tồn tại"));
        return DeviceResponse.fromEntity(device);
    }

    @Transactional
    public DeviceResponse createDevice(DeviceRequest request) {
        Room room = null;
        if (request.getRoom_id() != null) {
            room = roomRepository.findById(request.getRoom_id())
                    .orElseThrow(() -> AppException.notFound("Phòng trồng không tồn tại"));
        }

        Tray tray = null;
        if (request.getTray_id() != null) {
            tray = trayRepository.findById(request.getTray_id())
                    .orElseThrow(() -> AppException.notFound("Khay trồng không tồn tại"));
        }

        Device device = Device.builder()
                .name(request.getName().trim())
                .deviceType(request.getDevice_type().trim().toUpperCase(Locale.ROOT))
                .room(room)
                .tray(tray)
                .isOn(false)
                .status(DeviceStatus.OFFLINE)
                .build();

        if (device.getRoom() == null) throw AppException.badRequest("Thiết bị phải được gán phòng");
        return DeviceResponse.fromEntity(deviceRepository.save(device));
    }

    @Transactional
    public DeviceResponse updateDevice(Integer id, DeviceRequest request) {
        Device device = deviceRepository.findForUpdate(id)
                .orElseThrow(() -> AppException.notFound("Thiết bị không tồn tại"));

        if (commandRepository.existsByDeviceIdAndStatus(id, CommandStatus.PENDING))
            throw new AppException("Chờ lệnh đang xử lý hoàn tất trước khi sửa thiết bị", HttpStatus.CONFLICT);

        if (request.getName() != null) device.setName(request.getName().trim());
        if (request.getDevice_type() != null) device.setDeviceType(request.getDevice_type().trim().toUpperCase(Locale.ROOT));

        if (request.getRoom_id() != null) {
            Room room = roomRepository.findById(request.getRoom_id())
                    .orElseThrow(() -> AppException.notFound("Phòng trồng không tồn tại"));
            device.setRoom(room);
        }

        if (request.getTray_id() != null) {
            Tray tray = trayRepository.findById(request.getTray_id())
                    .orElseThrow(() -> AppException.notFound("Khay trồng không tồn tại"));
            device.setTray(tray);
        }


        return DeviceResponse.fromEntity(deviceRepository.save(device));
    }

    @Transactional
    public Map<String, Object> deleteDevice(Integer id) {
        Device device = deviceRepository.findById(id)
                .orElseThrow(() -> AppException.notFound("Thiết bị không tồn tại"));
        deviceRepository.delete(device);

        Map<String, Object> result = new HashMap<>();
        result.put("message", "Xóa thiết bị thành công");
        return result;
    }

    /**
     * Send manual control command to device and await 10s ACK from ESP32.
     * SRS constraint: Không có ACK sau 10 giây không báo thành công.
     */
    public Map<String, Object> sendDeviceCommand(Integer deviceId, DeviceCommandRequest request, Integer userId) {
        String action = request.getAction() == null ? "" : request.getAction().trim().toUpperCase(Locale.ROOT);
        if (!VALID_ACTIONS.contains(action)) throw AppException.badRequest("Chỉ hỗ trợ TURN_ON, TURN_OFF và CONFIG");
        Map<String, Object> payload = request.getPayload() == null ? Map.of() : request.getPayload();
        if ("CONFIG".equals(action)) validateThermostat(payload);
        var tx = new org.springframework.transaction.support.TransactionTemplate(transactionManager);
        String commandId = UUID.randomUUID().toString();
        // Commit PENDING before publishing; no DB lock is held while waiting for hardware.
        Integer recordId = tx.execute(status -> {
            Device d = deviceRepository.findForUpdate(deviceId).orElseThrow(() -> AppException.notFound("Thiết bị không tồn tại"));
            if (!"FAN".equalsIgnoreCase(d.getDeviceType())) throw AppException.badRequest("Bản demo chỉ điều khiển thiết bị FAN");
            if (DeviceResponse.fromEntity(d).getStatus() != DeviceStatus.ONLINE)
                throw new AppException("Thiết bị chưa online hoặc cảm biến đang lỗi", HttpStatus.CONFLICT);
            if (commandRepository.existsByDeviceIdAndStatus(deviceId, CommandStatus.PENDING))
                throw new AppException("Thiết bị đang xử lý lệnh khác", HttpStatus.CONFLICT);
            String json;
            try { json = objectMapper.writeValueAsString(payload); }
            catch (Exception e) { throw AppException.badRequest("Payload không hợp lệ"); }
            DeviceCommand cmd = DeviceCommand.builder().commandId(commandId).device(d).action(action)
                    .payload(json).status(CommandStatus.PENDING)
                    .issuedBy(userId == null ? null : userRepository.findById(userId).orElse(null)).build();
            return commandRepository.saveAndFlush(cmd).getId();
        });
        Map<String, Object> ack;
        try { ack = mqttService.sendCommand(deviceId, commandId, action, payload, 10, recordId).join(); }
        catch (Exception ex) {
            boolean timeout = ex.getCause() instanceof TimeoutException;
            ack = Map.of("status", timeout ? "TIMEOUT" : "FAILED", "message", timeout
                    ? "Thiết bị không phản hồi trong 10 giây" : "Không thể gửi lệnh tới thiết bị");
        }
        boolean confirmed = "ACKED".equals(ack.get("status")) && ack.get("is_on") instanceof Boolean;
        if (confirmed && !"CONFIG".equals(action)) confirmed = Boolean.valueOf("TURN_ON".equals(action)).equals(ack.get("is_on"));
        final boolean success = confirmed;
        final Map<String, Object> result = ack;
        CommandStatus finalStatus = success ? CommandStatus.ACKED
                : "TIMEOUT".equals(ack.get("status")) ? CommandStatus.TIMEOUT : CommandStatus.FAILED;
        DeviceResponse response = tx.execute(status -> {
            DeviceCommand cmd = commandRepository.findById(recordId).orElseThrow();
            Device d = deviceRepository.findForUpdate(deviceId).orElseThrow();
            cmd.setStatus(finalStatus);
            try { cmd.setResult(objectMapper.writeValueAsString(result)); }
            catch (Exception e) { cmd.setResult("ACK không hợp lệ"); }
            if (success) {
                cmd.setAckedAt(OffsetDateTime.now());
                d.setIsOn((Boolean) result.get("is_on")); d.setLastSeenAt(OffsetDateTime.now());
                if ("CONFIG".equals(action)) {
                    d.setAutoEnabled((Boolean) payload.get("auto_enabled"));
                    d.setTemperatureOn(new java.math.BigDecimal(payload.get("temperature_on").toString()));
                    d.setTemperatureOff(new java.math.BigDecimal(payload.get("temperature_off").toString()));
                    d.setManualOverride(false);
                } else d.setManualOverride(true);
            }
            events.publishEvent(new vn.edu.mushroom.iot.IotChanged(d.getRoom().getId(), "command"));
            return DeviceResponse.fromEntity(d);
        });
        // Throw only after the terminal state has committed.
        if (!success) throw new AppException(String.valueOf(result.getOrDefault("message", "ACK không xác nhận đúng trạng thái quạt")),
                finalStatus == CommandStatus.TIMEOUT ? HttpStatus.GATEWAY_TIMEOUT : HttpStatus.BAD_GATEWAY,
                Map.of("command_id", commandId, "status", finalStatus.name()));
        return Map.of("status", "ACKED", "command_id", commandId, "device", response,
                "message", "Thiết bị đã xác nhận mức điều khiển quạt");
    }

    private void validateThermostat(Map<String, Object> payload) {
        if (!(payload.get("auto_enabled") instanceof Boolean)
                || !(payload.get("temperature_on") instanceof Number on)
                || !(payload.get("temperature_off") instanceof Number off)
                || !Double.isFinite(on.doubleValue()) || !Double.isFinite(off.doubleValue())
                || off.doubleValue() >= on.doubleValue() || off.doubleValue() < -40 || on.doubleValue() > 80)
            throw AppException.badRequest("Cần auto_enabled và -40 ≤ temperature_off < temperature_on ≤ 80");
    }

    @org.springframework.scheduling.annotation.Scheduled(fixedDelay = 30000, initialDelay = 30000)
    @Transactional
    public void recoverInterruptedCommands() {
        for (DeviceCommand cmd : commandRepository.findByStatusAndCreatedAtBefore(CommandStatus.PENDING, OffsetDateTime.now().minusSeconds(30))) {
            cmd.setStatus(CommandStatus.TIMEOUT);
            cmd.setResult("Không có ACK hợp lệ trước khi hết hạn (có thể backend đã khởi động lại)");
        }
    }

    @Transactional(readOnly = true)
    public List<vn.edu.mushroom.dto.response.DeviceCommandResponse> getDeviceCommandHistory(Integer deviceId) {
        return commandRepository.findByDeviceIdOrderByCreatedAtDesc(deviceId).stream().map(vn.edu.mushroom.dto.response.DeviceCommandResponse::fromEntity).toList();
    }
}
