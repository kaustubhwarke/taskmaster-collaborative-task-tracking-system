package com.taskmaster.task.dto;

import com.taskmaster.task.domain.TaskPriority;
import com.taskmaster.task.domain.TaskStatus;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Normalized set of task-listing query parameters, shared by the team-scoped listing endpoint
 * and the cross-team "my tasks" endpoint.
 */
public record TaskListQuery(
        UUID teamId,
        UUID assigneeId,
        List<TaskStatus> statuses,
        TaskPriority priority,
        Instant dueDateFrom,
        Instant dueDateTo,
        String search,
        String sort,
        String direction,
        String cursor,
        int size
) {
}
