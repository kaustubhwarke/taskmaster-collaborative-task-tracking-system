package com.taskmaster.integration;

import static org.assertj.core.api.Assertions.assertThat;

import com.taskmaster.AbstractIntegrationTest;
import com.taskmaster.auth.dto.TokenResponse;
import com.taskmaster.common.web.PageResponse;
import com.taskmaster.notification.dto.NotificationResponse;
import com.taskmaster.task.dto.AssignTaskRequest;
import com.taskmaster.task.dto.CreateTaskRequest;
import com.taskmaster.task.dto.TaskResponse;
import com.taskmaster.team.domain.TeamRole;
import com.taskmaster.team.dto.CreateInvitationRequest;
import com.taskmaster.team.dto.CreateTeamRequest;
import com.taskmaster.team.dto.InvitationResponse;
import com.taskmaster.team.dto.TeamResponse;
import com.taskmaster.user.dto.UserResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

class NotificationFlowIntegrationTest extends AbstractIntegrationTest {

    private UserResponse profile(TokenResponse tokens) {
        return restTemplate.exchange(baseUrl() + "/users/me", HttpMethod.GET, new HttpEntity<>(authHeaders(tokens)),
                UserResponse.class).getBody();
    }

    private TeamResponse createTeam(TokenResponse owner) {
        return restTemplate.exchange(baseUrl() + "/teams", HttpMethod.POST,
                new HttpEntity<>(new CreateTeamRequest("Notif Team " + UUID.randomUUID(), "d"), authHeaders(owner)),
                TeamResponse.class).getBody();
    }

    private void inviteAndAccept(TokenResponse owner, TeamResponse team, TokenResponse invitee, TeamRole role) {
        InvitationResponse invitation = restTemplate.exchange(baseUrl() + "/teams/" + team.id() + "/invitations",
                HttpMethod.POST, new HttpEntity<>(new CreateInvitationRequest(profile(invitee).email(), role),
                        authHeaders(owner)), InvitationResponse.class).getBody();
        restTemplate.exchange(baseUrl() + "/invitations/" + invitation.token() + "/accept", HttpMethod.POST,
                new HttpEntity<>(authHeaders(invitee)), TeamResponse.class);
    }

    private List<NotificationResponse> pollForNotifications(TokenResponse recipient) throws InterruptedException {
        Instant deadline = Instant.now().plusSeconds(10);
        while (Instant.now().isBefore(deadline)) {
            var response = restTemplate.exchange(baseUrl() + "/notifications", HttpMethod.GET,
                    new HttpEntity<>(authHeaders(recipient)),
                    new ParameterizedTypeReference<PageResponse<NotificationResponse>>() { });
            if (!response.getBody().content().isEmpty()) {
                return response.getBody().content();
            }
            Thread.sleep(200);
        }
        return List.of();
    }

    @Test
    void assigningATask_notifiesTheNewAssignee() throws InterruptedException {
        TokenResponse owner = registerUser("n-owner", "Owner");
        TeamResponse team = createTeam(owner);
        TokenResponse assignee = registerUser("n-assignee", "Assignee");
        inviteAndAccept(owner, team, assignee, TeamRole.MEMBER);

        TaskResponse task = restTemplate.exchange(baseUrl() + "/teams/" + team.id() + "/tasks", HttpMethod.POST,
                new HttpEntity<>(new CreateTaskRequest("Notify me", "d", null, null, null), authHeaders(owner)),
                TaskResponse.class).getBody();
        restTemplate.exchange(baseUrl() + "/tasks/" + task.id() + "/assign", HttpMethod.PATCH,
                new HttpEntity<>(new AssignTaskRequest(profile(assignee).id()), authHeaders(owner)), TaskResponse.class);

        List<NotificationResponse> notifications = pollForNotifications(assignee);

        assertThat(notifications).isNotEmpty();
        assertThat(notifications.get(0).type().name()).isEqualTo("TASK_ASSIGNED");
    }

    @Test
    void markAsRead_thenAppearsInReadFilter() throws InterruptedException {
        TokenResponse owner = registerUser("n-owner2", "Owner");
        TeamResponse team = createTeam(owner);
        TokenResponse assignee = registerUser("n-assignee2", "Assignee");
        inviteAndAccept(owner, team, assignee, TeamRole.MEMBER);
        TaskResponse task = restTemplate.exchange(baseUrl() + "/teams/" + team.id() + "/tasks", HttpMethod.POST,
                new HttpEntity<>(new CreateTaskRequest("Read flow", "d", null, null, null), authHeaders(owner)),
                TaskResponse.class).getBody();
        restTemplate.exchange(baseUrl() + "/tasks/" + task.id() + "/assign", HttpMethod.PATCH,
                new HttpEntity<>(new AssignTaskRequest(profile(assignee).id()), authHeaders(owner)), TaskResponse.class);
        NotificationResponse notification = pollForNotifications(assignee).get(0);

        restTemplate.exchange(baseUrl() + "/notifications/" + notification.id() + "/read", HttpMethod.PATCH,
                new HttpEntity<>(authHeaders(assignee)), Void.class);

        var readOnly = restTemplate.exchange(baseUrl() + "/notifications?isRead=true", HttpMethod.GET,
                new HttpEntity<>(authHeaders(assignee)), new ParameterizedTypeReference<PageResponse<NotificationResponse>>() { });
        assertThat(readOnly.getBody().content()).extracting(NotificationResponse::id).contains(notification.id());
    }

    @Test
    void markAsRead_wrongRecipientGetsNotFound() throws InterruptedException {
        TokenResponse owner = registerUser("n-owner3", "Owner");
        TeamResponse team = createTeam(owner);
        TokenResponse assignee = registerUser("n-assignee3", "Assignee");
        inviteAndAccept(owner, team, assignee, TeamRole.MEMBER);
        TaskResponse task = restTemplate.exchange(baseUrl() + "/teams/" + team.id() + "/tasks", HttpMethod.POST,
                new HttpEntity<>(new CreateTaskRequest("Wrong reader", "d", null, null, null), authHeaders(owner)),
                TaskResponse.class).getBody();
        restTemplate.exchange(baseUrl() + "/tasks/" + task.id() + "/assign", HttpMethod.PATCH,
                new HttpEntity<>(new AssignTaskRequest(profile(assignee).id()), authHeaders(owner)), TaskResponse.class);
        NotificationResponse notification = pollForNotifications(assignee).get(0);

        ResponseEntity<String> response = restTemplate.exchange(baseUrl() + "/notifications/" + notification.id() + "/read",
                HttpMethod.PATCH, new HttpEntity<>(authHeaders(owner)), String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
    }

    @Test
    void markAllAsRead_clearsUnreadCount() throws InterruptedException {
        TokenResponse owner = registerUser("n-owner4", "Owner");
        TeamResponse team = createTeam(owner);
        TokenResponse assignee = registerUser("n-assignee4", "Assignee");
        inviteAndAccept(owner, team, assignee, TeamRole.MEMBER);
        TaskResponse task = restTemplate.exchange(baseUrl() + "/teams/" + team.id() + "/tasks", HttpMethod.POST,
                new HttpEntity<>(new CreateTaskRequest("Mark all", "d", null, null, null), authHeaders(owner)),
                TaskResponse.class).getBody();
        restTemplate.exchange(baseUrl() + "/tasks/" + task.id() + "/assign", HttpMethod.PATCH,
                new HttpEntity<>(new AssignTaskRequest(profile(assignee).id()), authHeaders(owner)), TaskResponse.class);
        pollForNotifications(assignee);

        restTemplate.exchange(baseUrl() + "/notifications/read-all", HttpMethod.PATCH,
                new HttpEntity<>(authHeaders(assignee)), Void.class);

        var unread = restTemplate.exchange(baseUrl() + "/notifications?isRead=false", HttpMethod.GET,
                new HttpEntity<>(authHeaders(assignee)), new ParameterizedTypeReference<PageResponse<NotificationResponse>>() { });
        assertThat(unread.getBody().content()).isEmpty();
    }

    @Test
    void delete_removesNotificationForOwner() throws InterruptedException {
        TokenResponse owner = registerUser("n-owner5", "Owner");
        TeamResponse team = createTeam(owner);
        TokenResponse assignee = registerUser("n-assignee5", "Assignee");
        inviteAndAccept(owner, team, assignee, TeamRole.MEMBER);
        TaskResponse task = restTemplate.exchange(baseUrl() + "/teams/" + team.id() + "/tasks", HttpMethod.POST,
                new HttpEntity<>(new CreateTaskRequest("Delete me", "d", null, null, null), authHeaders(owner)),
                TaskResponse.class).getBody();
        restTemplate.exchange(baseUrl() + "/tasks/" + task.id() + "/assign", HttpMethod.PATCH,
                new HttpEntity<>(new AssignTaskRequest(profile(assignee).id()), authHeaders(owner)), TaskResponse.class);
        NotificationResponse notification = pollForNotifications(assignee).get(0);

        ResponseEntity<Void> response = restTemplate.exchange(baseUrl() + "/notifications/" + notification.id(),
                HttpMethod.DELETE, new HttpEntity<>(authHeaders(assignee)), Void.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
    }
}
