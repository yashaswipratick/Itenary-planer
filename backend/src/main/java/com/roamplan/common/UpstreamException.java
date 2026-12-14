package com.roamplan.common;

/** Answered with HTTP BAD_GATEWAY (see ApiExceptionHandler). */
public class UpstreamException extends RuntimeException {

    public UpstreamException(String message) {
        super(message);
    }
}
