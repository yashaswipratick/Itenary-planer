package com.roamplan.common;

/** Answered with HTTP SERVICE_UNAVAILABLE (see ApiExceptionHandler). */
public class UnavailableException extends RuntimeException {

    public UnavailableException(String message) {
        super(message);
    }
}
