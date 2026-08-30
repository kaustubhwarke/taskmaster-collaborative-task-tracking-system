package com.taskmaster.event;

import java.util.UUID;

public record AttachmentUploadedEvent(UUID attachmentId, UUID taskId, UUID teamId, UUID uploaderId) {
}
