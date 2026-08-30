package com.taskmaster.task.repository;

import com.taskmaster.common.web.CursorUtils;
import com.taskmaster.task.domain.Task;
import com.taskmaster.task.dto.TaskListQuery;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Path;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.domain.Specification;

/**
 * Builds the dynamic {@code WHERE} clause for task listing from whitelisted, individually
 * optional predicates (Specification pattern) — avoids one giant branching repository method per
 * filter combination. Also folds in the keyset-pagination boundary predicate for the requested
 * {@link TaskSortField}, so the caller only needs {@code findAll(spec, PageRequest.of(0, size, sort))}.
 */
public final class TaskSpecification {

    private TaskSpecification() {
    }

    public static Specification<Task> build(TaskListQuery query, TaskSortField sortField, boolean ascending,
                                              CursorUtils.CursorKey cursorKey) {
        return (root, cq, cb) -> {
            List<Predicate> predicates = new ArrayList<>();

            if (query.teamId() != null) {
                predicates.add(cb.equal(root.get("team").get("id"), query.teamId()));
            }
            if (query.assigneeId() != null) {
                predicates.add(cb.equal(root.get("assignee").get("id"), query.assigneeId()));
            }
            if (query.statuses() != null && !query.statuses().isEmpty()) {
                predicates.add(root.get("status").in(query.statuses()));
            }
            if (query.priority() != null) {
                predicates.add(cb.equal(root.get("priority"), query.priority()));
            }
            if (query.dueDateFrom() != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("dueDate"), query.dueDateFrom()));
            }
            if (query.dueDateTo() != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("dueDate"), query.dueDateTo()));
            }
            if (query.search() != null && !query.search().isBlank()) {
                String pattern = "%" + query.search().toLowerCase() + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("title")), pattern),
                        cb.like(cb.lower(root.get("description")), pattern)));
            }
            if (sortField == TaskSortField.DUE_DATE) {
                // Keyset ordering over a nullable column has no well-defined comparison for NULLs;
                // tasks without a due date are simply excluded from due-date-sorted views.
                predicates.add(cb.isNotNull(root.get("dueDate")));
            }
            if (cursorKey != null && cursorKey.sortValue() != null) {
                predicates.add(keysetPredicate(cb, sortField.keyExpression(cb, root),
                        sortField.parseCursorValue(cursorKey.sortValue()), root.get("id"), cursorKey.id(), ascending));
            }

            // The ORDER BY is set here (rather than via a separate Spring Data Sort) so that
            // PRIORITY's CASE-expression rank is used consistently for both ordering and the
            // keyset boundary predicate above — a plain Sort.by("priority") would instead order
            // by the enum's alphabetical name, silently breaking keyset pagination.
            Expression<? extends Comparable> keyExpr = sortField.keyExpression(cb, root);
            cq.orderBy(
                    ascending ? cb.asc(keyExpr) : cb.desc(keyExpr),
                    cb.asc(root.get("id")));

            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }

    @SuppressWarnings("unchecked")
    private static <Y extends Comparable<? super Y>> Predicate keysetPredicate(
            CriteriaBuilder cb, Expression<? extends Comparable> keyExprRaw, Comparable<?> cursorValueRaw,
            Path<UUID> idPath, UUID cursorId, boolean ascending) {
        Expression<Y> keyExpr = (Expression<Y>) keyExprRaw;
        Y cursorValue = (Y) cursorValueRaw;
        Predicate tie = cb.and(cb.equal(keyExpr, cursorValue), cb.greaterThan(idPath, cursorId));
        Predicate strictCompare = ascending ? cb.greaterThan(keyExpr, cursorValue) : cb.lessThan(keyExpr, cursorValue);
        return cb.or(strictCompare, tie);
    }
}
