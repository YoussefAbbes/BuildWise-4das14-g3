package com.dynamika.buildwise.evaluation.exception;

import org.springframework.http.HttpStatus;

// workforce a échoué : 401, 403, 502 ou 503 selon la cause (voir client/WorkforceFallbackFactory).
public class UpstreamException extends RuntimeException {
    private final HttpStatus status;

    public UpstreamException(HttpStatus status, String message) {
        super(message);
        this.status = status;
    }

    public HttpStatus status() { return status; }
}
