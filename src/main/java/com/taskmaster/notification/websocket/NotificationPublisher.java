package com.taskmaster.notification.websocket;

import com.taskmaster.notification.dto.NotificationResponse;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;

/**
 * Thin wrapper around {@link SimpMessagingTemplate} so services never depend on the messaging
 * infra directly. Delivery here is best-effort: the {@code Notification} row persisted by
 * {@code NotificationService} beforehand is the durable source of truth, this is just the live push.
 */
@Component
@RequiredArgsConstructor
public class NotificationPublisher {

    private final SimpMessagingTemplate messagingTemplate;

    public void pushToUser(UUID userId, NotificationResponse notification) {
        messagingTemplate.convertAndSendToUser(userId.toString(), "/queue/notifications", notification);
    }

    public void broadcastToTeam(UUID teamId, Object payload) {
        messagingTemplate.convertAndSend("/topic/teams/" + teamId, payload);
    }
}
