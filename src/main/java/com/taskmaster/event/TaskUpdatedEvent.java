package com.taskmaster.event;

import java.util.UUID;

public record TaskUpdatedEvent(UUID taskId, UUID teamId, UUID actorId) {
}
