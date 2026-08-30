package com.taskmaster.notification.scheduler;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.taskmaster.notification.domain.NotificationType;
import com.taskmaster.notification.service.NotificationService;
import com.taskmaster.task.domain.Task;
import com.taskmaster.task.repository.TaskRepository;
import com.taskmaster.user.domain.User;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class DueSoonReminderSchedulerTest {

    @Mock
    private TaskRepository taskRepository;
    @Mock
    private NotificationService notificationService;

    @Test
    void scanDueSoonTasks_notifiesAssigneeForEachDueSoonTask() {
        NotificationSchedulerProperties properties = new NotificationSchedulerProperties();
        properties.setDueSoonWindowHours(24);
        DueSoonReminderScheduler scheduler = new DueSoonReminderScheduler(taskRepository, notificationService, properties);

        UUID assigneeId = UUID.randomUUID();
        User assignee = User.builder().build();
        assignee.setId(assigneeId);
        Task task = Task.builder().assignee(assignee).title("Due soon task").dueDate(Instant.now().plusSeconds(3600)).build();
        task.setId(UUID.randomUUID());

        when(taskRepository.findDueSoon(any(), any(), any())).thenReturn(List.of(task));

        scheduler.scanDueSoonTasks();

        verify(notificationService).createIfNotRecentlyNotified(eq(assigneeId), eq(NotificationType.TASK_DUE_SOON),
                eq("TASK"), eq(task.getId()), any(), eq(Duration.ofHours(24)));
    }

    @Test
    void scanDueSoonTasks_noOpWhenNothingDueSoon() {
        NotificationSchedulerProperties properties = new NotificationSchedulerProperties();
        DueSoonReminderScheduler scheduler = new DueSoonReminderScheduler(taskRepository, notificationService, properties);
        when(taskRepository.findDueSoon(any(), any(), any())).thenReturn(List.of());

        scheduler.scanDueSoonTasks();

        verify(notificationService, org.mockito.Mockito.never())
                .createIfNotRecentlyNotified(any(), any(), any(), any(), any(), any());
    }
}
