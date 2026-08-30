package com.taskmaster.integration;

import static org.assertj.core.api.Assertions.assertThat;

import com.taskmaster.AbstractIntegrationTest;
import com.taskmaster.auth.dto.TokenResponse;
import com.taskmaster.common.web.CursorPageResponse;
import com.taskmaster.task.domain.TaskPriority;
import com.taskmaster.task.domain.TaskStatus;
import com.taskmaster.task.dto.AssignTaskRequest;
import com.taskmaster.task.dto.CreateTaskRequest;
import com.taskmaster.task.dto.TaskResponse;
import com.taskmaster.task.dto.UpdateTaskRequest;
import com.taskmaster.task.dto.UpdateTaskStatusRequest;
import com.taskmaster.team.domain.TeamRole;
import com.taskmaster.team.dto.CreateInvitationRequest;
import com.taskmaster.team.dto.CreateTeamRequest;
import com.taskmaster.team.dto.InvitationResponse;
import com.taskmaster.team.dto.TeamResponse;
import com.taskmaster.user.dto.UserResponse;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

class TaskFlowIntegrationTest extends AbstractIntegrationTest {

    private TeamResponse createTeam(TokenResponse owner, String name) {
        return restTemplate.exchange(baseUrl() + "/teams", HttpMethod.POST,
                new HttpEntity<>(new CreateTeamRequest(name, "desc"), authHeaders(owner)), TeamResponse.class).getBody();
    }

    private UserResponse profile(TokenResponse tokens) {
        return restTemplate.exchange(baseUrl() + "/users/me", HttpMethod.GET, new HttpEntity<>(authHeaders(tokens)),
                UserResponse.class).getBody();
    }

    private void inviteAndAccept(TokenResponse owner, TeamResponse team, TokenResponse invitee, TeamRole role) {
        InvitationResponse invitation = restTemplate.exchange(baseUrl() + "/teams/" + team.id() + "/invitations",
                HttpMethod.POST, new HttpEntity<>(new CreateInvitationRequest(profile(invitee).email(), role),
                        authHeaders(owner)), InvitationResponse.class).getBody();
        restTemplate.exchange(baseUrl() + "/invitations/" + invitation.token() + "/accept", HttpMethod.POST,
                new HttpEntity<>(authHeaders(invitee)), TeamResponse.class);
    }

    private TaskResponse createTask(TokenResponse actor, TeamResponse team, CreateTaskRequest request) {
        return restTemplate.exchange(baseUrl() + "/teams/" + team.id() + "/tasks", HttpMethod.POST,
                new HttpEntity<>(request, authHeaders(actor)), TaskResponse.class).getBody();
    }

    @Test
    void createTask_rejectsAssigneeWhoIsNotATeamMember() {
        TokenResponse owner = registerUser("t-owner", "Owner");
        TeamResponse team = createTeam(owner, "Task Team A");
        TokenResponse outsider = registerUser("t-outsider", "Outsider");

        ResponseEntity<String> response = restTemplate.exchange(baseUrl() + "/teams/" + team.id() + "/tasks",
                HttpMethod.POST, new HttpEntity<>(new CreateTaskRequest("T", "d", null, null, profile(outsider).id()),
                        authHeaders(owner)), String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    void createTask_nonMemberOfTeamIsForbidden() {
        TokenResponse owner = registerUser("t-owner2", "Owner");
        TeamResponse team = createTeam(owner, "Task Team B");
        TokenResponse outsider = registerUser("t-outsider2", "Outsider");

        ResponseEntity<String> response = restTemplate.exchange(baseUrl() + "/teams/" + team.id() + "/tasks",
                HttpMethod.POST, new HttpEntity<>(new CreateTaskRequest("T", "d", null, null, null), authHeaders(outsider)),
                String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    }

    @Test
    void updateTask_staleVersionCausesConflict() {
        TokenResponse owner = registerUser("t-owner3", "Owner");
        TeamResponse team = createTeam(owner, "Task Team C");
        TaskResponse task = createTask(owner, team, new CreateTaskRequest("T", "d", null, null, null));

        restTemplate.exchange(baseUrl() + "/tasks/" + task.id(), HttpMethod.PATCH,
                new HttpEntity<>(new UpdateTaskRequest("first update", null, null, null, task.version()), authHeaders(owner)),
                TaskResponse.class);

        ResponseEntity<String> staleUpdate = restTemplate.exchange(baseUrl() + "/tasks/" + task.id(), HttpMethod.PATCH,
                new HttpEntity<>(new UpdateTaskRequest("stale update", null, null, null, task.version()), authHeaders(owner)),
                String.class);

        assertThat(staleUpdate.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
    }

    @Test
    void updateTask_memberWhoIsNotCreatorOrAdminIsForbidden() {
        TokenResponse owner = registerUser("t-owner4", "Owner");
        TeamResponse team = createTeam(owner, "Task Team D");
        TaskResponse task = createTask(owner, team, new CreateTaskRequest("T", "d", null, null, null));
        TokenResponse member = registerUser("t-member4", "Member");
        inviteAndAccept(owner, team, member, TeamRole.MEMBER);

        ResponseEntity<String> response = restTemplate.exchange(baseUrl() + "/tasks/" + task.id(), HttpMethod.PATCH,
                new HttpEntity<>(new UpdateTaskRequest("hijack", null, null, null, task.version()), authHeaders(member)),
                String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    }

    @Test
    void updateTask_teamAdminCanEditAnyTask() {
        TokenResponse owner = registerUser("t-owner5", "Owner");
        TeamResponse team = createTeam(owner, "Task Team E");
        TaskResponse task = createTask(owner, team, new CreateTaskRequest("T", "d", null, null, null));
        TokenResponse admin = registerUser("t-admin5", "Admin");
        inviteAndAccept(owner, team, admin, TeamRole.ADMIN);

        ResponseEntity<TaskResponse> response = restTemplate.exchange(baseUrl() + "/tasks/" + task.id(), HttpMethod.PATCH,
                new HttpEntity<>(new UpdateTaskRequest("admin edit", null, null, null, task.version()), authHeaders(admin)),
                TaskResponse.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    @Test
    void deleteTask_creatorCanDeleteOwnTask() {
        TokenResponse owner = registerUser("t-owner6", "Owner");
        TeamResponse team = createTeam(owner, "Task Team F");
        TaskResponse task = createTask(owner, team, new CreateTaskRequest("T", "d", null, null, null));

        ResponseEntity<Void> response = restTemplate.exchange(baseUrl() + "/tasks/" + task.id(), HttpMethod.DELETE,
                new HttpEntity<>(authHeaders(owner)), Void.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
    }

    @Test
    void getTask_unknownIdReturns404() {
        TokenResponse owner = registerUser("t-owner7", "Owner");

        ResponseEntity<String> response = restTemplate.exchange(baseUrl() + "/tasks/" + UUID.randomUUID(),
                HttpMethod.GET, new HttpEntity<>(authHeaders(owner)), String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
    }

    @Test
    void assign_unassignsWhenAssigneeIdIsNull() {
        TokenResponse owner = registerUser("t-owner8", "Owner");
        TeamResponse team = createTeam(owner, "Task Team G");
        TaskResponse task = createTask(owner, team, new CreateTaskRequest("T", "d", null, null, profile(owner).id()));

        ResponseEntity<TaskResponse> response = restTemplate.exchange(baseUrl() + "/tasks/" + task.id() + "/assign",
                HttpMethod.PATCH, new HttpEntity<>(new AssignTaskRequest(null), authHeaders(owner)), TaskResponse.class);

        assertThat(response.getBody().assigneeId()).isNull();
    }

    @Test
    void statusTransition_cannotLeaveTerminalState() {
        TokenResponse owner = registerUser("t-owner9", "Owner");
        TeamResponse team = createTeam(owner, "Task Team H");
        TaskResponse task = createTask(owner, team, new CreateTaskRequest("T", "d", null, null, null));
        restTemplate.exchange(baseUrl() + "/tasks/" + task.id() + "/status", HttpMethod.PATCH,
                new HttpEntity<>(new UpdateTaskStatusRequest(TaskStatus.CANCELLED), authHeaders(owner)), TaskResponse.class);

        ResponseEntity<String> reopenAttempt = restTemplate.exchange(baseUrl() + "/tasks/" + task.id() + "/status",
                HttpMethod.PATCH, new HttpEntity<>(new UpdateTaskStatusRequest(TaskStatus.OPEN), authHeaders(owner)),
                String.class);

        assertThat(reopenAttempt.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
    }

    @Test
    void getTask_succeedsForTeamMember() {
        TokenResponse owner = registerUser("t-owner9b", "Owner");
        TeamResponse team = createTeam(owner, "Task Team H2");
        TaskResponse task = createTask(owner, team, new CreateTaskRequest("Readable", "d", null, null, null));

        ResponseEntity<TaskResponse> response = restTemplate.exchange(baseUrl() + "/tasks/" + task.id(),
                HttpMethod.GET, new HttpEntity<>(authHeaders(owner)), TaskResponse.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody().title()).isEqualTo("Readable");
    }

    @Test
    void updateTask_updatesDescriptionDueDateAndPriorityWhenProvided() {
        TokenResponse owner = registerUser("t-owner9c", "Owner");
        TeamResponse team = createTeam(owner, "Task Team H3");
        TaskResponse task = createTask(owner, team, new CreateTaskRequest("T", "original", null, null, null));
        Instant newDueDate = Instant.now().plus(2, ChronoUnit.DAYS);

        ResponseEntity<TaskResponse> response = restTemplate.exchange(baseUrl() + "/tasks/" + task.id(),
                HttpMethod.PATCH, new HttpEntity<>(new UpdateTaskRequest(null, "new description", newDueDate,
                        TaskPriority.HIGH, task.version()), authHeaders(owner)), TaskResponse.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody().description()).isEqualTo("new description");
        assertThat(response.getBody().priority()).isEqualTo(TaskPriority.HIGH);
        assertThat(response.getBody().dueDate()).isEqualTo(newDueDate);
    }

    @Test
    void listTasks_dueDateRangeFilterExcludesTasksOutsideWindow() {
        TokenResponse owner = registerUser("t-owner9d", "Owner");
        TeamResponse team = createTeam(owner, "Task Team H4");
        Instant now = Instant.now();
        createTask(owner, team, new CreateTaskRequest("Too soon", "d", now.plus(1, ChronoUnit.DAYS), null, null));
        createTask(owner, team, new CreateTaskRequest("In window", "d", now.plus(5, ChronoUnit.DAYS), null, null));
        createTask(owner, team, new CreateTaskRequest("Too late", "d", now.plus(20, ChronoUnit.DAYS), null, null));

        var response = restTemplate.exchange(baseUrl() + "/teams/" + team.id() + "/tasks?dueDateFrom="
                        + now.plus(3, ChronoUnit.DAYS) + "&dueDateTo=" + now.plus(10, ChronoUnit.DAYS),
                HttpMethod.GET, new HttpEntity<>(authHeaders(owner)),
                new ParameterizedTypeReference<CursorPageResponse<TaskResponse>>() { });

        assertThat(response.getBody().content()).extracting(TaskResponse::title).containsExactly("In window");
    }

    @Test
    void listTasks_invalidSortFieldReturns400() {
        TokenResponse owner = registerUser("t-owner9e", "Owner");
        TeamResponse team = createTeam(owner, "Task Team H5");

        ResponseEntity<String> response = restTemplate.exchange(
                baseUrl() + "/teams/" + team.id() + "/tasks?sort=bogus", HttpMethod.GET,
                new HttpEntity<>(authHeaders(owner)), String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    void listTasks_zeroOrNegativeSizeFallsBackToDefault() {
        TokenResponse owner = registerUser("t-owner9f", "Owner");
        TeamResponse team = createTeam(owner, "Task Team H6");
        createTask(owner, team, new CreateTaskRequest("T", "d", null, null, null));

        var response = restTemplate.exchange(baseUrl() + "/teams/" + team.id() + "/tasks?size=0", HttpMethod.GET,
                new HttpEntity<>(authHeaders(owner)), new ParameterizedTypeReference<CursorPageResponse<TaskResponse>>() { });

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody().content()).hasSize(1);
    }

    @Test
    void listTasks_filtersByStatusAssigneeAndPriority() {
        TokenResponse owner = registerUser("t-owner10", "Owner");
        TeamResponse team = createTeam(owner, "Task Team I");
        UUID ownerId = profile(owner).id();
        createTask(owner, team, new CreateTaskRequest("Urgent one", "d", null, TaskPriority.URGENT, ownerId));
        createTask(owner, team, new CreateTaskRequest("Low one", "d", null, TaskPriority.LOW, null));

        var response = restTemplate.exchange(
                baseUrl() + "/teams/" + team.id() + "/tasks?status=OPEN&priority=URGENT&assigneeId=" + ownerId,
                HttpMethod.GET, new HttpEntity<>(authHeaders(owner)),
                new ParameterizedTypeReference<CursorPageResponse<TaskResponse>>() { });

        assertThat(response.getBody().content()).hasSize(1);
        assertThat(response.getBody().content().get(0).title()).isEqualTo("Urgent one");
    }

    @Test
    void listTasks_searchMatchesTitleOrDescription() {
        TokenResponse owner = registerUser("t-owner11", "Owner");
        TeamResponse team = createTeam(owner, "Task Team J");
        createTask(owner, team, new CreateTaskRequest("Fix the login bug", "auth issue", null, null, null));
        createTask(owner, team, new CreateTaskRequest("Unrelated task", "nothing to see", null, null, null));

        var response = restTemplate.exchange(baseUrl() + "/teams/" + team.id() + "/tasks?search=login", HttpMethod.GET,
                new HttpEntity<>(authHeaders(owner)), new ParameterizedTypeReference<CursorPageResponse<TaskResponse>>() { });

        assertThat(response.getBody().content()).hasSize(1);
    }

    @Test
    void listTasks_dueDateSortExcludesTasksWithoutDueDate() {
        TokenResponse owner = registerUser("t-owner12", "Owner");
        TeamResponse team = createTeam(owner, "Task Team K");
        createTask(owner, team, new CreateTaskRequest("No due date", "d", null, null, null));
        createTask(owner, team, new CreateTaskRequest("Has due date", "d", Instant.now().plus(1, ChronoUnit.DAYS), null, null));

        var response = restTemplate.exchange(
                baseUrl() + "/teams/" + team.id() + "/tasks?sort=dueDate&direction=asc", HttpMethod.GET,
                new HttpEntity<>(authHeaders(owner)), new ParameterizedTypeReference<CursorPageResponse<TaskResponse>>() { });

        assertThat(response.getBody().content()).hasSize(1);
        assertThat(response.getBody().content().get(0).title()).isEqualTo("Has due date");
    }

    @Test
    void listTasks_prioritySortOrdersBySeverityNotAlphabetically() {
        TokenResponse owner = registerUser("t-owner13", "Owner");
        TeamResponse team = createTeam(owner, "Task Team L");
        createTask(owner, team, new CreateTaskRequest("Low", "d", null, TaskPriority.LOW, null));
        createTask(owner, team, new CreateTaskRequest("Urgent", "d", null, TaskPriority.URGENT, null));
        createTask(owner, team, new CreateTaskRequest("Medium", "d", null, TaskPriority.MEDIUM, null));

        var response = restTemplate.exchange(
                baseUrl() + "/teams/" + team.id() + "/tasks?sort=priority&direction=desc", HttpMethod.GET,
                new HttpEntity<>(authHeaders(owner)), new ParameterizedTypeReference<CursorPageResponse<TaskResponse>>() { });

        List<TaskResponse> content = response.getBody().content();
        assertThat(content).extracting(TaskResponse::title).containsExactly("Urgent", "Medium", "Low");
    }

    @Test
    void listTasks_cursorPaginationWalksAllPagesWithoutDuplicatesOrGaps() {
        TokenResponse owner = registerUser("t-owner14", "Owner");
        TeamResponse team = createTeam(owner, "Task Team M");
        for (int i = 0; i < 5; i++) {
            createTask(owner, team, new CreateTaskRequest("Task " + i, "d", null, null, null));
        }

        java.util.Set<UUID> seen = new java.util.HashSet<>();
        String cursor = null;
        boolean hasMore = true;
        int pages = 0;
        while (hasMore) {
            String url = baseUrl() + "/teams/" + team.id() + "/tasks?size=2"
                    + (cursor == null ? "" : "&cursor=" + cursor);
            var response = restTemplate.exchange(url, HttpMethod.GET, new HttpEntity<>(authHeaders(owner)),
                    new ParameterizedTypeReference<CursorPageResponse<TaskResponse>>() { });
            response.getBody().content().forEach(t -> seen.add(t.id()));
            hasMore = response.getBody().hasMore();
            cursor = response.getBody().nextCursor();
            pages++;
            assertThat(pages).isLessThan(10);
        }

        assertThat(seen).hasSize(5);
    }

    @Test
    void listMyTasks_returnsOnlyTasksAssignedToCaller() {
        TokenResponse owner = registerUser("t-owner15", "Owner");
        TeamResponse team = createTeam(owner, "Task Team N");
        TokenResponse member = registerUser("t-member15", "Member");
        inviteAndAccept(owner, team, member, TeamRole.MEMBER);
        createTask(owner, team, new CreateTaskRequest("Assigned to member", "d", null, null, profile(member).id()));
        createTask(owner, team, new CreateTaskRequest("Assigned to owner", "d", null, null, profile(owner).id()));

        var response = restTemplate.exchange(baseUrl() + "/tasks/me", HttpMethod.GET, new HttpEntity<>(authHeaders(member)),
                new ParameterizedTypeReference<CursorPageResponse<TaskResponse>>() { });

        assertThat(response.getBody().content()).hasSize(1);
        assertThat(response.getBody().content().get(0).title()).isEqualTo("Assigned to member");
    }
}
