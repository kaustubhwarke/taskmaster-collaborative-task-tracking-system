package com.taskmaster.task.repository;

import com.taskmaster.common.exception.BadRequestException;
import com.taskmaster.task.domain.Task;
import com.taskmaster.task.domain.TaskPriority;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Root;
import java.time.Instant;

/**
 * Whitelisted, keyset-pagination-safe sort fields for the task listing endpoint. Each provides a
 * total-order {@link Comparable} key expression usable both in {@code ORDER BY} and in the
 * cursor boundary predicate, so arbitrary/unindexed sort columns can never be requested and every
 * supported sort has a well-defined tie-break (by {@code id}, added by the caller).
 */
public enum TaskSortField {

    CREATED_AT {
        @Override
        public Expression<Instant> keyExpression(CriteriaBuilder cb, Root<Task> root) {
            return root.get("createdAt");
        }

        @Override
        public Comparable<?> parseCursorValue(String raw) {
            return Instant.parse(raw);
        }

        @Override
        public String toCursorValue(Task task) {
            return task.getCreatedAt().toString();
        }
    },
    DUE_DATE {
        @Override
        public Expression<Instant> keyExpression(CriteriaBuilder cb, Root<Task> root) {
            return root.get("dueDate");
        }

        @Override
        public Comparable<?> parseCursorValue(String raw) {
            return Instant.parse(raw);
        }

        @Override
        public String toCursorValue(Task task) {
            return task.getDueDate() == null ? null : task.getDueDate().toString();
        }
    },
    PRIORITY {
        @Override
        public Expression<Integer> keyExpression(CriteriaBuilder cb, Root<Task> root) {
            return cb.<Integer>selectCase()
                    .when(cb.equal(root.get("priority"), TaskPriority.URGENT), 4)
                    .when(cb.equal(root.get("priority"), TaskPriority.HIGH), 3)
                    .when(cb.equal(root.get("priority"), TaskPriority.MEDIUM), 2)
                    .otherwise(1);
        }

        @Override
        public Comparable<?> parseCursorValue(String raw) {
            return Integer.parseInt(raw);
        }

        @Override
        public String toCursorValue(Task task) {
            return String.valueOf(rank(task.getPriority()));
        }

        private int rank(TaskPriority priority) {
            return switch (priority) {
                case URGENT -> 4;
                case HIGH -> 3;
                case MEDIUM -> 2;
                case LOW -> 1;
            };
        }
    };

    public abstract Expression<? extends Comparable> keyExpression(CriteriaBuilder cb, Root<Task> root);

    public abstract Comparable<?> parseCursorValue(String raw);

    public abstract String toCursorValue(Task task);

    public static TaskSortField fromParam(String value) {
        if (value == null || value.isBlank()) {
            return CREATED_AT;
        }
        try {
            return TaskSortField.valueOf(toSnakeCase(value));
        } catch (IllegalArgumentException ex) {
            throw new BadRequestException(
                    "Unsupported sort field '" + value + "'. Allowed: createdAt, dueDate, priority");
        }
    }

    private static String toSnakeCase(String camelCase) {
        return camelCase.replaceAll("([a-z])([A-Z])", "$1_$2").toUpperCase();
    }
}
