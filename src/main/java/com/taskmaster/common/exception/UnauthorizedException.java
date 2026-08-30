package com.taskmaster.common.exception;

import org.springframework.http.HttpStatus;

public class UnauthorizedException extends TaskMasterException {

    public UnauthorizedException(String message) {
        super(message);
    }

    @Override
    public HttpStatus getStatus() {
        return HttpStatus.UNAUTHORIZED;
    }
}
