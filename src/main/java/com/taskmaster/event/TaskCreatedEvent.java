package com.taskmaster.event;

import java.util.UUID;

public record TaskCreatedEvent(UUID taskId, UUID teamId, UUID actorId) {
}
