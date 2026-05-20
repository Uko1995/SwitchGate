package com.example.switchgate.exception;

import lombok.Getter;

/**
 * Custom exception for business logic errors
 */
@Getter
public class BusinessException extends RuntimeException {
    private final int statusCode;
    private final String errorCode;
    private final String details;

    public BusinessException(String message, String errorCode, int statusCode) {
        super(message);
        this.statusCode = statusCode;
        this.errorCode = errorCode;
        this.details = null;
    }

    public BusinessException(String message, String errorCode, int statusCode, String details) {
        super(message);
        this.statusCode = statusCode;
        this.errorCode = errorCode;
        this.details = details;
    }

    public BusinessException(String message, String errorCode, int statusCode, Exception cause) {
        super(message, cause);
        this.statusCode = statusCode;
        this.errorCode = errorCode;
        this.details = cause.getMessage();
    }
}

