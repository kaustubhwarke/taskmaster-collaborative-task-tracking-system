package com.taskmaster.common.exception;

import org.springframework.http.HttpStatus;

/**
 * Thrown for uniqueness violations, optimistic-lock conflicts, and invalid state transitions.
 */
public class ConflictException extends TaskMasterException {

    public ConflictException(String message) {
        super(message);
    }

    @Override
    public HttpStatus getStatus() {
        return HttpStatus.CONFLICT;
    }
}
