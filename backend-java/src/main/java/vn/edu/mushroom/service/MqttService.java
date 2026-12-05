package vn.edu.mushroom.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import org.eclipse.paho.client.mqttv3.*;
import org.eclipse.paho.client.mqttv3.persist.MemoryPersistence;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.*;

@Service
public class MqttService {

    private static final Logger log = LoggerFactory.getLogger(MqttService.class);

    @Value("${app.mqtt.broker-url:}")
    private String brokerUrl;

    @Value("${app.mqtt.client-id:mushroom_spring_backend}")
    private String clientIdPrefix;

    private MqttClient client;
    private final ObjectMapper objectMapper = new ObjectMapper();
    private record Pending(Integer deviceId, CompletableFuture<Map<String, Object>> future) {}
    private final Map<String, Pending> pendingCommands = new ConcurrentHashMap<>();

    @Autowired
    private DevicePresenceService presenceService;
    @Value("${app.mqtt.username:}")
    private String username;
    @Value("${app.mqtt.password:}")
    private String password;

    @Autowired
    @Lazy
    private SensorService sensorService;

    @PostConstruct
    public void init() {
        if (brokerUrl == null || brokerUrl.isBlank()) {
            log.info("[MQTT] No broker URL configured. MQTT service disabled.");
            return;
        }

        try {
            String clientId = clientIdPrefix + "_" + UUID.randomUUID().toString().substring(0, 8);
            client = new MqttClient(brokerUrl, clientId, new MemoryPersistence());

            MqttConnectOptions options = new MqttConnectOptions();
            options.setAutomaticReconnect(true);
            options.setCleanSession(true);
            options.setConnectionTimeout(5);
            options.setKeepAliveInterval(30);
            if (!username.isBlank()) {
                options.setUserName(username);
                options.setPassword(password.toCharArray());
            }

            client.setCallback(new MqttCallbackExtended() {
                @Override
                public void connectComplete(boolean reconnect, String serverURI) {
                    log.info("[MQTT] Connected to broker: {} (reconnect={})", serverURI, reconnect);
                    subscribeToTopics();
                }

                @Override
                public void connectionLost(Throwable cause) {
                    log.warn("[MQTT] Connection lost to broker: {}", cause != null ? cause.getMessage() : "unknown");
                }

                @Override
                public void messageArrived(String topic, MqttMessage message) {
                    handleIncomingMessage(topic, message);
                }

                @Override
                public void deliveryComplete(IMqttDeliveryToken token) {
                }
            });

            log.info("[MQTT] Connecting to broker at {}", brokerUrl);
            client.connect(options);
        } catch (Exception e) {
            log.warn("[MQTT] Failed to initialize MQTT client: {}. Express/Spring Boot continues running.", e.getMessage());
        }
    }

    private void subscribeToTopics() {
        try {
            if (client != null && client.isConnected()) {
                client.subscribe("mushroom/telemetry/#", 1);
                client.subscribe("mushroom/devices/+/ack", 1);
                client.subscribe("mushroom/devices/+/state", 1);
                log.info("[MQTT] Subscribed to telemetry and device ACK topics.");
            }
        } catch (MqttException e) {
            log.error("[MQTT] Failed to subscribe: {}", e.getMessage());
        }
    }

    private void handleIncomingMessage(String topic, MqttMessage message) {
        try {
            String payloadStr = new String(message.getPayload(), StandardCharsets.UTF_8);
            @SuppressWarnings("unchecked")
            Map<String, Object> data = objectMapper.readValue(payloadStr, Map.class);

            if (message.isRetained()) return;
            String[] parts = topic.split("/");
            if (parts.length == 3 && "mushroom".equals(parts[0]) && "telemetry".equals(parts[1])) {
                Integer id = DevicePresenceService.asId(parts[2]);
                if (id == null || !id.equals(DevicePresenceService.asId(data.get("device_id"))))
                    throw new IllegalArgumentException("Telemetry device_id/topic mismatch");
                sensorService.handleMqttTelemetry(data);
            } else if (parts.length == 4 && "mushroom".equals(parts[0]) && "devices".equals(parts[1])) {
                Integer id = DevicePresenceService.asId(parts[2]);
                if (id == null || !id.equals(DevicePresenceService.asId(data.get("device_id"))))
                    throw new IllegalArgumentException("Device ID/topic mismatch");
                if ("state".equals(parts[3])) presenceService.heartbeat(id, data);
                else if ("ack".equals(parts[3])) acceptAck(id, data);
            }
        } catch (Exception e) {
            log.warn("[MQTT] Error processing message from topic {}: {}", topic, e.getMessage());
        }
    }

    public void acceptAck(Integer deviceId, Map<String, Object> data) {
        Object id = data.get("command_id");
        Pending pending = id instanceof String ? pendingCommands.get(id) : null;
        if (pending != null && pending.deviceId().equals(deviceId)
                && deviceId.equals(DevicePresenceService.asId(data.get("device_id")))
                && ("ACKED".equals(data.get("status")) || "FAILED".equals(data.get("status")))) {
            pending.future().complete(data);
        }
    }

    /**
     * Publishes a downlink command and awaits ACK up to timeoutSeconds (SRS requires 10s timeout).
     */
    public CompletableFuture<Map<String, Object>> sendCommand(
            Integer deviceId,
            String commandId,
            String action,
            Object payload,
            long timeoutSeconds,
            Integer commandSequence
    ) {
        CompletableFuture<Map<String, Object>> future = new CompletableFuture<>();

        if (client == null || !client.isConnected()) {
            Map<String, Object> errorResult = new HashMap<>();
            errorResult.put("status", "FAILED");
            errorResult.put("message", "Không thể kết nối đến thiết bị IoT (MQTT Broker offline)");
            future.complete(errorResult);
            return future;
        }

        try {
            Map<String, Object> msg = new HashMap<>();
            msg.put("command_id", commandId);
            msg.put("command_seq", commandSequence);
            msg.put("action", action);
            msg.put("payload", payload);
            msg.put("expires_at", java.time.Instant.now().plusSeconds(timeoutSeconds).getEpochSecond());

            String topic = "mushroom/devices/" + deviceId + "/commands";
            byte[] bytes = objectMapper.writeValueAsBytes(msg);

            pendingCommands.put(commandId, new Pending(deviceId, future));

            // Timeout after specified seconds (10s)
            future.orTimeout(timeoutSeconds, TimeUnit.SECONDS)
                    .whenComplete((res, ex) -> {
                        pendingCommands.remove(commandId);
                    });

            MqttMessage mqttMessage = new MqttMessage(bytes);
            mqttMessage.setQos(1);
            client.publish(topic, mqttMessage);

        } catch (Exception e) {
            pendingCommands.remove(commandId);
            Map<String, Object> errorResult = new HashMap<>();
            errorResult.put("status", "FAILED");
            errorResult.put("message", "Lỗi gửi lệnh điều khiển đến broker: " + e.getMessage());
            future.complete(errorResult);
        }

        return future;
    }

    public boolean isConnected() {
        return client != null && client.isConnected();
    }

    @org.springframework.scheduling.annotation.Scheduled(fixedDelay = 5000, initialDelay = 5000)
    public void retryInitialConnection() {
        if (client == null || client.isConnected()) return;
        try { client.reconnect(); }
        catch (MqttException e) { log.debug("[MQTT] Reconnect pending: {}", e.getReasonCode()); }
    }

    @PreDestroy
    public void cleanup() {
        try {
            if (client != null && client.isConnected()) {
                client.disconnect();
                client.close();
            }
        } catch (Exception ignored) {
        }
    }
}
