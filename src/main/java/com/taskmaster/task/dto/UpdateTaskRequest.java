package com.taskmaster.task.dto;

import com.taskmaster.task.domain.TaskPriority;
import jakarta.validation.constraints.Size;
import java.time.Instant;

public record UpdateTaskRequest(
        @Size(max = 255) String title,
        @Size(max = 10000) String description,
        Instant dueDate,
        TaskPriority priority,
        long version
) {
}
