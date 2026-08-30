package com.taskmaster.event;

import java.util.UUID;

public record CommentAddedEvent(UUID commentId, UUID taskId, UUID teamId, UUID authorId) {
}
