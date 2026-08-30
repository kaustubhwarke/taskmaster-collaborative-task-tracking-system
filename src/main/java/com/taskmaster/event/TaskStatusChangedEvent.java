package com.taskmaster.event;

import com.taskmaster.task.domain.TaskStatus;
import java.util.UUID;

public record TaskStatusChangedEvent(UUID taskId, UUID teamId, TaskStatus oldStatus, TaskStatus newStatus, UUID actorId) {
}
