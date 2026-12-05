package vn.edu.mushroom.dto.response;

import vn.edu.mushroom.entity.DeviceCommand;
import vn.edu.mushroom.entity.enums.CommandStatus;
import java.time.OffsetDateTime;

public record DeviceCommandResponse(Integer id, String command_id, Integer device_id, String action,
        CommandStatus status, String payload, String result, Integer issued_by,
        OffsetDateTime created_at, OffsetDateTime acked_at) {
    public static DeviceCommandResponse fromEntity(DeviceCommand c) {
        return new DeviceCommandResponse(c.getId(), c.getCommandId(), c.getDevice().getId(), c.getAction(),
                c.getStatus(), c.getPayload(), c.getResult(), c.getIssuedBy() == null ? null : c.getIssuedBy().getId(),
                c.getCreatedAt(), c.getAckedAt());
    }
}
