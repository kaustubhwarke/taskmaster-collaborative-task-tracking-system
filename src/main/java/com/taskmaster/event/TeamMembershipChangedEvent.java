package com.taskmaster.event;

import java.util.UUID;

/**
 * Published whenever a membership row is created, role-changed, or removed. Carries IDs only —
 * never entities — so it is safe to consume from async/event-listener threads (see AsyncConfig).
 */
public record TeamMembershipChangedEvent(UUID teamId, UUID userId) {
}
