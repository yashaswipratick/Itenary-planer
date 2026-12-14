package com.roamplan.common;

/** The request conflicts with the current state, e.g. an id already in use or an edit based on stale data. */
public class ConflictException extends RuntimeException {
    public ConflictException(String message) {
        super(message);
    }
}
