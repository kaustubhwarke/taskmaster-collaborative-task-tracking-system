package com.taskmaster.notification.service;

import com.taskmaster.common.exception.ResourceNotFoundException;
import com.taskmaster.common.web.PageResponse;
import com.taskmaster.notification.domain.Notification;
import com.taskmaster.notification.domain.NotificationType;
import com.taskmaster.notification.dto.NotificationResponse;
import com.taskmaster.notification.mapper.NotificationMapper;
import com.taskmaster.notification.repository.NotificationRepository;
import com.taskmaster.notification.websocket.NotificationPublisher;
import com.taskmaster.user.domain.User;
import com.taskmaster.user.repository.UserRepository;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class NotificationService {

    private final NotificationRepository notificationRepository;
    private final UserRepository userRepository;
    private final NotificationMapper notificationMapper;
    private final NotificationPublisher notificationPublisher;

    /**
     * Persists the notification (the durable source of truth) then attempts a best-effort live
     * push. Called from {@code @Async} listener threads — see AsyncConfig#NOTIFICATION_EXECUTOR.
     */
    @Transactional
    public void createAndPush(UUID recipientId, NotificationType type, String relatedEntityType,
                                UUID relatedEntityId, Map<String, Object> payload) {
        User recipient = userRepository.findById(recipientId).orElse(null);
        if (recipient == null) {
            log.warn("Skipping notification for unknown recipient {}", recipientId);
            return;
        }
        Notification notification = Notification.builder()
                .recipient(recipient)
                .type(type)
                .relatedEntityType(relatedEntityType)
                .relatedEntityId(relatedEntityId)
                .payload(payload)
                .read(false)
                .build();
        notification = notificationRepository.save(notification);

        NotificationResponse response = notificationMapper.toResponse(notification);
        try {
            notificationPublisher.pushToUser(recipientId, response);
        } catch (Exception ex) {
            log.warn("Live push failed for notification {} (recipient offline or broker issue): {}",
                    notification.getId(), ex.getMessage());
        }
    }

    /**
     * Same as {@link #createAndPush} but skips creating a duplicate if one of the same type/
     * entity was already sent to this recipient within {@code dedupWindow} — used by the
     * due-soon scheduler, which would otherwise re-notify every scan interval for as long as a
     * task stays in the due-soon window.
     */
    @Transactional
    public void createIfNotRecentlyNotified(UUID recipientId, NotificationType type, String relatedEntityType,
                                               UUID relatedEntityId, Map<String, Object> payload,
                                               java.time.Duration dedupWindow) {
        boolean alreadyNotified = notificationRepository.existsByRecipientIdAndTypeAndRelatedEntityIdAndCreatedAtAfter(
                recipientId, type, relatedEntityId, java.time.Instant.now().minus(dedupWindow));
        if (!alreadyNotified) {
            createAndPush(recipientId, type, relatedEntityType, relatedEntityId, payload);
        }
    }

    @Transactional(readOnly = true)
    public PageResponse<NotificationResponse> list(UUID recipientId, Boolean isRead, int page, int size) {
        var pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"));
        var result = isRead == null
                ? notificationRepository.findByRecipientIdOrderByCreatedAtDesc(recipientId, pageable)
                : notificationRepository.findByRecipientIdAndReadOrderByCreatedAtDesc(recipientId, isRead, pageable);
        return PageResponse.from(result.map(notificationMapper::toResponse));
    }

    @Transactional
    public void markAsRead(UUID notificationId, UUID recipientId) {
        Notification notification = notificationRepository.findById(notificationId)
                .orElseThrow(() -> new ResourceNotFoundException("Notification", notificationId));
        if (!notification.getRecipient().getId().equals(recipientId)) {
            throw new ResourceNotFoundException("Notification", notificationId);
        }
        notification.setRead(true);
        notificationRepository.save(notification);
    }

    @Transactional
    public void markAllAsRead(UUID recipientId) {
        notificationRepository.markAllAsRead(recipientId);
    }

    @Transactional
    public void delete(UUID notificationId, UUID recipientId) {
        Notification notification = notificationRepository.findById(notificationId)
                .orElseThrow(() -> new ResourceNotFoundException("Notification", notificationId));
        if (!notification.getRecipient().getId().equals(recipientId)) {
            throw new ResourceNotFoundException("Notification", notificationId);
        }
        notificationRepository.delete(notification);
    }
}
