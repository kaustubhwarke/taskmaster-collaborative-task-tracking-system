package com.taskmaster.common.exception;

import org.springframework.http.HttpStatus;

public class ResourceNotFoundException extends TaskMasterException {

    public ResourceNotFoundException(String resource, Object identifier) {
        super(resource + " with identifier '" + identifier + "' was not found");
    }

    @Override
    public HttpStatus getStatus() {
        return HttpStatus.NOT_FOUND;
    }
}
