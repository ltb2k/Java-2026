package vn.edu.mushroom;

import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.context.ActiveProfiles;
import vn.edu.mushroom.entity.*;
import vn.edu.mushroom.entity.enums.*;
import vn.edu.mushroom.dto.request.DeviceCommandRequest;
import vn.edu.mushroom.exception.AppException;
import vn.edu.mushroom.repository.*;
import vn.edu.mushroom.service.*;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@SpringBootTest(properties = "app.iot.presence-check-ms=600000")
@ActiveProfiles("test")
class IotIntegrationTest {
    @Autowired SensorService sensors;
    @Autowired DeviceService service;
    @Autowired DevicePresenceService presence;
    @Autowired SensorReadingRepository readings;
    @Autowired DeviceRepository devices;
    @Autowired RoomRepository rooms;
    @Autowired DeviceCommandRepository commands;
    @Autowired AlertRepository alerts;
    @Autowired ConsecutiveViolationRepository violations;
    @MockBean MqttService mqtt;
    Room room; Device sensor; Device fan;

    @BeforeEach void setup() {
        room = rooms.save(Room.builder().name("IoT integration").status(RoomStatus.ACTIVE).build());
        sensor = devices.save(Device.builder().name("Probe").deviceType("SENSOR").room(room).build());
        fan = devices.save(Device.builder().name("Fan").deviceType("FAN").room(room)
                .status(DeviceStatus.ONLINE).lastSeenAt(OffsetDateTime.now()).build());
    }
    @AfterEach void cleanup() {
        commands.deleteAll(commands.findByDeviceIdOrderByCreatedAtDesc(fan.getId()));
        readings.deleteAll(readings.findAll().stream().filter(r -> r.getRoom() != null && room.getId().equals(r.getRoom().getId())).toList());
        alerts.deleteAll(alerts.findAll().stream().filter(a -> a.getRoom() != null && room.getId().equals(a.getRoom().getId())).toList());
        violations.deleteAll(violations.findAll().stream().filter(v -> room.getId().equals(v.getRoom().getId())).toList());
        devices.deleteById(sensor.getId()); devices.deleteById(fan.getId()); rooms.deleteById(room.getId());
    }
    Map<String,Object> sample(String id, Object... items) {
        return Map.of("device_id", sensor.getId(), "message_id", id, "readings", List.of(items));
    }
    Map<String,Object> metric(String type, double value, String unit, String source) {
        return Map.of("sensor_type",type,"value",value,"unit",unit,"source",source);
    }
    DeviceCommandRequest command(String action) {
        DeviceCommandRequest r = new DeviceCommandRequest(); r.setAction(action); return r;
    }
    @Test void telemetryPersistsAllMetricsAndReplayDoesNotDuplicate() {
        long count = readings.count();
        var data = sample("boot-001", metric("TEMPERATURE",29,"°C","DHT22"),
                metric("HUMIDITY",65,"%","SUBSTRATE_PROBE"), metric("LIGHT",82,"%","LDR_RELATIVE"));
        sensors.handleMqttTelemetry(data); sensors.handleMqttTelemetry(data);
        assertEquals(count + 3, readings.count());
        var env = sensors.getLatestReadings(room.getId());
        assertEquals("SUBSTRATE_PROBE",env.getHumidity().getSource());
        assertEquals("%",env.getLight().getUnit());
        assertEquals("UNCONFIGURED",env.getLight().getThreshold_status());
    }
    @Test void invalidBatchRollsBackEarlierReadings() {
        long count = readings.count();
        assertThrows(AppException.class, () -> sensors.handleMqttTelemetry(sample("bad-batch",
                metric("TEMPERATURE",29,"°C","DHT22"), metric("HUMIDITY",150,"%","SUBSTRATE_PROBE"))));
        assertEquals(count, readings.count());
    }
    @Test void unknownDeviceAndSpoofedRoomAreRejected() {
        var data = new HashMap<>(sample("wrong-room",metric("LIGHT",50,"%","LDR_RELATIVE")));
        data.put("room_id", -1);
        assertThrows(AppException.class, () -> sensors.handleMqttTelemetry(data));
        data.remove("room_id"); data.put("device_id", -1);
        assertThrows(AppException.class, () -> sensors.handleMqttTelemetry(data));
    }
    @Test void uncalibratedLdrCannotClaimLux() {
        assertThrows(AppException.class, () -> sensors.handleMqttTelemetry(sample("false-lux",metric("LIGHT",82,"lux","LDR_RELATIVE"))));
    }
    @Test void heartbeatsTrackStateAndExpireWithoutInventingPhysicalOff() {
        presence.heartbeat(fan.getId(),Map.of("device_id",fan.getId(),"online",true,"is_on",true));
        Device d=devices.findById(fan.getId()).orElseThrow(); assertTrue(d.getIsOn());
        d.setLastSeenAt(OffsetDateTime.now().minusSeconds(65)); devices.save(d);
        presence.expireDevices();
        d=devices.findById(fan.getId()).orElseThrow(); assertEquals(DeviceStatus.OFFLINE,d.getStatus());
        assertTrue(d.getIsOn());
    }
    @Test void failedCommandHistorySurvivesHttpError() {
        when(mqtt.sendCommand(anyInt(),anyString(),anyString(),any(),anyLong(),anyInt()))
                .thenReturn(CompletableFuture.completedFuture(Map.of("status","FAILED","message","offline")));
        assertThrows(AppException.class,()->service.sendDeviceCommand(fan.getId(),command("TURN_ON"),null));
        assertEquals(CommandStatus.FAILED,commands.findByDeviceIdOrderByCreatedAtDesc(fan.getId()).get(0).getStatus());
        assertFalse(devices.findById(fan.getId()).orElseThrow().getIsOn());
    }
    @Test void timeoutHistorySurvivesHttpError() {
        when(mqtt.sendCommand(anyInt(),anyString(),anyString(),any(),anyLong(),anyInt()))
                .thenReturn(CompletableFuture.failedFuture(new TimeoutException()));
        AppException ex=assertThrows(AppException.class,()->service.sendDeviceCommand(fan.getId(),command("TURN_ON"),null));
        assertEquals(504,ex.getStatus().value());
        assertEquals(CommandStatus.TIMEOUT,commands.findByDeviceIdOrderByCreatedAtDesc(fan.getId()).get(0).getStatus());
    }
    @Test void ackMustConfirmRequestedOutput() {
        when(mqtt.sendCommand(anyInt(),anyString(),anyString(),any(),anyLong(),anyInt()))
                .thenReturn(CompletableFuture.completedFuture(Map.of("status","ACKED","is_on",false)));
        assertThrows(AppException.class,()->service.sendDeviceCommand(fan.getId(),command("TURN_ON"),null));
        assertEquals(CommandStatus.FAILED,commands.findByDeviceIdOrderByCreatedAtDesc(fan.getId()).get(0).getStatus());
    }
    @Test void confirmedConfigIsSavedAndNoUserEntityLeaks() {
        when(mqtt.sendCommand(anyInt(),anyString(),anyString(),any(),anyLong(),anyInt()))
                .thenReturn(CompletableFuture.completedFuture(Map.of("status","ACKED","is_on",false)));
        var request=command("CONFIG"); request.setPayload(Map.of("auto_enabled",true,"temperature_on",30,"temperature_off",28));
        service.sendDeviceCommand(fan.getId(),request,null);
        Device d=devices.findById(fan.getId()).orElseThrow(); assertTrue(d.getAutoEnabled());
        assertEquals(0,d.getTemperatureOn().compareTo(new BigDecimal("30")));
        assertEquals(CommandStatus.ACKED,service.getDeviceCommandHistory(fan.getId()).get(0).status());
    }
    @Test void offlineDeviceCannotReceiveCommands() {
        fan.setLastSeenAt(OffsetDateTime.now().minusSeconds(65)); devices.save(fan);
        assertEquals(409,assertThrows(AppException.class,()->service.sendDeviceCommand(fan.getId(),command("TURN_ON"),null)).getStatus().value());
        verifyNoInteractions(mqtt);
    }
    @Test void staleReadingIsClearlyMarked() {
        readings.save(SensorReading.builder().room(room).device(sensor).sensorType(SensorType.TEMPERATURE)
                .unit("°C").value(BigDecimal.TEN).recordedAt(OffsetDateTime.now().minusSeconds(100)).build());
        assertTrue(sensors.getLatestReadings(room.getId()).getTemperature().isStale());
    }
}
