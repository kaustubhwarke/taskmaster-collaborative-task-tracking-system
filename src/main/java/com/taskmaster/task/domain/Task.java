package com.taskmaster.task.domain;

import com.taskmaster.common.domain.BaseEntity;
import com.taskmaster.common.exception.ConflictException;
import com.taskmaster.team.domain.Team;
import com.taskmaster.user.domain.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Set;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "tasks")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@EqualsAndHashCode(callSuper = true)
public class Task extends BaseEntity {

    private static final Set<TaskStatus> TERMINAL_STATUSES = Set.of(TaskStatus.COMPLETED, TaskStatus.CANCELLED);

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "team_id", nullable = false)
    private Team team;

    @Column(nullable = false)
    private String title;

    @Column(columnDefinition = "TEXT")
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    @Builder.Default
    private TaskStatus status = TaskStatus.OPEN;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    @Builder.Default
    private TaskPriority priority = TaskPriority.MEDIUM;

    @Column(name = "due_date")
    private Instant dueDate;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "assignee_id")
    private User assignee;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "creator_id", nullable = false, updatable = false)
    private User creator;

    @Column(name = "ai_generated_description", nullable = false)
    @Builder.Default
    private boolean aiGeneratedDescription = false;

    public void changeStatus(TaskStatus newStatus) {
        if (TERMINAL_STATUSES.contains(this.status) && this.status != newStatus) {
            throw new ConflictException(
                    "Task is already " + this.status + " and cannot transition to " + newStatus);
        }
        this.status = newStatus;
    }
}
