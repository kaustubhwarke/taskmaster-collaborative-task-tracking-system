package com.taskmaster.attachment.dto;

import java.time.Instant;
import java.util.UUID;
import lombok.Builder;

@Builder
public record AttachmentResponse(
        UUID id,
        UUID taskId,
        UUID uploadedBy,
        String fileName,
        String contentType,
        long sizeBytes,
        Instant createdAt
) {
}
