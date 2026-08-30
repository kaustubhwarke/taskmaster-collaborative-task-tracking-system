package com.taskmaster.common.exception;

import org.springframework.http.HttpStatus;

/**
 * Base type for all business exceptions the {@code GlobalExceptionHandler} understands.
 */
public abstract class TaskMasterException extends RuntimeException {

    protected TaskMasterException(String message) {
        super(message);
    }

    public abstract HttpStatus getStatus();

    public String getTitle() {
        return getStatus().getReasonPhrase();
    }
}
