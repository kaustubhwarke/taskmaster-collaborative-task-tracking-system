package com.taskmaster.event;

import java.util.UUID;

public record TaskAssignedEvent(UUID taskId, UUID teamId, UUID previousAssigneeId, UUID newAssigneeId, UUID actorId) {
}
