package com.taskmaster.common.exception;

import org.springframework.http.HttpStatus;

public class BadRequestException extends TaskMasterException {

    public BadRequestException(String message) {
        super(message);
    }

    @Override
    public HttpStatus getStatus() {
        return HttpStatus.BAD_REQUEST;
    }
}
