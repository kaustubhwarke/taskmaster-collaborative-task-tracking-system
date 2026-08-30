package com.taskmaster.task.repository;

import com.taskmaster.task.domain.Task;
import com.taskmaster.task.domain.TaskStatus;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface TaskRepository extends JpaRepository<Task, UUID>, JpaSpecificationExecutor<Task> {

    @Query("select t from Task t where t.assignee is not null and t.status not in :terminalStatuses "
            + "and t.dueDate between :from and :to")
    List<Task> findDueSoon(@Param("from") Instant from, @Param("to") Instant to,
                            @Param("terminalStatuses") List<TaskStatus> terminalStatuses);
}
