package com.taskmaster.notification.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.taskmaster.common.exception.ResourceNotFoundException;
import com.taskmaster.notification.domain.Notification;
import com.taskmaster.notification.domain.NotificationType;
import com.taskmaster.notification.dto.NotificationResponse;
import com.taskmaster.notification.mapper.NotificationMapper;
import com.taskmaster.notification.repository.NotificationRepository;
import com.taskmaster.notification.websocket.NotificationPublisher;
import com.taskmaster.user.domain.User;
import com.taskmaster.user.repository.UserRepository;
import java.time.Duration;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

@ExtendWith(MockitoExtension.class)
class NotificationServiceTest {

    @Mock
    private NotificationRepository notificationRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private NotificationMapper notificationMapper;
    @Mock
    private NotificationPublisher notificationPublisher;

    private NotificationService notificationService;

    @BeforeEach
    void setUp() {
        notificationService = new NotificationService(notificationRepository, userRepository, notificationMapper,
                notificationPublisher);
    }

    @Test
    void createAndPush_skipsWhenRecipientUnknown() {
        UUID recipientId = UUID.randomUUID();
        when(userRepository.findById(recipientId)).thenReturn(Optional.empty());

        notificationService.createAndPush(recipientId, NotificationType.TASK_ASSIGNED, "TASK", UUID.randomUUID(),
                Map.of());

        verify(notificationRepository, never()).save(any());
    }

    @Test
    void createAndPush_persistsAndPushes() {
        UUID recipientId = UUID.randomUUID();
        User recipient = User.builder().build();
        recipient.setId(recipientId);
        when(userRepository.findById(recipientId)).thenReturn(Optional.of(recipient));
        Notification saved = Notification.builder().recipient(recipient).type(NotificationType.TASK_ASSIGNED).build();
        saved.setId(UUID.randomUUID());
        when(notificationRepository.save(any())).thenReturn(saved);
        when(notificationMapper.toResponse(saved)).thenReturn(mock(NotificationResponse.class));

        notificationService.createAndPush(recipientId, NotificationType.TASK_ASSIGNED, "TASK", UUID.randomUUID(),
                Map.of("k", "v"));

        verify(notificationRepository).save(any());
        verify(notificationPublisher).pushToUser(any(), any());
    }

    @Test
    void createAndPush_toleratesPushFailure() {
        UUID recipientId = UUID.randomUUID();
        User recipient = User.builder().build();
        recipient.setId(recipientId);
        when(userRepository.findById(recipientId)).thenReturn(Optional.of(recipient));
        Notification saved = Notification.builder().recipient(recipient).type(NotificationType.TASK_ASSIGNED).build();
        saved.setId(UUID.randomUUID());
        when(notificationRepository.save(any())).thenReturn(saved);
        when(notificationMapper.toResponse(saved)).thenReturn(mock(NotificationResponse.class));
        org.mockito.Mockito.doThrow(new RuntimeException("broker down"))
                .when(notificationPublisher).pushToUser(any(), any());

        // Should not throw despite the push failure — persistence already succeeded.
        notificationService.createAndPush(recipientId, NotificationType.TASK_ASSIGNED, "TASK", UUID.randomUUID(),
                Map.of());
    }

    @Test
    void createIfNotRecentlyNotified_skipsWhenDuplicateExists() {
        UUID recipientId = UUID.randomUUID();
        UUID relatedId = UUID.randomUUID();
        when(notificationRepository.existsByRecipientIdAndTypeAndRelatedEntityIdAndCreatedAtAfter(
                any(), any(), any(), any())).thenReturn(true);

        notificationService.createIfNotRecentlyNotified(recipientId, NotificationType.TASK_DUE_SOON, "TASK",
                relatedId, Map.of(), Duration.ofHours(24));

        verify(notificationRepository, never()).save(any());
    }

    @Test
    void createIfNotRecentlyNotified_createsWhenNoDuplicate() {
        UUID recipientId = UUID.randomUUID();
        User recipient = User.builder().build();
        recipient.setId(recipientId);
        when(notificationRepository.existsByRecipientIdAndTypeAndRelatedEntityIdAndCreatedAtAfter(
                any(), any(), any(), any())).thenReturn(false);
        when(userRepository.findById(recipientId)).thenReturn(Optional.of(recipient));
        Notification saved = Notification.builder().recipient(recipient).type(NotificationType.TASK_DUE_SOON).build();
        saved.setId(UUID.randomUUID());
        when(notificationRepository.save(any())).thenReturn(saved);
        when(notificationMapper.toResponse(saved)).thenReturn(mock(NotificationResponse.class));

        notificationService.createIfNotRecentlyNotified(recipientId, NotificationType.TASK_DUE_SOON, "TASK",
                UUID.randomUUID(), Map.of(), Duration.ofHours(24));

        verify(notificationRepository, times(1)).save(any());
    }

    @Test
    void list_withNullIsRead_usesRecipientOnlyQuery() {
        UUID recipientId = UUID.randomUUID();
        Page<Notification> page = new PageImpl<>(java.util.List.of());
        when(notificationRepository.findByRecipientIdOrderByCreatedAtDesc(org.mockito.ArgumentMatchers.eq(recipientId),
                any(Pageable.class))).thenReturn(page);

        var result = notificationService.list(recipientId, null, 0, 20);

        assertThat(result.content()).isEmpty();
    }

    @Test
    void list_withIsReadFilter_usesFilteredQuery() {
        UUID recipientId = UUID.randomUUID();
        Page<Notification> page = new PageImpl<>(java.util.List.of());
        when(notificationRepository.findByRecipientIdAndReadOrderByCreatedAtDesc(
                org.mockito.ArgumentMatchers.eq(recipientId), org.mockito.ArgumentMatchers.eq(true), any(Pageable.class)))
                .thenReturn(page);

        var result = notificationService.list(recipientId, true, 0, 20);

        assertThat(result.content()).isEmpty();
    }

    @Test
    void markAsRead_setsReadFlagForOwningRecipient() {
        UUID recipientId = UUID.randomUUID();
        User recipient = User.builder().build();
        recipient.setId(recipientId);
        Notification notification = Notification.builder().recipient(recipient).type(NotificationType.TASK_ASSIGNED).build();
        UUID notificationId = UUID.randomUUID();
        notification.setId(notificationId);
        when(notificationRepository.findById(notificationId)).thenReturn(Optional.of(notification));

        notificationService.markAsRead(notificationId, recipientId);

        assertThat(notification.isRead()).isTrue();
    }

    @Test
    void markAsRead_rejectsNonOwningRecipientAsNotFound() {
        User recipient = User.builder().build();
        recipient.setId(UUID.randomUUID());
        Notification notification = Notification.builder().recipient(recipient).type(NotificationType.TASK_ASSIGNED).build();
        UUID notificationId = UUID.randomUUID();
        notification.setId(notificationId);
        when(notificationRepository.findById(notificationId)).thenReturn(Optional.of(notification));

        assertThatThrownBy(() -> notificationService.markAsRead(notificationId, UUID.randomUUID()))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void markAsRead_notFoundWhenMissing() {
        UUID notificationId = UUID.randomUUID();
        when(notificationRepository.findById(notificationId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> notificationService.markAsRead(notificationId, UUID.randomUUID()))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void markAllAsRead_delegatesToRepository() {
        UUID recipientId = UUID.randomUUID();

        notificationService.markAllAsRead(recipientId);

        verify(notificationRepository).markAllAsRead(recipientId);
    }

    @Test
    void delete_removesOwnNotification() {
        UUID recipientId = UUID.randomUUID();
        User recipient = User.builder().build();
        recipient.setId(recipientId);
        Notification notification = Notification.builder().recipient(recipient).type(NotificationType.TASK_ASSIGNED).build();
        UUID notificationId = UUID.randomUUID();
        notification.setId(notificationId);
        when(notificationRepository.findById(notificationId)).thenReturn(Optional.of(notification));

        notificationService.delete(notificationId, recipientId);

        verify(notificationRepository).delete(notification);
    }

    @Test
    void delete_rejectsNonOwningRecipientAsNotFound() {
        User recipient = User.builder().build();
        recipient.setId(UUID.randomUUID());
        Notification notification = Notification.builder().recipient(recipient).type(NotificationType.TASK_ASSIGNED).build();
        UUID notificationId = UUID.randomUUID();
        notification.setId(notificationId);
        when(notificationRepository.findById(notificationId)).thenReturn(Optional.of(notification));

        assertThatThrownBy(() -> notificationService.delete(notificationId, UUID.randomUUID()))
                .isInstanceOf(ResourceNotFoundException.class);
    }
}
