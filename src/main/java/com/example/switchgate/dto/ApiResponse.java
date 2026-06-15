package com.example.switchgate.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * Generic API Response wrapper for all REST endpoints
 * Provides standardized response format with status, message, data, and metadata
 *
 * @param <T> The type of data being returned
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class ApiResponse<T> {
    private boolean success;
    private int statusCode;
    private String message;
    private T data;
    private ErrorDetails error;
    private PaginationDetails pagination;
    private LocalDateTime timestamp;

    /**
     * Create a successful response without data
     */
    public static <T> ApiResponse<T> success( String message) {
        return ApiResponse.<T>builder()
                .success(true)
                .statusCode(200)
                .message(message)
                .timestamp(LocalDateTime.now())
                .build();
    }

    /**
     * Create a successful response with data
     */
    public static <T> ApiResponse<T> success(T data, String message) {
        return ApiResponse.<T>builder()
                .success(true)
                .statusCode(200)
                .message(message)
                .data(data)
                .timestamp(LocalDateTime.now())
                .build();
    }

    /**
     * Create a successful response with data and custom status code
     */
    public static <T> ApiResponse<T> success(T data, String message, int statusCode) {
        return ApiResponse.<T>builder()
                .success(true)
                .statusCode(statusCode)
                .message(message)
                .data(data)
                .timestamp(LocalDateTime.now())
                .build();
    }

    /**
     * Create a successful response with pagination
     */
    public static <T> ApiResponse<T> success(T data, String message, PaginationDetails pagination) {
        return ApiResponse.<T>builder()
                .success(true)
                .statusCode(200)
                .message(message)
                .data(data)
                .pagination(pagination)
                .timestamp(LocalDateTime.now())
                .build();
    }

    /**
     * Create an error response
     */
    public static <T> ApiResponse<T> error(int statusCode, String message, String errorCode) {
        return ApiResponse.<T>builder()
                .success(false)
                .statusCode(statusCode)
                .message(message)
                .error(new ErrorDetails(errorCode, message))
                .timestamp(LocalDateTime.now())
                .build();
    }

    /**
     * Create an error response with details
     */
    public static <T> ApiResponse<T> error(int statusCode, String message, String errorCode, String details) {
        return ApiResponse.<T>builder()
                .success(false)
                .statusCode(statusCode)
                .message(message)
                .error(new ErrorDetails(errorCode, message, details))
                .timestamp(LocalDateTime.now())
                .build();
    }

    /**
     * Create an error response with exception
     */
    public static <T> ApiResponse<T> error(int statusCode, String message, String errorCode, Exception exception) {
        return ApiResponse.<T>builder()
                .success(false)
                .statusCode(statusCode)
                .message(message)
                .error(new ErrorDetails(errorCode, message, exception.getMessage()))
                .timestamp(LocalDateTime.now())
                .build();
    }

    /**
     * Nested class for error details
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ErrorDetails {
        private String errorCode;
        private String message;
        private String details;

        public ErrorDetails(String errorCode, String message) {
            this.errorCode = errorCode;
            this.message = message;
        }
    }

    /**
     * Nested class for pagination details
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class PaginationDetails {
        private int page;
        private int size;
        private long totalElements;
        private int totalPages;
        private boolean hasNext;
        private boolean hasPrevious;

        public static PaginationDetails of(int page, int size, long totalElements) {
            int totalPages = (int) Math.ceil((double) totalElements / size);
            return PaginationDetails.builder()
                    .page(page)
                    .size(size)
                    .totalElements(totalElements)
                    .totalPages(totalPages)
                    .hasNext(page < totalPages - 1)
                    .hasPrevious(page > 0)
                    .build();
        }
    }
}


