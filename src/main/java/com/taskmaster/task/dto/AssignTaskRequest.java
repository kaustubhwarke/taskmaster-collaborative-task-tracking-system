package com.taskmaster.task.dto;

import java.util.UUID;

public record AssignTaskRequest(UUID assigneeId) {
}
