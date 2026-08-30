package com.taskmaster.notification.dto;

import com.taskmaster.notification.domain.NotificationType;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import lombok.Builder;

@Builder
public record NotificationResponse(
        UUID id,
        NotificationType type,
        String relatedEntityType,
        UUID relatedEntityId,
        Map<String, Object> payload,
        boolean read,
        Instant createdAt
) {
}
