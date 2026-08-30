package com.taskmaster.integration;

import static org.assertj.core.api.Assertions.assertThat;

import com.taskmaster.AbstractIntegrationTest;
import com.taskmaster.attachment.dto.AttachmentResponse;
import com.taskmaster.auth.dto.TokenResponse;
import com.taskmaster.task.dto.CreateTaskRequest;
import com.taskmaster.task.dto.TaskResponse;
import com.taskmaster.team.domain.TeamRole;
import com.taskmaster.team.dto.CreateInvitationRequest;
import com.taskmaster.team.dto.CreateTeamRequest;
import com.taskmaster.team.dto.InvitationResponse;
import com.taskmaster.team.dto.TeamResponse;
import com.taskmaster.user.dto.UserResponse;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;

class AttachmentFlowIntegrationTest extends AbstractIntegrationTest {

    private UserResponse profile(TokenResponse tokens) {
        return restTemplate.exchange(baseUrl() + "/users/me", HttpMethod.GET, new HttpEntity<>(authHeaders(tokens)),
                UserResponse.class).getBody();
    }

    private TeamResponse createTeam(TokenResponse owner) {
        return restTemplate.exchange(baseUrl() + "/teams", HttpMethod.POST,
                new HttpEntity<>(new CreateTeamRequest("Attach Team " + java.util.UUID.randomUUID(), "d"), authHeaders(owner)),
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

    private ResponseEntity<AttachmentResponse> upload(TokenResponse actor, TaskResponse task, String filename,
                                                         byte[] content) {
        MultiValueMap<String, Object> body = new LinkedMultiValueMap<>();
        body.add("file", new ByteArrayResource(content) {
            @Override
            public String getFilename() {
                return filename;
            }
        });
        HttpHeaders headers = authHeaders(actor);
        headers.setContentType(MediaType.MULTIPART_FORM_DATA);
        return restTemplate.exchange(baseUrl() + "/tasks/" + task.id() + "/attachments", HttpMethod.POST,
                new HttpEntity<>(body, headers), AttachmentResponse.class);
    }

    @Test
    void upload_thenDownload_roundTripsContent() {
        TokenResponse owner = registerUser("a-owner", "Owner");
        TeamResponse team = createTeam(owner);
        TaskResponse task = createTask(owner, team);

        ResponseEntity<AttachmentResponse> uploadResponse = upload(owner, task, "notes.txt",
                "hello attachment".getBytes(StandardCharsets.UTF_8));
        assertThat(uploadResponse.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(uploadResponse.getBody().fileName()).isEqualTo("notes.txt");

        ResponseEntity<byte[]> download = restTemplate.exchange(
                baseUrl() + "/attachments/" + uploadResponse.getBody().id() + "/download", HttpMethod.GET,
                new HttpEntity<>(authHeaders(owner)), byte[].class);
        assertThat(download.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(new String(download.getBody(), StandardCharsets.UTF_8)).isEqualTo("hello attachment");
    }

    @Test
    void upload_emptyFileIsRejected() {
        TokenResponse owner = registerUser("a-owner2", "Owner");
        TeamResponse team = createTeam(owner);
        TaskResponse task = createTask(owner, team);

        ResponseEntity<AttachmentResponse> response = upload(owner, task, "empty.txt", new byte[0]);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    void upload_oversizedFileIsRejected() {
        TokenResponse owner = registerUser("a-owner2b", "Owner");
        TeamResponse team = createTeam(owner);
        TaskResponse task = createTask(owner, team);

        // taskmaster.storage.max-file-size-bytes is set to 1024 in the test profile specifically
        // so this doesn't need a real multi-megabyte payload to trigger the rejection.
        ResponseEntity<AttachmentResponse> response = upload(owner, task, "too-big.txt", new byte[2000]);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    void list_returnsAllAttachmentsForTask() {
        TokenResponse owner = registerUser("a-owner3", "Owner");
        TeamResponse team = createTeam(owner);
        TaskResponse task = createTask(owner, team);
        upload(owner, task, "a.txt", "a".getBytes());
        upload(owner, task, "b.txt", "b".getBytes());

        ResponseEntity<AttachmentResponse[]> response = restTemplate.exchange(
                baseUrl() + "/tasks/" + task.id() + "/attachments", HttpMethod.GET, new HttpEntity<>(authHeaders(owner)),
                AttachmentResponse[].class);

        assertThat(response.getBody()).hasSize(2);
    }

    @Test
    void delete_uploaderCanDeleteOwnAttachment() {
        TokenResponse owner = registerUser("a-owner4", "Owner");
        TeamResponse team = createTeam(owner);
        TaskResponse task = createTask(owner, team);
        AttachmentResponse attachment = upload(owner, task, "mine.txt", "data".getBytes()).getBody();

        ResponseEntity<Void> response = restTemplate.exchange(baseUrl() + "/attachments/" + attachment.id(),
                HttpMethod.DELETE, new HttpEntity<>(authHeaders(owner)), Void.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
    }

    @Test
    void delete_plainMemberCannotDeleteOthersAttachment() {
        TokenResponse owner = registerUser("a-owner5", "Owner");
        TeamResponse team = createTeam(owner);
        TaskResponse task = createTask(owner, team);
        TokenResponse member = registerUser("a-member5", "Member");
        inviteAndAccept(owner, team, member, TeamRole.MEMBER);
        AttachmentResponse attachment = upload(owner, task, "protected.txt", "data".getBytes()).getBody();

        ResponseEntity<String> response = restTemplate.exchange(baseUrl() + "/attachments/" + attachment.id(),
                HttpMethod.DELETE, new HttpEntity<>(authHeaders(member)), String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    }

    @Test
    void delete_teamAdminCanDeleteOthersAttachment() {
        TokenResponse owner = registerUser("a-owner6", "Owner");
        TeamResponse team = createTeam(owner);
        TaskResponse task = createTask(owner, team);
        TokenResponse admin = registerUser("a-admin6", "Admin");
        inviteAndAccept(owner, team, admin, TeamRole.ADMIN);
        AttachmentResponse attachment = upload(owner, task, "shared.txt", "data".getBytes()).getBody();

        ResponseEntity<Void> response = restTemplate.exchange(baseUrl() + "/attachments/" + attachment.id(),
                HttpMethod.DELETE, new HttpEntity<>(authHeaders(admin)), Void.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
    }
}
