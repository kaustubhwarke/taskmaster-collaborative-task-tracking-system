package com.taskmaster.notification.listener;

import com.taskmaster.comment.domain.Comment;
import com.taskmaster.comment.repository.CommentRepository;
import com.taskmaster.common.config.AsyncConfig;
import com.taskmaster.event.CommentAddedEvent;
import com.taskmaster.event.TaskAssignedEvent;
import com.taskmaster.event.TaskStatusChangedEvent;
import com.taskmaster.event.TaskUpdatedEvent;
import com.taskmaster.notification.domain.NotificationType;
import com.taskmaster.notification.service.NotificationService;
import com.taskmaster.task.domain.Task;
import com.taskmaster.task.repository.TaskRepository;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Reacts to domain events published by TaskService/CommentService, fires only after the
 * originating transaction commits (so it never sees a not-yet-durable row), and runs on the
 * dedicated notification executor so a slow push never blocks the request thread. Each handler
 * opens its own transaction/session (the original request's is already closed by AFTER_COMMIT
 * time) so lazy associations like task.getAssignee() can be traversed safely, and so the
 * notification rows this handler writes are committed independently — see
 * AsyncConfig/IMPLEMENTATION_PLAN.md on why entities must never cross thread boundaries without a
 * session of their own.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class TaskNotificationEventListener {

    private final TaskRepository taskRepository;
    private final CommentRepository commentRepository;
    private final NotificationService notificationService;

    @Async(AsyncConfig.NOTIFICATION_EXECUTOR)
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void onTaskAssigned(TaskAssignedEvent event) {
        if (event.newAssigneeId() == null || event.newAssigneeId().equals(event.actorId())) {
            return;
        }
        findTask(event.taskId()).ifPresent(task -> notificationService.createAndPush(
                event.newAssigneeId(), NotificationType.TASK_ASSIGNED, "TASK", task.getId(),
                Map.of("taskId", task.getId().toString(), "taskTitle", task.getTitle())));
    }

    @Async(AsyncConfig.NOTIFICATION_EXECUTOR)
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void onTaskStatusChanged(TaskStatusChangedEvent event) {
        findTask(event.taskId()).ifPresent(task -> {
            for (UUID recipientId : recipientsExcludingActor(task, event.actorId())) {
                notificationService.createAndPush(recipientId, NotificationType.TASK_UPDATED, "TASK", task.getId(),
                        Map.of("taskId", task.getId().toString(), "taskTitle", task.getTitle(),
                                "newStatus", event.newStatus().name()));
            }
        });
    }

    @Async(AsyncConfig.NOTIFICATION_EXECUTOR)
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void onTaskUpdated(TaskUpdatedEvent event) {
        findTask(event.taskId()).ifPresent(task -> {
            for (UUID recipientId : recipientsExcludingActor(task, event.actorId())) {
                notificationService.createAndPush(recipientId, NotificationType.TASK_UPDATED, "TASK", task.getId(),
                        Map.of("taskId", task.getId().toString(), "taskTitle", task.getTitle()));
            }
        });
    }

    @Async(AsyncConfig.NOTIFICATION_EXECUTOR)
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void onCommentAdded(CommentAddedEvent event) {
        findTask(event.taskId()).ifPresent(task -> {
            Set<UUID> recipients = new HashSet<>(recipientsExcludingActor(task, event.authorId()));
            for (Comment comment : commentRepository.findByTaskId(task.getId(), org.springframework.data.domain.Pageable.unpaged())) {
                UUID priorAuthorId = comment.getAuthor().getId();
                if (!priorAuthorId.equals(event.authorId())) {
                    recipients.add(priorAuthorId);
                }
            }
            for (UUID recipientId : recipients) {
                notificationService.createAndPush(recipientId, NotificationType.COMMENT_ADDED, "TASK", task.getId(),
                        Map.of("taskId", task.getId().toString(), "taskTitle", task.getTitle()));
            }
        });
    }

    private Set<UUID> recipientsExcludingActor(Task task, UUID actorId) {
        Set<UUID> recipients = new HashSet<>();
        if (task.getAssignee() != null) {
            recipients.add(task.getAssignee().getId());
        }
        recipients.add(task.getCreator().getId());
        recipients.remove(actorId);
        return recipients;
    }

    private java.util.Optional<Task> findTask(UUID taskId) {
        var task = taskRepository.findById(taskId);
        if (task.isEmpty()) {
            log.warn("Task {} no longer exists; skipping notification dispatch", taskId);
        }
        return task;
    }
}
