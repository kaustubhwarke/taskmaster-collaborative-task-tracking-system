package com.taskmaster.notification.scheduler;

import com.taskmaster.notification.domain.NotificationType;
import com.taskmaster.notification.service.NotificationService;
import com.taskmaster.task.domain.Task;
import com.taskmaster.task.domain.TaskStatus;
import com.taskmaster.task.repository.TaskRepository;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Periodically scans for tasks whose due date falls within the configured window and notifies
 * the assignee. Runs on the request-independent scheduler thread (not the notification executor,
 * since it does its own fan-out of many small notification writes rather than one push).
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DueSoonReminderScheduler {

    private final TaskRepository taskRepository;
    private final NotificationService notificationService;
    private final NotificationSchedulerProperties properties;

    private static final List<TaskStatus> TERMINAL_STATUSES = List.of(TaskStatus.COMPLETED, TaskStatus.CANCELLED);

    @Scheduled(cron = "${taskmaster.notifications.due-soon-scan-cron}")
    @Transactional
    public void scanDueSoonTasks() {
        Instant now = Instant.now();
        Instant windowEnd = now.plus(Duration.ofHours(properties.getDueSoonWindowHours()));
        List<Task> dueSoon = taskRepository.findDueSoon(now, windowEnd, TERMINAL_STATUSES);

        log.debug("Due-soon scan found {} task(s) in the next {}h", dueSoon.size(), properties.getDueSoonWindowHours());
        for (Task task : dueSoon) {
            notificationService.createIfNotRecentlyNotified(
                    task.getAssignee().getId(), NotificationType.TASK_DUE_SOON, "TASK", task.getId(),
                    Map.of("taskId", task.getId().toString(), "taskTitle", task.getTitle(),
                            "dueDate", task.getDueDate().toString()),
                    Duration.ofHours(properties.getDueSoonWindowHours()));
        }
    }
}
