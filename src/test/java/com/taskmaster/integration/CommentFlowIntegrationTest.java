package com.taskmaster.integration;

import static org.assertj.core.api.Assertions.assertThat;

import com.taskmaster.AbstractIntegrationTest;
import com.taskmaster.auth.dto.TokenResponse;
import com.taskmaster.comment.dto.CommentResponse;
import com.taskmaster.comment.dto.CreateCommentRequest;
import com.taskmaster.comment.dto.UpdateCommentRequest;
import com.taskmaster.common.web.PageResponse;
import com.taskmaster.task.dto.CreateTaskRequest;
import com.taskmaster.task.dto.TaskResponse;
import com.taskmaster.team.domain.TeamRole;
import com.taskmaster.team.dto.CreateInvitationRequest;
import com.taskmaster.team.dto.CreateTeamRequest;
import com.taskmaster.team.dto.InvitationResponse;
import com.taskmaster.team.dto.TeamResponse;
import com.taskmaster.user.dto.UserResponse;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

class CommentFlowIntegrationTest extends AbstractIntegrationTest {

    private UserResponse profile(TokenResponse tokens) {
        return restTemplate.exchange(baseUrl() + "/users/me", HttpMethod.GET, new HttpEntity<>(authHeaders(tokens)),
                UserResponse.class).getBody();
    }

    private TeamResponse createTeam(TokenResponse owner) {
        return restTemplate.exchange(baseUrl() + "/teams", HttpMethod.POST,
                new HttpEntity<>(new CreateTeamRequest("Comment Team " + UUID.randomUUID(), "d"), authHeaders(owner)),
                TeamResponse.class).getBody();
    }

    private void inviteAndAccept(TokenResponse owner, TeamResponse team, TokenResponse invitee, TeamRole role) {
        InvitationResponse invitation = restTemplate.exchange(baseUrl() + "/teams/" + team.id() + "/invitations",
                HttpMethod.POST, new HttpEntity<>(new CreateInvitationRequest(profile(invitee).email(), role),
                        authHeaders(owner)), InvitationResponse.class).getBody();
        restTemplate.exchange(baseUrl() + "/invitations/" + invitation.token() + "/accept", HttpMethod.POST,
                new HttpEntity<>(authHeaders(invitee)), TeamResponse.class);
    }

    private TaskResponse createTask(TokenResponse actor, TeamResponse team) {
        return restTemplate.exchange(baseUrl() + "/teams/" + team.id() + "/tasks", HttpMethod.POST,
                new HttpEntity<>(new CreateTaskRequest("Task", "d", null, null, null), authHeaders(actor)),
                TaskResponse.class).getBody();
    }

    @Test
    void addAndListComments_returnsInChronologicalOrder() {
        TokenResponse owner = registerUser("c-owner", "Owner");
        TeamResponse team = createTeam(owner);
        TaskResponse task = createTask(owner, team);

        restTemplate.exchange(baseUrl() + "/tasks/" + task.id() + "/comments", HttpMethod.POST,
                new HttpEntity<>(new CreateCommentRequest("first"), authHeaders(owner)), CommentResponse.class);
        restTemplate.exchange(baseUrl() + "/tasks/" + task.id() + "/comments", HttpMethod.POST,
                new HttpEntity<>(new CreateCommentRequest("second"), authHeaders(owner)), CommentResponse.class);

        var response = restTemplate.exchange(baseUrl() + "/tasks/" + task.id() + "/comments", HttpMethod.GET,
                new HttpEntity<>(authHeaders(owner)), new ParameterizedTypeReference<PageResponse<CommentResponse>>() { });

        assertThat(response.getBody().content()).extracting(CommentResponse::body).containsExactly("first", "second");
    }

    @Test
    void updateComment_onlyAuthorCanEdit() {
        TokenResponse owner = registerUser("c-owner2", "Owner");
        TeamResponse team = createTeam(owner);
        TaskResponse task = createTask(owner, team);
        TokenResponse member = registerUser("c-member2", "Member");
        inviteAndAccept(owner, team, member, TeamRole.MEMBER);

        CommentResponse comment = restTemplate.exchange(baseUrl() + "/tasks/" + task.id() + "/comments",
                HttpMethod.POST, new HttpEntity<>(new CreateCommentRequest("mine"), authHeaders(owner)),
                CommentResponse.class).getBody();

        ResponseEntity<String> othersEditAttempt = restTemplate.exchange(baseUrl() + "/comments/" + comment.id(),
                HttpMethod.PATCH, new HttpEntity<>(new UpdateCommentRequest("hijacked"), authHeaders(member)), String.class);
        assertThat(othersEditAttempt.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);

        ResponseEntity<CommentResponse> ownEdit = restTemplate.exchange(baseUrl() + "/comments/" + comment.id(),
                HttpMethod.PATCH, new HttpEntity<>(new UpdateCommentRequest("edited"), authHeaders(owner)),
                CommentResponse.class);
        assertThat(ownEdit.getBody().edited()).isTrue();
        assertThat(ownEdit.getBody().body()).isEqualTo("edited");
    }

    @Test
    void deleteComment_authorCanDeleteOwnComment() {
        TokenResponse owner = registerUser("c-owner3", "Owner");
        TeamResponse team = createTeam(owner);
        TaskResponse task = createTask(owner, team);
        CommentResponse comment = restTemplate.exchange(baseUrl() + "/tasks/" + task.id() + "/comments",
                HttpMethod.POST, new HttpEntity<>(new CreateCommentRequest("to delete"), authHeaders(owner)),
                CommentResponse.class).getBody();

        ResponseEntity<Void> response = restTemplate.exchange(baseUrl() + "/comments/" + comment.id(),
                HttpMethod.DELETE, new HttpEntity<>(authHeaders(owner)), Void.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
    }

    @Test
    void deleteComment_teamAdminCanDeleteOthersComment() {
        TokenResponse owner = registerUser("c-owner4", "Owner");
        TeamResponse team = createTeam(owner);
        TaskResponse task = createTask(owner, team);
        TokenResponse member = registerUser("c-member4", "Member");
        inviteAndAccept(owner, team, member, TeamRole.MEMBER);
        CommentResponse comment = restTemplate.exchange(baseUrl() + "/tasks/" + task.id() + "/comments",
                HttpMethod.POST, new HttpEntity<>(new CreateCommentRequest("member comment"), authHeaders(member)),
                CommentResponse.class).getBody();

        ResponseEntity<Void> response = restTemplate.exchange(baseUrl() + "/comments/" + comment.id(),
                HttpMethod.DELETE, new HttpEntity<>(authHeaders(owner)), Void.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
    }

    @Test
    void deleteComment_plainMemberCannotDeleteOthersComment() {
        TokenResponse owner = registerUser("c-owner5", "Owner");
        TeamResponse team = createTeam(owner);
        TaskResponse task = createTask(owner, team);
        TokenResponse member = registerUser("c-member5", "Member");
        inviteAndAccept(owner, team, member, TeamRole.MEMBER);
        CommentResponse comment = restTemplate.exchange(baseUrl() + "/tasks/" + task.id() + "/comments",
                HttpMethod.POST, new HttpEntity<>(new CreateCommentRequest("owner comment"), authHeaders(owner)),
                CommentResponse.class).getBody();

        ResponseEntity<String> response = restTemplate.exchange(baseUrl() + "/comments/" + comment.id(),
                HttpMethod.DELETE, new HttpEntity<>(authHeaders(member)), String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    }
}
