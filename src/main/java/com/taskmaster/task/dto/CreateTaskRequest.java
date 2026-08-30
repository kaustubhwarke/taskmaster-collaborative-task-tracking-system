package com.taskmaster.task.dto;

import com.taskmaster.task.domain.TaskPriority;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.UUID;

public record CreateTaskRequest(
        @NotBlank @Size(max = 255) String title,
        @Size(max = 10000) String description,
        Instant dueDate,
        TaskPriority priority,
        UUID assigneeId
) {
}
