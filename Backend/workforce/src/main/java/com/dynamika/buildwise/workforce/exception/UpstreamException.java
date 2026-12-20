package com.dynamika.buildwise.workforce.exception;

import org.springframework.http.HttpStatus;

public class UpstreamException extends RuntimeException {
    private final HttpStatus status;

    public UpstreamException(HttpStatus status, String message) {
        super(message);
        this.status = status;
    }

    public HttpStatus status() {
        return status;
    }
}
