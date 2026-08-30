package com.taskmaster.notification.websocket;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import com.taskmaster.notification.dto.NotificationResponse;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.messaging.simp.SimpMessagingTemplate;

class NotificationPublisherTest {

    @Test
    void pushToUser_delegatesToUserDestination() {
        SimpMessagingTemplate template = mock(SimpMessagingTemplate.class);
        NotificationPublisher publisher = new NotificationPublisher(template);
        UUID userId = UUID.randomUUID();
        NotificationResponse notification = mock(NotificationResponse.class);

        publisher.pushToUser(userId, notification);

        verify(template).convertAndSendToUser(userId.toString(), "/queue/notifications", notification);
    }

    @Test
    void broadcastToTeam_sendsToTeamTopic() {
        SimpMessagingTemplate template = mock(SimpMessagingTemplate.class);
        NotificationPublisher publisher = new NotificationPublisher(template);
        UUID teamId = UUID.randomUUID();

        publisher.broadcastToTeam(teamId, "payload");

        verify(template).convertAndSend("/topic/teams/" + teamId, "payload");
    }
}
