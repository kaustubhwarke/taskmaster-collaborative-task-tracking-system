package com.taskmaster.notification.listener;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.taskmaster.comment.domain.Comment;
import com.taskmaster.comment.repository.CommentRepository;
import com.taskmaster.event.CommentAddedEvent;
import com.taskmaster.event.TaskAssignedEvent;
import com.taskmaster.event.TaskStatusChangedEvent;
import com.taskmaster.event.TaskUpdatedEvent;
import com.taskmaster.notification.domain.NotificationType;
import com.taskmaster.notification.service.NotificationService;
import com.taskmaster.task.domain.Task;
import com.taskmaster.task.domain.TaskStatus;
import com.taskmaster.task.repository.TaskRepository;
import com.taskmaster.team.domain.Team;
import com.taskmaster.user.domain.User;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

@ExtendWith(MockitoExtension.class)
class TaskNotificationEventListenerTest {

    @Mock
    private TaskRepository taskRepository;
    @Mock
    private CommentRepository commentRepository;
    @Mock
    private NotificationService notificationService;

    private TaskNotificationEventListener listener;

    private UUID teamId;
    private UUID creatorId;
    private UUID assigneeId;
    private Task task;

    @BeforeEach
    void setUp() {
        listener = new TaskNotificationEventListener(taskRepository, commentRepository, notificationService);

        teamId = UUID.randomUUID();
        creatorId = UUID.randomUUID();
        assigneeId = UUID.randomUUID();

        Team team = Team.builder().build();
        team.setId(teamId);
        User creator = User.builder().fullName("Creator").build();
        creator.setId(creatorId);
        User assignee = User.builder().fullName("Assignee").build();
        assignee.setId(assigneeId);

        task = Task.builder().team(team).creator(creator).assignee(assignee).title("A task").build();
        task.setId(UUID.randomUUID());
    }

    @Test
    void onTaskAssigned_notifiesNewAssignee() {
        when(taskRepository.findById(task.getId())).thenReturn(Optional.of(task));

        listener.onTaskAssigned(new TaskAssignedEvent(task.getId(), teamId, null, assigneeId, creatorId));

        verify(notificationService).createAndPush(eq(assigneeId), eq(NotificationType.TASK_ASSIGNED), eq("TASK"),
                eq(task.getId()), any());
    }

    @Test
    void onTaskAssigned_skipsWhenAssignedToSelf() {
        listener.onTaskAssigned(new TaskAssignedEvent(task.getId(), teamId, null, creatorId, creatorId));

        verify(notificationService, never()).createAndPush(any(), any(), any(), any(), any());
        verify(taskRepository, never()).findById(any());
    }

    @Test
    void onTaskAssigned_skipsWhenUnassigned() {
        listener.onTaskAssigned(new TaskAssignedEvent(task.getId(), teamId, assigneeId, null, creatorId));

        verify(notificationService, never()).createAndPush(any(), any(), any(), any(), any());
    }

    @Test
    void onTaskAssigned_skipsWhenTaskNoLongerExists() {
        when(taskRepository.findById(task.getId())).thenReturn(Optional.empty());

        listener.onTaskAssigned(new TaskAssignedEvent(task.getId(), teamId, null, assigneeId, creatorId));

        verify(notificationService, never()).createAndPush(any(), any(), any(), any(), any());
    }

    @Test
    void onTaskStatusChanged_notifiesAssigneeAndCreatorExcludingActor() {
        when(taskRepository.findById(task.getId())).thenReturn(Optional.of(task));

        listener.onTaskStatusChanged(
                new TaskStatusChangedEvent(task.getId(), teamId, TaskStatus.OPEN, TaskStatus.IN_PROGRESS, creatorId));

        verify(notificationService, times(1)).createAndPush(eq(assigneeId), eq(NotificationType.TASK_UPDATED),
                any(), any(), any());
        verify(notificationService, never()).createAndPush(eq(creatorId), any(), any(), any(), any());
    }

    @Test
    void onTaskUpdated_notifiesAssigneeAndCreatorExcludingActor() {
        when(taskRepository.findById(task.getId())).thenReturn(Optional.of(task));

        listener.onTaskUpdated(new TaskUpdatedEvent(task.getId(), teamId, assigneeId));

        verify(notificationService, times(1)).createAndPush(eq(creatorId), eq(NotificationType.TASK_UPDATED),
                any(), any(), any());
        verify(notificationService, never()).createAndPush(eq(assigneeId), any(), any(), any(), any());
    }

    @Test
    void onCommentAdded_notifiesAssigneeCreatorAndPriorCommentersExcludingActor() {
        UUID priorCommenterId = UUID.randomUUID();
        User priorCommenter = User.builder().build();
        priorCommenter.setId(priorCommenterId);
        Comment priorComment = Comment.builder().task(task).author(priorCommenter).body("earlier").build();

        when(taskRepository.findById(task.getId())).thenReturn(Optional.of(task));
        when(commentRepository.findByTaskId(eq(task.getId()), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(priorComment)));

        listener.onCommentAdded(new CommentAddedEvent(UUID.randomUUID(), task.getId(), teamId, creatorId));

        verify(notificationService).createAndPush(eq(assigneeId), eq(NotificationType.COMMENT_ADDED), any(), any(), any());
        verify(notificationService).createAndPush(eq(priorCommenterId), eq(NotificationType.COMMENT_ADDED), any(), any(), any());
        verify(notificationService, never()).createAndPush(eq(creatorId), any(), any(), any(), any());
    }
}
