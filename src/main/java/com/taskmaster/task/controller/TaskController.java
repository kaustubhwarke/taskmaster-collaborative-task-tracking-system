package com.taskmaster.task.controller;

import com.taskmaster.common.web.CursorPageResponse;
import com.taskmaster.security.UserPrincipal;
import com.taskmaster.task.domain.TaskPriority;
import com.taskmaster.task.domain.TaskStatus;
import com.taskmaster.task.dto.AssignTaskRequest;
import com.taskmaster.task.dto.CreateTaskRequest;
import com.taskmaster.task.dto.TaskListQuery;
import com.taskmaster.task.dto.TaskResponse;
import com.taskmaster.task.dto.UpdateTaskRequest;
import com.taskmaster.task.dto.UpdateTaskStatusRequest;
import com.taskmaster.task.service.TaskService;
import jakarta.validation.Valid;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class TaskController {

    private final TaskService taskService;

    @PostMapping("/teams/{teamId}/tasks")
    @PreAuthorize("@teamSecurity.isMember(#teamId, authentication)")
    @ResponseStatus(HttpStatus.CREATED)
    public TaskResponse createTask(@AuthenticationPrincipal UserPrincipal principal, @PathVariable UUID teamId,
                                    @Valid @RequestBody CreateTaskRequest request) {
        return taskService.createTask(teamId, principal.getId(), request);
    }

    @GetMapping("/teams/{teamId}/tasks")
    @PreAuthorize("@teamSecurity.isMember(#teamId, authentication)")
    public CursorPageResponse<TaskResponse> listTeamTasks(
            @PathVariable UUID teamId,
            @RequestParam(required = false) UUID assigneeId,
            @RequestParam(required = false) List<TaskStatus> status,
            @RequestParam(required = false) TaskPriority priority,
            @RequestParam(required = false) Instant dueDateFrom,
            @RequestParam(required = false) Instant dueDateTo,
            @RequestParam(required = false) String search,
            @RequestParam(required = false, defaultValue = "createdAt") String sort,
            @RequestParam(required = false, defaultValue = "desc") String direction,
            @RequestParam(required = false) String cursor,
            @RequestParam(required = false, defaultValue = "20") int size) {
        return taskService.listTasks(new TaskListQuery(teamId, assigneeId, status, priority, dueDateFrom, dueDateTo,
                search, sort, direction, cursor, size));
    }

    @GetMapping("/tasks/me")
    public CursorPageResponse<TaskResponse> listMyTasks(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(required = false) List<TaskStatus> status,
            @RequestParam(required = false) TaskPriority priority,
            @RequestParam(required = false) Instant dueDateFrom,
            @RequestParam(required = false) Instant dueDateTo,
            @RequestParam(required = false) String search,
            @RequestParam(required = false, defaultValue = "createdAt") String sort,
            @RequestParam(required = false, defaultValue = "desc") String direction,
            @RequestParam(required = false) String cursor,
            @RequestParam(required = false, defaultValue = "20") int size) {
        return taskService.listTasks(new TaskListQuery(null, principal.getId(), status, priority, dueDateFrom,
                dueDateTo, search, sort, direction, cursor, size));
    }

    @GetMapping("/tasks/{taskId}")
    public TaskResponse getTask(@PathVariable UUID taskId) {
        return taskService.getTask(taskId);
    }

    @PatchMapping("/tasks/{taskId}")
    public TaskResponse updateTask(@AuthenticationPrincipal UserPrincipal principal, @PathVariable UUID taskId,
                                    @Valid @RequestBody UpdateTaskRequest request) {
        return taskService.updateTask(taskId, principal.getId(), request);
    }

    @DeleteMapping("/tasks/{taskId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteTask(@AuthenticationPrincipal UserPrincipal principal, @PathVariable UUID taskId) {
        taskService.deleteTask(taskId, principal.getId());
    }

    @PatchMapping("/tasks/{taskId}/status")
    public TaskResponse updateStatus(@AuthenticationPrincipal UserPrincipal principal, @PathVariable UUID taskId,
                                       @Valid @RequestBody UpdateTaskStatusRequest request) {
        return taskService.updateStatus(taskId, principal.getId(), request.status());
    }

    @PatchMapping("/tasks/{taskId}/assign")
    public TaskResponse assign(@AuthenticationPrincipal UserPrincipal principal, @PathVariable UUID taskId,
                                 @RequestBody AssignTaskRequest request) {
        return taskService.assign(taskId, principal.getId(), request);
    }
}
