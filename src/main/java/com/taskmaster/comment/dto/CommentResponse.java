package com.taskmaster.comment.dto;

import java.time.Instant;
import java.util.UUID;
import lombok.Builder;

@Builder
public record CommentResponse(
        UUID id,
        UUID taskId,
        UUID authorId,
        String authorName,
        String body,
        boolean edited,
        Instant createdAt,
        Instant updatedAt
) {
}
