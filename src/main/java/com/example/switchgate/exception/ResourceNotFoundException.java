package com.example.switchgate.exception;

import lombok.Getter;

/**
 * Exception thrown when a requested resource is not found
 */
@Getter
@SuppressWarnings("unused")
public class ResourceNotFoundException extends RuntimeException {
    private final String details;

    public ResourceNotFoundException(String message) {
        super(message);
        this.details = null;
    }

    public ResourceNotFoundException(String message, String details) {
        super(message);
        this.details = details;
    }

    public ResourceNotFoundException(String resourceName, String fieldName, Object fieldValue) {
        super(String.format("%s not found with %s: '%s'", resourceName, fieldName, fieldValue));
        this.details = String.format("%s not found with %s: '%s'", resourceName, fieldName, fieldValue);
    }
}


