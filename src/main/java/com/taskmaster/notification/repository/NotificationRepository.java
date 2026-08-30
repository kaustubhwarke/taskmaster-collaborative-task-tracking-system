package com.taskmaster.notification.repository;

import com.taskmaster.notification.domain.Notification;
import com.taskmaster.notification.domain.NotificationType;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface NotificationRepository extends JpaRepository<Notification, UUID> {

    Page<Notification> findByRecipientIdOrderByCreatedAtDesc(UUID recipientId, Pageable pageable);

    Page<Notification> findByRecipientIdAndReadOrderByCreatedAtDesc(UUID recipientId, boolean read, Pageable pageable);

    List<Notification> findByRecipientId(UUID recipientId);

    @Modifying
    @Query("update Notification n set n.read = true where n.recipient.id = :recipientId and n.read = false")
    void markAllAsRead(@Param("recipientId") UUID recipientId);

    boolean existsByRecipientIdAndTypeAndRelatedEntityIdAndCreatedAtAfter(
            UUID recipientId, NotificationType type, UUID relatedEntityId, Instant after);
}
