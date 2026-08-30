package com.taskmaster.task.dto;

import com.taskmaster.task.domain.TaskPriority;
import com.taskmaster.task.domain.TaskStatus;
import java.time.Instant;
import java.util.UUID;
import lombok.Builder;

@Builder
public record TaskResponse(
        UUID id,
        UUID teamId,
        String title,
        String description,
        TaskStatus status,
        TaskPriority priority,
        Instant dueDate,
        UUID assigneeId,
        String assigneeName,
        UUID creatorId,
        String creatorName,
        boolean aiGeneratedDescription,
        long version,
        Instant createdAt,
        Instant updatedAt
) {
}
