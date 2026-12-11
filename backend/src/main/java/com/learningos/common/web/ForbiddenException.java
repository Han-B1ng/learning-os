package com.learningos.common.web;

/**
 * Thrown when an authenticated user lacks permission for an operation (HTTP 403).
 */
public class ForbiddenException extends RuntimeException {

    public ForbiddenException(String message) {
        super(message);
    }
}
