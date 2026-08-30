package com.taskmaster.task.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import com.taskmaster.common.exception.ConflictException;
import com.taskmaster.common.exception.ForbiddenOperationException;
import com.taskmaster.security.TeamSecurity;
import com.taskmaster.task.domain.Task;
import com.taskmaster.task.domain.TaskStatus;
import com.taskmaster.task.dto.UpdateTaskRequest;
import com.taskmaster.task.mapper.TaskMapper;
import com.taskmaster.task.repository.TaskRepository;
import com.taskmaster.team.domain.Team;
import com.taskmaster.team.domain.TeamRole;
import com.taskmaster.team.repository.TeamRepository;
import com.taskmaster.user.domain.User;
import com.taskmaster.user.repository.UserRepository;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

@ExtendWith(MockitoExtension.class)
class TaskServiceTest {

    @Mock
    private TaskRepository taskRepository;
    @Mock
    private TeamRepository teamRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private TaskMapper taskMapper;
    @Mock
    private TeamSecurity teamSecurity;
    @Mock
    private ApplicationEventPublisher eventPublisher;

    private TaskService taskService;

    private UUID teamId;
    private UUID creatorId;
    private UUID otherMemberId;
    private Task task;

    @BeforeEach
    void setUp() {
        taskService = new TaskService(taskRepository, teamRepository, userRepository, taskMapper, teamSecurity,
                eventPublisher);

        teamId = UUID.randomUUID();
        creatorId = UUID.randomUUID();
        otherMemberId = UUID.randomUUID();

        Team team = Team.builder().build();
        team.setId(teamId);

        User creator = User.builder().fullName("Creator").email("creator@example.com").build();
        creator.setId(creatorId);

        task = Task.builder().team(team).creator(creator).title("Original title").status(TaskStatus.OPEN).build();
        task.setId(UUID.randomUUID());
        task.setVersion(0L);
    }

    @Test
    void updateTask_allowsCreatorToEdit() {
        when(taskRepository.findById(task.getId())).thenReturn(Optional.of(task));
        when(taskRepository.save(any(Task.class))).thenAnswer(inv -> inv.getArgument(0));

        UpdateTaskRequest request = new UpdateTaskRequest("New title", null, null, null, 0L);
        taskService.updateTask(task.getId(), creatorId, request);

        assertThat(task.getTitle()).isEqualTo("New title");
    }

    @Test
    void updateTask_rejectsNonCreatorNonAdmin() {
        when(taskRepository.findById(task.getId())).thenReturn(Optional.of(task));
        when(teamSecurity.hasRole(teamId, otherMemberId, TeamRole.ADMIN)).thenReturn(false);

        UpdateTaskRequest request = new UpdateTaskRequest("New title", null, null, null, 0L);

        assertThatThrownBy(() -> taskService.updateTask(task.getId(), otherMemberId, request))
                .isInstanceOf(ForbiddenOperationException.class);
    }

    @Test
    void updateTask_matchingVersionButGenuineConcurrentRaceStillYieldsConflict() {
        // Simulates two requests that both loaded version 0 and both pass this service's own
        // pre-check; the second one to actually reach the DB gets a real Hibernate optimistic-lock
        // failure on save(), which must still surface as a 409, not propagate as a raw exception.
        when(taskRepository.findById(task.getId())).thenReturn(Optional.of(task));
        when(taskRepository.save(any(Task.class)))
                .thenThrow(new org.springframework.orm.ObjectOptimisticLockingFailureException(Task.class, task.getId()));

        UpdateTaskRequest request = new UpdateTaskRequest("Racing update", null, null, null, 0L);

        assertThatThrownBy(() -> taskService.updateTask(task.getId(), creatorId, request))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void updateTask_rejectsStaleVersion() {
        task.setVersion(1L);
        when(taskRepository.findById(task.getId())).thenReturn(Optional.of(task));

        UpdateTaskRequest request = new UpdateTaskRequest("New title", null, null, null, 0L);

        assertThatThrownBy(() -> taskService.updateTask(task.getId(), creatorId, request))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void updateTask_allowsTeamAdminEvenIfNotCreator() {
        when(taskRepository.findById(task.getId())).thenReturn(Optional.of(task));
        when(teamSecurity.hasRole(teamId, otherMemberId, TeamRole.ADMIN)).thenReturn(true);
        when(taskRepository.save(any(Task.class))).thenAnswer(inv -> inv.getArgument(0));

        UpdateTaskRequest request = new UpdateTaskRequest("Admin edited", null, null, null, 0L);
        taskService.updateTask(task.getId(), otherMemberId, request);

        assertThat(task.getTitle()).isEqualTo("Admin edited");
    }
}
