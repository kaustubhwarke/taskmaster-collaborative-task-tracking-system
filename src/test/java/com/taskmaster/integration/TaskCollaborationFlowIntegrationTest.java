package com.taskmaster.integration;

import static org.assertj.core.api.Assertions.assertThat;

import com.taskmaster.AbstractIntegrationTest;
import com.taskmaster.auth.dto.LoginRequest;
import com.taskmaster.auth.dto.RegisterRequest;
import com.taskmaster.auth.dto.TokenResponse;
import com.taskmaster.comment.dto.CommentResponse;
import com.taskmaster.comment.dto.CreateCommentRequest;
import com.taskmaster.task.domain.TaskStatus;
import com.taskmaster.task.dto.CreateTaskRequest;
import com.taskmaster.task.dto.TaskResponse;
import com.taskmaster.task.dto.UpdateTaskStatusRequest;
import com.taskmaster.team.dto.CreateTeamRequest;
import com.taskmaster.team.dto.TeamResponse;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

/**
 * End-to-end golden path against a real Postgres container: register, create a team, create a
 * task, comment on it, mark it complete, and verify the terminal-state guard rejects a further
 * transition. Exercises Flyway migrations, JPA mappings, and the REST layer together.
 */
class TaskCollaborationFlowIntegrationTest extends AbstractIntegrationTest {

    @Test
    void registerCreateTeamCreateTaskCommentAndComplete() {
        String email = "flow-" + System.nanoTime() + "@example.com";
        TokenResponse tokens = restTemplate.postForEntity(baseUrl() + "/auth/register",
                new RegisterRequest(email, "SuperSecret123", "Flow Tester"), TokenResponse.class).getBody();
        assertThat(tokens).isNotNull();
        HttpHeaders authHeaders = new HttpHeaders();
        authHeaders.setBearerAuth(tokens.accessToken());

        ResponseEntity<TeamResponse> teamResponse = restTemplate.exchange(baseUrl() + "/teams", HttpMethod.POST,
                new HttpEntity<>(new CreateTeamRequest("Engineering", "Core eng team"), authHeaders),
                TeamResponse.class);
        assertThat(teamResponse.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        var team = teamResponse.getBody();
        assertThat(team).isNotNull();

        ResponseEntity<TaskResponse> taskResponse = restTemplate.exchange(
                baseUrl() + "/teams/" + team.id() + "/tasks", HttpMethod.POST,
                new HttpEntity<>(new CreateTaskRequest("Ship the feature", "Details here", null, null, null),
                        authHeaders),
                TaskResponse.class);
        assertThat(taskResponse.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        var task = taskResponse.getBody();
        assertThat(task).isNotNull();

        ResponseEntity<CommentResponse> commentResponse = restTemplate.exchange(
                baseUrl() + "/tasks/" + task.id() + "/comments", HttpMethod.POST,
                new HttpEntity<>(new CreateCommentRequest("Looks good to me"), authHeaders), CommentResponse.class);
        assertThat(commentResponse.getStatusCode()).isEqualTo(HttpStatus.CREATED);

        ResponseEntity<TaskResponse> completed = restTemplate.exchange(
                baseUrl() + "/tasks/" + task.id() + "/status", HttpMethod.PATCH,
                new HttpEntity<>(new UpdateTaskStatusRequest(TaskStatus.COMPLETED), authHeaders), TaskResponse.class);
        assertThat(completed.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(completed.getBody().status()).isEqualTo(TaskStatus.COMPLETED);

        ResponseEntity<String> reopenAttempt = restTemplate.exchange(
                baseUrl() + "/tasks/" + task.id() + "/status", HttpMethod.PATCH,
                new HttpEntity<>(new UpdateTaskStatusRequest(TaskStatus.IN_PROGRESS), authHeaders), String.class);
        assertThat(reopenAttempt.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
    }

    @Test
    void loginFailsWithWrongPassword() {
        String email = "login-" + System.nanoTime() + "@example.com";
        restTemplate.postForEntity(baseUrl() + "/auth/register",
                new RegisterRequest(email, "SuperSecret123", "Login Tester"), TokenResponse.class);

        ResponseEntity<String> response = restTemplate.postForEntity(baseUrl() + "/auth/login",
                new LoginRequest(email, "WrongPassword"), String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }
}
