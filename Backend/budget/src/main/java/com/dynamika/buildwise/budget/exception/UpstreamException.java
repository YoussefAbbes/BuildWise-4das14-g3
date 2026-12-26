package com.dynamika.buildwise.budget.exception;

import org.springframework.http.HttpStatus;

/** L'appel à un autre service a échoué : 401 / 403 transmis, 502 réponse illisible, 503 injoignable. */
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