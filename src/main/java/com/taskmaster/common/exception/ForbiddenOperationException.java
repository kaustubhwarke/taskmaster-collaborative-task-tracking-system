package com.taskmaster.common.exception;

import org.springframework.http.HttpStatus;

/**
 * Thrown when an authenticated user lacks the team-role/ownership required for an action.
 */
public class ForbiddenOperationException extends TaskMasterException {

    public ForbiddenOperationException(String message) {
        super(message);
    }

    @Override
    public HttpStatus getStatus() {
        return HttpStatus.FORBIDDEN;
    }
}
