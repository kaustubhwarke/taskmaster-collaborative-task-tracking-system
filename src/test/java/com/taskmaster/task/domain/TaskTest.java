package com.taskmaster.task.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.taskmaster.common.exception.ConflictException;
import org.junit.jupiter.api.Test;

class TaskTest {

    @Test
    void changeStatus_allowsNormalTransitions() {
        Task task = Task.builder().status(TaskStatus.OPEN).build();

        task.changeStatus(TaskStatus.IN_PROGRESS);
        assertThat(task.getStatus()).isEqualTo(TaskStatus.IN_PROGRESS);

        task.changeStatus(TaskStatus.COMPLETED);
        assertThat(task.getStatus()).isEqualTo(TaskStatus.COMPLETED);
    }

    @Test
    void changeStatus_rejectsTransitionOutOfTerminalState() {
        Task task = Task.builder().status(TaskStatus.COMPLETED).build();

        assertThatThrownBy(() -> task.changeStatus(TaskStatus.IN_PROGRESS))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void changeStatus_allowsSettingSameTerminalStatusAgain() {
        Task task = Task.builder().status(TaskStatus.CANCELLED).build();

        task.changeStatus(TaskStatus.CANCELLED);
        assertThat(task.getStatus()).isEqualTo(TaskStatus.CANCELLED);
    }
}
