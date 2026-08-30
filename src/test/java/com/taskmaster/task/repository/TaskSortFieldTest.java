package com.taskmaster.task.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.taskmaster.common.exception.BadRequestException;
import com.taskmaster.task.domain.Task;
import com.taskmaster.task.domain.TaskPriority;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class TaskSortFieldTest {

    @Test
    void fromParam_nullOrBlank_defaultsToCreatedAt() {
        assertThat(TaskSortField.fromParam(null)).isEqualTo(TaskSortField.CREATED_AT);
        assertThat(TaskSortField.fromParam("")).isEqualTo(TaskSortField.CREATED_AT);
        assertThat(TaskSortField.fromParam("  ")).isEqualTo(TaskSortField.CREATED_AT);
    }

    @Test
    void fromParam_resolvesEachSupportedField() {
        assertThat(TaskSortField.fromParam("createdAt")).isEqualTo(TaskSortField.CREATED_AT);
        assertThat(TaskSortField.fromParam("dueDate")).isEqualTo(TaskSortField.DUE_DATE);
        assertThat(TaskSortField.fromParam("priority")).isEqualTo(TaskSortField.PRIORITY);
    }

    @Test
    void fromParam_rejectsUnsupportedField() {
        assertThatThrownBy(() -> TaskSortField.fromParam("bogus")).isInstanceOf(BadRequestException.class);
    }

    @Test
    void createdAt_parsesAndFormatsCursorValue() {
        Instant now = Instant.parse("2026-01-01T00:00:00Z");
        Task task = Task.builder().build();
        task.setId(UUID.randomUUID());
        // createdAt is set by JPA auditing normally; simulate it directly for this pure-logic test.
        setCreatedAt(task, now);

        assertThat(TaskSortField.CREATED_AT.parseCursorValue(now.toString())).isEqualTo(now);
        assertThat(TaskSortField.CREATED_AT.toCursorValue(task)).isEqualTo(now.toString());
    }

    @Test
    void dueDate_toCursorValue_nullWhenTaskHasNoDueDate() {
        Task task = Task.builder().dueDate(null).build();

        assertThat(TaskSortField.DUE_DATE.toCursorValue(task)).isNull();
    }

    @Test
    void dueDate_toCursorValue_formatsWhenPresent() {
        Instant due = Instant.parse("2026-06-01T12:00:00Z");
        Task task = Task.builder().dueDate(due).build();

        assertThat(TaskSortField.DUE_DATE.toCursorValue(task)).isEqualTo(due.toString());
        assertThat(TaskSortField.DUE_DATE.parseCursorValue(due.toString())).isEqualTo(due);
    }

    @Test
    void priority_parseCursorValue_parsesRank() {
        assertThat(TaskSortField.PRIORITY.parseCursorValue("3")).isEqualTo(3);
    }

    @Test
    void priority_toCursorValue_ranksEverySeverityLevel() {
        assertThat(TaskSortField.PRIORITY.toCursorValue(Task.builder().priority(TaskPriority.URGENT).build())).isEqualTo("4");
        assertThat(TaskSortField.PRIORITY.toCursorValue(Task.builder().priority(TaskPriority.HIGH).build())).isEqualTo("3");
        assertThat(TaskSortField.PRIORITY.toCursorValue(Task.builder().priority(TaskPriority.MEDIUM).build())).isEqualTo("2");
        assertThat(TaskSortField.PRIORITY.toCursorValue(Task.builder().priority(TaskPriority.LOW).build())).isEqualTo("1");
    }

    private void setCreatedAt(Task task, Instant instant) {
        try {
            var field = com.taskmaster.common.domain.BaseEntity.class.getDeclaredField("createdAt");
            field.setAccessible(true);
            field.set(task, instant);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }
}
