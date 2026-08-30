package com.taskmaster.task.service;

import com.taskmaster.common.config.CacheConfig;
import com.taskmaster.common.exception.BadRequestException;
import com.taskmaster.common.exception.ForbiddenOperationException;
import com.taskmaster.common.exception.ResourceNotFoundException;
import com.taskmaster.common.web.CursorPageResponse;
import com.taskmaster.common.web.CursorUtils;
import com.taskmaster.event.TaskAssignedEvent;
import com.taskmaster.event.TaskCreatedEvent;
import com.taskmaster.event.TaskStatusChangedEvent;
import com.taskmaster.event.TaskUpdatedEvent;
import com.taskmaster.security.TeamSecurity;
import com.taskmaster.task.domain.Task;
import com.taskmaster.task.domain.TaskStatus;
import com.taskmaster.task.dto.AssignTaskRequest;
import com.taskmaster.task.dto.CreateTaskRequest;
import com.taskmaster.task.dto.TaskListQuery;
import com.taskmaster.task.dto.TaskResponse;
import com.taskmaster.task.dto.UpdateTaskRequest;
import com.taskmaster.task.mapper.TaskMapper;
import com.taskmaster.task.repository.TaskRepository;
import com.taskmaster.task.repository.TaskSortField;
import com.taskmaster.task.repository.TaskSpecification;
import com.taskmaster.team.domain.Team;
import com.taskmaster.team.domain.TeamRole;
import com.taskmaster.team.repository.TeamRepository;
import com.taskmaster.user.domain.User;
import com.taskmaster.user.repository.UserRepository;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageRequest;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional
public class TaskService {

    private static final int MAX_PAGE_SIZE = 100;
    private static final int DEFAULT_PAGE_SIZE = 20;

    private final TaskRepository taskRepository;
    private final TeamRepository teamRepository;
    private final UserRepository userRepository;
    private final TaskMapper taskMapper;
    private final TeamSecurity teamSecurity;
    private final ApplicationEventPublisher eventPublisher;

    public TaskResponse createTask(UUID teamId, UUID creatorId, CreateTaskRequest request) {
        Team team = teamRepository.findById(teamId)
                .orElseThrow(() -> new ResourceNotFoundException("Team", teamId));
        User creator = userRepository.findById(creatorId)
                .orElseThrow(() -> new ResourceNotFoundException("User", creatorId));

        User assignee = null;
        if (request.assigneeId() != null) {
            assignee = requireTeamMember(teamId, request.assigneeId());
        }

        Task task = Task.builder()
                .team(team)
                .title(request.title())
                .description(request.description())
                .dueDate(request.dueDate())
                .priority(request.priority() == null ? com.taskmaster.task.domain.TaskPriority.MEDIUM : request.priority())
                .assignee(assignee)
                .creator(creator)
                .build();
        task = taskRepository.save(task);

        eventPublisher.publishEvent(new TaskCreatedEvent(task.getId(), teamId, creatorId));
        if (assignee != null) {
            eventPublisher.publishEvent(new TaskAssignedEvent(task.getId(), teamId, null, assignee.getId(), creatorId));
        }
        return taskMapper.toResponse(task);
    }

    @Transactional(readOnly = true)
    public CursorPageResponse<TaskResponse> listTasks(TaskListQuery query) {
        int size = normalizeSize(query.size());
        TaskSortField sortField = TaskSortField.fromParam(query.sort());
        boolean ascending = "asc".equalsIgnoreCase(query.direction());

        CursorUtils.CursorKey cursorKey = (query.cursor() == null || query.cursor().isBlank())
                ? null
                : CursorUtils.decode(query.cursor());

        var spec = TaskSpecification.build(query, sortField, ascending, cursorKey);
        // Ordering is set inside the Specification itself (see TaskSpecification#build) so a
        // custom CASE-expression rank (used for PRIORITY) stays consistent with the keyset
        // boundary predicate; passing an unsorted Pageable here avoids Spring Data overwriting it.
        List<Task> fetched = taskRepository.findAll(spec, PageRequest.of(0, size + 1)).getContent();

        boolean hasMore = fetched.size() > size;
        List<Task> page = hasMore ? fetched.subList(0, size) : fetched;

        String nextCursor = null;
        if (hasMore && !page.isEmpty()) {
            Task last = page.get(page.size() - 1);
            nextCursor = CursorUtils.encode(sortField.toCursorValue(last), last.getId());
        }

        List<TaskResponse> content = page.stream().map(taskMapper::toResponse).toList();
        return CursorPageResponse.of(content, nextCursor, hasMore);
    }

    @Transactional(readOnly = true)
    @Cacheable(value = CacheConfig.TASK_BY_ID, key = "#taskId")
    public TaskResponse getTask(UUID taskId) {
        return taskMapper.toResponse(getTaskOrThrow(taskId));
    }

    @CacheEvict(value = CacheConfig.TASK_BY_ID, key = "#taskId")
    public TaskResponse updateTask(UUID taskId, UUID actorId, UpdateTaskRequest request) {
        Task task = getTaskOrThrow(taskId);
        assertCanModify(task, actorId);

        // Hibernate ignores an application-set value on a managed entity's @Version field for
        // its own optimistic-lock check — it always compares against the version snapshot it
        // captured when the entity was loaded, not whatever the field currently holds. So the
        // client-supplied version has to be checked explicitly here; relying on
        // task.setVersion(request.version()) below (as this used to) silently never rejected a
        // stale write. The try/catch on save() still guards the genuine race — two requests that
        // both pass this check with the same version and then update concurrently.
        if (!task.getVersion().equals(request.version())) {
            throw new com.taskmaster.common.exception.ConflictException(
                    "Task was modified by someone else. Reload and try again.");
        }
        if (request.title() != null && !request.title().isBlank()) {
            task.setTitle(request.title());
        }
        if (request.description() != null) {
            task.setDescription(request.description());
        }
        if (request.dueDate() != null) {
            task.setDueDate(request.dueDate());
        }
        if (request.priority() != null) {
            task.setPriority(request.priority());
        }
        try {
            task = taskRepository.save(task);
        } catch (ObjectOptimisticLockingFailureException ex) {
            throw new com.taskmaster.common.exception.ConflictException(
                    "Task was modified by someone else. Reload and try again.");
        }
        eventPublisher.publishEvent(new TaskUpdatedEvent(taskId, task.getTeam().getId(), actorId));
        return taskMapper.toResponse(task);
    }

    @CacheEvict(value = CacheConfig.TASK_BY_ID, key = "#taskId")
    public TaskResponse updateStatus(UUID taskId, UUID actorId, TaskStatus newStatus) {
        Task task = getTaskOrThrow(taskId);
        requireTeamMember(task.getTeam().getId(), actorId);
        TaskStatus oldStatus = task.getStatus();
        task.changeStatus(newStatus);
        task = taskRepository.save(task);
        eventPublisher.publishEvent(new TaskStatusChangedEvent(taskId, task.getTeam().getId(), oldStatus, newStatus, actorId));
        return taskMapper.toResponse(task);
    }

    @CacheEvict(value = CacheConfig.TASK_BY_ID, key = "#taskId")
    public TaskResponse assign(UUID taskId, UUID actorId, AssignTaskRequest request) {
        Task task = getTaskOrThrow(taskId);
        requireTeamMember(task.getTeam().getId(), actorId);

        UUID previousAssigneeId = task.getAssignee() == null ? null : task.getAssignee().getId();
        if (request.assigneeId() == null) {
            task.setAssignee(null);
        } else {
            task.setAssignee(requireTeamMember(task.getTeam().getId(), request.assigneeId()));
        }
        task = taskRepository.save(task);
        eventPublisher.publishEvent(
                new TaskAssignedEvent(taskId, task.getTeam().getId(), previousAssigneeId, request.assigneeId(), actorId));
        return taskMapper.toResponse(task);
    }

    @CacheEvict(value = CacheConfig.TASK_BY_ID, key = "#taskId")
    public void deleteTask(UUID taskId, UUID actorId) {
        Task task = getTaskOrThrow(taskId);
        assertCanModify(task, actorId);
        taskRepository.delete(task);
    }

    private void assertCanModify(Task task, UUID actorId) {
        boolean isCreator = task.getCreator().getId().equals(actorId);
        if (isCreator) {
            return;
        }
        if (!teamSecurity.hasRole(task.getTeam().getId(), actorId, TeamRole.ADMIN)) {
            throw new ForbiddenOperationException("Only the task creator or a team admin/owner can do this");
        }
    }

    private User requireTeamMember(UUID teamId, UUID userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User", userId));
        if (!teamSecurity.isMemberById(teamId, userId)) {
            throw new BadRequestException("User is not a member of this team");
        }
        return user;
    }

    private Task getTaskOrThrow(UUID taskId) {
        return taskRepository.findById(taskId)
                .orElseThrow(() -> new ResourceNotFoundException("Task", taskId));
    }

    private int normalizeSize(int requested) {
        if (requested <= 0) {
            return DEFAULT_PAGE_SIZE;
        }
        return Math.min(requested, MAX_PAGE_SIZE);
    }
}
